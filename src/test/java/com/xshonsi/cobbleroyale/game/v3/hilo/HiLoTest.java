package com.xshonsi.cobbleroyale.game.v3.hilo;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.Deck;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.xshonsi.cobbleroyale.game.cards.Card.Rank.*;
import static com.xshonsi.cobbleroyale.game.cards.Card.Suit.*;
import static com.xshonsi.cobbleroyale.game.cards.ScriptedDeck.draws;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class HiLoTest {
    @Test
    void enumeratesEveryOrderedPairWithoutReplacementForBothGuesses() {
        List<Card> cards = orderedDeck();
        for (HiLoRound.DirectionGuess guess : HiLoRound.DirectionGuess.values()) {
            var counts = new EnumMap<HiLoRound.StepOutcome, Integer>(HiLoRound.StepOutcome.class);
            for (Card reference : cards) {
                for (Card next : cards) {
                    if (reference.equals(next)) {
                        continue;
                    }
                    Card spare = cards.stream().filter(card -> !card.equals(reference) && !card.equals(next))
                            .findFirst().orElseThrow();
                    HiLoRound round = new HiLoRound(List.of(reference, next, spare));
                    counts.merge(round.guess(guess), 1, Integer::sum);
                }
            }
            assertEquals(Map.of(HiLoRound.StepOutcome.CORRECT, 1_248, HiLoRound.StepOutcome.TIE, 156,
                    HiLoRound.StepOutcome.MISS, 1_248), counts);
        }
    }

    @Test
    void aFullSuccessfulDeckCapsPointsAndGrossAtExhaustion() {
        List<Card> cards = orderedDeck();
        HiLoRound round = new HiLoRound(cards);
        for (int index = 1; index < cards.size(); index++) {
            HiLoRound.DirectionGuess guess = cards.get(index).rank().highValue() > round.currentCard().rank().highValue()
                    ? HiLoRound.DirectionGuess.HIGHER : HiLoRound.DirectionGuess.LOWER;
            round.guess(guess);
        }
        assertTrue(round.finished());
        assertEquals(HiLoRound.StepOutcome.DECK_EXHAUSTED, round.lastOutcome());
        assertEquals(51, round.streak());
        assertEquals(200, round.currentPoints());
        assertEquals(97_000, round.grossPermille());
    }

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
        assertEquals(11_640, round.grossPermille());
        assertFalse(round.finished());

        assertEquals(HiLoRound.StepOutcome.TIE, round.guess(HiLoRound.DirectionGuess.LOWER));
        assertEquals(10, round.currentPoints());
        assertEquals(1, round.streak());
        assertEquals(11_640, round.grossPermille());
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
    void handlerRevealsOnlyPlayedCardsAndFinalizesOnVoluntaryFinish() {
        UUID player = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(draws("KS", "AH", "AC", "2D"));
        ctx.seat(player, "Alice");
        HiLoHandler handler = new HiLoHandler();

        assertTrue(handler.onAction(ctx, player, "start_round", ""));
        assertEquals(MinigamePhase.PLAYING, handler.phase());

        MinigameProjection proj = handler.project(ctx, player);
        assertEquals(List.of("KS"), proj.publicCards());
        assertEquals(List.of("KS"), ctx.lastVisualState().publicCards());
        assertTrue(proj.privateCards().isEmpty());
        assertEquals("51", proj.publicFields().get("remaining_cards"));
        assertFalse(proj.publicFields().containsKey("next_card"));
        assertTrue(handler.project(ctx, intruder).controls().isEmpty());

        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, intruder, "guess", "higher"));
        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, player, "guess", "equal"));
        assertTrue(handler.onAction(ctx, player, "guess", "higher"));
        assertEquals(List.of("AH"), handler.project(ctx, intruder).publicCards());
        assertTrue(handler.onAction(ctx, player, "guess", "lower"));

        MinigameProjection tied = handler.project(ctx, intruder);
        assertEquals("tie", tied.publicFields().get("last_outcome"));
        assertEquals("AH", tied.publicFields().get("previous_card"));
        assertEquals(List.of("AC"), tied.publicCards());
        assertEquals(List.of("AC"), ctx.lastVisualState().publicCards());
        assertTrue(handler.onAction(ctx, player, "finish_round", ""));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(10, ctx.sessionPoints(player));
        assertEquals(List.of("AC"), ctx.lastVisualState().publicCards());

        ctx.advanceTicks(99);
        assertFalse(handler.onTick(ctx));
        ctx.advanceTicks(1);
        assertTrue(handler.onTick(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
        assertTrue(handler.project(ctx, player).publicCards().isEmpty());

        ctx.setRng(draws("2C", "7H"));
        assertTrue(handler.onAction(ctx, player, "start_round", ""));
        assertTrue(handler.onPlayerLeave(ctx, player));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
        assertEquals(10, ctx.sessionPoints(player));
    }

    private static List<Card> orderedDeck() {
        Deck deck = Deck.shuffled(1, bound -> bound - 1);
        List<Card> cards = new ArrayList<>();
        while (!deck.isEmpty()) {
            cards.add(deck.draw());
        }
        return cards;
    }
}
