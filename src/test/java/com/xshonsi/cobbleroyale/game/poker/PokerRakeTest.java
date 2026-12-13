package com.xshonsi.cobbleroyale.game.poker;

import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaRound;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PokerRakeTest {
    private static final UUID FIRST = new UUID(0, 1);
    private static final UUID SECOND = new UUID(0, 2);

    @Test
    void aHandRoundsAcrossSidePotsAndCapsTheAggregateFee() {
        var rake = new PokerRake(BigInteger.TEN);
        assertEquals(BigInteger.ZERO, rake.collect(BigInteger.valueOf(19)));
        assertEquals(BigInteger.ONE, rake.collect(BigInteger.ONE));
        assertEquals(BigInteger.valueOf(29), rake.collect(BigInteger.valueOf(580)));
        assertEquals(BigInteger.ZERO, rake.collect(BigInteger.valueOf(2_000)));
        assertEquals(BigInteger.valueOf(30), rake.collected());
    }

    @Test
    void holdemPreflopFoldPaysNothingAndAnUncalledPostflopBetIsReturnedWhole() {
        var preflop = holdem();
        preflop.act(FIRST, HoldemRound.Action.FOLD, null);
        assertEquals(BigInteger.ZERO, preflop.rakeCollected());
        assertEquals(BigInteger.valueOf(2_000), paid(preflop));

        var postflop = holdem();
        postflop.act(FIRST, HoldemRound.Action.CALL, null);
        postflop.act(SECOND, HoldemRound.Action.CHECK, null);
        postflop.act(SECOND, HoldemRound.Action.ALL_IN, null);
        postflop.act(FIRST, HoldemRound.Action.FOLD, null);
        assertEquals(BigInteger.ONE, postflop.rakeCollected());
        assertEquals(BigInteger.valueOf(1_999), paid(postflop));
        assertEquals(BigInteger.valueOf(1_009), postflop.payouts().get(SECOND));
    }

    @Test
    void omahaOnlyChargesTheMatchedPostflopPot() {
        var round = new OmahaRound(List.of(FIRST, SECOND), 0, new SplittableRandom(72)::nextInt, true);
        round.act(FIRST, OmahaRound.Action.CALL, null);
        round.act(SECOND, OmahaRound.Action.CHECK, null);
        round.act(SECOND, OmahaRound.Action.RAISE, round.maxRaiseTo(SECOND));
        round.act(FIRST, OmahaRound.Action.FOLD, null);
        assertEquals(2, round.rakeCollected());
        assertEquals(1_018, round.finalStacks().get(SECOND));
        assertEquals(980, round.finalStacks().get(FIRST));
    }

    private static HoldemRound holdem() {
        var seats = List.of(new HoldemRound.Seat(FIRST, BigInteger.valueOf(1_000)),
                new HoldemRound.Seat(SECOND, BigInteger.valueOf(1_000)));
        return new HoldemRound(HoldemRound.Rules.defaults(), seats, 0, new SplittableRandom(72)::nextInt, true);
    }

    private static BigInteger paid(HoldemRound round) {
        return round.payouts().values().stream().reduce(BigInteger.ZERO, BigInteger::add);
    }
}
