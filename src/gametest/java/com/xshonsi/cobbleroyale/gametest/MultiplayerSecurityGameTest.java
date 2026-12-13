package com.xshonsi.cobbleroyale.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.xshonsi.cobbleroyale.gametest.GrandFundedValidationGameTest.advertiseEconomyClient;
import static com.xshonsi.cobbleroyale.gametest.GrandFundedValidationGameTest.cleanupPlayer;
import static com.xshonsi.cobbleroyale.gametest.GrandFundedValidationGameTest.spawnWithBalance;

/**
 * Phase 4A/4B/4C/4E/4F/4G live Fabric server GameTests using simulated ServerPlayers:
 * - 9-player Texas Hold'em + spectator privacy, turn authority, and chip conservation.
 * - 6-player funded Omaha + spectator consent, 4-card privacy, disconnect timeout, and chip conservation.
 * - 4-player funded Caribbean Stud + spectator consent, 5-card/decision privacy, and settlement.
 * - 6-player funded Crash + spectator simultaneous ejects, hidden crash point, and settlement.
 * - Simultaneous European & American Roulette tables (4 players + 2 spectators) with chip ownership isolation.
 * - Defensive network boundaries (spectator mode, out-of-range, stale session/revision, interact/action flood)
 *   and lifecycle recovery guards (active playing round not prematurely refunded by admin recover).
 * - Admin command permission enforcement (op vs non-op) and /casino stats rate limiting.
 */
