package com.xshonsi.cobbleroyale.mc.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * Lightweight, zero-BlockEntity Art Deco casino furniture block supporting
 * 4-way horizontal rotation, accurate rotated collision shapes, and optional seating.
 */
public final class CasinoDecorBlock extends Block {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public enum DecorKind {
        VELVET_CHAIR("velvet_chair", true),
        HIGH_BACK_CHAIR("high_back_chair", true),
        DEALER_STOOL("dealer_stool", true),
        ART_DECO_LAMP("art_deco_lamp", false),
        CASINO_COUNTER("casino_counter", false),
        ROYALE_AUTOMATON("royale_automaton", false);

        private final String id;
        private final boolean sittable;

        DecorKind(String id, boolean sittable) {
            this.id = id;
            this.sittable = sittable;
        }

        public String id() {
            return id;
        }

        public boolean sittable() {
            return sittable;
        }

        public static DecorKind byId(String id) {
            for (DecorKind kind : values()) {
                if (kind.id.equals(id)) {
                    return kind;
                }
            }
            return VELVET_CHAIR;
        }
    }

    private static final MapCodec<CasinoDecorBlock> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    Codec.STRING.fieldOf("decor_kind").forGetter(block -> block.decorKind.id()),
                    propertiesCodec()
            ).apply(instance, (id, props) -> new CasinoDecorBlock(DecorKind.byId(id), props))
    );

    private final DecorKind decorKind;

    CasinoDecorBlock(DecorKind decorKind, Properties properties) {
        super(properties);
        this.decorKind = decorKind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public DecorKind decorKind() {
        return decorKind;
    }

    @Override
    protected MapCodec<CasinoDecorBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CasinoFurnitureShapes.decor(decorKind, state.getValue(FACING));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!decorKind.sittable()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
            if (serverPlayer.isSpectator() || serverPlayer.isPassenger() || serverPlayer.isShiftKeyDown()) {
                return InteractionResult.PASS;
            }
            AABB seatBox = new AABB(pos).inflate(0.15);
            List<CasinoSeat> existing = serverLevel.getEntitiesOfClass(CasinoSeat.class, seatBox);
            for (CasinoSeat seat : existing) {
                if (seat.isVehicle()) {
                    return InteractionResult.CONSUME;
                }
            }
            Vec3 center = Vec3.atCenterOf(pos);
            CasinoSeat seat = new CasinoSeat(CasinoBlocks.SEAT_ENTITY, serverLevel);
            seat.setPos(center.x, pos.getY() + 0.42, center.z);
            seat.setYRot(state.getValue(FACING).toYRot());
            if (!serverLevel.addFreshEntity(seat) || !serverPlayer.startRiding(seat, true)) {
                seat.discard();
                return InteractionResult.PASS;
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel && decorKind.sittable()) {
            for (CasinoSeat seat : serverLevel.getEntitiesOfClass(CasinoSeat.class, new AABB(pos).inflate(0.2))) {
                seat.ejectPassengers();
                seat.discard();
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
