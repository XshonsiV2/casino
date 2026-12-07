package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class AmericanRouletteAuditTest {
    @Test
    void singleAndDoubleZeroSettleDifferentBetsAndSurviveTheWireFormat() {
        int[] spins = {0, 19};
        int[] index = {0};
        var wheel = new RouletteGame(bound -> {
            assertEquals(38, bound);
            return spins[index[0]++];
        }, RouletteRules.american());
        UUID single = new UUID(2, 1);
        UUID twice = new UUID(2, 2);
        UUID outside = new UUID(2, 3);
        var ledger = new RouletteBetLedger(List.of(36));
        assertTrue(ledger.place(single, Bet.fromId("straight:0"), BigInteger.ONE, BigInteger.ZERO,
                BigInteger.ONE, BigInteger.TEN, BigInteger.TEN, 1, null).success());
        assertTrue(ledger.place(twice, Bet.fromId("straight:00"), BigInteger.ONE, BigInteger.ZERO,
                BigInteger.ONE, BigInteger.TEN, BigInteger.TEN, 1, null).success());
        assertTrue(ledger.place(outside, Bet.fromId("outside:even"), BigInteger.ONE, BigInteger.ZERO,
                BigInteger.ONE, BigInteger.TEN, BigInteger.TEN, 1, null).success());
        Pocket zero = wheel.spin();
        Pocket doubleZero = wheel.spin();
        BigInteger straight = BigInteger.valueOf(36);
        assertEquals(Map.of(single, straight, twice, BigInteger.ZERO, outside, BigInteger.ZERO), ledger.settle(wheel, zero));
        assertEquals(Map.of(single, BigInteger.ZERO, twice, straight, outside, BigInteger.ZERO),
                ledger.settle(wheel, doubleZero));
        ledger.recordHistory(zero.number());
        ledger.recordHistory(doubleZero.number());

        var snapshot = new TableVisualSnapshot(
                new TableSnapshot(BlockPos.ZERO, 9, "american_roulette", false, List.of(), List.of()),
                new TableVisualSnapshot.Cards(List.of(), List.of(), false),
                new TableVisualSnapshot.RouletteState(false, List.of(), ledger.history()));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            TableVisualSnapshot.CODEC.encode(buffer, snapshot);
            var history = TableVisualSnapshot.CODEC.decode(buffer).roulette().history();
            assertEquals(List.of(37, 0, 36), history);
            assertEquals(List.of("00", "0", "36"), history.stream()
                    .map(Pocket::new).map(Pocket::uiLabel).toList());
        } finally {
            buffer.release();
        }
    }
}
