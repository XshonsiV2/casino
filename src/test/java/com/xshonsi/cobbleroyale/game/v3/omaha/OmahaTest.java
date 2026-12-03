package com.xshonsi.cobbleroyale.game.v3.omaha;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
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
    void splitPotTieAndFoldedPrivacyEnforcedAtShowdown() {
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        List<Card> board = List.of(
                new Card(ACE, SPADES), new Card(KING, SPADES), new Card(QUEEN, SPADES),
                new Card(TWO, CLUBS), new Card(THREE, DIAMONDS)
        );
        // p1 and p2 both have identical nut royal-straight/flush? Give them identical Ace-high straight with different suits
        List<Card> h1 = List.of(new Card(JACK, CLUBS), new Card(TEN, DIAMONDS), new Card(FOUR, HEARTS), new Card(FIVE, CLUBS));
        List<Card> h2 = List.of(new Card(JACK, HEARTS), new Card(TEN, CLUBS), new Card(SIX, DIAMONDS), new Card(SEVEN, HEARTS));
        List<Card> h3 = List.of(new Card(NINE, CLUBS), new Card(EIGHT, DIAMONDS), new Card(FOUR, SPADES), new Card(FIVE, DIAMONDS));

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
        round.act(p3, OmahaRound.Action.FOLD, null); // p3 folds — its cards must stay hidden even at showdown!

        // Check down FLOP, TURN, RIVER
        while (!round.finished()) {
            round.act(round.currentPlayer(), OmahaRound.Action.CHECK, null);
        }

        // Exact split pot conservation: total stacks == 3 * 1000 = 3000
        int sumStacks = round.finalStacks().values().stream().mapToInt(Integer::intValue).sum();
        assertEquals(3_000, sumStacks);
        assertEquals(round.finalStacks().get(p1), round.finalStacks().get(p2));
        assertEquals(980, round.finalStacks().get(p3)); // posted BB 20 and folded

        // Folded seat p3's cards MUST remain hidden from p1 at showdown!
        OmahaRound.View showdownForP1 = round.view(p1);
        for (OmahaRound.SeatView sv : showdownForP1.seats()) {
            if (sv.player().equals(p3)) {
                assertTrue(sv.visibleCards().isEmpty(), "Folded Omaha hand must NEVER be revealed");
            } else {
                assertEquals(4, sv.visibleCards().size());
            }
        }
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
