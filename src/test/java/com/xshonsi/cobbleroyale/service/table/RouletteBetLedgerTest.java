package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class RouletteBetLedgerTest {
    @Test
    void enforcesZoneLimitsBalanceUndoRepeatDoubleAndPayouts() {
        RouletteBetLedger ledger = new RouletteBetLedger(List.of(17, 0));
        UUID player = UUID.randomUUID();
        Bet red = Bet.fromId("outside:red");
        Bet straight17 = Bet.fromId("straight:17");

        var o1 = ledger.place(player, red, BigInteger.valueOf(50), BigInteger.ZERO,
                BigInteger.TEN, BigInteger.valueOf(100), BigInteger.valueOf(200), 2, BigInteger.valueOf(150));
        assertTrue(o1.success());
        assertEquals(BigInteger.valueOf(50), o1.newRoundTotal());

        var o2 = ledger.place(player, straight17, BigInteger.valueOf(25), o1.newRoundTotal(),
                BigInteger.TEN, BigInteger.valueOf(100), BigInteger.valueOf(200), 2, BigInteger.valueOf(150));
        assertTrue(o2.success());
        assertEquals(BigInteger.valueOf(75), o2.newRoundTotal());

        // Zone cap (2) blocks a third distinct zone
        var tooMany = ledger.place(player, Bet.fromId("outside:odd"), BigInteger.TEN, o2.newRoundTotal(),
                BigInteger.TEN, BigInteger.valueOf(100), BigInteger.valueOf(200), 2, BigInteger.valueOf(150));
        assertFalse(tooMany.success());
        assertEquals("wager.too_many", tooMany.errorKey());

        // Double succeeds within balance 150 (75 * 2 = 150)
        var doubled = ledger.doubleBets(player, BigInteger.TEN, BigInteger.valueOf(100),
                BigInteger.valueOf(200), BigInteger.valueOf(150));
        assertTrue(doubled.success());
        assertEquals(BigInteger.valueOf(150), doubled.newRoundTotal());

        // Second double exceeds balance (300 > 150)
        var overBalance = ledger.doubleBets(player, BigInteger.TEN, BigInteger.valueOf(500),
                BigInteger.valueOf(500), BigInteger.valueOf(150));
        assertFalse(overBalance.success());
        assertEquals("wager.insufficient", overBalance.errorKey());

        // Settle on pocket 17 (black, straight17 wins 50 * 36 = 1800)
        RouletteGame game = new RouletteGame(b -> 0, RouletteRules.european());
        Map<UUID, BigInteger> payouts = ledger.settle(game, new Pocket(17));
        assertEquals(BigInteger.valueOf(50 * 36), payouts.get(player));
        assertTrue(ledger.hasLastBets(player));

        ledger.clearRound();
        assertFalse(ledger.hasBets(player));
        assertNull(ledger.undo(player, BigInteger.ZERO));

        // Repeat restores previous round bets
        var repeated = ledger.repeat(player, game, BigInteger.ZERO, BigInteger.TEN,
                BigInteger.valueOf(100), BigInteger.valueOf(200), 2, BigInteger.valueOf(150));
        assertTrue(repeated.success());
        assertEquals(BigInteger.valueOf(150), repeated.newRoundTotal());
    }

    @Test
    void boundsUndoLogAndRememberedPlayersAgainstMemoryGrowth() {
        RouletteBetLedger ledger = new RouletteBetLedger(List.of());
        UUID spammer = UUID.randomUUID();
        Bet straight0 = Bet.fromId("straight:0");
        BigInteger total = BigInteger.ZERO;
        for (int i = 0; i < RouletteBetLedger.MAX_UNDO_ENTRIES_PER_PLAYER + 50; i++) {
            var res = ledger.place(spammer, straight0, BigInteger.ONE, total,
                    BigInteger.ONE, BigInteger.valueOf(10_000), BigInteger.valueOf(10_000), 32, null);
            assertTrue(res.success());
            total = res.newRoundTotal();
        }
        assertEquals(RouletteBetLedger.MAX_UNDO_ENTRIES_PER_PLAYER, ledger.undoSize(spammer));

        RouletteGame game = new RouletteGame(b -> 0, RouletteRules.european());
        for (int p = 0; p < RouletteBetLedger.MAX_REMEMBERED_PLAYERS + 25; p++) {
            UUID pid = new UUID(0, p + 1);
            ledger.clearRound();
            ledger.place(pid, straight0, BigInteger.TEN, BigInteger.ZERO,
                    BigInteger.ONE, BigInteger.valueOf(1000), BigInteger.valueOf(1000), 32, null);
            ledger.settle(game, new Pocket(0));
        }
        assertEquals(RouletteBetLedger.MAX_REMEMBERED_PLAYERS, ledger.rememberedPlayerCount());
    }

    @Test
    void randomizedPlaceDoubleUndoAndRepeatStayConsistentWithStakeTotal() {
        RouletteBetLedger ledger = new RouletteBetLedger(List.of());
        RouletteGame game = new RouletteGame(b -> 0, RouletteRules.european());
        UUID player = UUID.randomUUID();
        List<Bet> bets = List.of(
                Bet.fromId("outside:red"),
                Bet.fromId("outside:black"),
                Bet.fromId("straight:0"),
                Bet.fromId("straight:17"),
                Bet.fromId("corner:17-18-20-21")
        );
        BigInteger min = BigInteger.ONE;
        BigInteger maxZone = BigInteger.valueOf(1_000_000L);
        BigInteger maxRound = BigInteger.valueOf(5_000_000L);
        BigInteger stake = BigInteger.ZERO;
        var rng = new java.util.Random(0x201E77EL);

        for (int step = 0; step < 250; step++) {
            int action = rng.nextInt(10);
            if (action < 6) {
                Bet target = bets.get(rng.nextInt(bets.size()));
                BigInteger amt = BigInteger.valueOf(1 + rng.nextInt(500));
                var res = ledger.place(player, target, amt, stake, min, maxZone, maxRound, 32, null);
                if (res.success()) {
                    stake = res.newRoundTotal();
                }
            } else if (action < 8) {
                var res = ledger.doubleBets(player, min, maxZone, maxRound, null);
                if (res.success()) {
                    stake = res.newRoundTotal();
                }
            } else {
                BigInteger rem = ledger.undo(player, stake);
                if (rem != null) {
                    stake = rem;
                }
            }
            // Sum of world chips must always equal tracked stake total!
            BigInteger chipSum = ledger.toWorldChips(id -> 0).stream()
                    .map(c -> c.amount())
                    .reduce(BigInteger.ZERO, BigInteger::add);
            assertEquals(stake, chipSum, "Ledger chip sum diverged from tracked stake at step " + step);
        }
    }
}
