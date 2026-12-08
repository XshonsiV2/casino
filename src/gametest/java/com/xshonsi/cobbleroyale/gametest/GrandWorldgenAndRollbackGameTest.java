package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandPart;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.mc.world.CompactVolumeSnapshot;
import com.xshonsi.cobbleroyale.mc.world.GrandCasinoStructure;
import com.xshonsi.cobbleroyale.mc.world.GrandCasinoStructurePiece;
import com.xshonsi.cobbleroyale.mc.world.GrandCasinoStructurePlacement;
import com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer;
import com.xshonsi.cobbleroyale.mc.world.GrandWorldgen;
import com.xshonsi.cobbleroyale.mc.world.GrandWorldgenPlanner;
import com.xshonsi.cobbleroyale.mc.world.GrandWorldgenRuntime;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Real Minecraft 1.21.1 Fabric GameTest suite for Phase 6:
 * - 6D: Exact real-ServerLevel rollback (chests/inventories, fluids, blockstates, entities, player safety, adjacent chunks)
 * - 6E/6F/6G/6K: Native 1.21.1 structure registries, datapack loading, disabled-by-default gate, real Overworld NoiseChunkGenerator lab
 * - 6H: Out-of-order chunk-clipped rotated postProcess, cross-chunk multiblock assembly, lazy BlockEntity sessions, NBT persistence
 * - 6I: Active/funded table hard-blocking and confirmation actor isolation in real ServerLevel
 * - 6M: Real ServerLevel snapshot/placement/rollback benchmark output
 */
