package com.xshonsi.cobbleroyale.mc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * Parts of the 5x2 grand roulette table multiblock plus up to 6 integrated stools.
 * Local coordinates (lx, lz) assume standing in front of the table (-Z for NORTH facing):
 * - lx in 0..4 goes left-to-right (0..1 = 2x2 wheel section, 2..4 = 3x2 felt section)
 * - lz in 0..1 goes front-to-back (0 = front edge, 1 = dealer side)
 * - Stools sit at front (lz = -1, lx = 0..4) and right end (lx = 5, lz = 0).
 */
public enum GrandRoulettePart implements StringRepresentable {
    WHEEL_FL(0, 0, -1),
    WHEEL_FR(1, 0, -1),
    WHEEL_BL(0, 1, -1),
    WHEEL_BR(1, 1, -1),
    FELT_F1(2, 0, -1),
    FELT_F2(3, 0, -1),
    FELT_F3(4, 0, -1),
    FELT_B1(2, 1, -1),
    FELT_B2(3, 1, -1),
    FELT_B3(4, 1, -1),
    STOOL_0(0, -1, 0),
    STOOL_1(1, -1, 1),
    STOOL_2(2, -1, 2),
    STOOL_3(3, -1, 3),
    STOOL_4(4, -1, 4),
    STOOL_5(5, 0, 5);

    private final int lx;
    private final int lz;
    private final int seatIndex;
    private final String serialized;

    GrandRoulettePart(int lx, int lz, int seatIndex) {
        this.lx = lx;
        this.lz = lz;
        this.seatIndex = seatIndex;
        this.serialized = name().toLowerCase(Locale.ROOT);
    }

    public int localX() {
        return lx;
    }

    public int localZ() {
        return lz;
    }

    public int seatIndex() {
        return seatIndex;
    }

    public boolean isController() {
        return this == WHEEL_FL;
    }

    public boolean isStool() {
        return seatIndex >= 0;
    }

    public boolean isWheel() {
        return !isStool() && lx <= 1;
    }

    public static GrandRoulettePart stoolForSeat(int seatIndex) {
        for (GrandRoulettePart part : values()) {
            if (part.seatIndex == seatIndex) {
                return part;
            }
        }
        return STOOL_0;
    }

    /** World offset from the controller position to this part for the given table facing. */
    public BlockPos offset(Direction facing) {
        return localToWorld(lx, lz, facing);
    }

    /** Controller world position given this part's world position and facing. */
    public BlockPos controllerPos(BlockPos partPos, Direction facing) {
        BlockPos off = offset(facing);
        return partPos.offset(-off.getX(), 0, -off.getZ());
    }

    public static BlockPos localToWorld(int lx, int lz, Direction facing) {
        return switch (facing) {
            case NORTH -> new BlockPos(-lx, 0, lz);
            case SOUTH -> new BlockPos(lx, 0, -lz);
            case EAST -> new BlockPos(-lz, 0, -lx);
            case WEST -> new BlockPos(lz, 0, lx);
            default -> new BlockPos(-lx, 0, lz);
        };
    }

    @Override
    public String getSerializedName() {
        return serialized;
    }
}
