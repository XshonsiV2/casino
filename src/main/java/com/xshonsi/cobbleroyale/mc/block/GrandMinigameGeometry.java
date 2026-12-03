package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Pure coordinate math for Grand V3 multiblocks.
 * Matches {@link GrandRoulettePart#localToWorld(int, int, Direction)} exactly so art/code share one convention.
 */
public final class GrandMinigameGeometry {
    private GrandMinigameGeometry() {}

    /** Converts local (lx, ly, lz) offset from root (0,0,0) into a world offset for the given horizontal facing. */
    public static BlockPos localToWorld(int lx, int ly, int lz, Direction facing) {
        return switch (facing) {
            case NORTH -> new BlockPos(-lx, ly, lz);
            case EAST -> new BlockPos(-lz, ly, -lx);
            case SOUTH -> new BlockPos(lx, ly, -lz);
            case WEST -> new BlockPos(lz, ly, lx);
            default -> new BlockPos(-lx, ly, lz);
        };
    }

    /** Resolves root controller world position in O(1) from a secondary part position and its stored local offset. */
    public static BlockPos controllerPos(BlockPos partPos, int lx, int ly, int lz, Direction facing) {
        BlockPos off = localToWorld(lx, ly, lz, facing);
        return partPos.offset(-off.getX(), -off.getY(), -off.getZ());
    }

    /** Computes world-space mount position for a fractional local seat anchor relative to root block center. */
    public static Vec3 seatWorldPos(BlockPos rootPos, MinigameId.SeatAnchor anchor, Direction facing) {
        double lx = anchor.localX();
        double ly = anchor.localY();
        double lz = anchor.localZ();
        double dx;
        double dz;
        switch (facing) {
            case NORTH -> {
                dx = -lx;
                dz = lz;
            }
            case EAST -> {
                dx = -lz;
                dz = -lx;
            }
            case SOUTH -> {
                dx = lx;
                dz = -lz;
            }
            case WEST -> {
                dx = lz;
                dz = lx;
            }
            default -> {
                dx = -lx;
                dz = lz;
            }
        }
        return new Vec3(rootPos.getX() + 0.5 + dx, rootPos.getY() + ly + 0.02, rootPos.getZ() + 0.5 + dz);
    }

    /** Maps a clicked part's local coordinate to the nearest seat index (or -1 if not near front edge). */
    public static int nearestSeatIndex(MinigameId id, int lx, int lz) {
        var seats = id.seats();
        if (seats.isEmpty()) {
            return -1;
        }
        int best = 0;
        double bestDistSq = Double.MAX_VALUE;
        for (int i = 0; i < seats.size(); i++) {
            var anchor = seats.get(i);
            double dx = anchor.localX() - lx;
            double dz = anchor.localZ() - lz;
            double distSq = dx * dx + dz * dz;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = i;
            }
        }
        return best;
    }
}