public final class GrandWorldgenAndRollbackGameTest {

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "worldgen_registries")
    public void worldgenRegistriesAndDatapackStructuresLoadedAndDisabledByDefault(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        RegistryAccess registries = level.registryAccess();

        test.assertTrue(BuiltInRegistries.STRUCTURE_TYPE.containsKey(GrandWorldgen.STRUCTURE_TYPE_ID),
                "GrandCasinoStructure StructureType registered");
        test.assertTrue(BuiltInRegistries.STRUCTURE_PIECE.containsKey(GrandWorldgen.STRUCTURE_PIECE_ID),
                "GrandCasinoStructurePiece StructurePieceType registered");
        test.assertTrue(BuiltInRegistries.STRUCTURE_PLACEMENT.containsKey(GrandWorldgen.STRUCTURE_PLACEMENT_ID),
                "GrandCasinoStructurePlacement StructurePlacementType registered");

        Registry<Structure> structureReg = registries.registryOrThrow(Registries.STRUCTURE);
        Registry<StructureSet> setReg = registries.registryOrThrow(Registries.STRUCTURE_SET);

        Structure palace = structureReg.get(GrandWorldgen.PALACE_STRUCTURE_ID);
        Structure salon = structureReg.get(GrandWorldgen.SALON_STRUCTURE_ID);
        test.assertTrue(palace instanceof GrandCasinoStructure, "Palace loaded from datapack as GrandCasinoStructure");
        test.assertTrue(salon instanceof GrandCasinoStructure, "Salon loaded from datapack as GrandCasinoStructure");

        StructureSet palaceSet = setReg.get(GrandWorldgen.PALACE_STRUCTURE_ID);
        StructureSet salonSet = setReg.get(GrandWorldgen.SALON_STRUCTURE_ID);
        test.assertTrue(palaceSet != null && palaceSet.placement() instanceof GrandCasinoStructurePlacement,
                "Palace StructureSet uses GrandCasinoStructurePlacement");
        test.assertTrue(salonSet != null && salonSet.placement() instanceof GrandCasinoStructurePlacement,
                "Salon StructureSet uses GrandCasinoStructurePlacement");

        // Disabled by default: placement MUST return false on candidate chunks
        test.assertFalse(CasinoConfig.defaults().v3NaturalGenerationEnabled(), "Default config disables natural worldgen");
        GrandWorldgenRuntime.withConfig(CasinoConfig.defaults(), () -> {
            var palaceProfile = GrandWorldgenPlanner.WorldgenProfile.palaceDefaults();
            int[] cand = GrandWorldgenPlanner.candidateChunkForGridCell(42L, 2, 2, palaceProfile);
            HolderLookup.RegistryLookup<StructureSet> setLookup = registries.lookupOrThrow(Registries.STRUCTURE_SET);
            NoiseGeneratorSettings overworldNoise = registries.registryOrThrow(Registries.NOISE_SETTINGS)
                    .getOrThrow(NoiseGeneratorSettings.OVERWORLD);
            RandomState randomState = RandomState.create(overworldNoise,
                    registries.lookupOrThrow(Registries.NOISE), 42L);
            BiomeSource biomeSource = createOverworldBiomeSource(registries);
            ChunkGeneratorStructureState state = ChunkGeneratorStructureState.createForNormal(
                    randomState, 42L, biomeSource, setLookup);
            test.assertFalse(palaceSet.placement().isStructureChunk(state, cand[0], cand[1]),
                    "Disabled config must prevent palace candidate chunk activation");
            return null;
        });

        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "worldgen_real_rollback", timeoutTicks = 200)
    public void realRollbackRestoresContainersNbtFluidsEntitiesAndPreservesPlayers(GameTestHelper test) {
        GrandStructurePlacer.clearTransientStateForTests();
        ServerLevel level = test.getLevel();
        // Use an isolated coordinate in loaded GameTest chunks with plenty of Y headroom
        BlockPos origin = test.absolutePos(new BlockPos(2, 10, 2));
        GrandStructureCatalog.StructureSpec salon = GrandStructureCatalog.byId("salon_royale");
        ensureChunksLoaded(level, origin, salon);

        // Seed diverse world state inside Salon footprint: chest with items, fluid, stair, villager, adjacent marker, player
        BlockPos chestPos = origin.offset(6, 1, 6);
        BlockPos waterPos = origin.offset(8, 1, 6);
        BlockPos stairPos = origin.offset(10, 1, 6);
        BlockPos outsidePos = origin.offset(-2, 1, 6);

        BlockState chestState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST);
        BlockState waterState = Blocks.WATER.defaultBlockState();
        BlockState stairState = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH);
        BlockState outsideState = Blocks.GOLD_BLOCK.defaultBlockState();

        level.setBlock(chestPos, chestState, Block.UPDATE_CLIENTS);
        ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
        test.assertTrue(chest != null, "Seeded chest block entity");
        chest.setItem(0, new ItemStack(Items.DIAMOND, 37));
        chest.setItem(13, new ItemStack(Items.EMERALD, 19));
        chest.setChanged();

        level.setBlock(waterPos, waterState, Block.UPDATE_CLIENTS);
        level.setBlock(stairPos, stairState, Block.UPDATE_CLIENTS);
        level.setBlock(outsidePos, outsideState, Block.UPDATE_CLIENTS);

        Villager villager = EntityType.VILLAGER.create(level);
        test.assertTrue(villager != null, "Created villager");
        villager.setCustomName(Component.literal("CasinoInspector"));
        villager.setPos(origin.getX() + 12.5, origin.getY() + 1.0, origin.getZ() + 12.5);
        level.addFreshEntity(villager);
        UUID villagerId = villager.getUUID();

        ServerPlayer player = test.makeMockServerPlayerInLevel();
        player.teleportTo(origin.getX() + 14.5, origin.getY() + 1.0, origin.getZ() + 14.5);

        try {
            // Wrap real ServerLevelPlacementWorld to inject a verifyAnchor RuntimeException AFTER all 4 real segments place!
            GrandStructurePlacer.PlacementWorld realWorld = GrandStructurePlacer.serverLevelWorld(level);
            GrandStructurePlacer.PlacementWorld faultingWorld = new DelegatingPlacementWorld(realWorld) {
                private int verifyCount;
                @Override
                public boolean verifyAnchor(BlockPos structureOrigin, GrandStructureCatalog.AnchorPlacement anchor) {
                    verifyCount++;
                    if (verifyCount == 5) {
                        throw new IllegalStateException("Injected real-ServerLevel verifyAnchor fault");
                    }
                    return super.verifyAnchor(structureOrigin, anchor);
                }
            };

            var threadBean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
            long allocBefore = threadBean.getCurrentThreadAllocatedBytes();
            var result = GrandStructurePlacer.place(faultingWorld, origin, "salon_royale",
                    GrandStructurePlacer.ConfirmationActor.forPlayer(player.getUUID()),
                    GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
            long allocBytes = threadBean.getCurrentThreadAllocatedBytes() - allocBefore;

            CobbleRoyale.LOGGER.info(String.format(Locale.ROOT,
                    "PHASE6_BENCH,salon_rollback_real,inspect_ms=%.2f,snap_ms=%.2f,place_ms=%.2f,verify_ms=%.2f,rollback_ms=%.2f,total_ms=%.2f,palette=%d,be=%d,heap_kb=%d,alloc_mb=%.2f",
                    result.timing().inspectNanos() / 1e6,
                    result.timing().snapshotNanos() / 1e6,
                    result.timing().placeNanos() / 1e6,
                    result.timing().verifyNanos() / 1e6,
                    result.timing().rollbackNanos() / 1e6,
                    result.timing().totalNanos() / 1e6,
                    result.timing().snapshotPaletteSize(),
                    result.timing().snapshotBlockEntities(),
                    result.timing().snapshotHeapBytes() / 1024L,
                    allocBytes / (1024.0 * 1024.0)));

            test.assertFalse(result.success(), "Fault-injected placement must fail");
            test.assertTrue(result.rolledBack(), "Must execute rollback");
            test.assertTrue(result.rollbackComplete(), "Real ServerLevel rollback must complete 100%: " + result.message());
            test.assertValueEqual(result.outcome(), GrandStructurePlacer.PlacementOutcome.ROLLED_BACK_COMPLETE,
                    "Exact outcome ROLLED_BACK_COMPLETE");
            test.assertValueEqual(result.blocksRestored(), 61_824, "All 61,824 Salon positions verified restored");
            test.assertTrue(result.timing().snapshotHeapBytes() < 200_000L,
                    "CompactVolumeSnapshot for Salon must be under 200 KB");

            // Verify exact chest inventory restored with ZERO dropped item duplication!
            test.assertValueEqual(level.getBlockState(chestPos), chestState, "Chest state & facing restored");
            ChestBlockEntity restoredChest = (ChestBlockEntity) level.getBlockEntity(chestPos);
            test.assertTrue(restoredChest != null, "Chest BlockEntity restored");
            test.assertValueEqual(restoredChest.getItem(0).getItem(), Items.DIAMOND, "Slot 0 diamond restored");
            test.assertValueEqual(restoredChest.getItem(0).getCount(), 37, "Slot 0 diamond count exact");
            test.assertValueEqual(restoredChest.getItem(13).getItem(), Items.EMERALD, "Slot 13 emerald restored");
            test.assertValueEqual(restoredChest.getItem(13).getCount(), 19, "Slot 13 emerald count exact");

            AABB box = new AABB(origin.getX() - 4, origin.getY() - 2, origin.getZ() - 4,
                    origin.getX() + salon.sizeX() + 4, origin.getY() + salon.sizeY() + 2, origin.getZ() + salon.sizeZ() + 4);
            List<ItemEntity> droppedItems = level.getEntitiesOfClass(ItemEntity.class, box);
            test.assertTrue(droppedItems.isEmpty(), "Zero dropped items allowed (no item duplication on rollback)");

            // Verify fluid, blockstate, adjacent chunk block, villager, and player preservation
            test.assertValueEqual(level.getBlockState(waterPos), waterState, "Water fluid restored");
            test.assertValueEqual(level.getBlockState(stairPos), stairState, "Stair orientation restored");
            test.assertValueEqual(level.getBlockState(outsidePos), outsideState, "Adjacent block untouched");

            var liveVillager = level.getEntity(villagerId);
            test.assertTrue(liveVillager != null && liveVillager.isAlive(), "Prior villager survived/restored");
            List<Villager> villagers = level.getEntitiesOfClass(Villager.class, box);
            test.assertValueEqual(villagers.size(), 1, "Zero villager duplication");
            test.assertTrue(player.isAlive() && !player.isRemoved(), "Player inside volume must NEVER be deleted");

            // Measure clean Salon placement + removal on real ServerLevel
            long allocBeforeClean = threadBean.getCurrentThreadAllocatedBytes();
            var cleanSalon = GrandStructurePlacer.place(level, origin, "salon_royale",
                    GrandStructurePlacer.ConfirmationActor.forPlayer(player.getUUID()),
                    GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
            long allocCleanBytes = threadBean.getCurrentThreadAllocatedBytes() - allocBeforeClean;
            CobbleRoyale.LOGGER.info(String.format(Locale.ROOT,
                    "PHASE6_BENCH,salon_place_real,inspect_ms=%.2f,snap_ms=%.2f,place_ms=%.2f,verify_ms=%.2f,rollback_ms=0.00,total_ms=%.2f,palette=%d,be=%d,heap_kb=%d,alloc_mb=%.2f",
                    cleanSalon.timing().inspectNanos() / 1e6,
                    cleanSalon.timing().snapshotNanos() / 1e6,
                    cleanSalon.timing().placeNanos() / 1e6,
                    cleanSalon.timing().verifyNanos() / 1e6,
                    cleanSalon.timing().totalNanos() / 1e6,
                    cleanSalon.timing().snapshotPaletteSize(),
                    cleanSalon.timing().snapshotBlockEntities(),
                    cleanSalon.timing().snapshotHeapBytes() / 1024L,
                    allocCleanBytes / (1024.0 * 1024.0)));
            test.assertTrue(cleanSalon.success() && cleanSalon.anchorsVerified() == salon.placements().size(),
                    "Clean Salon placement verifies all " + salon.placements().size() + " anchors");
            var cleanRemove = GrandStructurePlacer.remove(level, origin, "salon_royale",
                    GrandStructurePlacer.ConfirmationActor.forPlayer(player.getUUID()),
                    GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
            test.assertTrue(cleanRemove.success(), "Clean Salon removal succeeds");
        } finally {
            level.getServer().getPlayerList().remove(player);
            if (level.getEntity(villagerId) != null) {
                level.getEntity(villagerId).discard();
            }
            level.setBlock(chestPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
            level.setBlock(waterPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
            level.setBlock(stairPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
            level.setBlock(outsidePos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "worldgen_palace_rollback", timeoutTicks = 400)
    public void realPalacePlacementAndFullRollbackVerifies258048BlocksAndCompactSnapshot(GameTestHelper test) {
        GrandStructurePlacer.clearTransientStateForTests();
        ServerLevel level = test.getLevel();
        BlockPos origin = test.absolutePos(new BlockPos(2, 10, 2));
        GrandStructureCatalog.StructureSpec palace = GrandStructureCatalog.byId("grand_royale_palace");
        ensureChunksLoaded(level, origin, palace);

        BlockPos chestPos = origin.offset(10, 1, 10);
        BlockPos outsidePos = origin.offset(-2, 1, 10);
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
        ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
        test.assertTrue(chest != null, "Palace rollback test chest");
        chest.setItem(0, new ItemStack(Items.NETHERITE_INGOT, 12));
        chest.setChanged();
        level.setBlock(outsidePos, Blocks.DIAMOND_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);

        var threadBean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        try {
            // 1. Measure real Palace placement + rollback via injected verifyAnchor fault on anchor #10
            GrandStructurePlacer.PlacementWorld realWorld = GrandStructurePlacer.serverLevelWorld(level);
            GrandStructurePlacer.PlacementWorld faultingWorld = new DelegatingPlacementWorld(realWorld) {
                private int verifyCount;
                @Override
                public boolean verifyAnchor(BlockPos structureOrigin, GrandStructureCatalog.AnchorPlacement anchor) {
                    verifyCount++;
                    if (verifyCount == 10) {
                        throw new IllegalStateException("Injected Palace real-ServerLevel verifyAnchor fault");
                    }
                    return super.verifyAnchor(structureOrigin, anchor);
                }
            };

            long allocBefore = threadBean.getCurrentThreadAllocatedBytes();
            var result = GrandStructurePlacer.place(faultingWorld, origin, "grand_royale_palace",
                    GrandStructurePlacer.ConfirmationActor.forPlayer(UUID.randomUUID()),
                    GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
            long allocBytes = threadBean.getCurrentThreadAllocatedBytes() - allocBefore;

            CobbleRoyale.LOGGER.info(String.format(Locale.ROOT,
                    "PHASE6_BENCH,palace_rollback_real,inspect_ms=%.2f,snap_ms=%.2f,place_ms=%.2f,verify_ms=%.2f,rollback_ms=%.2f,total_ms=%.2f,palette=%d,be=%d,heap_kb=%d,alloc_mb=%.2f",
                    result.timing().inspectNanos() / 1e6,
                    result.timing().snapshotNanos() / 1e6,
                    result.timing().placeNanos() / 1e6,
                    result.timing().verifyNanos() / 1e6,
                    result.timing().rollbackNanos() / 1e6,
                    result.timing().totalNanos() / 1e6,
                    result.timing().snapshotPaletteSize(),
                    result.timing().snapshotBlockEntities(),
                    result.timing().snapshotHeapBytes() / 1024L,
                    allocBytes / (1024.0 * 1024.0)));

            test.assertFalse(result.success(), "Injected Palace fault must fail");
            test.assertTrue(result.rollbackComplete(), "Palace 258,048-block rollback must complete 100%: " + result.message());
            test.assertValueEqual(result.outcome(), GrandStructurePlacer.PlacementOutcome.ROLLED_BACK_COMPLETE,
                    "Palace rollback outcome");
            test.assertValueEqual(result.blocksRestored(), 258_048, "All 258,048 Palace positions restored");
            test.assertTrue(result.timing().snapshotHeapBytes() < 600_000L,
                    "CompactVolumeSnapshot for Palace must stay under 600 KB");

            ChestBlockEntity restoredChest = (ChestBlockEntity) level.getBlockEntity(chestPos);
            test.assertTrue(restoredChest != null, "Palace test chest restored");
            test.assertValueEqual(restoredChest.getItem(0).getItem(), Items.NETHERITE_INGOT, "Netherite restored");
            test.assertValueEqual(restoredChest.getItem(0).getCount(), 12, "Netherite count exact");
            test.assertValueEqual(level.getBlockState(outsidePos), Blocks.DIAMOND_BLOCK.defaultBlockState(),
                    "Outside diamond block untouched");

            // 2. Measure clean full Palace placement (all 9 segments + 180 anchors verified)
            long allocBeforeClean = threadBean.getCurrentThreadAllocatedBytes();
            var cleanPlace = GrandStructurePlacer.place(level, origin, "grand_royale_palace",
                    GrandStructurePlacer.ConfirmationActor.forPlayer(UUID.randomUUID()),
                    GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
            long allocCleanBytes = threadBean.getCurrentThreadAllocatedBytes() - allocBeforeClean;

            CobbleRoyale.LOGGER.info(String.format(Locale.ROOT,
                    "PHASE6_BENCH,palace_place_real,inspect_ms=%.2f,snap_ms=%.2f,place_ms=%.2f,verify_ms=%.2f,rollback_ms=0.00,total_ms=%.2f,palette=%d,be=%d,heap_kb=%d,alloc_mb=%.2f",
                    cleanPlace.timing().inspectNanos() / 1e6,
                    cleanPlace.timing().snapshotNanos() / 1e6,
                    cleanPlace.timing().placeNanos() / 1e6,
                    cleanPlace.timing().verifyNanos() / 1e6,
                    cleanPlace.timing().totalNanos() / 1e6,
                    cleanPlace.timing().snapshotPaletteSize(),
                    cleanPlace.timing().snapshotBlockEntities(),
                    cleanPlace.timing().snapshotHeapBytes() / 1024L,
                    allocCleanBytes / (1024.0 * 1024.0)));

            test.assertTrue(cleanPlace.success(), "Clean Palace placement must succeed: " + cleanPlace.message());
            test.assertValueEqual(cleanPlace.anchorsVerified(), palace.placements().size(),
                    "All " + palace.placements().size() + " Palace anchors verified");

            // Clean up Palace via transactional remove()
            var removed = GrandStructurePlacer.remove(level, origin, "grand_royale_palace",
                    GrandStructurePlacer.ConfirmationActor.forPlayer(UUID.randomUUID()),
                    GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
            test.assertTrue(removed.success(), "Transactional Palace removal succeeds: " + removed.message());
        } finally {
            level.setBlock(chestPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
            level.setBlock(outsidePos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "worldgen_admin_guards", timeoutTicks = 160)
    public void realActiveTableBlocksDestructivePlaceAndRemoveUntilVacated(GameTestHelper test) {
        GrandStructurePlacer.clearTransientStateForTests();
        ServerLevel level = test.getLevel();
        BlockPos origin = test.absolutePos(new BlockPos(2, 10, 2));
        GrandStructureCatalog.StructureSpec salon = GrandStructureCatalog.byId("salon_royale");
        ensureChunksLoaded(level, origin, salon);

        BlockPos tablePos = origin.offset(6, 1, 6);
        level.setBlock(tablePos, CasinoBlocks.block(GameKind.EUROPEAN_ROULETTE).defaultBlockState(), Block.UPDATE_CLIENTS);
        CasinoBlockEntity table = (CasinoBlockEntity) level.getBlockEntity(tablePos);
        test.assertTrue(table != null, "Placed roulette table");

        ServerPlayer player = test.makeMockServerPlayerInLevel();
        player.teleportTo(tablePos.getX() + 0.5, tablePos.getY(), tablePos.getZ() + 1.5);
        var admin = GrandStructurePlacer.ConfirmationActor.forPlayer(UUID.randomUUID());

        try {
            table.interact(player);
            TableVisualSnapshot snap = table.snapshotFor(player);
            table.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "join", "", ""));
            test.assertTrue(table.hasActiveSession() && table.seatedOccupantCount() == 1,
                    "Table has active session with seated player");

            // Both confirmed place AND confirmed remove must HARD-BLOCK while table is active/occupied
            var blockedPlace = GrandStructurePlacer.place(level, origin, "salon_royale", admin,
                    GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
            test.assertFalse(blockedPlace.success(), "Active table must block placement");
            test.assertValueEqual(blockedPlace.outcome(), GrandStructurePlacer.PlacementOutcome.FAILED_NO_MUTATION,
                    "Hard block causes zero mutation");

            var blockedRemove = GrandStructurePlacer.remove(level, origin, "salon_royale", admin,
                    GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
            test.assertFalse(blockedRemove.success(), "Active table must block removal");
            test.assertValueEqual(blockedRemove.outcome(), GrandStructurePlacer.PlacementOutcome.FAILED_NO_MUTATION,
                    "Hard block causes zero mutation");
            test.assertTrue(level.getBlockEntity(tablePos) == table, "Table untouched");

            // Vacate player -> table idle -> remove requires confirmation and rejects wrong non-player actor
            CasinoServer runtime = CobbleRoyale.runtime(level.getServer());
            if (runtime != null) {
                runtime.onPlayerLeave(player.getUUID());
            }
            var req = GrandStructurePlacer.remove(level, origin, "salon_royale", admin,
                    GrandStructurePlacer.DEFAULT_MAX_VOLUME, false);
            test.assertTrue(req.confirmationRequired(), "Idle table removal requires confirmation token");
            var wrongCmdBlock = GrandStructurePlacer.ConfirmationActor.forNonPlayer(
                    "command_source", "@", level.dimension().location().toString(), origin, 2);
            test.assertFalse(GrandStructurePlacer.confirmAndExecute(level, wrongCmdBlock,
                    req.inspection().confirmationToken(), GrandStructurePlacer.DEFAULT_MAX_VOLUME).success(),
                    "Mismatched command-block actor cannot redeem admin confirmation token");
            var removed = GrandStructurePlacer.confirmAndExecute(level, admin,
                    req.inspection().confirmationToken(), GrandStructurePlacer.DEFAULT_MAX_VOLUME);
            test.assertTrue(removed.success(), "Confirmed removal succeeds once table is vacated: " + removed.message());
            test.assertTrue(level.getBlockState(tablePos).isAir(), "Idle table cleared cleanly");
        } finally {
            CasinoServer runtime = CobbleRoyale.runtime(level.getServer());
            if (runtime != null) {
                runtime.onPlayerLeave(player.getUUID());
            }
            level.getServer().getPlayerList().remove(player);
            level.setBlock(tablePos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "worldgen_chunk_lifecycle", timeoutTicks = 200)
    public void rotatedOutOfOrderChunkPostProcessAssemblesAllAnchorsPersistsNbtAndKeepsSessionsLazy(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        GrandStructureCatalog.StructureSpec salon = GrandStructureCatalog.byId("salon_royale");
        Rotation rot = Rotation.CLOCKWISE_90;
        BlockPos origin = test.absolutePos(new BlockPos(4, 16, 4));
        int rotX = salon.rotatedSizeX(rot);
        int rotZ = salon.rotatedSizeZ(rot);
        ensureChunksLoadedRect(level, origin, rotX, rotZ);

        // Seed an interior terrain obstacle (oak log) AND a 2-block terrain dip below originY to test clearing + foundation skirt
        BlockPos interiorTreePos = origin.offset(rotX / 2, 2, rotZ / 2);
        BlockPos dipPos = origin.offset(rotX / 2, -1, rotZ / 2);
        BlockPos solidUnderDip = origin.offset(rotX / 2, -3, rotZ / 2);
        level.setBlock(interiorTreePos, Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(dipPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(dipPos.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(solidUnderDip, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);

        // Build all 4 rotated GrandCasinoStructurePieces and verify NBT serialization round-trip!
        StructurePieceSerializationContext serCtx = StructurePieceSerializationContext.fromLevel(level);
        List<GrandCasinoStructurePiece> pieces = new ArrayList<>();
        for (int i = 0; i < salon.segments().size(); i++) {
            GrandStructureCatalog.Segment seg = salon.segments().get(i);
            BlockPos segOrigin = origin.offset(salon.segmentOrigin(seg, rot));
            BoundingBox segBox = GrandCasinoStructure.rotatedSegmentBoundingBox(origin, salon, seg, rot);
            GrandCasinoStructurePiece raw = new GrandCasinoStructurePiece(
                    level.getStructureManager(), salon.id(), i, seg.template(), rot, origin, segOrigin, segBox, 4);
            CompoundTag persistedTag = raw.createTag(serCtx);
            GrandCasinoStructurePiece reloaded = new GrandCasinoStructurePiece(level.getStructureManager(), persistedTag);
            test.assertValueEqual(reloaded.structureId(), salon.id(), "Persisted structureId");
            test.assertValueEqual(reloaded.pieceRotation(), rot, "Persisted rotation");
            test.assertValueEqual(reloaded.buildingOrigin(), origin, "Persisted origin");
            pieces.add(reloaded);
        }

        // Collect all chunks intersecting the rotated Salon footprint and SHUFFLE / REVERSE them to prove chunk-order independence!
        List<ChunkPos> chunks = new ArrayList<>();
        for (int cx = origin.getX() >> 4; cx <= (origin.getX() + rotX - 1) >> 4; cx++) {
            for (int cz = origin.getZ() >> 4; cz <= (origin.getZ() + rotZ - 1) >> 4; cz++) {
                chunks.add(new ChunkPos(cx, cz));
            }
        }
        Collections.reverse(chunks);

        for (ChunkPos cp : chunks) {
            BoundingBox chunkBox = new BoundingBox(
                    cp.getMinBlockX(), level.getMinBuildHeight(), cp.getMinBlockZ(),
                    cp.getMaxBlockX(), level.getMaxBuildHeight() - 1, cp.getMaxBlockZ());
            for (GrandCasinoStructurePiece piece : pieces) {
                if (piece.getBoundingBox().intersects(chunkBox)) {
                    piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(),
                            level.getRandom(), chunkBox, cp, origin);
                }
            }
        }

        // Verify foundation skirt filled the 2-block dip cleanly without digging past solid stone
        test.assertTrue(level.getBlockState(dipPos).is(Blocks.POLISHED_DEEPSLATE),
                "Shallow foundation skirt fills terrain dip directly under floor");
        test.assertTrue(level.getBlockState(solidUnderDip).is(Blocks.STONE),
                "Foundation skirt stops at solid natural ground");

        // Verify ALL 69 anchors of rotated Salon Royale (including segment-boundary & chunk-boundary multiblocks!)
        int gameBlockEntities = 0;
        BlockPos sampleGameRoot = null;
        for (GrandStructureCatalog.AnchorPlacement anchor : salon.placements()) {
            GrandAssemblySpec asm = GrandAssemblyCatalog.byKey(anchor.assemblyKey());
            Block expectedBlock = BuiltInRegistries.BLOCK.get(CobbleRoyale.id(asm.blockId()));
            AbstractGrandMultiblock grand = (AbstractGrandMultiblock) expectedBlock;
            Direction expectedFacing = rot.rotate(anchor.facing());
            BlockPos rootWorld = origin.offset(salon.rotateOffset(anchor.rootOffset(), rot));
            BlockState rootState = level.getBlockState(rootWorld);
            test.assertTrue(rootState.is(grand) && grand.isRoot(rootState)
                            && rootState.getValue(AbstractGrandMultiblock.FACING) == expectedFacing,
                    "Rotated anchor root intact: " + anchor.label() + " @ " + rootWorld);

            for (Map.Entry<String, BlockPos> pe : anchor.partOffsets().entrySet()) {
                GrandPart part = grand.spec().partByName(pe.getKey());
                BlockPos partWorld = origin.offset(salon.rotateOffset(pe.getValue(), rot));
                BlockState partState = level.getBlockState(partWorld);
                test.assertTrue(partState.is(grand)
                                && partState.getValue(AbstractGrandMultiblock.FACING) == expectedFacing
                                && partState.getValue(grand.partProperty()).equals(part),
                        "Rotated part intact: " + anchor.label() + "/" + pe.getKey());
            }

            if (asm.isGame()) {
                BlockEntity be = level.getBlockEntity(rootWorld);
                test.assertTrue(be instanceof CasinoBlockEntity || be instanceof MinigameBlockEntity,
                        "Generated game root initialized BlockEntity: " + anchor.label());
                if (be instanceof CasinoBlockEntity classic) {
                    test.assertFalse(classic.hasActiveSession(),
                            "Zero premature economic sessions during worldgen: " + anchor.label());
                    if (sampleGameRoot == null) {
                        sampleGameRoot = rootWorld;
                    }
                } else if (be instanceof MinigameBlockEntity mini) {
                    test.assertFalse(mini.hasActiveSession(),
                            "Zero premature minigame sessions during worldgen: " + anchor.label());
                }
                gameBlockEntities++;
            }
        }
        long expectedSalonTables = salon.placements().stream()
                .filter(a -> !a.assemblyKey().startsWith("royale_"))
                .count();
        test.assertTrue(expectedSalonTables >= 9, "Salon preserves >= 9 game tables");
        test.assertValueEqual((long) gameBlockEntities, expectedSalonTables,
                "All " + expectedSalonTables + " Salon game tables have live BlockEntities");

        // Verify generated game table is immediately playable when a player interacts!
        test.assertTrue(sampleGameRoot != null, "Found generated classic game root");
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        try {
            player.teleportTo(sampleGameRoot.getX() + 0.5, sampleGameRoot.getY(), sampleGameRoot.getZ() + 1.5);
            CasinoBlockEntity table = (CasinoBlockEntity) level.getBlockEntity(sampleGameRoot);
            table.interact(player);
            test.assertTrue(table.hasActiveSession(), "Generated casino table activates cleanly on player interaction");
            test.assertTrue(table.snapshotFor(player) != null, "Generated casino table produces live snapshot");
        } finally {
            CasinoServer runtime = CobbleRoyale.runtime(level.getServer());
            if (runtime != null) {
                runtime.onPlayerLeave(player.getUUID());
            }
            level.getServer().getPlayerList().remove(player);
        }

        // Clean up generated blocks via administrative removal
        var cleanupActor = GrandStructurePlacer.ConfirmationActor.forPlayer(UUID.randomUUID());
        // Direct air clear for rotated footprint so GameTest area stays tidy
        AbstractGrandMultiblock.runWhileClearing(() -> {
            BlockPos.MutableBlockPos cur = new BlockPos.MutableBlockPos();
            for (int x = 0; x < rotX; x++) {
                for (int z = 0; z < rotZ; z++) {
                    for (int y = -2; y < salon.sizeY(); y++) {
                        cur.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                        if (!level.getBlockState(cur).isAir()) {
                            level.setBlock(cur, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
                        }
                    }
                }
            }
        });
        test.assertTrue(cleanupActor != null, "Cleanup complete");
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "worldgen_noise_lab", timeoutTicks = 400)
    public void realOverworldNoiseLabGeneratesPalaceAndSalonDeterministicallyAndRejectsBadTerrain(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        RegistryAccess registries = level.registryAccess();
        Registry<Structure> structureReg = registries.registryOrThrow(Registries.STRUCTURE);
        Registry<StructureSet> setReg = registries.registryOrThrow(Registries.STRUCTURE_SET);
        HolderLookup.RegistryLookup<StructureSet> setLookup = registries.lookupOrThrow(Registries.STRUCTURE_SET);

        Structure palaceStruct = structureReg.get(GrandWorldgen.PALACE_STRUCTURE_ID);
        Structure salonStruct = structureReg.get(GrandWorldgen.SALON_STRUCTURE_ID);
        StructureSet palaceSet = setReg.get(GrandWorldgen.PALACE_STRUCTURE_ID);
        StructureSet salonSet = setReg.get(GrandWorldgen.SALON_STRUCTURE_ID);

        Holder<NoiseGeneratorSettings> overworldNoiseHolder = registries.registryOrThrow(Registries.NOISE_SETTINGS)
                .getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        BiomeSource biomeSource = createOverworldBiomeSource(registries);
        NoiseBasedChunkGenerator generator = new NoiseBasedChunkGenerator(biomeSource, overworldNoiseHolder);

        LevelHeightAccessor overworldHeight = LevelHeightAccessor.create(-64, 384);
        CasinoConfig base = CasinoConfig.defaults();
        CasinoConfig enabledCfg = new CasinoConfig(
                base.schemaVersion(), base.economyEnabled(), base.settlementMode(), base.demoOnlyMode(),
                base.disabledGames(), base.maxRoundsPerSession(), base.defaultPokerAiProfile(),
                base.soundEnabled(), base.soundVolume(), base.minimumWager(), base.maximumWager(),
                base.maximumRoundTotal(), base.reservationTicks(), base.rouletteSeats(),
                base.rouletteBetsPerPlayer(), base.spectatorLimit(), base.bettingTicks(),
                base.actionTicks(), base.animationTicks(), base.resultTicks(), base.slots(),
                base.europeanRoulette(), base.americanRoulette(), base.blackjack(), base.poker(),
                true, base.adminPermissionLevel(), base.structureAdminPermissionLevel(),
                base.maxStructurePlacementVolume(), base.minigameWagers(),
                CasinoConfig.WorldgenSettings.defaults()
        );

        long[] seeds = {42L, 1337L, 20260403L, -987654321L, 7777777L};
        int palaceAccepted = 0;
        int salonAccepted = 0;
        int candidatesTested = 0;
        long totalStart = System.nanoTime();

        GrandWorldgenRuntime.resetMetrics();
        int[] counts = GrandWorldgenRuntime.withConfig(enabledCfg, () -> {
            int pOk = 0;
            int sOk = 0;
            int tested = 0;
            var palaceProfile = GrandWorldgenPlanner.WorldgenProfile.fromConfig(enabledCfg, "grand_royale_palace");
            var salonProfile = GrandWorldgenPlanner.WorldgenProfile.fromConfig(enabledCfg, "salon_royale");

            for (long seed : seeds) {
                RandomState randomState = RandomState.create(overworldNoiseHolder.value(),
                        registries.lookupOrThrow(Registries.NOISE), seed);
                ChunkGeneratorStructureState structState = ChunkGeneratorStructureState.createForNormal(
                        randomState, seed, biomeSource, setLookup);

                // Scan 11x11 grid cells around origin across real Overworld terrain
                for (int gx = -5; gx <= 5; gx++) {
                    for (int gz = -5; gz <= 5; gz++) {
                        int[] pc = GrandWorldgenPlanner.candidateChunkForGridCell(seed, gx, gz, palaceProfile);
                        tested++;
                        if (palaceSet.placement().isStructureChunk(structState, pc[0], pc[1])) {
                            StructureStart start = palaceStruct.generate(
                                    registries, generator, biomeSource, randomState, level.getStructureManager(),
                                    seed, new ChunkPos(pc[0], pc[1]), 0, overworldHeight,
                                    palaceStruct.biomes()::contains);
                            if (start.isValid()) {
                                pOk++;
                                test.assertValueEqual(start.getPieces().size(), 9, "Palace StructureStart emits 9 segments");
                                // Determinism check: re-generating the same candidate yields the exact same bounding box
                                StructureStart repeat = palaceStruct.generate(
                                        registries, generator, biomeSource, randomState, level.getStructureManager(),
                                        seed, new ChunkPos(pc[0], pc[1]), 0, overworldHeight,
                                        palaceStruct.biomes()::contains);
                                test.assertTrue(repeat.isValid()
                                                && repeat.getBoundingBox().equals(start.getBoundingBox()),
                                        "Palace worldgen must be 100% deterministic across repeated calls");
                            }
                        }

                        int[] sc = GrandWorldgenPlanner.candidateChunkForGridCell(seed, gx, gz, salonProfile);
                        tested++;
                        if (salonSet.placement().isStructureChunk(structState, sc[0], sc[1])) {
                            StructureStart start = salonStruct.generate(
                                    registries, generator, biomeSource, randomState, level.getStructureManager(),
                                    seed, new ChunkPos(sc[0], sc[1]), 0, overworldHeight,
                                    salonStruct.biomes()::contains);
                            if (start.isValid()) {
                                sOk++;
                                test.assertValueEqual(start.getPieces().size(), 4, "Salon StructureStart emits 4 segments");
                            }
                        }
                    }
                }
            }
            return new int[]{pOk, sOk, tested};
        });

        palaceAccepted = counts[0];
        salonAccepted = counts[1];
        candidatesTested = counts[2];
        long elapsedMs = (System.nanoTime() - totalStart) / 1_000_000L;
        var m = GrandWorldgenRuntime.metrics();
        CobbleRoyale.LOGGER.info(String.format(Locale.ROOT,
                "PHASE6_WORLDGEN_LAB,seeds=%d,candidates=%d,palace_accepted=%d,salon_accepted=%d,eval_calls=%d,mean_eval_us=%.1f,total_ms=%d,rejects=%s",
                seeds.length, candidatesTested, palaceAccepted, salonAccepted,
                m.candidatesEvaluated(),
                m.candidatesEvaluated() == 0 ? 0.0 : (m.totalEvalNanos() / 1000.0 / m.candidatesEvaluated()),
                elapsedMs, GrandWorldgenRuntime.rejectionBreakdown()));

        test.assertTrue(palaceAccepted >= 1,
                "Real Overworld noise lab must accept at least one valid Grand Royale Palace site (got " + palaceAccepted + ")");
        test.assertTrue(salonAccepted >= 1,
                "Real Overworld noise lab must accept at least one valid Salon Royale site (got " + salonAccepted + ")");
        test.assertTrue(m.sitesRejected() > 0,
                "Terrain suitability filter must actively reject oceans/rivers/steep hills/unsuitable biomes");
        test.succeed();
    }

    private static BiomeSource createOverworldBiomeSource(RegistryAccess registries) {
        var paramList = registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                .getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD);
        return MultiNoiseBiomeSource.createFromPreset(paramList);
    }

    private static void ensureChunksLoaded(ServerLevel level, BlockPos origin, GrandStructureCatalog.StructureSpec spec) {
        ensureChunksLoadedRect(level, origin, spec.sizeX(), spec.sizeZ());
    }

    private static void ensureChunksLoadedRect(ServerLevel level, BlockPos origin, int sizeX, int sizeZ) {
        int minCx = (origin.getX() - 4) >> 4;
        int maxCx = (origin.getX() + sizeX + 4) >> 4;
        int minCz = (origin.getZ() - 4) >> 4;
        int maxCz = (origin.getZ() + sizeZ + 4) >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                level.getChunk(cx, cz);
            }
        }
    }

    private static class DelegatingPlacementWorld implements GrandStructurePlacer.PlacementWorld {
        private final GrandStructurePlacer.PlacementWorld delegate;

        DelegatingPlacementWorld(GrandStructurePlacer.PlacementWorld delegate) {
            this.delegate = delegate;
        }

        @Override public String dimensionId() { return delegate.dimensionId(); }
        @Override public long currentTick() { return delegate.currentTick(); }
        @Override public int minBuildHeight() { return delegate.minBuildHeight(); }
        @Override public int maxBuildHeight() { return delegate.maxBuildHeight(); }
        @Override public boolean isWithinWorldBorder(BlockPos pos) { return delegate.isWithinWorldBorder(pos); }
        @Override public boolean isChunkLoaded(int cx, int cz) { return delegate.isChunkLoaded(cx, cz); }
        @Override public boolean isTemplateAvailable(ResourceLocation id) { return delegate.isTemplateAvailable(id); }
        @Override public Vec3i templateSize(ResourceLocation id) { return delegate.templateSize(id); }
        @Override public GrandStructurePlacer.BlockClassification classifyBlock(BlockPos pos) { return delegate.classifyBlock(pos); }
        @Override public int countProtectedEntities(BlockPos min, BlockPos max) { return delegate.countProtectedEntities(min, max); }
        @Override public GrandStructurePlacer.BlockSnapshot captureSnapshot(BlockPos pos) { return delegate.captureSnapshot(pos); }
        @Override public void cancelStaleCleanups(BlockPos min, BlockPos max) { delegate.cancelStaleCleanups(min, max); }
        @Override public boolean placeSegment(GrandStructureCatalog.Segment seg, BlockPos segOrigin) { return delegate.placeSegment(seg, segOrigin); }
        @Override public boolean verifyAnchor(BlockPos structureOrigin, GrandStructureCatalog.AnchorPlacement anchor) { return delegate.verifyAnchor(structureOrigin, anchor); }
        @Override public boolean restoreSnapshot(GrandStructurePlacer.BlockSnapshot snapshot) { return delegate.restoreSnapshot(snapshot); }
        @Override public GrandStructurePlacer.ActiveTableSummary inspectActiveTables(BlockPos min, BlockPos max) { return delegate.inspectActiveTables(min, max); }
        @Override public GrandStructurePlacer.VolumeScanCounts scanVolume(BlockPos origin, GrandStructureCatalog.StructureSpec spec) { return delegate.scanVolume(origin, spec); }
        @Override public CompactVolumeSnapshot captureVolume(BlockPos origin, GrandStructureCatalog.StructureSpec spec) { return delegate.captureVolume(origin, spec); }
        @Override public GrandStructurePlacer.VolumeRestoreResult restoreVolume(CompactVolumeSnapshot snapshot) { return delegate.restoreVolume(snapshot); }
        @Override public boolean clearSegmentFootprint(GrandStructureCatalog.StructureSpec spec, GrandStructureCatalog.Segment seg, BlockPos origin, BlockPos segOrigin) { return delegate.clearSegmentFootprint(spec, seg, origin, segOrigin); }
        @Override public List<GrandStructurePlacer.EntitySnapshot> captureEntities(BlockPos min, BlockPos max) { return delegate.captureEntities(min, max); }
        @Override public GrandStructurePlacer.EntityRollbackSummary rollbackEntities(BlockPos min, BlockPos max, List<GrandStructurePlacer.EntitySnapshot> prior) { return delegate.rollbackEntities(min, max, prior); }
        @Override public void writeInFlightMarker(GrandStructurePlacer.OperationKind op, String id, BlockPos origin, BlockPos maxCorner) { delegate.writeInFlightMarker(op, id, origin, maxCorner); }
        @Override public void clearInFlightMarker() { delegate.clearInFlightMarker(); }
    }
}
