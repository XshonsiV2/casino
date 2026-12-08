import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;
import com.xshonsi.cobbleroyale.game.v3.crash.CrashRound;
import com.xshonsi.cobbleroyale.game.v3.limbo.LimboRound;
import com.xshonsi.cobbleroyale.game.v3.mines.MinesRound;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/** Pure, reproducible engine checks. The reported intervals describe single sampled proportions. */
final class GameMathLab {
    private static final int[] LIMBO_TARGETS = {105, 200, 1_000, 10_000};
    private static final int[] CRASH_CHECKS = {21, 100, 200, 399};
    private static final List<UUID> RIDERS = List.of(new UUID(0, 1));

    public static void main(String[] args) {
        if (args.length != 2) {
            throw new IllegalArgumentException("Usage: GameMathLab <seed> <sample-size>");
        }
        long seed = Long.decode(args[0]);
        int size = Integer.parseInt(args[1]);
        if (size < 1) {
            throw new IllegalArgumentException("Sample size must be positive");
        }
        System.out.println("method,engine,event,seed,trials,observed_hits,exact_hits,exact_trials,wilson_low,wilson_high");
        pokerCensus();
        sampleMines(seed, size);
        sampleLimbo(seed, size);
        sampleCrash(seed, size);
    }

    private static void pokerCensus() {
        List<Card> deck = new ArrayList<>(52);
        for (Card.Suit suit : Card.Suit.values()) {
            for (Card.Rank rank : Card.Rank.values()) {
                deck.add(new Card(rank, suit));
            }
        }
        var sample = Arrays.asList(new Card[5]);
        int[] census = new int[PokerHandRank.Category.values().length];
        for (int a = 0; a < 48; a++) {
            sample.set(0, deck.get(a));
            for (int b = a + 1; b < 49; b++) {
                sample.set(1, deck.get(b));
                for (int c = b + 1; c < 50; c++) {
                    sample.set(2, deck.get(c));
                    for (int d = c + 1; d < 51; d++) {
                        sample.set(3, deck.get(d));
                        for (int e = d + 1; e < 52; e++) {
                            sample.set(4, deck.get(e));
                            census[PokerHandRank.bestOf(sample).category().ordinal()]++;
                        }
                    }
                }
            }
        }
        int total = Arrays.stream(census).sum();
        int[] expected = {1_302_540, 1_098_240, 123_552, 54_912, 10_200, 5_108, 3_744, 624, 40};
        if (total != 2_598_960 || !Arrays.equals(expected, census)) {
            throw new IllegalStateException("Five-card census mismatch: " + Arrays.toString(census));
        }
        for (var category : PokerHandRank.Category.values()) {
            int index = category.ordinal();
            System.out.printf(Locale.ROOT, "exact,poker,%s,,%d,%d,%d,%d,,%n",
                    category.name().toLowerCase(Locale.ROOT), total, census[index], expected[index], total);
        }
    }

    private static void sampleMines(long seed, int size) {
        Random random = new Random(seed);
        int[] seen = new int[MinesRound.CELL_COUNT];
        for (int i = 0; i < size; i++) {
            var round = new MinesRound(MinesRound.DEFAULT_HAZARDS, random::nextInt);
            for (int cell = 0; cell < MinesRound.CELL_COUNT && !round.finished(); cell++) {
                round.reveal(cell);
            }
            int hazards = round.revealedHazardBitmask();
            if (Integer.bitCount(hazards) != MinesRound.DEFAULT_HAZARDS) {
                throw new IllegalStateException("Inconsistent hazard count in board " + i);
            }
            for (int cell = 0; cell < seen.length; cell++) {
                seen[cell] += (hazards >>> cell) & 1;
            }
        }
        for (int cell = 0; cell < seen.length; cell++) {
            sampled("mines", "hazard_at_" + cell, seed, size, seen[cell], 5, 25);
        }
    }

    private static void sampleLimbo(long seed, int size) {
        Random random = new Random(seed);
        var round = new LimboRound();
        int[] hits = new int[LIMBO_TARGETS.length];
        for (int i = 0; i < size; i++) {
            int result = round.launch(LimboRound.MIN_TARGET_BASIS, random::nextInt).resultBasis();
            for (int check = 0; check < hits.length; check++) {
                if (result >= LIMBO_TARGETS[check]) {
                    hits[check]++;
                }
            }
        }
        for (int check = 0; check < hits.length; check++) {
            int target = LIMBO_TARGETS[check];
            sampled("limbo", "result_at_least_" + target, seed, size, hits[check], 1_000_000 / target, 10_000);
        }
    }

    private static void sampleCrash(long seed, int size) {
        Random random = new Random(seed);
        int[] hits = new int[CRASH_CHECKS.length];
        for (int i = 0; i < size; i++) {
            var round = new CrashRound(RIDERS, 0, random::nextInt);
            round.tick(400);
            long end = round.revealedCrashTick();
            for (int check = 0; check < hits.length; check++) {
                if (end > CRASH_CHECKS[check]) {
                    hits[check]++;
                }
            }
        }
        for (int check = 0; check < hits.length; check++) {
            int tick = CRASH_CHECKS[check];
            int exact = 0;
            for (int roll = 1; roll <= 1_000; roll++) {
                if (Math.min(400, 10 + 12_000 / (roll + 25)) > tick) {
                    exact++;
                }
            }
            sampled("crash", "active_after_tick_" + tick, seed, size, hits[check], exact, 1_000);
        }
    }

    private static void sampled(String engine, String event, long seed, int total, int hits, int exact, int exactTotal) {
        double z = 1.95996398454;
        double p = (double) hits / total;
        double zSquared = z * z;
        double denominator = 1 + zSquared / total;
        double center = (p + zSquared / (2 * total)) / denominator;
        double radius = z * Math.sqrt((p * (1 - p) + zSquared / (4 * total)) / total) / denominator;
        System.out.printf(Locale.ROOT, "sample,%s,%s,%d,%d,%d,%d,%d,%.8f,%.8f%n",
                engine, event, seed, total, hits, exact, exactTotal, Math.max(0, center - radius), Math.min(1, center + radius));
    }
}
