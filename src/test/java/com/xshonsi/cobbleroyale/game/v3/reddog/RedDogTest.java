package com.xshonsi.cobbleroyale.game.v3.reddog;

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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class RedDogTest {
    @Test
    void enumeratesEveryThreeCardDealAndSpreadPayoutTier() {
        Deck deck = Deck.shuffled(1, bound -> bound - 1);
        List<Card> cards = new ArrayList<>();
        while (!deck.isEmpty()) {
            cards.add(deck.draw());
        }
        var counts = new EnumMap<RedDogRound.Outcome, Integer>(RedDogRound.Outcome.class);
        int[] winsBySpread = new int[12];
        int[] pointsBySpread = {0, 40, 30, 20, 10, 10, 10, 10, 10, 10, 10, 10};
        for (Card first : cards) {
            for (Card second : cards) {
                if (first.equals(second)) {
                    continue;
                }
                for (Card third : cards) {
                    if (third.equals(first) || third.equals(second)) {
                        continue;
                    }
                    RedDogRound round = new RedDogRound(List.of(first, second, third));
                    RedDogRound.Outcome outcome = round.finished() ? round.outcome() : round.drawThird();
                    counts.merge(outcome, 1, Integer::sum);
                    switch (outcome) {
                        case IN_SPREAD -> {
                            winsBySpread[round.spread()]++;
                            assertEquals(pointsBySpread[round.spread()], round.roundPoints());
                        }
                        case PAIR_TRIPLE -> assertEquals(50, round.roundPoints());
                        default -> assertEquals(0, round.roundPoints());
                    }
                }
            }
        }
        assertEquals(Map.of(
                RedDogRound.Outcome.CONSECUTIVE_PUSH, 19_200,
                RedDogRound.Outcome.PAIR_TRIPLE, 312,
                RedDogRound.Outcome.PAIR_PUSH, 7_488,
                RedDogRound.Outcome.IN_SPREAD, 36_608,
                RedDogRound.Outcome.OUT_OF_SPREAD, 68_992), counts);
        for (int spread = 1; spread <= 11; spread++) {
            // (12 - spread) rank pairs, 2 orders, 16 suit pairs and 4 cards per interior rank.
            assertEquals(128 * spread * (12 - spread), winsBySpread[spread]);
        }
    }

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
    void pairRejectsPassAndKeepsItsThirdCardHiddenUntilDraw() {
        UUID player = UUID.randomUUID();
        UUID spectator = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(draws("AC", "AH", "AS"));
        ctx.seat(player, "Alice");
        RedDogHandler handler = new RedDogHandler();
        handler.onAction(ctx, player, "start_round", "");

        assertEquals(MinigamePhase.PLAYING, handler.phase());
        MinigameProjection playing = handler.project(ctx, player);
        assertFalse(playing.controls().stream().anyMatch(control -> control.actionId().equals("pass")));
        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, player, "pass", ""));
        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, spectator, "draw_third", ""));
        assertEquals(playing, handler.project(ctx, player));
        assertEquals(List.of("AC", "AH"), handler.project(ctx, spectator).publicCards());
        assertEquals(List.of("AC", "AH"), ctx.lastVisualState().publicCards());

        handler.onAction(ctx, player, "draw_third", "");
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(List.of("AC", "AH", "AS"), ctx.lastVisualState().publicCards());
        assertEquals(List.of("AC", "AH", "AS"), handler.project(ctx, spectator).publicCards());
        assertEquals(50, ctx.sessionPoints(player));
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
    void spreadShowsTheThirdCardOnlyAfterDrawAndClearsTheResultOnTime() {
        UUID player = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(draws("9S", "7C", "8H"));
        ctx.seat(player, "Alice");
        RedDogHandler handler = new RedDogHandler();

        assertTrue(handler.onAction(ctx, player, "start_round", ""));
        assertEquals(MinigamePhase.PLAYING, handler.phase());
        MinigameProjection playing = handler.project(ctx, player);
        assertEquals(List.of("7C", "9S"), playing.publicCards());
        assertFalse(playing.publicFields().containsKey("third_card"));
        assertEquals(0, ctx.lastVisualState().ints().get("has_third"));
        assertTrue(playing.controls().stream().anyMatch(control -> control.actionId().equals("pass")));

        assertTrue(handler.onAction(ctx, player, "draw_third", ""));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(List.of("7C", "9S", "8H"), handler.project(ctx, player).publicCards());
        assertEquals("8H", handler.project(ctx, player).publicFields().get("third_card"));
        assertEquals(1, ctx.lastVisualState().ints().get("has_third"));
        ctx.advanceTicks(99);
        assertFalse(handler.onTick(ctx));
        ctx.advanceTicks(1);
        assertTrue(handler.onTick(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
        assertTrue(handler.project(ctx, player).publicCards().isEmpty());
        assertTrue(ctx.lastVisualState().publicCards().isEmpty());
    }
}
