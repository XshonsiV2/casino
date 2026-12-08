package com.xshonsi.cobbleroyale.mc.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exhaustive fault-injection, transactional safety, snapshot compactness, and admin-command
 * authorization tests for Phase 6 (6B, 6C, 6D, 6I).
 */
final class GrandStructureTransactionalTest {

    @BeforeEach
    void resetState() {
        GrandStructurePlacer.clearTransientStateForTests();
    }

    @Test
    void verifyAnchorExceptionNowTriggersCompleteRollbackInsteadOfEscaping() {
        FaultWorld world = new FaultWorld();
        BlockPos origin = new BlockPos(0, 64, 0);
        BlockPos probe = origin.offset(2, 1, 2);
        CompoundTag chestTag = new CompoundTag();
        chestTag.putString("LootMarker", "diamond_stack_64");
        world.seedBlock(probe, "minecraft:chest", GrandStructurePlacer.BlockClassification.CONTAINER, chestTag);
        world.throwVerifyAtCall = 3;

        GrandStructurePlacer.PlacementResult res = GrandStructurePlacer.place(
                world, origin, "salon_royale", UUID.randomUUID(), GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);

        assertFalse(res.success(), "Exception in verifyAnchor must never succeed");
        assertTrue(res.rolledBack(), "Exception in verifyAnchor must trigger rollback");
        assertTrue(res.rollbackComplete(), "Rollback must complete 100%");
        assertEquals(GrandStructurePlacer.PlacementOutcome.ROLLED_BACK_COMPLETE, res.outcome());
        assertEquals("minecraft:chest", world.blockAt(probe));
        assertEquals("diamond_stack_64", world.nbtAt(probe).getString("LootMarker"));
        assertTrue(world.markerCleared, "Completed rollback cleans advisory in-flight marker");
        assertTrue(GrandStructurePlacer.recentIncidents().isEmpty());
    }

