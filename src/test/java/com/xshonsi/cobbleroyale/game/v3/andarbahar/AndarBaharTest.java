package com.xshonsi.cobbleroyale.game.v3.andarbahar;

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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class AndarBaharTest {
    @Test
    void immediateAndLateMatchesFollowSuitStartingSideRule() {
        // Black joker -> starts on ANDAR; immediate match on card 1
        AndarBaharRound immediateBlack = new AndarBaharRound(List.of(
                new Card(KING, SPADES),
                new Card(KING, HEARTS),
                new Card(TWO, CLUBS)
        ));
        assertEquals(AndarBaharRound.Side.ANDAR, immediateBlack.startingSide());
        AndarBaharRound.DealtStep step1 = immediateBlack.revealNext();
        assertTrue(step1.matched());
        assertEquals(AndarBaharRound.Side.ANDAR, immediateBlack.matchedSide());
        assertTrue(immediateBlack.finished());
        assertEquals(1, immediateBlack.revealedSteps().size());
        assertEquals(15, immediateBlack.pointsFor(AndarBaharRound.Side.ANDAR));
        assertEquals(0, immediateBlack.pointsFor(AndarBaharRound.Side.BAHAR));

        // Red joker -> starts on BAHAR; late match on card 4 (BAHAR, ANDAR, BAHAR, ANDAR)
        AndarBaharRound lateRed = new AndarBaharRound(List.of(
                new Card(SEVEN, HEARTS),
                new Card(TWO, CLUBS),     // BAHAR
                new Card(THREE, DIAMONDS),// ANDAR
                new Card(FOUR, SPADES),   // BAHAR
                new Card(SEVEN, CLUBS)    // ANDAR -> match!
        ));
        assertEquals(AndarBaharRound.Side.BAHAR, lateRed.startingSide());
        assertFalse(lateRed.revealNext().matched());
        assertEquals(1, lateRed.revealedSteps().size());
        lateRed.revealAll();
        assertTrue(lateRed.finished());
        assertEquals(AndarBaharRound.Side.ANDAR, lateRed.matchedSide());
        assertEquals(4, lateRed.revealedSteps().size());
        assertEquals(2, lateRed.andarCount());
        assertEquals(2, lateRed.baharCount());
    }

    @Test
    void deckExhaustionEndsCleanlyWithZeroPoints() {
        AndarBaharRound exhausted = new AndarBaharRound(List.of(
                new Card(ACE, CLUBS),
                new Card(TWO, HEARTS),
                new Card(THREE, SPADES)
        ));
        exhausted.revealAll();
        assertTrue(exhausted.finished());
        assertTrue(exhausted.deckExhausted());
        assertNull(exhausted.matchedSide());
        assertEquals(0, exhausted.pointsFor(AndarBaharRound.Side.ANDAR));
        assertEquals(0, exhausted.pointsFor(AndarBaharRound.Side.BAHAR));
    }

    @Test
    void handlerRevealsProgressivelyAndRejectsInvalidSide() {
        UUID p = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(3, 7, 11, 13, 17));
        ctx.seat(p, "Alice");
        AndarBaharHandler handler = new AndarBaharHandler();

        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, p, "select_side", "middle"));

        assertTrue(handler.onAction(ctx, p, "select_side", "andar"));
        int guard = 0;
        while (MinigamePhase.PLAYING.equals(handler.phase()) && guard < 100) {
            MinigameProjection proj = handler.project(ctx, p);
            int dealt = Integer.parseInt(proj.publicFields().get("dealt_count"));
            // Snapshot publicCards contains joker + at most dealt cards (capped at 24), never unrevealed cards
            assertTrue(proj.publicCards().size() <= Math.min(24, 1 + dealt));
            ctx.advanceTicks(4);
            handler.onTick(ctx);
            guard++;
        }
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertTrue(handler.cancel(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
    }
}
