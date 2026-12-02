package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;

public final class CasinoSeatTest {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    @SuppressWarnings("removal")
    public void seatsAndDismountsAPlayer(GameTestHelper test) {
        BlockPos position = new BlockPos(2, 1, 2);
        test.setBlock(position, CasinoBlocks.block(GameKind.BLACKJACK));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(position);
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        CasinoSeat seat;
        try {
            seat = table.mount(player, 0, 6);
            test.assertTrue(seat != null, "A player can mount an unobstructed blackjack chair");
            test.assertValueEqual(player.getVehicle(), seat, "Player rides the table seat entity");
            player.stopRiding();
        } finally {
            test.getLevel().getServer().getPlayerList().remove(player);
        }
        test.runAfterDelay(4, () -> {
            test.assertTrue(seat.isRemoved(), "Empty player seat is removed");
            test.succeed();
        });
    }
}
