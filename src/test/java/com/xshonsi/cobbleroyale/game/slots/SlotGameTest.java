package com.xshonsi.cobbleroyale.game.slots;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlotGameTest {
    @Test
    void evaluatesAllFivePaylinesIncludingDiagonalsAndPacksGridExactly() {
        SlotRules rules = SlotRules.defaults();
        BigInteger wager = BigInteger.ONE.shiftLeft(96).add(BigInteger.ONE);

        // Full STAR screen (tickets 95..99): all 5 paylines hit STAR (40x each = 200x total)
        SlotResult mega = spin(rules, wager, 95, 96, 97, 98, 99, 95, 96, 97, 98);
        assertEquals(5, mega.winningLines().size());
        assertEquals(0b11111, mega.winningLineMask());
        assertTrue(mega.jackpot());
        assertEquals(200, mega.multiplier());
        assertEquals(wager.multiply(BigInteger.valueOf(200)), mega.payout());

        // Diagonal down only: (0,0)=STAR, (1,1)=STAR, (2,2)=STAR; other cells distinct non-matching
        // Weights: POKE_BALL 0..34, GREAT_BALL 35..60, ULTRA_BALL 61..78, BERRY 79..94, STAR 95..99
        SlotResult diagDown = spin(rules, wager,
                95, 0, 35,   // reel 0: STAR, POKE_BALL, GREAT_BALL
                61, 96, 79,  // reel 1: ULTRA_BALL, STAR, BERRY
                35, 61, 99   // reel 2: GREAT_BALL, ULTRA_BALL, STAR
        );
        assertEquals(List.of(SlotPayline.DIAGONAL_DOWN), diagDown.winningLines());
        assertTrue(diagDown.jackpot());
        assertEquals(40, diagDown.multiplier());
        assertEquals(wager.multiply(BigInteger.valueOf(40)), diagDown.payout());

        int packed = diagDown.packGrid();
        assertTrue(SlotGame.isPackedGrid(packed));
        assertEquals(List.of(SlotPayline.DIAGONAL_DOWN), SlotGame.winningTriplePaylines(packed));
        for (int reel = 0; reel < 3; reel++) {
            for (int row = 0; row < 3; row++) {
                assertEquals(diagDown.grid().get(reel).get(row).ordinal(), SlotGame.unpackCell(packed, reel, row));
            }
        }
    }

    @Test
    void sumsConcurrentPairAndTriplePayoutsAtFullIntegerWager() {
        SlotRules defaults = SlotRules.defaults();
        SlotRules rules = new SlotRules(defaults.weights(), defaults.tripleMultipliers(), 3, 5);
        BigInteger wager = new BigInteger("100000000000000000000000000001");
        SlotResult mixed = spin(rules, wager,
                95, 0, 79,
                96, 0, 80,
                97, 35, 81);

        assertEquals(List.of(SlotPayline.MIDDLE, SlotPayline.TOP, SlotPayline.BOTTOM), mixed.winningLines());
        assertEquals(0b00111, mixed.winningLineMask());
        assertEquals(49, mixed.multiplier());
        assertEquals(new BigInteger("4900000000000000000000000000049"), mixed.payout());
    }

    @Test
    void zeroMultiplierTripleHasNoPayoutEvenIfPairsPay() {
        SlotRules defaults = SlotRules.defaults();
        Map<SlotSymbol, Integer> triples = new EnumMap<>(defaults.tripleMultipliers());
        triples.put(SlotSymbol.STAR, 0);
        SlotRules rules = new SlotRules(defaults.weights(), triples, 2, 5);
        SlotResult result = spin(rules, BigInteger.TEN, 95, 95, 95, 95, 95, 95, 95, 95, 95);

        assertEquals(BigInteger.ZERO, result.payout());
        assertTrue(result.winningLines().isEmpty());
        assertEquals(0, result.winningLineMask());
        assertFalse(result.jackpot());
    }

    @Test
    void defaultFivePaylineReturnIsExact956910PerMillion() {
        SlotRules rules = SlotRules.defaults();
        assertEquals(5, rules.paylines());
        Map<SlotSymbol, Integer> startTickets = new EnumMap<>(SlotSymbol.class);
        int firstTicket = 0;
        for (SlotSymbol symbol : SlotSymbol.values()) {
            startTickets.put(symbol, firstTicket);
            firstTicket += rules.weights().get(symbol);
        }
        assertEquals(100, firstTicket);

        // Evaluate single-line expectation exhaustively over all 5^3 = 125 triples, then multiply by 5 lines
        SlotRules singleLine = new SlotRules(rules.weights(), rules.tripleMultipliers(), rules.pairMultiplier(), 1);
        int singleLineReturnPerMillion = 0;
        for (SlotSymbol first : SlotSymbol.values()) {
            for (SlotSymbol second : SlotSymbol.values()) {
                for (SlotSymbol third : SlotSymbol.values()) {
                    // Reels draw (top, middle, bottom); place (first, second, third) on middle row
                    SlotResult result = spin(singleLine, BigInteger.ONE,
                            0, startTickets.get(first), 0,
                            0, startTickets.get(second), 0,
                            0, startTickets.get(third), 0);
                    assertEquals(List.of(first, second, third), result.reels());
                    int drawCount = rules.weights().get(first) * rules.weights().get(second)
                            * rules.weights().get(third);
                    singleLineReturnPerMillion += drawCount * result.multiplier();
                }
            }
        }
        assertEquals(191_382, singleLineReturnPerMillion);
        assertEquals(956_910, singleLineReturnPerMillion * 5);
    }

    @Test
    void legacySingleLineModePreservesPairPayoutAndExactRtp() {
        SlotRules legacy = SlotRules.legacySingleLineDefaults();
        assertEquals(1, legacy.paylines());
        BigInteger wager = BigInteger.TEN;

        SlotResult pair = spin(legacy, wager, 0, 37, 0, 0, 38, 0, 0, 0, 0);
        assertEquals(List.of(SlotSymbol.POKE_BALL, SlotSymbol.GREAT_BALL, SlotSymbol.POKE_BALL), pair.reels());
        assertEquals(wager, pair.payout());
    }

    @Test
    void acceptsCustomWeightsAndRejectsInvalidRulesOrWagers() {
        SlotRules defaults = SlotRules.defaults();
        Map<SlotSymbol, Integer> weights = new EnumMap<>(SlotSymbol.class);
        for (SlotSymbol symbol : SlotSymbol.values()) {
            weights.put(symbol, 0);
        }
        assertThrows(IllegalArgumentException.class, () -> new SlotRules(weights, defaults.tripleMultipliers(), 1, 5));

        weights.put(SlotSymbol.BERRY, 1);
        SlotRules custom = new SlotRules(weights, defaults.tripleMultipliers(), 0, 5);
        assertEquals(List.of(SlotSymbol.BERRY, SlotSymbol.BERRY, SlotSymbol.BERRY),
                spin(custom, BigInteger.ONE, 0, 0, 0, 0, 0, 0, 0, 0, 0).reels());
        assertThrows(IllegalArgumentException.class, () -> spin(custom, BigInteger.ZERO, 0, 0, 0, 0, 0, 0, 0, 0, 0));

        weights.put(SlotSymbol.STAR, Integer.MAX_VALUE);
        assertThrows(IllegalArgumentException.class, () -> new SlotRules(weights, defaults.tripleMultipliers(), 1, 5));
        assertThrows(IllegalArgumentException.class,
                () -> new SlotRules(defaults.weights(), defaults.tripleMultipliers(), -1, 5));
        assertThrows(IllegalArgumentException.class,
                () -> new SlotRules(defaults.weights(), defaults.tripleMultipliers(), 0, 3));

        Map<SlotSymbol, Integer> overflowMults = new EnumMap<>(defaults.tripleMultipliers());
        overflowMults.put(SlotSymbol.STAR, SlotRules.MAX_MULTIPLIER + 1);
        assertThrows(IllegalArgumentException.class, () -> new SlotRules(defaults.weights(), overflowMults, 0, 5));
        assertThrows(IllegalArgumentException.class,
                () -> new SlotRules(defaults.weights(), defaults.tripleMultipliers(), SlotRules.MAX_MULTIPLIER + 1, 5));
        assertThrows(IllegalArgumentException.class, () -> new SlotRules(null, defaults.tripleMultipliers(), 0, 5));
        assertThrows(IllegalArgumentException.class, () -> new SlotGame(b -> 0, defaults).spin(null));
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
