package com.xshonsi.cobbleroyale.mc.block.grand;

import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Monumental Grand V3 multiblock for the 5 classic CobbleDollars games:
 * {@code slots_grand}, {@code blackjack_grand}, {@code poker_grand},
 * {@code european_roulette_grand_v3}, and {@code american_roulette_grand_v3}.
 * Only the manifest root part holds a {@link CasinoBlockEntity} and ticker.
 */
public final class GrandClassicGameBlock extends AbstractGrandMultiblock implements EntityBlock {
    private final GameKind kind;

    private GrandClassicGameBlock(GameKind kind, GrandAssemblySpec spec, GrandPartProperty partProp,
                                  Properties properties) {
        super(spec, partProp, properties);
        this.kind = kind;
    }

    public static GrandClassicGameBlock create(GameKind kind, GrandAssemblySpec spec, Properties baseProps) {
        GrandPartProperty prop = new GrandPartProperty(spec.parts());
        try {
            return new GrandClassicGameBlock(kind, spec, prop, attachDynamicLight(spec, prop, baseProps));
        } finally {
            clearPendingProperty();
        }
    }

    public GameKind kind() {
        return kind;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isRoot(state) ? new CasinoBlockEntity(pos, state) : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            if (cleanupIfOrphanedRoot(level, pos, state)) {
                return InteractionResult.CONSUME;
            }
            BlockPos root = rootPos(pos, state);
            if (level.isLoaded(root) && level.getBlockEntity(root) instanceof CasinoBlockEntity table) {
                int seat = spec().nearestSeatIndex(state.getValue(FACING), state.getValue(partProperty()));
                table.interact(serverPlayer, seat);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (!isRoot(state) || type != CasinoBlocks.TABLE_ENTITY) {
            return null;
        }
        BlockEntityTicker<CasinoBlockEntity> ticker = level.isClientSide
                ? CasinoBlockEntity::clientTick
                : CasinoBlockEntity::serverTick;
        @SuppressWarnings("unchecked")
        BlockEntityTicker<T> result = (BlockEntityTicker<T>) ticker;
        return result;
    }
}
