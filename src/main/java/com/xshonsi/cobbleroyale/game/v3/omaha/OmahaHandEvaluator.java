package com.xshonsi.cobbleroyale.game.v3.omaha;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Exact Omaha poker hand evaluator enforcing the mandatory 2-hole + 3-board rule.
 * Enumerates all C(4,2) * C(boardSize,3) legal 5-card combinations (6 on flop, 24 on turn, 60 on river)
 * and evaluates each via {@link PokerHandRank#bestScoreOf(List)} using a single reusable 5-card buffer.
 * NEVER evaluates Hold'em 0+5 or 1+4 combinations.
 */
public final class OmahaHandEvaluator {
    private static final int[][] HOLE_PAIRS = {
            {0, 1}, {0, 2}, {0, 3}, {1, 2}, {1, 3}, {2, 3}
    };

    private OmahaHandEvaluator() {}

    public static int bestScore(List<Card> holeCards, List<Card> boardCards) {
        Objects.requireNonNull(holeCards, "holeCards");
        Objects.requireNonNull(boardCards, "boardCards");
        if (holeCards.size() != 4) {
            throw new IllegalArgumentException("Omaha requires exactly 4 private hole cards, got " + holeCards.size());
        }
        int boardSize = boardCards.size();
        if (boardSize < 3 || boardSize > 5) {
            throw new IllegalArgumentException("Omaha evaluation requires 3 to 5 board cards, got " + boardSize);
        }

        // Verify all hole + board cards are non-null and mutually distinct
        long seenMask = 0L;
        for (int i = 0; i < 4; i++) {
            seenMask = recordDistinctCard(holeCards.get(i), seenMask);
        }
        for (int i = 0; i < boardSize; i++) {
            seenMask = recordDistinctCard(boardCards.get(i), seenMask);
        }

        List<Card> five = new ArrayList<>(5);
        for (int i = 0; i < 5; i++) {
            five.add(null);
        }

        int bestScore = Integer.MIN_VALUE;
        for (int[] pair : HOLE_PAIRS) {
            five.set(0, holeCards.get(pair[0]));
            five.set(1, holeCards.get(pair[1]));
            for (int b0 = 0; b0 < boardSize - 2; b0++) {
                five.set(2, boardCards.get(b0));
                for (int b1 = b0 + 1; b1 < boardSize - 1; b1++) {
                    five.set(3, boardCards.get(b1));
                    for (int b2 = b1 + 1; b2 < boardSize; b2++) {
                        five.set(4, boardCards.get(b2));
                        int score = PokerHandRank.bestScoreOf(five);
                        if (score > bestScore) {
                            bestScore = score;
                        }
                    }
                }
            }
        }
        return bestScore;
    }

    public static PokerHandRank bestRank(List<Card> holeCards, List<Card> boardCards) {
        Objects.requireNonNull(holeCards, "holeCards");
        Objects.requireNonNull(boardCards, "boardCards");
        if (holeCards.size() != 4 || boardCards.size() < 3 || boardCards.size() > 5) {
            throw new IllegalArgumentException("Invalid Omaha card counts");
        }
        // Validate distinctness via bestScore first, then reconstruct best 5-card PokerHandRank
        int targetScore = bestScore(holeCards, boardCards);
        List<Card> five = new ArrayList<>(5);
        for (int i = 0; i < 5; i++) {
            five.add(null);
        }
        int boardSize = boardCards.size();
        for (int[] pair : HOLE_PAIRS) {
            five.set(0, holeCards.get(pair[0]));
            five.set(1, holeCards.get(pair[1]));
            for (int b0 = 0; b0 < boardSize - 2; b0++) {
                five.set(2, boardCards.get(b0));
                for (int b1 = b0 + 1; b1 < boardSize - 1; b1++) {
                    five.set(3, boardCards.get(b1));
                    for (int b2 = b1 + 1; b2 < boardSize; b2++) {
                        five.set(4, boardCards.get(b2));
                        if (PokerHandRank.bestScoreOf(five) == targetScore) {
                            return PokerHandRank.bestOf(five);
                        }
                    }
                }
            }
        }
        throw new IllegalStateException("Unreachable: best Omaha combination not found");
    }

    private static long recordDistinctCard(Card card, long seenMask) {
        if (card == null) {
            throw new IllegalArgumentException("Null card in Omaha hand");
        }
        long bit = 1L << (card.suit().ordinal() * 13 + card.rank().ordinal());
        if ((seenMask & bit) != 0L) {
            throw new IllegalArgumentException("Duplicate card in Omaha evaluation: " + card);
        }
        return seenMask | bit;
    }
}
