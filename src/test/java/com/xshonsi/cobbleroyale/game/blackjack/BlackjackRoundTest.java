package com.xshonsi.cobbleroyale.game.blackjack;

import static com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound.Action.DOUBLE;
import static com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound.Action.SPLIT;
import static com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound.Action.STAND;
import static com.xshonsi.cobbleroyale.game.cards.ScriptedDeck.draws;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BlackjackRoundTest {
    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);

    @Test
    void paysNaturalWithExactIntegerRoundingAndPushesSimultaneousNaturals() {
        BlackjackRound natural = new BlackjackRound(rules(false), Map.of(ALICE, BigInteger.valueOf(5)),
            draws("AC", "9C", "KC", "8C"));
        assertTrue(natural.finished());
        assertEquals(BigInteger.valueOf(12), natural.payouts().get(ALICE));
        assertTrue(natural.view(ALICE).players().getFirst().hands().getFirst().natural());

        BigInteger largeWager = BigInteger.TEN.pow(50);
        BlackjackRound push = new BlackjackRound(rules(false), Map.of(ALICE, largeWager),
            draws("AC", "AD", "KC", "KD"));
        assertTrue(push.finished());
        assertEquals(largeWager, push.payouts().get(ALICE));
    }

    @Test
    void revealsDealerHoleOnlyAfterPlayAndUsesConfiguredSoftSeventeen() {
        BlackjackRound standing = new BlackjackRound(rules(false), Map.of(ALICE, BigInteger.TEN),
            draws("AC", "AD", "7C", "6D", "4C"));
        assertFalse(standing.finished());
        assertEquals(1, standing.view(null).dealerCards().size());
        standing.act(ALICE, STAND);
        assertEquals(2, standing.view(null).dealerCards().size());
        assertEquals(BigInteger.valueOf(20), standing.payouts().get(ALICE));

        BlackjackRound hitting = new BlackjackRound(rules(true), Map.of(ALICE, BigInteger.TEN),
            draws("AC", "AD", "7C", "6D", "4C"));
        hitting.timeout();
        assertEquals(3, hitting.view(null).dealerCards().size());
        assertEquals(BigInteger.ZERO, hitting.payouts().get(ALICE));
    }

    @Test
    void splitAndDoubleAdvanceAcrossHandsAndSeats() {
        Map<UUID, BigInteger> wagers = new LinkedHashMap<>();
        wagers.put(ALICE, BigInteger.TEN);
        wagers.put(BOB, BigInteger.TEN);
        BlackjackRound round = new BlackjackRound(rules(false), wagers,
            draws("8C", "TC", "6C", "8D", "6D", "TD", "3C", "TS", "KC", "TH"));

        assertEquals(ALICE, round.currentPlayer());
        assertThrows(IllegalArgumentException.class, () -> round.act(BOB, STAND));
        assertEquals(BigInteger.TEN, round.requiredAdditionalWager(ALICE, SPLIT));
        round.act(ALICE, SPLIT);
        assertEquals(2, round.view(ALICE).players().getFirst().hands().size());
        assertEquals(BigInteger.TEN, round.requiredAdditionalWager(ALICE, DOUBLE));
        round.act(ALICE, DOUBLE);
        assertEquals(1, round.view(ALICE).players().getFirst().activeHand());
        round.act(ALICE, STAND);
        assertEquals(BOB, round.currentPlayer());
        round.timeout();

        assertTrue(round.finished());
        assertEquals(Map.of(ALICE, BigInteger.valueOf(60), BOB, BigInteger.valueOf(20)), round.payouts());
    }

    @Test
    void splitAcesGetOneCardAndTwentyOneIsNotNatural() {
        BlackjackRound round = new BlackjackRound(rules(false), Map.of(ALICE, BigInteger.TEN),
            draws("AC", "TC", "AD", "7D", "TS", "KC"));
        round.act(ALICE, SPLIT);
        assertTrue(round.finished());
        assertEquals(BigInteger.valueOf(40), round.payouts().get(ALICE));
        assertTrue(round.view(ALICE).players().getFirst().hands().stream()
            .allMatch(hand -> hand.cards().size() == 2 && hand.total() == 21 && !hand.natural()));
    }

    private static BlackjackRound.Rules rules(boolean hitSoftSeventeen) {
        return new BlackjackRound.Rules(1, 7, hitSoftSeventeen, 3, 2, true, 4, true, true);
    }
}
