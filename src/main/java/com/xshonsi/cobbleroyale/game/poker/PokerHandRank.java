package com.xshonsi.cobbleroyale.game.poker;

import com.xshonsi.cobbleroyale.game.cards.Card;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** The category and ordered tie breakers of the best five-card poker hand. */
public record PokerHandRank(Category category, List<Integer> tiebreakers) implements Comparable<PokerHandRank> {
    public enum Category {
        HIGH_CARD, PAIR, TWO_PAIR, THREE_OF_A_KIND, STRAIGHT, FLUSH, FULL_HOUSE, FOUR_OF_A_KIND, STRAIGHT_FLUSH
    }

    public PokerHandRank {
        Objects.requireNonNull(category, "category");
        tiebreakers = List.copyOf(tiebreakers);
    }

    public static PokerHandRank bestOf(List<Card> cards) {
        Objects.requireNonNull(cards, "cards");
        int cardCount = cards.size();
        if (cardCount < 5 || cardCount > 7
            || cards.stream().anyMatch(Objects::isNull)
            || new HashSet<>(cards).size() != cardCount) {
            throw new IllegalArgumentException("Poker evaluation requires five to seven distinct cards");
        }

        PokerHandRank best = null;
        for (int mask = 0; mask < 1 << cardCount; mask++) {
            if (Integer.bitCount(mask) != 5) {
                continue;
            }
            List<Card> hand = new ArrayList<>(5);
            for (int index = 0; index < cardCount; index++) {
                if ((mask & 1 << index) != 0) {
                    hand.add(cards.get(index));
                }
            }
            PokerHandRank rank = evaluateFive(hand);
            if (best == null || rank.compareTo(best) > 0) {
                best = rank;
            }
        }
        return Objects.requireNonNull(best);
    }

    private static PokerHandRank evaluateFive(List<Card> cards) {
        int[] counts = new int[15];
        Card.Suit suit = cards.getFirst().suit();
        boolean flush = true;
        for (Card card : cards) {
            counts[card.rank().highValue()]++;
            flush &= card.suit() == suit;
        }

        List<Integer> singles = new ArrayList<>(5);
        List<Integer> pairs = new ArrayList<>(2);
        int trips = 0;
        int quads = 0;
        for (int rank = 14; rank >= 2; rank--) {
            switch (counts[rank]) {
                case 1 -> singles.add(rank);
                case 2 -> pairs.add(rank);
                case 3 -> trips = rank;
                case 4 -> quads = rank;
                default -> { }
            }
        }
        int straight = straightHigh(singles);
        if (flush && straight > 0) {
            return new PokerHandRank(Category.STRAIGHT_FLUSH, List.of(straight));
        }
        if (quads > 0) {
            return new PokerHandRank(Category.FOUR_OF_A_KIND, List.of(quads, singles.getFirst()));
        }
        if (trips > 0 && !pairs.isEmpty()) {
            return new PokerHandRank(Category.FULL_HOUSE, List.of(trips, pairs.getFirst()));
        }
        if (flush) {
            return new PokerHandRank(Category.FLUSH, singles);
        }
        if (straight > 0) {
            return new PokerHandRank(Category.STRAIGHT, List.of(straight));
        }
        if (trips > 0) {
            return new PokerHandRank(Category.THREE_OF_A_KIND, List.of(trips, singles.get(0), singles.get(1)));
        }
        if (pairs.size() == 2) {
            return new PokerHandRank(Category.TWO_PAIR, List.of(pairs.get(0), pairs.get(1), singles.getFirst()));
        }
        if (pairs.size() == 1) {
            return new PokerHandRank(Category.PAIR, List.of(pairs.getFirst(), singles.get(0), singles.get(1), singles.get(2)));
        }
        return new PokerHandRank(Category.HIGH_CARD, singles);
    }

    private static int straightHigh(List<Integer> ranks) {
        if (ranks.size() != 5) {
            return 0;
        }
        if (ranks.getFirst() - ranks.getLast() == 4) {
            return ranks.getFirst();
        }
        return ranks.equals(List.of(14, 5, 4, 3, 2)) ? 5 : 0;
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
