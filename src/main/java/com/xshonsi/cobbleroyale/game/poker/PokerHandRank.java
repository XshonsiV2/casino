package com.xshonsi.cobbleroyale.game.poker;

import com.xshonsi.cobbleroyale.game.cards.Card;
import java.util.List;
import java.util.Objects;

/** The category and ordered tie breakers of the best five-card poker hand. */
public record PokerHandRank(Category category, List<Integer> tiebreakers) implements Comparable<PokerHandRank> {
    public enum Category {
        HIGH_CARD, PAIR, TWO_PAIR, THREE_OF_A_KIND, STRAIGHT, FLUSH, FULL_HOUSE, FOUR_OF_A_KIND, STRAIGHT_FLUSH
    }

    private static final int WHEEL_MASK = (1 << 14) | (1 << 5) | (1 << 4) | (1 << 3) | (1 << 2);

    public PokerHandRank {
        Objects.requireNonNull(category, "category");
        tiebreakers = List.copyOf(tiebreakers);
    }

    public static PokerHandRank bestOf(List<Card> cards) {
        return fromPackedScore(bestScoreOf(cards));
    }

    /**
     * Evaluates the best five-card hand from five to seven distinct cards directly into a packed
     * strictly-ordered 32-bit integer score with zero heap allocations.
     */
    public static int bestScoreOf(List<Card> cards) {
        Objects.requireNonNull(cards, "cards");
        int cardCount = cards.size();
        if (cardCount < 5 || cardCount > 7) {
            throw new IllegalArgumentException("Poker evaluation requires five to seven distinct cards");
        }

        int[] counts = new int[15];
        int[] suitMasks = new int[4];
        int[] suitCounts = new int[4];
        int allMask = 0;
        long seenCards = 0L;

        for (int i = 0; i < cardCount; i++) {
            Card card = cards.get(i);
            if (card == null) {
                throw new IllegalArgumentException("Poker evaluation requires five to seven distinct cards");
            }
            int suit = card.suit().ordinal();
            int rankOrd = card.rank().ordinal();
            long cardBit = 1L << (suit * 13 + rankOrd);
            if ((seenCards & cardBit) != 0L) {
                throw new IllegalArgumentException("Poker evaluation requires five to seven distinct cards");
            }
            seenCards |= cardBit;

            int rank = rankOrd + 2;
            counts[rank]++;
            int rankBit = 1 << rank;
            allMask |= rankBit;
            suitMasks[suit] |= rankBit;
            suitCounts[suit]++;
        }

        int flushSuit = -1;
        for (int s = 0; s < 4; s++) {
            if (suitCounts[s] >= 5) {
                flushSuit = s;
                break;
            }
        }

        if (flushSuit >= 0) {
            int sf = highestStraight(suitMasks[flushSuit]);
            if (sf > 0) {
                return pack(Category.STRAIGHT_FLUSH, sf, 0, 0, 0, 0);
            }
        }

        int quads = 0;
        int trips1 = 0;
        int trips2 = 0;
        int pair1 = 0;
        int pair2 = 0;
        for (int rank = 14; rank >= 2; rank--) {
            switch (counts[rank]) {
                case 4 -> quads = rank;
                case 3 -> {
                    if (trips1 == 0) {
                        trips1 = rank;
                    } else if (trips2 == 0) {
                        trips2 = rank;
                    }
                }
                case 2 -> {
                    if (pair1 == 0) {
                        pair1 = rank;
                    } else if (pair2 == 0) {
                        pair2 = rank;
                    }
                }
                default -> { }
            }
        }

        if (quads > 0) {
            int kicker = highestRankExcluding(counts, quads, 0);
            return pack(Category.FOUR_OF_A_KIND, quads, kicker, 0, 0, 0);
        }
        if (trips1 > 0 && (trips2 > 0 || pair1 > 0)) {
            int fullPair = Math.max(trips2, pair1);
            return pack(Category.FULL_HOUSE, trips1, fullPair, 0, 0, 0);
        }
        if (flushSuit >= 0) {
            return packTopFiveFromMask(Category.FLUSH, suitMasks[flushSuit]);
        }
        int straight = highestStraight(allMask);
        if (straight > 0) {
            return pack(Category.STRAIGHT, straight, 0, 0, 0, 0);
        }
        if (trips1 > 0) {
            int k1 = highestRankExcluding(counts, trips1, 0);
            int k2 = highestRankExcluding(counts, trips1, k1);
            return pack(Category.THREE_OF_A_KIND, trips1, k1, k2, 0, 0);
        }
        if (pair2 > 0) {
            int kicker = highestRankExcluding(counts, pair1, pair2);
            return pack(Category.TWO_PAIR, pair1, pair2, kicker, 0, 0);
        }
        if (pair1 > 0) {
            int k1 = highestRankExcluding(counts, pair1, 0);
            int k2 = highestRankExcluding(counts, pair1, k1);
            int k3 = highestRankExcludingThree(counts, pair1, k1, k2);
            return pack(Category.PAIR, pair1, k1, k2, k3, 0);
        }
        return packTopFiveFromMask(Category.HIGH_CARD, allMask);
    }

