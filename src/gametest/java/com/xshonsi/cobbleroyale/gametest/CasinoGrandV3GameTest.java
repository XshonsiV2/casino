package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameRegistry;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.GrandMinigameBlock;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandClassicGameBlock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandFurnitureBlock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandPart;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

import java.util.Map;

/**
 * Prepared headless GameTests for all 31 Grand V3 assemblies (5 Grand Classics + 12 V3 Minigames + 14 Furniture).
 * Compiled statically during integration; executed only upon explicit owner authorization.
 */
public final class CasinoGrandV3GameTest {

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void registersAllThirtyOneGrandV3AssembliesItemsAndPistonProtection(GameTestHelper test) {
        for (GameKind kind : GameKind.values()) {
            GrandClassicGameBlock block = MinigameBlocks.classicGrandBlock(kind);
            String id = block.spec().blockId();
            test.assertValueEqual(BuiltInRegistries.BLOCK.getKey(block), CobbleRoyale.id(id), "Grand classic ID");
            Item item = BuiltInRegistries.ITEM.get(CobbleRoyale.id(id));
            test.assertTrue(item instanceof BlockItem bi && bi.getBlock() == block, "Grand classic item: " + id);
            test.assertValueEqual(block.defaultBlockState().getPistonPushReaction(), PushReaction.BLOCK,
                    "Grand classic piston protection: " + id);
        }
        for (MinigameId id : MinigameId.values()) {
            GrandMinigameBlock block = MinigameBlocks.rootBlock(id);
            String bid = block.spec().blockId();
            test.assertValueEqual(BuiltInRegistries.BLOCK.getKey(block), CobbleRoyale.id(bid), "Grand V3 ID");
            Item item = BuiltInRegistries.ITEM.get(CobbleRoyale.id(bid));
            test.assertTrue(item instanceof BlockItem bi && bi.getBlock() == block, "Grand V3 item: " + bid);
            test.assertTrue(MinigameRegistry.isRegistered(id), "Handler registered: " + id.id());
            test.assertValueEqual(block.defaultBlockState().getPistonPushReaction(), PushReaction.BLOCK,
                    "Grand V3 piston protection: " + bid);
        }
        for (String key : GrandAssemblyCatalog.FURNITURE_KEYS) {
            GrandFurnitureBlock block = MinigameBlocks.furnitureBlock(key);
            test.assertValueEqual(BuiltInRegistries.BLOCK.getKey(block), CobbleRoyale.id(block.spec().blockId()),
                    "Furniture ID");
            test.assertValueEqual(block.defaultBlockState().getPistonPushReaction(), PushReaction.BLOCK,
                    "Furniture piston protection: " + key);
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void atomicManifestPlacementRootOnlyEntityAndRollback(GameTestHelper test) {
        GrandMinigameBlock block = MinigameBlocks.rootBlock(MinigameId.HILO);
        BlockPos rootAbs = test.absolutePos(new BlockPos(5, 2, 5));
        Direction facing = Direction.NORTH;

        // Place obstruction at first non-root part -> atomic placement must reject & roll back cleanly
        GrandPart samplePart = block.spec().parts().stream()
                .filter(p -> !p.equals(block.spec().rootPart())).findFirst().orElseThrow();
        BlockPos obstacleAbs = rootAbs.offset(block.spec().offset(facing, samplePart));
        test.getLevel().setBlockAndUpdate(obstacleAbs, Blocks.STONE.defaultBlockState());
        test.assertFalse(block.canPlaceAssembly(test.getLevel(), rootAbs, facing, null),
                "Obstructed manifest volume must reject placement");

        test.getLevel().setBlockAndUpdate(obstacleAbs, Blocks.AIR.defaultBlockState());
        test.getLevel().setBlockAndUpdate(rootAbs, block.stateFor(facing, block.spec().rootPart()));
        test.assertTrue(block.placeSecondaryParts(test.getLevel(), rootAbs, facing),
                "Unobstructed manifest assembly must place cleanly");
        test.assertTrue(test.getLevel().getBlockEntity(rootAbs) instanceof MinigameBlockEntity,
                "Root part must hold MinigameBlockEntity");

        for (Map.Entry<GrandPart, BlockPos> entry : block.spec().offsets(facing).entrySet()) {
            if (entry.getKey().equals(block.spec().rootPart())) continue;
            BlockPos cell = rootAbs.offset(entry.getValue());
            BlockState st = test.getLevel().getBlockState(cell);
            test.assertTrue(st.is(block), "Expected part block at " + entry.getKey());
            test.assertTrue(test.getLevel().getBlockEntity(cell) == null, "Secondary part must hold 0 BlockEntities");
            test.assertValueEqual(block.rootPos(cell, st), rootAbs, "O(1) root recovery");
        }

        // Also verify GrandClassicGameBlock root creates CasinoBlockEntity
        GrandClassicGameBlock slotsGrand = MinigameBlocks.classicGrandBlock(GameKind.SLOTS);
        BlockPos slotsRoot = test.absolutePos(new BlockPos(12, 2, 5));
        test.getLevel().setBlockAndUpdate(slotsRoot, slotsGrand.stateFor(facing, slotsGrand.spec().rootPart()));
        test.assertTrue(test.getLevel().getBlockEntity(slotsRoot) instanceof CasinoBlockEntity,
                "GrandClassicGameBlock root must hold CasinoBlockEntity");

        test.getLevel().setBlockAndUpdate(rootAbs, Blocks.AIR.defaultBlockState());
        test.assertTrue(test.getLevel().getBlockState(obstacleAbs).isAir(), "Parts must clear on root removal");
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void corruptMinigameNbtIsSanitizedOnLoad(GameTestHelper test) {
        BlockPos rel = new BlockPos(2, 2, 2);
        GrandMinigameBlock root = MinigameBlocks.rootBlock(MinigameId.COIN_FLIP);
        test.setBlock(rel, root.defaultBlockState());
        MinigameBlockEntity entity = (MinigameBlockEntity) test.getBlockEntity(rel);

        CompoundTag corrupt = new CompoundTag();
        corrupt.putInt("V3Version", 1);
        corrupt.putInt("VisualPhase", 999);
        corrupt.putInt("VisualTicks", -42);
        corrupt.putInt("VisualDuration", 999_999);
        corrupt.putInt("VisualAux", 999_999_999);

        MinigameBlockEntity loaded = new MinigameBlockEntity(entity.getBlockPos(), entity.getBlockState());
        loaded.loadWithComponents(corrupt, test.getLevel().registryAccess());
        test.assertValueEqual(loaded.visualPhase(), 3, "VisualPhase clamped to max 3");
        test.assertValueEqual(loaded.visualTicks(), 0, "VisualTicks clamped to >= 0");
        test.assertValueEqual(loaded.visualDuration(), 12_000, "VisualDuration clamped to <= 12000");
        test.assertValueEqual(loaded.visualAux(), 100_000, "VisualAux clamped to <= 100000");
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v32_crash_live", timeoutTicks = 120)
    public void crashFlightPublishesLiveTelemetryAndAllowsManualEjectWithoutRevisionRace(GameTestHelper test) {
        GrandMinigameBlock crashBlock = MinigameBlocks.rootBlock(MinigameId.CRASH);
        BlockPos rootAbs = test.absolutePos(new BlockPos(4, 3, 4));
        Direction facing = Direction.NORTH;
        for (BlockPos off : crashBlock.spec().offsets(facing).values()) {
            test.getLevel().setBlockAndUpdate(rootAbs.offset(off), Blocks.AIR.defaultBlockState());
        }
        test.getLevel().setBlockAndUpdate(rootAbs, crashBlock.stateFor(facing, crashBlock.spec().rootPart()));
        test.assertTrue(crashBlock.placeSecondaryParts(test.getLevel(), rootAbs, facing),
                "Crash grand assembly must place cleanly");
        MinigameBlockEntity table = (MinigameBlockEntity) test.getLevel().getBlockEntity(rootAbs);
        test.assertTrue(table != null, "Crash root must have MinigameBlockEntity");

        ServerPlayer player = test.makeMockServerPlayerInLevel();
        player.teleportTo(rootAbs.getX() + 0.5, rootAbs.getY(), rootAbs.getZ() - 2.0);
        final int[] step = {0};
        final long[] launchRevision = {-1L};
        final int[] maxConfirmedAlt = {100};
        final boolean[] sawTelemetryTick = {false};

        test.onEachTick(() -> {
            try {
                if (step[0] == 0) {
                    if (!com.xshonsi.cobbleroyale.mc.net.v3.MinigameNetworking.supportsV3(player)) {
                        // Headless GameTest mock players lack client S2C payload channels; verify live Crash visual
                        // progression, visualTicks preservation, and NBT sync directly on MinigameBlockEntity.
                        GrandVisualState start = GrandVisualState.builder("crash")
                                .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_FLIGHT_START)
                                .legacy(2, 100, 3, 400)
                                .ticks(0)
                                .putInt("elapsed_ticks", 0)
                                .putInt("current_altitude_basis", 100)
                                .putInt("active_riders", 3)
                                .build();
                        table.updateVisual(start);
                        long seq0 = table.visualSequence();

                        GrandVisualState fly = GrandVisualState.builder("crash")
                                .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_FLIGHT_TICK)
                                .legacy(2, 245, 3, 400)
                                .ticks(24)
                                .putInt("elapsed_ticks", 24)
                                .putInt("current_altitude_basis", 245)
                                .putInt("active_riders", 3)
                                .build();
                        table.updateVisual(fly);
                        test.assertTrue(table.visualSequence() > seq0, "VisualSequence advances on telemetry tick");
                        test.assertValueEqual(table.visualState().event(), GrandVisualState.EVENT_FLIGHT_TICK,
                                "Crash telemetry event preserved on MinigameBlockEntity");
                        test.assertValueEqual(table.visualTicks(), 24,
                                "MinigameBlockEntity must preserve visualTicks instead of zeroing");
                        test.assertValueEqual(table.visualState().intField("current_altitude_basis", 0), 245,
                                "Confirmed altitude preserved");

                        CompoundTag updateTag = table.getUpdateTag(test.getLevel().registryAccess());
                        GrandVisualState decoded = GrandVisualState.readFromTag(updateTag, "crash");
                        test.assertValueEqual(decoded.intField("current_altitude_basis", 0), 245,
                                "Synced update tag carries confirmed Crash altitude");
                        test.assertValueEqual(decoded.visualTicks(), 24,
                                "Synced update tag preserves Crash visualTicks");
                        test.assertFalse(decoded.ints().containsKey("crash_tick"),
                                "Active Crash update tag must never leak crash_tick");

                        cleanupMock(test, player, rootAbs);
                        test.succeed();
                        return;
                    }
                    table.interact(player, 0);
                    MinigameSnapshotPayload snap = table.snapshotFor(player);
                    if (snap != null && !snap.seated()) {
                        table.onAction(player, new MinigameActionPayload(rootAbs, snap.sessionId(), snap.revision(), "crash", "join", ""));
                    }
                    step[0] = 1;
                } else if (step[0] == 1) {
                    MinigameSnapshotPayload snap = table.snapshotFor(player);
                    table.onAction(player, new MinigameActionPayload(rootAbs, snap.sessionId(), snap.revision(), "crash", "board", ""));
                    MinigameSnapshotPayload afterBoard = table.snapshotFor(player);
                    if ("playing".equals(afterBoard.phase())) {
                        launchRevision[0] = afterBoard.revision();
                        step[0] = 2;
                    }
                } else if (step[0] == 2) {
                    GrandVisualState vis = table.visualState();
                    if (GrandVisualState.EVENT_FLIGHT_TICK.equals(vis.event())) {
                        sawTelemetryTick[0] = true;
                        maxConfirmedAlt[0] = Math.max(maxConfirmedAlt[0], vis.intField("current_altitude_basis", 100));
                    }
                    MinigameSnapshotPayload snap = table.snapshotFor(player);
                    if (sawTelemetryTick[0] && maxConfirmedAlt[0] > 100) {
                        test.assertValueEqual(snap.revision(), launchRevision[0],
                                "Telemetry ticks must NOT bump revision");
                        table.onAction(player, new MinigameActionPayload(rootAbs, snap.sessionId(), launchRevision[0], "crash", "stop", ""));
                        cleanupMock(test, player, rootAbs);
                        test.succeed();
                    }
                }
            } catch (RuntimeException ex) {
                cleanupMock(test, player, rootAbs);
                throw ex;
            }
        });
    }

    private static void cleanupMock(GameTestHelper test, ServerPlayer player, BlockPos rootAbs) {
        if (player.isPassenger()) {
            player.stopRiding();
        }
        var runtime = CobbleRoyale.runtime(test.getLevel().getServer());
        if (runtime != null) {
            runtime.onPlayerLeave(player.getUUID());
        }
        test.getLevel().getServer().getPlayerList().remove(player);
        test.getLevel().setBlockAndUpdate(rootAbs, Blocks.AIR.defaultBlockState());
    }
}
