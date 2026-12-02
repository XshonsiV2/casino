package com.xshonsi.cobbleroyale.service.journal;

import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import java.math.BigInteger;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CasinoStatisticsTest {
    @Test
    void replaysEachSettledRoundOnceAndExcludesRefunds(@TempDir Path directory) {
        Path path = directory.resolve("stats.journal");
        UUID firstRound = UUID.randomUUID();
        UUID secondRound = UUID.randomUUID();
        UUID interruptedRound = UUID.randomUUID();
        UUID winner = UUID.randomUUID();
        UUID loser = UUID.randomUUID();
        BigInteger largeStake = BigInteger.ONE.shiftLeft(85);
        BigInteger gross = largeStake.multiply(BigInteger.TWO);
        PlayerStatistics winnerTotal = new PlayerStatistics(1, largeStake.add(BigInteger.TWO), gross);
        PlayerStatistics loserTotal = new PlayerStatistics(2, BigInteger.valueOf(4), BigInteger.ZERO);

        CasinoJournal journal = CasinoJournal.open(path).join();
        try {
            wager(journal, firstRound, winner, largeStake);
            wager(journal, firstRound, winner, BigInteger.TWO);
            wager(journal, firstRound, loser, BigInteger.ONE);
            journal.commitResult(firstRound, "first result", Map.of(winner, gross)).join();
            journal.commitResult(firstRound, "first result", Map.of(winner, gross)).join();

            wager(journal, secondRound, loser, BigInteger.valueOf(3));
            journal.commitResult(secondRound, "second result", Map.of()).join();
            wager(journal, interruptedRound, loser, BigInteger.TEN);
            assertEquals(winnerTotal, journal.statistics(winner).join());
            assertEquals(loserTotal, journal.statistics(loser).join());
        } finally {
            journal.closeAsync().join();
        }

        CasinoJournal reopened = CasinoJournal.open(path).join();
        try {
            assertEquals(winnerTotal, reopened.statistics(winner).join());
            assertEquals(loserTotal, reopened.statistics(loser).join());
            assertEquals(PlayerStatistics.EMPTY, reopened.statistics(UUID.randomUUID()).join());
        } finally {
            reopened.closeAsync().join();
        }
    }

    private static void wager(CasinoJournal journal, UUID round, UUID player, BigInteger amount) {
        var debit = journal.prepareReservation(round, UUID.randomUUID(), player, amount).join();
        journal.confirm(debit.id()).join();
    }
}
