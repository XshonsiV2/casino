package com.xshonsi.cobbleroyale.merchant;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Objects;

/**
 * Original 1x1 workstation block for Casinomon Royale merchants (Royale Trade Atelier family).
 * Uses zero BlockEntities, clean counter collision/selection VoxelShape for smooth villager
 * POI pathfinding, and 4 horizontal rotations.
 */
public final class RoyaleTradeAtelierBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<RoyaleTradeAtelierBlock> CODEC = simpleCodec(
            props -> new RoyaleTradeAtelierBlock(MerchantRole.CASHIER, props));

    private static final VoxelShape COUNTER_SHAPE = Shapes.or(
            Block.box(0.5, 0.0, 0.5, 15.5, 1.5, 15.5),
            Block.box(0.7, 1.5, 0.7, 15.3, 11.5, 15.3),
            Block.box(0.2, 11.5, 0.2, 15.8, 12.4, 15.8),
            Block.box(1.5, 12.4, 2.6, 15.0, 15.6, 12.8)
    );

    private final MerchantRole role;

    public RoyaleTradeAtelierBlock(MerchantRole role, Properties properties) {
        super(properties);
        this.role = Objects.requireNonNull(role, "role");
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public MerchantRole role() {
        return role;
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return COUNTER_SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return COUNTER_SHAPE;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }
}
