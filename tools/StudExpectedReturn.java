import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;
import com.xshonsi.cobbleroyale.game.v3.stud.StudRound;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Exact ordered, disjoint five-card hand pairs. Dealer up-card identity is unused by these two policies. */
final class StudExpectedReturn {
    record Values(double before, double after) {}

    private static final int[][] CHOOSE = new int[53][6];
    private static final int[] SUBSET_SIGN = new int[32];

    static {
        for (int n = 0; n <= 52; n++) {
            CHOOSE[n][0] = 1;
            for (int k = 1; k <= Math.min(n, 5); k++) {
                CHOOSE[n][k] = CHOOSE[n - 1][k - 1] + CHOOSE[n - 1][k];
            }
        }
        for (int subset = 0; subset < 32; subset++) {
            SUBSET_SIGN[subset] = (Integer.bitCount(subset) & 1) == 0 ? 1 : -1;
        }
    }

    private StudExpectedReturn() {}

    static Values compute() {
        var cards = new ArrayList<Card>(52);
        for (Card.Suit suit : Card.Suit.values()) {
            for (Card.Rank rank : Card.Rank.values()) {
                cards.add(new Card(rank, suit));
            }
        }
        int hands = CHOOSE[52][5];
        long[] masks = new long[hands];
        long[] ranked = new long[hands];
        long[] unqualified = new long[hands];
        int unqualifiedCount = 0;
        int qualifiedCount = 0;
        var noQualify = new HandIncidence();
        var lowerRank = new HandIncidence();
        var hand = new ArrayList<>(List.of(cards.get(0), cards.get(1), cards.get(2), cards.get(3), cards.get(4)));
        for (int e = 4; e < 52; e++) {
            hand.set(4, cards.get(e));
            for (int d = 3; d < e; d++) {
                hand.set(3, cards.get(d));
                for (int c = 2; c < d; c++) {
                    hand.set(2, cards.get(c));
                    for (int b = 1; b < c; b++) {
                        hand.set(1, cards.get(b));
                        for (int a = 0; a < b; a++) {
                            hand.set(0, cards.get(a));
                            int index = a + CHOOSE[b][2] + CHOOSE[c][3] + CHOOSE[d][4] + CHOOSE[e][5];
                            long mask = (1L << a) | (1L << b) | (1L << c) | (1L << d) | (1L << e);
                            masks[index] = mask;
                            int score = PokerHandRank.bestScoreOf(hand);
                            boolean hasPair = (score >>> 20) != 0;
                            boolean aceKing = (score >>> 12 & 0xff) == 0xED;
                            if (hasPair || aceKing) {
                                ranked[qualifiedCount++] = (long) score << 32 | index;
                            } else {
                                noQualify.add(mask);
                                unqualified[unqualifiedCount++] = mask;
                            }
                        }
                    }
                }
            }
        }
        int dealersPerPlayer = CHOOSE[47][5];
        long pairs = (long) hands * dealersPerPlayer;
        long beforeGross = pairs;
        for (int i = 0; i < unqualifiedCount; i++) {
            // Before: always play. Losses and wins cancel for two qualifying hands by symmetry.
            beforeGross -= dealersPerPlayer - noQualify.disjoint(unqualified[i]);
        }

        Arrays.sort(ranked, 0, qualifiedCount);
        long afterGross = 0;
        long afterStaked = pairs;
        int[] beatDealer = new int[qualifiedCount];
        for (int first = 0; first < qualifiedCount;) {
            int score = (int) (ranked[first] >>> 32);
            int end = first + 1;
            while (end < qualifiedCount && ranked[end] >>> 32 == score) {
                end++;
            }

            boolean play = (score >>> 20) != 0;
            int winGross = 0;
            if (play) {
                var exemplar = cardsFor(masks[(int) ranked[first]], cards);
                winGross = 4 + 2 * StudRound.raiseProfit(PokerHandRank.bestOf(exemplar));
                for (int i = first; i < end; i++) {
                    beatDealer[i] = lowerRank.disjoint(masks[(int) ranked[i]]);
                }
                afterStaked += 2L * (end - first) * dealersPerPlayer;
            }

            for (int i = first; i < end; i++) {
                lowerRank.add(masks[(int) ranked[i]]);
            }
            if (play) {
                for (int i = first; i < end; i++) {
                    long mask = masks[(int) ranked[i]];
                    int win = beatDealer[i];
                    int tie = lowerRank.disjoint(mask) - win;
                    afterGross += (long) winGross * win + 3L * tie + 4L * noQualify.disjoint(mask);
                }
            }
            first = end;
        }
        return new Values((double) beforeGross / pairs, (double) afterGross / afterStaked);
    }

    private static List<Card> cardsFor(long mask, List<Card> cards) {
        var hand = new ArrayList<Card>(5);
        while (mask != 0) {
            hand.add(cards.get(Long.numberOfTrailingZeros(mask)));
            mask &= mask - 1;
        }
        return hand;
    }

    /** Inclusion-exclusion with the 32 subsets of the player's five cards. */
    private static final class HandIncidence {
        private final int[][] counts = new int[6][];
        private final int[] indexes = new int[32];
        private final int[] sizes = new int[32];

        HandIncidence() {
            for (int k = 0; k <= 5; k++) {
                counts[k] = new int[CHOOSE[52][k]];
            }
        }

        void add(long mask) {
            indexSubsets(mask);
            for (int subset = 0; subset < 32; subset++) {
                counts[sizes[subset]][indexes[subset]]++;
            }
        }

        int disjoint(long mask) {
            indexSubsets(mask);
            int count = 0;
            for (int subset = 0; subset < 32; subset++) {
                count += SUBSET_SIGN[subset] * counts[sizes[subset]][indexes[subset]];
            }
            return count;
        }

        private void indexSubsets(long mask) {
            int subsets = 1;
            while (mask != 0) {
                int card = Long.numberOfTrailingZeros(mask);
                mask &= mask - 1;
                for (int i = 0; i < subsets; i++) {
                    int size = sizes[i] + 1;
                    sizes[subsets + i] = size;
                    indexes[subsets + i] = indexes[i] + CHOOSE[card][size];
                }
                subsets *= 2;
            }
        }
    }
}
