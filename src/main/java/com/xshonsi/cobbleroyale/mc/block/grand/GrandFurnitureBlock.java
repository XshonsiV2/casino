package com.xshonsi.cobbleroyale.mc.block.grand;

import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.GrandMinigameBlock;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Static Grand V3 furniture multiblock (ZERO BlockEntity, ZERO ticker, PushReaction.BLOCK).
 * Supports interactive seating on {@code royale_table_perch} (linking automatically to an adjacent
 * game table's manifest seat when placed next to a Grand table) and {@code royale_settee}.
 */
public final class GrandFurnitureBlock extends AbstractGrandMultiblock {
    private static final int PERCH_TABLE_SEARCH_RADIUS = 5;

    private GrandFurnitureBlock(GrandAssemblySpec spec, GrandPartProperty partProp, Properties properties) {
        super(spec, partProp, properties);
    }

    public static GrandFurnitureBlock create(GrandAssemblySpec spec, Properties baseProps) {
        GrandPartProperty prop = new GrandPartProperty(spec.parts());
        try {
            return new GrandFurnitureBlock(spec, prop, attachDynamicLight(spec, prop, baseProps));
        } finally {
            clearPendingProperty();
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        String key = spec().key();
        if (!"royale_table_perch".equals(key) && !"royale_settee".equals(key)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
            if ("royale_table_perch".equals(key)) {
                if (tryDelegatePerchToAdjacentTable(serverLevel, pos, serverPlayer)) {
                    return InteractionResult.CONSUME;
                }
                mountStandalone(serverLevel, serverPlayer,
                        new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5));
                return InteractionResult.CONSUME;
            }
            // royale_settee: mount on nearest manifest seat
            BlockPos root = rootPos(pos, state);
            Direction facing = state.getValue(FACING);
            int seatIdx = spec().nearestSeatIndex(facing, state.getValue(partProperty()));
            Vec3 mountPos = spec().seatWorldPos(root, facing, Math.max(0, seatIdx));
            if (mountPos != null) {
                mountStandalone(serverLevel, serverPlayer, mountPos);
                return InteractionResult.CONSUME;
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * Resolves a {@code royale_table_perch} placed at a Grand table's manifest seat coordinate
     * back to its owning table root session so sitting on the stool opens and joins that table.
     */
    private static boolean tryDelegatePerchToAdjacentTable(ServerLevel level, BlockPos perchPos, ServerPlayer player) {
        for (int dx = -PERCH_TABLE_SEARCH_RADIUS; dx <= PERCH_TABLE_SEARCH_RADIUS; dx++) {
            for (int dz = -PERCH_TABLE_SEARCH_RADIUS; dz <= PERCH_TABLE_SEARCH_RADIUS; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos candidate = perchPos.offset(dx, dy, dz);
                    if (!level.isLoaded(candidate)) {
                        continue;
                    }
                    BlockState st = level.getBlockState(candidate);
                    if (st.getBlock() instanceof GrandMinigameBlock mg && mg.isRoot(st)) {
                        int seatIdx = mg.spec().seatIndexAt(candidate, st.getValue(FACING), perchPos);
                        if (seatIdx >= 0 && level.getBlockEntity(candidate) instanceof MinigameBlockEntity table) {
                            table.interact(player, seatIdx);
                            return true;
                        }
                    } else if (st.getBlock() instanceof GrandClassicGameBlock classic && classic.isRoot(st)) {
                        int seatIdx = classic.spec().seatIndexAt(candidate, st.getValue(FACING), perchPos);
                        if (seatIdx >= 0 && level.getBlockEntity(candidate) instanceof CasinoBlockEntity table) {
                            table.interact(player, seatIdx);
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private static void mountStandalone(ServerLevel level, ServerPlayer player, Vec3 pos) {
        if (player.serverLevel() != level || player.isPassenger() || player.isSpectator()) {
            return;
        }
        BlockPos headPos = BlockPos.containing(pos.x, pos.y + 1.0, pos.z);
        if (!level.isLoaded(headPos) || !level.getBlockState(headPos).getCollisionShape(level, headPos).isEmpty()) {
            return;
        }
        // Prevent duplicate overlapping seats on the same furniture anchor
        AABB seatBox = new AABB(pos.x - 0.35, pos.y - 0.25, pos.z - 0.35,
                pos.x + 0.35, pos.y + 0.5, pos.z + 0.35);
        for (CasinoSeat existing : level.getEntitiesOfClass(CasinoSeat.class, seatBox)) {
            if (existing.isVehicle()) {
                return;
            }
            existing.discard();
        }
        CasinoSeat seat = new CasinoSeat(CasinoBlocks.SEAT_ENTITY, level);
        seat.setPos(pos.x, pos.y, pos.z);
        if (!level.addFreshEntity(seat) || !player.startRiding(seat, true)) {
            seat.discard();
        }
    }
}
