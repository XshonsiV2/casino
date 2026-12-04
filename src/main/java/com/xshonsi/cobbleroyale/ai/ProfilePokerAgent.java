package com.xshonsi.cobbleroyale.ai;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * Pure Java profile-driven poker agent with explicit behavioral states, street context,
 * an emergency elapsed-time guard, strict legal-action validation, and automatic fallback.
 *
 * Notice: Heuristic hand scores are kept distinct from sampled win equity (used only by ADVANCED
 * via bounded Monte Carlo rollouts over remaining unknown cards, never peeking at real deck state).
 */
public final class ProfilePokerAgent implements PokerAgent {
    public static final long DEFAULT_BUDGET_NANOS = 10_000_000L; // 10 ms emergency guard (40 rollouts take ~0.1 ms)

    private static final List<Card> FULL_DECK = buildFullDeck();

    private final AiProfile profile;
    private final long budgetNanos;
    private final LongSupplier nanoTime;

    public ProfilePokerAgent(AiProfile profile) {
        this(profile, DEFAULT_BUDGET_NANOS);
    }

    public ProfilePokerAgent(AiProfile profile, long budgetNanos) {
        this(profile, budgetNanos, System::nanoTime);
    }

    ProfilePokerAgent(AiProfile profile, long budgetNanos, LongSupplier nanoTime) {
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime");
        this.profile = Objects.requireNonNull(profile, "profile");
        this.budgetNanos = Math.max(100_000L, budgetNanos);
    }

    @Override
    public AiProfile profile() {
        return profile;
    }

    @Override
    public Decision decide(PublicContext context, RngService rng) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(rng, "rng");
        Set<HoldemRound.Action> legal = context.legalActions();
        if (legal.isEmpty()) {
            throw new IllegalStateException("No legal poker actions available");
        }

