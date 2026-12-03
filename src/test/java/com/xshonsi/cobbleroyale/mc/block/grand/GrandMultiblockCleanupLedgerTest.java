package com.xshonsi.cobbleroyale.mc.block.grand;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies unloaded-chunk multiblock orphan reconciliation (bounded queue, chunk-key drain,
 * deduplication, replacement protection, persistence roundtrip) and all 31 Grand assembly manifests.
 */
final class GrandMultiblockCleanupLedgerTest {

    @Test
    void enqueuesDeduplicatesDrainsByChunkAndSurvivesNbtRestart() {
        GrandMultiblockCleanupLedger.CleanupQueue queue = new GrandMultiblockCleanupLedger.CleanupQueue(100);
        BlockPos root = new BlockPos(15, 64, 15);
        BlockPos partA = new BlockPos(16, 64, 15); // chunk (1, 0)
        BlockPos partB = new BlockPos(17, 65, 15); // chunk (1, 0)
        BlockPos partC = new BlockPos(15, 64, 16); // chunk (0, 1)

        var pA = new GrandMultiblockCleanupLedger.PendingPart("cobbleroyale:mines_grand", root, Direction.NORTH, "p_3_0_2", partA, 10L);
        var pB = new GrandMultiblockCleanupLedger.PendingPart("cobbleroyale:mines_grand", root, Direction.NORTH, "p_4_1_2", partB, 10L);
        var pC = new GrandMultiblockCleanupLedger.PendingPart("cobbleroyale:mines_grand", root, Direction.NORTH, "p_2_0_3", partC, 10L);

        assertTrue(queue.enqueue(pA));
        assertFalse(queue.enqueue(pA), "Duplicate pending part must be deduplicated");
        assertTrue(queue.enqueue(pB));
        assertTrue(queue.enqueue(pC));
        assertEquals(3, queue.size());

        // Persist across simulated server restart
        CompoundTag saved = queue.saveToTag(new CompoundTag());
        GrandMultiblockCleanupLedger.CleanupQueue restored = new GrandMultiblockCleanupLedger.CleanupQueue(100);
        restored.loadFromTag(saved);
        assertEquals(3, restored.size());

        // Drain chunk (1, 0) -> leaves chunk (0, 1) untouched
        List<GrandMultiblockCleanupLedger.PendingPart> drained = restored.drainChunk(ChunkPos.asLong(partA));
        assertEquals(2, drained.size());
        assertEquals(1, restored.size());
        assertTrue(restored.drainChunk(ChunkPos.asLong(partA)).isEmpty(), "Second drain must be idempotent");

        List<GrandMultiblockCleanupLedger.PendingPart> drainedOther = restored.drainChunk(ChunkPos.asLong(partC));
        assertEquals(1, drainedOther.size());
        assertEquals(partC, drainedOther.getFirst().targetPos());
        assertTrue(restored.isEmpty());
    }

    @Test
    void newAssemblyPlacementAndStructureBoundsCancelStaleCleanups() {
        GrandMultiblockCleanupLedger.CleanupQueue queue = new GrandMultiblockCleanupLedger.CleanupQueue(100);
        BlockPos root = new BlockPos(10, 64, 10);
        BlockPos target1 = new BlockPos(16, 64, 10);
        BlockPos target2 = new BlockPos(50, 64, 50);

        queue.enqueue(new GrandMultiblockCleanupLedger.PendingPart(
                "cobbleroyale:boule_grand", root, Direction.EAST, "p_1_0_0", target1, 100L));
        queue.enqueue(new GrandMultiblockCleanupLedger.PendingPart(
                "cobbleroyale:crash_grand", new BlockPos(48, 64, 48), Direction.SOUTH, "p_2_0_2", target2, 100L));

        // Placing a new assembly at the exact same root/facing cancels target1 so new parts can NEVER be deleted
        int cancelled = queue.cancelForAssembly("cobbleroyale:boule_grand", root, Direction.EAST, List.of(root, target1));
        assertEquals(1, cancelled);
        assertEquals(1, queue.size());

        // Structure placement in bounds covering target2 cancels target2 cleanly
        assertEquals(1, queue.cancelInBounds(new BlockPos(40, 60, 40), new BlockPos(60, 80, 60)));
        assertTrue(queue.isEmpty());
    }

    @Test
    void boundedQueueEvictsOldestEntriesWithoutMemoryLeak() {
        GrandMultiblockCleanupLedger.CleanupQueue queue = new GrandMultiblockCleanupLedger.CleanupQueue(3);
        for (int i = 0; i < 6; i++) {
            queue.enqueue(new GrandMultiblockCleanupLedger.PendingPart(
                    "cobbleroyale:hilo_grand", new BlockPos(i * 10, 64, 0), Direction.NORTH,
                    "p_1_0_0", new BlockPos(i * 10 + 1, 64, 0), i));
        }
        assertEquals(3, queue.size());
        List<GrandMultiblockCleanupLedger.PendingPart> remaining = queue.snapshotAll();
        assertEquals(3L, remaining.get(0).queuedTick());
        assertEquals(4L, remaining.get(1).queuedTick());
        assertEquals(5L, remaining.get(2).queuedTick());
    }

    @Test
    void allThirtyOneGrandAssemblySpecsHaveBijectiveOffsetsValidLightAndConsistentRoots() {
        assertEquals(31, GrandAssemblyCatalog.all().size());
        for (GrandAssemblySpec spec : GrandAssemblyCatalog.all()) {
            assertNotNull(spec.rootPart(), "Missing rootPart in " + spec.key());
            assertTrue(spec.parts().contains(spec.rootPart()));
            assertFalse(spec.parts().isEmpty());

            for (GrandPart part : spec.parts()) {
                int light = spec.lightHint(part);
                assertTrue(light >= 0 && light <= 15, "Invalid light hint in " + spec.key());
            }

            for (Direction facing : Direction.Plane.HORIZONTAL) {
                Map<GrandPart, BlockPos> offsets = spec.offsets(facing);
                assertEquals(spec.parts().size(), offsets.size(),
                        "Offset count mismatch for " + spec.key() + " facing " + facing);
                assertEquals(BlockPos.ZERO, offsets.get(spec.rootPart()),
                        "Root offset must be ZERO for " + spec.key() + " facing " + facing);

                Set<BlockPos> uniqueOffsets = new HashSet<>(offsets.values());
                assertEquals(spec.parts().size(), uniqueOffsets.size(),
                        "Overlapping part offsets in " + spec.key() + " facing " + facing);

                BlockPos sampleRoot = new BlockPos(100, 64, -50);
                for (Map.Entry<GrandPart, BlockPos> entry : offsets.entrySet()) {
                    BlockPos partWorld = sampleRoot.offset(entry.getValue());
                    assertEquals(sampleRoot, spec.controllerPos(partWorld, facing, entry.getKey()),
                            "O(1) controllerPos inversion failed for " + spec.key());
                    assertNotNull(spec.collisionShape(entry.getKey(), facing));
                    assertNotNull(spec.outlineShape(entry.getKey(), facing));
                }
            }
        }
    }
}
