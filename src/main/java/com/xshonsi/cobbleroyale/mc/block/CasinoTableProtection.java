package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Keeps physical removal from cancelling a funded round after play has begun. */
public final class CasinoTableProtection {
    private CasinoTableProtection() {}

    public static boolean canRemove(Level level, BlockPos pos, BlockState state) {
        BlockPos root = switch (state.getBlock()) {
            case AbstractGrandMultiblock grand -> grand.rootPos(pos, state);
            case GrandRouletteBlock ignored -> state.getValue(GrandRouletteBlock.PART)
                    .controllerPos(pos, state.getValue(GrandRouletteBlock.FACING));
            case CasinoBlock ignored -> pos;
            default -> null;
        };
        if (root == null || !level.isLoaded(root)) {
            return true;
        }
        return switch (level.getBlockEntity(root)) {
            case CasinoBlockEntity classic -> !classic.hasPendingEconomicSettlement();
            case MinigameBlockEntity grand -> !grand.hasPendingEconomicSettlement();
            case null, default -> true;
        };
    }
}