        long deadline = nanoTime.getAsLong() + budgetNanos;
        try {
            double strength = evaluateStrength(context, rng, deadline);
            double jitterRange = profile.noiseAmplitude();
            double jitter = jitterRange <= 0.0 ? 0.0
                    : ((rng.nextInt(201) - 100) / 100.0) * jitterRange;
            double effective = clamp01(strength + jitter);

            BigInteger toCall = context.amountToCall();
            BigInteger pot = context.potTotal();
            double potOdds = toCall.signum() <= 0
                    ? 0.0
                    : safeRatio(toCall, pot.add(toCall));
            BigInteger maxRaiseTo = context.streetCommitted().add(context.stack());
            BigInteger minRaiseTo = context.minimumRaiseTo();
            boolean canRaise = legal.contains(HoldemRound.Action.RAISE)
                    && maxRaiseTo.compareTo(minRaiseTo) >= 0;

            boolean bluffTrigger = rng.nextInt(100) < (int) Math.round(profile.bluffRate() * 100.0);

            // 1. No bet to call (CHECK available)
            if (legal.contains(HoldemRound.Action.CHECK)) {
                if (effective >= profile.raiseThreshold() && canRaise) {
                    BigInteger target = sizeRaise(minRaiseTo, maxRaiseTo, pot, effective, context.street());
                    return validate(context, new Decision(HoldemRound.Action.RAISE, target,
                            AgentState.VALUE_BETTING, strength, "poker.ai.reason.value_bet"));
                }
                if (bluffTrigger && canRaise && context.street() != HoldemRound.Street.PREFLOP) {
                    BigInteger target = sizeRaise(minRaiseTo, maxRaiseTo, pot, 0.55, context.street());
                    return validate(context, new Decision(HoldemRound.Action.RAISE, target,
                            AgentState.BLUFFING, strength, "poker.ai.reason.pressure"));
                }
                if (effective >= 0.91 && legal.contains(HoldemRound.Action.ALL_IN) && profile != AiProfile.CONSERVATIVE) {
                    return validate(context, new Decision(HoldemRound.Action.ALL_IN, null,
                            AgentState.VALUE_BETTING, strength, "poker.ai.reason.strong_all_in"));
                }
                return validate(context, new Decision(HoldemRound.Action.CHECK, null,
                        AgentState.EVALUATING, strength, "poker.ai.reason.check_control"));
            }

            // 2. Facing a bet (CALL / RAISE / FOLD / ALL_IN)
            if (effective >= profile.raiseThreshold() + 0.06 && canRaise) {
                BigInteger target = sizeRaise(minRaiseTo, maxRaiseTo, pot, effective, context.street());
                return validate(context, new Decision(HoldemRound.Action.RAISE, target,
                        AgentState.VALUE_BETTING, strength, "poker.ai.reason.value_raise"));
            }
            if (bluffTrigger && profile == AiProfile.UNPREDICTABLE && canRaise && effective >= 0.30) {
                BigInteger target = sizeRaise(minRaiseTo, maxRaiseTo, pot, 0.62, context.street());
                return validate(context, new Decision(HoldemRound.Action.RAISE, target,
                        AgentState.BLUFFING, strength, "poker.ai.reason.bluff_raise"));
            }
            if (effective >= 0.90 && legal.contains(HoldemRound.Action.ALL_IN)) {
                return validate(context, new Decision(HoldemRound.Action.ALL_IN, null,
                        AgentState.VALUE_BETTING, strength, "poker.ai.reason.strong_all_in"));
            }

            double requiredStrength = Math.max(profile.callMargin(), potOdds);
            if (effective >= requiredStrength && legal.contains(HoldemRound.Action.CALL)) {
                return validate(context, new Decision(HoldemRound.Action.CALL, null,
                        AgentState.CALLING_ODDS, strength, "poker.ai.reason.pot_odds"));
            }
            // When short-stacked (CALL unavailable), ALL_IN acts as the call option priced by stack pot odds
            if (!legal.contains(HoldemRound.Action.CALL) && legal.contains(HoldemRound.Action.ALL_IN)) {
                double stackOdds = safeRatio(context.stack(), pot.add(context.stack()));
                if (effective >= Math.max(profile.callMargin() * 0.75, stackOdds)) {
                    return validate(context, new Decision(HoldemRound.Action.ALL_IN, null,
                            AgentState.DEFENDING, strength, "poker.ai.reason.short_stack_all_in"));
                }
            }
            if (profile == AiProfile.BEGINNER && potOdds <= 0.35 && legal.contains(HoldemRound.Action.CALL)) {
                return validate(context, new Decision(HoldemRound.Action.CALL, null,
                        AgentState.DEFENDING, strength, "poker.ai.reason.loose_call"));
            }
            if (effective >= 0.68 && legal.contains(HoldemRound.Action.ALL_IN)) {
                return validate(context, new Decision(HoldemRound.Action.ALL_IN, null,
                        AgentState.DEFENDING, strength, "poker.ai.reason.short_stack_all_in"));
            }
            return validate(context, new Decision(HoldemRound.Action.FOLD, null,
                    AgentState.FOLDING, strength, "poker.ai.reason.fold_weak"));
        } catch (RuntimeException ignored) {
            return fallback(context);
        }
    }

    private double evaluateStrength(PublicContext context, RngService rng, long deadline) {
        if (profile.equityRollouts() > 0 && context.privateCards().size() == 2) {
            return estimateMonteCarloEquity(context.privateCards(), context.communityCards(),
                    context.activeOpponents(), profile.equityRollouts(), rng, deadline, nanoTime);
        }
        return heuristicScore(context.privateCards(), context.communityCards(), context.street());
    }

    static double estimateMonteCarloEquity(List<Card> hole, List<Card> board,
                                           int rollouts, RngService rng, long deadlineNanos) {
        return estimateMonteCarloEquity(hole, board, 1, rollouts, rng, deadlineNanos);
    }

    /**
     * Bounded Monte Carlo equity estimate using ONLY the agent's 2 private cards and public board.
     * Draws hypothetical opponent cards and remaining community cards from the remaining unknown cards.
     */
    static double estimateMonteCarloEquity(List<Card> hole, List<Card> board, int activeOpponents,
                                           int rollouts, RngService rng, long deadlineNanos) {
        return estimateMonteCarloEquity(hole, board, activeOpponents, rollouts, rng, deadlineNanos, System::nanoTime);
    }

    private static double estimateMonteCarloEquity(List<Card> hole, List<Card> board, int activeOpponents,
                                                  int rollouts, RngService rng, long deadlineNanos,
                                                  LongSupplier nanoTime) {
        List<Card> unknown = new ArrayList<>(52 - hole.size() - board.size());
        for (Card c : FULL_DECK) {
            if (!hole.contains(c) && !board.contains(c)) {
                unknown.add(c);
            }
        }
        int opponents = Math.max(1, Math.min(activeOpponents, 5));
        int neededBoard = Math.max(0, 5 - board.size());
        int neededCards = opponents * 2 + neededBoard;
        if (unknown.size() < neededCards) {
            return heuristicScore(hole, board, HoldemRound.Street.RIVER);
        }

        double equitySum = 0.0;
        int completed = 0;
        List<Card> agentSeven = new ArrayList<>(7);
        List<Card> oppSeven = new ArrayList<>(7);

        for (int trial = 0; trial < rollouts; trial++) {
            if ((trial & 7) == 7 && nanoTime.getAsLong() > deadlineNanos) {
                break;
            }
            // Partial Fisher-Yates draw of only the needed cards
            for (int i = 0; i < neededCards; i++) {
                int j = i + rng.nextInt(unknown.size() - i);
                Card tmp = unknown.get(i);
                unknown.set(i, unknown.get(j));
                unknown.set(j, tmp);
            }
            agentSeven.clear();
            agentSeven.addAll(hole);
            agentSeven.addAll(board);
            int boardOffset = opponents * 2;
            for (int b = 0; b < neededBoard; b++) {
                agentSeven.add(unknown.get(boardOffset + b));
            }
            int agentScore = PokerHandRank.bestScoreOf(agentSeven);

            int bestOppScore = Integer.MIN_VALUE;
            int tiesWithAgent = 0;
            for (int opp = 0; opp < opponents; opp++) {
                oppSeven.clear();
                oppSeven.add(unknown.get(opp * 2));
                oppSeven.add(unknown.get(opp * 2 + 1));
                oppSeven.addAll(board);
                for (int b = 0; b < neededBoard; b++) {
                    oppSeven.add(unknown.get(boardOffset + b));
                }
                int oppScore = PokerHandRank.bestScoreOf(oppSeven);
                if (oppScore > bestOppScore) {
                    bestOppScore = oppScore;
                }
                if (oppScore == agentScore) {
                    tiesWithAgent++;
                }
            }
            if (agentScore > bestOppScore) {
                equitySum += 1.0;
            } else if (agentScore == bestOppScore) {
                equitySum += 1.0 / (tiesWithAgent + 1);
            }
            completed++;
        }
        return completed == 0 ? heuristicScore(hole, board, HoldemRound.Street.PREFLOP) : equitySum / completed;
    }

    /** Overflow-safe ratio in [0.0, 1.0] even for arbitrary-precision BigIntegers beyond Double.MAX_VALUE. */
    static double safeRatio(BigInteger numerator, BigInteger denominator) {
        if (numerator == null || denominator == null || numerator.signum() <= 0 || denominator.signum() <= 0) {
            return 0.0;
        }
        if (numerator.compareTo(denominator) >= 0) {
            return 1.0;
        }
        int shift = Math.max(0, denominator.bitLength() - 52);
        double num = numerator.shiftRight(shift).doubleValue();
        double den = denominator.shiftRight(shift).doubleValue();
        if (den <= 0.0 || !Double.isFinite(num) || !Double.isFinite(den)) {
            return 0.0;
        }
        return clamp01(num / den);
    }

    /** Heuristic hand evaluation (explicitly distinct from Monte Carlo equity). */
    public static double heuristicScore(List<Card> hole, List<Card> board, HoldemRound.Street street) {
        if (hole.size() < 2) {
            return 0.35;
        }
        if (board.size() < 3) {
            return preflopHeuristic(hole.get(0), hole.get(1));
        }
        List<Card> combined = new ArrayList<>(hole.size() + board.size());
        combined.addAll(hole);
        combined.addAll(board);
        PokerHandRank rank = PokerHandRank.bestOf(combined);
        double base = switch (rank.category()) {
            case HIGH_CARD -> 0.22 + highCardBonus(hole) * 0.12;
            case PAIR -> 0.48 + highCardBonus(hole) * 0.14;
            case TWO_PAIR -> 0.72;
            case THREE_OF_A_KIND -> 0.80;
            case STRAIGHT -> 0.86;
            case FLUSH -> 0.90;
            case FULL_HOUSE -> 0.95;
            case FOUR_OF_A_KIND -> 0.98;
            case STRAIGHT_FLUSH -> 1.00;
        };
        // Recognize flush draw bonus on flop/turn
        if (rank.category().ordinal() <= PokerHandRank.Category.PAIR.ordinal()
                && (street == HoldemRound.Street.FLOP || street == HoldemRound.Street.TURN)) {
            int[] suitCounts = new int[Card.Suit.values().length];
            for (Card c : combined) {
                suitCounts[c.suit().ordinal()]++;
            }
            for (int count : suitCounts) {
                if (count == 4) {
                    base += 0.10;
                    break;
                }
            }
        }
        return clamp01(base);
    }

    private static double preflopHeuristic(Card a, Card b) {
        int r1 = a.rank().highValue();
        int r2 = b.rank().highValue();
        int high = Math.max(r1, r2);
        int low = Math.min(r1, r2);
        boolean pair = r1 == r2;
        boolean suited = a.suit() == b.suit();
        int gap = high - low;
        double score = (high - 2) / 12.0 * 0.34 + (low - 2) / 12.0 * 0.16;
        if (pair) {
            score = 0.56 + (high - 2) / 12.0 * 0.39;
        } else {
            if (suited) score += 0.08;
            if (gap <= 2) score += 0.06;
            else if (gap == 3) score += 0.03;
            if (high == 14 && low >= 10) score += 0.22;
            else if (high >= 12 && low >= 10) score += 0.14;
        }
        return clamp01(score);
    }

    private static double highCardBonus(List<Card> hole) {
        int max = 2;
        for (Card c : hole) {
            max = Math.max(max, c.rank().highValue());
        }
        return (max - 2) / 12.0;
    }

    private BigInteger sizeRaise(BigInteger minRaiseTo, BigInteger maxRaiseTo,
                                 BigInteger pot, double effective, HoldemRound.Street street) {
        BigInteger fraction = switch (profile) {
            case BEGINNER -> BigInteger.ZERO;
            case CONSERVATIVE -> pot.divide(BigInteger.valueOf(3));
            case UNPREDICTABLE -> effective >= 0.80 ? pot : pot.multiply(BigInteger.TWO).divide(BigInteger.valueOf(3));
            case BALANCED, ADVANCED -> (effective >= 0.85 || street == HoldemRound.Street.RIVER)
                    ? pot.multiply(BigInteger.valueOf(3)).divide(BigInteger.valueOf(4))
                    : pot.divide(BigInteger.TWO);
        };
        BigInteger target = minRaiseTo.add(fraction);
        if (target.compareTo(minRaiseTo) < 0) return minRaiseTo;
        if (target.compareTo(maxRaiseTo) > 0) return maxRaiseTo;
        return target;
    }

    private static Decision validate(PublicContext context, Decision decision) {
        if (!context.legalActions().contains(decision.action())) {
            return fallback(context);
        }
        if (decision.action() == HoldemRound.Action.RAISE) {
            BigInteger max = context.streetCommitted().add(context.stack());
            if (decision.raiseTo() == null
                    || decision.raiseTo().compareTo(context.minimumRaiseTo()) < 0
                    || decision.raiseTo().compareTo(max) > 0) {
                return fallback(context);
            }
        }
        return decision;
    }

    private static Decision fallback(PublicContext context) {
        Set<HoldemRound.Action> legal = context.legalActions();
        if (legal.contains(HoldemRound.Action.CHECK)) {
            return new Decision(HoldemRound.Action.CHECK, null, AgentState.FALLBACK, 0.5, "poker.ai.reason.fallback");
        }
        if (legal.contains(HoldemRound.Action.FOLD)) {
            return new Decision(HoldemRound.Action.FOLD, null, AgentState.FALLBACK, 0.0, "poker.ai.reason.fallback");
        }
        return new Decision(legal.iterator().next(), null, AgentState.FALLBACK, 0.5, "poker.ai.reason.fallback");
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static List<Card> buildFullDeck() {
        List<Card> deck = new ArrayList<>(52);
        for (Card.Suit suit : EnumSet.allOf(Card.Suit.class)) {
            for (Card.Rank rank : EnumSet.allOf(Card.Rank.class)) {
                deck.add(new Card(rank, suit));
            }
        }
        return List.copyOf(deck);
    }
}
