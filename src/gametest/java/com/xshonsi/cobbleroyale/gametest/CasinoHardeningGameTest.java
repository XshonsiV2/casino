package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.GrandRouletteBlock;
import com.xshonsi.cobbleroyale.mc.block.GrandRoulettePart;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

import java.math.BigInteger;
import java.util.List;

/**
 * Hardening GameTests covering piston protection, corrupted NBT sanitization,
 * betting leave cleanup, disconnect turn resolution, cross-table double-seat prevention,
 * action spam rate limiting, and admin diagnostics.
 */
@SuppressWarnings("removal")
public final class CasinoHardeningGameTest {

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void pistonCannotPushCompactOrGrandRouletteBlocks(GameTestHelper test) {
        for (GameKind kind : GameKind.values()) {
            BlockState state = CasinoBlocks.block(kind).defaultBlockState();
            test.assertValueEqual(state.getPistonPushReaction(), PushReaction.BLOCK,
                    "Compact table must resist pistons: " + kind.id());
        }
        for (boolean american : new boolean[]{false, true}) {
            GrandRouletteBlock grand = CasinoBlocks.grandRoulette(american);
            for (GrandRoulettePart part : GrandRoulettePart.values()) {
                BlockState state = grand.defaultBlockState().setValue(GrandRouletteBlock.PART, part);
                test.assertValueEqual(state.getPistonPushReaction(), PushReaction.BLOCK,
                        "Grand roulette part must resist pistons: " + part);
            }
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void corruptNbtBoundsAreSanitizedOnLoad(GameTestHelper test) {
        BlockPos pos = new BlockPos(2, 1, 2);
        test.setBlock(pos, CasinoBlocks.block(GameKind.EUROPEAN_ROULETTE));
        CasinoBlockEntity original = (CasinoBlockEntity) test.getBlockEntity(pos);

        CompoundTag corrupt = new CompoundTag();
        corrupt.putInt("VisualPhase", 99);
        corrupt.putInt("VisualTicks", -500);
        corrupt.putInt("VisualDuration", 999_999);
        // 15 entries including invalid -1, 37 (00 on European!), and 99
        corrupt.putIntArray("RouletteHistory", new int[]{-1, 37, 0, 17, 32, 99, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12});

        ListTag chips = new ListTag();
        CompoundTag badChip = new CompoundTag();
        badChip.putString("Id", "invalid:zone");
        badChip.putInt("Color", 0);
        badChip.putString("Amount", "100");
        chips.add(badChip);
        CompoundTag goodChip = new CompoundTag();
        goodChip.putString("Id", "straight:17");
        goodChip.putInt("Color", 99);
        goodChip.putString("Amount", "50");
        chips.add(goodChip);
        corrupt.put("RouletteChips", chips);

        CasinoBlockEntity loaded = new CasinoBlockEntity(original.getBlockPos(), original.getBlockState());
        loaded.loadWithComponents(corrupt, test.getLevel().registryAccess());

        test.assertValueEqual(loaded.visualPhase(), 2, "VisualPhase clamped to max 2");
        test.assertValueEqual(loaded.visualTicks(), 0, "VisualTicks clamped to min 0");
        test.assertValueEqual(loaded.visualDuration(), 12_000, "VisualDuration clamped to max 12000");
        test.assertValueEqual(loaded.rouletteHistory().size(), 12, "RouletteHistory capped to 12");
        test.assertFalse(loaded.rouletteHistory().contains(37), "European table filters out 00 (37)");
        test.assertFalse(loaded.rouletteHistory().contains(-1), "Negative pocket filtered out");
        test.assertValueEqual(loaded.rouletteChips().size(), 1, "Invalid bet ID chip filtered out");
        test.assertValueEqual(loaded.rouletteChips().getFirst().colorIndex(), 15, "Chip color clamped to 15");
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "harden_leave_betting", timeoutTicks = 120)
    public void leavingDuringRouletteBettingCancelsUnfundedStakeAndResetsLobby(GameTestHelper test) {
        BlockPos relPos = new BlockPos(2, 1, 2);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.EUROPEAN_ROULETTE));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(500);
        ServerPlayer player = spawnWithBalance(test, relPos, starting);

        final int[] step = {0};
        final long[] lastTick = {-10L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick - lastTick[0] < 3) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(player);
                        table.onAction(player, act(table.snapshotFor(player), "join", "", ""));
                        step[0] = 1;
                        lastTick[0] = tick;
                    }
                    case 1 -> {
                        table.onAction(player, act(table.snapshotFor(player), "roulette_bet", "100", "outside:red"));
                        test.assertValueEqual(table.rouletteChips().size(), 1, "World chip displayed while betting");
                        step[0] = 2;
                        lastTick[0] = tick;
                    }
                    case 2 -> {
                        table.onAction(player, act(table.snapshotFor(player), "leave", "", ""));
                        test.assertFalse(player.isPassenger(), "Player unseated on leave");
                        test.assertTrue(table.rouletteChips().isEmpty(), "World chips immediately cleared on leave");
                        TableVisualSnapshot after = table.snapshotFor(player);
                        test.assertTrue(after.table().lines().stream()
                                        .anyMatch(l -> l.key().equals("casino.cobbleroyale.phase.lobby")),
                                "Table returned to LOBBY immediately when last bettor left");
                        test.assertValueEqual(runtime.economy().balance(player), starting, "Balance untouched");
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

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "harden_disconnect_poker", timeoutTicks = 260)
    public void disconnectDuringActivePokerResolvesTurnWithoutBlockingTable(GameTestHelper test) {
        BlockPos relPos = new BlockPos(3, 1, 3);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.POKER));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(1000);
        ServerPlayer playerA = spawnWithBalance(test, relPos, starting);
        ServerPlayer playerB = spawnWithBalance(test, relPos, starting);

        final int[] step = {0};
        final long[] lastTick = {-10L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick - lastTick[0] < 3) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(playerA);
                        table.interact(playerB);
                        table.onAction(playerA, act(table.snapshotFor(playerA), "join", "", ""));
                        step[0] = 1;
                        lastTick[0] = tick;
                    }
                    case 1 -> {
                        table.onAction(playerA, act(table.snapshotFor(playerA), "poker_mode_1v1", "", ""));
                        step[0] = 2;
                        lastTick[0] = tick;
                    }
                    case 2 -> {
                        table.onAction(playerB, act(table.snapshotFor(playerB), "join", "", ""));
                        step[0] = 3;
                        lastTick[0] = tick;
                    }
                    case 3 -> {
                        table.onAction(playerA, act(table.snapshotFor(playerA), "bet", "200", ""));
                        table.onAction(playerB, act(table.snapshotFor(playerB), "bet", "200", ""));
                        step[0] = 4;
                        lastTick[0] = tick;
                    }
                    case 4 -> {
                        TableVisualSnapshot snapA = table.snapshotFor(playerA);
                        TableVisualSnapshot snapB = table.snapshotFor(playerB);
                        if (snapA.cards().own().size() == 2 && snapB.cards().own().size() == 2) {
                            // Disconnect whoever currently holds the turn
                            ServerPlayer acting = hasControl(snapA, "fold") ? playerA : playerB;
                            runtime.onPlayerLeave(acting.getUUID());
                            test.assertFalse(acting.isPassenger(), "Disconnected player immediately unseated");
                            step[0] = 5;
                            lastTick[0] = tick;
                        }
                    }
                    case 5 -> {
                        // Table must resolve the absent player's turn via timeout quickly and settle
                        if (table.visualPhase() == 2) {
                            runtime.economy().tick();
                            BigInteger sum = runtime.economy().balance(playerA).add(runtime.economy().balance(playerB));
                            if (sum.equals(starting.multiply(BigInteger.TWO))) {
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

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "harden_double_seat", timeoutTicks = 120)
    public void playerCannotDoubleSeatAcrossTwoTablesSimultaneously(GameTestHelper test) {
        BlockPos posA = new BlockPos(2, 1, 2);
        BlockPos posB = new BlockPos(5, 1, 2);
        test.setBlock(posA, CasinoBlocks.block(GameKind.BLACKJACK));
        test.setBlock(posB, CasinoBlocks.block(GameKind.POKER));
        CasinoBlockEntity tableA = (CasinoBlockEntity) test.getBlockEntity(posA);
        CasinoBlockEntity tableB = (CasinoBlockEntity) test.getBlockEntity(posB);
        ServerPlayer player = spawnWithBalance(test, posA, BigInteger.valueOf(500));

        try {
            tableA.interact(player);
            tableA.onAction(player, act(tableA.snapshotFor(player), "join", "", ""));
            test.assertTrue(player.isPassenger(), "Seated at table A");
            var seatA = player.getVehicle();

            tableB.interact(player);
            tableB.onAction(player, act(tableB.snapshotFor(player), "join", "", ""));
            test.assertTrue(player.isPassenger(), "Seated at table B");
            test.assertFalse(player.getVehicle() == seatA, "Player moved from seat A to seat B");
            test.assertTrue(seatA.isRemoved(), "Previous seat entity discarded");

            // Table A no longer lists player as seated
            TableVisualSnapshot snapA = tableA.snapshotFor(player);
            test.assertTrue(snapA.table().lines().stream()
                            .anyMatch(l -> l.key().equals("casino.cobbleroyale.table.seats")
                                    && l.args().getFirst().equals("0")),
                    "Table A seat count dropped to 0");
        } finally {
            cleanupPlayer(test, player);
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "harden_rate_limit", timeoutTicks = 120)
    public void rapidActionSpamIsRateLimitedWithoutCorruptingState(GameTestHelper test) {
        BlockPos relPos = new BlockPos(2, 1, 2);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.EUROPEAN_ROULETTE));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        ServerPlayer player = spawnWithBalance(test, relPos, BigInteger.valueOf(10_000));

        final int[] step = {0};
        final long[] lastTick = {-10L};
        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick - lastTick[0] < 3) {
                return;
            }
            try {
                if (step[0] == 0) {
                    table.interact(player);
                    table.onAction(player, act(table.snapshotFor(player), "join", "", ""));
                    step[0] = 1;
                    lastTick[0] = tick;
                } else if (step[0] == 1) {
                    // Burst 10 roulette bets on the exact same tick -> only the first may apply!
                    for (int i = 0; i < 10; i++) {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        table.onAction(player, act(snap, "roulette_bet", "10", "outside:red"));
                    }
                    test.assertValueEqual(table.rouletteChips().size(), 1, "Single chip zone created");
                    test.assertValueEqual(table.rouletteChips().getFirst().amount(), BigInteger.TEN,
                            "Rate limiter blocked 9 same-tick duplicate spam bets");
                    cleanupPlayer(test, player);
                    test.succeed();
                }
            } catch (RuntimeException ex) {
                cleanupPlayer(test, player);
                throw ex;
            }
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "harden_diagnostics", timeoutTicks = 120)
    public void adminDiagnosticsReportsHealthyTablesAndEconomyState(GameTestHelper test) {
        BlockPos relPos = new BlockPos(2, 1, 2);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.SLOTS));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        ServerPlayer player = spawnWithBalance(test, relPos, BigInteger.valueOf(500));

        test.onEachTick(() -> {
            CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            try {
                table.interact(player);
                var diag = runtime.diagnostics().join();
                test.assertTrue(diag.registeredTables() >= 1, "Diagnostics counts registered table");
                test.assertValueEqual(diag.stuckTables(), 0, "Zero stuck tables");
                test.assertTrue(diag.economy() != null && diag.economy().journal() != null,
                        "Economy and journal diagnostics populated");
                test.assertValueEqual(runtime.recoverStuckTables(), 0, "Recovery touches zero healthy tables");
            } finally {
                cleanupPlayer(test, player);
            }
            test.succeed();
        });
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
        CasinoServer runtime = CobbleRoyale.runtime(test.getLevel().getServer());
        if (runtime != null) {
            runtime.onPlayerLeave(player.getUUID());
        }
        test.getLevel().getServer().getPlayerList().remove(player);
    }

    private static TableAction act(TableVisualSnapshot snap, String action, String amount, String option) {
        return new TableAction(snap.table().pos(), snap.table().revision(), action, amount, option);
    }

    private static boolean hasControl(TableVisualSnapshot snap, String actionId) {
        return snap.table().controls().stream().anyMatch(c -> c.action().equals(actionId));
    }
}
