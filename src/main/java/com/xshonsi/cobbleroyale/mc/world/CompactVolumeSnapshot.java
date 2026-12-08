package com.xshonsi.cobbleroyale.mc.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Compact paletted snapshot of an axis-aligned 3D world volume.
 *
 * <p>Replaces per-block {@code BlockPos} + {@code BlockSnapshot} boxing (tens of megabytes for
 * Grand Royale Palace's 258,048 positions) with:
 * <ul>
 *   <li>A deduplicated palette of block states (using {@link IdentityHashMap} when states are reference-unique
 *       like Minecraft {@code BlockState}, with {@link HashMap} fallback for value-equal test tokens).</li>
 *   <li>A flat {@code short[]} state index array (2 bytes/block = 516 KB for 258,048 blocks),
 *       promoting automatically to {@code int[]} only if a volume exceeds 32,767 distinct states.</li>
 *   <li>A sparse {@code Map<Integer, CompoundTag>} storing BlockEntity NBT strictly for positions
 *       that actually have a BlockEntity.</li>
 * </ul>
 *
 * <p>100% lossless: every block state and every BlockEntity NBT tag can be restored identically.
 */
public final class CompactVolumeSnapshot {
    private static final int SHORT_PALETTE_LIMIT = Short.MAX_VALUE;

    private final BlockPos origin;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final int volume;
    private final List<Object> palette = new ArrayList<>(32);
    private final IdentityHashMap<Object, Integer> identityIndex = new IdentityHashMap<>(32);
    private final Map<Object, Integer> equalsIndex;
    private short[] narrowIds;
    private int[] wideIds;
    private Map<Integer, CompoundTag> blockEntityTags;
    private int nonDefaultCount;
    private long captureNanos;

    public CompactVolumeSnapshot(BlockPos origin, int sizeX, int sizeY, int sizeZ,
                                 Object defaultStateToken, boolean useIdentityPalette) {
        this.origin = Objects.requireNonNull(origin, "origin").immutable();
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) {
            throw new IllegalArgumentException("Snapshot dimensions must be positive");
        }
        long volLong = (long) sizeX * sizeY * sizeZ;
        if (volLong > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Snapshot volume overflows int: " + volLong);
        }
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.volume = (int) volLong;
        this.narrowIds = new short[this.volume];
        this.equalsIndex = useIdentityPalette ? null : new HashMap<>(32);
        if (defaultStateToken != null) {
            internState(defaultStateToken);
        }
    }

    public BlockPos origin() {
        return origin;
    }

    public int sizeX() {
        return sizeX;
    }

    public int sizeY() {
        return sizeY;
    }

    public int sizeZ() {
        return sizeZ;
    }

    public int volume() {
        return volume;
    }

    public int paletteSize() {
        return palette.size();
    }

    public int blockEntityCount() {
        return blockEntityTags == null ? 0 : blockEntityTags.size();
    }

    public int nonDefaultCount() {
        return nonDefaultCount;
    }

    public long captureNanos() {
        return captureNanos;
    }

    public void setCaptureNanos(long captureNanos) {
        this.captureNanos = captureNanos;
    }

    /** Linear index in [0, volume): Y-major then Z then X for cache-friendly horizontal scans. */
    public int index(int dx, int dy, int dz) {
        return (dy * sizeZ + dz) * sizeX + dx;
    }

    public int dxOf(int idx) {
        return idx % sizeX;
    }

    public int dzOf(int idx) {
        return (idx / sizeX) % sizeZ;
    }

    public int dyOf(int idx) {
        return idx / (sizeX * sizeZ);
    }

    public int internState(Object stateToken) {
        Objects.requireNonNull(stateToken, "stateToken");
        Integer existing = equalsIndex == null ? identityIndex.get(stateToken) : equalsIndex.get(stateToken);
        if (existing != null) {
            return existing;
        }
        int id = palette.size();
        palette.add(stateToken);
        if (equalsIndex == null) {
            identityIndex.put(stateToken, id);
        } else {
            equalsIndex.put(stateToken, id);
        }
        if (id > SHORT_PALETTE_LIMIT && wideIds == null) {
            promoteToWide();
        }
        return id;
    }

    public void set(int dx, int dy, int dz, Object stateToken, CompoundTag blockEntityTag) {
        int idx = index(dx, dy, dz);
        int stateId = internState(stateToken);
        setByIndex(idx, stateId, blockEntityTag);
    }

    public void setByIndex(int idx, int stateId, CompoundTag blockEntityTag) {
        if (wideIds != null) {
            wideIds[idx] = stateId;
        } else {
            narrowIds[idx] = (short) stateId;
        }
        if (stateId != 0) {
            nonDefaultCount++;
        }
        if (blockEntityTag != null) {
            if (blockEntityTags == null) {
                blockEntityTags = new HashMap<>(16);
            }
            blockEntityTags.put(idx, blockEntityTag);
        }
    }

    /** Fast-path fill for uniform regions (e.g. an all-air LevelChunkSection slice). */
    public void fillBox(int minDx, int maxDxExclusive, int minDy, int maxDyExclusive,
                        int minDz, int maxDzExclusive, int stateId) {
        if (stateId == 0 && wideIds == null) {
            // Backing short[] is already zero-initialized to palette index 0!
            return;
        }
        for (int dy = minDy; dy < maxDyExclusive; dy++) {
            int yBase = dy * sizeZ;
            for (int dz = minDz; dz < maxDzExclusive; dz++) {
                int from = (yBase + dz) * sizeX + minDx;
                int to = (yBase + dz) * sizeX + maxDxExclusive;
                if (wideIds != null) {
                    Arrays.fill(wideIds, from, to, stateId);
                } else {
                    Arrays.fill(narrowIds, from, to, (short) stateId);
                }
            }
        }
        if (stateId != 0) {
            nonDefaultCount += (maxDxExclusive - minDx) * (maxDyExclusive - minDy) * (maxDzExclusive - minDz);
        }
    }

    public Object stateAt(int idx) {
        int id = wideIds != null ? wideIds[idx] : (narrowIds[idx] & 0xFFFF);
        return palette.get(id);
    }

    public Object stateAt(int dx, int dy, int dz) {
        return stateAt(index(dx, dy, dz));
    }

    public CompoundTag blockEntityTagAt(int idx) {
        return blockEntityTags == null ? null : blockEntityTags.get(idx);
    }

    public CompoundTag blockEntityTagAt(int dx, int dy, int dz) {
        return blockEntityTagAt(index(dx, dy, dz));
    }

    public BlockPos worldPos(int idx) {
        return new BlockPos(origin.getX() + dxOf(idx), origin.getY() + dyOf(idx), origin.getZ() + dzOf(idx));
    }

    public long estimatedHeapBytes() {
        long arrayBytes = wideIds != null ? (long) wideIds.length * 4L : (long) narrowIds.length * 2L;
        long paletteBytes = (long) palette.size() * 64L;
        long beBytes = blockEntityTags == null ? 0L : (long) blockEntityTags.size() * 256L;
        return arrayBytes + paletteBytes + beBytes;
    }

    private void promoteToWide() {
        wideIds = new int[volume];
        for (int i = 0; i < volume; i++) {
            wideIds[i] = narrowIds[i] & 0xFFFF;
        }
        narrowIds = null;
    }
}
