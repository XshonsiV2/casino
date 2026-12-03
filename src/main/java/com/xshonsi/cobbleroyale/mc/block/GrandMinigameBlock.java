package com.xshonsi.cobbleroyale.mc.block;

import com.mojang.serialization.MapCodec;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * Root controller block for any Grand V3 WxDxH multiblock minigame.
 * Only this root block holds a {@link MinigameBlockEntity} and ticker.
 * Enforces atomic volume placement with chunk checks, rollback on partial failure,
 * piston immutability (PushReaction.BLOCK), anti-reentrancy clearing, and single survival drop.
 */
public final class GrandMinigameBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final ThreadLocal<Boolean> CLEARING = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final VoxelShape ROOT_SHAPE = Block.box(0.5, 0.0, 0.5, 15.5, 14.0, 15.5);

    private final MinigameId minigameId;
    private final MapCodec<GrandMinigameBlock> codec;

    GrandMinigameBlock(MinigameId minigameId, Properties properties) {
        super(properties);
        this.minigameId = minigameId;
        this.codec = simpleCodec(settings -> new GrandMinigameBlock(minigameId, settings));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public MinigameId minigameId() {
        return minigameId;
    }

    @Override
    protected MapCodec<GrandMinigameBlock> codec() {
        return codec;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MinigameBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return ROOT_SHAPE;
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Level level = context.getLevel();
        BlockPos origin = context.getClickedPos();
        if (!canPlaceVolume(level, origin, facing, context)) {
            return null;
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    public boolean canPlaceVolume(Level level, BlockPos origin, Direction facing, BlockPlaceContext context) {
        for (int lx = 0; lx < minigameId.width(); lx++) {
            for (int ly = 0; ly < minigameId.height(); ly++) {
                for (int lz = 0; lz < minigameId.depth(); lz++) {
                    BlockPos target = origin.offset(GrandMinigameGeometry.localToWorld(lx, ly, lz, facing));
                    if (!level.isInWorldBounds(target) || !level.isLoaded(target)) {
                        return false;
                    }
                    BlockState existing = level.getBlockState(target);
                    boolean replaceable = context != null ? existing.canBeReplaced(context) : existing.canBeReplaced();
                    if (!replaceable) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) {
            return;
        }
        if (!placeMultiblockParts(level, pos, state.getValue(FACING))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        }
    }

    /**
     * Atomically places all secondary WxDxH parts. Rolls back every placed part if any cell fails.
     */
    public boolean placeMultiblockParts(Level level, BlockPos rootPos, Direction facing) {
        GrandMinigamePartBlock partBlock = MinigameBlocks.partBlock(minigameId);
        List<BlockPos> placed = new ArrayList<>();
        try {
            for (int lx = 0; lx < minigameId.width(); lx++) {
                for (int ly = 0; ly < minigameId.height(); ly++) {
                    for (int lz = 0; lz < minigameId.depth(); lz++) {
                        if (lx == 0 && ly == 0 && lz == 0) {
                            continue;
                        }
                        BlockPos target = rootPos.offset(GrandMinigameGeometry.localToWorld(lx, ly, lz, facing));
                        if (!level.isInWorldBounds(target) || !level.isLoaded(target)
                                || !level.getBlockState(target).canBeReplaced()) {
                            rollbackParts(level, placed);
                            return false;
                        }
                        BlockState partState = partBlock.stateFor(facing, lx, ly, lz);
                        if (!level.setBlock(target, partState, Block.UPDATE_ALL)) {
                            rollbackParts(level, placed);
                            return false;
                        }
                        placed.add(target);
                    }
                }
            }
            return true;
        } catch (RuntimeException error) {
            rollbackParts(level, placed);
            throw error;
        }
    }

    private void rollbackParts(Level level, List<BlockPos> placed) {
        CLEARING.set(Boolean.TRUE);
        try {
            for (BlockPos pos : placed) {
                if (level.isLoaded(pos)) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        } finally {
            CLEARING.set(Boolean.FALSE);
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            clearMultiblock(level, pos, state.getValue(FACING), pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            clearMultiblock(level, pos, state.getValue(FACING), pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    void destroyFromPart(Level level, BlockPos rootPos, Direction facing, BlockPos brokenPartPos, Player player) {
        if (level.isClientSide) {
            return;
        }
        if (player != null && !player.isCreative() && level.isLoaded(rootPos)) {
            BlockState rootState = level.getBlockState(rootPos);
            if (rootState.is(this)) {
                Block.dropResources(rootState, level, rootPos, level.getBlockEntity(rootPos),
                        player, player.getMainHandItem());
            }
        }
        clearMultiblock(level, rootPos, facing, brokenPartPos);
    }

    void clearMultiblock(Level level, BlockPos rootPos, Direction facing, BlockPos skipPos) {
        if (Boolean.TRUE.equals(CLEARING.get())) {
            return;
        }
        CLEARING.set(Boolean.TRUE);
        try {
            GrandMinigamePartBlock partBlock = MinigameBlocks.partBlock(minigameId);
            for (int lx = 0; lx < minigameId.width(); lx++) {
                for (int ly = 0; ly < minigameId.height(); ly++) {
                    for (int lz = 0; lz < minigameId.depth(); lz++) {
                        BlockPos target = rootPos.offset(GrandMinigameGeometry.localToWorld(lx, ly, lz, facing));
                        if (target.equals(skipPos) || !level.isLoaded(target)) {
                            continue;
                        }
                        BlockState existing = level.getBlockState(target);
                        if (lx == 0 && ly == 0 && lz == 0) {
                            if (existing.is(this) && existing.getValue(FACING) == facing) {
                                level.setBlock(target, Blocks.AIR.defaultBlockState(),
                                        Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                            }
                        } else if (existing.is(partBlock)
                                && existing.getValue(GrandMinigamePartBlock.FACING) == facing
                                && partBlock.matchesOffset(existing, lx, ly, lz)) {
                            level.setBlock(target, Blocks.AIR.defaultBlockState(),
                                    Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                        }
                    }
                }
            }
        } finally {
            CLEARING.set(Boolean.FALSE);
        }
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
        if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof MinigameBlockEntity table) {
            table.interact(serverPlayer, -1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, MinigameBlocks.MINIGAME_TABLE_ENTITY,
                level.isClientSide ? MinigameBlockEntity::clientTick : MinigameBlockEntity::serverTick);
    }
}
