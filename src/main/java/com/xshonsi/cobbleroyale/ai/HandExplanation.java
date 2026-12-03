package com.xshonsi.cobbleroyale.ai;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Pure educational post-hand analyzer for Texas Hold'em.
 * Explains best 5-card hand categories, community-board ties, and fold resolutions.
 */
public final class HandExplanation {
    public record Summary(String key, List<String> args) {
        public Summary {
            args = List.copyOf(args);
        }
    }

    private HandExplanation() {}

    public static Summary explain(HoldemRound.View finalView, UUID viewerId, String winnerName) {
        List<HoldemRound.SeatView> active = finalView.seats().stream()
                .filter(s -> !s.folded())
                .toList();
        if (active.size() == 1) {
            return new Summary("casino.cobbleroyale.edu.poker.fold_win", List.of(winnerName));
        }
        if (finalView.board().size() < 5) {
            return new Summary("casino.cobbleroyale.edu.poker.hand_complete", List.of(winnerName));
        }
        PokerHandRank bestRank = null;
        int bestCount = 0;
        for (HoldemRound.SeatView seat : active) {
            if (seat.cards().size() < 2) {
                continue;
            }
            List<Card> seven = new ArrayList<>(7);
            seven.addAll(finalView.board());
            seven.addAll(seat.cards());
            PokerHandRank rank = PokerHandRank.bestOf(seven);
            int cmp = bestRank == null ? 1 : rank.compareTo(bestRank);
            if (cmp > 0) {
                bestRank = rank;
                bestCount = 1;
            } else if (cmp == 0) {
                bestCount++;
            }
        }
        if (bestRank == null) {
            return new Summary("casino.cobbleroyale.edu.poker.hand_complete", List.of(winnerName));
        }
        String categoryId = bestRank.category().name().toLowerCase(Locale.ROOT);
        if (bestCount > 1) {
            PokerHandRank boardRank = PokerHandRank.bestOf(finalView.board());
            if (boardRank.equals(bestRank)) {
                return new Summary("casino.cobbleroyale.edu.poker.board_tie", List.of(categoryId));
            }
            return new Summary("casino.cobbleroyale.edu.poker.split_pot", List.of(categoryId));
        }
        return new Summary("casino.cobbleroyale.edu.poker.showdown_win", List.of(winnerName, categoryId));
    }
}
