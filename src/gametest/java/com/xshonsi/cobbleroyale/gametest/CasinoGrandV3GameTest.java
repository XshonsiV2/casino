package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameRegistry;
import com.xshonsi.cobbleroyale.mc.block.GrandMinigameBlock;
import com.xshonsi.cobbleroyale.mc.block.GrandMinigameGeometry;
import com.xshonsi.cobbleroyale.mc.block.GrandMinigamePartBlock;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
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

/**
 * Prepared headless GameTests for Grand V3 multiblocks, registry, piston safety,
 * atomic placement/rollback, root-only BlockEntity invariant, and NBT sanitization.
 * Compiled statically during V3 engineering; executed only upon explicit owner authorization.
 */
public final class CasinoGrandV3GameTest {

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void registersAllTwelveGrandV3BlocksItemsHandlersAndPistonProtection(GameTestHelper test) {
        for (MinigameId id : MinigameId.values()) {
            GrandMinigameBlock root = MinigameBlocks.rootBlock(id);
            GrandMinigamePartBlock part = MinigameBlocks.partBlock(id);
            test.assertValueEqual(BuiltInRegistries.BLOCK.getKey(root), CobbleRoyale.id(id.rootBlockId()),
                    "Root block ID for " + id.id());
            test.assertValueEqual(BuiltInRegistries.BLOCK.getKey(part), CobbleRoyale.id(id.partBlockId()),
                    "Part block ID for " + id.id());
            Item item = BuiltInRegistries.ITEM.get(CobbleRoyale.id(id.rootBlockId()));
            test.assertTrue(item instanceof BlockItem bi && bi.getBlock() == root,
                    "Expected BlockItem for " + id.rootBlockId());
            test.assertTrue(MinigameRegistry.isRegistered(id), "Handler must be registered: " + id.id());
            test.assertValueEqual(root.defaultBlockState().getPistonPushReaction(), PushReaction.BLOCK,
                    "Root piston protection: " + id.id());
            test.assertValueEqual(part.defaultBlockState().getPistonPushReaction(), PushReaction.BLOCK,
                    "Part piston protection: " + id.id());
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void atomicMultiblockPlacementRootOnlyEntityAndRollback(GameTestHelper test) {
        MinigameId id = MinigameId.HILO; // 4x3x2
        GrandMinigameBlock rootBlock = MinigameBlocks.rootBlock(id);
        GrandMinigamePartBlock partBlock = MinigameBlocks.partBlock(id);
        BlockPos rootRel = new BlockPos(5, 2, 2);
        BlockPos rootAbs = test.absolutePos(rootRel);
        Direction facing = Direction.NORTH;

        // Place an obstruction inside volume -> atomic placement must fail and roll back cleanly
        BlockPos obstacleAbs = rootAbs.offset(GrandMinigameGeometry.localToWorld(2, 1, 1, facing));
        test.getLevel().setBlockAndUpdate(obstacleAbs, Blocks.STONE.defaultBlockState());
        test.assertFalse(rootBlock.canPlaceVolume(test.getLevel(), rootAbs, facing, null),
                "Obstructed volume must reject placement");
        test.getLevel().setBlockAndUpdate(rootAbs, rootBlock.defaultBlockState().setValue(GrandMinigameBlock.FACING, facing));
        test.assertFalse(rootBlock.placeMultiblockParts(test.getLevel(), rootAbs, facing),
                "Partial placement must fail and roll back");
        BlockPos firstPartAbs = rootAbs.offset(GrandMinigameGeometry.localToWorld(1, 0, 0, facing));
        test.assertTrue(test.getLevel().getBlockState(firstPartAbs).isAir(),
                "Rolled-back part must be restored to air");

        // Remove obstacle -> full 4x3x2 placement succeeds with ONLY root holding MinigameBlockEntity
        test.getLevel().setBlockAndUpdate(obstacleAbs, Blocks.AIR.defaultBlockState());
        test.assertTrue(rootBlock.placeMultiblockParts(test.getLevel(), rootAbs, facing),
                "Unobstructed volume must place cleanly");
        test.assertTrue(test.getLevel().getBlockEntity(rootAbs) instanceof MinigameBlockEntity,
                "Root must hold MinigameBlockEntity");
        for (int lx = 0; lx < id.width(); lx++) {
            for (int ly = 0; ly < id.height(); ly++) {
                for (int lz = 0; lz < id.depth(); lz++) {
                    if (lx == 0 && ly == 0 && lz == 0) continue;
                    BlockPos cell = rootAbs.offset(GrandMinigameGeometry.localToWorld(lx, ly, lz, facing));
                    BlockState st = test.getLevel().getBlockState(cell);
                    test.assertTrue(st.is(partBlock), "Expected secondary part at " + lx + "," + ly + "," + lz);
                    test.assertTrue(test.getLevel().getBlockEntity(cell) == null,
                            "Secondary part must NEVER hold a BlockEntity");
                    test.assertValueEqual(partBlock.rootPos(cell, st), rootAbs, "O(1) root recovery");
                }
            }
        }

        // Breaking root clears entire multiblock cleanly
        test.getLevel().setBlockAndUpdate(rootAbs, Blocks.AIR.defaultBlockState());
        test.assertTrue(test.getLevel().getBlockState(firstPartAbs).isAir(),
                "Secondary parts must clear when root is removed");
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
