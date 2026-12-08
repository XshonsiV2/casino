package com.xshonsi.cobbleroyale.game.v3.andarbahar;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.xshonsi.cobbleroyale.game.cards.Card.Rank.*;
import static com.xshonsi.cobbleroyale.game.cards.Card.Suit.*;
import static com.xshonsi.cobbleroyale.game.cards.ScriptedDeck.draws;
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
    void everyPossibleFirstMatchPositionGivesTheExactConditionalSideProbabilities() {
        for (Card.Suit suit : Card.Suit.values()) {
            Card joker = new Card(ACE, suit);
            List<Card> matches = new ArrayList<>(3);
            List<Card> nonMatches = new ArrayList<>(48);
            for (Card.Suit cardSuit : Card.Suit.values()) {
                for (Card.Rank rank : Card.Rank.values()) {
                    Card card = new Card(rank, cardSuit);
                    if (rank != ACE) {
                        nonMatches.add(card);
                    } else if (!joker.equals(card)) {
                        matches.add(card);
                    }
                }
            }
            AndarBaharRound.Side start = suit == CLUBS || suit == SPADES
                    ? AndarBaharRound.Side.ANDAR : AndarBaharRound.Side.BAHAR;
            int firstWing = 0;
            int secondWing = 0;
            for (int first = 1; first <= 49; first++) {
                List<Card> deck = new ArrayList<>(52);
                deck.add(joker);
                deck.addAll(nonMatches.subList(0, first - 1));
                deck.addAll(matches);
                deck.addAll(nonMatches.subList(first - 1, nonMatches.size()));
                AndarBaharRound round = new AndarBaharRound(deck);
                assertEquals(start, round.startingSide());
                round.revealAll();
                assertEquals(first, round.revealedSteps().size());
                assertEquals(first, round.andarCount() + round.baharCount());
                assertFalse(round.deckExhausted());
                assertNull(round.revealNext());

                // The other two matching ranks can occupy any pair of later positions.
                int combinations = (51 - first) * (50 - first) / 2;
                if (round.matchedSide() == start) {
                    firstWing += combinations;
                } else {
                    secondWing += combinations;
                }
                assertEquals(first % 2 == 1 ? start : start.opposite(), round.matchedSide());
            }
            assertEquals(10_725, firstWing);
            assertEquals(10_100, secondWing);
        }
    }

    @Test
    void snapshotsRevealOneCardPerStepAndAwardFourSeatsOnce() {
        List<UUID> players = List.of(new UUID(0, 1), new UUID(0, 2), new UUID(0, 3), new UUID(0, 4));
        Map<UUID, Integer> grossAwards = new LinkedHashMap<>();
        TestSessionContext ctx = new TestSessionContext(draws("7H", "2C", "3D", "4S", "7C", "9D")) {
            @Override
            public void award(UUID player, int points, int grossPermille) {
                assertNull(grossAwards.put(player, grossPermille), "Duplicate award");
                super.award(player, points, grossPermille);
            }
        };
        players.forEach(player -> ctx.seat(player, player.toString()));
        AndarBaharHandler handler = new AndarBaharHandler();
        for (int index = 0; index < players.size(); index++) {
            String choice = index % 2 == 0 ? "andar" : "bahar";
            handler.onAction(ctx, players.get(index), "select_side", choice);
            if (index < 3) {
                assertEquals(MinigamePhase.STAGING, handler.phase());
                assertEquals(List.of("7H"), handler.project(ctx, null).publicCards());
                assertEquals(List.of("7H"), ctx.lastVisualState().publicCards());
                assertEquals(Set.of("own_points"), handler.project(ctx, null).privateFields().keySet());
                assertEquals(choice, handler.project(ctx, players.get(index)).privateFields().get("own_side"));
            }
        }

        List<String> dealtCards = List.of("7H", "2C", "3D", "4S", "7C");
        for (int deal = 1; deal <= 4; deal++) {
            String side = deal % 2 == 1 ? "bahar" : "andar";
            MinigameProjection observer = handler.project(ctx, null);
            GrandVisualState visual = ctx.lastVisualState();
            assertEquals(dealtCards.subList(0, deal + 1), observer.publicCards());
            assertEquals(List.of("7H", dealtCards.get(deal)), visual.publicCards());
            assertEquals(side, visual.stringField("last_dealt_side", ""));
            assertEquals(dealtCards.get(deal), visual.stringField("last_dealt_card", ""));
            assertEquals(deal, visual.intField("dealt_count", -1));
            assertEquals(deal / 2, visual.intField("andar_count", -1));
            assertEquals((deal + 1) / 2, visual.intField("bahar_count", -1));
            for (UUID player : players) {
                assertEquals(observer.publicCards(), handler.project(ctx, player).publicCards());
                assertTrue(handler.project(ctx, player).privateCards().isEmpty());
            }
            if (deal < 4) {
                assertEquals(MinigamePhase.PLAYING, observer.phase());
                assertFalse(observer.publicFields().containsKey("matched_side"));
                assertFalse(visual.strings().containsKey("matched_side"));
                assertTrue(grossAwards.isEmpty());
                ctx.advanceTicks(3);
                assertFalse(handler.onTick(ctx));
                ctx.advanceTicks(1);
                assertTrue(handler.onTick(ctx));
            }
        }

        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals("andar", handler.project(ctx, null).publicFields().get("matched_side"));
        assertEquals("andar", ctx.lastVisualState().stringField("matched_side", ""));
        assertEquals(Map.of(players.get(0), 1_900, players.get(1), 0, players.get(2), 1_900, players.get(3), 0),
                grossAwards);
        for (int index = 0; index < players.size(); index++) {
            UUID player = players.get(index);
            assertEquals(index % 2 == 0 ? 15 : 0, ctx.sessionPoints(player));
        }
        assertFalse(handler.onTick(ctx));
        assertEquals(4, grossAwards.size());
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
