package com.xshonsi.cobbleroyale.game.poker;

import java.math.BigInteger;

/** Five percent of the matched postflop pot, rounded down and capped at three big blinds per hand. */
public final class PokerRake {
    public static final int PERCENT = 5;
    public static final int CAP_BIG_BLINDS = 3;

    private static final BigInteger HUNDRED = BigInteger.valueOf(100);
    private static final BigInteger RATE = BigInteger.valueOf(PERCENT);
    private final BigInteger cap;
    private BigInteger matched = BigInteger.ZERO;
    private BigInteger collected = BigInteger.ZERO;

    public PokerRake(BigInteger bigBlind) {
        cap = bigBlind.multiply(BigInteger.valueOf(CAP_BIG_BLINDS));
    }

    public BigInteger collect(BigInteger matchedPot) {
        matched = matched.add(matchedPot);
        BigInteger next = matched.multiply(RATE).divide(HUNDRED).min(cap);
        BigInteger charge = next.subtract(collected);
        collected = next;
        return charge;
    }

    public BigInteger collected() {
        return collected;
    }
}
