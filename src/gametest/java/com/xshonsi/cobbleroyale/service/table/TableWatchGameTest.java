package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class TableWatchGameTest {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    @SuppressWarnings("removal")
    public void changesAndClosesWatchWithoutRemovingSeat(GameTestHelper test) {
        var level = test.getLevel();
        var server = level.getServer();
        var runtime = CobbleRoyale.runtime(server);
        var firstPos = new BlockPos(2, 1, 2);
        var secondPos = new BlockPos(6, 1, 2);
        test.setBlock(firstPos, CasinoBlocks.block(GameKind.BLACKJACK));
        test.setBlock(secondPos, CasinoBlocks.block(GameKind.POKER));
        var first = new TableSession((CasinoBlockEntity) test.getBlockEntity(firstPos), level, runtime);
        var second = new TableSession((CasinoBlockEntity) test.getBlockEntity(secondPos), level, runtime);
        var player = test.makeMockServerPlayerInLevel();
        var id = player.getUUID();

        try {
            first.interact(player);
            TableSnapshot firstView = first.snapshot(player, false).table();
            test.assertTrue(runtime.isWatching(id, first), "Opening a table registers the view");

            second.interact(player);
            test.assertTrue(runtime.isWatching(id, second), "Opening another table replaces the view");
            test.assertTrue(!runtime.isWatching(id, first), "The old view is released");
            first.onAction(player, action(firstView, "join"));
            test.assertTrue(!player.isPassenger(), "The previous table cannot seat the player");

            TableSnapshot secondView = second.snapshot(player, false).table();
            second.onAction(player, action(secondView, "join"));
            var seat = player.getVehicle();
            test.assertTrue(seat != null, "The current table seats the player");

            second.onAction(player, action(secondView, "close"));
            test.assertTrue(!runtime.isWatching(id, second), "Closing the screen releases its view");
            test.assertTrue(player.getVehicle() == seat, "Closing the screen keeps the seat");

            second.interact(player);
            test.assertTrue(runtime.isWatching(id, second), "A seated player can open the view again");
            test.assertTrue(second.snapshot(player, false).table().controls().stream()
                    .anyMatch(control -> control.action().equals("leave")), "The reopened screen still represents the seat");
        } finally {
            first.close();
            second.close();
            server.getPlayerList().remove(player);
        }
        test.succeed();
    }

    private static TableAction action(TableSnapshot snapshot, String command) {
        return new TableAction(snapshot.pos(), snapshot.revision(), command, "", "");
    }
}
