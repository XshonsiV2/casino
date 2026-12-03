package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.game.common.GameKind;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

final class CasinoFurnitureShapes {
    private static final VoxelShape STOOL = Shapes.or(
            Block.box(4.4, 0, 4.4, 11.6, .62, 11.6),
            Block.box(6.7, .62, 6.7, 9.3, 6.3, 9.3),
            Block.box(3.2, 6.3, 4.7, 12.8, 8.5, 11.3),
            Block.box(4.7, 6.3, 3.2, 11.3, 8.5, 12.8));
    private static final VoxelShape LEGS = legs();
    private static final VoxelShape CABINET = Shapes.or(
            Block.box(1.29, 0, 1.86, 14.71, 1.65, 14.56),
            Block.box(1.81, 1.65, 2.02, 14.19, 14.57, 14.15),
            Block.box(2.32, 14.57, 2.62, 13.68, 15.13, 13.73),
            Block.box(5.74, 15.13, 3.56, 10.26, 15.86, 12.55),
            Block.box(3.88, 2.02, 1.49, 12.12, 2.56, 2.87),
            Block.box(1.88, 5.02, 1.69, 14.12, 5.8, 4.22),
            Block.box(.32, 5.05, 8.51, 2.06, 10.39, 10.05));
    private static final VoxelShape BLACKJACK = Shapes.or(LEGS,
            Block.box(5, 9.6, .75, 11, 12.48, 2.1),
            Block.box(3.15, 9.6, 2.1, 12.85, 12.48, 3.7),
            Block.box(1.65, 9.6, 3.7, 14.35, 12.48, 6),
            Block.box(.85, 9.6, 6, 15.15, 12.48, 15.15));
    private static final VoxelShape POKER = Shapes.or(LEGS,
            Block.box(5.1, 9.6, 1, 10.9, 12.48, 15),
            Block.box(3, 9.6, 2.05, 13, 12.48, 13.95),
            Block.box(1.65, 9.6, 3.25, 14.35, 12.48, 12.75),
            Block.box(.85, 9.6, 5.2, 15.15, 12.48, 10.8));
    private static final VoxelShape ROULETTE = Shapes.or(
            Block.box(3, 0, 3.1, 13, 1.4, 12.9),
            Block.box(5.2, 1.4, 5.3, 10.8, 8.1, 10.7),
            Block.box(4.12, 8.1, 4.12, 11.88, 9.55, 11.88),
            Block.box(2, 9.5, .6, 14, 12.38, 15.55),
            Block.box(.65, 9.5, 1.5, 15.35, 12.38, 14.35),
            Block.box(3.45, 12.38, 6, 12.55, 13.04, 12.7),
            Block.box(5.45, 12.38, 4, 10.55, 13.04, 14.68),
            Block.box(7.55, 13.04, 8.9, 8.45, 13.6, 9.78));

    private static final VoxelShape VELVET_CHAIR = Shapes.or(
            Block.box(3.15, 0, 3.6, 12.85, 8.5, 13.12),
            Block.box(3.45, 8.5, 11.75, 12.55, 15.7, 13.32));
    private static final VoxelShape HIGH_BACK_CHAIR = Shapes.or(
            Block.box(3.15, 0, 3.6, 12.85, 8.5, 13.12),
            Block.box(3.45, 8.5, 11.75, 12.55, 16, 13.32));
    private static final VoxelShape DEALER_STOOL = Shapes.or(
            Block.box(3.15, 0, 3.6, 12.85, 8.5, 13.12),
            Block.box(3.45, 8.5, 11.75, 12.55, 15.7, 13.32),
            Block.box(3.55, 8.5, 4.25, 4.71, 10.9, 11.89),
            Block.box(11.25, 8.5, 4.25, 12.41, 10.9, 11.89));
    private static final VoxelShape ART_DECO_LAMP = Shapes.or(
            Block.box(4.6, 0, 4.6, 11.4, 1.45, 11.4),
            Block.box(7.06, 1.45, 7.06, 8.94, 9.3, 8.94),
            Block.box(3.19, 9.3, 3.19, 12.81, 15.2, 12.81));
    private static final VoxelShape CASINO_COUNTER = Shapes.or(
            Block.box(1, 0, 2, 15, .75, 14),
            Block.box(.7, .75, 1.7, 15.3, 11.5, 14.3),
            Block.box(.4, 11.5, 1.16, 15.6, 12.65, 14.84));
    private static final VoxelShape ROYALE_AUTOMATON = Shapes.or(
            Block.box(3.5, 0, 3.5, 12.5, .74, 12.5),
            Block.box(2.9, .74, 5.99, 13.1, 16, 10.25));

