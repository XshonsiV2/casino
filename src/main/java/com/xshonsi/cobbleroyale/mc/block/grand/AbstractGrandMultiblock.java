package com.xshonsi.cobbleroyale.mc.block.grand;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.mc.block.CasinoTableProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Hardened shared multiblock base class for all 31 Grand V3 assemblies (17 games + 14 furniture).
 * - Uses single block ID with {@code facing} and manifest-exact {@code part=p_x_y_z}.
 * - Atomic volume placement with loaded-chunk checks and rollback on partial failure.
 * - Anti-reentrancy clearing with chunk-boundary safety and single survival root drop.
 * - Piston-immutable ({@code PushReaction.BLOCK}) with exact rotated voxel collisions and per-part light levels.
 */
public abstract class AbstractGrandMultiblock extends Block {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final ThreadLocal<GrandPartProperty> PENDING_PART_PROPERTY = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> CLEARING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final GrandAssemblySpec spec;
    private final GrandPartProperty partProperty;

    protected AbstractGrandMultiblock(GrandAssemblySpec spec, GrandPartProperty partProperty, Properties properties) {
        super(properties);
        this.spec = spec;
        this.partProperty = partProperty;
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(partProperty, spec.rootPart()));
    }

    protected static Properties attachDynamicLight(GrandAssemblySpec spec, GrandPartProperty partProp,
                                                   Properties base) {
        PENDING_PART_PROPERTY.set(partProp);
        return base.lightLevel(state -> spec.lightHint(state.getValue(partProp)));
    }

    protected static void clearPendingProperty() {
        PENDING_PART_PROPERTY.remove();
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

    public final GrandAssemblySpec spec() {
        return spec;
    }

    public final GrandPartProperty partProperty() {
        return partProperty;
    }

    public final boolean isRoot(BlockState state) {
        return state.getValue(partProperty).equals(spec.rootPart());
    }

    public final BlockState stateFor(Direction facing, GrandPart part) {
        return defaultBlockState().setValue(FACING, facing).setValue(partProperty, part);
    }

    public final BlockPos rootPos(BlockPos partPos, BlockState state) {
        return spec.controllerPos(partPos, state.getValue(FACING), state.getValue(partProperty));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        GrandPartProperty prop = PENDING_PART_PROPERTY.get();
        if (prop == null) {
            throw new IllegalStateException("GrandPartProperty must be bound before super(properties)");
        }
        builder.add(FACING, prop);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return spec.outlineShape(state.getValue(partProperty), state.getValue(FACING));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return spec.collisionShape(state.getValue(partProperty), state.getValue(FACING));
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
        if (!canPlaceAssembly(level, origin, facing, context)) {
            return null;
        }
        return stateFor(facing, spec.rootPart());
    }

    public boolean canPlaceAssembly(Level level, BlockPos rootPos, Direction facing, BlockPlaceContext context) {
        for (BlockPos offset : spec.offsets(facing).values()) {
            BlockPos target = rootPos.offset(offset);
            if (!level.isInWorldBounds(target) || !level.isLoaded(target)) {
                return false;
            }
            BlockState existing = level.getBlockState(target);
            boolean replaceable = context != null ? existing.canBeReplaced(context) : existing.canBeReplaced();
            if (!replaceable) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide || !isRoot(state)) {
            return;
        }
        Direction facing = state.getValue(FACING);
        if (level instanceof ServerLevel serverLevel) {
            List<BlockPos> occupied = new ArrayList<>(spec.parts().size());
            for (BlockPos off : spec.offsets(facing).values()) {
                occupied.add(pos.offset(off));
            }
            GrandMultiblockCleanupLedger.cancelForAssembly(serverLevel, this, pos, facing, occupied);
        }
        if (spec.parts().size() <= 1) {
            return;
        }
        if (!placeSecondaryParts(level, pos, facing)) {
            runWhileClearing(() -> level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS));
            // Refund survival player's item so failed secondary placement never destroys the block item
            if (placer instanceof Player player && !player.isCreative()) {
                ItemStack refund = new ItemStack(asItem());
                if (!refund.isEmpty() && !player.getInventory().add(refund)) {
                    player.drop(refund, false);
                }
            }
        }
    }

    /** Atomically places every non-root part from the manifest; rolls back all placed parts if any fails. */
    public boolean placeSecondaryParts(Level level, BlockPos rootPos, Direction facing) {
        List<BlockPos> placed = new ArrayList<>();
        try {
            for (Map.Entry<GrandPart, BlockPos> entry : spec.offsets(facing).entrySet()) {
                GrandPart part = entry.getKey();
                if (part.equals(spec.rootPart())) {
                    continue;
                }
                BlockPos target = rootPos.offset(entry.getValue());
                if (!level.isInWorldBounds(target) || !level.isLoaded(target)
                        || !level.getBlockState(target).canBeReplaced()) {
                    rollback(level, placed);
                    return false;
                }
                if (!level.setBlock(target, stateFor(facing, part), Block.UPDATE_ALL)) {
                    rollback(level, placed);
                    return false;
                }
                placed.add(target);
            }
            return true;
        } catch (RuntimeException error) {
            rollback(level, placed);
            throw error;
        }
    }

    private void rollback(Level level, List<BlockPos> placed) {
        CLEARING.set(Boolean.TRUE);
        try {
            for (BlockPos pos : placed) {
                if (level.isLoaded(pos)) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        } finally {
            CLEARING.set(Boolean.FALSE);
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            Direction facing = state.getValue(FACING);
            BlockPos root = rootPos(pos, state);
            if (!isRoot(state) && !player.isCreative() && level.isLoaded(root)) {
                BlockState rootState = level.getBlockState(root);
                if (rootState.is(this) && isRoot(rootState)) {
                    Block.dropResources(rootState, level, root, level.getBlockEntity(root),
                            player, player.getMainHandItem());
                }
            }
            clearAssembly(level, root, facing, pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        boolean structureChanged = !state.is(newState.getBlock())
                || state.getValue(FACING) != newState.getValue(FACING)
                || !state.getValue(partProperty).equals(newState.getValue(partProperty));
        if (structureChanged && !level.isClientSide) {
            Direction facing = state.getValue(FACING);
            BlockPos root = rootPos(pos, state);
            clearAssembly(level, root, facing, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    public void clearAssembly(Level level, BlockPos rootPos, Direction facing, BlockPos skipPos) {
        if (Boolean.TRUE.equals(CLEARING.get())) {
            return;
        }
        CLEARING.set(Boolean.TRUE);
        try {
            for (Map.Entry<GrandPart, BlockPos> entry : spec.offsets(facing).entrySet()) {
                BlockPos target = rootPos.offset(entry.getValue());
                if (target.equals(skipPos)) {
                    continue;
                }
                if (!level.isLoaded(target)) {
                    if (level instanceof ServerLevel serverLevel) {
                        GrandMultiblockCleanupLedger.enqueue(serverLevel, this, rootPos, facing,
                                entry.getKey().name(), target);
                    }
                    continue;
                }
                BlockState existing = level.getBlockState(target);
                if (existing.is(this) && existing.getValue(FACING) == facing
                        && existing.getValue(partProperty).equals(entry.getKey())) {
                    level.setBlock(target, Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        } finally {
            CLEARING.set(Boolean.FALSE);
        }
    }

    /**
     * Self-heals an orphaned secondary part whose root is loaded yet missing or mismatched
     * (e.g., corrupted by external world editing), preventing dead non-interactive ghost blocks.
     */
    protected final boolean cleanupIfOrphanedRoot(Level level, BlockPos clickedPos, BlockState clickedState) {
        if (level.isClientSide) {
            return false;
        }
        BlockPos root = rootPos(clickedPos, clickedState);
        if (!level.isLoaded(root)) {
            return false;
        }
        Direction facing = clickedState.getValue(FACING);
        BlockState rootState = level.getBlockState(root);
        if (rootState.is(this) && isRoot(rootState) && rootState.getValue(FACING) == facing) {
            return false;
        }
        CobbleRoyale.LOGGER.warn("Detected orphaned Grand multiblock part {} at {} (missing root at {}); cleaning assembly",
                spec.blockId(), clickedPos, root);
        clearAssembly(level, root, facing, null);
        return true;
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
    protected void onExplosionHit(BlockState state, Level level, BlockPos pos, Explosion explosion,
                                  BiConsumer<ItemStack, BlockPos> drops) {
        if (CasinoTableProtection.canRemove(level, pos, state)) {
            super.onExplosionHit(state, level, pos, explosion, drops);
        }
    }
}
