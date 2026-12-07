package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.GrandMinigameBlock;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import java.math.BigInteger;
import java.util.List;
import java.util.UUID;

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

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    @SuppressWarnings("removal")
    public void minigameSessionProtectsFundingSeatAndRecoversStuckSavingRound(GameTestHelper test) throws Exception {
        var level = test.getLevel();
        var server = level.getServer();
        var runtime = CobbleRoyale.runtime(server);
        BlockPos rel = new BlockPos(3, 1, 3);
        GrandMinigameBlock block = MinigameBlocks.rootBlock(MinigameId.COIN_FLIP);
        test.setBlock(rel, block.defaultBlockState());
        MinigameBlockEntity entity = (MinigameBlockEntity) test.getBlockEntity(rel);
        var session = new MinigameSession(entity, level, runtime);
        var player = test.makeMockServerPlayerInLevel();
        BlockPos abs = test.absolutePos(rel);
        player.teleportTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 1.5);

        try {
            // Mount player directly through MinigameSession's join method
            var joinMethod = MinigameSession.class.getDeclaredMethod("join", net.minecraft.server.level.ServerPlayer.class, int.class, boolean.class);
            joinMethod.setAccessible(true);
            joinMethod.invoke(session, player, 0, true);
            test.assertTrue(player.isPassenger(), "Player seated at minigame table");

            // Inject an active FUNDING FundedRound and confirm tryReleaseSeat refuses while FUNDING
            Class<?> fundedClass = Class.forName(MinigameSession.class.getName() + "$FundedRound");
            var ctor = fundedClass.getDeclaredConstructor(UUID.class,
                    com.xshonsi.cobbleroyale.service.economy.CasinoEconomy.class,
                    BigInteger.class, List.class, long.class);
            ctor.setAccessible(true);
            Object fundingRound = ctor.newInstance(UUID.randomUUID(), null, BigInteger.TEN,
                    List.of(player.getUUID()), level.getGameTime() + 1_000L);
            var fundedField = MinigameSession.class.getDeclaredField("fundedRound");
            fundedField.setAccessible(true);
            fundedField.set(session, fundingRound);

            test.assertFalse(session.tryReleaseSeat(player.getUUID()),
                    "Voluntary seat release must be refused while participant is FUNDING");
            test.assertTrue(player.isPassenger(), "Player remains seated while FUNDING");

            // Transition to SAVING with an expired watchdog timestamp -> isStuckForDiagnostics & recoverIfStuck must handle it!
            Class<?> settlementEnum = Class.forName(MinigameSession.class.getName() + "$Settlement");
            @SuppressWarnings({"unchecked", "rawtypes"})
            Object savingState = Enum.valueOf((Class<Enum>) settlementEnum, "SAVING");
            var stateField = fundedClass.getDeclaredField("state");
            stateField.setAccessible(true);
            stateField.set(fundingRound, savingState);
            var savingAtField = fundedClass.getDeclaredField("savingStartedAt");
            savingAtField.setAccessible(true);
            savingAtField.setLong(fundingRound, level.getGameTime() - 20_000L);

            test.assertTrue(session.isStuckForDiagnostics(),
                    "Minigame table stuck in SAVING past watchdog must report as stuck");
            test.assertTrue(session.recoverIfStuck(),
                    "Admin recovery must reset a minigame table stuck in SAVING");
            test.assertTrue(fundedField.get(session) == null,
                    "Recovered minigame table cleared its stuck FundedRound");
            test.assertValueEqual(session.snapshotFor(player, false).phase(), MinigamePhase.LOBBY,
                    "Recovered minigame table returned to LOBBY");
        } finally {
            session.close();
            server.getPlayerList().remove(player);
        }
        test.succeed();
    }

    private static TableAction action(TableSnapshot snapshot, String command) {
        return new TableAction(snapshot.pos(), snapshot.revision(), command, "", "");
    }
}
