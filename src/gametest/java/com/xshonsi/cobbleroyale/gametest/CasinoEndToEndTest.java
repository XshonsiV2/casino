package com.xshonsi.cobbleroyale.gametest;

import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.CasinoDecorBlock;
import com.xshonsi.cobbleroyale.mc.block.GrandRouletteBlock;
import com.xshonsi.cobbleroyale.mc.block.GrandRoulettePart;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Full end-to-end integration GameTests covering all 5 games, multiplayer poker card privacy,
 * out-of-turn rejection, insufficient funds rejection, practice mode NBT persistence,
 * legacy main-branch world upgrade compatibility, table destruction safety, and decorative furniture.
 */
@SuppressWarnings("removal")
public final class CasinoEndToEndTest {

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "e2e_slots", timeoutTicks = 260)
    public void slotsEndToEndFlow(GameTestHelper test) {
        BlockPos relPos = new BlockPos(2, 1, 2);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.SLOTS));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(1000);
        ServerPlayer player = spawnWithBalance(test, relPos, starting);

        final int[] step = {0};
        final long[] lastActionTick = {-10L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick - lastActionTick[0] < 3) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(player);
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        test.assertTrue(snap != null, "Slots snapshot available");
                        test.assertTrue(snap.table().lines().stream()
                                        .anyMatch(l -> l.key().equals("casino.cobbleroyale.slots.rule")),
                                "Slots snapshot transmits server paytable rules");
                        table.onAction(player, act(snap, "join", "", ""));
                        step[0] = 1;
                        lastActionTick[0] = tick;
                    }
                    case 1 -> {
                        test.assertTrue(player.isPassenger(), "Player seated at slots");
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        table.onAction(player, act(snap, "bet", "50", ""));
                        step[0] = 2;
                        lastActionTick[0] = tick;
                    }
                    case 2 -> {
                        if (table.visualPhase() == 2) {
                            GrandVisualState visual = table.visualState();
                            int grid = visual.intField("grid_packed", -1);
                            test.assertTrue(SlotGame.isPackedGrid(grid) && grid == visual.visualResult(),
                                    "Slots result exposes the same server grid to both renderers");
                            int mask = visual.intField(GrandVisualState.SLOTS_WINNING_LINE_MASK, -1);
                            test.assertTrue(mask >= 0 && mask <= 0b11111, "Slots result exposes the paid line mask");
                            test.assertTrue(Integer.bitCount(mask) == visual.intField("winning_lines", -1),
                                    "Slots mask contains each paid line");
                            BigInteger after = runtime.economy().balance(player);
                            test.assertTrue(after.compareTo(starting.subtract(BigInteger.valueOf(50))) >= 0,
                                    "Slots balance cannot drop below starting - wager");
                            cleanupPlayer(test, player);
                            test.succeed();
                        }
                    }
                }
            } catch (RuntimeException ex) {
                cleanupPlayer(test, player);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "e2e_blackjack", timeoutTicks = 260)
    public void blackjackEndToEndFlow(GameTestHelper test) {
        BlockPos relPos = new BlockPos(2, 1, 2);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.BLACKJACK));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(1000);
        ServerPlayer player = spawnWithBalance(test, relPos, starting);

        final int[] step = {0};
        final long[] lastActionTick = {-10L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick - lastActionTick[0] < 3) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(player);
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        table.onAction(player, act(snap, "join", "", ""));
                        step[0] = 1;
                        lastActionTick[0] = tick;
                    }
                    case 1 -> {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        table.onAction(player, act(snap, "bet", "100", ""));
                        step[0] = 2;
                        lastActionTick[0] = tick;
                    }
                    case 2 -> {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        // Verify no educational tutor lines are ever emitted
                        test.assertTrue(snap.table().lines().stream()
                                        .noneMatch(l -> l.key().startsWith("casino.cobbleroyale.edu.")),
                                "Blackjack must never emit educational lines");
                        if (table.visualPhase() == 2) {
                            // Player or dealer natural 21 finished immediately
                            BigInteger after = runtime.economy().balance(player);
                            test.assertTrue(after.compareTo(starting.subtract(BigInteger.valueOf(100))) >= 0
                                            && after.compareTo(starting.add(BigInteger.valueOf(150))) <= 0,
                                    "Immediate natural 21 settlement within legal [-wager, +1.5x] range");
                            cleanupPlayer(test, player);
                            test.succeed();
                        } else if (hasControl(snap, "stand")) {
                            test.assertTrue(snap.cards().own().size() >= 2, "Player received 2 cards");
                            test.assertTrue(snap.cards().hiddenDealerCard(), "Dealer hole card remains hidden");
                            table.onAction(player, act(snap, "stand", "", ""));
                            step[0] = 3;
                            lastActionTick[0] = tick;
                        }
                    }
                    case 3 -> {
                        if (table.visualPhase() == 2) {
                            TableVisualSnapshot snap = table.snapshotFor(player);
                            test.assertFalse(snap.cards().hiddenDealerCard(), "Dealer hole card revealed at showdown");
                            BigInteger after = runtime.economy().balance(player);
                            test.assertTrue(after.compareTo(starting.subtract(BigInteger.valueOf(100))) >= 0,
                                    "Blackjack balance valid after settlement");
                            cleanupPlayer(test, player);
                            test.succeed();
                        }
                    }
                }
            } catch (RuntimeException ex) {
                cleanupPlayer(test, player);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "e2e_euro_roulette", timeoutTicks = 900)
    public void europeanRouletteEndToEndFlow(GameTestHelper test) {
        runRouletteEndToEnd(test, false, "straight:0", "outside:red");
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "e2e_amer_roulette", timeoutTicks = 900)
    public void americanRouletteEndToEndFlow(GameTestHelper test) {
        runRouletteEndToEnd(test, true, "straight:37", "outside:black");
    }

    private static void runRouletteEndToEnd(GameTestHelper test, boolean american, String insideBet, String outsideBet) {
        BlockPos origin = new BlockPos(6, 1, 3);
        GrandRouletteBlock block = CasinoBlocks.grandRoulette(american);
        test.setBlock(origin, block.defaultBlockState()
                .setValue(GrandRouletteBlock.FACING, Direction.NORTH)
                .setValue(GrandRouletteBlock.PART, GrandRoulettePart.WHEEL_FL));
        block.placeMultiblockParts(test.getLevel(), test.absolutePos(origin), Direction.NORTH);
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(origin);
        BigInteger starting = BigInteger.valueOf(2000);
        ServerPlayer player = spawnWithBalance(test, origin, starting);

        final int[] step = {0};
        final long[] lastActionTick = {-10L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick - lastActionTick[0] < 3) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(player, 0);
                        test.assertTrue(player.isPassenger(), "Seated on grand roulette stool");
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        table.onAction(player, act(snap, "roulette_bet", "50", insideBet));
                        step[0] = 1;
                        lastActionTick[0] = tick;
                    }
                    case 1 -> {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        table.onAction(player, act(snap, "roulette_bet", "50", outsideBet));
                        step[0] = 2;
                        lastActionTick[0] = tick;
                    }
                    case 2 -> {
                        if (table.visualPhase() == 2) {
                            int result = table.visualResult();
                            int maxPocket = american ? 37 : 36;
                            test.assertTrue(result >= 0 && result <= maxPocket,
                                    "Winning pocket in valid range 0.." + maxPocket + ": " + result);
                            test.assertFalse(table.rouletteHistory().isEmpty(), "Roulette history recorded");
                            test.assertValueEqual(table.rouletteHistory().getFirst(), result,
                                    "History top matches server winning pocket");
                            BigInteger after = runtime.economy().balance(player);
                            test.assertTrue(after.compareTo(starting.subtract(BigInteger.valueOf(100))) >= 0,
                                    "Balance consistent after roulette settlement");
                            cleanupPlayer(test, player);
                            test.succeed();
                        }
                    }
                }
            } catch (RuntimeException ex) {
                cleanupPlayer(test, player);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "e2e_poker_mp", timeoutTicks = 300)
    public void pokerMultiplayerCardPrivacyAndTurnEnforcement(GameTestHelper test) {
        runHeadsUp(test, false);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "e2e_poker_partial_funding", timeoutTicks = 300)
    public void pokerRefundsFundedSeatWhenOpponentCannotFund(GameTestHelper test) {
        runHeadsUp(test, true);
    }

    private void runHeadsUp(GameTestHelper test, boolean insufficientOpponentBalance) {
        BlockPos relPos = new BlockPos(3, 1, 3);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.POKER));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(1000);
        BigInteger opponentStarting = insufficientOpponentBalance ? BigInteger.valueOf(50) : starting;
        ServerPlayer playerA = spawnWithBalance(test, relPos, starting);
        ServerPlayer playerB = spawnWithBalance(test, relPos, opponentStarting);
        test.assertFalse(playerA.getUUID().equals(playerB.getUUID()), "Multiplayer players have distinct UUIDs");

        final int[] step = {0};
        final long[] lastActionTick = {-10L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick - lastActionTick[0] < 3) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(playerA);
                        table.interact(playerB);
                        TableVisualSnapshot snapA = table.snapshotFor(playerA);
                        table.onAction(playerA, act(snapA, "join", "", ""));
                        step[0] = 1;
                        lastActionTick[0] = tick;
                    }
                    case 1 -> {
                        // Switch to 1v1 mode so playerB can join
                        TableVisualSnapshot snapA = table.snapshotFor(playerA);
                        table.onAction(playerA, act(snapA, "poker_mode_1v1", "", ""));
                        step[0] = 2;
                        lastActionTick[0] = tick;
                    }
                    case 2 -> {
                        TableVisualSnapshot snapB = table.snapshotFor(playerB);
                        table.onAction(playerB, act(snapB, "join", "", ""));
                        step[0] = 3;
                        lastActionTick[0] = tick;
                    }
                    case 3 -> {
                        test.assertTrue(playerA.isPassenger() && playerB.isPassenger(), "Both players seated at poker");
                        TableVisualSnapshot snapA = table.snapshotFor(playerA);
                        table.onAction(playerA, act(snapA, "bet", "200", ""));
                        // Re-read fresh revision for playerB after playerA's bet advanced table revision
                        TableVisualSnapshot snapB = table.snapshotFor(playerB);
                        table.onAction(playerB, act(snapB, "bet", "200", ""));
                        step[0] = 4;
                        lastActionTick[0] = tick;
                    }
                    case 4 -> {
                        TableVisualSnapshot snapA = table.snapshotFor(playerA);
                        TableVisualSnapshot snapB = table.snapshotFor(playerB);
                        if (insufficientOpponentBalance) {
                            test.assertTrue(snapA.cards().own().isEmpty() && snapB.cards().own().isEmpty(),
                                    "A partially funded heads-up round must not deal");
                            if (!hasLine(snapA, "phase.lobby")
                                    || ((PlayerWitness) playerA).cobbleroyale$getWitness().equals(PlayerWitness.Witness.NONE)
                                    || !runtime.economy().balance(playerA).equals(starting)) {
                                return;
                            }
                            test.assertValueEqual(runtime.economy().balance(playerB), opponentStarting,
                                    "Rejected funding leaves the second wallet intact");
                            GrandFundedValidationGameTest.verifyDatWitnessAndBalance(
                                    test, test.getLevel().getServer(), playerA.getUUID(), starting);
                            cleanupPlayer(test, playerA);
                            cleanupPlayer(test, playerB);
                            test.succeed();
                            return;
                        }
                        if (snapA.cards().own().size() == 2 && snapB.cards().own().size() == 2) {
                            // Verify card privacy: each player sees ONLY their own 2 hole cards, never opponent's
                            long aRevealedLines = snapA.table().lines().stream()
                                    .filter(l -> l.key().equals("casino.cobbleroyale.poker.cards")).count();
                            long bRevealedLines = snapB.table().lines().stream()
                                    .filter(l -> l.key().equals("casino.cobbleroyale.poker.cards")).count();
                            test.assertValueEqual((int) aRevealedLines, 1, "Player A sees only 1 hole-card set (their own)");
                            test.assertValueEqual((int) bRevealedLines, 1, "Player B sees only 1 hole-card set (their own)");
                            test.assertFalse(snapA.cards().own().equals(snapB.cards().own()),
                                    "Distinct dealt hole cards cannot match");

                            // Identify who has turn vs who is out of turn
                            boolean aHasTurn = hasControl(snapA, "fold");
                            boolean bHasTurn = hasControl(snapB, "fold");
                            test.assertTrue(aHasTurn ^ bHasTurn, "Exactly one player holds the active turn");

                            ServerPlayer outOfTurn = aHasTurn ? playerB : playerA;
                            TableVisualSnapshot outSnap = aHasTurn ? snapB : snapA;
                            long revBefore = outSnap.table().revision();
                            // Attempt illegal out-of-turn fold — must be rejected without ending round
                            table.onAction(outOfTurn, act(outSnap, "fold", "", ""));
                            test.assertValueEqual(table.visualPhase(), 1, "Out-of-turn action cannot finish round");
                            test.assertValueEqual(table.snapshotFor(outOfTurn).table().revision(), revBefore,
                                    "Out-of-turn action did not mutate round revision");

                            step[0] = 5;
                            lastActionTick[0] = tick;
                        }
                    }
                    case 5 -> {
                        // Active player folds cleanly -> hand finishes and chips are conserved
                        TableVisualSnapshot snapA = table.snapshotFor(playerA);
                        TableVisualSnapshot snapB = table.snapshotFor(playerB);
                        ServerPlayer acting = hasControl(snapA, "fold") ? playerA : playerB;
                        TableVisualSnapshot actingSnap = acting == playerA ? snapA : snapB;
                        table.onAction(acting, act(actingSnap, "fold", "", ""));
                        step[0] = 6;
                        lastActionTick[0] = tick;
                    }
                    case 6 -> {
                        if (table.visualPhase() == 2) {
                            runtime.economy().tick();
                            BigInteger balA = runtime.economy().balance(playerA);
                            BigInteger balB = runtime.economy().balance(playerB);
                            if (balA.add(balB).equals(starting.multiply(BigInteger.TWO))) {
                                cleanupPlayer(test, playerA);
                                cleanupPlayer(test, playerB);
                                test.succeed();
                            }
                        }
                    }
                }
            } catch (RuntimeException ex) {
                cleanupPlayer(test, playerA);
                cleanupPlayer(test, playerB);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "e2e_insufficient", timeoutTicks = 200)
    public void insufficientFundsRejectedWithoutBalanceCorruption(GameTestHelper test) {
        BlockPos relPos = new BlockPos(2, 1, 2);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.SLOTS));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(50);
        ServerPlayer player = spawnWithBalance(test, relPos, starting);

        final int[] step = {0};
        final long[] lastActionTick = {-10L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick - lastActionTick[0] < 3) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(player);
                        table.onAction(player, act(table.snapshotFor(player), "join", "", ""));
                        step[0] = 1;
                        lastActionTick[0] = tick;
                    }
                    case 1 -> {
                        table.onAction(player, act(table.snapshotFor(player), "bet", "500", ""));
                        step[0] = 2;
                        lastActionTick[0] = tick;
                    }
                    case 2 -> {
                        if (tick - lastActionTick[0] >= 30) {
                            test.assertValueEqual(table.visualPhase(), 0,
                                    "Insufficient-funds bet returned table to idle lobby");
                            test.assertValueEqual(runtime.economy().balance(player), starting,
                                    "Player balance completely untouched after rejected wager");
                            cleanupPlayer(test, player);
                            test.succeed();
                        }
                    }
                }
            } catch (RuntimeException ex) {
                cleanupPlayer(test, player);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "e2e_practice_reload", timeoutTicks = 200)
    public void practiceModePreservedAcrossReload(GameTestHelper test) {
        BlockPos relPos = new BlockPos(2, 1, 2);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.SLOTS));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(25);
        ServerPlayer player = spawnWithBalance(test, relPos, starting);

        final int[] step = {0};
        final long[] lastActionTick = {-10L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick - lastActionTick[0] < 3) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(player);
                        table.onAction(player, act(table.snapshotFor(player), "join", "", ""));
                        step[0] = 1;
                        lastActionTick[0] = tick;
                    }
                    case 1 -> {
                        table.onAction(player, act(table.snapshotFor(player), "practice_toggle", "", ""));
                        test.assertTrue(table.practiceMode(), "Practice mode toggled ON on block entity");
                        CompoundTag saved = table.saveWithoutMetadata(test.getLevel().registryAccess());
                        test.assertTrue(saved.getBoolean("PracticeMode"), "PracticeMode persisted in block entity NBT");

                        // Simulate chunk/world reload into fresh CasinoBlockEntity
                        CasinoBlockEntity reloaded = new CasinoBlockEntity(table.getBlockPos(), table.getBlockState());
                        reloaded.loadWithComponents(saved, test.getLevel().registryAccess());
                        test.assertTrue(reloaded.practiceMode(), "PracticeMode restored after reload");

                        step[0] = 2;
                        lastActionTick[0] = tick;
                    }
                    case 2 -> {
                        // Place a 500-chip practice wager (above real balance 25!) after rate-limit cooldown
                        table.onAction(player, act(table.snapshotFor(player), "bet", "500", ""));
                        step[0] = 3;
                        lastActionTick[0] = tick;
                    }
                    case 3 -> {
                        if (table.visualPhase() == 2) {
                            test.assertValueEqual(runtime.economy().balance(player), starting,
                                    "Practice round never mutates real CobbleDollars balance");
                            cleanupPlayer(test, player);
                            test.succeed();
                        }
                    }
                }
            } catch (RuntimeException ex) {
                cleanupPlayer(test, player);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "e2e_live_mode_reload", timeoutTicks = 600)
    public void practiceBetKeepsItsCurrencyAfterLiveConfigReload(GameTestHelper test) throws IOException {
        BlockPos origin = new BlockPos(6, 1, 3);
        GrandRouletteBlock block = CasinoBlocks.grandRoulette(false);
        test.setBlock(origin, block.defaultBlockState()
                .setValue(GrandRouletteBlock.FACING, Direction.NORTH)
                .setValue(GrandRouletteBlock.PART, GrandRoulettePart.WHEEL_FL));
        block.placeMultiblockParts(test.getLevel(), test.absolutePos(origin), Direction.NORTH);
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(origin);
        var server = test.getLevel().getServer();
        CasinoServer runtime = CobbleRoyale.runtime(server);
        Path config = FabricLoader.getInstance().getConfigDir().resolve("cobbleroyale.json");
        String original = Files.readString(config);
        var practice = JsonParser.parseString(original).getAsJsonObject();
        practice.addProperty("demoOnlyMode", true);
        practice.addProperty("bettingTicks", 80);
        BigInteger starting = BigInteger.valueOf(1_000);

        ServerPlayer player = spawnWithBalance(test, origin, starting);
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(runtime.canWager(), "Funded configuration and economy are ready"))
                .thenExecute(() -> reloadFixture(runtime, server, config, practice.toString()))
                .thenWaitUntil(() -> test.assertTrue(runtime.config().demoOnlyMode(), "Demo configuration loaded"))
                .thenExecute(() -> {
                    try {
                        table.interact(player, 0);
                        table.onAction(player, act(table.snapshotFor(player), "roulette_bet", "50", "outside:red"));
                        test.assertTrue(hasLine(table.snapshotFor(player), "phase.betting"), "Practice wager accepted");
                    } finally {
                        reloadFixture(runtime, server, config, original);
                    }
                })
                .thenWaitUntil(() -> test.assertTrue(runtime.canWager(), "Restored configuration loaded"))
                .thenExecute(() -> {
                    TableVisualSnapshot snapshot = table.snapshotFor(player);
                    test.assertTrue(hasLine(snapshot, "phase.betting"), "Reload completed while bets were still open");
                    test.assertTrue(hasLine(snapshot, "practice.active"), "The accepted wager remains in practice");
                })
                .thenWaitUntil(() -> test.assertValueEqual(table.visualPhase(), 2, "Practice spin showed its result"))
                .thenExecute(() -> test.assertValueEqual(runtime.economy().balance(player), starting,
                        "Finishing the practice spin preserves the persistent wallet"))
                .thenWaitUntil(() -> test.assertValueEqual(table.visualPhase(), 0, "Next roulette lobby opened"))
                .thenExecute(() -> {
                    try {
                        test.assertFalse(hasLine(table.snapshotFor(player), "practice.active"),
                                "The next round uses the restored configuration");
                    } finally {
                        cleanupPlayer(test, player);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void legacyMainWorldNbtLoadsCleanlyWithoutLoss(GameTestHelper test) {
        BlockPos pos = new BlockPos(2, 1, 2);
        test.setBlock(pos, CasinoBlocks.block(GameKind.EUROPEAN_ROULETTE));
        CasinoBlockEntity original = (CasinoBlockEntity) test.getBlockEntity(pos);

        // Construct a legacy main-branch NBT tag (no PracticeMode key, legacy visual fields + RouletteHistory)
        CompoundTag legacy = new CompoundTag();
        legacy.putInt("VisualPhase", 0);
        legacy.putInt("VisualTicks", 0);
        legacy.putInt("VisualResult", -1);
        legacy.putInt("VisualDuration", 0);
        legacy.putIntArray("RouletteHistory", new int[]{17, 32, 0});

        CasinoBlockEntity upgraded = new CasinoBlockEntity(original.getBlockPos(), original.getBlockState());
        upgraded.loadWithComponents(legacy, test.getLevel().registryAccess());

        test.assertFalse(upgraded.practiceMode(), "Legacy world table defaults to real economy (practiceMode=false)");
        test.assertValueEqual(upgraded.rouletteHistory(), List.of(17, 32, 0),
                "Legacy roulette history preserved on upgrade");
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "e2e_destroy", timeoutTicks = 160)
    public void tableDestructionDismountsAndRefundsSafely(GameTestHelper test) {
        BlockPos relPos = new BlockPos(2, 1, 2);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.EUROPEAN_ROULETTE));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(500);
        ServerPlayer player = spawnWithBalance(test, relPos, starting);

        final int[] step = {0};
        final long[] lastActionTick = {-10L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick - lastActionTick[0] < 3) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(player);
                        table.onAction(player, act(table.snapshotFor(player), "join", "", ""));
                        step[0] = 1;
                        lastActionTick[0] = tick;
                    }
                    case 1 -> {
                        table.onAction(player, act(table.snapshotFor(player), "roulette_bet", "100", "outside:red"));
                        step[0] = 2;
                        lastActionTick[0] = tick;
                    }
                    case 2 -> {
                        // Destroy table while player is seated with active bets
                        test.setBlock(relPos, Blocks.AIR);
                        test.assertFalse(player.isPassenger(), "Destroying table dismounts seated player cleanly");
                        test.assertValueEqual(runtime.economy().balance(player), starting,
                                "Player funds preserved when table is destroyed during betting");
                        cleanupPlayer(test, player);
                        test.succeed();
                    }
                }
            } catch (RuntimeException ex) {
                cleanupPlayer(test, player);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void decorativeFurniturePlacementCollisionSeatingAndLighting(GameTestHelper test) {
        int x = 1;
        for (CasinoDecorBlock.DecorKind kind : CasinoDecorBlock.DecorKind.values()) {
            BlockPos pos = new BlockPos(x++, 1, 1);
            CasinoDecorBlock block = CasinoBlocks.decor(kind);
            ResourceLocation id = CobbleRoyale.id(kind.id());
            test.assertValueEqual(BuiltInRegistries.BLOCK.getKey(block), id, "Decor block ID " + kind.id());
            Item item = BuiltInRegistries.ITEM.get(id);
            test.assertTrue(item instanceof BlockItem bi && bi.getBlock() == block, "Decor BlockItem " + kind.id());

            for (Direction facing : Direction.Plane.HORIZONTAL) {
                BlockState state = block.defaultBlockState().setValue(CasinoDecorBlock.FACING, facing);
                test.setBlock(pos, state);
                test.assertTrue(test.getLevel().getBlockEntity(test.absolutePos(pos)) == null,
                        "Decor furniture allocates zero BlockEntities: " + kind.id());
                VoxelShape shape = state.getCollisionShape(test.getLevel(), test.absolutePos(pos));
                test.assertFalse(shape.isEmpty(), "Decor collision shape non-empty: " + kind.id());
                var b = shape.bounds();
                test.assertTrue(b.minX >= 0 && b.maxX <= 1 && b.minY >= 0 && b.maxY <= 1
                                && b.minZ >= 0 && b.maxZ <= 1,
                        "Decor collision within block bounds: " + kind.id() + " facing " + facing);
            }
            if (kind == CasinoDecorBlock.DecorKind.ART_DECO_LAMP) {
                BlockState lampState = block.defaultBlockState();
                test.assertValueEqual(lampState.getLightEmission(), 14, "Art Deco lamp emits warm casino light (14)");
            }
        }

        // Verify right-clicking velvet chair seats player cleanly and breaking chair dismounts them
        BlockPos chairRel = new BlockPos(1, 1, 3);
        test.setBlock(chairRel, CasinoBlocks.decor(CasinoDecorBlock.DecorKind.VELVET_CHAIR)
                .defaultBlockState().setValue(CasinoDecorBlock.FACING, Direction.SOUTH));
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        try {
            BlockPos chairAbs = test.absolutePos(chairRel);
            player.teleportTo(chairAbs.getX() + 0.5, chairAbs.getY(), chairAbs.getZ() + 1.5);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(chairAbs), Direction.UP, chairAbs, false);
            test.getLevel().getBlockState(chairAbs).useWithoutItem(test.getLevel(), player, hit);
            test.assertTrue(player.isPassenger(), "Right-clicking velvet chair mounts player");
            test.setBlock(chairRel, Blocks.AIR);
            test.assertFalse(player.isPassenger(), "Breaking velvet chair dismounts seated player");
        } finally {
            cleanupPlayer(test, player);
        }
        test.succeed();
    }

    private static ServerPlayer spawnWithBalance(GameTestHelper test, BlockPos nearRelPos, BigInteger balance) {
        MinecraftServer server = test.getLevel().getServer();
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        BlockPos abs = test.absolutePos(nearRelPos);
        player.teleportTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 1.5);
        CompoundTag tag = player.saveWithoutId(new CompoundTag());
        tag.putString("CobbleDollars", balance.toString());
        player.load(tag);
        server.getPlayerList().saveAll();
        return player;
    }

    private static void cleanupPlayer(GameTestHelper test, ServerPlayer player) {
        if (player.isPassenger()) {
            player.stopRiding();
        }
        test.getLevel().getServer().getPlayerList().remove(player);
    }

    private static TableAction act(TableVisualSnapshot snap, String action, String amount, String option) {
        return new TableAction(snap.table().pos(), snap.table().revision(), action, amount, option);
    }

    private static boolean hasControl(TableVisualSnapshot snap, String actionId) {
        return snap.table().controls().stream().anyMatch(c -> c.action().equals(actionId));
    }

    private static boolean hasLine(TableVisualSnapshot snapshot, String key) {
        return snapshot.table().lines().stream().anyMatch(line -> line.key().equals("casino.cobbleroyale." + key));
    }

    private static void reloadFixture(CasinoServer runtime, MinecraftServer server, Path path, String json) {
        try {
            Files.writeString(path, json);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        runtime.reload(server.createCommandSourceStack());
    }
}
