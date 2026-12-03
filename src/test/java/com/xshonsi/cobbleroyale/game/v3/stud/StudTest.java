package com.xshonsi.cobbleroyale.game.v3.stud;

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
    void handlerEnforcesStrictMultiSeatAndDealerCardPrivacy() {
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID spectator = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(1, 5, 9, 13, 17, 21));
        ctx.seat(p1, "Alice");
        ctx.seat(p2, "Bob");
        StudHandler handler = new StudHandler();

        assertTrue(handler.onAction(ctx, p1, "start_round", ""));
        assertEquals(MinigamePhase.PLAYING, handler.phase());

        MinigameProjection proj1 = handler.project(ctx, p1);
        MinigameProjection proj2 = handler.project(ctx, p2);
        MinigameProjection projSpec = handler.project(ctx, spectator);

        assertEquals(1, proj1.publicCards().size(), "Dealer must expose only 1 card while active");
        assertEquals(5, proj1.privateCards().size());
        assertEquals(5, proj2.privateCards().size());
        assertNotEquals(proj1.privateCards(), proj2.privateCards());
        assertTrue(projSpec.privateCards().isEmpty(), "Spectators must receive 0 private cards");

        assertTrue(handler.onAction(ctx, p1, "play", ""));
        assertEquals(MinigamePhase.PLAYING, handler.phase());
        assertTrue(handler.onPlayerLeave(ctx, p2)); // Leaving auto-folds pending seat and resolves round
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(5, handler.project(ctx, p1).publicCards().size());
    }
}
