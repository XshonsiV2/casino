package com.xshonsi.cobbleroyale.service.economy;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.SettlementMode;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy.Availability;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness.Witness;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import com.xshonsi.cobbleroyale.service.table.MinigameSession;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * End-to-end Fabric GameTests against real Minecraft ServerPlayer saves and real CobbleDollars
 * (verified separately under both Beta 5.1 and Beta 6.1 profiles).
 * Each test opens an isolated {@link CasinoEconomy} journal file so it never disturbs the
 * shared server runtime economy.
 */
@SuppressWarnings("removal")
public final class CasinoEconomyIntegrityGameTest {
    private static final int DEADLINE = 240;
    private static final Map<MinecraftServer, PollingIsolation> ISOLATED = new IdentityHashMap<>();

    private record PollingIsolation(Path owner, CasinoEconomy economy) {}

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_eco_paused", timeoutTicks = DEADLINE + 20)
    public void pausedEconomySuspendsRefundAndCommitAndImmediateReopenSucceeds(GameTestHelper test) {
        MinecraftServer server = test.getLevel().getServer();
        Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        Path journalFile = tempJournal(server, "paused-suspends");

        final CasinoEconomy[] ecoRef = new CasinoEconomy[1];
        final ServerPlayer[] players = new ServerPlayer[2];
        final UUID roundA = UUID.randomUUID();
        final UUID roundB = UUID.randomUUID();
        final CompletableFuture<Boolean>[] resA = new CompletableFuture[1];
        final CompletableFuture<Boolean>[] resB = new CompletableFuture[1];
        final int[] step = {0};

        test.onEachTick(() -> {
            try {
                test.assertTrue(test.getTick() < DEADLINE, "Paused economy test timed out at step " + step[0]);
                if (ecoRef[0] == null) {
                    if (!waitForSharedEconomyIdle(server, journalFile)) {
                        return;
                    }
                    players[0] = spawnPlayer(test, BigInteger.valueOf(1_000));
                    players[1] = spawnPlayer(test, BigInteger.valueOf(1_000));
                    ecoRef[0] = CasinoEconomy.open(server, playerData, journalFile, true, SettlementMode.INSTANT).join();
                    test.assertValueEqual(ecoRef[0].availability(), Availability.AVAILABLE, "Isolated economy opened");
                    resA[0] = ecoRef[0].reserve(roundA, UUID.randomUUID(), players[0], BigInteger.valueOf(100));
                    resB[0] = ecoRef[0].reserve(roundB, UUID.randomUUID(), players[1], BigInteger.valueOf(50));
                }
                CasinoEconomy eco = ecoRef[0];
                eco.tick();

                if (step[0] == 0 && resA[0].isDone() && resB[0].isDone()) {
                    test.assertTrue(resA[0].join(), "Player A debit confirmed");
                    test.assertTrue(resB[0].join(), "Player B debit confirmed");
                    // Simulate Player B's playerdata rolled back to an older backup (witness mismatch)
                    ((PlayerWitness) players[1]).cobbleroyale$setWitness(Witness.NONE);
                    eco.onJoin(players[1]);
                    step[0] = 1;
                } else if (step[0] == 1) {
                    if (eco.availability() == Availability.PAUSED) {
                        // While PAUSED: reserve returns false, commitResult fails, AND refund MUST fail (no silent refund!)
                        test.assertFalse(eco.reserve(UUID.randomUUID(), UUID.randomUUID(), players[0], BigInteger.TEN).join(),
                                "Paused economy rejects new reservations");
                        assertFails(() -> eco.commitResult(roundA, "win", Map.of(players[0].getUUID(), BigInteger.valueOf(200))).join(),
                                "Paused economy rejects commitResult");
                        assertFails(() -> eco.refund(roundA).join(),
                                "Paused economy must suspend refund() instead of mutating journal");

                        // Coordinated close must flush & release .journal.lock immediately
                        eco.close();
                        test.assertValueEqual(eco.availability(), Availability.CLOSED, "Economy closed cleanly");

                        // Reopening the same journal immediately must succeed (no lock contention) and auto-refund roundA
                        CasinoJournal reopened = CasinoJournal.open(journalFile).join();
                        try {
                            var snapA = reopened.snapshot(List.of(players[0].getUUID())).join();
                            test.assertTrue(snapA.roundClosed(roundA), "Open roundA auto-refunded on controlled restart");
                            test.assertValueEqual(snapA.accounts().get(players[0].getUUID()).pending().size(), 1,
                                    "Exactly one pending refund credit for Player A");
                            test.assertValueEqual(snapA.accounts().get(players[0].getUUID()).pending().getFirst().amount(),
                                    BigInteger.valueOf(100), "Refund amount matches confirmed stake");
                        } finally {
                            reopened.closeAsync().join();
                        }
                        cleanup(test, ecoRef[0], journalFile, players);
                        test.succeed();
                    }
                }
            } catch (RuntimeException | AssertionError ex) {
                cleanup(test, ecoRef[0], journalFile, players);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_eco_join_verify", timeoutTicks = DEADLINE + 20)
    public void joinVerificationIsNotSkippedWhenPlayerIsTemporarilyUpdating(GameTestHelper test) {
        MinecraftServer server = test.getLevel().getServer();
        Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        Path journalFile = tempJournal(server, "join-verify");

        final CasinoEconomy[] ecoRef = new CasinoEconomy[1];
        final ServerPlayer[] playerRef = new ServerPlayer[1];
        final CompletableFuture<Boolean>[] res = new CompletableFuture[1];
        final CompletableFuture<Void>[] commit = new CompletableFuture[1];
        final int[] step = {0};

        test.onEachTick(() -> {
            try {
                test.assertTrue(test.getTick() < DEADLINE, "Join verification test timed out at step " + step[0]);
                if (ecoRef[0] == null) {
                    if (!waitForSharedEconomyIdle(server, journalFile)) {
                        return;
                    }
                    playerRef[0] = spawnPlayer(test, BigInteger.valueOf(500));
                    ecoRef[0] = CasinoEconomy.open(server, playerData, journalFile, true, SettlementMode.INSTANT).join();
                    UUID round = UUID.randomUUID();
                    res[0] = ecoRef[0].reserve(round, UUID.randomUUID(), playerRef[0], BigInteger.valueOf(100));
                    commit[0] = null;
                }
                CasinoEconomy eco = ecoRef[0];
                eco.tick();

                if (step[0] == 0 && res[0].isDone()) {
                    test.assertTrue(res[0].join(), "Initial reservation confirmed");
                    // Complete the round cleanly so hasWork becomes false
                    UUID roundId = eco.diagnostics().join().journal().openRounds() == 1 ? getOnlyOpenRound(eco) : null;
                    test.assertTrue(roundId != null, "Located open round");
                    commit[0] = eco.commitResult(roundId, "loss", Map.of());
                    step[0] = 1;
                } else if (step[0] == 1 && commit[0].isDone()) {
                    commit[0].join();
                    // Simulate player temporarily in `updating` when onJoin fires with a rolled-back witness!
                    Set<UUID> updatingSet = getUpdatingSet(eco);
                    updatingSet.add(playerRef[0].getUUID());
                    ((PlayerWitness) playerRef[0]).cobbleroyale$setWitness(Witness.NONE);
                    eco.onJoin(playerRef[0]);
                    eco.tick(); // Must NOT drop player from joinVerificationPending!
                    updatingSet.remove(playerRef[0].getUUID());
                    step[0] = 2;
                } else if (step[0] == 2) {
                    if (eco.availability() == Availability.PAUSED) {
                        cleanup(test, ecoRef[0], journalFile, playerRef);
                        test.succeed();
                    }
                }
            } catch (RuntimeException | AssertionError ex) {
                cleanup(test, ecoRef[0], journalFile, playerRef);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_eco_strict_to_instant", timeoutTicks = DEADLINE + 20)
    public void switchingStrictToInstantRecoversUncheckpointedOperationWithoutManualSave(GameTestHelper test) {
        MinecraftServer server = test.getLevel().getServer();
        Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        Path journalFile = tempJournal(server, "strict-to-instant");
        BigInteger starting = BigInteger.valueOf(2_000);

        final CasinoEconomy[] ecoRef = new CasinoEconomy[1];
        final ServerPlayer[] playerRef = new ServerPlayer[1];
        final CompletableFuture<Boolean>[] res = new CompletableFuture[1];
        final int[] step = {0};

        test.onEachTick(() -> {
            try {
                test.assertTrue(test.getTick() < DEADLINE, "STRICT->INSTANT switch test timed out at step " + step[0]);
                if (ecoRef[0] == null) {
                    if (!waitForSharedEconomyIdle(server, journalFile)) {
                        return;
                    }
                    playerRef[0] = spawnPlayer(test, starting);
                    ecoRef[0] = CasinoEconomy.open(server, playerData, journalFile, true, SettlementMode.STRICT).join();
                    res[0] = ecoRef[0].reserve(UUID.randomUUID(), UUID.randomUUID(), playerRef[0], BigInteger.valueOf(250));
                }
                CasinoEconomy eco = ecoRef[0];
                eco.tick();

                if (step[0] == 0) {
                    Witness live = ((PlayerWitness) playerRef[0]).cobbleroyale$getWitness();
                    if (live.operation() > 0) {
                        // Applied in memory under STRICT, NOT yet saved to disk -> reservation still pending!
                        test.assertFalse(res[0].isDone(), "STRICT debit remains pending before save");
                        // Switch mode to INSTANT without calling saveAll(); recovery must re-save automatically!
                        eco.setSettlementMode(SettlementMode.INSTANT);
                        step[0] = 1;
                    }
                } else if (step[0] == 1 && res[0].isDone()) {
                    test.assertTrue(res[0].join(), "Reservation confirmed automatically after switching to INSTANT");
                    BigInteger expected = starting.subtract(BigInteger.valueOf(250));
                    test.assertValueEqual(eco.balance(playerRef[0]), expected, "Live balance after auto-resave");
                    Path file = playerData.resolve(playerRef[0].getUUID() + ".dat");
                    CompoundTag saved = readTag(file);
                    test.assertValueEqual(saved.getString("CobbleDollars"), expected.toString(), "Disk balance durable");
                    test.assertValueEqual(Witness.read(saved), ((PlayerWitness) playerRef[0]).cobbleroyale$getWitness(),
                            "Disk witness durable");
                    cleanup(test, ecoRef[0], journalFile, playerRef);
                    test.succeed();
                }
            } catch (RuntimeException | AssertionError ex) {
                cleanup(test, ecoRef[0], journalFile, playerRef);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_eco_external_mut", timeoutTicks = DEADLINE + 20)
    public void legitimateExternalCobbleDollarsMutationsReconcileInStrictAndInstantModes(GameTestHelper test) {
        MinecraftServer server = test.getLevel().getServer();
        Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        Path journalFile = tempJournal(server, "external-mut");
        BigInteger starting = new BigInteger("1000000000000"); // 1 trillion

        final CasinoEconomy[] ecoRef = new CasinoEconomy[1];
        final ServerPlayer[] playerRef = new ServerPlayer[1];
        final CobbleDollarsAdapter[] adapterRef = new CobbleDollarsAdapter[1];
        final UUID round = UUID.randomUUID();
        final CompletableFuture<Boolean>[] res = new CompletableFuture[1];
        final CompletableFuture<Void>[] commit = new CompletableFuture[1];
        final int[] step = {0};

        test.onEachTick(() -> {
            try {
                test.assertTrue(test.getTick() < DEADLINE, "External mutation test timed out at step " + step[0]);
                if (ecoRef[0] == null) {
                    if (!waitForSharedEconomyIdle(server, journalFile)) {
                        return;
                    }
                    playerRef[0] = spawnPlayer(test, starting);
                    adapterRef[0] = linkAdapter(server);
                    ecoRef[0] = CasinoEconomy.open(server, playerData, journalFile, true, SettlementMode.STRICT).join();
                    res[0] = ecoRef[0].reserve(round, UUID.randomUUID(), playerRef[0], BigInteger.valueOf(100));
                }
                CasinoEconomy eco = ecoRef[0];
                eco.tick();

                if (step[0] == 0) {
                    Witness live = ((PlayerWitness) playerRef[0]).cobbleroyale$getWitness();
                    if (live.operation() > 0) {
                        // Legitimate external CobbleDollars reward (+350) while STRICT debit is uncommitted on disk!
                        adapterRef[0].writeBalance(playerRef[0], adapterRef[0].balance(playerRef[0]).add(BigInteger.valueOf(350)));
                        server.getPlayerList().saveAll();
                        step[0] = 1;
                    }
                } else if (step[0] == 1 && res[0].isDone()) {
                    test.assertTrue(res[0].join(), "STRICT reservation confirmed with concurrent external reward");
                    test.assertValueEqual(eco.balance(playerRef[0]), starting.subtract(BigInteger.valueOf(100)).add(BigInteger.valueOf(350)),
                            "Both casino debit and external CobbleDollars reward preserved");
                    // External CobbleDollars shop purchase (-75) between debit and payout!
                    adapterRef[0].writeBalance(playerRef[0], adapterRef[0].balance(playerRef[0]).subtract(BigInteger.valueOf(75)));
                    eco.setSettlementMode(SettlementMode.INSTANT);
                    commit[0] = eco.commitResult(round, "win:200", Map.of(playerRef[0].getUUID(), BigInteger.valueOf(200)));
                    step[0] = 2;
                } else if (step[0] == 2 && commit[0].isDone()) {
                    commit[0].join();
                    BigInteger expectedFinal = starting
                            .subtract(BigInteger.valueOf(100))
                            .add(BigInteger.valueOf(350))
                            .subtract(BigInteger.valueOf(75))
                            .add(BigInteger.valueOf(200));
                    if (eco.balance(playerRef[0]).equals(expectedFinal) && eco.diagnostics().join().journal().pendingOperations() == 0) {
                        PlayerStatistics stats = eco.statistics(playerRef[0].getUUID()).join();
                        test.assertValueEqual(stats, new PlayerStatistics(1, BigInteger.valueOf(100), BigInteger.valueOf(200)),
                                "Statistics reflect only authorized casino stake/payout, not external mutations");
                        Path file = playerData.resolve(playerRef[0].getUUID() + ".dat");
                        test.assertValueEqual(readTag(file).getString("CobbleDollars"), expectedFinal.toString(),
                                "Saved balance preserves all casino and external mutations");
                        cleanup(test, ecoRef[0], journalFile, playerRef);
                        test.succeed();
                    }
                }
            } catch (RuntimeException | AssertionError ex) {
                cleanup(test, ecoRef[0], journalFile, playerRef);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_eco_offline_credit", timeoutTicks = DEADLINE + 20)
    public void offlinePlayerReceivesPendingCreditExactlyOnceOnReconnectAfterRestart(GameTestHelper test) {
        MinecraftServer server = test.getLevel().getServer();
        Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        Path journalFile = tempJournal(server, "offline-credit");
        BigInteger starting = BigInteger.valueOf(1_000);

        final CasinoEconomy[] ecoRef = new CasinoEconomy[1];
        final ServerPlayer[] activePlayer = new ServerPlayer[1];
        final UUID[] playerIdRef = new UUID[1];
        final com.mojang.authlib.GameProfile[] profileRef = new com.mojang.authlib.GameProfile[1];
        final UUID round = UUID.randomUUID();
        final CompletableFuture<Boolean>[] res = new CompletableFuture[1];
        final CompletableFuture<Void>[] commit = new CompletableFuture[1];
        final int[] step = {0};

        test.onEachTick(() -> {
            try {
                test.assertTrue(test.getTick() < DEADLINE, "Offline credit test timed out at step " + step[0]);
                if (ecoRef[0] == null) {
                    if (!waitForSharedEconomyIdle(server, journalFile)) {
                        return;
                    }
                    activePlayer[0] = spawnPlayer(test, starting);
                    playerIdRef[0] = activePlayer[0].getUUID();
                    profileRef[0] = activePlayer[0].getGameProfile();
                    ecoRef[0] = CasinoEconomy.open(server, playerData, journalFile, true, SettlementMode.INSTANT).join();
                    res[0] = ecoRef[0].reserve(round, UUID.randomUUID(), activePlayer[0], BigInteger.valueOf(100));
                }
                CasinoEconomy eco = ecoRef[0];
                eco.tick();

                if (step[0] == 0 && res[0].isDone()) {
                    test.assertTrue(res[0].join(), "Debit confirmed");
                    // Disconnect player BEFORE committing winning payout
                    eco.onDisconnect(playerIdRef[0]);
                    server.getPlayerList().remove(activePlayer[0]);
                    activePlayer[0] = null;
                    commit[0] = eco.commitResult(round, "offline-win", Map.of(playerIdRef[0], BigInteger.valueOf(250)));
                    step[0] = 1;
                } else if (step[0] == 1 && commit[0].isDone()) {
                    commit[0].join();
                    // Close and reopen economy (simulating server restart while winner is offline)
                    eco.close();
                    ecoRef[0] = CasinoEconomy.open(server, playerData, journalFile, true, SettlementMode.INSTANT).join();
                    test.assertValueEqual(ecoRef[0].diagnostics().join().journal().pendingOperations(), 1,
                            "Pending credit survives restart while player is offline");
                    // Re-login player via real vanilla PlayerList.placeNewPlayer (loads <uuid>.dat with debit witness)
                    var cookie = CommonListenerCookie.createInitial(profileRef[0], false);
                    ServerPlayer reconnected = new ServerPlayer(server, test.getLevel(), cookie.gameProfile(), cookie.clientInformation());
                    Connection conn = new Connection(PacketFlow.SERVERBOUND);
                    new EmbeddedChannel(conn);
                    server.getPlayerList().placeNewPlayer(conn, reconnected, cookie);
                    // Detach mock player from the shared server runtime's join check so isolated journal ID stays isolated
                    var sharedRuntime = com.xshonsi.cobbleroyale.CobbleRoyale.runtime(server);
                    if (sharedRuntime != null && sharedRuntime.economy() != null) {
                        sharedRuntime.economy().onDisconnect(playerIdRef[0]);
                    }
                    activePlayer[0] = reconnected;
                    ecoRef[0].onJoin(reconnected);
                    step[0] = 2;
                } else if (step[0] == 2) {
                    BigInteger expected = starting.subtract(BigInteger.valueOf(100)).add(BigInteger.valueOf(250));
                    if (eco.balance(activePlayer[0]).equals(expected)
                            && eco.diagnostics().join().journal().pendingOperations() == 0) {
                        PlayerStatistics stats = eco.statistics(playerIdRef[0]).join();
                        test.assertValueEqual(stats, new PlayerStatistics(1, BigInteger.valueOf(100), BigInteger.valueOf(250)),
                                "Stats match delivered offline payout");
                        // Re-trigger onJoin and tick again: must NEVER double-pay!
                        eco.onJoin(activePlayer[0]);
                        eco.tick();
                        test.assertValueEqual(eco.balance(activePlayer[0]), expected, "Credit applied at most once");
                        cleanup(test, ecoRef[0], journalFile, activePlayer[0]);
                        test.succeed();
                    }
                }
            } catch (RuntimeException | AssertionError ex) {
                cleanup(test, ecoRef[0], journalFile, activePlayer[0]);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_eco_concurrent_mp", timeoutTicks = DEADLINE + 20)
    public void concurrentMultiplayerRoundsAndRefundRejectionPreserveExactBalances(GameTestHelper test) {
        MinecraftServer server = test.getLevel().getServer();
        Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        Path journalFile = tempJournal(server, "concurrent-mp");
        BigInteger startA = BigInteger.valueOf(1_000);
        BigInteger startB = BigInteger.valueOf(500);
        BigInteger startC = BigInteger.valueOf(40); // insufficient for 100 wager

        final CasinoEconomy[] ecoRef = new CasinoEconomy[1];
        final ServerPlayer[] players = new ServerPlayer[3];
        final UUID round1 = UUID.randomUUID();
        final UUID round2 = UUID.randomUUID();
        final CompletableFuture<Boolean>[] r1A = new CompletableFuture[1];
        final CompletableFuture<Boolean>[] r1B = new CompletableFuture[1];
        final CompletableFuture<Boolean>[] r2A = new CompletableFuture[1];
        final CompletableFuture<Boolean>[] r2C = new CompletableFuture[1];
        final CompletableFuture<Void>[] c1 = new CompletableFuture[1];
        final CompletableFuture<Void>[] rf2 = new CompletableFuture[1];
        final int[] step = {0};

        test.onEachTick(() -> {
            try {
                test.assertTrue(test.getTick() < DEADLINE, "Concurrent MP test timed out at step " + step[0]);
                if (ecoRef[0] == null) {
                    if (!waitForSharedEconomyIdle(server, journalFile)) {
                        return;
                    }
                    players[0] = spawnPlayer(test, startA);
                    players[1] = spawnPlayer(test, startB);
                    players[2] = spawnPlayer(test, startC);
                    ecoRef[0] = CasinoEconomy.open(server, playerData, journalFile, true, SettlementMode.INSTANT).join();
                    // Round 1: A stakes 200, B stakes 200 (both succeed)
                    r1A[0] = ecoRef[0].reserve(round1, UUID.randomUUID(), players[0], BigInteger.valueOf(200));
                    r1B[0] = ecoRef[0].reserve(round1, UUID.randomUUID(), players[1], BigInteger.valueOf(200));
                    // Round 2 (concurrent!): A stakes 100 (succeeds), C stakes 100 (insufficient -> false)
                    r2A[0] = ecoRef[0].reserve(round2, UUID.randomUUID(), players[0], BigInteger.valueOf(100));
                    r2C[0] = ecoRef[0].reserve(round2, UUID.randomUUID(), players[2], BigInteger.valueOf(100));
                }
                CasinoEconomy eco = ecoRef[0];
                eco.tick();

                if (step[0] == 0 && r1A[0].isDone() && r1B[0].isDone() && r2A[0].isDone() && r2C[0].isDone()) {
                    test.assertTrue(r1A[0].join(), "R1 A funded");
                    test.assertTrue(r1B[0].join(), "R1 B funded");
                    test.assertTrue(r2A[0].join(), "R2 A funded");
                    test.assertFalse(r2C[0].join(), "R2 C rejected (insufficient funds)");

                    // Commit R1: A wins 350, B wins 50; Refund R2 (restores A's 100)
                    c1[0] = eco.commitResult(round1, "mp-r1", Map.of(
                            players[0].getUUID(), BigInteger.valueOf(350),
                            players[1].getUUID(), BigInteger.valueOf(50)));
                    rf2[0] = eco.refund(round2);
                    // Attempting a reservation on a round currently being refunded must return false cleanly
                    test.assertFalse(eco.reserve(round2, UUID.randomUUID(), players[1], BigInteger.TEN).join(),
                            "Reservation for a refunding round must be rejected cleanly");
                    step[0] = 1;
                } else if (step[0] == 1 && c1[0].isDone() && rf2[0].isDone()) {
                    c1[0].join();
                    rf2[0].join();
                    if (eco.diagnostics().join().journal().pendingOperations() == 0) {
                        BigInteger expA = startA.subtract(BigInteger.valueOf(200)).add(BigInteger.valueOf(350)); // 1150
                        BigInteger expB = startB.subtract(BigInteger.valueOf(200)).add(BigInteger.valueOf(50));  // 350
                        test.assertValueEqual(eco.balance(players[0]), expA, "Player A reconciled (R1 win + R2 refunded)");
                        test.assertValueEqual(eco.balance(players[1]), expB, "Player B reconciled (R1 partial return)");
                        test.assertValueEqual(eco.balance(players[2]), startC, "Player C untouched after rejection");

                        PlayerStatistics statsA = eco.statistics(players[0].getUUID()).join();
                        PlayerStatistics statsB = eco.statistics(players[1].getUUID()).join();
                        PlayerStatistics statsC = eco.statistics(players[2].getUUID()).join();
                        test.assertValueEqual(statsA, new PlayerStatistics(1, BigInteger.valueOf(200), BigInteger.valueOf(350)),
                                "Player A stats exclude refunded R2");
                        test.assertValueEqual(statsB, new PlayerStatistics(1, BigInteger.valueOf(200), BigInteger.valueOf(50)),
                                "Player B stats match R1");
                        test.assertValueEqual(statsC, PlayerStatistics.EMPTY, "Player C stats empty");

                        cleanup(test, ecoRef[0], journalFile, players);
                        test.succeed();
                    }
                }
            } catch (RuntimeException | AssertionError ex) {
                cleanup(test, ecoRef[0], journalFile, players);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_eco_shutdown_budget")
    public void closeWaitsAtMostOneBudgetEvenIfCheckpointWorkerIsBlocked(GameTestHelper test) {
        MinecraftServer server = test.getLevel().getServer();
        Path path = tempJournal(server, "shutdown-budget");
        Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        CasinoEconomy economy = CasinoEconomy.open(server, playerData, path, true, SettlementMode.INSTANT).join();
        var blocker = new CountDownLatch(1);
        try {
            var workerField = CasinoEconomy.class.getDeclaredField("checkpointWorker");
            workerField.setAccessible(true);
            var worker = (ExecutorService) workerField.get(economy);
            worker.execute(() -> {
                try {
                    blocker.await(15, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            });
            long started = System.nanoTime();
            economy.close();
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            test.assertTrue(elapsedMillis < 7_500, "Expected a single five-second close budget, got " + elapsedMillis + " ms");
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        } finally {
            blocker.countDown();
            economy.close();
            journal(economy).closeAsync().join();
            cleanup(test, null, path);
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_eco_late_saving", timeoutTicks = 160)
    public void closingMinigamesReconcileLateSavingResultsWithoutDoubleCredit(GameTestHelper test) throws Exception {
        MinecraftServer server = test.getLevel().getServer();
        Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        Files.createDirectories(playerData);
        Path path = tempJournal(server, "late-saving");
        CasinoEconomy economy = CasinoEconomy.open(server, playerData, path, true, SettlementMode.INSTANT).join();
        CasinoJournal journal = journal(economy);
        UUID fundedPlayer = new UUID(44, 1);
        UUID rejectedPlayer = new UUID(44, 2);
        UUID settledRound = new UUID(45, 1);
        UUID rejectedRound = new UUID(45, 2);
        boolean running = false;

        try {
            var first = journal.prepareReservation(settledRound, new UUID(46, 1), fundedPlayer, BigInteger.TEN).join();
            var second = journal.prepareReservation(rejectedRound, new UUID(46, 2), rejectedPlayer, BigInteger.TEN).join();
            journal.confirm(first.id()).join();
            journal.confirm(second.id()).join();

            var workerField = CasinoJournal.class.getDeclaredField("worker");
            workerField.setAccessible(true);
            var worker = (ExecutorService) workerField.get(journal);
            CountDownLatch resume = new CountDownLatch(1);
            worker.execute(() -> {
                try {
                    resume.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            });
            try {
                closeDuringSaving(test, economy, new BlockPos(2, 1, 2), settledRound, fundedPlayer, fundedPlayer);
                // This synthetic invalid result must fail journal validation and refund its confirmed stake.
                closeDuringSaving(test, economy, new BlockPos(7, 1, 2), rejectedRound, rejectedPlayer, fundedPlayer);
            } finally {
                resume.countDown();
            }
            test.onEachTick(() -> {
                var snapshot = journal.snapshot(List.of(fundedPlayer, rejectedPlayer)).join();
                boolean settled = snapshot.roundClosed(settledRound);
                boolean rejectedClosed = snapshot.roundClosed(rejectedRound);
                if (!(settled && rejectedClosed) && test.getTick() < 130) {
                    return;
                }
                try {
                    var payout = snapshot.accounts().get(fundedPlayer).pending();
                    var refund = snapshot.accounts().get(rejectedPlayer).pending();
                    test.assertTrue(settled, "Late successful RESULT is durable");
                    test.assertValueEqual(payout.size(), 1, "Closed successful round has exactly one credit");
                    test.assertValueEqual(payout.getFirst().amount(), BigInteger.valueOf(20), "Successful round keeps its payout");
                    test.assertTrue(rejectedClosed, "Late rejected RESULT is refunded after the table closes");
                    test.assertValueEqual(refund.size(), 1, "Closed rejected round has exactly one credit");
                    test.assertValueEqual(refund.getFirst().amount(), BigInteger.TEN, "Refund matches the confirmed stake");
                    test.succeed();
                } finally {
                    cleanup(test, economy, path);
                }
            });
            running = true;
        } finally {
            if (!running) {
                cleanup(test, economy, path);
            }
        }
    }

    private static void closeDuringSaving(GameTestHelper test, CasinoEconomy economy, BlockPos position,
                                          UUID round, UUID player, UUID recipient) throws ReflectiveOperationException {
        test.setBlock(position, MinigameBlocks.rootBlock(MinigameId.COIN_FLIP).defaultBlockState());
        var entity = (MinigameBlockEntity) test.getBlockEntity(position);
        var level = test.getLevel();
        MinigameSession session = new MinigameSession(entity, level, CobbleRoyale.runtime(level.getServer()));
        try {
            Class<?> fundedClass = Class.forName(MinigameSession.class.getName() + "$FundedRound");
            var ctor = fundedClass.getDeclaredConstructor(UUID.class, CasinoEconomy.class, BigInteger.class, List.class, long.class);
            ctor.setAccessible(true);
            Object funded = ctor.newInstance(round, economy, BigInteger.TEN, List.of(player), level.getGameTime() + 120);
            var payouts = fundedClass.getDeclaredField("payouts");
            payouts.setAccessible(true);
            @SuppressWarnings("unchecked")
            var rewards = (Map<UUID, BigInteger>) payouts.get(funded);
            rewards.put(recipient, BigInteger.valueOf(20));
            var active = MinigameSession.class.getDeclaredField("fundedRound");
            active.setAccessible(true);
            active.set(session, funded);
            var save = MinigameSession.class.getDeclaredMethod("recordResult", fundedClass, String.class);
            save.setAccessible(true);
            save.invoke(session, funded, "test settlement");
        } finally {
            session.close();
        }
    }

    private static CasinoJournal journal(CasinoEconomy economy) {
        try {
            var field = CasinoEconomy.class.getDeclaredField("journal");
            field.setAccessible(true);
            return (CasinoJournal) field.get(economy);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static boolean waitForSharedEconomyIdle(MinecraftServer server, Path owner) {
        var runtime = com.xshonsi.cobbleroyale.CobbleRoyale.runtime(server);
        if (runtime == null || runtime.economy() == null || ISOLATED.containsKey(server)) {
            return false;
        }
        CasinoEconomy shared = runtime.economy();
        try {
            var pollingField = CasinoEconomy.class.getDeclaredField("polling");
            pollingField.setAccessible(true);
            if (pollingField.getBoolean(shared) || !getUpdatingSet(shared).isEmpty()) {
                return false;
            }
            pollingField.setBoolean(shared, true);
            ISOLATED.put(server, new PollingIsolation(owner, shared));
            return true;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void releaseSharedIsolation(MinecraftServer server, Path owner) {
        PollingIsolation isolation = ISOLATED.get(server);
        if (isolation == null || !isolation.owner().equals(owner)) {
            return;
        }
        try {
            var pollingField = CasinoEconomy.class.getDeclaredField("polling");
            pollingField.setAccessible(true);
            pollingField.setBoolean(isolation.economy(), false);
            ISOLATED.remove(server);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static ServerPlayer spawnPlayer(GameTestHelper test, BigInteger balance) {
        MinecraftServer server = test.getLevel().getServer();
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        var sharedRuntime = com.xshonsi.cobbleroyale.CobbleRoyale.runtime(server);
        if (sharedRuntime != null && sharedRuntime.economy() != null) {
            sharedRuntime.economy().onDisconnect(player.getUUID());
        }
        CompoundTag tag = player.saveWithoutId(new CompoundTag());
        tag.putString("CobbleDollars", balance.toString());
        player.load(tag);
        server.getPlayerList().saveAll();
        return player;
    }

    private static Path tempJournal(MinecraftServer server, String name) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data")
                .resolve("v43-test-" + name + "-" + UUID.randomUUID() + ".journal");
    }

    private static CobbleDollarsAdapter linkAdapter(MinecraftServer server) {
        try {
            return CobbleDollarsAdapter.link(server);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Set<UUID> getUpdatingSet(CasinoEconomy eco) {
        try {
            var f = CasinoEconomy.class.getDeclaredField("updating");
            f.setAccessible(true);
            return (Set<UUID>) f.get(eco);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static UUID getOnlyOpenRound(CasinoEconomy eco) {
        try {
            var jf = CasinoEconomy.class.getDeclaredField("journal");
            jf.setAccessible(true);
            CasinoJournal journal = (CasinoJournal) jf.get(eco);
            var rf = CasinoJournal.class.getDeclaredField("rounds");
            rf.setAccessible(true);
            Map<UUID, ?> rounds = (Map<UUID, ?>) rf.get(journal);
            return rounds.keySet().iterator().next();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void assertFails(Runnable action, String message) {
        try {
            action.run();
        } catch (CompletionException | IllegalStateException expected) {
            return;
        }
        throw new AssertionError("Expected failure: " + message);
    }

    private static CompoundTag readTag(Path file) {
        try {
            return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void cleanup(GameTestHelper test, CasinoEconomy eco, Path journalFile, ServerPlayer... players) {
        MinecraftServer server = test.getLevel().getServer();
        try {
            if (eco != null) {
                eco.close();
                CasinoJournal journal = journal(eco);
                if (journal != null) {
                    journal.closeAsync().join();
                }
            }
            Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
            for (ServerPlayer player : players) {
                if (player != null) {
                    ((PlayerWitness) player).cobbleroyale$setWitness(Witness.NONE);
                    server.getPlayerList().remove(player);
                    try {
                        Files.deleteIfExists(playerData.resolve(player.getUUID() + ".dat"));
                        Files.deleteIfExists(playerData.resolve(player.getUUID() + ".dat_old"));
                    } catch (IOException ignored) {
                    }
                }
            }
            Files.deleteIfExists(journalFile);
            Files.deleteIfExists(journalFile.resolveSibling(journalFile.getFileName() + ".lock"));
            Files.deleteIfExists(journalFile.resolveSibling(journalFile.getFileName() + ".compact.tmp"));
        } catch (IOException ignored) {
        } finally {
            releaseSharedIsolation(server, journalFile);
        }
    }
}
