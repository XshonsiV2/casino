package com.xshonsi.cobbleroyale.mc.block.grand;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.mc.block.GrandRouletteBlock;
import com.xshonsi.cobbleroyale.mc.block.GrandRoulettePart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Bounded, persistent per-dimension reconciliation ledger for multiblock parts that belonged to
 * unloaded chunks when their assembly was destroyed.
 *
 * <p>Guarantees:
 * <ul>
 *   <li>Zero forced chunk loading during destruction.</li>
 *   <li>Zero global per-tick world scans (reconciles strictly on {@code ServerChunkEvents.CHUNK_LOAD} in O(1) per chunk).</li>
 *   <li>Strict protection against deleting newly placed assemblies at the same location via both
 *       explicit placement cancellation and live root-existence verification.</li>
 *   <li>Strict memory cap ({@value #MAX_PENDING_ENTRIES} pending parts per dimension) with oldest-first eviction.</li>
 *   <li>Persists across server restarts via {@link SavedData}.</li>
 * </ul>
 */
public final class GrandMultiblockCleanupLedger extends SavedData {
    public static final String DATA_NAME = "cobbleroyale_multiblock_cleanup";
    public static final int MAX_PENDING_ENTRIES = 4096;

    public record PendingPart(
            String blockId,
            BlockPos rootPos,
            Direction facing,
            String partName,
            BlockPos targetPos,
            long queuedTick
    ) {
        public PendingPart {
            Objects.requireNonNull(blockId, "blockId");
            rootPos = Objects.requireNonNull(rootPos, "rootPos").immutable();
            Objects.requireNonNull(facing, "facing");
            Objects.requireNonNull(partName, "partName");
            targetPos = Objects.requireNonNull(targetPos, "targetPos").immutable();
        }

        public long chunkKey() {
            return ChunkPos.asLong(targetPos);
        }

        public IdentityKey identityKey() {
            return new IdentityKey(blockId, rootPos, facing, partName, targetPos);
        }

        public CompoundTag toTag() {
            CompoundTag tag = new CompoundTag();
            tag.putString("BlockId", blockId);
            tag.putLong("RootPos", rootPos.asLong());
            tag.putString("Facing", facing.getSerializedName());
            tag.putString("Part", partName);
            tag.putLong("TargetPos", targetPos.asLong());
            tag.putLong("QueuedTick", queuedTick);
            return tag;
        }

        public static PendingPart fromTag(CompoundTag tag) {
            String blockId = tag.getString("BlockId");
            String part = tag.getString("Part");
            Direction facing = Direction.byName(tag.getString("Facing").toLowerCase(Locale.ROOT));
            if (blockId.isEmpty() || part.isEmpty() || facing == null || !facing.getAxis().isHorizontal()) {
                return null;
            }
            return new PendingPart(
                    blockId,
                    BlockPos.of(tag.getLong("RootPos")),
                    facing,
                    part,
                    BlockPos.of(tag.getLong("TargetPos")),
                    tag.getLong("QueuedTick")
            );
        }
    }

    public record IdentityKey(
            String blockId,
            BlockPos rootPos,
            Direction facing,
            String partName,
            BlockPos targetPos
    ) {}

    /**
     * Pure Minecraft-level-independent queue core for deterministic JUnit testing of chunk
     * reconciliation, bounding, deduplication, and replacement safety.
     */
    public static final class CleanupQueue {
        private final int maxEntries;
        private final Map<Long, List<PendingPart>> byChunk = new HashMap<>();
        private final LinkedHashSet<PendingPart> insertionOrder = new LinkedHashSet<>();
        private final Map<IdentityKey, PendingPart> byIdentity = new HashMap<>();

        public CleanupQueue() {
            this(MAX_PENDING_ENTRIES);
        }

        public CleanupQueue(int maxEntries) {
            if (maxEntries < 1) {
                throw new IllegalArgumentException("maxEntries must be >= 1");
            }
            this.maxEntries = maxEntries;
        }

        public int size() {
            return insertionOrder.size();
        }

        public boolean isEmpty() {
            return insertionOrder.isEmpty();
        }

        public boolean enqueue(PendingPart part) {
            Objects.requireNonNull(part, "part");
            IdentityKey key = part.identityKey();
            if (byIdentity.containsKey(key)) {
                return false;
            }
            while (insertionOrder.size() >= maxEntries) {
                Iterator<PendingPart> it = insertionOrder.iterator();
                if (!it.hasNext()) {
                    break;
                }
                PendingPart oldest = it.next();
                removeInternal(oldest);
            }
            insertionOrder.add(part);
            byIdentity.put(key, part);
            byChunk.computeIfAbsent(part.chunkKey(), ignored -> new ArrayList<>(4)).add(part);
            return true;
        }

        public List<PendingPart> drainChunk(long chunkKey) {
            List<PendingPart> list = byChunk.remove(chunkKey);
            if (list == null || list.isEmpty()) {
                return List.of();
            }
            for (PendingPart p : list) {
                insertionOrder.remove(p);
                byIdentity.remove(p.identityKey());
            }
            return List.copyOf(list);
        }

        public int cancelForAssembly(String blockId, BlockPos rootPos, Direction facing, Collection<BlockPos> occupied) {
            int removed = 0;
            Set<BlockPos> posSet = occupied == null || occupied.isEmpty() ? Set.of() : Set.copyOf(occupied);
            List<PendingPart> toRemove = new ArrayList<>();
            for (PendingPart p : insertionOrder) {
                boolean sameAssembly = p.blockId().equals(blockId) && p.rootPos().equals(rootPos)
                        && p.facing() == facing;
                boolean overlaps = !posSet.isEmpty() && posSet.contains(p.targetPos());
                if (sameAssembly || overlaps) {
                    toRemove.add(p);
                }
            }
            for (PendingPart p : toRemove) {
                removeInternal(p);
                removed++;
            }
            return removed;
        }

        public int cancelInBounds(BlockPos min, BlockPos max) {
            int minX = Math.min(min.getX(), max.getX());
            int minY = Math.min(min.getY(), max.getY());
            int minZ = Math.min(min.getZ(), max.getZ());
            int maxX = Math.max(min.getX(), max.getX());
            int maxY = Math.max(min.getY(), max.getY());
            int maxZ = Math.max(min.getZ(), max.getZ());
            List<PendingPart> toRemove = new ArrayList<>();
            for (PendingPart p : insertionOrder) {
                BlockPos t = p.targetPos();
                if (t.getX() >= minX && t.getX() <= maxX
                        && t.getY() >= minY && t.getY() <= maxY
                        && t.getZ() >= minZ && t.getZ() <= maxZ) {
                    toRemove.add(p);
                }
            }
            for (PendingPart p : toRemove) {
                removeInternal(p);
            }
            return toRemove.size();
        }

        public List<PendingPart> snapshotAll() {
            return List.copyOf(insertionOrder);
        }

        public CompoundTag saveToTag(CompoundTag root) {
            ListTag list = new ListTag();
            for (PendingPart part : insertionOrder) {
                list.add(part.toTag());
            }
            root.put("PendingParts", list);
            return root;
        }

        public void loadFromTag(CompoundTag root) {
            byChunk.clear();
            insertionOrder.clear();
            byIdentity.clear();
            if (!root.contains("PendingParts", Tag.TAG_LIST)) {
                return;
            }
            ListTag list = root.getList("PendingParts", Tag.TAG_COMPOUND);
            int limit = Math.min(list.size(), maxEntries);
            for (int i = 0; i < limit; i++) {
                PendingPart part = PendingPart.fromTag(list.getCompound(i));
                if (part != null) {
                    enqueue(part);
                }
            }
        }

        private void removeInternal(PendingPart part) {
            insertionOrder.remove(part);
            byIdentity.remove(part.identityKey());
            List<PendingPart> chunkList = byChunk.get(part.chunkKey());
            if (chunkList != null) {
                chunkList.remove(part);
                if (chunkList.isEmpty()) {
                    byChunk.remove(part.chunkKey());
                }
            }
        }
    }

    private final CleanupQueue queue = new CleanupQueue();

    private static final Factory<GrandMultiblockCleanupLedger> FACTORY = new Factory<>(
            GrandMultiblockCleanupLedger::new,
            GrandMultiblockCleanupLedger::load,
            DataFixTypes.LEVEL
    );

    public static GrandMultiblockCleanupLedger get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public static void enqueue(ServerLevel level, Block block, BlockPos rootPos, Direction facing,
                               String partName, BlockPos targetPos) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        GrandMultiblockCleanupLedger ledger = get(level);
        if (ledger.queue.enqueue(new PendingPart(id.toString(), rootPos, facing, partName, targetPos,
                level.getGameTime()))) {
            ledger.setDirty();
        }
    }

    public static void cancelForAssembly(ServerLevel level, Block block, BlockPos rootPos, Direction facing,
                                         Collection<BlockPos> occupied) {
        GrandMultiblockCleanupLedger ledger = get(level);
        if (ledger.queue.isEmpty()) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        if (ledger.queue.cancelForAssembly(id.toString(), rootPos, facing, occupied) > 0) {
            ledger.setDirty();
        }
    }

    public static void cancelInBounds(ServerLevel level, BlockPos min, BlockPos max) {
        GrandMultiblockCleanupLedger ledger = get(level);
        if (ledger.queue.isEmpty()) {
            return;
        }
        if (ledger.queue.cancelInBounds(min, max) > 0) {
            ledger.setDirty();
        }
    }

    /**
     * Reconciles any pending orphaned multiblock parts residing inside {@code chunkPos}.
     * Called strictly from {@code ServerChunkEvents.CHUNK_LOAD} — O(1) when chunk has no pending entries.
     */
    public static int onChunkLoad(ServerLevel level, ChunkPos chunkPos) {
        GrandMultiblockCleanupLedger ledger = get(level);
        if (ledger.queue.isEmpty()) {
            return 0;
        }
        List<PendingPart> pending = ledger.queue.drainChunk(chunkPos.toLong());
        if (pending.isEmpty()) {
            return 0;
        }
        ledger.setDirty();
        int cleaned = 0;
        for (PendingPart item : pending) {
            ResourceLocation resId = ResourceLocation.tryParse(item.blockId());
            if (resId == null || !BuiltInRegistries.BLOCK.containsKey(resId)) {
                continue;
            }
            Block expectedBlock = BuiltInRegistries.BLOCK.get(resId);
            if (!level.isLoaded(item.targetPos())) {
                continue;
            }
            if (expectedBlock instanceof AbstractGrandMultiblock grand) {
                if (isIntactGrandRootPresent(level, grand, item.rootPos(), item.facing())) {
                    continue; // A valid new assembly exists at this root — never delete its parts!
                }
                BlockState existing = level.getBlockState(item.targetPos());
                GrandPart expectedPart = grand.spec().partByName(item.partName());
                if (expectedPart != null && existing.is(grand)
                        && existing.getValue(AbstractGrandMultiblock.FACING) == item.facing()
                        && existing.getValue(grand.partProperty()).equals(expectedPart)) {
                    AbstractGrandMultiblock.runWhileClearing(() ->
                            level.setBlock(item.targetPos(), Blocks.AIR.defaultBlockState(),
                                    Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS));
                    cleaned++;
                }
            } else if (expectedBlock instanceof GrandRouletteBlock roulette) {
                if (isIntactRouletteRootPresent(level, roulette, item.rootPos(), item.facing())) {
                    continue;
                }
                BlockState existing = level.getBlockState(item.targetPos());
                if (existing.is(roulette)
                        && existing.getValue(GrandRouletteBlock.FACING) == item.facing()
                        && existing.getValue(GrandRouletteBlock.PART).getSerializedName().equals(item.partName())) {
                    GrandRouletteBlock.runWhileClearing(() ->
                            level.setBlock(item.targetPos(), Blocks.AIR.defaultBlockState(),
                                    Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS));
                    cleaned++;
                }
            }
        }
        if (cleaned > 0) {
            CobbleRoyale.LOGGER.info("Reconciled {} orphaned multiblock part(s) in chunk [{}, {}] ({})",
                    cleaned, chunkPos.x, chunkPos.z, level.dimension().location());
        }
        return cleaned;
    }

    private static boolean isIntactGrandRootPresent(ServerLevel level, AbstractGrandMultiblock grand,
                                                    BlockPos rootPos, Direction facing) {
        if (!level.isLoaded(rootPos)) {
            return false;
        }
        BlockState rootState = level.getBlockState(rootPos);
        return rootState.is(grand) && grand.isRoot(rootState)
                && rootState.getValue(AbstractGrandMultiblock.FACING) == facing;
    }

    private static boolean isIntactRouletteRootPresent(ServerLevel level, GrandRouletteBlock roulette,
                                                       BlockPos rootPos, Direction facing) {
        if (!level.isLoaded(rootPos)) {
            return false;
        }
        BlockState rootState = level.getBlockState(rootPos);
        return rootState.is(roulette) && rootState.getValue(GrandRouletteBlock.PART) == GrandRoulettePart.WHEEL_FL
                && rootState.getValue(GrandRouletteBlock.FACING) == facing;
    }

    private static GrandMultiblockCleanupLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        GrandMultiblockCleanupLedger ledger = new GrandMultiblockCleanupLedger();
        ledger.queue.loadFromTag(tag);
        return ledger;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return queue.saveToTag(tag);
    }

    public int pendingCount() {
        return queue.size();
    }
}
