package com.xshonsi.cobbleroyale.ai;

import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.cards.Card;

import java.util.List;
import java.util.Set;

/**
 * Pure educational Blackjack tutor.
 * Classifies soft vs hard hands, Ace valuation, pair splits, and standard basic-strategy guidance
 * WITHOUT ever modifying dealer rules or round probabilities.
 */
public final class BlackjackTutor {
    public record Tip(String handTypeKey, String adviceKey, List<String> args) {
        public Tip {
            args = List.copyOf(args);
        }
    }

    private BlackjackTutor() {}

    public static Tip evaluate(BlackjackRound.HandView hand, Card dealerUpcard, Set<BlackjackRound.Action> legal) {
        String handTypeKey = hand.natural()
                ? "casino.cobbleroyale.edu.bj.type_natural"
                : hand.soft()
                        ? "casino.cobbleroyale.edu.bj.type_soft"
                        : "casino.cobbleroyale.edu.bj.type_hard";

        if (hand.natural()) {
            return new Tip(handTypeKey, "casino.cobbleroyale.edu.bj.tip_natural", List.of());
        }
        if (dealerUpcard == null || legal.isEmpty()) {
            return new Tip(handTypeKey, "casino.cobbleroyale.edu.bj.tip_settled", List.of(Integer.toString(hand.total())));
        }

        int dealerVal = dealerUpcard.rank() == Card.Rank.ACE ? 11 : dealerUpcard.rank().blackjackValue();
        int total = hand.total();

        // Pair split guidance
        if (legal.contains(BlackjackRound.Action.SPLIT) && hand.cards().size() == 2) {
            Card.Rank rank = hand.cards().getFirst().rank();
            if (rank == Card.Rank.ACE || rank == Card.Rank.EIGHT) {
                return new Tip(handTypeKey, "casino.cobbleroyale.edu.bj.tip_split_always", List.of());
            }
        }

        // Soft hand guidance (Ace counted as 11 without busting)
        if (hand.soft()) {
            if (total >= 19) {
                return new Tip(handTypeKey, "casino.cobbleroyale.edu.bj.tip_soft_stand", List.of(Integer.toString(total)));
            }
            if (total == 18 && dealerVal >= 9) {
                return new Tip(handTypeKey, "casino.cobbleroyale.edu.bj.tip_soft_hit", List.of(Integer.toString(total)));
            }
            if (total <= 17) {
                return new Tip(handTypeKey, "casino.cobbleroyale.edu.bj.tip_soft_safe_hit", List.of(Integer.toString(total)));
            }
            return new Tip(handTypeKey, "casino.cobbleroyale.edu.bj.tip_soft_stand", List.of(Integer.toString(total)));
        }

        // Hard hand guidance
        if (total == 11 && legal.contains(BlackjackRound.Action.DOUBLE)) {
            return new Tip(handTypeKey, "casino.cobbleroyale.edu.bj.tip_double_11", List.of());
        }
        if (total >= 17) {
            return new Tip(handTypeKey, "casino.cobbleroyale.edu.bj.tip_hard_stand", List.of(Integer.toString(total)));
        }
        if (total >= 12 && total <= 16 && dealerVal >= 2 && dealerVal <= 6) {
            return new Tip(handTypeKey, "casino.cobbleroyale.edu.bj.tip_dealer_weak",
                    List.of(Integer.toString(total), Integer.toString(dealerVal)));
        }
        return new Tip(handTypeKey, "casino.cobbleroyale.edu.bj.tip_hard_hit", List.of(Integer.toString(total)));
    }
}
