package com.xshonsi.cobbleroyale.mc.block;

import com.mojang.serialization.MapCodec;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandMultiblockCleanupLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.BiConsumer;

/**
 * Multiblock 5x2 grand roulette table with up to 6 integrated stools.
 * Only the WHEEL_FL controller holds a CasinoBlockEntity to keep server tick cost minimal.
 */
public final class GrandRouletteBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<GrandRoulettePart> PART = EnumProperty.create("part", GrandRoulettePart.class);
    private static final ThreadLocal<Boolean> CLEARING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final GameKind kind;
    private final MapCodec<GrandRouletteBlock> codec;

    GrandRouletteBlock(GameKind kind, Properties properties) {
        super(properties);
        if (kind != GameKind.EUROPEAN_ROULETTE && kind != GameKind.AMERICAN_ROULETTE) {
            throw new IllegalArgumentException("GrandRouletteBlock only supports roulette kinds");
        }
        this.kind = kind;
        this.codec = simpleCodec(settings -> new GrandRouletteBlock(kind, settings));
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(PART, GrandRoulettePart.WHEEL_FL));
    }

    public GameKind kind() {
        return kind;
    }

    @Override
    protected MapCodec<GrandRouletteBlock> codec() {
        return codec;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART).isController() ? new CasinoBlockEntity(pos, state) : null;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CasinoFurnitureShapes.grand(state.getValue(PART), state.getValue(FACING));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        BlockPos origin = context.getClickedPos();
        // Verify all 10 core 5x2 table blocks fit, are in loaded chunks, and are replaceable
        for (GrandRoulettePart part : GrandRoulettePart.values()) {
            if (part.isStool()) {
                continue;
            }
            BlockPos target = origin.offset(part.offset(facing));
            if (!level.isInWorldBounds(target) || !level.isLoaded(target)
                    || !level.getBlockState(target).canBeReplaced(context)) {
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, facing).setValue(PART, GrandRoulettePart.WHEEL_FL);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide || !state.getValue(PART).isController()) {
            return;
        }
        Direction facing = state.getValue(FACING);
        if (level instanceof ServerLevel serverLevel) {
            java.util.List<BlockPos> occupied = new java.util.ArrayList<>(GrandRoulettePart.values().length);
            for (GrandRoulettePart part : GrandRoulettePart.values()) {
                occupied.add(pos.offset(part.offset(facing)));
            }
            GrandMultiblockCleanupLedger.cancelForAssembly(serverLevel, this, pos, facing, occupied);
        }
        placeMultiblockParts(level, pos, facing);
    }

    /** Places all secondary table parts and any unobstructed stools around an already-placed controller block. */
    public void placeMultiblockParts(Level level, BlockPos controllerPos, Direction facing) {
        for (GrandRoulettePart part : GrandRoulettePart.values()) {
            if (part.isController()) {
                continue;
            }
            BlockPos target = controllerPos.offset(part.offset(facing));
            if (!level.isInWorldBounds(target) || !level.isLoaded(target)) {
                continue;
            }
            if (part.isStool() && !level.getBlockState(target).canBeReplaced()) {
                continue;
            }
            level.setBlock(target, defaultBlockState().setValue(FACING, facing).setValue(PART, part),
                    Block.UPDATE_ALL);
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            Direction facing = state.getValue(FACING);
            GrandRoulettePart brokenPart = state.getValue(PART);
            BlockPos controllerPos = brokenPart.controllerPos(pos, facing);
            if (!brokenPart.isController() && !player.isCreative()) {
                BlockState ctrlState = level.getBlockState(controllerPos);
                if (ctrlState.is(this) && ctrlState.getValue(PART).isController()) {
                    Block.dropResources(ctrlState, level, controllerPos, level.getBlockEntity(controllerPos),
                            player, player.getMainHandItem());
                }
            }
            clearMultiblock(level, controllerPos, facing, pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            Direction facing = state.getValue(FACING);
            BlockPos controllerPos = state.getValue(PART).controllerPos(pos, facing);
            clearMultiblock(level, controllerPos, facing, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    public static void runWhileClearing(Runnable task) {
        boolean prev = Boolean.TRUE.equals(CLEARING.get());
        CLEARING.set(Boolean.TRUE);
        try {
            task.run();
        } finally {
            CLEARING.set(prev);
        }
    }

    private void clearMultiblock(Level level, BlockPos controllerPos, Direction facing, BlockPos skipPos) {
        if (Boolean.TRUE.equals(CLEARING.get())) {
            return;
        }
        CLEARING.set(Boolean.TRUE);
        try {
            for (GrandRoulettePart part : GrandRoulettePart.values()) {
                BlockPos target = controllerPos.offset(part.offset(facing));
                if (target.equals(skipPos)) {
                    continue;
                }
                if (!level.isLoaded(target)) {
                    if (level instanceof ServerLevel serverLevel) {
                        GrandMultiblockCleanupLedger.enqueue(serverLevel, this, controllerPos, facing,
                                part.getSerializedName(), target);
                    }
                    continue;
                }
                BlockState existing = level.getBlockState(target);
                if (existing.is(this) && existing.getValue(FACING) == facing && existing.getValue(PART) == part) {
                    level.setBlock(target, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        } finally {
            CLEARING.set(Boolean.FALSE);
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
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
        if (player instanceof ServerPlayer serverPlayer) {
            GrandRoulettePart part = state.getValue(PART);
            Direction facing = state.getValue(FACING);
            BlockPos controllerPos = part.controllerPos(pos, facing);
            if (level.isLoaded(controllerPos) && level.getBlockEntity(controllerPos) instanceof CasinoBlockEntity table) {
                if (part.isStool()) {
                    table.interact(serverPlayer, part.seatIndex());
                } else {
                    table.interact(serverPlayer);
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!state.getValue(PART).isController()) {
            return null;
        }
        return createTickerHelper(type, CasinoBlocks.TABLE_ENTITY,
                level.isClientSide ? CasinoBlockEntity::clientTick : CasinoBlockEntity::serverTick);
    }

    @Override
    protected void onExplosionHit(BlockState state, Level level, BlockPos pos, Explosion explosion,
                                  BiConsumer<ItemStack, BlockPos> drops) {
        if (CasinoTableProtection.canRemove(level, pos, state)) {
            super.onExplosionHit(state, level, pos, explosion, drops);
        }
    }
}
