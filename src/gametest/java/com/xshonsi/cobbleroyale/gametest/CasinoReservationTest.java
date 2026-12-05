package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.SettlementMode;
import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness.Witness;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;

public final class CasinoReservationTest {
    private static final int ASSERTION_DEADLINE = 200;
    private static final BigInteger STARTING_BALANCE = new BigInteger("21474836490");
    private static final BigInteger WAGER = BigInteger.valueOf(15);
    private static final BigInteger PAYOUT = BigInteger.valueOf(30);

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "instant_settlement", timeoutTicks = ASSERTION_DEADLINE + 20)
    public void settlesWagerAndPayoutImmediatelyInInstantMode(GameTestHelper test) {
        MinecraftServer server = test.getLevel().getServer();
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        CompoundTag original = player.saveWithoutId(new CompoundTag());

        CompoundTag fixture = original.copy();
        fixture.putString("CobbleDollars", STARTING_BALANCE.toString());
        player.load(fixture);
        server.getPlayerList().saveAll();

        InstantReservationScenario scenario = new InstantReservationScenario(test, player, original);
        test.onEachTick(scenario::advance);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "strict_settlement", timeoutTicks = ASSERTION_DEADLINE + 20)
    public void settlesWagerAndPayoutThroughVanillaCheckpoints(GameTestHelper test) {
        MinecraftServer server = test.getLevel().getServer();
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        CompoundTag original = player.saveWithoutId(new CompoundTag());

        CompoundTag fixture = original.copy();
        fixture.putString("CobbleDollars", STARTING_BALANCE.toString());
        player.load(fixture);
        server.getPlayerList().saveAll();

        StrictReservationScenario scenario = new StrictReservationScenario(test, player, original);
        test.onEachTick(scenario::advance);
    }

    private static final class StrictReservationScenario {
        private final GameTestHelper test;
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final CompoundTag original;
        private final UUID round = UUID.randomUUID();
        private final Path playerFile;
        private SettlementMode previousMode;
        private CompletableFuture<Boolean> reservation;
        private Witness savedDebit;
        private CompletableFuture<Void> committedResult;

        private StrictReservationScenario(GameTestHelper test, ServerPlayer player, CompoundTag original) {
            this.test = test;
            this.server = test.getLevel().getServer();
            this.player = player;
            this.original = original;
            this.playerFile = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getUUID() + ".dat");
        }

        private void advance() {
            try {
                test.assertTrue(test.getTick() < ASSERTION_DEADLINE, "Casino did not settle its wager and payout");
                CasinoServer runtime = CobbleRoyale.runtime(server);
                if (runtime == null || runtime.economy() == null) {
                    return;
                }
                CasinoEconomy economy = runtime.economy();
                if (reservation == null) {
                    test.assertTrue(runtime.canWager(), "Default server runtime enabled CobbleDollars wagering");
                    previousMode = economy.settlementMode();
                    economy.setSettlementMode(SettlementMode.STRICT);
                    reservation = economy.reserve(round, UUID.randomUUID(), player, WAGER);
                }

                economy.tick();
                Witness witness = PlayerWitness.class.cast(player).cobbleroyale$getWitness();
                if (savedDebit == null && witness.operation() > 0) {
                    checkpointDebit(economy, witness);
                    savedDebit = witness;
                }

                if (reservation.isDone() && committedResult == null) {
                    test.assertTrue(reservation.join(), "Reservation was confirmed");
                    test.assertTrue(savedDebit != null, "Reservation required the vanilla save");
                    committedResult = economy.commitResult(round, "fixture:win", Map.of(player.getUUID(), PAYOUT));
                }

                if (committedResult != null && committedResult.isDone()) {
                    committedResult.join();
                    if (witness.operation() > savedDebit.operation()) {
                        checkpointPayout(economy, witness);
                        finish();
                        test.succeed();
                    }
                }
            } catch (RuntimeException failure) {
                finish();
                throw failure;
            }
        }

        private void checkpointDebit(CasinoEconomy economy, Witness witness) {
            test.assertFalse(reservation.isDone(), "Debit remains provisional before the save");
            test.assertFalse(witness.ambiguous(), "Provider debit and live witness agree");
            BigInteger expectedBalance = STARTING_BALANCE.subtract(WAGER);
            test.assertValueEqual(economy.balance(player), expectedBalance, "Live provider debit");
            assertCheckpoint(test, playerFile, STARTING_BALANCE, Witness.NONE);

            server.getPlayerList().saveAll();
            assertCheckpoint(test, playerFile, expectedBalance, witness);
        }

        private void checkpointPayout(CasinoEconomy economy, Witness witness) {
            BigInteger afterDebit = STARTING_BALANCE.subtract(WAGER);
            BigInteger afterPayout = afterDebit.add(PAYOUT);
            test.assertFalse(witness.ambiguous(), "Provider payout and live witness agree");
            test.assertValueEqual(economy.balance(player), afterPayout, "Live provider payout");
            assertCheckpoint(test, playerFile, afterDebit, savedDebit);

            server.getPlayerList().saveAll();
            assertCheckpoint(test, playerFile, afterPayout, witness);

            ServerPlayer reloaded = new ServerPlayer(server, test.getLevel(), player.getGameProfile(), player.clientInformation());
            test.assertTrue(server.getPlayerList().load(reloaded).isPresent(), "Vanilla reloaded the winning player");
            test.assertValueEqual(economy.balance(reloaded), afterPayout, "Reloaded provider payout");
            test.assertValueEqual(PlayerWitness.class.cast(reloaded).cobbleroyale$getWitness(), witness, "Reloaded payout witness");
        }

        private void finish() {
            CasinoServer runtime = CobbleRoyale.runtime(server);
            if (runtime != null && runtime.economy() != null && previousMode != null) {
                runtime.economy().setSettlementMode(previousMode);
            }
            player.load(original);
            server.getPlayerList().remove(player);
        }
    }

    private static final class InstantReservationScenario {
        private final GameTestHelper test;
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final CompoundTag original;
        private final UUID firstRound = UUID.randomUUID();
        private final UUID secondRound = UUID.randomUUID();
        private final Path playerFile;
        private CompletableFuture<Boolean> firstReservation;
        private CompletableFuture<Void> committedResult;
        private Witness payoutWitness;
        private Witness secondDebitWitness;
        private CompletableFuture<Boolean> secondReservation;
        private CompletableFuture<Void> refund;

        private InstantReservationScenario(GameTestHelper test, ServerPlayer player, CompoundTag original) {
            this.test = test;
            this.server = test.getLevel().getServer();
            this.player = player;
            this.original = original;
            this.playerFile = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getUUID() + ".dat");
        }

        private void advance() {
            try {
                test.assertTrue(test.getTick() < ASSERTION_DEADLINE, "Instant settlement did not complete in time");
                CasinoServer runtime = CobbleRoyale.runtime(server);
                if (runtime == null || runtime.economy() == null) {
                    return;
                }
                CasinoEconomy economy = runtime.economy();
                if (firstReservation == null) {
                    test.assertTrue(runtime.canWager(), "Default server runtime enabled CobbleDollars wagering");
                    test.assertValueEqual(economy.settlementMode(), SettlementMode.INSTANT, "Default settlement mode");
                    firstReservation = economy.reserve(firstRound, UUID.randomUUID(), player, WAGER);
                }

                economy.tick();
                Witness witness = PlayerWitness.class.cast(player).cobbleroyale$getWitness();

                if (firstReservation.isDone() && committedResult == null) {
                    test.assertTrue(firstReservation.join(), "Instant reservation confirmed without saveAll()");
                    BigInteger afterDebit = STARTING_BALANCE.subtract(WAGER);
                    test.assertValueEqual(economy.balance(player), afterDebit, "Live instant debit");
                    assertCheckpoint(test, playerFile, afterDebit, witness);
                    committedResult = economy.commitResult(firstRound, "fixture:instant_win", Map.of(player.getUUID(), PAYOUT));
                }

                if (committedResult != null && committedResult.isDone() && secondReservation == null) {
                    committedResult.join();
                    BigInteger afterPayout = STARTING_BALANCE.subtract(WAGER).add(PAYOUT);
                    if (economy.balance(player).equals(afterPayout)) {
                        payoutWitness = witness;
                        assertCheckpoint(test, playerFile, afterPayout, payoutWitness);
                        ServerPlayer reloaded = new ServerPlayer(server, test.getLevel(), player.getGameProfile(), player.clientInformation());
                        test.assertTrue(server.getPlayerList().load(reloaded).isPresent(), "Vanilla reloaded instant winner");
                        test.assertValueEqual(economy.balance(reloaded), afterPayout, "Reloaded instant payout");
                        test.assertValueEqual(PlayerWitness.class.cast(reloaded).cobbleroyale$getWitness(), payoutWitness, "Reloaded instant witness");
                        secondReservation = economy.reserve(secondRound, UUID.randomUUID(), player, WAGER);
                    }
                }

                if (refund == null && secondReservation != null && secondReservation.isDone()) {
                    test.assertTrue(secondReservation.join(), "Second consecutive round confirmed immediately");
                    BigInteger afterSecondDebit = STARTING_BALANCE.subtract(WAGER).add(PAYOUT).subtract(WAGER);
                    test.assertValueEqual(economy.balance(player), afterSecondDebit, "Live second debit");
                    secondDebitWitness = witness;
                    assertCheckpoint(test, playerFile, afterSecondDebit, secondDebitWitness);
                    refund = requestRefundWithJournalFull(test, economy, secondRound);
                }
                if (refund != null && refund.isDone()) {
                    refund.join();
                    BigInteger restored = STARTING_BALANCE.subtract(WAGER).add(PAYOUT);
                    if (economy.balance(player).equals(restored)) {
                        test.assertValueEqual(witness.operation(), secondDebitWitness.operation() + 1,
                                "One refund operation restored the original round debit");
                        assertCheckpoint(test, playerFile, restored, witness);
                        finish();
                        test.succeed();
                    }
                }
            } catch (RuntimeException failure) {
                finish();
                throw failure;
            }
        }

        private void finish() {
            player.load(original);
            server.getPlayerList().remove(player);
        }
    }

    private static CompletableFuture<Void> requestRefundWithJournalFull(
            GameTestHelper test, CasinoEconomy economy, UUID round) {
        try {
            // Exhaust the journal's admission permits without relying on disk timing or a live load spike.
            var journalField = CasinoEconomy.class.getDeclaredField("journal");
            journalField.setAccessible(true);
            var slotsField = CasinoJournal.class.getDeclaredField("actionSlots");
            slotsField.setAccessible(true);
            Semaphore slots = (Semaphore) slotsField.get(journalField.get(economy));
            int permits = slots.drainPermits();
            try {
                var refund = economy.refund(round);
                test.assertFalse(refund.isDone(), "Full journal keeps the refund pending for retry");
                test.assertValueEqual(economy.refund(round), refund, "Duplicate refund shares its pending result");
                return refund;
            } finally {
                slots.release(permits);
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot inject journal saturation in GameTest", error);
        }
    }

    private static void assertCheckpoint(GameTestHelper test, Path playerFile, BigInteger amount, Witness witness) {
        CompoundTag checkpoint = readFile(playerFile);
        test.assertValueEqual(checkpoint.getString("CobbleDollars"), amount.toString(), "Vanilla-saved balance");
        test.assertValueEqual(Witness.read(checkpoint), witness, "Vanilla-saved operation witness");
    }

    private static CompoundTag readFile(Path playerFile) {
        try {
            return NbtIo.readCompressed(playerFile, NbtAccounter.unlimitedHeap());
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
