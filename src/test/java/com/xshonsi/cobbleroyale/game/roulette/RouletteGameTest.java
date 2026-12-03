package com.xshonsi.cobbleroyale.game.roulette;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void enumeratesExactBetCountsByTypeForEuropeanAndAmerican() {
        Map<BetType, Long> euroCounts = countByType(RouletteLayout.EUROPEAN);
        assertEquals(37L, euroCounts.get(BetType.STRAIGHT));
        assertEquals(60L, euroCounts.get(BetType.SPLIT));
        assertEquals(12L, euroCounts.get(BetType.STREET));
        assertEquals(22L, euroCounts.get(BetType.CORNER));
        assertEquals(11L, euroCounts.get(BetType.SIX_LINE));
        assertEquals(2L, euroCounts.get(BetType.TRIO));
        assertEquals(1L, euroCounts.get(BetType.FIRST_FOUR));
        assertEquals(12L, euroCounts.get(BetType.OUTSIDE));
        assertEquals(157, RouletteLayout.EUROPEAN.validBets().size());

        Map<BetType, Long> amerCounts = countByType(RouletteLayout.AMERICAN);
        assertEquals(38L, amerCounts.get(BetType.STRAIGHT));
        assertEquals(62L, amerCounts.get(BetType.SPLIT));
        assertEquals(12L, amerCounts.get(BetType.STREET));
        assertEquals(22L, amerCounts.get(BetType.CORNER));
        assertEquals(11L, amerCounts.get(BetType.SIX_LINE));
        assertEquals(1L, amerCounts.get(BetType.TRIO));
        assertEquals(0L, amerCounts.getOrDefault(BetType.FIRST_FOUR, 0L));
        assertEquals(12L, amerCounts.get(BetType.OUTSIDE));
        assertEquals(158, RouletteLayout.AMERICAN.validBets().size());
    }

    @Test
    void provesExactRtpInvariantForEveryValidBetOnBothWheels() {
        assertWheelInvariant(new RouletteGame(bound -> 0, RouletteRules.european()), 37);
        assertWheelInvariant(new RouletteGame(bound -> 0, RouletteRules.american()), 38);
    }

    private static void assertWheelInvariant(RouletteGame game, int wheelSize) {
        List<Pocket> wheel = game.wheel();
        assertEquals(wheelSize, wheel.size());
        for (Bet bet : game.layout().validBets().values()) {
            assertEquals(bet, Bet.fromId(bet.id()), "Canonical round-trip failed for " + bet.id());
            BigInteger sumReturns = BigInteger.ZERO;
            int winCount = 0;
            BigInteger winPayout = BigInteger.ZERO;
            for (Pocket pocket : wheel) {
                BigInteger payout = game.payout(bet, BigInteger.ONE, pocket);
                if (payout.signum() > 0) {
                    winCount++;
                    winPayout = payout;
                    sumReturns = sumReturns.add(payout);
                }
            }
            assertEquals(bet.pockets().size(), winCount, "Covered pocket count mismatch for " + bet.id());
            // Invariant: covered * totalMultiplier / wheelSize == 36 / wheelSize <=> sumReturns == 36
            assertEquals(BigInteger.valueOf(36), sumReturns,
                    "Expected return numerator must be 36 for " + bet.id());
            assertEquals(BigInteger.valueOf(36), BigInteger.valueOf(winCount).multiply(winPayout),
                    "covered * totalPayout must equal 36 for " + bet.id());
        }
    }

    @Test
    void verifiesZeroZoneAdjacencyRulesOnEuropeanAndAmericanLayouts() {
        RouletteGame european = new RouletteGame(bound -> 0, RouletteRules.european());
        RouletteGame american = new RouletteGame(bound -> 0, RouletteRules.american());

        // European zero touches 1, 2, 3 -> splits, trios 0-1-2 & 0-2-3, first four 0-1-2-3
        for (String id : List.of("straight:0", "split:0-1", "split:0-2", "split:0-3",
                "trio:0-1-2", "trio:0-2-3", "firstfour:0-1-2-3")) {
            Bet bet = Bet.fromId(id);
            european.validate(bet);
            assertEquals(id, bet.id());
        }
        assertThrows(IllegalArgumentException.class, () -> european.validate(Bet.fromId("straight:00")));
        assertThrows(IllegalArgumentException.class, () -> european.validate(Bet.fromId("split:0-00")));
        assertThrows(IllegalArgumentException.class, () -> european.validate(Bet.fromId("split:00-2")));
        assertThrows(IllegalArgumentException.class, () -> european.validate(Bet.fromId("split:00-3")));
        assertThrows(IllegalArgumentException.class, () -> european.validate(Bet.fromId("trio:0-00-2")));

        // American: 0 touches 1, 2, 00; 00 touches 2, 3, 0; trio 0-00-2 valid; no firstfour, no 0-3 split, no basket
        for (String id : List.of("straight:0", "straight:00", "split:0-00", "split:0-1", "split:0-2",
                "split:00-2", "split:00-3", "trio:0-00-2")) {
            Bet bet = Bet.fromId(id);
            american.validate(bet);
            assertEquals(id, bet.id());
        }
        assertThrows(IllegalArgumentException.class, () -> american.validate(Bet.fromId("split:0-3")));
        assertThrows(IllegalArgumentException.class, () -> american.validate(Bet.fromId("trio:0-1-2")));
        assertThrows(IllegalArgumentException.class, () -> american.validate(Bet.fromId("trio:0-2-3")));
        assertThrows(IllegalArgumentException.class, () -> american.validate(Bet.fromId("firstfour:0-1-2-3")));
        assertThrows(IllegalArgumentException.class, () -> Bet.fromId("split:00-1"));
        assertThrows(IllegalArgumentException.class, () -> Bet.fromId("basket:0-00-1-2-3"));

        // Verify American geometric positions: 00 is top half (touching 3 & 2), 0 is bottom half (touching 2 & 1)
        RouletteLayout.CellRect zero = RouletteLayout.AMERICAN.cell(new Pocket(0));
        RouletteLayout.CellRect doubleZero = RouletteLayout.AMERICAN.cell(Pocket.DOUBLE_ZERO);
        assertTrue(doubleZero.centerY() < zero.centerY(), "American 00 must be above 0 (next to 3 and 2)");
        assertTrue(RouletteLayout.shareEdge(zero, RouletteLayout.AMERICAN.cell(new Pocket(1))));
        assertTrue(RouletteLayout.shareEdge(zero, RouletteLayout.AMERICAN.cell(new Pocket(2))));
        assertFalse(RouletteLayout.shareEdge(zero, RouletteLayout.AMERICAN.cell(new Pocket(3))));
        assertTrue(RouletteLayout.shareEdge(doubleZero, RouletteLayout.AMERICAN.cell(new Pocket(2))));
        assertTrue(RouletteLayout.shareEdge(doubleZero, RouletteLayout.AMERICAN.cell(new Pocket(3))));
        assertFalse(RouletteLayout.shareEdge(doubleZero, RouletteLayout.AMERICAN.cell(new Pocket(1))));
    }

    @Test
    void paysAllInsideAndOutsideBetTypesCorrectlyWithBigIntegerPrecision() {
        RouletteGame european = new RouletteGame(bound -> 0, RouletteRules.european());
        BigInteger wager = BigInteger.ONE.shiftLeft(92);

        assertEquals(wager.multiply(BigInteger.valueOf(36)), european.payout(Bet.fromId("straight:17"), wager, new Pocket(17)));
        assertEquals(wager.multiply(BigInteger.valueOf(18)), european.payout(Bet.fromId("split:17-20"), wager, new Pocket(20)));
        assertEquals(wager.multiply(BigInteger.valueOf(12)), european.payout(Bet.fromId("street:16"), wager, new Pocket(18)));
        assertEquals(wager.multiply(BigInteger.valueOf(12)), european.payout(Bet.fromId("trio:0-1-2"), wager, new Pocket(0)));
        assertEquals(wager.multiply(BigInteger.valueOf(9)), european.payout(Bet.fromId("corner:17-18-20-21"), wager, new Pocket(21)));
        assertEquals(wager.multiply(BigInteger.valueOf(9)), european.payout(Bet.fromId("firstfour:0-1-2-3"), wager, new Pocket(3)));
        assertEquals(wager.multiply(BigInteger.valueOf(6)), european.payout(Bet.fromId("sixline:16"), wager, new Pocket(21)));
        assertEquals(wager.multiply(BigInteger.valueOf(3)), european.payout(Bet.fromId("outside:second_dozen"), wager, new Pocket(24)));
        assertEquals(wager.multiply(BigInteger.valueOf(3)), european.payout(Bet.fromId("outside:first_column"), wager, new Pocket(34)));
        assertEquals(wager.multiply(BigInteger.valueOf(2)), european.payout(Bet.fromId("outside:red"), wager, new Pocket(36)));
        assertEquals(BigInteger.ZERO, european.payout(Bet.fromId("outside:red"), wager, new Pocket(0)));
    }

    @Test
    void rejectsNonCanonicalNonAdjacentAndInvalidBets() {
        RouletteGame european = new RouletteGame(bound -> 0, RouletteRules.european());

        for (String bad : List.of(
                "", "17", "0", "00", "red", "straight:37", "straight:01",
                "split:20-17", "split:17-17", "split:1-5", "split:3-4", "split:00-0",
                "street:17", "street:16-17-18", "street:0", "street:35",
                "corner:21-20-18-17", "corner:3-4-6-7", "corner:1-2-3-4",
                "sixline:17", "sixline:34", "sixline:16-21",
                "trio:0-2-1", "trio:0-1-3", "trio:00-0-2",
                "firstfour:0-3-2-1", "basket:0-00-1-2-3",
                "outside:RED", "outside:green", "invalid"
        )) {
            assertThrows(IllegalArgumentException.class, () -> Bet.fromId(bad),
                    "Expected rejection of non-canonical/invalid bet: " + bad);
        }

        assertThrows(IllegalArgumentException.class,
                () -> european.payout(Bet.fromId("outside:red"), BigInteger.ONE, Pocket.DOUBLE_ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> european.payout(Bet.fromId("outside:red"), BigInteger.ZERO, new Pocket(1)));
        assertThrows(IllegalArgumentException.class, () -> new RouletteRules(false, 0, 2, 3));
        assertThrows(IllegalArgumentException.class, () -> new RouletteRules(false, RouletteRules.MAX_MULTIPLIER + 1, 2, 3));
    }

    @Test
    void verifiesAuthenticPocketColorDistributionForBothWheels() {
        long euroRed = RouletteGame.wheelOrder(false).stream().filter(p -> p.color() == Pocket.Color.RED).count();
        long euroBlack = RouletteGame.wheelOrder(false).stream().filter(p -> p.color() == Pocket.Color.BLACK).count();
        long euroGreen = RouletteGame.wheelOrder(false).stream().filter(p -> p.color() == Pocket.Color.GREEN).count();
        assertEquals(18L, euroRed);
        assertEquals(18L, euroBlack);
        assertEquals(1L, euroGreen);

        long amerRed = RouletteGame.wheelOrder(true).stream().filter(p -> p.color() == Pocket.Color.RED).count();
        long amerBlack = RouletteGame.wheelOrder(true).stream().filter(p -> p.color() == Pocket.Color.BLACK).count();
        long amerGreen = RouletteGame.wheelOrder(true).stream().filter(p -> p.color() == Pocket.Color.GREEN).count();
        assertEquals(18L, amerRed);
        assertEquals(18L, amerBlack);
        assertEquals(2L, amerGreen);
    }

    @Test
    void appliesConfiguredMultipliers() {
        RouletteGame european = new RouletteGame(bound -> 0, new RouletteRules(false, 9, 4, 5));
        Pocket three = new Pocket(3);
        assertEquals(BigInteger.valueOf(9), european.payout(Bet.fromId("straight:3"), BigInteger.ONE, three));
        assertEquals(BigInteger.valueOf(4), european.payout(Bet.fromId("outside:odd"), BigInteger.ONE, three));
        assertEquals(BigInteger.valueOf(5), european.payout(Bet.fromId("outside:third_column"), BigInteger.ONE, three));
    }

    private static Map<BetType, Long> countByType(RouletteLayout layout) {
        Map<BetType, Long> counts = new EnumMap<>(BetType.class);
        for (Bet bet : layout.validBets().values()) {
            counts.merge(bet.type(), 1L, Long::sum);
        }
        return counts;
    }
}