    private static int highestStraight(int mask) {
        for (int high = 14; high >= 6; high--) {
            int pattern = 0x1F << (high - 4);
            if ((mask & pattern) == pattern) {
                return high;
            }
        }
        return (mask & WHEEL_MASK) == WHEEL_MASK ? 5 : 0;
    }

    private static int highestRankExcluding(int[] counts, int ex1, int ex2) {
        for (int rank = 14; rank >= 2; rank--) {
            if (counts[rank] > 0 && rank != ex1 && rank != ex2) {
                return rank;
            }
        }
        return 0;
    }

    private static int highestRankExcludingThree(int[] counts, int ex1, int ex2, int ex3) {
        for (int rank = 14; rank >= 2; rank--) {
            if (counts[rank] > 0 && rank != ex1 && rank != ex2 && rank != ex3) {
                return rank;
            }
        }
        return 0;
    }

    private static int packTopFiveFromMask(Category category, int mask) {
        int score = category.ordinal() << 20;
        int shift = 16;
        for (int rank = 14; rank >= 2 && shift >= 0; rank--) {
            if ((mask & (1 << rank)) != 0) {
                score |= rank << shift;
                shift -= 4;
            }
        }
        return score;
    }

    private static int pack(Category category, int t0, int t1, int t2, int t3, int t4) {
        return (category.ordinal() << 20)
                | (t0 << 16)
                | (t1 << 12)
                | (t2 << 8)
                | (t3 << 4)
                | t4;
    }

    private static PokerHandRank fromPackedScore(int score) {
        Category category = Category.values()[score >>> 20];
        int t0 = (score >>> 16) & 0xF;
        int t1 = (score >>> 12) & 0xF;
        int t2 = (score >>> 8) & 0xF;
        int t3 = (score >>> 4) & 0xF;
        int t4 = score & 0xF;
        List<Integer> tiebreakers = switch (category) {
            case STRAIGHT_FLUSH, STRAIGHT -> List.of(t0);
            case FOUR_OF_A_KIND, FULL_HOUSE -> List.of(t0, t1);
            case THREE_OF_A_KIND, TWO_PAIR -> List.of(t0, t1, t2);
            case PAIR -> List.of(t0, t1, t2, t3);
            case FLUSH, HIGH_CARD -> List.of(t0, t1, t2, t3, t4);
        };
        return new PokerHandRank(category, tiebreakers);
    }

    @Override
    public int compareTo(PokerHandRank other) {
        int categoryComparison = category.compareTo(other.category);
        if (categoryComparison != 0) {
            return categoryComparison;
        }
        int commonLength = Math.min(tiebreakers.size(), other.tiebreakers.size());
        for (int i = 0; i < commonLength; i++) {
            int comparison = Integer.compare(tiebreakers.get(i), other.tiebreakers.get(i));
            if (comparison != 0) {
                return comparison;
            }
        }
        return Integer.compare(tiebreakers.size(), other.tiebreakers.size());
    }
}