    @Test
    void preMutationFailuresInSnapshotEntityCaptureAndPrepareReturnFailedNoMutation() {
        BlockPos origin = new BlockPos(0, 64, 0);
        BlockPos probe = origin.offset(2, 1, 2);

        // 1. Snapshot capture throws
        FaultWorld snapFail = new FaultWorld();
        snapFail.seedBlock(probe, "minecraft:stone", GrandStructurePlacer.BlockClassification.NATURAL_TERRAIN, null);
        snapFail.throwOnSnapshotAtCall = 10;
        var resSnap = GrandStructurePlacer.place(snapFail, origin, "salon_royale", UUID.randomUUID(),
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertFalse(resSnap.success());
        assertFalse(resSnap.rolledBack());
        assertEquals(GrandStructurePlacer.PlacementOutcome.FAILED_NO_MUTATION, resSnap.outcome());
        assertEquals(0, snapFail.segmentsPlaced);
        assertEquals("minecraft:stone", snapFail.blockAt(probe));

        // 2. Entity capture throws
        FaultWorld entFail = new FaultWorld();
        entFail.seedBlock(probe, "minecraft:stone", GrandStructurePlacer.BlockClassification.NATURAL_TERRAIN, null);
        entFail.throwOnEntityCapture = true;
        var resEnt = GrandStructurePlacer.place(entFail, origin, "salon_royale", UUID.randomUUID(),
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertEquals(GrandStructurePlacer.PlacementOutcome.FAILED_NO_MUTATION, resEnt.outcome());
        assertFalse(resEnt.rolledBack());
        assertEquals(0, entFail.segmentsPlaced);

        // 3. Preparation (in-flight marker write) throws
        FaultWorld prepFail = new FaultWorld();
        prepFail.seedBlock(probe, "minecraft:stone", GrandStructurePlacer.BlockClassification.NATURAL_TERRAIN, null);
        prepFail.throwOnMarkerWrite = true;
        var resPrep = GrandStructurePlacer.place(prepFail, origin, "salon_royale", UUID.randomUUID(),
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertEquals(GrandStructurePlacer.PlacementOutcome.FAILED_NO_MUTATION, resPrep.outcome());
        assertFalse(resPrep.rolledBack());
        assertEquals(0, prepFail.segmentsPlaced);
    }

    @Test
    void firstMiddleLastSegmentAndCleanupFailuresAllRollbackCompletely() {
        BlockPos origin = new BlockPos(10, 64, 10);
        BlockPos probe = origin.offset(2, 1, 2);

        // First segment (0), middle segment (1), last segment (3) of salon_royale (4 segments)
        for (int segIdx : new int[]{0, 1, 3}) {
            FaultWorld world = new FaultWorld();
            world.seedBlock(probe, "minecraft:grass_block", GrandStructurePlacer.BlockClassification.NATURAL_TERRAIN, null);
            world.throwSegmentAtIndex = segIdx;
            var res = GrandStructurePlacer.place(world, origin, "salon_royale", UUID.randomUUID(),
                    GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
            assertEquals(GrandStructurePlacer.PlacementOutcome.ROLLED_BACK_COMPLETE, res.outcome(),
                    "Segment " + segIdx + " exception must roll back cleanly");
            assertEquals(segIdx, res.segmentsPlaced());
            assertEquals("minecraft:grass_block", world.blockAt(probe));
        }

        // Post-placement cleanup (cancelStaleCleanups) throws after all segments placed and verified
        FaultWorld cleanupFail = new FaultWorld();
        cleanupFail.seedBlock(probe, "minecraft:dirt", GrandStructurePlacer.BlockClassification.NATURAL_TERRAIN, null);
        cleanupFail.throwOnCancelCleanups = true;
        var resCleanup = GrandStructurePlacer.place(cleanupFail, origin, "salon_royale", UUID.randomUUID(),
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertFalse(resCleanup.success());
        assertEquals(GrandStructurePlacer.PlacementOutcome.ROLLED_BACK_COMPLETE, resCleanup.outcome());
        assertEquals(4, resCleanup.segmentsPlaced());
        assertEquals("minecraft:dirt", cleanupFail.blockAt(probe));
    }

    @Test
    void incompleteAndAmbiguousRollbacksPreserveEvidenceAndNeverClearCrashMarker() {
        BlockPos origin = new BlockPos(0, 64, 0);

        // Case 1: Block restore returns false -> ROLLED_BACK_INCOMPLETE + preserved incident + retained snapshot
        FaultWorld partialWorld = new FaultWorld();
        partialWorld.failSegmentAtIndex = 1;
        partialWorld.failRestoreAtCall = 5;
        var partial = GrandStructurePlacer.place(partialWorld, origin, "salon_royale", UUID.randomUUID(),
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertFalse(partial.success());
        assertTrue(partial.rolledBack());
        assertFalse(partial.rollbackComplete());
        assertEquals(GrandStructurePlacer.PlacementOutcome.ROLLED_BACK_INCOMPLETE, partial.outcome());
        assertNotNull(partial.incidentId());
        assertFalse(partialWorld.markerCleared, "Incomplete rollback must NOT delete crash marker");
        assertTrue(GrandStructurePlacer.retainedSnapshot(partial.incidentId()).isPresent(),
                "Incomplete rollback must retain snapshot evidence");

        // Case 2: Block restore throws RuntimeException -> AMBIGUOUS_REQUIRES_ADMIN
        FaultWorld ambiguousWorld = new FaultWorld();
        ambiguousWorld.failSegmentAtIndex = 1;
        ambiguousWorld.throwRestoreAtCall = 7;
        var ambiguous = GrandStructurePlacer.place(ambiguousWorld, origin, "salon_royale", UUID.randomUUID(),
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertFalse(ambiguous.success());
        assertTrue(ambiguous.rolledBack());
        assertFalse(ambiguous.rollbackComplete());
        assertEquals(GrandStructurePlacer.PlacementOutcome.AMBIGUOUS_REQUIRES_ADMIN, ambiguous.outcome());
        assertNotNull(ambiguous.incidentId());
        assertFalse(ambiguousWorld.markerCleared, "Ambiguous rollback must NOT delete crash marker");
        assertEquals(2, GrandStructurePlacer.recentIncidents().size());

        // Case 3: Entity rollback throws -> AMBIGUOUS_REQUIRES_ADMIN
        FaultWorld entErrWorld = new FaultWorld();
        entErrWorld.failSegmentAtIndex = 1;
        entErrWorld.throwOnEntityRollback = true;
        var entErr = GrandStructurePlacer.place(entErrWorld, origin, "salon_royale", UUID.randomUUID(),
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertEquals(GrandStructurePlacer.PlacementOutcome.AMBIGUOUS_REQUIRES_ADMIN, entErr.outcome());
        assertNotNull(entErr.incidentId());
    }

    @Test
    void nonPlayerConfirmationActorsAreStrictlyIsolatedEvenAtPermissionLevelTwo() {
        FaultWorld world = new FaultWorld();
        BlockPos origin = new BlockPos(0, 64, 0);
        world.seedBlock(origin.offset(3, 1, 3), "minecraft:chest",
                GrandStructurePlacer.BlockClassification.CONTAINER, null);

        var console = GrandStructurePlacer.ConfirmationActor.forNonPlayer(
                "console", "Server", "minecraft:overworld", BlockPos.ZERO, 4);
        var cmdBlockA = GrandStructurePlacer.ConfirmationActor.forNonPlayer(
                "command_source", "@", "minecraft:overworld", new BlockPos(10, 64, 10), 2);
        var cmdBlockB = GrandStructurePlacer.ConfirmationActor.forNonPlayer(
                "command_source", "@", "minecraft:overworld", new BlockPos(12, 64, 10), 2);
        var rcon = GrandStructurePlacer.ConfirmationActor.forNonPlayer(
                "rcon", "Rcon", "minecraft:overworld", BlockPos.ZERO, 4);

        var req = GrandStructurePlacer.place(world, origin, "salon_royale", console,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, false);
        assertTrue(req.confirmationRequired());
        String token = req.inspection().confirmationToken();
        assertFalse(token.isEmpty());

        // Command block A, command block B, and RCON must ALL be rejected from redeeming console's token
        assertFalse(GrandStructurePlacer.confirmAndExecute(world, cmdBlockA, token,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME).success());
        assertFalse(GrandStructurePlacer.confirmAndExecute(world, cmdBlockB, token,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME).success());
        assertFalse(GrandStructurePlacer.confirmAndExecute(world, rcon, token,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME).success());

        // Console itself succeeds
        var ok = GrandStructurePlacer.confirmAndExecute(world, console, token,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME);
        assertTrue(ok.success());
        assertEquals(GrandStructurePlacer.PlacementOutcome.SUCCESS, ok.outcome());

        // Command block A token cannot be redeemed by command block B
        var reqA = GrandStructurePlacer.place(world, origin, "salon_royale", cmdBlockA,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, false);
        String tokenA = reqA.inspection().confirmationToken();
        assertFalse(GrandStructurePlacer.confirmAndExecute(world, cmdBlockB, tokenA,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME).success());
        assertTrue(GrandStructurePlacer.confirmAndExecute(world, cmdBlockA, tokenA,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME).success());
    }

    @Test
    void activeSessionsSeatedPlayersAndPendingFundedSettlementsHardBlockPlaceAndRemove() {
        BlockPos origin = new BlockPos(0, 64, 0);
        var admin = GrandStructurePlacer.ConfirmationActor.forPlayer(UUID.randomUUID());

        // Pending funded settlement hard-blocks even confirmed place and confirmed remove
        FaultWorld fundedWorld = new FaultWorld();
        fundedWorld.activeTables = new GrandStructurePlacer.ActiveTableSummary(4, 1, 2, 1);
        var placeBlocked = GrandStructurePlacer.place(fundedWorld, origin, "salon_royale", admin,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertFalse(placeBlocked.success());
        assertEquals(GrandStructurePlacer.PlacementOutcome.FAILED_NO_MUTATION, placeBlocked.outcome());
        assertTrue(placeBlocked.message().contains("pending funded economic settlements"));
        assertEquals(0, fundedWorld.segmentsPlaced);

        var removeBlocked = GrandStructurePlacer.remove(fundedWorld, origin, "salon_royale", admin,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertFalse(removeBlocked.success());
        assertEquals(GrandStructurePlacer.PlacementOutcome.FAILED_NO_MUTATION, removeBlocked.outcome());
        assertEquals(0, fundedWorld.segmentsCleared);

        // Idle casino tables require confirmation and succeed once confirmed
        FaultWorld idleWorld = new FaultWorld();
        idleWorld.activeTables = new GrandStructurePlacer.ActiveTableSummary(4, 0, 0, 0);
        var removeNeedsConfirm = GrandStructurePlacer.remove(idleWorld, origin, "salon_royale", admin,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, false);
        assertTrue(removeNeedsConfirm.confirmationRequired());
        String removeToken = removeNeedsConfirm.inspection().confirmationToken();
        var removed = GrandStructurePlacer.confirmAndExecute(idleWorld, admin, removeToken,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME);
        assertTrue(removed.success());
        assertEquals(4, idleWorld.segmentsCleared);

        // Removal failure rolls back cleanly
        FaultWorld removeFailWorld = new FaultWorld();
        BlockPos probe = origin.offset(2, 1, 2);
        removeFailWorld.seedBlock(probe, "cobbleroyale:slots_grand",
                GrandStructurePlacer.BlockClassification.EXISTING_BUILD, null);
        removeFailWorld.failClearAtSegment = 2;
        var rolledBack = GrandStructurePlacer.remove(removeFailWorld, origin, "salon_royale", admin,
                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
        assertFalse(rolledBack.success());
        assertEquals(GrandStructurePlacer.PlacementOutcome.ROLLED_BACK_COMPLETE, rolledBack.outcome());
        assertEquals("cobbleroyale:slots_grand", removeFailWorld.blockAt(probe));
    }

    @Test
    void compactVolumeSnapshotMemoryAndWidePalettePromotionAreExact() {
        // Palace volume (258,048 blocks) with 20 distinct states fits in ~517 KB (vs ~35-96 MB boxed)
        CompactVolumeSnapshot palaceSnap = new CompactVolumeSnapshot(
                new BlockPos(0, 64, 0), 96, 28, 96, "minecraft:air", false);
        for (int i = 0; i < 20; i++) {
            palaceSnap.set(i, 0, 0, "minecraft:state_" + i, null);
        }
        CompoundTag be = new CompoundTag();
        be.putInt("Gold", 999);
        palaceSnap.set(5, 1, 5, "minecraft:chest", be);

        assertEquals(258_048, palaceSnap.volume());
        assertEquals(22, palaceSnap.paletteSize());
        assertEquals(1, palaceSnap.blockEntityCount());
        assertTrue(palaceSnap.estimatedHeapBytes() < 600_000L,
                "Palace CompactVolumeSnapshot must stay under 600 KB, got " + palaceSnap.estimatedHeapBytes());
        assertEquals("minecraft:chest", palaceSnap.stateAt(5, 1, 5));
        assertEquals(999, palaceSnap.blockEntityTagAt(5, 1, 5).getInt("Gold"));
        assertEquals("minecraft:air", palaceSnap.stateAt(50, 15, 50));

        // Verify wide-palette automatic promotion (> 32,767 unique states)
        CompactVolumeSnapshot wide = new CompactVolumeSnapshot(BlockPos.ZERO, 200, 1, 200, "s0", false);
        for (int i = 1; i <= 33_000; i++) {
            wide.set(i % 200, 0, i / 200, "s" + i, null);
        }
        assertEquals(33_001, wide.paletteSize());
        assertEquals("s33000", wide.stateAt(33_000 % 200, 0, 33_000 / 200));
        assertEquals("s1", wide.stateAt(1, 0, 0));
    }

    @Test
    void structureFloorFootprintsAndFourWayRotationsAreExactAndBijective() {
        var palace = GrandStructureCatalog.byId("grand_royale_palace");
        var salon = GrandStructureCatalog.byId("salon_royale");
        assertEquals(8_740, palace.floorFootprint().columnCount());
        assertEquals(2_530, salon.floorFootprint().columnCount());

        for (GrandStructureCatalog.StructureSpec spec : GrandStructureCatalog.all()) {
            GrandStructureCatalog.FloorFootprint fp = spec.floorFootprint();
            for (Rotation rot : Rotation.values()) {
                int rX = spec.rotatedSizeX(rot);
                int rZ = spec.rotatedSizeZ(rot);
                int count = 0;
                for (int rx = 0; rx < rX; rx++) {
                    for (int rz = 0; rz < rZ; rz++) {
                        if (fp.hasFloorRotated(rx, rz, rot)) {
                            count++;
                        }
                    }
                }
                assertEquals(fp.columnCount(), count,
                        "Rotated floor footprint count mismatch for " + spec.id() + " rot=" + rot);
            }
        }
    }

    private static final class FaultWorld implements GrandStructurePlacer.PlacementWorld {
        final Map<BlockPos, String> blocks = new HashMap<>();
        final Map<BlockPos, GrandStructurePlacer.BlockClassification> classes = new HashMap<>();
        final Map<BlockPos, CompoundTag> nbts = new HashMap<>();
        GrandStructurePlacer.ActiveTableSummary activeTables = GrandStructurePlacer.ActiveTableSummary.EMPTY;
        int throwOnSnapshotAtCall = -1;
        boolean throwOnEntityCapture;
        boolean throwOnMarkerWrite;
        int failSegmentAtIndex = -1;
        int throwSegmentAtIndex = -1;
        int throwVerifyAtCall = -1;
        boolean throwOnCancelCleanups;
        int failRestoreAtCall = -1;
        int throwRestoreAtCall = -1;
        boolean throwOnEntityRollback;
        int failClearAtSegment = -1;

        int snapshotCalls;
        int segmentsPlaced;
        int segmentsCleared;
        int verifyCalls;
        int restoreCalls;
        boolean markerCleared;

        void seedBlock(BlockPos pos, String state, GrandStructurePlacer.BlockClassification cls, CompoundTag nbt) {
            blocks.put(pos.immutable(), state);
            classes.put(pos.immutable(), cls);
            if (nbt != null) {
                nbts.put(pos.immutable(), nbt.copy());
            }
        }

        String blockAt(BlockPos pos) {
            return blocks.getOrDefault(pos, "minecraft:air");
        }

        CompoundTag nbtAt(BlockPos pos) {
            return nbts.get(pos);
        }

        @Override public String dimensionId() { return "minecraft:overworld"; }
        @Override public long currentTick() { return 2000L; }
        @Override public int minBuildHeight() { return -64; }
        @Override public int maxBuildHeight() { return 320; }
        @Override public boolean isWithinWorldBorder(BlockPos pos) { return true; }
        @Override public boolean isChunkLoaded(int cx, int cz) { return true; }
        @Override public boolean isTemplateAvailable(ResourceLocation id) { return true; }
        @Override public Vec3i templateSize(ResourceLocation id) {
            for (var s : GrandStructureCatalog.all()) {
                for (var seg : s.segments()) {
                    if (seg.template().equals(id)) {
                        return new Vec3i(seg.sizeX(), seg.sizeY(), seg.sizeZ());
                    }
                }
            }
            return null;
        }
        @Override public GrandStructurePlacer.BlockClassification classifyBlock(BlockPos pos) {
            return classes.getOrDefault(pos, GrandStructurePlacer.BlockClassification.AIR_OR_REPLACEABLE);
        }
        @Override public int countProtectedEntities(BlockPos min, BlockPos max) { return 0; }
        @Override public GrandStructurePlacer.ActiveTableSummary inspectActiveTables(BlockPos min, BlockPos max) {
            return activeTables;
        }
        @Override public GrandStructurePlacer.BlockSnapshot captureSnapshot(BlockPos pos) {
            snapshotCalls++;
            if (throwOnSnapshotAtCall > 0 && snapshotCalls == throwOnSnapshotAtCall) {
                throw new IllegalStateException("Injected snapshot capture fault");
            }
            CompoundTag t = nbts.get(pos);
            return new GrandStructurePlacer.BlockSnapshot(pos, blockAt(pos), t == null ? null : t.copy());
        }
        @Override public List<GrandStructurePlacer.EntitySnapshot> captureEntities(BlockPos min, BlockPos max) {
            if (throwOnEntityCapture) {
                throw new IllegalStateException("Injected entity capture fault");
            }
            return List.of();
        }
        @Override public void writeInFlightMarker(GrandStructurePlacer.OperationKind op, String id,
                                                  BlockPos origin, BlockPos maxCorner) {
            markerCleared = false;
            if (throwOnMarkerWrite) {
                throw new IllegalStateException("Injected marker write fault");
            }
        }
        @Override public void clearInFlightMarker() {
            markerCleared = true;
        }
        @Override public void cancelStaleCleanups(BlockPos min, BlockPos max) {
            if (throwOnCancelCleanups) {
                throw new IllegalStateException("Injected cleanup fault");
            }
        }
        @Override public boolean placeSegment(GrandStructureCatalog.Segment seg, BlockPos segOrigin) {
            int idx = segmentsPlaced;
            if (idx == throwSegmentAtIndex) {
                throw new IllegalStateException("Injected segment exception at " + idx);
            }
            if (idx == failSegmentAtIndex) {
                return false;
            }
            BlockPos probe = segOrigin.offset(Math.min(2, seg.sizeX() - 1), 1, Math.min(2, seg.sizeZ() - 1));
            blocks.put(probe, "cobbleroyale:placed_" + idx);
            nbts.remove(probe);
            segmentsPlaced++;
            return true;
        }
        @Override public boolean clearSegmentFootprint(GrandStructureCatalog.StructureSpec spec,
                                                       GrandStructureCatalog.Segment seg,
                                                       BlockPos structureOrigin, BlockPos segOrigin) {
            int idx = segmentsCleared;
            if (idx == failClearAtSegment) {
                return false;
            }
            BlockPos probe = segOrigin.offset(Math.min(2, seg.sizeX() - 1), 1, Math.min(2, seg.sizeZ() - 1));
            blocks.put(probe, "minecraft:air");
            segmentsCleared++;
            return true;
        }
        @Override public boolean verifyAnchor(BlockPos structureOrigin, GrandStructureCatalog.AnchorPlacement anchor) {
            verifyCalls++;
            if (throwVerifyAtCall > 0 && verifyCalls == throwVerifyAtCall) {
                throw new IllegalStateException("Injected verifyAnchor crash at " + verifyCalls);
            }
            return true;
        }
        @Override public boolean restoreSnapshot(GrandStructurePlacer.BlockSnapshot snapshot) {
            restoreCalls++;
            if (throwRestoreAtCall > 0 && restoreCalls == throwRestoreAtCall) {
                throw new IllegalStateException("Injected restore crash at " + restoreCalls);
            }
            if (failRestoreAtCall > 0 && restoreCalls == failRestoreAtCall) {
                return false;
            }
            blocks.put(snapshot.pos(), (String) snapshot.stateToken());
            if (snapshot.blockEntityTag() != null) {
                nbts.put(snapshot.pos(), snapshot.blockEntityTag().copy());
            } else {
                nbts.remove(snapshot.pos());
            }
            return true;
        }
        @Override public GrandStructurePlacer.EntityRollbackSummary rollbackEntities(
                BlockPos min, BlockPos max, List<GrandStructurePlacer.EntitySnapshot> priorEntities) {
            if (throwOnEntityRollback) {
                throw new IllegalStateException("Injected entity rollback crash");
            }
            return GrandStructurePlacer.EntityRollbackSummary.EMPTY;
        }
    }
}
