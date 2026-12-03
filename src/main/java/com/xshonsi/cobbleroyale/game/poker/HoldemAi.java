package com.xshonsi.cobbleroyale.game.poker;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.RngService;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Pure server-side Texas Hold'em opponent AI.
 * Evaluates preflop hole-card quality and postflop hand rank against pot odds,
 * always returning a legal action from {@link HoldemRound.View#actions()}.
 */
public final class HoldemAi {
    public record Decision(HoldemRound.Action action, BigInteger raiseTo) {
        public Decision {
            Objects.requireNonNull(action, "action");
        }
    }

    private HoldemAi() {}

    public static Decision decide(HoldemRound.View view, UUID aiId, RngService rng) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(aiId, "aiId");
        Objects.requireNonNull(rng, "rng");
        Set<HoldemRound.Action> legal = view.actions();
        if (legal.isEmpty()) {
            throw new IllegalStateException("AI has no legal poker actions");
        }

        HoldemRound.SeatView self = view.seats().stream()
                .filter(s -> s.player().equals(aiId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("AI seat missing from view"));

        double strength = handStrength(self.cards(), view.board());
        // Add small controlled variance (-0.08..+0.08) so play feels natural and non-robotic
        double jitter = (rng.nextInt(17) - 8) / 100.0;
        double effective = Math.max(0.0, Math.min(1.0, strength + jitter));

        BigInteger pot = view.seats().stream()
                .map(HoldemRound.SeatView::committed)
                .reduce(BigInteger.ZERO, BigInteger::add);
        BigInteger toCall = view.amountToCall();
        double potOdds = toCall.signum() <= 0
                ? 0.0
                : toCall.doubleValue() / Math.max(1.0, pot.add(toCall).doubleValue());

        BigInteger maxRaiseTo = self.streetCommitted().add(self.stack());
        BigInteger minRaiseTo = view.minimumRaiseTo();

        // Free check or initiative bet when nothing is owed
        if (legal.contains(HoldemRound.Action.CHECK)) {
            if (effective >= 0.72 && legal.contains(HoldemRound.Action.RAISE) && maxRaiseTo.compareTo(minRaiseTo) >= 0) {
                BigInteger target = chooseRaiseTarget(minRaiseTo, maxRaiseTo, pot, effective);
                return new Decision(HoldemRound.Action.RAISE, target);
            }
            if (effective >= 0.88 && legal.contains(HoldemRound.Action.ALL_IN) && rng.nextInt(3) == 0) {
                return new Decision(HoldemRound.Action.ALL_IN, null);
            }
            return new Decision(HoldemRound.Action.CHECK, null);
        }

        // Facing a bet
        if (effective >= 0.78 && legal.contains(HoldemRound.Action.RAISE) && maxRaiseTo.compareTo(minRaiseTo) >= 0) {
            BigInteger target = chooseRaiseTarget(minRaiseTo, maxRaiseTo, pot, effective);
            return new Decision(HoldemRound.Action.RAISE, target);
        }
        if (effective >= 0.90 && legal.contains(HoldemRound.Action.ALL_IN)) {
            return new Decision(HoldemRound.Action.ALL_IN, null);
        }
        if (effective + 0.08 >= potOdds && legal.contains(HoldemRound.Action.CALL)) {
            return new Decision(HoldemRound.Action.CALL, null);
        }
        if (effective >= 0.65 && legal.contains(HoldemRound.Action.ALL_IN)) {
            return new Decision(HoldemRound.Action.ALL_IN, null);
        }
        // Occasional call with marginal draws on small bets
        if (potOdds <= 0.20 && effective >= 0.25 && legal.contains(HoldemRound.Action.CALL)) {
            return new Decision(HoldemRound.Action.CALL, null);
        }
        return legal.contains(HoldemRound.Action.FOLD)
                ? new Decision(HoldemRound.Action.FOLD, null)
                : new Decision(legal.iterator().next(), null);
    }

    private static BigInteger chooseRaiseTarget(BigInteger minRaiseTo, BigInteger maxRaiseTo,
                                                BigInteger pot, double effective) {
        BigInteger halfPot = pot.divide(BigInteger.TWO).max(BigInteger.ONE);
        BigInteger desired = effective >= 0.86
                ? minRaiseTo.add(pot)
                : minRaiseTo.add(halfPot);
        if (desired.compareTo(minRaiseTo) < 0) {
            desired = minRaiseTo;
        }
        if (desired.compareTo(maxRaiseTo) > 0) {
            desired = maxRaiseTo;
        }
        return desired;
    }

    static double handStrength(List<Card> hole, List<Card> board) {
        if (hole.size() < 2) {
            return 0.35;
        }
        if (board.size() < 3) {
            return preflopStrength(hole.get(0), hole.get(1));
        }
        List<Card> combined = new ArrayList<>(hole.size() + board.size());
        combined.addAll(hole);
        combined.addAll(board);
        PokerHandRank rank = PokerHandRank.bestOf(combined);
        return switch (rank.category()) {
            case HIGH_CARD -> 0.24 + highCardBonus(hole) * 0.14;
            case PAIR -> 0.50 + highCardBonus(hole) * 0.14;
            case TWO_PAIR -> 0.72;
            case THREE_OF_A_KIND -> 0.80;
            case STRAIGHT -> 0.86;
            case FLUSH -> 0.90;
            case FULL_HOUSE -> 0.95;
            case FOUR_OF_A_KIND -> 0.98;
            case STRAIGHT_FLUSH -> 1.00;
        };
    }

    private static double preflopStrength(Card a, Card b) {
        int r1 = a.rank().highValue();
        int r2 = b.rank().highValue();
        int high = Math.max(r1, r2);
        int low = Math.min(r1, r2);
        boolean pair = r1 == r2;
        boolean suited = a.suit() == b.suit();
        int gap = high - low;

        double score = (high - 2) / 12.0 * 0.34 + (low - 2) / 12.0 * 0.16;
        if (pair) {
            score = 0.55 + (high - 2) / 12.0 * 0.40;
        } else {
            if (suited) {
                score += 0.08;
            }
            if (gap <= 2) {
                score += 0.06;
            } else if (gap == 3) {
                score += 0.03;
            }
            if (high == 14 && low >= 10) {
                score += 0.22;
            } else if (high >= 12 && low >= 10) {
                score += 0.14;
            }
        }
        return Math.max(0.10, Math.min(0.96, score));
    }

    private static double highCardBonus(List<Card> hole) {
        int max = 2;
        for (Card c : hole) {
            max = Math.max(max, c.rank().highValue());
        }
        return (max - 2) / 12.0;
    }
}
