package com.xshonsi.cobbleroyale.mc.world;

import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Independent verification of:
 * - P0 fix: GrandStructurePlacer checking every StructureTemplate.placeInWorld() return value
 * - P0 fix: Full 5-phase recoverable rollback (blocks + BlockEntity NBT) on false return, exception, or post-verify failure
 * - Section 12: Non-destructive inspection, container/existing-build/entity protection, and confirmation tokens
 * - Section 13: Full 13-NBT structure template integrity audit (DataVersion 3955, SHA-256, palettes, zero overlaps, 249 roots)
 * - Section 14: Deterministic worldgen site planner (disabled by default, slope/biome/spawn/anti-floating/separation rules)
 */
final class GrandStructurePlacerAndWorldgenTest {

    @BeforeEach
    void resetTransientState() {
        GrandStructurePlacer.clearTransientStateForTests();
    }

    @Test
    void fullThirteenNbtStructureTemplatesPassDeepIntegrityAudit() throws IOException, NoSuchAlgorithmException {
        int totalTemplates = 0;
        int totalRoots = 0;

        for (GrandStructureCatalog.StructureSpec spec : GrandStructureCatalog.all()) {
            Map<BlockPos, BlockStateEntry> assembled = new HashMap<>();
            List<int[]> segBoxes = new ArrayList<>();

            for (GrandStructureCatalog.Segment seg : spec.segments()) {
                totalTemplates++;
                String path = "/data/cobbleroyale/structure/" + seg.template().getPath() + ".nbt";
                byte[] raw;
                try (InputStream in = getClass().getResourceAsStream(path)) {
                    assertNotNull(in, "Missing NBT resource: " + path);
                    raw = in.readAllBytes();
                }
                String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw));
                assertEquals(seg.sha256(), sha, "SHA-256 mismatch for " + path);

                CompoundTag nbt;
                try (InputStream in = getClass().getResourceAsStream(path)) {
                    nbt = NbtIo.readCompressed(in, NbtAccounter.create(64L * 1024 * 1024));
                }
                assertEquals(3955, nbt.getInt("DataVersion"), "Expected MC 1.21.1 DataVersion 3955 in " + path);
                ListTag sizeTag = nbt.getList("size", Tag.TAG_INT);
                assertEquals(seg.sizeX(), sizeTag.getInt(0));
                assertEquals(seg.sizeY(), sizeTag.getInt(1));
                assertEquals(seg.sizeZ(), sizeTag.getInt(2));

                BlockPos off = seg.originOffset();
                int[] box = {off.getX(), off.getY(), off.getZ(),
                        off.getX() + seg.sizeX() - 1, off.getY() + seg.sizeY() - 1, off.getZ() + seg.sizeZ() - 1};
                for (int[] prev : segBoxes) {
                    boolean overlap = box[0] <= prev[3] && box[3] >= prev[0]
                            && box[1] <= prev[4] && box[4] >= prev[1]
                            && box[2] <= prev[5] && box[5] >= prev[2];
                    assertFalse(overlap, "Segment overlap in " + spec.id() + " for " + seg.template());
                }
                segBoxes.add(box);

                ListTag palette = nbt.getList("palette", Tag.TAG_COMPOUND);
                ListTag blocks = nbt.getList("blocks", Tag.TAG_COMPOUND);
                assertEquals(seg.blockCount(), blocks.size(), "Block count mismatch in " + path);
                assertEquals(0, nbt.getList("entities", Tag.TAG_COMPOUND).size());

                for (int i = 0; i < blocks.size(); i++) {
                    CompoundTag b = blocks.getCompound(i);
                    ListTag pos = b.getList("pos", Tag.TAG_INT);
                    BlockPos wp = new BlockPos(off.getX() + pos.getInt(0), off.getY() + pos.getInt(1), off.getZ() + pos.getInt(2));
                    CompoundTag pal = palette.getCompound(b.getInt("state"));
                    String blockName = pal.getString("Name");
                    CompoundTag props = pal.getCompound("Properties");
                    BlockStateEntry prevEntry = assembled.put(wp, new BlockStateEntry(
                            blockName, props.getString("facing"), props.getString("part")));
                    assertEquals(null, prevEntry, "Duplicate block at " + wp + " in " + spec.id());
                }
            }

