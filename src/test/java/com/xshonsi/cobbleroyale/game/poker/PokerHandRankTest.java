package com.xshonsi.cobbleroyale.game.poker;

import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.FLUSH;
import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.FOUR_OF_A_KIND;
import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.FULL_HOUSE;
import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.HIGH_CARD;
import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.PAIR;
import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.STRAIGHT;
import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.STRAIGHT_FLUSH;
import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.THREE_OF_A_KIND;
import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.TWO_PAIR;
import static java.util.Comparator.comparingInt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.ScriptedDeck;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PokerHandRankTest {
    @Test
    void ranksWheelBelowHigherStraightsAndFindsBestFiveOfSeven() {
        PokerHandRank wheel = rank("AS", "2C", "3S", "4D", "5S", "9H", "KS");
        PokerHandRank six = rank("2S", "3C", "4S", "5D", "6S", "9H", "KS");
        PokerHandRank straightFlush = rank("AH", "2H", "3H", "4H", "5H", "KC", "3S");

        assertEquals(new PokerHandRank(STRAIGHT, List.of(5)), wheel);
        assertTrue(six.compareTo(wheel) > 0);
        assertEquals(new PokerHandRank(STRAIGHT_FLUSH, List.of(5)), straightFlush);
    }

    @Test
    void picksHigherTripletForFullHouseAndUsesEveryFlushKicker() {
        PokerHandRank twoTriplets = rank("7C", "7D", "7H", "KC", "KD", "KH", "8D");
        PokerHandRank strong = rank("AS", "KS", "JS", "8S", "6S", "7D", "9D");
        PokerHandRank weak = rank("AS", "KS", "JS", "8S", "5S", "7D", "9D");

        assertEquals(new PokerHandRank(FULL_HOUSE, List.of(13, 7)), twoTriplets);
        assertEquals(FLUSH, strong.category());
        assertTrue(strong.compareTo(weak) > 0);
        assertTrue(twoTriplets.compareTo(strong) > 0);
    }

    @Test
    void picksBestTwoPairWithThirdPairAsKicker() {
        PokerHandRank threePairs = rank("AC", "AD", "KC", "KD", "QC", "QD", "2S");
        assertEquals(new PokerHandRank(TWO_PAIR, List.of(14, 13, 12)), threePairs);
    }

    @Test
    void rejectsRepeatedNullAndOutOfRangeCardCounts() {
        assertThrows(IllegalArgumentException.class, () -> rank("7C", "7C", "7H", "KC", "KD"));
        assertThrows(IllegalArgumentException.class, () -> rank("7C", "8C", "9C", "TC"));
        assertThrows(IllegalArgumentException.class, () -> rank("2C", "3C", "4C", "5C", "6C", "7C", "8C", "9C"));
        assertThrows(IllegalArgumentException.class, () -> PokerHandRank.bestOf(
                Arrays.asList(ScriptedDeck.card("AC"), null, ScriptedDeck.card("KC"), ScriptedDeck.card("QC"), ScriptedDeck.card("JC"))));
    }

    @Test
    void matchesBruteForceFiveCardOracleAcrossTenThousandRandomHands() {
        List<Card> deck = new ArrayList<>(52);
        for (Card.Suit s : Card.Suit.values()) {
            for (Card.Rank r : Card.Rank.values()) {
                deck.add(new Card(r, s));
            }
        }
        Random random = new Random(90210L);
        for (int trial = 0; trial < 10_000; trial++) {
            Collections.shuffle(deck, random);
            int size = 5 + (trial % 3);
            List<Card> hand = List.copyOf(deck.subList(0, size));
            PokerHandRank fast = PokerHandRank.bestOf(hand);
            PokerHandRank oracle = bruteForceBestOf(hand);
            assertEquals(oracle, fast, "Mismatch on hand " + hand);
        }

        // Verify packed score ordering agrees strictly with PokerHandRank.compareTo
        List<Card> prevHand = null;
        for (int trial = 0; trial < 2_000; trial++) {
            Collections.shuffle(deck, random);
            List<Card> current = List.copyOf(deck.subList(0, 7));
            if (prevHand != null) {
                int expected = Integer.compare(referenceOrder(bruteForceBestOf(prevHand)),
                        referenceOrder(bruteForceBestOf(current)));
                int rankCmp = Integer.signum(PokerHandRank.bestOf(prevHand).compareTo(PokerHandRank.bestOf(current)));
                int scoreCmp = Integer.compare(PokerHandRank.bestScoreOf(prevHand), PokerHandRank.bestScoreOf(current));
                assertEquals(expected, rankCmp, "Rank ordering diverged");
                assertEquals(expected, scoreCmp, "Packed score ordering diverged");
            }
            prevHand = current;
        }
    }

    private static PokerHandRank bruteForceBestOf(List<Card> cards) {
        PokerHandRank best = null;
        int n = cards.size();
        for (int mask = 0; mask < (1 << n); mask++) {
            if (Integer.bitCount(mask) != 5) {
                continue;
            }
            List<Card> five = new ArrayList<>(5);
            for (int i = 0; i < n; i++) {
                if ((mask & (1 << i)) != 0) {
                    five.add(cards.get(i));
                }
            }
            PokerHandRank candidate = rankFiveByGroups(five);
            if (best == null || referenceOrder(candidate) > referenceOrder(best)) {
                best = candidate;
            }
        }
        return best;
    }

    private static PokerHandRank rankFiveByGroups(List<Card> cards) {
        int[] frequency = new int[15];
        for (Card card : cards) {
            frequency[card.rank().highValue()]++;
        }
        List<Integer> groups = IntStream.rangeClosed(2, 14).filter(rank -> frequency[rank] > 0).boxed()
                .sorted(comparingInt((Integer rank) -> frequency[rank]).thenComparingInt(rank -> rank).reversed())
                .toList();
        int first = groups.getFirst();
        int second = groups.get(1);
        int straightHigh = 0;
        if (groups.size() == 5) {
            if (first - groups.getLast() == 4) {
                straightHigh = first;
            } else if (groups.equals(List.of(14, 5, 4, 3, 2))) {
                straightHigh = 5;
            }
        }
        boolean flush = cards.stream().allMatch(card -> card.suit() == cards.getFirst().suit());
        if (straightHigh > 0) {
            return new PokerHandRank(flush ? STRAIGHT_FLUSH : STRAIGHT, List.of(straightHigh));
        }
        PokerHandRank.Category category = switch (frequency[first]) {
            case 4 -> FOUR_OF_A_KIND;
            case 3 -> frequency[second] == 2 ? FULL_HOUSE : THREE_OF_A_KIND;
            case 2 -> frequency[second] == 2 ? TWO_PAIR : PAIR;
            default -> flush ? FLUSH : HIGH_CARD;
        };
        return new PokerHandRank(category, groups);
    }

    private static int referenceOrder(PokerHandRank rank) {
        int score = rank.category().ordinal();
        for (int i = 0; i < 5; i++) {
            score = score * 15 + (i < rank.tiebreakers().size() ? rank.tiebreakers().get(i) : 0);
        }
        return score;
    }

    private static PokerHandRank rank(String... cards) {
        return PokerHandRank.bestOf(Arrays.stream(cards).map(ScriptedDeck::card).toList());
    }
}
