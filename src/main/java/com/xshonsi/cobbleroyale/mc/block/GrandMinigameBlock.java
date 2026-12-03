package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandPartProperty;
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
 * Manifest-driven Grand V3 multiblock for the 12 new free-points minigames.
 * Uses single block ID ({@code cobbleroyale:<game_id>_grand}) with {@code facing} and {@code part=p_x_y_z}
 * matching Codex's blockstates and NBT structures 1:1. Only the root part holds a {@link MinigameBlockEntity}.
 */
public final class GrandMinigameBlock extends AbstractGrandMultiblock implements EntityBlock {
    private final MinigameId minigameId;

    private GrandMinigameBlock(MinigameId minigameId, GrandAssemblySpec spec, GrandPartProperty partProp,
                               Properties properties) {
        super(spec, partProp, properties);
        this.minigameId = minigameId;
    }

    public static GrandMinigameBlock create(MinigameId minigameId, GrandAssemblySpec spec, Properties baseProps) {
        GrandPartProperty prop = new GrandPartProperty(spec.parts());
        try {
            return new GrandMinigameBlock(minigameId, spec, prop, attachDynamicLight(spec, prop, baseProps));
        } finally {
            clearPendingProperty();
        }
    }

    public MinigameId minigameId() {
        return minigameId;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isRoot(state) ? new MinigameBlockEntity(pos, state) : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            if (cleanupIfOrphanedRoot(level, pos, state)) {
                return InteractionResult.CONSUME;
            }
            BlockPos root = rootPos(pos, state);
            if (level.isLoaded(root) && level.getBlockEntity(root) instanceof MinigameBlockEntity table) {
                int seat = spec().nearestSeatIndex(state.getValue(FACING), state.getValue(partProperty()));
                table.interact(serverPlayer, seat);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (!isRoot(state) || type != MinigameBlocks.MINIGAME_TABLE_ENTITY) {
            return null;
        }
        BlockEntityTicker<MinigameBlockEntity> ticker = level.isClientSide
                ? MinigameBlockEntity::clientTick
                : MinigameBlockEntity::serverTick;
        @SuppressWarnings("unchecked")
        BlockEntityTicker<T> result = (BlockEntityTicker<T>) ticker;
        return result;
    }
}