            // Verify zero roof overhang beyond y=0 floor footprint (required for FloorFootprint worldgen clearing)
            GrandStructureCatalog.FloorFootprint fp = spec.floorFootprint();
            for (BlockPos wp : assembled.keySet()) {
                if (wp.getY() > 0) {
                    assertTrue(fp.hasFloorUnrotated(wp.getX(), wp.getZ()),
                            "Overhang outside y=0 floor in " + spec.id() + " at " + wp);
                }
            }

            // Verify EVERY declared placement anchor has exact root + every part present in assembled NBT
            Set<String> presentKeys = new HashSet<>();
            for (GrandStructureCatalog.AnchorPlacement anchor : spec.placements()) {
                totalRoots++;
                presentKeys.add(anchor.assemblyKey());
                GrandAssemblySpec assembly = GrandAssemblyCatalog.byKey(anchor.assemblyKey());
                String expectedId = "cobbleroyale:" + assembly.blockId();
                BlockStateEntry rootEntry = assembled.get(anchor.rootOffset());
                assertNotNull(rootEntry, "Missing root for " + anchor.label() + " at " + anchor.rootOffset());
                assertEquals(expectedId, rootEntry.name());
                assertEquals(anchor.facing().getSerializedName(), rootEntry.facing());
                assertEquals(assembly.rootPart().name(), rootEntry.part());

                for (Map.Entry<String, BlockPos> pe : anchor.partOffsets().entrySet()) {
                    BlockStateEntry partEntry = assembled.get(pe.getValue());
                    assertNotNull(partEntry, "Missing part " + pe.getKey() + " for " + anchor.label());
                    assertEquals(expectedId, partEntry.name());
                    assertEquals(anchor.facing().getSerializedName(), partEntry.facing());
                    assertEquals(pe.getKey(), partEntry.part());
                }
            }
            if ("grand_royale_palace".equals(spec.id())) {
                for (String game : List.of("slots", "blackjack", "european_roulette", "american_roulette", "poker",
                        "omaha", "stud", "red_dog", "hilo", "coin_flip", "chuck_a_luck", "fan_tan",
                        "andar_bahar", "boule", "crash", "mines", "limbo")) {
                    assertTrue(presentKeys.contains(game), "Palace missing game: " + game);
                }
            } else {
                for (String game : List.of("slots", "blackjack", "european_roulette", "coin_flip",
                        "hilo", "mines", "red_dog", "andar_bahar")) {
                    assertTrue(presentKeys.contains(game), "Salon missing game: " + game);
                }
            }
            for (String furn : List.of("royale_automaton_grand", "royale_carpet", "royale_chandelier",
                    "royale_column", "royale_floor_lamp", "royale_reception", "royale_screen", "royale_settee",
                    "royale_sign_cards", "royale_sign_classic", "royale_sign_mechanisms", "royale_sign_royale",
                    "royale_table_perch", "royale_vitrine")) {
                assertTrue(presentKeys.contains(furn), spec.id() + " missing furniture: " + furn);
            }
        }
        assertEquals(13, totalTemplates);
        assertEquals(
                GrandStructureCatalog.byId("grand_royale_palace").placements().size()
                        + GrandStructureCatalog.byId("salon_royale").placements().size(),
                totalRoots);
        assertTrue(totalRoots >= 249, "Expected rich furnished anchor count >= 249, got " + totalRoots);
    }

    @Test
    void segmentReturningFalseTriggersCompleteRollbackOfBlocksAndBlockEntityNbt() {
        FakePlacementWorld world = new FakePlacementWorld();
        BlockPos origin = new BlockPos(0, 64, 0);
        // Seed existing natural blocks and a preserved NBT block inside segment 0
        BlockPos samplePos = origin.offset(2, 1, 2);
        CompoundTag savedNbt = new CompoundTag();
        savedNbt.putString("CustomMarker", "preserve_me");
        world.setInitialBlock(samplePos, "minecraft:grass_block", GrandStructurePlacer.BlockClassification.NATURAL_TERRAIN, savedNbt);

        // Fail segment index 2 (3rd segment of salon_royale) by returning false from placeInWorld()
        world.failSegmentAtIndex = 2;

        GrandStructurePlacer.PlacementResult res = GrandStructurePlacer.place(
                world, origin, "salon_royale", UUID.randomUUID(), GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);

        assertFalse(res.success(), "Placement must fail when placeInWorld() returns false");
        assertTrue(res.rolledBack(), "Rollback must be executed");
        assertTrue(res.rollbackComplete(), "Rollback must restore 100% of captured snapshots");
        assertEquals(2, res.segmentsPlaced());
        assertEquals(4, res.segmentsTotal());
        assertEquals("minecraft:grass_block", world.currentState(samplePos), "Modified block must be rolled back");
        assertEquals("preserve_me", world.currentNbt(samplePos).getString("CustomMarker"), "BlockEntity NBT must be restored");
    }

    @Test
    void bothVenuesRollbackTheirFullVolumeAfterAnchorValidationFails() {
        var volumes = Map.of("salon_royale", 61_824, "grand_royale_palace", 258_048);
        for (var entry : volumes.entrySet()) {
            FakePlacementWorld world = new FakePlacementWorld();
            world.failVerificationAtCall = 1;
            BlockPos origin = new BlockPos(0, 64, 0);
            long start = System.nanoTime();
            var result = GrandStructurePlacer.place(
                    world, origin, entry.getKey(), UUID.randomUUID(), GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
            long elapsed = System.nanoTime() - start;
            assertFalse(result.success());
            assertTrue(result.rollbackComplete(), result.message());
            assertEquals(entry.getValue().intValue(), result.blocksRestored(), result.message());
            System.out.printf(Locale.ROOT, "venue_rollback,%s,%d,%d%n", entry.getKey(), result.blocksRestored(), elapsed);
        }
    }

    @Test
    void exceptionDuringSegmentPlacementAndPostVerificationFailureBothRollbackCleanly() {
        FakePlacementWorld throwWorld = new FakePlacementWorld();
        BlockPos origin = new BlockPos(10, 70, 10);
        throwWorld.setInitialBlock(origin.offset(1, 0, 1), "minecraft:stone",
                GrandStructurePlacer.BlockClassification.NATURAL_TERRAIN, null);
        throwWorld.throwSegmentAtIndex = 1;

        GrandStructurePlacer.PlacementResult throwRes = GrandStructurePlacer.place(
                throwWorld, origin, "salon_royale", UUID.randomUUID(), GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertFalse(throwRes.success());
        assertTrue(throwRes.rolledBack());
        assertTrue(throwRes.rollbackComplete());
        assertEquals("minecraft:stone", throwWorld.currentState(origin.offset(1, 0, 1)));

        // Post-verification failure on anchor #5 triggers full rollback
        FakePlacementWorld verifyWorld = new FakePlacementWorld();
        verifyWorld.setInitialBlock(origin.offset(3, 2, 3), "minecraft:dirt",
                GrandStructurePlacer.BlockClassification.NATURAL_TERRAIN, null);
        verifyWorld.failVerificationAtCall = 5;

        GrandStructurePlacer.PlacementResult verifyRes = GrandStructurePlacer.place(
                verifyWorld, origin, "salon_royale", UUID.randomUUID(), GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertFalse(verifyRes.success());
        assertTrue(verifyRes.rolledBack());
        assertTrue(verifyRes.rollbackComplete());
        assertEquals("minecraft:dirt", verifyWorld.currentState(origin.offset(3, 2, 3)));
    }

    @Test
    void rollbackPurgesNewlySpawnedEntitiesAndRestoresDamagedPriorEntities() {
        FakePlacementWorld world = new FakePlacementWorld();
        BlockPos origin = new BlockPos(0, 64, 0);
        UUID villagerId = UUID.randomUUID();
        CompoundTag villagerTag = new CompoundTag();
        villagerTag.putString("id", "minecraft:villager");
        world.liveEntities.put(villagerId, new GrandStructurePlacer.EntitySnapshot(villagerId, villagerTag, 5.5, 65.0, 5.5));
        world.protectedEntities = 1;
        world.failSegmentAtIndex = 1; // Segment 0 succeeds (removes villager + spawns phantom drop), segment 1 fails

        GrandStructurePlacer.PlacementResult res = GrandStructurePlacer.place(
                world, origin, "salon_royale", UUID.randomUUID(), GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);

        assertFalse(res.success());
        assertTrue(res.rolledBack());
        assertTrue(res.rollbackComplete());
        assertEquals(1, world.lastPurgedSpawnedEntities, "Phantom entities spawned during failed placement must be purged");
        assertEquals(1, world.lastRestoredPriorEntities, "Prior entities destroyed during failed placement must be restored");
        assertTrue(world.liveEntities.containsKey(villagerId), "Prior villager must exist again after rollback");
        assertEquals(1, world.liveEntities.size(), "No newly spawned entities may survive rollback");
    }

    @Test
    void preflightProtectsExistingBuildsContainersEntitiesAndRequiresMatchingConfirmationToken() {
        FakePlacementWorld world = new FakePlacementWorld();
        BlockPos origin = new BlockPos(0, 64, 0);
        UUID adminA = UUID.randomUUID();
        UUID adminB = UUID.randomUUID();

        // Add container + existing player build + protected entity inside footprint
        world.setInitialBlock(origin.offset(5, 1, 5), "minecraft:chest",
                GrandStructurePlacer.BlockClassification.CONTAINER, null);
        world.setInitialBlock(origin.offset(6, 1, 5), "minecraft:oak_planks",
                GrandStructurePlacer.BlockClassification.EXISTING_BUILD, null);
        world.protectedEntities = 2;

        GrandStructurePlacer.PlacementResult initial = GrandStructurePlacer.place(
                world, origin, "salon_royale", adminA, GrandStructurePlacer.DEFAULT_MAX_VOLUME, false);
        assertFalse(initial.success());
        assertTrue(initial.confirmationRequired(), "Destructive placement must require explicit confirmation");
        assertEquals(0, world.placedSegmentsCount, "Zero blocks may be modified before confirmation");
        assertEquals(1, initial.inspection().containerBlocks());
        assertEquals(1, initial.inspection().existingBuildingBlocks());
        assertEquals(2, initial.inspection().protectedEntities());
        String token = initial.inspection().confirmationToken();
        assertFalse(token.isEmpty());

        // Wrong actor cannot redeem token
        assertFalse(GrandStructurePlacer.confirmAndPlace(world, adminB, token, GrandStructurePlacer.DEFAULT_MAX_VOLUME).success());
        // Valid actor redeems token and succeeds with all Salon anchors verified
        GrandStructurePlacer.PlacementResult confirmed = GrandStructurePlacer.confirmAndPlace(
                world, adminA, token, GrandStructurePlacer.DEFAULT_MAX_VOLUME);
        assertTrue(confirmed.success());
        assertEquals(4, confirmed.segmentsPlaced());
        assertEquals(GrandStructureCatalog.byId("salon_royale").placements().size(), confirmed.anchorsVerified());

        // Token cannot be replayed twice
        assertFalse(GrandStructurePlacer.confirmAndPlace(world, adminA, token, GrandStructurePlacer.DEFAULT_MAX_VOLUME).success());
    }

    @Test
    void preflightHardBlocksUnloadedChunksIndestructibleBlocksAndVolumeLimit() {
        FakePlacementWorld unloadedWorld = new FakePlacementWorld();
        unloadedWorld.unloadedChunks.add(ChunkPosKey(1, 0));
        assertFalse(GrandStructurePlacer.place(unloadedWorld, new BlockPos(0, 64, 0),
                "salon_royale", UUID.randomUUID(), GrandStructurePlacer.DEFAULT_MAX_VOLUME, true).success());
        assertEquals(0, unloadedWorld.placedSegmentsCount);

        FakePlacementWorld bedrockWorld = new FakePlacementWorld();
        bedrockWorld.setInitialBlock(new BlockPos(1, 64, 1), "minecraft:bedrock",
                GrandStructurePlacer.BlockClassification.INDESTRUCTIBLE, null);
        assertFalse(GrandStructurePlacer.place(bedrockWorld, new BlockPos(0, 64, 0),
                "salon_royale", UUID.randomUUID(), GrandStructurePlacer.DEFAULT_MAX_VOLUME, true).success());

        FakePlacementWorld smallCapWorld = new FakePlacementWorld();
        assertFalse(GrandStructurePlacer.place(smallCapWorld, new BlockPos(0, 64, 0),
                "grand_royale_palace", UUID.randomUUID(), 50_000L, true).success());
    }

    @Test
    void worldgenPlannerIsDisabledByDefaultDeterministicAndEnforcesAllSiteConstraints() {
        CasinoConfig defaults = CasinoConfig.defaults();
        assertFalse(defaults.v3NaturalGenerationEnabled(), "Natural worldgen MUST be disabled by default");

        GrandWorldgenPlanner.WorldgenProfile palace = GrandWorldgenPlanner.WorldgenProfile.palaceDefaults();
        long seed = 987654321L;
        int[] cand = GrandWorldgenPlanner.candidateChunkForGridCell(seed, 2, -1, palace);
        assertTrue(GrandWorldgenPlanner.isCandidateChunk(seed, cand[0], cand[1], palace));
        assertFalse(GrandWorldgenPlanner.isCandidateChunk(seed, cand[0] + 1, cand[1], palace));

        // Neighboring grid cells strictly respect minimum separationChunks
        int[] neighbor = GrandWorldgenPlanner.candidateChunkForGridCell(seed, 3, -1, palace);
        assertTrue(neighbor[0] - cand[0] >= palace.separationChunks());

        GrandWorldgenPlanner.SiteSample goodSample = new GrandWorldgenPlanner.SiteSample(
                "minecraft:overworld", "minecraft:plains", BlockPos.ZERO, 68, 70, 0.98, false);
        assertFalse(GrandWorldgenPlanner.evaluateSite(defaults, seed, cand[0], cand[1], palace, goodSample).eligible(),
                "Must stay ineligible when v3NaturalGenerationEnabled=false");

        CasinoConfig enabled = new CasinoConfig(
                defaults.schemaVersion(), defaults.economyEnabled(), defaults.settlementMode(), defaults.demoOnlyMode(),
                defaults.disabledGames(), defaults.maxRoundsPerSession(), defaults.defaultPokerAiProfile(),
                defaults.soundEnabled(), defaults.soundVolume(), defaults.minimumWager(), defaults.maximumWager(),
                defaults.maximumRoundTotal(), defaults.reservationTicks(), defaults.rouletteSeats(),
                defaults.rouletteBetsPerPlayer(), defaults.spectatorLimit(), defaults.bettingTicks(),
                defaults.actionTicks(), defaults.animationTicks(), defaults.resultTicks(), defaults.slots(),
                defaults.europeanRoulette(), defaults.americanRoulette(), defaults.blackjack(), defaults.poker(), true);

        assertTrue(GrandWorldgenPlanner.evaluateSite(enabled, seed, cand[0], cand[1], palace, goodSample).eligible());

        // Rejects steep slope, floating ground, wrong biome, existing structure, non-overworld
        assertFalse(GrandWorldgenPlanner.evaluateSite(enabled, seed, cand[0], cand[1], palace,
                new GrandWorldgenPlanner.SiteSample("minecraft:overworld", "minecraft:plains", BlockPos.ZERO, 68, 80, 0.98, false)).eligible());
        assertFalse(GrandWorldgenPlanner.evaluateSite(enabled, seed, cand[0], cand[1], palace,
                new GrandWorldgenPlanner.SiteSample("minecraft:overworld", "minecraft:plains", BlockPos.ZERO, 68, 70, 0.50, false)).eligible());
        assertFalse(GrandWorldgenPlanner.evaluateSite(enabled, seed, cand[0], cand[1], palace,
                new GrandWorldgenPlanner.SiteSample("minecraft:overworld", "minecraft:ocean", BlockPos.ZERO, 68, 70, 0.98, false)).eligible());
        assertFalse(GrandWorldgenPlanner.evaluateSite(enabled, seed, cand[0], cand[1], palace,
                new GrandWorldgenPlanner.SiteSample("minecraft:overworld", "minecraft:plains", BlockPos.ZERO, 68, 70, 0.98, true)).eligible());
        assertFalse(GrandWorldgenPlanner.evaluateSite(enabled, seed, cand[0], cand[1], palace,
                new GrandWorldgenPlanner.SiteSample("minecraft:the_nether", "minecraft:plains", BlockPos.ZERO, 68, 70, 0.98, false)).eligible());
    }

    private static long ChunkPosKey(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    private record BlockStateEntry(String name, String facing, String part) {}

    private static final class FakePlacementWorld implements GrandStructurePlacer.PlacementWorld {
        private final Map<BlockPos, String> blocks = new HashMap<>();
        private final Map<BlockPos, GrandStructurePlacer.BlockClassification> classes = new HashMap<>();
        private final Map<BlockPos, CompoundTag> nbts = new HashMap<>();
        final Map<UUID, GrandStructurePlacer.EntitySnapshot> liveEntities = new HashMap<>();
        final Set<Long> unloadedChunks = new HashSet<>();
        int protectedEntities = 0;
        int lastPurgedSpawnedEntities = 0;
        int lastRestoredPriorEntities = 0;
        int failSegmentAtIndex = -1;
        int throwSegmentAtIndex = -1;
        int failVerificationAtCall = -1;
        int placedSegmentsCount = 0;
        private int verifyCalls = 0;

        void setInitialBlock(BlockPos pos, String state, GrandStructurePlacer.BlockClassification cls, CompoundTag nbt) {
            blocks.put(pos.immutable(), state);
            classes.put(pos.immutable(), cls);
            if (nbt != null) {
                nbts.put(pos.immutable(), nbt.copy());
            }
        }

        String currentState(BlockPos pos) {
            return blocks.getOrDefault(pos, "minecraft:air");
        }

        CompoundTag currentNbt(BlockPos pos) {
            return nbts.get(pos);
        }

        @Override public String dimensionId() { return "minecraft:overworld"; }
        @Override public long currentTick() { return 1000L; }
        @Override public int minBuildHeight() { return -64; }
        @Override public int maxBuildHeight() { return 320; }
        @Override public boolean isWithinWorldBorder(BlockPos pos) { return true; }
        @Override public boolean isChunkLoaded(int chunkX, int chunkZ) {
            return !unloadedChunks.contains(ChunkPosKey(chunkX, chunkZ));
        }
        @Override public boolean isTemplateAvailable(ResourceLocation templateId) { return true; }
        @Override public Vec3i templateSize(ResourceLocation templateId) {
            for (GrandStructureCatalog.StructureSpec s : GrandStructureCatalog.all()) {
                for (GrandStructureCatalog.Segment seg : s.segments()) {
                    if (seg.template().equals(templateId)) {
                        return new Vec3i(seg.sizeX(), seg.sizeY(), seg.sizeZ());
                    }
                }
            }
            return null;
        }
        @Override public GrandStructurePlacer.BlockClassification classifyBlock(BlockPos pos) {
            return classes.getOrDefault(pos, GrandStructurePlacer.BlockClassification.AIR_OR_REPLACEABLE);
        }
        @Override public int countProtectedEntities(BlockPos min, BlockPos max) { return protectedEntities; }
        @Override public GrandStructurePlacer.BlockSnapshot captureSnapshot(BlockPos pos) {
            CompoundTag tag = nbts.get(pos);
            return new GrandStructurePlacer.BlockSnapshot(pos, currentState(pos), tag == null ? null : tag.copy());
        }
        @Override public void cancelStaleCleanups(BlockPos min, BlockPos max) {}
        @Override public boolean placeSegment(GrandStructureCatalog.Segment segment, BlockPos segOrigin) {
            int idx = placedSegmentsCount;
            if (idx == throwSegmentAtIndex) {
                throw new IllegalStateException("Simulated segment placement crash");
            }
            if (idx == failSegmentAtIndex) {
                return false;
            }
            // Mutate blocks inside segment footprint to prove rollback restores them
            BlockPos probe = segOrigin.offset(Math.min(2, segment.sizeX() - 1), 1, Math.min(2, segment.sizeZ() - 1));
            blocks.put(probe, "cobbleroyale:placed_" + idx);
            nbts.remove(probe);
            if (!liveEntities.isEmpty()) {
                // Simulate prior entity removed and a phantom dropped-item entity spawned during failed segment
                liveEntities.clear();
                UUID spawnedId = UUID.randomUUID();
                CompoundTag dropTag = new CompoundTag();
                dropTag.putString("id", "minecraft:item");
                liveEntities.put(spawnedId, new GrandStructurePlacer.EntitySnapshot(spawnedId, dropTag, 2.5, 65.0, 2.5));
            }
            placedSegmentsCount++;
            return true;
        }
        @Override public List<GrandStructurePlacer.EntitySnapshot> captureEntities(BlockPos min, BlockPos max) {
            return List.copyOf(liveEntities.values());
        }
        @Override public GrandStructurePlacer.EntityRollbackSummary rollbackEntities(
                BlockPos min, BlockPos max, List<GrandStructurePlacer.EntitySnapshot> priorEntities) {
            Set<UUID> priorIds = new HashSet<>();
            for (GrandStructurePlacer.EntitySnapshot e : priorEntities) {
                priorIds.add(e.uuid());
            }
            int purged = 0;
            for (UUID id : List.copyOf(liveEntities.keySet())) {
                if (!priorIds.contains(id)) {
                    liveEntities.remove(id);
                    purged++;
                }
            }
            int restored = 0;
            for (GrandStructurePlacer.EntitySnapshot e : priorEntities) {
                liveEntities.put(e.uuid(), e);
                restored++;
            }
            lastPurgedSpawnedEntities = purged;
            lastRestoredPriorEntities = restored;
            return new GrandStructurePlacer.EntityRollbackSummary(purged, restored, true);
        }
        @Override public boolean verifyAnchor(BlockPos structureOrigin, GrandStructureCatalog.AnchorPlacement anchor) {
            verifyCalls++;
            return failVerificationAtCall < 0 || verifyCalls != failVerificationAtCall;
        }
        @Override public boolean restoreSnapshot(GrandStructurePlacer.BlockSnapshot snapshot) {
            blocks.put(snapshot.pos(), (String) snapshot.stateToken());
            if (snapshot.blockEntityTag() != null) {
                nbts.put(snapshot.pos(), snapshot.blockEntityTag().copy());
            } else {
                nbts.remove(snapshot.pos());
            }
            return true;
        }
    }
}
