package com.xshonsi.cobbleroyale.game.roulette;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RouletteGameTest {
    @Test
    void selectsDistinctPhysicalPocketsFromUnbiasedBound() {
        RouletteGame european = new RouletteGame(bound -> {
            assertEquals(37, bound);
            return 1;
        }, RouletteRules.european());
        RouletteGame american = new RouletteGame(bound -> {
            assertEquals(38, bound);
            return 19;
        }, RouletteRules.american());

        assertEquals(37, european.wheel().stream().distinct().count());
        assertEquals(38, american.wheel().stream().distinct().count());
        assertEquals(new Pocket(32), european.spin());
        assertEquals(Pocket.DOUBLE_ZERO, american.spin());
        assertEquals("00", american.spin().uiLabel());
        assertNotEquals(new Pocket(0), american.spin());
    }

    @Test
    void paysStraightBetsIncludingBothGreenPockets() {
        RouletteGame american = new RouletteGame(bound -> 0, RouletteRules.american());
        BigInteger wager = BigInteger.ONE.shiftLeft(92);
        for (String id : List.of("0", "00", "1", "36")) {
            Bet bet = Bet.fromId(id);
            assertEquals(id, bet.id());
            assertEquals(wager.multiply(BigInteger.valueOf(36)), american.payout(bet, wager, bet.pocket()));
        }
        assertEquals(BigInteger.ZERO, american.payout(Bet.fromId("0"), wager, Pocket.DOUBLE_ZERO));
        assertEquals(BigInteger.ZERO, american.payout(Bet.fromId("00"), wager, new Pocket(0)));
    }

    @Test
    void outsideTargetsCoverEighteenOrTwelveNumbersAndLoseOnGreens() {
        RouletteGame american = new RouletteGame(bound -> 0, RouletteRules.american());
        for (OutsideBet outside : OutsideBet.values()) {
            Bet bet = Bet.outside(outside);
            assertEquals(bet, Bet.fromId(bet.id()));

            List<BigInteger> returns = american.wheel().stream()
                    .map(pocket -> american.payout(bet, BigInteger.ONE, pocket))
                    .filter(payout -> payout.signum() > 0)
                    .toList();
            assertEquals(outside.isDozenOrColumn() ? 12 : 18, returns.size());
            assertEquals(BigInteger.valueOf(outside.isDozenOrColumn() ? 3 : 2), returns.getFirst());
            assertEquals(BigInteger.ZERO, american.payout(bet, BigInteger.ONE, new Pocket(0)));
            assertEquals(BigInteger.ZERO, american.payout(bet, BigInteger.ONE, Pocket.DOUBLE_ZERO));
        }
        assertEquals(BigInteger.TWO, american.payout(Bet.fromId("red"), BigInteger.ONE, new Pocket(36)));
        assertEquals(BigInteger.TWO, american.payout(Bet.fromId("black"), BigInteger.ONE, new Pocket(2)));
        assertEquals(BigInteger.valueOf(3),
                american.payout(Bet.fromId("first_column"), BigInteger.ONE, new Pocket(34)));
        assertEquals(BigInteger.valueOf(3),
                american.payout(Bet.fromId("second_dozen"), BigInteger.ONE, new Pocket(24)));
    }

    @Test
    void rejectsUnavailablePocketAndInvalidInput() {
        RouletteGame european = new RouletteGame(bound -> 0, RouletteRules.european());

        assertThrows(IllegalArgumentException.class, () -> european.validate(Bet.fromId("00")));
        assertThrows(IllegalArgumentException.class,
                () -> european.payout(Bet.fromId("red"), BigInteger.ONE, Pocket.DOUBLE_ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> european.payout(Bet.fromId("red"), BigInteger.ZERO, new Pocket(1)));
        assertThrows(IllegalArgumentException.class, () -> Bet.fromId("37"));
        assertThrows(IllegalArgumentException.class, () -> Bet.fromId("01"));
        assertThrows(IllegalArgumentException.class, () -> Bet.fromId("invalid"));
        assertThrows(IllegalArgumentException.class, () -> new RouletteRules(false, 0, 2, 3));
    }

    @Test
    void appliesConfiguredMultipliers() {
        RouletteGame european = new RouletteGame(bound -> 0, new RouletteRules(false, 9, 4, 5));
        Pocket three = new Pocket(3);
        assertEquals(BigInteger.valueOf(9), european.payout(Bet.fromId("3"), BigInteger.ONE, three));
        assertEquals(BigInteger.valueOf(4), european.payout(Bet.fromId("odd"), BigInteger.ONE, three));
        assertEquals(BigInteger.valueOf(5), european.payout(Bet.fromId("third_column"), BigInteger.ONE, three));
    }
}
