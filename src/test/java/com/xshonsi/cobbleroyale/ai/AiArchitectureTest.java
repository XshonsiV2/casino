package com.xshonsi.cobbleroyale.ai;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class AiArchitectureTest {
    @Test
    void allFiveProfilesProduceLegalReproducibleActionsAndConserveChips() {
        UUID human = UUID.fromString("00000000-0000-4000-8000-000000000001");
        UUID ai = UUID.fromString("00000000-0000-4000-8000-000000000002");
        BigInteger buyIn = BigInteger.valueOf(500);

        for (AiProfile profile : AiProfile.values()) {
            // Exercise all rollouts regardless of CPU scheduling, JIT or garbage collection.
            PokerAgent agent = new ProfilePokerAgent(profile, ProfilePokerAgent.DEFAULT_BUDGET_NANOS, () -> 0L);
            List<HoldemRound.Action> runA = simulateHands(agent, human, ai, buyIn, 40, 123456L + profile.ordinal());
            List<HoldemRound.Action> runB = simulateHands(agent, human, ai, buyIn, 40, 123456L + profile.ordinal());
            assertEquals(runA, runB, "Profile " + profile + " must be deterministic for a fixed seed");
        }
    }

    @Test
    void profilesShowVerifiableBehavioralDifferentiationBetweenConservativeAndUnpredictable() {
        UUID seatA = UUID.randomUUID();
        UUID seatB = UUID.randomUUID();
        PokerAgent conservative = new ProfilePokerAgent(AiProfile.CONSERVATIVE);
        PokerAgent unpredictable = new ProfilePokerAgent(AiProfile.UNPREDICTABLE);

        int conservativeAggressive = countAggressiveDecisions(conservative, seatA, seatB, 300, 998877L);
        int unpredictableAggressive = countAggressiveDecisions(unpredictable, seatA, seatB, 300, 998877L);

        assertTrue(unpredictableAggressive > conservativeAggressive,
                "UNPREDICTABLE (" + unpredictableAggressive + ") must play more aggressively than CONSERVATIVE ("
                        + conservativeAggressive + ")");
    }

    @Test
    void profilesBoundWorkEvenWithMoreThanFiveOpponents() {
        PokerAgent.PublicContext ctx = new PokerAgent.PublicContext(
                UUID.fromString("00000000-0000-4000-8000-000000000002"),
                HoldemRound.Street.PREFLOP,
                List.of(new Card(Card.Rank.ACE, Card.Suit.SPADES), new Card(Card.Rank.KING, Card.Suit.SPADES)),
                List.of(),
                BigInteger.valueOf(400),
                BigInteger.TEN,
                BigInteger.valueOf(60),
                BigInteger.valueOf(20),
                BigInteger.valueOf(40),
                8,
                Set.of(HoldemRound.Action.FOLD, HoldemRound.Action.CALL, HoldemRound.Action.RAISE, HoldemRound.Action.ALL_IN)
        );
        for (AiProfile profile : AiProfile.values()) {
            PokerAgent agent = new ProfilePokerAgent(profile, ProfilePokerAgent.DEFAULT_BUDGET_NANOS, () -> 0L);
            int expectedDraws = profile == AiProfile.ADVANCED ? 40 * (5 * 2 + 5) + 2 : 2;
            assertDecisionDraws(agent, ctx, expectedDraws);
        }
    }

    @Test
    void advancedAgentAppliesElapsedGuardAcrossNanoTimeWrap() {
        long start = Long.MAX_VALUE - 20_000;
        long budget = 100_000;
        UUID player = UUID.fromString("00000000-0000-4000-8000-000000000002");
        HoldemRound round = new HoldemRound(HoldemRound.Rules.defaults(),
                List.of(new HoldemRound.Seat(player, BigInteger.valueOf(200)),
                        new HoldemRound.Seat(new UUID(0L, 1L), BigInteger.valueOf(200))),
                0, new Random(11)::nextInt);
        PokerAgent.PublicContext ctx = PokerAgent.PublicContext.fromView(round.view(player), player);

        // A pre-wrap sample can still be within budget while the deadline is on the other side of the wrap.
        assertDecisionDraws(advancedWithClock(start, start + 10_000, budget), ctx, 40 * 7 + 2);
        // The elapsed guard is first polled before the eighth rollout.
        assertDecisionDraws(advancedWithClock(start, start + budget, budget), ctx, 7 * 7 + 2);
    }

    private static PokerAgent advancedWithClock(long start, long sample, long budget) {
        AtomicBoolean first = new AtomicBoolean(true);
        return new ProfilePokerAgent(AiProfile.ADVANCED, budget, () -> first.getAndSet(false) ? start : sample);
    }

    private static void assertDecisionDraws(PokerAgent agent, PokerAgent.PublicContext ctx, int expectedDraws) {
        AtomicInteger draws = new AtomicInteger();
        Random rng = new Random(777L);
        PokerAgent.Decision decision = agent.decide(ctx, bound -> {
            draws.incrementAndGet();
            return rng.nextInt(bound);
        });
        assertEquals(expectedDraws, draws.get());
        assertTrue(ctx.legalActions().contains(decision.action()));
        if (decision.action() == HoldemRound.Action.RAISE) {
            assertTrue(decision.raiseTo().compareTo(ctx.minimumRaiseTo()) >= 0);
            assertTrue(decision.raiseTo().compareTo(ctx.streetCommitted().add(ctx.stack())) <= 0);
        }
    }

    @Test
    void handlesExtremeShortStackAndHugeBigIntegerPots() {
        PokerAgent agent = new ProfilePokerAgent(AiProfile.BALANCED);
        UUID aiId = UUID.randomUUID();
        BigInteger huge = BigInteger.valueOf(10_000_000L);
        PokerAgent.PublicContext shortStack = new PokerAgent.PublicContext(
                aiId,
                HoldemRound.Street.RIVER,
                List.of(new Card(Card.Rank.ACE, Card.Suit.CLUBS), new Card(Card.Rank.ACE, Card.Suit.DIAMONDS)),
                List.of(
                        new Card(Card.Rank.KING, Card.Suit.HEARTS),
                        new Card(Card.Rank.NINE, Card.Suit.SPADES),
                        new Card(Card.Rank.FIVE, Card.Suit.CLUBS),
                        new Card(Card.Rank.THREE, Card.Suit.DIAMONDS),
                        new Card(Card.Rank.TWO, Card.Suit.HEARTS)
                ),
                BigInteger.ONE,
                huge,
                huge.multiply(BigInteger.TWO),
                huge,
                huge.multiply(BigInteger.TWO),
                1,
                Set.of(HoldemRound.Action.FOLD, HoldemRound.Action.ALL_IN)
        );
        PokerAgent.Decision decision = agent.decide(shortStack, new Random(42)::nextInt);
        assertEquals(HoldemRound.Action.ALL_IN, decision.action());
    }

    @Test
    void safeRatioAndMultiwayEquityHandleExtremePotsAndMultipleOpponents() {
        BigInteger gigantic = BigInteger.TEN.pow(500);
        double ratio = ProfilePokerAgent.safeRatio(gigantic, gigantic.multiply(BigInteger.valueOf(4)));
        assertTrue(Double.isFinite(ratio) && Math.abs(ratio - 0.25) < 1e-6,
                "safeRatio must remain accurate beyond Double.MAX_VALUE: " + ratio);
        assertEquals(0.0, ProfilePokerAgent.safeRatio(BigInteger.ZERO, gigantic));
        assertEquals(1.0, ProfilePokerAgent.safeRatio(gigantic.multiply(BigInteger.TWO), gigantic));

        List<Card> pocketAces = List.of(new Card(Card.Rank.ACE, Card.Suit.SPADES), new Card(Card.Rank.ACE, Card.Suit.HEARTS));
        double headsUpEq = ProfilePokerAgent.estimateMonteCarloEquity(
                pocketAces, List.of(), 1, 200, new Random(123)::nextInt);
        double fiveWayEq = ProfilePokerAgent.estimateMonteCarloEquity(
                pocketAces, List.of(), 5, 200, new Random(123)::nextInt);
        assertTrue(headsUpEq > fiveWayEq, "AA equity vs 1 opponent (" + headsUpEq + ") must exceed 5-way (" + fiveWayEq + ")");
        assertTrue(fiveWayEq > 0.30 && headsUpEq > 0.70);
    }

    private static List<HoldemRound.Action> simulateHands(PokerAgent agent, UUID p1, UUID p2,
                                                          BigInteger buyIn, int hands, long seed) {
        Random random = new Random(seed);
        RngService rng = random::nextInt;
        List<HoldemRound.Action> log = new java.util.ArrayList<>();
        for (int h = 0; h < hands; h++) {
            HoldemRound round = new HoldemRound(
                    HoldemRound.Rules.defaults(),
                    List.of(new HoldemRound.Seat(p1, buyIn), new HoldemRound.Seat(p2, buyIn)),
                    h % 2,
                    rng
            );
            int guard = 0;
            while (!round.finished()) {
                assertTrue(++guard < 200, "Hand must terminate");
                UUID turn = round.currentPlayer();
                PokerAgent.PublicContext ctx = PokerAgent.PublicContext.fromView(round.view(turn), turn);
                PokerAgent.Decision d = agent.decide(ctx, rng);
                assertTrue(ctx.legalActions().contains(d.action()));
                log.add(d.action());
                round.act(turn, d.action(), d.raiseTo());
            }
            BigInteger sum = round.payouts().values().stream().reduce(BigInteger.ZERO, BigInteger::add);
            assertEquals(buyIn.multiply(BigInteger.TWO), sum, "Chips must be conserved");
        }
        return log;
    }

    private static int countAggressiveDecisions(PokerAgent agent, UUID p1, UUID p2, int hands, long seed) {
        Random random = new Random(seed);
        RngService rng = random::nextInt;
        int aggressive = 0;
        for (int h = 0; h < hands; h++) {
            HoldemRound round = new HoldemRound(
                    HoldemRound.Rules.defaults(),
                    List.of(new HoldemRound.Seat(p1, BigInteger.valueOf(200)),
                            new HoldemRound.Seat(p2, BigInteger.valueOf(200))),
                    h % 2,
                    rng
            );
            int guard = 0;
            while (!round.finished() && ++guard < 120) {
                UUID turn = round.currentPlayer();
                PokerAgent.PublicContext ctx = PokerAgent.PublicContext.fromView(round.view(turn), turn);
                PokerAgent.Decision d = agent.decide(ctx, rng);
                if (d.action() == HoldemRound.Action.RAISE || d.action() == HoldemRound.Action.ALL_IN) {
                    aggressive++;
                }
                round.act(turn, d.action(), d.raiseTo());
            }
        }
        return aggressive;
    }
}
