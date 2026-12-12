package com.xshonsi.cobbleroyale.mc.block;

import com.mojang.serialization.MapCodec;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** Permanent, invisible anchor on top of the original Palace fountain. */
public final class IronTailDisplay extends BaseEntityBlock {
    public static final String ID = "iron_tail_display";
    private static final MapCodec<IronTailDisplay> CODEC = simpleCodec(IronTailDisplay::new);

    public static final IronTailDisplay BLOCK = Registry.register(BuiltInRegistries.BLOCK, CobbleRoyale.id(ID),
            new IronTailDisplay(BlockBehaviour.Properties.of().noCollission().noOcclusion()
                    .strength(0.5f).noLootTable().lightLevel(state -> 5)));
    public static final BlockEntityType<DisplayEntity> ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            CobbleRoyale.id(ID), BlockEntityType.Builder.of(DisplayEntity::new, BLOCK).build(null));

    private IronTailDisplay(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
    }

    public static void initialize() {
    }

    @Override
    protected MapCodec<IronTailDisplay> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HorizontalDirectionalBlock.FACING);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(HorizontalDirectionalBlock.FACING,
                rotation.rotate(state.getValue(HorizontalDirectionalBlock.FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DisplayEntity(pos, state);
    }

    public static final class DisplayEntity extends BlockEntity {
        private DisplayEntity(BlockPos pos, BlockState state) {
            super(ENTITY, pos, state);
        }
    }
}
