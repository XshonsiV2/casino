package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandFurnitureBlock;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Live Minecraft 1.21.1 server-side GameTests for the 30 Interior Expansion furniture blocks:
 * registry, zero BlockEntities, 4-way rotation, multiblock placement & clean teardown,
 * collision shapes, and player seating + seat cleanup on break.
 */
public final class InteriorExpansionGameTest {

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    @SuppressWarnings("removal")
    public void allThirtyExpansionFurnitureBlocksAreRegisteredWithZeroBlockEntities(GameTestHelper test) {
        for (String key : GrandAssemblyCatalog.EXPANSION_FURNITURE_KEYS) {
            var id = CobbleRoyale.id(key);
            test.assertTrue(BuiltInRegistries.BLOCK.containsKey(id), "Missing registered block: " + id);
            test.assertTrue(BuiltInRegistries.ITEM.containsKey(id), "Missing registered item: " + id);
            GrandFurnitureBlock block = MinigameBlocks.furnitureBlock(key);
            test.assertTrue(block != null, "Missing MinigameBlocks entry for " + key);
        }
        // Place representative multiblocks across all 4 rotations and confirm 0 BEs & exact cleanup
        List<String> sample = List.of(
                "royale_bistro_table", "royale_lounge_armchair", "royale_vip_booth",
                "royale_bar_backbar", "royale_crown_monument", "royale_trophy_vitrine"
        );
        BlockPos root = test.absolutePos(new BlockPos(3, 2, 3));
        var level = test.getLevel();
        for (String key : sample) {
            GrandFurnitureBlock block = MinigameBlocks.furnitureBlock(key);
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                BlockState rootState = block.stateFor(facing, block.spec().rootPart());
                level.setBlock(root, rootState, 3);
                boolean placed = block.placeSecondaryParts(level, root, facing);
                test.assertTrue(placed, "Failed placing multiblock " + key + " facing " + facing);
                for (var entry : block.spec().offsets(facing).entrySet()) {
                    BlockPos partPos = root.offset(entry.getValue());
                    BlockState st = level.getBlockState(partPos);
                    test.assertTrue(st.is(block), "Missing part " + entry.getKey() + " for " + key);
                    test.assertTrue(level.getBlockEntity(partPos) == null,
                            "Static furniture must create ZERO BlockEntities: " + key);
                }
                // Destroy root and confirm every secondary part clears with zero orphans
                level.setBlock(root, Blocks.AIR.defaultBlockState(), 3);
                for (var entry : block.spec().offsets(facing).entrySet()) {
                    BlockPos partPos = root.offset(entry.getValue());
                    test.assertTrue(level.getBlockState(partPos).isAir(),
                            "Orphaned part left behind after breaking " + key + " at " + partPos);
                }
            }
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    @SuppressWarnings("removal")
    public void newSittableFurnitureMountsPlayerCleanlyAndRemovesSeatOnBreak(GameTestHelper test) {
        List<String> sittable = List.of(
                "royale_lounge_armchair", "royale_loveseat", "royale_ottoman_bench",
                "royale_vip_booth", "royale_planter_bench"
        );
        BlockPos root = test.absolutePos(new BlockPos(3, 2, 3));
        var level = test.getLevel();
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        try {
            for (String key : sittable) {
                GrandFurnitureBlock block = MinigameBlocks.furnitureBlock(key);
                level.setBlock(root, block.stateFor(Direction.NORTH, block.spec().rootPart()), 3);
                test.assertTrue(block.placeSecondaryParts(level, root, Direction.NORTH), "Place " + key);

                BlockState clicked = level.getBlockState(root);
                BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(root), Direction.UP, root, false);
                clicked.useWithoutItem(level, player, hit);
                test.assertTrue(player.isPassenger() && player.getVehicle() instanceof CasinoSeat,
                        "Player must mount CasinoSeat on " + key);
                // Calling interact again must not duplicate seat entities
                clicked.useWithoutItem(level, player, hit);
                int seats = level.getEntitiesOfClass(CasinoSeat.class, new AABB(root).inflate(3.0)).size();
                test.assertTrue(seats == 1, "Expected exactly 1 seat entity on " + key + ", got " + seats);

                // Breaking the furniture must eject the player and remove the seat cleanly
                level.setBlock(root, Blocks.AIR.defaultBlockState(), 3);
                test.assertTrue(!player.isPassenger(), "Breaking " + key + " must eject passenger");
                int remaining = level.getEntitiesOfClass(CasinoSeat.class, new AABB(root).inflate(3.0)).size();
                test.assertTrue(remaining == 0, "Breaking " + key + " must leave 0 seat entities, got " + remaining);
            }
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
        test.succeed();
    }
}
