package com.xshonsi.cobbleroyale.ai;

import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.game.v3.omaha.BoundedOmahaAgent;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaRound;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class PokerAgentIsolationTest {
    private static final UUID AGENT = new UUID(0L, 1L);
    private static final UUID OPPONENT = new UUID(0L, 2L);

    @Test
    void holdemDecisionIsIndependentOfOpponentCardsAndUnrevealedBoard() {
        BigInteger buyIn = BigInteger.valueOf(200);
        List<HoldemRound.Seat> seats = List.of(new HoldemRound.Seat(AGENT, buyIn),
                new HoldemRound.Seat(OPPONENT, buyIn));
        HoldemRound first = new HoldemRound(HoldemRound.Rules.defaults(), seats, 0, bound -> bound - 1);
        // Swap an opponent card and a future flop card.
        HoldemRound altered = new HoldemRound(HoldemRound.Rules.defaults(), seats, 0,
                bound -> bound == 52 ? 0 : bound == 47 ? 1 : bound - 1);

        assertNotEquals(first.view(OPPONENT).seats().get(1).cards(), altered.view(OPPONENT).seats().get(1).cards());
        assertTrue(first.view(AGENT).seats().get(1).cards().isEmpty());
        PokerAgent.PublicContext context = PokerAgent.PublicContext.fromView(first.view(AGENT), AGENT);
        PokerAgent.PublicContext alteredContext = PokerAgent.PublicContext.fromView(altered.view(AGENT), AGENT);
        assertEquals(2, context.privateCards().size());
        assertEquals(context, alteredContext);

        for (AiProfile profile : AiProfile.values()) {
            PokerAgent agent = new ProfilePokerAgent(profile, ProfilePokerAgent.DEFAULT_BUDGET_NANOS, () -> 0L);
            assertEquals(agent.decide(context, new Random(17)::nextInt),
                    agent.decide(alteredContext, new Random(17)::nextInt), profile.name());
        }
        for (HoldemRound round : List.of(first, altered)) {
            round.act(AGENT, HoldemRound.Action.CALL, null);
            round.act(OPPONENT, HoldemRound.Action.CHECK, null);
            assertEquals(HoldemRound.Street.FLOP, round.view(AGENT).street());
        }
        assertNotEquals(first.view(AGENT).board(), altered.view(AGENT).board());
    }

    @Test
    void omahaUsesOnlyOwnCardsAndRevealedBoardWithFixedRolloutBudget() {
        List<UUID> players = List.of(OPPONENT, AGENT);
        OmahaRound first = new OmahaRound(players, 0, bound -> bound - 1);
        // With Omaha's draw order these swaps change an opponent card and the turn card.
        OmahaRound altered = new OmahaRound(players, 0, bound -> bound == 52 ? 0 : bound == 41 ? 11 : bound - 1);
        BoundedOmahaAgent agent = new BoundedOmahaAgent();
        assertNotEquals(first.view(OPPONENT).seats().getFirst().visibleCards(),
                altered.view(OPPONENT).seats().getFirst().visibleCards());

        for (OmahaRound round : List.of(first, altered)) {
            round.act(OPPONENT, OmahaRound.Action.CALL, null);
            assertEquals(AGENT, round.currentPlayer());
            BoundedOmahaAgent.PublicContext preflop = BoundedOmahaAgent.PublicContext.fromView(round.view(AGENT), AGENT);
            BoundedOmahaAgent.Decision decision = agent.decide(preflop, bound -> {
                throw new AssertionError("Preflop Omaha must use its deterministic heuristic");
            });
            assertTrue(preflop.legalActions().contains(decision.action()));
            round.act(AGENT, OmahaRound.Action.CHECK, null);
            assertEquals(OmahaRound.Street.FLOP, round.street());
        }

        assertEquals(AGENT, first.currentPlayer());
        assertEquals(AGENT, altered.currentPlayer());
        assertTrue(first.view(AGENT).seats().getFirst().visibleCards().isEmpty());
        BoundedOmahaAgent.PublicContext context = BoundedOmahaAgent.PublicContext.fromView(first.view(AGENT), AGENT);
        BoundedOmahaAgent.PublicContext alteredContext = BoundedOmahaAgent.PublicContext.fromView(altered.view(AGENT), AGENT);
        assertEquals(4, context.ownHoleCards().size());
        assertEquals(3, context.board().size());
        assertEquals(context, alteredContext);

        AtomicInteger draws = new AtomicInteger();
        Random rng = new Random(33);
        BoundedOmahaAgent.Decision decision = agent.decide(context, bound -> {
            draws.incrementAndGet();
            return rng.nextInt(bound);
        });
        assertEquals(24 * (2 + 4), draws.get());
        assertEquals(decision, agent.decide(alteredContext, new Random(33)::nextInt));
        assertTrue(context.legalActions().contains(decision.action()));
        first.act(AGENT, decision.action(), decision.raiseTo());

        // Complete the same street in both rounds so the different first unseen board card is revealed.
        finishOmahaFlop(first);
        finishOmahaFlop(altered);
        assertEquals(OmahaRound.Street.TURN, first.street());
        assertEquals(OmahaRound.Street.TURN, altered.street());
        assertNotEquals(first.view(AGENT).board(), altered.view(AGENT).board());
    }

    private static void finishOmahaFlop(OmahaRound round) {
        for (int action = 0; action < 2 && round.street() == OmahaRound.Street.FLOP; action++) {
            UUID turn = round.currentPlayer();
            round.act(turn, round.legalActions(turn).contains(OmahaRound.Action.CHECK)
                    ? OmahaRound.Action.CHECK : OmahaRound.Action.CALL, null);
        }
    }
}
