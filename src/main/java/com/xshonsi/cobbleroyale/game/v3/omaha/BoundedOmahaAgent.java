package com.xshonsi.cobbleroyale.game.v3.omaha;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Bounded legal-information Omaha AI agent.
 * - Consumes ONLY {@link PublicContext} (own 4 hole cards + revealed community cards + public pot/stack/actions).
 * - ZERO access to deck order or opponent hole cards.
 * - Fixed bounded computation budget ({@link #MAX_ROLLOUTS} = 24 postflop Monte Carlo rollouts).
 * - Zero player profiling or adaptive exploitation.
 */
public final class BoundedOmahaAgent {
    public static final int MAX_ROLLOUTS = 24;

    public record PublicContext(
            OmahaRound.Street street,
            List<Card> ownHoleCards,
            List<Card> board,
            int pot,
            int stack,
            int amountToCall,
            int minRaiseTo,
            int maxRaiseTo,
            int activeOpponents,
            Set<OmahaRound.Action> legalActions
    ) {
        public static PublicContext fromView(OmahaRound.View view, UUID selfId) {
            Objects.requireNonNull(view, "view");
            Objects.requireNonNull(selfId, "selfId");
            List<Card> ownCards = List.of();
            int stack = 0;
            int activeOpp = 0;
            for (OmahaRound.SeatView seat : view.seats()) {
                if (seat.player().equals(selfId)) {
                    ownCards = seat.visibleCards();
                    stack = seat.stack();
                } else if (!seat.folded()) {
                    activeOpp++;
                }
            }
            return new PublicContext(
                    view.street(), ownCards, view.board(), view.pot(), stack,
                    view.amountToCall(), view.minRaiseTo(), view.maxRaiseTo(),
                    Math.max(1, activeOpp), view.legalActions()
            );
        }
    }

    public record Decision(OmahaRound.Action action, Integer raiseTo) {}

    public Decision decide(PublicContext ctx, RngService rng) {
        Objects.requireNonNull(ctx, "ctx");
        Objects.requireNonNull(rng, "rng");
        if (ctx.legalActions().isEmpty()) {
            throw new IllegalArgumentException("No legal Omaha actions available");
        }
        double equity = estimateEquity(ctx, rng);
        double potOdds = ctx.amountToCall() <= 0
                ? 0.0
                : (double) ctx.amountToCall() / Math.max(1.0, ctx.pot() + ctx.amountToCall());

        if (ctx.amountToCall() == 0) {
            if (equity >= 0.62 && ctx.legalActions().contains(OmahaRound.Action.RAISE)) {
                int target = clampRaise(ctx, ctx.minRaiseTo() + Math.max(0, (ctx.maxRaiseTo() - ctx.minRaiseTo()) / 3));
                return new Decision(OmahaRound.Action.RAISE, target);
            }
            if (ctx.legalActions().contains(OmahaRound.Action.CHECK)) {
                return new Decision(OmahaRound.Action.CHECK, null);
            }
        } else {
            if (equity >= Math.max(0.68, potOdds + 0.18) && ctx.legalActions().contains(OmahaRound.Action.RAISE)) {
                int target = clampRaise(ctx, ctx.minRaiseTo());
                return new Decision(OmahaRound.Action.RAISE, target);
            }
            if (equity >= potOdds - 0.04) {
                if (ctx.legalActions().contains(OmahaRound.Action.CALL)) {
                    return new Decision(OmahaRound.Action.CALL, null);
                }
                if (ctx.legalActions().contains(OmahaRound.Action.ALL_IN) && equity >= 0.55) {
                    return new Decision(OmahaRound.Action.ALL_IN, null);
                }
            }
            if (ctx.legalActions().contains(OmahaRound.Action.FOLD)) {
                return new Decision(OmahaRound.Action.FOLD, null);
            }
        }
        if (ctx.legalActions().contains(OmahaRound.Action.CHECK)) {
            return new Decision(OmahaRound.Action.CHECK, null);
        }
        if (ctx.legalActions().contains(OmahaRound.Action.CALL)) {
            return new Decision(OmahaRound.Action.CALL, null);
        }
        return new Decision(OmahaRound.Action.FOLD, null);
    }

    private int clampRaise(PublicContext ctx, int desired) {
        return Math.clamp(desired, ctx.minRaiseTo(), ctx.maxRaiseTo());
    }

    private double estimateEquity(PublicContext ctx, RngService rng) {
        if (ctx.ownHoleCards().size() != 4) {
            return 0.35;
        }
        if (ctx.board().size() < 3) {
            return preflopHeuristic(ctx.ownHoleCards());
        }
        // Build remaining unseen cards purely from public board + own 4 cards
        List<Card> unseen = new ArrayList<>(48);
        for (Card.Suit s : Card.Suit.values()) {
            for (Card.Rank r : Card.Rank.values()) {
                Card c = new Card(r, s);
                if (!ctx.ownHoleCards().contains(c) && !ctx.board().contains(c)) {
                    unseen.add(c);
                }
            }
        }
        int boardNeeded = 5 - ctx.board().size();
        int oppCardsNeeded = 4; // Compare against 1 sampled opponent hand (fast bounded O(MAX_ROLLOUTS))
        int drawsNeeded = boardNeeded + oppCardsNeeded;
        if (unseen.size() < drawsNeeded) {
            return 0.5;
        }

        double wins = 0.0;
        List<Card> simBoard = new ArrayList<>(5);
        List<Card> oppHole = new ArrayList<>(4);
        for (int trial = 0; trial < MAX_ROLLOUTS; trial++) {
            // Partial Fisher-Yates for only the drawsNeeded positions (O(drawsNeeded) per rollout)
            for (int i = 0; i < drawsNeeded; i++) {
                int swapIdx = i + rng.nextInt(unseen.size() - i);
                Card tmp = unseen.get(i);
                unseen.set(i, unseen.get(swapIdx));
                unseen.set(swapIdx, tmp);
            }
            simBoard.clear();
            simBoard.addAll(ctx.board());
            for (int i = 0; i < boardNeeded; i++) {
                simBoard.add(unseen.get(i));
            }
            oppHole.clear();
            for (int i = 0; i < 4; i++) {
                oppHole.add(unseen.get(boardNeeded + i));
            }
            int myScore = OmahaHandEvaluator.bestScore(ctx.ownHoleCards(), simBoard);
            int oppScore = OmahaHandEvaluator.bestScore(oppHole, simBoard);
            if (myScore > oppScore) {
                wins += 1.0;
            } else if (myScore == oppScore) {
                wins += 0.5;
            }
        }
        double singleOppEquity = wins / MAX_ROLLOUTS;
        // Adjust conservatively for multiway opponents without exceeding rollout budget
        return Math.pow(singleOppEquity, Math.min(3, ctx.activeOpponents()));
    }

    /** Fast deterministic preflop heuristic valuing high pairs, double-suitedness, and connectedness. */
    private double preflopHeuristic(List<Card> hole) {
        int[] rankCounts = new int[15];
        int[] suitCounts = new int[4];
        int highSum = 0;
        for (Card c : hole) {
            rankCounts[c.rank().highValue()]++;
            suitCounts[c.suit().ordinal()]++;
            highSum += c.rank().highValue();
        }
        double score = 0.30 + (highSum / 56.0) * 0.20;
        int pairs = 0;
        for (int r = 2; r <= 14; r++) {
            if (rankCounts[r] == 2) {
                pairs++;
                score += (r >= 11 ? 0.14 : 0.08);
            } else if (rankCounts[r] >= 3) {
                // Trips in Omaha hole are weaker (only 2 can be used)
                score -= 0.06;
            }
        }
        if (pairs == 2) {
            score += 0.08;
        }
        int suitedPairs = 0;
        for (int s = 0; s < 4; s++) {
            if (suitCounts[s] == 2) {
                suitedPairs++;
            }
        }
        score += suitedPairs * 0.06;
        return Math.clamp(score, 0.10, 0.85);
    }
}
