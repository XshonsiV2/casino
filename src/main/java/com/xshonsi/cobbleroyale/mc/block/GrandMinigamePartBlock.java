package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Secondary multiblock piece for a Grand V3 minigame.
 * Holds ZERO BlockEntity and ZERO ticker; delegates interaction and destruction to root in O(1).
 */
public final class GrandMinigamePartBlock extends Block {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final VoxelShape PART_SHAPE = Block.box(0.5, 0.0, 0.5, 15.5, 14.0, 15.5);

    private record PendingProperties(IntegerProperty ox, IntegerProperty oy, IntegerProperty oz) {}

    private static final ThreadLocal<PendingProperties> PENDING = new ThreadLocal<>();

    private final MinigameId minigameId;
    private final IntegerProperty ox;
    private final IntegerProperty oy;
    private final IntegerProperty oz;

    private GrandMinigamePartBlock(MinigameId minigameId, IntegerProperty ox, IntegerProperty oy,
                                   IntegerProperty oz, Properties properties) {
        super(properties);
        this.minigameId = minigameId;
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(ox, 0)
                .setValue(oy, 0)
                .setValue(oz, 0));
    }

    public static GrandMinigamePartBlock create(MinigameId id, Properties properties) {
        IntegerProperty ox = IntegerProperty.create("ox", 0, id.width() - 1);
        IntegerProperty oy = IntegerProperty.create("oy", 0, id.height() - 1);
        IntegerProperty oz = IntegerProperty.create("oz", 0, id.depth() - 1);
        PENDING.set(new PendingProperties(ox, oy, oz));
        try {
            return new GrandMinigamePartBlock(id, ox, oy, oz, properties);
        } finally {
            PENDING.remove();
        }
    }

    public MinigameId minigameId() {
        return minigameId;
    }

    public BlockState stateFor(Direction facing, int lx, int ly, int lz) {
        return defaultBlockState()
                .setValue(FACING, facing)
                .setValue(ox, lx)
                .setValue(oy, ly)
                .setValue(oz, lz);
    }

    public boolean matchesOffset(BlockState state, int lx, int ly, int lz) {
        return state.getValue(ox) == lx && state.getValue(oy) == ly && state.getValue(oz) == lz;
    }

    public BlockPos rootPos(BlockPos partPos, BlockState state) {
        return GrandMinigameGeometry.controllerPos(
                partPos, state.getValue(ox), state.getValue(oy), state.getValue(oz), state.getValue(FACING));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        PendingProperties pending = PENDING.get();
        builder.add(FACING, pending.ox(), pending.oy(), pending.oz());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return PART_SHAPE;
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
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
            BlockPos root = rootPos(pos, state);
            if (level.isLoaded(root) && level.getBlockEntity(root) instanceof MinigameBlockEntity table) {
                int preferredSeat = GrandMinigameGeometry.nearestSeatIndex(
                        minigameId, state.getValue(ox), state.getValue(oz));
                table.interact(serverPlayer, preferredSeat);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            BlockPos root = rootPos(pos, state);
            MinigameBlocks.rootBlock(minigameId).destroyFromPart(level, root, state.getValue(FACING), pos, player);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            BlockPos root = rootPos(pos, state);
            MinigameBlocks.rootBlock(minigameId).clearMultiblock(level, root, state.getValue(FACING), pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
