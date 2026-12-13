package com.xshonsi.cobbleroyale.game.v3.stud;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.xshonsi.cobbleroyale.game.cards.Card.Rank.*;
import static com.xshonsi.cobbleroyale.game.cards.Card.Suit.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class StudTest {
    @Test
    void dealerQualificationBoundaryAndSettlementOutcomes() {
        // Ace-King-4-3-2 qualifies; Ace-Queen-Jack-10-8 does NOT qualify
        PokerHandRank akHigh = PokerHandRank.bestOf(List.of(
                new Card(ACE, SPADES), new Card(KING, HEARTS), new Card(FOUR, CLUBS),
                new Card(THREE, DIAMONDS), new Card(TWO, SPADES)));
        PokerHandRank aqHigh = PokerHandRank.bestOf(List.of(
                new Card(ACE, SPADES), new Card(QUEEN, HEARTS), new Card(JACK, CLUBS),
                new Card(TEN, DIAMONDS), new Card(EIGHT, SPADES)));
        assertTrue(StudRound.qualifies(akHigh));
        assertFalse(StudRound.qualifies(aqHigh));

        UUID pWin = UUID.randomUUID();
        UUID pPush = UUID.randomUUID();
        UUID pLose = UUID.randomUUID();
        UUID pFold = UUID.randomUUID();

        List<Card> dealerAK = List.of(
                new Card(ACE, SPADES), new Card(KING, HEARTS), new Card(SIX, CLUBS),
                new Card(FOUR, DIAMONDS), new Card(TWO, SPADES));
        List<Card> flush = List.of(
                new Card(ACE, HEARTS), new Card(JACK, HEARTS), new Card(NINE, HEARTS),
                new Card(FIVE, HEARTS), new Card(THREE, HEARTS));
        List<Card> tieAK = List.of(
                new Card(ACE, CLUBS), new Card(KING, DIAMONDS), new Card(SIX, SPADES),
                new Card(FOUR, HEARTS), new Card(TWO, CLUBS));
        List<Card> lower = List.of(
                new Card(QUEEN, CLUBS), new Card(JACK, DIAMONDS), new Card(EIGHT, SPADES),
                new Card(FIVE, CLUBS), new Card(THREE, DIAMONDS));

        StudRound round = new StudRound(
                Map.of(pWin, flush, pPush, tieAK, pLose, lower, pFold, flush),
                dealerAK
        );
        // Privacy check before showdown: dealer exposes ONLY 1 upcard
        assertEquals(1, round.visibleDealerCards().size());

        round.decide(pWin, StudRound.Decision.PLAY);
        round.decide(pPush, StudRound.Decision.PLAY);
        round.decide(pLose, StudRound.Decision.PLAY);
        round.decide(pFold, StudRound.Decision.FOLD);
        assertTrue(round.finished());
        assertEquals(5, round.visibleDealerCards().size());

        assertEquals(StudRound.PlayerOutcome.WIN, round.settlements().get(pWin).outcome());
        assertEquals(40, round.settlements().get(pWin).roundPoints());
        assertEquals(StudRound.PlayerOutcome.PUSH, round.settlements().get(pPush).outcome());
        assertEquals(0, round.settlements().get(pPush).roundPoints());
        assertEquals(StudRound.PlayerOutcome.LOSS, round.settlements().get(pLose).outcome());
        assertEquals(0, round.settlements().get(pLose).roundPoints());
        assertEquals(StudRound.PlayerOutcome.FOLDED, round.settlements().get(pFold).outcome());
        assertEquals(0, round.settlements().get(pFold).roundPoints());

        // Non-qualifying dealer gives +15 to PLAY even with weaker player hand
        UUID pSolo = UUID.randomUUID();
        StudRound noQual = new StudRound(Map.of(pSolo, lower), List.of(
                new Card(ACE, SPADES), new Card(QUEEN, HEARTS), new Card(JACK, CLUBS),
                new Card(TEN, DIAMONDS), new Card(EIGHT, SPADES)));
        noQual.decide(pSolo, StudRound.Decision.PLAY);
        assertEquals(StudRound.PlayerOutcome.DEALER_NO_QUALIFY, noQual.settlements().get(pSolo).outcome());
        assertEquals(15, noQual.settlements().get(pSolo).roundPoints());
    }

    @Test
    void handlerRevealsOnlyDealerCardsAndAwardsEachSeatOnce() {
        UUID p1 = new UUID(0, 1);
        UUID p2 = new UUID(0, 2);
        UUID spectator = new UUID(0, 3);
        record Award(UUID player, int practicePoints, int grossPermille) {}
        List<Award> awards = new ArrayList<>();
        var ctx = new TestSessionContext(TestSessionContext.sequenceRng(
                1, 5, 9, 13, 17, 17, 1, 5, 9, 13, 29, 17, 1, 5, 9)) {
            @Override
            public void award(UUID player, int practicePoints, int grossPermille) {
                awards.add(new Award(player, practicePoints, grossPermille));
                super.award(player, practicePoints, grossPermille);
            }
        };
        ctx.seat(p1, "Alice");
        ctx.seat(p2, "Bob");
        StudHandler handler = new StudHandler();

        assertTrue(handler.onAction(ctx, p1, "start_round", ""));
        assertEquals(MinigamePhase.PLAYING, handler.phase());

        MinigameProjection proj1 = handler.project(ctx, p1);
        MinigameProjection proj2 = handler.project(ctx, p2);
        MinigameProjection projSpec = handler.project(ctx, spectator);

        assertEquals(List.of("5H"), proj1.publicCards());
        assertEquals(proj1.publicCards(), projSpec.publicCards());
        assertEquals(proj1.publicCards(), ctx.lastVisualState().publicCards());
        assertEquals(List.of("3C", "7C", "JC", "2D", "6D"), proj1.privateCards());
        assertEquals(List.of("10S", "AS", "KS", "QS", "JS"), proj2.privateCards());
        assertTrue(projSpec.privateCards().isEmpty());
        assertFalse(projSpec.publicFields().containsKey("dealer_qualified"));
        assertFalse(projSpec.publicFields().containsKey("dealer_rank"));

        assertTrue(handler.onAction(ctx, p2, "play", ""));
        assertEquals(MinigamePhase.PLAYING, handler.phase());
        assertTrue(awards.isEmpty());
        assertTrue(handler.onPlayerLeave(ctx, p1)); // Leaving auto-folds the pending seat.
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        List<String> dealer = List.of("5H", "9S", "8S", "7S", "6S");
        assertEquals(dealer, handler.project(ctx, spectator).publicCards());
        assertEquals(dealer, ctx.lastVisualState().publicCards());
        assertTrue(handler.project(ctx, spectator).privateCards().isEmpty());
        assertFalse(handler.project(ctx, spectator).publicFields().containsKey("round_points"));
        assertEquals(proj2.privateCards(), handler.project(ctx, p2).privateCards());
        assertEquals("win", handler.project(ctx, p2).privateFields().get("own_outcome"));
        assertEquals("true", handler.project(ctx, spectator).publicFields().get("dealer_qualified"));
        assertEquals(List.of(new Award(p1, 0, 2_000), new Award(p2, 50, 204_000)), awards);

        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, p2, "play", ""));
        assertFalse(handler.onPlayerLeave(ctx, p1));
        assertEquals(2, awards.size());
        assertEquals(50, ctx.sessionPoints(p2));
    }
}
