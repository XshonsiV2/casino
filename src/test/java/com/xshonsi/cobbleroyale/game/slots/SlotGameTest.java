package com.xshonsi.cobbleroyale.game.slots;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SlotGameTest {
    @Test
    void returnsGrossPayoutForTripleAndRefundsSinglePair() {
        SlotRules rules = SlotRules.defaults();
        BigInteger wager = BigInteger.ONE.shiftLeft(96).add(BigInteger.ONE);

        SlotResult jackpot = spin(rules, wager, 95, 99, 96);
        assertEquals(List.of(SlotSymbol.STAR, SlotSymbol.STAR, SlotSymbol.STAR), jackpot.reels());
        assertEquals(wager.multiply(BigInteger.valueOf(50)), jackpot.payout());

        SlotResult pair = spin(rules, wager, 37, 38, 0);
        assertEquals(List.of(SlotSymbol.POKE_BALL, SlotSymbol.GREAT_BALL, SlotSymbol.POKE_BALL), pair.reels());
        assertEquals(wager, pair.payout());

        assertEquals(BigInteger.ZERO, spin(rules, wager, 62, 63, 80).payout());
    }

    @Test
    void defaultReturnIs945913PerMillion() {
        SlotRules rules = SlotRules.defaults();
        Map<SlotSymbol, Integer> startTickets = new EnumMap<>(SlotSymbol.class);
        int firstTicket = 0;
        for (SlotSymbol symbol : SlotSymbol.values()) {
            startTickets.put(symbol, firstTicket);
            firstTicket += rules.weights().get(symbol);
        }
        assertEquals(100, firstTicket);

        int returnPerMillion = 0;
        for (SlotSymbol first : SlotSymbol.values()) {
            for (SlotSymbol second : SlotSymbol.values()) {
                for (SlotSymbol third : SlotSymbol.values()) {
                    SlotResult result = spin(rules, BigInteger.ONE,
                            startTickets.get(first), startTickets.get(second), startTickets.get(third));
                    assertEquals(List.of(first, second, third), result.reels());
                    int drawCount = rules.weights().get(first) * rules.weights().get(second)
                            * rules.weights().get(third);
                    returnPerMillion += drawCount * result.multiplier();
                }
            }
        }
        assertEquals(945_913, returnPerMillion);
    }

    @Test
    void acceptsCustomWeightsAndRejectsInvalidRulesOrWagers() {
        SlotRules defaults = SlotRules.defaults();
        Map<SlotSymbol, Integer> weights = new EnumMap<>(SlotSymbol.class);
        for (SlotSymbol symbol : SlotSymbol.values()) {
            weights.put(symbol, 0);
        }
        assertThrows(IllegalArgumentException.class, () -> new SlotRules(weights, defaults.tripleMultipliers(), 1));

        weights.put(SlotSymbol.BERRY, 1);
        SlotRules custom = new SlotRules(weights, defaults.tripleMultipliers(), 0);
        assertEquals(List.of(SlotSymbol.BERRY, SlotSymbol.BERRY, SlotSymbol.BERRY),
                spin(custom, BigInteger.ONE, 0, 0, 0).reels());
        assertThrows(IllegalArgumentException.class, () -> spin(custom, BigInteger.ZERO, 0, 0, 0));

        weights.put(SlotSymbol.STAR, Integer.MAX_VALUE);
        assertThrows(IllegalArgumentException.class, () -> new SlotRules(weights, defaults.tripleMultipliers(), 1));
        assertThrows(IllegalArgumentException.class,
                () -> new SlotRules(defaults.weights(), defaults.tripleMultipliers(), -1));
    }

    private static SlotResult spin(SlotRules rules, BigInteger wager, int... tickets) {
        AtomicInteger nextTicket = new AtomicInteger();
        int expectedBound = rules.weights().values().stream().mapToInt(Integer::intValue).sum();
        SlotGame game = new SlotGame(bound -> {
            assertEquals(expectedBound, bound);
            return tickets[nextTicket.getAndIncrement()];
        }, rules);
        SlotResult result = game.spin(wager);
        assertEquals(tickets.length, nextTicket.get());
        return result;
    }
}
