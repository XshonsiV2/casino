package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EuropeanRouletteAuditTest {
    @Test
    void everyWheelIndexResolvesOnTheBoardAndKeepsConcurrentWagersSeparate() {
        var index = new AtomicInteger();
        var wheel = new RouletteGame(bound -> {
            assertEquals(37, bound);
            return index.getAndIncrement();
        }, RouletteRules.european());
        var seen = new HashSet<Pocket>();
        UUID zeroPlayer = new UUID(1, 1);
        UUID redPlayer = new UUID(1, 2);
        UUID evenPlayer = new UUID(1, 3);
        for (int i = 0; i < 37; i++) {
            var ledger = new RouletteBetLedger(List.of());
            place(ledger, zeroPlayer, "straight:0", 10, 0);
            place(ledger, zeroPlayer, "firstfour:0-1-2-3", 5, 10);
            place(ledger, redPlayer, "outside:red", 11, 0);
            place(ledger, evenPlayer, "outside:even", 13, 0);
            Pocket result = wheel.spin();
            assertTrue(seen.add(result));
            assertEquals(result, wheel.layout().cell(result).pocket());
            int number = result.number();
            int zeroGross = number == 0 ? 405 : number <= 3 ? 45 : 0;
            int redGross = List.of(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36)
                    .contains(number) ? 22 : 0;
            int evenGross = number != 0 && number % 2 == 0 ? 26 : 0;
            assertEquals(Map.of(zeroPlayer, BigInteger.valueOf(zeroGross),
                    redPlayer, BigInteger.valueOf(redGross), evenPlayer, BigInteger.valueOf(evenGross)),
                    ledger.settle(wheel, result));
        }
        assertEquals(37, seen.size());
    }

    private static void place(RouletteBetLedger ledger, UUID player, String id, long amount, long prior) {
        assertTrue(ledger.place(player, Bet.fromId(id), BigInteger.valueOf(amount), BigInteger.valueOf(prior),
                BigInteger.ONE, BigInteger.valueOf(50), BigInteger.valueOf(100), 2, null).success());
    }
}
