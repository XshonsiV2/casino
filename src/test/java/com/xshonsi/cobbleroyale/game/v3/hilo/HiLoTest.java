package com.xshonsi.cobbleroyale.game.v3.hilo;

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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class HiLoTest {
    @Test
    void aceIsStrictlyHighTieIsNeutralPushAndDeckExhaustionLocksPoints() {
        HiLoRound round = new HiLoRound(List.of(
                new Card(KING, SPADES),
                new Card(ACE, HEARTS),    // higher than King -> +10
                new Card(ACE, CLUBS),     // tie -> push, 0 delta, continues
                new Card(TWO, DIAMONDS)   // lower than Ace -> +10, deck exhausted!
        ));
        assertEquals(3, round.remainingCards());
        assertEquals(HiLoRound.StepOutcome.CORRECT, round.guess(HiLoRound.DirectionGuess.HIGHER));
        assertEquals(10, round.currentPoints());
        assertFalse(round.finished());

        assertEquals(HiLoRound.StepOutcome.TIE, round.guess(HiLoRound.DirectionGuess.LOWER));
        assertEquals(10, round.currentPoints());
        assertFalse(round.finished());

        assertEquals(HiLoRound.StepOutcome.DECK_EXHAUSTED, round.guess(HiLoRound.DirectionGuess.LOWER));
        assertTrue(round.finished());
        assertEquals(20, round.currentPoints());
        assertEquals(0, round.remainingCards());

        assertThrows(IllegalStateException.class, () -> round.guess(HiLoRound.DirectionGuess.HIGHER));
    }

    @Test
    void missEndsRoundWithZeroPointsAndVoluntaryFinishLocksAccumulatedPoints() {
        HiLoRound missRound = new HiLoRound(List.of(
                new Card(FIVE, CLUBS),
                new Card(NINE, HEARTS),
                new Card(THREE, SPADES)
        ));
        assertEquals(HiLoRound.StepOutcome.CORRECT, missRound.guess(HiLoRound.DirectionGuess.HIGHER));
        assertEquals(10, missRound.currentPoints());
        assertEquals(HiLoRound.StepOutcome.MISS, missRound.guess(HiLoRound.DirectionGuess.HIGHER));
        assertTrue(missRound.finished());
        assertEquals(0, missRound.currentPoints());

        HiLoRound stopRound = new HiLoRound(List.of(
                new Card(FIVE, CLUBS),
                new Card(NINE, HEARTS),
                new Card(THREE, SPADES)
        ));
        assertEquals(HiLoRound.StepOutcome.CORRECT, stopRound.guess(HiLoRound.DirectionGuess.HIGHER));
        assertEquals(10, stopRound.finishVoluntarily());
        assertTrue(stopRound.finished());
    }

    @Test
    void handlerNeverLeaksFutureCardsAndValidatesActorAndOptions() {
        UUID player = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(1, 2, 3, 4));
        ctx.seat(player, "Alice");
        HiLoHandler handler = new HiLoHandler();

        assertTrue(handler.onAction(ctx, player, "start_round", ""));
        assertEquals(MinigamePhase.PLAYING, handler.phase());

        MinigameProjection proj = handler.project(ctx, player);
        assertEquals(1, proj.publicCards().size(), "Only current card may be sent, never future deck cards");
        assertTrue(proj.privateCards().isEmpty());
        assertEquals("51", proj.publicFields().get("remaining_cards"));
        assertFalse(proj.publicFields().containsKey("next_card"));

        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, intruder, "guess", "higher"));
        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, player, "guess", "equal"));

        assertTrue(handler.cancel(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
    }
}
