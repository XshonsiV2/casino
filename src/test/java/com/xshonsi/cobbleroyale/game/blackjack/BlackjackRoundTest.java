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

    @Test
    void dealerNaturalBeatsNonNaturalAndRejectsIllegalActionsWithoutMutation() {
        BlackjackRound round = new BlackjackRound(rules(false), Map.of(ALICE, BigInteger.valueOf(50)),
            draws("9C", "AC", "8D", "KD"));
        assertTrue(round.finished());
        assertEquals(BigInteger.ZERO, round.payouts().get(ALICE));
        assertThrows(IllegalArgumentException.class, () -> round.act(ALICE, STAND));

        BlackjackRound.Rules noDas = new BlackjackRound.Rules(1, 7, false, 3, 2, true, 2, false, true);
        BlackjackRound active = new BlackjackRound(noDas, Map.of(ALICE, BigInteger.TEN),
            draws("8C", "5C", "8D", "9D", "2S", "3S", "8H", "8S"));
        active.act(ALICE, SPLIT);
        assertFalse(active.actions(ALICE).contains(DOUBLE), "Double after split disabled");
        assertThrows(IllegalArgumentException.class, () -> active.act(ALICE, DOUBLE));
        assertThrows(IllegalArgumentException.class, () -> active.act(BOB, STAND));
        assertEquals(ALICE, active.currentPlayer(), "Rejected actions must not mutate active turn");
        assertEquals(2, active.view(ALICE).players().getFirst().hands().size());
    }

    @Test
    void singleDeckShoeReshufflesTransparentlyAcrossSevenSeatsWithSplits() {
        Map<UUID, BigInteger> wagers = new LinkedHashMap<>();
        for (int i = 1; i <= 7; i++) {
            wagers.put(new UUID(0, i), BigInteger.TEN);
        }
        java.util.Random rng = new java.util.Random(4242L);
        BlackjackRound round = new BlackjackRound(rules(true), wagers, rng::nextInt);
        int safety = 0;
        while (!round.finished() && ++safety < 200) {
            UUID current = round.currentPlayer();
            var legal = round.actions(current);
            if (legal.contains(SPLIT)) {
                round.act(current, SPLIT);
            } else if (legal.contains(BlackjackRound.Action.HIT)
                    && round.view(current).players().stream().filter(p -> p.player().equals(current)).findFirst().orElseThrow()
                    .hands().get(round.view(current).players().stream().filter(p -> p.player().equals(current)).findFirst().orElseThrow().activeHand())
                    .total() < 16) {
                round.act(current, BlackjackRound.Action.HIT);
            } else {
                round.act(current, STAND);
            }
        }
        assertTrue(round.finished());
        assertEquals(7, round.payouts().size());
        assertTrue(round.payouts().values().stream().allMatch(v -> v.signum() >= 0));
    }

    @Test
    void enforcesRuleBoundsOnProfitRatioAndHandCounts() {
        assertThrows(IllegalArgumentException.class, () -> new BlackjackRound.Rules(6, 7, false, 0, 2, true, 4, true, true));
        assertThrows(IllegalArgumentException.class, () -> new BlackjackRound.Rules(6, 7, false, 1001, 2, true, 4, true, true));
        assertThrows(IllegalArgumentException.class, () -> new BlackjackRound.Rules(6, 7, false, 3, 2, true, 5, true, true));
    }

    private static BlackjackRound.Rules rules(boolean hitSoftSeventeen) {
        return new BlackjackRound.Rules(1, 7, hitSoftSeventeen, 3, 2, true, 4, true, true);
    }
}
