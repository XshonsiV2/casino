package com.xshonsi.cobbleroyale.game.v3.omaha;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.Deck;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static com.xshonsi.cobbleroyale.game.cards.Card.Rank.*;
import static com.xshonsi.cobbleroyale.game.cards.Card.Suit.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class OmahaTest {
    @Test
    void evaluatorStrictlyEnforcesTwoHoleAndThreeBoardOmahaTraps() {
        // Trap 1: 4 spades on board + Ace of spades (ONLY 1 spade) in hole -> NOT a flush in Omaha!
        List<Card> boardFourSpades = List.of(
                new Card(KING, SPADES), new Card(QUEEN, SPADES), new Card(NINE, SPADES),
                new Card(FOUR, SPADES), new Card(TWO, CLUBS)
        );
        List<Card> singleSpadeHole = List.of(
                new Card(ACE, SPADES), new Card(JACK, HEARTS), new Card(EIGHT, DIAMONDS), new Card(FIVE, CLUBS)
        );
        PokerHandRank rank1 = OmahaHandEvaluator.bestRank(singleSpadeHole, boardFourSpades);
        assertEquals(PokerHandRank.Category.HIGH_CARD, rank1.category(),
                "1 spade in hole + 4 spades on board MUST NOT make a flush in Omaha");

        // Now with 2 spades in hole + 3 spades on board -> genuine FLUSH!
        List<Card> twoSpadeHole = List.of(
                new Card(ACE, SPADES), new Card(THREE, SPADES), new Card(EIGHT, DIAMONDS), new Card(FIVE, CLUBS)
        );
        PokerHandRank rank2 = OmahaHandEvaluator.bestRank(twoSpadeHole, boardFourSpades);
        assertEquals(PokerHandRank.Category.FLUSH, rank2.category());

        // Trap 2: 3 Aces in hole + 1 Ace on board -> CANNOT make Four of a Kind (only 2 Aces from hole allowed!)
        List<Card> boardOneAce = List.of(
                new Card(ACE, CLUBS), new Card(KING, DIAMONDS), new Card(SEVEN, HEARTS),
                new Card(FOUR, SPADES), new Card(TWO, CLUBS)
        );
        List<Card> threeAcesHole = List.of(
                new Card(ACE, SPADES), new Card(ACE, HEARTS), new Card(ACE, DIAMONDS), new Card(NINE, CLUBS)
        );
        PokerHandRank rank3 = OmahaHandEvaluator.bestRank(threeAcesHole, boardOneAce);
        assertEquals(PokerHandRank.Category.THREE_OF_A_KIND, rank3.category(),
                "3 Aces in hole + 1 Ace on board is THREE_OF_A_KIND in Omaha, NOT FOUR_OF_A_KIND");

        // Trap 3: 4-to-a-straight on board + 1 card in hole cannot make a straight unless 2 hole + 3 board connect
        List<Card> boardFourStraight = List.of(
                new Card(FIVE, CLUBS), new Card(SIX, DIAMONDS), new Card(SEVEN, HEARTS),
                new Card(EIGHT, SPADES), new Card(KING, CLUBS)
        );
        List<Card> oneConnectorHole = List.of(
                new Card(NINE, CLUBS), new Card(TWO, DIAMONDS), new Card(TWO, HEARTS), new Card(THREE, SPADES)
        );
        PokerHandRank rank4 = OmahaHandEvaluator.bestRank(oneConnectorHole, boardFourStraight);
        assertNotEquals(PokerHandRank.Category.STRAIGHT, rank4.category());

        // Invalid counts & duplicates rejected
        assertThrows(IllegalArgumentException.class, () ->
                OmahaHandEvaluator.bestScore(singleSpadeHole.subList(0, 2), boardFourSpades));
        assertThrows(IllegalArgumentException.class, () ->
                OmahaHandEvaluator.bestScore(List.of(
                        new Card(KING, SPADES), new Card(TWO, HEARTS), new Card(THREE, HEARTS), new Card(FOUR, HEARTS)
                ), boardFourSpades));
    }

    @Test
    void evaluatorMatchesIndependentSubsetEnumerationOnEachStreet() {
        Random rng = new Random(43913L);
        for (int deal = 0; deal < 24; deal++) {
            Deck deck = Deck.shuffled(1, rng::nextInt);
            List<Card> cards = new ArrayList<>();
            for (int i = 0; i < 9; i++) {
                cards.add(deck.draw());
            }
            for (int count = 7; count <= 9; count++) {
                List<Card> expected = referenceHand(cards.subList(0, count));
                List<Card> hole = cards.subList(0, 4);
                List<Card> board = cards.subList(4, count);
                assertEquals(PokerHandRank.bestOf(expected), OmahaHandEvaluator.bestRank(hole, board));
                assertEquals(PokerHandRank.bestScoreOf(expected), OmahaHandEvaluator.bestScore(hole, board));
            }
        }
    }

    private static List<Card> referenceHand(List<Card> cards) {
        List<Card> best = List.of();
        PokerHandRank bestRank = null;
        for (int mask = 0; mask < (1 << cards.size()); mask++) {
            if (Integer.bitCount(mask) != 5 || Integer.bitCount(mask & 0b1111) != 2) {
                continue;
            }
            List<Card> subset = new ArrayList<>(5);
            for (int i = 0; i < cards.size(); i++) {
                if ((mask & (1 << i)) != 0) {
                    subset.add(cards.get(i));
                }
            }
            PokerHandRank rank = PokerHandRank.bestOf(subset);
            if (bestRank == null || rank.compareTo(bestRank) > 0) {
                best = subset;
                bestRank = rank;
            }
        }
        return best;
    }

    @Test
    void cannotBypassPotLimitBySubmittingAllIn() {
        UUID dealer = new UUID(0, 1);
        UUID smallBlind = new UUID(0, 2);
        UUID bigBlind = new UUID(0, 3);
        OmahaRound round = new OmahaRound(List.of(dealer, smallBlind, bigBlind), 0, bound -> bound - 1);

        assertEquals(dealer, round.currentPlayer());
        assertEquals(30, round.pot());
        assertEquals(20, round.amountToCall(dealer));
        assertEquals(70, round.maxRaiseTo(dealer));
        assertFalse(round.legalActions(dealer).contains(OmahaRound.Action.ALL_IN));
        assertThrows(IllegalArgumentException.class, () -> round.act(dealer, OmahaRound.Action.ALL_IN, null));
        assertThrows(IllegalArgumentException.class, () -> round.act(dealer, OmahaRound.Action.RAISE, 71));
        assertEquals(dealer, round.currentPlayer());
        assertEquals(30, round.pot());

        round.act(dealer, OmahaRound.Action.RAISE, 70);
        assertEquals(100, round.pot());

        round.act(smallBlind, OmahaRound.Action.RAISE, 230);
        round.act(bigBlind, OmahaRound.Action.RAISE, 760);
        assertTrue(round.legalActions(dealer).contains(OmahaRound.Action.ALL_IN));
        round.act(dealer, OmahaRound.Action.ALL_IN, null);
        assertEquals(1_990, round.pot());
    }

    @Test
    void splitPotIncludesFoldedContributionAndSendsOddTokenClockwise() {
        UUID p1 = new UUID(0, 1);
        UUID p2 = new UUID(0, 2);
        UUID p3 = new UUID(0, 3);
        List<Card> board = List.of(
                new Card(ACE, SPADES), new Card(KING, SPADES), new Card(QUEEN, SPADES),
                new Card(TWO, CLUBS), new Card(THREE, DIAMONDS)
        );
        // p1 and p3 make the same ace-high straight with different suits.
        List<Card> h1 = List.of(new Card(JACK, CLUBS), new Card(TEN, DIAMONDS), new Card(FOUR, HEARTS), new Card(FIVE, CLUBS));
        List<Card> h2 = List.of(new Card(NINE, CLUBS), new Card(EIGHT, DIAMONDS), new Card(FOUR, SPADES), new Card(FIVE, DIAMONDS));
        List<Card> h3 = List.of(new Card(JACK, HEARTS), new Card(TEN, CLUBS), new Card(SIX, DIAMONDS), new Card(SEVEN, HEARTS));

        OmahaRound round = new OmahaRound(List.of(p1, p2, p3), Map.of(p1, h1, p2, h2, p3, h3), board, 0);

        // Strict privacy during hand: p1 sees only own 4 cards; p2 and p3 hidden
        OmahaRound.View v1 = round.view(p1);
        for (OmahaRound.SeatView sv : v1.seats()) {
            if (sv.player().equals(p1)) {
                assertEquals(4, sv.visibleCards().size());
            } else {
                assertTrue(sv.visibleCards().isEmpty());
            }
        }

        // Preflop: p1 acts first (UTG = dealer in 3-handed after SB=p2, BB=p3)
        round.act(p1, OmahaRound.Action.CALL, null);
        round.act(p2, OmahaRound.Action.CALL, null);
        round.act(p3, OmahaRound.Action.CHECK, null);
        round.act(p2, OmahaRound.Action.RAISE, 21);
        round.act(p3, OmahaRound.Action.RAISE, 42);
        round.act(p1, OmahaRound.Action.CALL, null);
        round.act(p2, OmahaRound.Action.FOLD, null);

        // Check down TURN and RIVER.
        while (!round.finished()) {
            round.act(round.currentPlayer(), OmahaRound.Action.CHECK, null);
        }

        // Main pot is 123 (41 each), split 61/62. Side pot is 42, split 21/21.
        assertEquals(165, round.pot());
        assertEquals(Map.of(p1, 1020, p2, 959, p3, 1021), round.finalStacks());
        assertEquals(Map.of(p1, 5, p2, 0, p3, 5), round.roundPoints());

        // The folded hand stays hidden from others through showdown.
        OmahaRound.View showdownForP1 = round.view(p1);
        for (OmahaRound.SeatView sv : showdownForP1.seats()) {
            if (sv.player().equals(p2)) {
                assertTrue(sv.visibleCards().isEmpty(), "Folded Omaha hand must NEVER be revealed");
            } else {
                assertEquals(4, sv.visibleCards().size());
            }
        }
    }

    @Test
    void showdownReturnsUnmatchedSliceToItsFoldedContributor() {
        UUID dealer = new UUID(0, 1);
        UUID smallBlind = new UUID(0, 2);
        UUID bigBlind = new UUID(0, 3);
        UUID first = new UUID(0, 4);
        List<Card> board = List.of(new Card(ACE, SPADES), new Card(KING, SPADES), new Card(QUEEN, SPADES),
                new Card(TWO, CLUBS), new Card(THREE, DIAMONDS));
        Map<UUID, List<Card>> hands = Map.of(
                dealer, List.of(new Card(JACK, CLUBS), new Card(TEN, DIAMONDS), new Card(FOUR, HEARTS), new Card(FIVE, CLUBS)),
                smallBlind, List.of(new Card(SIX, DIAMONDS), new Card(SEVEN, HEARTS), new Card(EIGHT, SPADES), new Card(NINE, HEARTS)),
                bigBlind, List.of(new Card(JACK, SPADES), new Card(TEN, SPADES), new Card(SIX, CLUBS), new Card(SEVEN, DIAMONDS)),
                first, List.of(new Card(NINE, CLUBS), new Card(EIGHT, DIAMONDS), new Card(FOUR, SPADES), new Card(FIVE, DIAMONDS)));
        Map<UUID, Integer> stacks = Map.of(dealer, 10, smallBlind, 30, bigBlind, 30, first, 10);
        OmahaRound round = new OmahaRound(List.of(dealer, smallBlind, bigBlind, first), hands, board, 0, stacks::get);

        round.act(first, OmahaRound.Action.ALL_IN, null);
        round.act(dealer, OmahaRound.Action.ALL_IN, null);
        round.act(smallBlind, OmahaRound.Action.FOLD, null);
        round.act(bigBlind, OmahaRound.Action.FOLD, null);

        assertTrue(round.finished());
        assertEquals(board, round.view(null).board());
        // The 40-token main pot goes to the dealer. Only the folded big blind funded the last 10 tokens.
        assertEquals(Map.of(dealer, 40, smallBlind, 20, bigBlind, 20, first, 0), round.finalStacks());
    }

    @Test
    void boundedLegalInfoAiAndHandlerCompleteFullVsAiHandDeterministically() {
        UUID human = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(7, 13, 29, 3, 19, 41, 5));
        ctx.seat(human, "Alice");
        OmahaHandler handler = new OmahaHandler();

        assertTrue(handler.onAction(ctx, human, "start_round", ""));
        assertEquals(MinigamePhase.PLAYING, handler.phase());

        MinigameProjection projHuman = handler.project(ctx, human);
        assertEquals(4, projHuman.privateCards().size());
        assertFalse(projHuman.controls().stream().anyMatch(c -> c.actionId().equals("all_in")));

        // Play out hand until finished (human checks/calls, AI decides via BoundedOmahaAgent on ticks)
        int steps = 0;
        while (MinigamePhase.PLAYING.equals(handler.phase()) && steps < 100) {
            MinigameProjection p = handler.project(ctx, human);
            if ("Alice".equals(p.publicFields().get("current_turn"))) {
                boolean hasCheck = p.controls().stream().anyMatch(c -> c.actionId().equals("check"));
                boolean hasCall = p.controls().stream().anyMatch(c -> c.actionId().equals("call"));
                if (hasCheck) {
                    handler.onAction(ctx, human, "check", "");
                } else if (hasCall) {
                    handler.onAction(ctx, human, "call", "");
                } else {
                    handler.onAction(ctx, human, "all_in", "");
                }
            } else {
                ctx.advanceTicks(12);
                handler.onTick(ctx);
            }
            steps++;
        }
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertTrue(steps < 100, "Hand must finish promptly within bounded turns");
    }
}
