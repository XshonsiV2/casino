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
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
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
}