    private static final Map<GameKind, Map<Direction, VoxelShape>> COMPACT = Map.of(
            GameKind.SLOTS, rotated(CABINET), GameKind.BLACKJACK, rotated(BLACKJACK), GameKind.POKER, rotated(POKER),
            GameKind.EUROPEAN_ROULETTE, rotated(ROULETTE), GameKind.AMERICAN_ROULETTE, rotated(ROULETTE));
    private static final Map<GrandRoulettePart, Map<Direction, VoxelShape>> GRAND = grand();
    private static final Map<CasinoDecorBlock.DecorKind, Map<Direction, VoxelShape>> DECOR = Map.of(
            CasinoDecorBlock.DecorKind.VELVET_CHAIR, rotated(VELVET_CHAIR),
            CasinoDecorBlock.DecorKind.HIGH_BACK_CHAIR, rotated(HIGH_BACK_CHAIR),
            CasinoDecorBlock.DecorKind.DEALER_STOOL, rotated(DEALER_STOOL),
            CasinoDecorBlock.DecorKind.ART_DECO_LAMP, rotated(ART_DECO_LAMP),
            CasinoDecorBlock.DecorKind.CASINO_COUNTER, rotated(CASINO_COUNTER),
            CasinoDecorBlock.DecorKind.ROYALE_AUTOMATON, rotated(ROYALE_AUTOMATON));

    private CasinoFurnitureShapes() {}

    static VoxelShape compact(GameKind kind, Direction facing) {
        return COMPACT.get(kind).get(facing);
    }

    static VoxelShape grand(GrandRoulettePart part, Direction facing) {
        return part.isStool() ? STOOL : GRAND.get(part).get(facing);
    }

    static VoxelShape decor(CasinoDecorBlock.DecorKind kind, Direction facing) {
        return DECOR.get(kind).get(facing);
    }

    private static VoxelShape legs() {
        VoxelShape legs = Shapes.empty();
        for (double x : new double[]{4, 12}) {
            for (double z : new double[]{4.7, 11.1}) {
                legs = Shapes.or(legs, Block.box(x - 1.31, 0, z - 1.28, x + 1.31, .52, z + 1.28),
                        Block.box(x - 1.14, .52, z - 1.11, x + 1.14, 9.8, z + 1.11));
            }
        }
        return legs;
    }

    private static Map<GrandRoulettePart, Map<Direction, VoxelShape>> grand() {
        Map<GrandRoulettePart, Map<Direction, VoxelShape>> result = new EnumMap<>(GrandRoulettePart.class);
        for (GrandRoulettePart part : GrandRoulettePart.values()) {
            if (part.isStool()) {
                continue;
            }
            VoxelShape shape = grandPiece(part, -64, 9.5, 1.65, 16, 12.82, 30.35);
            shape = Shapes.or(shape, grandPiece(part, -62.35, 9.5, 0, 14.35, 12.82, 32),
                    grandPiece(part, -56, 2.6, 14.6, 4, 4.2, 17.4));
            for (double x : new double[]{0, -32, -55.4}) {
                shape = Shapes.or(shape, grandPiece(part, x - 6.3, 0, 8, x + 6.3, 1.65, 24),
                        grandPiece(part, x - 4.55, 1.65, 9.8, x + 4.55, 8.55, 22.2),
                        grandPiece(part, x - 5.55, 8.55, 9, x + 5.55, 9.65, 23));
            }
            if (part.isWheel()) {
                shape = Shapes.or(shape, grandPiece(part, -14.8, 12.82, 7.5, 14.8, 13.54, 24.5),
                        grandPiece(part, -10, 12.82, 2, 10, 13.54, 30),
                        grandPiece(part, -1.1, 13.54, 14.9, 1.1, 15, 17.1));
            }
            shape = Shapes.or(shape, grandPiece(part, -25.5, 12.82, 29.42, -1.4, 16, 31.91));
            result.put(part, rotated(shape));
        }
        return result;
    }

    private static VoxelShape grandPiece(GrandRoulettePart part, double x0, double y0, double z0,
                                         double x1, double y1, double z1) {
        int x = -16 * part.localX();
        int z = 16 * part.localZ();
        double minX = Math.max(0, x0 - x);
        double minZ = Math.max(0, z0 - z);
        double maxX = Math.min(16, x1 - x);
        double maxZ = Math.min(16, z1 - z);
        return minX < maxX && minZ < maxZ ? Block.box(minX, y0, minZ, maxX, y1, maxZ) : Shapes.empty();
    }

    private static Map<Direction, VoxelShape> rotated(VoxelShape north) {
        Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            VoxelShape shape = Shapes.empty();
            for (AABB box : north.toAabbs()) {
                AABB rotated = switch (facing) {
                    case EAST -> new AABB(1 - box.maxZ, box.minY, box.minX, 1 - box.minZ, box.maxY, box.maxX);
                    case SOUTH -> new AABB(1 - box.maxX, box.minY, 1 - box.maxZ, 1 - box.minX, box.maxY, 1 - box.minZ);
                    case WEST -> new AABB(box.minZ, box.minY, 1 - box.maxX, box.maxZ, box.maxY, 1 - box.minX);
                    default -> box;
                };
                shape = Shapes.or(shape, Shapes.create(rotated));
            }
            shapes.put(facing, shape);
        }
        return shapes;
    }
}