@SuppressWarnings("removal")
public final class MultiplayerSecurityGameTest {
    private static final int OMAHA_TIMEOUT = 420;
    private static final int STUD_TIMEOUT = 400;
    private static final int CRASH_TIMEOUT = 460;
    private static final int CLEANUP_TICKS = 20;

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_mp_holdem9", timeoutTicks = 400)
    public void multiplayerHoldemNinePlayersPrivacyTurnOrderAndConservation(GameTestHelper test) {
        BlockPos relPos = new BlockPos(4, 1, 4);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.POKER));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(500);

        List<ServerPlayer> players = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            players.add(spawnWithBalance(test, relPos, starting));
        }
        ServerPlayer spectator = spawnWithBalance(test, relPos, starting);

        final int[] stage = {0};
        final long[] nextTick = {0L};
        final boolean[] privacyChecked = {false};

        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager() || test.getTick() < nextTick[0]) {
                return;
            }
            try {
                switch (stage[0]) {
                    case 0 -> {
                        // Seat player 0 first and switch table to OPEN_TABLE (9 seats)
                        table.interact(players.get(0));
                        table.onAction(players.get(0), act(table.snapshotFor(players.get(0)), "join", "", ""));
                        stage[0] = 1;
                        nextTick[0] = test.getTick() + 3;
                    }
                    case 1 -> {
                        table.onAction(players.get(0), act(table.snapshotFor(players.get(0)), "poker_mode_open", "", ""));
                        stage[0] = 2;
                        nextTick[0] = test.getTick() + 3;
                    }
                    case 2 -> {
                        // Seat players 1..8 and open spectator view
                        for (int i = 1; i < 9; i++) {
                            table.interact(players.get(i));
                            table.onAction(players.get(i), act(table.snapshotFor(players.get(i)), "join", "", ""));
                        }
                        table.interact(spectator);
                        Set<Object> uniqueSeats = new HashSet<>();
                        for (ServerPlayer p : players) {
                            test.assertTrue(p.isPassenger(), "All 9 Hold'em players mounted on seats");
                            test.assertTrue(uniqueSeats.add(p.getVehicle()), "All 9 seats are distinct entities");
                        }
                        test.assertFalse(spectator.isPassenger(), "Spectator remains unseated");
                        stage[0] = 3;
                        nextTick[0] = test.getTick() + 3;
                    }
                    case 3 -> {
                        // All 9 players post buy-in of 100
                        for (ServerPlayer p : players) {
                            TableVisualSnapshot snap = table.snapshotFor(p);
                            table.onAction(p, act(snap, "bet", "100", ""));
                        }
                        stage[0] = 4;
                        nextTick[0] = test.getTick() + 4;
                    }
                    case 4 -> {
                        if (table.visualPhase() == 2) {
                            stage[0] = 5;
                            return;
                        }
                        TableVisualSnapshot specSnap = table.snapshotFor(spectator);
                        if (!hasClassicLine(specSnap, "phase.playing")) {
                            return;
                        }
                        if (!privacyChecked[0]) {
                            // Spectator sees zero hole cards and zero play controls
                            test.assertTrue(specSnap.cards().own().isEmpty(), "9-player Hold'em spectator sees 0 hole cards");
                            test.assertTrue(specSnap.table().controls().isEmpty(), "9-player Hold'em spectator gets 0 play controls");
                            test.assertTrue(specSnap.table().lines().stream()
                                    .noneMatch(l -> l.key().equals("casino.cobbleroyale.poker.cards")),
                                    "Spectator receives zero poker.cards text lines");

                            // Every seated player sees distinct own 2 cards; out-of-turn actor is rejected
                            Set<String> seenHands = new HashSet<>();
                            ServerPlayer outOfTurn = null;
                            for (ServerPlayer p : players) {
                                TableVisualSnapshot snap = table.snapshotFor(p);
                                test.assertValueEqual(snap.cards().own().size(), 2, "Each of 9 players sees own 2 cards");
                                test.assertTrue(seenHands.add(snap.cards().own().toString()), "All 9 hands are distinct");
                                long cardLineCount = snap.table().lines().stream()
                                        .filter(l -> l.key().equals("casino.cobbleroyale.poker.cards")).count();
                                test.assertValueEqual(cardLineCount, 1L, "Only viewer's own poker.cards line emitted");
                                if (!hasClassicControl(snap, "fold") && outOfTurn == null) {
                                    outOfTurn = p;
                                }
                            }
                            test.assertTrue(outOfTurn != null, "Found out-of-turn player among 9 seats");
                            long revBefore = table.snapshotFor(outOfTurn).table().revision();
                            table.onAction(outOfTurn, act(table.snapshotFor(outOfTurn), "fold", "", ""));
                            test.assertValueEqual(table.snapshotFor(outOfTurn).table().revision(), revBefore,
                                    "Out-of-turn Hold'em action must be rejected without mutating revision");
                            privacyChecked[0] = true;
                        }
                        // Advance current actor cleanly via FOLD/CHECK to reach settlement quickly
                        for (ServerPlayer p : players) {
                            TableVisualSnapshot snap = table.snapshotFor(p);
                            if (hasClassicControl(snap, "fold")) {
                                table.onAction(p, act(snap, "fold", "", ""));
                                nextTick[0] = test.getTick() + 3;
                                break;
                            }
                        }
                    }
                    case 5 -> {
                        // Verify exact zero-sum CobbleDollars conservation across all 9 players
                        BigInteger expectedSum = starting.multiply(BigInteger.valueOf(9));
                        BigInteger actualSum = BigInteger.ZERO;
                        for (ServerPlayer p : players) {
                            actualSum = actualSum.add(runtime.economy().balance(p));
                        }
                        if (!actualSum.equals(expectedSum)) {
                            return;
                        }
                        test.assertValueEqual(runtime.economy().balance(spectator), starting,
                                "Spectator balance untouched");
                        cleanupAll(test, players, spectator);
                        test.succeed();
                    }
                }
            } catch (RuntimeException ex) {
                cleanupAll(test, players, spectator);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_mp_omaha6", timeoutTicks = OMAHA_TIMEOUT + CLEANUP_TICKS)
    public void multiplayerOmahaSixPlayersConsentPrivacyDisconnectAndConservation(GameTestHelper test) {
        new FundedMultiplayerRunner(test, MinigameId.OMAHA, 6, BigInteger.valueOf(1_000), OMAHA_TIMEOUT) {
            private boolean checkedPrivacy;
            private boolean disconnectedOne;

            @Override
            void onLobbyReady(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator) {
                // Switch to open_table mode before consenting
                MinigameSnapshotPayload snap0 = table.snapshotFor(players.get(0));
                sendAction(table, players.get(0), snap0, "omaha_mode_open", "");
                advanceStage(2, 4);
            }

            @Override
            void onStageTwo(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator) {
                // Player 0 clicks start_round -> GroupWagerConsent must wait for players 1..5!
                MinigameSnapshotPayload s0 = table.snapshotFor(players.get(0));
                sendAction(table, players.get(0), s0, "start_round", "");
                MinigameSnapshotPayload after0 = table.snapshotFor(players.get(0));
                test.assertValueEqual(after0.phase(), MinigamePhase.LOBBY,
                        "Omaha 6-player funded round must wait for group consent before funding");
                test.assertTrue(after0.lines().stream()
                        .anyMatch(l -> l.key().equals("casino.cobbleroyale.v3.economy.waiting_for_players")),
                        "Group consent notice shown while awaiting remaining 5 players");
                for (int i = 1; i < players.size(); i++) {
                    MinigameSnapshotPayload si = table.snapshotFor(players.get(i));
                    sendAction(table, players.get(i), si, "start_round", "");
                }
                advanceStage(3, 4);
            }

            @Override
            void onPlayingTick(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator) {
                MinigameSnapshotPayload specSnap = table.snapshotFor(spectator);
                if (!checkedPrivacy) {
                    test.assertTrue(specSnap.privateCards().isEmpty(), "6-player Omaha spectator sees 0 hole cards");
                    test.assertTrue(specSnap.controls().isEmpty(), "6-player Omaha spectator gets 0 play controls");
                    Set<String> hands = new HashSet<>();
                    for (ServerPlayer p : players) {
                        MinigameSnapshotPayload ps = table.snapshotFor(p);
                        test.assertValueEqual(ps.privateCards().size(), 4, "Each of 6 Omaha players sees own 4 cards");
                        test.assertTrue(hands.add(ps.privateCards().toString()), "All 6 Omaha hands are distinct");
                    }
                    checkedPrivacy = true;
                }
                for (ServerPlayer p : players) {
                    MinigameSnapshotPayload ps = table.snapshotFor(p);
                    if (ps == null || !ps.seated()) continue;
                    if (offers(ps, "fold")) {
                        if (!disconnectedOne) {
                            // Simulate mid-hand leave/disconnect of current actor -> automatic timeout fold!
                            CobbleRoyale.runtime(test.getLevel().getServer()).onPlayerLeave(p.getUUID());
                            disconnectedOne = true;
                        } else {
                            sendAction(table, p, ps, "fold", "");
                        }
                        waitTicks(4);
                        return;
                    }
                }
            }

            @Override
            boolean balancesSettled(CasinoServer runtime, List<ServerPlayer> players, ServerPlayer spectator, BigInteger starting) {
                BigInteger expectedTotal = starting.multiply(BigInteger.valueOf(players.size()));
                BigInteger sum = BigInteger.ZERO;
                for (ServerPlayer p : players) {
                    sum = sum.add(runtime.economy().balance(p));
                }
                return sum.equals(expectedTotal);
            }

            @Override
            void verifyBalances(CasinoServer runtime, List<ServerPlayer> players, ServerPlayer spectator, BigInteger starting) {
                BigInteger expectedTotal = starting.multiply(BigInteger.valueOf(players.size()));
                BigInteger sum = BigInteger.ZERO;
                for (ServerPlayer p : players) {
                    sum = sum.add(runtime.economy().balance(p));
                }
                test.assertValueEqual(sum, expectedTotal, "6-player funded Omaha conserves exact total CobbleDollars");
                test.assertValueEqual(runtime.economy().balance(spectator), starting, "Omaha spectator untouched");
            }
        }.start();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_mp_stud4", timeoutTicks = STUD_TIMEOUT + CLEANUP_TICKS)
    public void multiplayerStudFourPlayersConsentPrivacyAndSettlement(GameTestHelper test) {
        new FundedMultiplayerRunner(test, MinigameId.STUD, 4, BigInteger.valueOf(100), STUD_TIMEOUT) {
            private boolean checkedPrivacy;

            @Override
            void onLobbyReady(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator) {
                // Consent test: 1 player cannot start funded 4-player Stud unilaterally
                sendAction(table, players.get(0), table.snapshotFor(players.get(0)), "start_round", "");
                test.assertValueEqual(table.snapshotFor(players.get(0)).phase(), MinigamePhase.LOBBY,
                        "4-player funded Stud requires group consent");
                for (int i = 1; i < players.size(); i++) {
                    sendAction(table, players.get(i), table.snapshotFor(players.get(i)), "start_round", "");
                }
                advanceStage(3, 4);
            }

            @Override
            void onStageTwo(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator) {}

            @Override
            void onPlayingTick(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator) {
                if (!checkedPrivacy) {
                    MinigameSnapshotPayload specSnap = table.snapshotFor(spectator);
                    test.assertTrue(specSnap.privateCards().isEmpty(), "4-player Stud spectator sees 0 player cards");
                    test.assertValueEqual(specSnap.publicCards().size(), 1, "Stud exposes only 1 dealer upcard");
                    test.assertTrue(specSnap.controls().isEmpty(), "Stud spectator gets 0 play controls");
                    Set<String> hands = new HashSet<>();
                    for (ServerPlayer p : players) {
                        MinigameSnapshotPayload ps = table.snapshotFor(p);
                        test.assertValueEqual(ps.privateCards().size(), 5, "Each Stud player sees own 5 cards");
                        test.assertTrue(hands.add(ps.privateCards().toString()), "All 4 Stud hands are distinct");
                    }
                    checkedPrivacy = true;
                }
                // Mix of play, fold, and leave-fold across 4 players
                for (int i = 0; i < players.size(); i++) {
                    ServerPlayer p = players.get(i);
                    MinigameSnapshotPayload ps = table.snapshotFor(p);
                    if (ps != null && ps.seated() && offers(ps, "play")) {
                        if (i == 0) {
                            sendAction(table, p, ps, "play", "");
                        } else if (i == 3) {
                            CobbleRoyale.runtime(test.getLevel().getServer()).onPlayerLeave(p.getUUID());
                        } else {
                            sendAction(table, p, ps, "fold", "");
                        }
                        waitTicks(3);
                        return;
                    }
                }
            }

            @Override
            void verifyBalances(CasinoServer runtime, List<ServerPlayer> players, ServerPlayer spectator, BigInteger starting) {
                BigInteger wager = BigInteger.valueOf(100);
                // A fold costs one ante. Playing commits all three units, with category-based prizes.
                BigInteger p0 = runtime.economy().balance(players.get(0));
                BigInteger lower = starting.subtract(wager.multiply(BigInteger.valueOf(3)));
                BigInteger upper = starting.add(wager.multiply(BigInteger.valueOf(201)));
                test.assertTrue(p0.compareTo(lower) >= 0 && p0.compareTo(upper) <= 0,
                        "Stud playing seat balance within valid outcome range");
                for (int i = 1; i < 4; i++) {
                    test.assertValueEqual(runtime.economy().balance(players.get(i)), starting.subtract(wager),
                            "Stud folded/departed seat debited exact wager");
                }
                test.assertValueEqual(runtime.economy().balance(spectator), starting, "Stud spectator untouched");
            }
        }.start();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_mp_crash6", timeoutTicks = CRASH_TIMEOUT + CLEANUP_TICKS)
    public void multiplayerCrashSixPlayersSimultaneousEjectAndPrivacy(GameTestHelper test) {
        new FundedMultiplayerRunner(test, MinigameId.CRASH, 6, BigInteger.valueOf(100), CRASH_TIMEOUT) {
            private boolean ejectedBatch;

            @Override
            void onLobbyReady(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator) {
                for (ServerPlayer p : players) {
                    sendAction(table, p, table.snapshotFor(p), "board", "");
                }
                advanceStage(3, 4);
            }

            @Override
            void onStageTwo(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator) {}

            @Override
            void onPlayingTick(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator) {
                MinigameSnapshotPayload specSnap = table.snapshotFor(spectator);
                test.assertFalse(specSnap.publicFields().containsKey("crash_tick"), "Crash hides crash_tick during flight");
                test.assertFalse(specSnap.publicFields().containsKey("crash_altitude_basis"), "Crash hides altitude during flight");
                var visual = GrandVisualState.readFromTag(table.getUpdateTag(test.getLevel().registryAccess()), "crash");
                test.assertFalse(visual.ints().containsKey("crash_tick"), "Crash BlockEntity update tag hides crash_tick");

                if (!ejectedBatch && GrandVisualState.EVENT_FLIGHT_TICK.equals(table.visualState().event())) {
                    // Simultaneous ejects from riders 0, 1, 2 on the SAME revision (tests sameFlightStop!)
                    MinigameSnapshotPayload s0 = table.snapshotFor(players.get(0));
                    MinigameSnapshotPayload s1 = table.snapshotFor(players.get(1));
                    MinigameSnapshotPayload s2 = table.snapshotFor(players.get(2));
                    if (offers(s0, "stop")) sendAction(table, players.get(0), s0, "stop", "");
                    if (offers(s1, "stop")) sendAction(table, players.get(1), s1, "stop", "");
                    if (offers(s2, "stop")) sendAction(table, players.get(2), s2, "stop", "");
                    // Riders 3, 4, 5 also eject on next available tick or ride to crash
                    ejectedBatch = true;
                    waitTicks(4);
                } else if (ejectedBatch) {
                    // Eject remaining riders so test finishes promptly and deterministically
                    for (int i = 3; i < 6; i++) {
                        MinigameSnapshotPayload si = table.snapshotFor(players.get(i));
                        if (si != null && offers(si, "stop")) {
                            sendAction(table, players.get(i), si, "stop", "");
                        }
                    }
                    waitTicks(4);
                }
            }

            @Override
            void verifyBalances(CasinoServer runtime, List<ServerPlayer> players, ServerPlayer spectator, BigInteger starting) {
                BigInteger wager = BigInteger.valueOf(100);
                for (ServerPlayer p : players) {
                    BigInteger bal = runtime.economy().balance(p);
                    test.assertTrue(bal.compareTo(starting.subtract(wager)) >= 0,
                            "Crash rider balance never drops below starting - wager");
                }
                test.assertValueEqual(runtime.economy().balance(spectator), starting, "Crash spectator untouched");
            }
        }.start();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_mp_roulette_dual", timeoutTicks = 900)
    public void simultaneousEuropeanAndAmericanRouletteTablesAndSpectators(GameTestHelper test) {
        BlockPos euroPos = new BlockPos(2, 1, 4);
        BlockPos amerPos = new BlockPos(6, 1, 4);
        test.setBlock(euroPos, CasinoBlocks.block(GameKind.EUROPEAN_ROULETTE));
        test.setBlock(amerPos, CasinoBlocks.block(GameKind.AMERICAN_ROULETTE));
        CasinoBlockEntity euro = (CasinoBlockEntity) test.getBlockEntity(euroPos);
        CasinoBlockEntity amer = (CasinoBlockEntity) test.getBlockEntity(amerPos);

        BigInteger starting = BigInteger.valueOf(1_000);
        ServerPlayer e1 = spawnWithBalance(test, euroPos, starting);
        ServerPlayer e2 = spawnWithBalance(test, euroPos, starting);
        ServerPlayer eSpec = spawnWithBalance(test, euroPos, starting);
        ServerPlayer a1 = spawnWithBalance(test, amerPos, starting);
        ServerPlayer a2 = spawnWithBalance(test, amerPos, starting);
        ServerPlayer aSpec = spawnWithBalance(test, amerPos, starting);
        List<ServerPlayer> all = List.of(e1, e2, eSpec, a1, a2, aSpec);

        final int[] stage = {0};
        final long[] nextTick = {0L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager() || test.getTick() < nextTick[0]) {
                return;
            }
            try {
                switch (stage[0]) {
                    case 0 -> {
                        euro.interact(e1); euro.interact(e2); euro.interact(eSpec);
                        amer.interact(a1); amer.interact(a2); amer.interact(aSpec);
                        euro.onAction(e1, act(euro.snapshotFor(e1), "join", "", ""));
                        euro.onAction(e2, act(euro.snapshotFor(e2), "join", "", ""));
                        amer.onAction(a1, act(amer.snapshotFor(a1), "join", "", ""));
                        amer.onAction(a2, act(amer.snapshotFor(a2), "join", "", ""));
                        stage[0] = 1;
                        nextTick[0] = test.getTick() + 4;
                    }
                    case 1 -> {
                        euro.onAction(e1, act(euro.snapshotFor(e1), "roulette_bet", "50", "outside:red"));
                        euro.onAction(e2, act(euro.snapshotFor(e2), "roulette_bet", "50", "outside:black"));
                        // European must reject American 00 pocket (straight:00)!
                        euro.onAction(e1, act(euro.snapshotFor(e1), "roulette_bet", "50", "straight:00"));

                        amer.onAction(a1, act(amer.snapshotFor(a1), "roulette_bet", "50", "straight:00"));
                        amer.onAction(a2, act(amer.snapshotFor(a2), "roulette_bet", "50", "outside:red"));
                        stage[0] = 2;
                        nextTick[0] = test.getTick() + 4;
                    }
                    case 2 -> {
                        TableVisualSnapshot e1Snap = euro.snapshotFor(e1);
                        TableVisualSnapshot eSpecSnap = euro.snapshotFor(eSpec);
                        test.assertTrue(e1Snap.roulette().chips().stream().anyMatch(c -> c.mine() && c.betId().equals("outside:red")),
                                "Euro player 1 owns outside:red chip");
                        test.assertTrue(e1Snap.roulette().chips().stream().noneMatch(c -> c.betId().equals("straight:00")),
                                "European Roulette rejected American 00 bet");
                        test.assertTrue(eSpecSnap.roulette().chips().stream().noneMatch(TableVisualSnapshot.RouletteChip::mine),
                                "Spectator owns zero roulette chips");
                        TableVisualSnapshot a1Snap = amer.snapshotFor(a1);
                        test.assertTrue(a1Snap.roulette().chips().stream().anyMatch(c -> c.mine() && c.betId().equals("straight:00")),
                                "American Roulette accepted 00 bet (canonical id straight:00)");
                        stage[0] = 3;
                    }
                    case 3 -> {
                        if (euro.visualPhase() == 2 && amer.visualPhase() == 2) {
                            test.assertTrue(euro.rouletteHistory().size() == 1 && amer.rouletteHistory().size() == 1,
                                    "Both simultaneous roulette tables completed and recorded history");
                            test.assertValueEqual(runtime.economy().balance(eSpec), starting, "Euro spectator untouched");
                            test.assertValueEqual(runtime.economy().balance(aSpec), starting, "Amer spectator untouched");
                            cleanupAll(test, all, null);
                            test.succeed();
                        }
                    }
                }
            } catch (RuntimeException ex) {
                cleanupAll(test, all, null);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_defensive_net", timeoutTicks = 260)
    public void defensiveNetworkBoundariesRateLimitAndRecoveryGuard(GameTestHelper test) {
        BlockPos relPos = new BlockPos(3, 1, 3);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.BLACKJACK));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(1_000);
        ServerPlayer player = spawnWithBalance(test, relPos, starting);
        ServerPlayer spectatorModePlayer = spawnRealPlayer(test, relPos);
        spectatorModePlayer.setGameMode(GameType.SPECTATOR);
        test.assertTrue(spectatorModePlayer.isSpectator(), "Spectator mode player actually reports isSpectator()==true");
        ServerPlayer farPlayer = spawnWithBalance(test, relPos, starting);
        BlockPos abs = test.absolutePos(relPos);
        farPlayer.teleportTo(abs.getX() + 30.0, abs.getY(), abs.getZ() + 30.0);

        final int[] stage = {0};
        final long[] nextTick = {0L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager() || test.getTick() < nextTick[0]) {
                return;
            }
            try {
                switch (stage[0]) {
                    case 0 -> {
                        // 1. Spectator GameType & out-of-range players cannot open or seat
                        table.interact(spectatorModePlayer, 0);
                        test.assertFalse(spectatorModePlayer.isPassenger(), "GameType.SPECTATOR cannot seat");
                        test.assertTrue(table.snapshotFor(spectatorModePlayer) == null,
                                "GameType.SPECTATOR rejected before creating/joining session");
                        table.interact(farPlayer, 0);
                        test.assertFalse(farPlayer.isPassenger(), "Out-of-range player cannot seat");
                        test.assertTrue(table.snapshotFor(farPlayer) == null, "Out-of-range player rejected");

                        // 2. Interact flood with preferredSeat >= 0 is throttled (no snapshot amplification!)
                        long beforeSnaps = runtime.totalSnapshotsSent();
                        for (int i = 0; i < 15; i++) {
                            table.interact(player, 0);
                        }
                        long afterSnaps = runtime.totalSnapshotsSent();
                        test.assertTrue(afterSnaps - beforeSnaps <= 2,
                                "Repeated interact() flood in same tick must be throttled, delta=" + (afterSnaps - beforeSnaps));

                        // 3. Stale revision action rejected cleanly
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        long revBefore = snap.table().revision();
                        table.onAction(player, new TableAction(snap.table().pos(), revBefore + 999L, "bet", "50", ""));
                        test.assertValueEqual(table.snapshotFor(player).table().revision(), revBefore,
                                "Stale/future revision action rejected");

                        stage[0] = 1;
                        nextTick[0] = test.getTick() + 4;
                    }
                    case 1 -> {
                        // 4. Start funded Blackjack, then leave during PLAYING -> admin recover must NOT prematurely refund!
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        if (!player.isPassenger()) {
                            table.onAction(player, act(snap, "join", "", ""));
                            nextTick[0] = test.getTick() + 4;
                            return;
                        }
                        table.onAction(player, act(snap, "bet", "100", ""));
                        stage[0] = 2;
                        nextTick[0] = test.getTick() + 4;
                    }
                    case 2 -> {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        if (hasClassicLine(snap, "phase.playing")) {
                            // Player leaves while PLAYING -> recoverStuckTables() MUST return 0 (no free-roll refund!)
                            runtime.onPlayerLeave(player.getUUID());
                            int recovered = runtime.recoverStuckTables();
                            test.assertValueEqual(recovered, 0,
                                    "Admin recover must not prematurely refund an active PLAYING round on immediate disconnect");
                            stage[0] = 3;
                        } else if (table.visualPhase() == 2) {
                            // Natural 21 already settled cleanly
                            cleanupAll(test, List.of(player, spectatorModePlayer, farPlayer), null);
                            test.succeed();
                        }
                    }
                    case 3 -> {
                        // Normal timeout settles the abandoned Blackjack hand cleanly without admin intervention
                        if (table.visualPhase() == 2) {
                            cleanupAll(test, List.of(player, spectatorModePlayer, farPlayer), null);
                            test.succeed();
                        }
                    }
                }
            } catch (RuntimeException ex) {
                cleanupAll(test, List.of(player, spectatorModePlayer, farPlayer), null);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_admin_sec", timeoutTicks = 120)
    public void adminCommandsEnforcePermissionsAndRateLimitPlayerQueries(GameTestHelper test) {
        MinecraftServer server = test.getLevel().getServer();
        ServerPlayer nonOp = spawnWithBalance(test, new BlockPos(2, 1, 2), BigInteger.valueOf(500));
        try {
            CommandSourceStack nonOpSource = nonOp.createCommandSourceStack().withPermission(0);
            for (String adminCmd : List.of(
                    "casino admin status",
                    "casino admin diagnostics",
                    "casino admin recover",
                    "casino admin reload",
                    "casino admin compact",
                    "casino admin structure list",
                    "casino admin structure place salon_royale")) {
                boolean rejected = false;
                try {
                    int res = server.getCommands().getDispatcher().execute(adminCmd, nonOpSource);
                    rejected = (res == 0);
                } catch (CommandSyntaxException expected) {
                    rejected = true;
                }
                test.assertTrue(rejected, "Non-op must be rejected from /" + adminCmd);
            }

            // Op source succeeds for status and diagnostics
            CommandSourceStack opSource = server.createCommandSourceStack();
            int statusRes = server.getCommands().getDispatcher().execute("casino admin status", opSource);
            test.assertValueEqual(statusRes, 1, "Op /casino admin status succeeds");
            int diagRes = server.getCommands().getDispatcher().execute("casino admin diagnostics", opSource);
            test.assertValueEqual(diagRes, 1, "Op /casino admin diagnostics succeeds");

            // Burst >20 /casino stats commands in one tick from a normal player -> rate-limited!
            int succeeded = 0;
            int blocked = 0;
            for (int i = 0; i < 25; i++) {
                int r = server.getCommands().getDispatcher().execute("casino stats", nonOpSource);
                if (r > 0) succeeded++;
                else blocked++;
            }
            test.assertTrue(succeeded <= 20 && blocked >= 5,
                    "Burst /casino stats must be rate-limited (succeeded=" + succeeded + ", blocked=" + blocked + ")");
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException("Unexpected command syntax error", e);
        } finally {
            cleanupPlayer(test, nonOp);
        }
        test.succeed();
    }

    private abstract static class FundedMultiplayerRunner {
        final GameTestHelper test;
        final MinigameId id;
        final int playerCount;
        final BigInteger wager;
        final BigInteger starting = BigInteger.valueOf(5_000);
        final BlockPos root;
        final int timeoutTicks;

        private Path configPath;
        private String originalConfig;
        private CasinoConfig originalRuntimeConfig;
        private boolean configPatched;
        private boolean restoring;
        private BlockState placedRoot;
        private MinigameBlockEntity table;
        private final List<ServerPlayer> players = new ArrayList<>();
        private ServerPlayer spectator;
        private int stage; // 0=wait_cfg, 1=seat, 2=stageTwo, 3=playing, 4=verify, 5=restore
        private long nextTick;

        FundedMultiplayerRunner(GameTestHelper test, MinigameId id, int playerCount, BigInteger wager, int timeoutTicks) {
            this.test = test;
            this.id = id;
            this.playerCount = playerCount;
            this.wager = wager;
            this.timeoutTicks = timeoutTicks;
            this.root = test.absolutePos(new BlockPos(3, 2, 4));
        }

        abstract void onLobbyReady(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator);
        abstract void onStageTwo(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator);
        abstract void onPlayingTick(MinigameBlockEntity table, List<ServerPlayer> players, ServerPlayer spectator);
        abstract void verifyBalances(CasinoServer runtime, List<ServerPlayer> players, ServerPlayer spectator, BigInteger starting);

        boolean balancesSettled(CasinoServer runtime, List<ServerPlayer> players, ServerPlayer spectator, BigInteger starting) {
            return true;
        }

        void advanceStage(int nextStage, int delayTicks) {
            this.stage = nextStage;
            this.nextTick = test.getTick() + delayTicks;
        }

        void waitTicks(int delayTicks) {
            this.nextTick = test.getTick() + delayTicks;
        }

        void start() {
            try {
                MinecraftServer server = test.getLevel().getServer();
                CasinoServer runtime = CobbleRoyale.runtime(server);
                originalRuntimeConfig = runtime.config();
                configPath = FabricLoader.getInstance().getConfigDir().resolve(CobbleRoyale.ID + ".json");
                originalConfig = Files.readString(configPath);
                JsonObject obj = JsonParser.parseString(originalConfig).getAsJsonObject();
                JsonObject wagers = new JsonObject();
                wagers.addProperty(id.id(), wager);
                obj.add("minigameWagers", wagers);
                Files.writeString(configPath, obj.toString());
                configPatched = true;
                runtime.reload(server.createCommandSourceStack());

                var level = test.getLevel();
                var block = MinigameBlocks.rootBlock(id);
                Direction facing = test.getTestRotation().rotate(Direction.NORTH);
                test.assertTrue(block.canPlaceAssembly(level, root, facing, null), "MP Grand footprint clear for " + id.id());
                BlockState rootState = block.stateFor(facing, block.spec().rootPart());
                test.assertTrue(level.setBlockAndUpdate(root, rootState), "Place MP Grand root");
                placedRoot = rootState;
                test.assertTrue(block.placeSecondaryParts(level, root, facing), "Place MP Grand parts");
                table = (MinigameBlockEntity) level.getBlockEntity(root);

                for (int i = 0; i < playerCount; i++) {
                    ServerPlayer p = spawnWithBalance(test, new BlockPos(3, 2, 2), starting);
                    p.teleportTo(root.getX() + 0.5, root.getY(), root.getZ() - 2.0);
                    advertiseEconomyClient(p);
                    players.add(p);
                }
                spectator = spawnWithBalance(test, new BlockPos(3, 2, 2), starting);
                spectator.teleportTo(root.getX() + 0.5, root.getY(), root.getZ() - 2.0);
                advertiseEconomyClient(spectator);

                test.onEachTick(this::tick);
            } catch (IOException e) {
                cleanup();
                throw new UncheckedIOException(e);
            } catch (RuntimeException e) {
                cleanup();
                throw e;
            }
        }

        private void tick() {
            MinecraftServer server = test.getLevel().getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            try {
                if (test.getTick() >= timeoutTicks) {
                    test.fail("Funded multiplayer " + id.id() + " timed out at stage " + stage);
                    return;
                }
                if (test.getTick() < nextTick) {
                    return;
                }
                switch (stage) {
                    case 0 -> {
                        if (!runtime.canWager() || !wager.equals(runtime.config().minigameWager(id))) {
                            return;
                        }
                        for (int i = 0; i < players.size(); i++) {
                            table.interact(players.get(i), i);
                            test.assertTrue(players.get(i).isPassenger(),
                                    "MP " + id.id() + " player " + i + " seated");
                        }
                        table.interact(spectator, -1);
                        test.assertFalse(spectator.isPassenger(), "MP " + id.id() + " spectator unseated");
                        stage = 1;
                        nextTick = test.getTick() + 4;
                    }
                    case 1 -> onLobbyReady(table, players, spectator);
                    case 2 -> onStageTwo(table, players, spectator);
                    case 3 -> {
                        MinigameSnapshotPayload specSnap = table.snapshotFor(spectator);
                        if (MinigamePhase.FUNDING.equals(specSnap.phase()) || MinigamePhase.SAVING.equals(specSnap.phase())) {
                            return;
                        }
                        if (MinigamePhase.SHOWING.equals(specSnap.phase())) {
                            stage = 4;
                            nextTick = test.getTick() + 6;
                            return;
                        }
                        if (MinigamePhase.PLAYING.equals(specSnap.phase())) {
                            onPlayingTick(table, players, spectator);
                        }
                    }
                    case 4 -> {
                        if (!balancesSettled(runtime, players, spectator, starting)) {
                            return;
                        }
                        verifyBalances(runtime, players, spectator, starting);
                        restoreConfig(runtime, server);
                        stage = 5;
                    }
                    case 5 -> {
                        if (java.util.Objects.equals(runtime.config().minigameWager(id),
                                originalRuntimeConfig.minigameWager(id))) {
                            cleanup();
                            test.succeed();
                        }
                    }
                }
            } catch (RuntimeException e) {
                cleanup();
                throw e;
            }
        }

        private void restoreConfig(CasinoServer runtime, MinecraftServer server) {
            if (!configPatched || restoring) {
                return;
            }
            restoring = true;
            try {
                Files.writeString(configPath, originalConfig);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            if (runtime.config() != originalRuntimeConfig) {
                runtime.reload(server.createCommandSourceStack());
            }
        }

        private void cleanup() {
            var level = test.getLevel();
            MinecraftServer server = level.getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            if (configPatched && !restoring && runtime != null) {
                try {
                    restoreConfig(runtime, server);
                } catch (RuntimeException ignored) {
                }
            }
            cleanupAll(test, players, spectator);
            players.clear();
            spectator = null;
            if (placedRoot != null && level.getBlockState(root).equals(placedRoot)) {
                level.setBlockAndUpdate(root, Blocks.AIR.defaultBlockState());
            }
        }
    }

    private static void sendAction(MinigameBlockEntity table, ServerPlayer player, MinigameSnapshotPayload snap,
                                   String action, String option) {
        table.onAction(player, new MinigameActionPayload(
                table.getBlockPos(), snap.sessionId(), snap.revision(), snap.gameId(), action, option));
    }

    private static boolean offers(MinigameSnapshotPayload snap, String action) {
        return snap.controls().stream().anyMatch(c -> action.equals(c.actionId()));
    }

    private static TableAction act(TableVisualSnapshot snap, String action, String amount, String option) {
        return new TableAction(snap.table().pos(), snap.table().revision(), action, amount, option);
    }

    private static boolean hasClassicControl(TableVisualSnapshot snap, String actionId) {
        return snap.table().controls().stream().anyMatch(c -> c.action().equals(actionId));
    }

    private static boolean hasClassicLine(TableVisualSnapshot snap, String suffix) {
        return snap.table().lines().stream().anyMatch(l -> l.key().equals("casino.cobbleroyale." + suffix));
    }

    private static ServerPlayer spawnRealPlayer(GameTestHelper test, BlockPos nearRelPos) {
        MinecraftServer server = test.getLevel().getServer();
        var profile = new com.mojang.authlib.GameProfile(UUID.randomUUID(), "spec-test");
        ServerPlayer player = new ServerPlayer(server, test.getLevel(), profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        var conn = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(conn);
        server.getPlayerList().placeNewPlayer(conn, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
        BlockPos abs = test.absolutePos(nearRelPos);
        player.teleportTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 1.5);
        return player;
    }

    private static void cleanupAll(GameTestHelper test, List<ServerPlayer> players, ServerPlayer extra) {
        CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
        for (ServerPlayer p : players) {
            if (p != null) {
                if (runtime != null) runtime.onPlayerLeave(p.getUUID());
                cleanupPlayer(test, p);
            }
        }
        if (extra != null) {
            if (runtime != null) runtime.onPlayerLeave(extra.getUUID());
            cleanupPlayer(test, extra);
        }
    }
}
