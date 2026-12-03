package com.xshonsi.cobbleroyale.game.v3.reddog;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static com.xshonsi.cobbleroyale.game.cards.Card.Rank.*;
import static com.xshonsi.cobbleroyale.game.cards.Card.Suit.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class RedDogTest {
    @Test
    void consecutiveRanksIncludingKingAcePushImmediately() {
        RedDogRound ka = new RedDogRound(List.of(
                new Card(ACE, SPADES), new Card(KING, HEARTS), new Card(FIVE, CLUBS)
        ));
        assertTrue(ka.finished());
        assertEquals(RedDogRound.Outcome.CONSECUTIVE_PUSH, ka.outcome());
        assertEquals(0, ka.roundPoints());
        assertEquals(KING, ka.lowCard().rank());
        assertEquals(ACE, ka.highCard().rank());
        assertNull(ka.thirdCard());
    }

    @Test
    void equalRanksResolvePairTripleOrPairPush() {
        RedDogRound triple = new RedDogRound(List.of(
                new Card(ACE, SPADES), new Card(ACE, HEARTS), new Card(ACE, CLUBS)
        ));
        assertFalse(triple.finished());
        assertTrue(triple.isPair());
        assertEquals(RedDogRound.Outcome.PAIR_TRIPLE, triple.drawThird());
        assertEquals(50, triple.roundPoints());

        RedDogRound push = new RedDogRound(List.of(
                new Card(SEVEN, SPADES), new Card(SEVEN, HEARTS), new Card(EIGHT, CLUBS)
        ));
        assertEquals(RedDogRound.Outcome.PAIR_PUSH, push.drawThird());
        assertEquals(0, push.roundPoints());
    }

    @Test
    void positiveSpreadsScoreTieredPointsAndRejectBoundaryEquality() {
        // Spread 1 (7-9, only 8 wins -> +40)
        RedDogRound spread1 = new RedDogRound(List.of(
                new Card(NINE, SPADES), new Card(SEVEN, CLUBS), new Card(EIGHT, HEARTS)
        ));
        assertEquals(1, spread1.spread());
        assertEquals(RedDogRound.Outcome.IN_SPREAD, spread1.drawThird());
        assertEquals(40, spread1.roundPoints());

        // Spread 2 (4-7 -> +30), spread 3 (4-8 -> +20), spread 11 (2-A -> +10)
        assertEquals(30, RedDogRound.pointsForSpread(2));
        assertEquals(20, RedDogRound.pointsForSpread(3));
        assertEquals(10, RedDogRound.pointsForSpread(11));

        // Boundary equality is a miss (strictly between required)
        RedDogRound boundaryMiss = new RedDogRound(List.of(
                new Card(TWO, SPADES), new Card(ACE, HEARTS), new Card(ACE, CLUBS)
        ));
        assertEquals(11, boundaryMiss.spread());
        assertEquals(RedDogRound.Outcome.OUT_OF_SPREAD, boundaryMiss.drawThird());
        assertEquals(0, boundaryMiss.roundPoints());

        // Pass ends cleanly with 0
        RedDogRound passRound = new RedDogRound(List.of(
                new Card(FIVE, SPADES), new Card(TEN, HEARTS), new Card(SEVEN, CLUBS)
        ));
        assertEquals(RedDogRound.Outcome.PASSED, passRound.pass());
        assertEquals(0, passRound.roundPoints());
        assertNull(passRound.thirdCard());
    }

    @Test
    void handlerHidesThirdCardUntilAction() {
        UUID player = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(0, 10, 20, 30));
        ctx.seat(player, "Alice");
        RedDogHandler handler = new RedDogHandler();

        assertTrue(handler.onAction(ctx, player, "start_round", ""));
        if (MinigamePhase.PLAYING.equals(handler.phase())) {
            MinigameProjection playingProj = handler.project(ctx, player);
            assertEquals(2, playingProj.publicCards().size());
            assertFalse(playingProj.publicFields().containsKey("third_card"));
            assertTrue(handler.onAction(ctx, player, "draw_third", ""));
            assertEquals(MinigamePhase.SHOWING, handler.phase());
            assertEquals(3, handler.project(ctx, player).publicCards().size());
        } else {
            assertEquals(MinigamePhase.SHOWING, handler.phase());
        }
    }
}
