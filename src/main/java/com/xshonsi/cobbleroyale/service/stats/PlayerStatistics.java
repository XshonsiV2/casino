package com.xshonsi.cobbleroyale.service.stats;

import java.math.BigInteger;

/**
 * Totals for committed results. Paid is the gross credit authorized by the journal.
 */
public record PlayerStatistics(long rounds, BigInteger wagered, BigInteger paid) {
    public static final PlayerStatistics EMPTY = new PlayerStatistics(0, BigInteger.ZERO, BigInteger.ZERO);

    public PlayerStatistics addResult(BigInteger stake, BigInteger gross) {
        return new PlayerStatistics(rounds + 1, wagered.add(stake), paid.add(gross));
    }
}
