package com.xshonsi.cobbleroyale.game.blackjack;

import static com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound.Action.DOUBLE;
import static com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound.Action.HIT;
import static com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound.Action.SPLIT;
import static com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound.Action.STAND;
import static com.xshonsi.cobbleroyale.game.cards.ScriptedDeck.card;
import static com.xshonsi.cobbleroyale.game.cards.ScriptedDeck.draws;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.Deck;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class BlackjackRoundTest {
    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);

    @Test
    void defaultRoundShufflesSixCompleteDecksWithoutReplacement() {
        BlackjackRound.Rules rules = BlackjackRound.Rules.defaults();
        List<Integer> bounds = new ArrayList<>();
        Random random = new Random(11);
        new BlackjackRound(rules, Map.of(ALICE, BigInteger.TEN), bound -> {
            bounds.add(bound);
            return random.nextInt(bound);
        });
        assertEquals(IntStream.iterate(312, bound -> bound > 1, bound -> bound - 1).boxed().toList(), bounds);

        Deck shoe = Deck.shuffled(rules.decks(), random::nextInt);
        Map<Card, Integer> copies = new HashMap<>();
        while (!shoe.isEmpty()) {
            copies.merge(shoe.draw(), 1, Integer::sum);
        }
        assertEquals(52, copies.size());
        assertTrue(copies.values().stream().allMatch(count -> count == 6));
        assertThrows(IllegalStateException.class, shoe::draw);
    }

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
    void multipleAcesBecomeHardBeforeAnOrdinaryPush() {
        BlackjackRound round = new BlackjackRound(rules(false), Map.of(ALICE, BigInteger.TEN),
            draws("AC", "TD", "AD", "8S", "5C", "JC", "AH"));
        assertScore(round, 12, true);
        round.act(ALICE, HIT);
        assertScore(round, 17, true);
        round.act(ALICE, HIT);
        assertScore(round, 17, false);
        round.act(ALICE, HIT);
        assertScore(round, 18, false);
        round.timeout();

        assertTrue(round.finished());
        assertEquals(Map.of(ALICE, BigInteger.TEN), round.payouts());
    }

    @Test
    void splitAndDoubleAdvanceAcrossHandsAndSeats() {
        Map<UUID, BigInteger> wagers = new LinkedHashMap<>();
        wagers.put(ALICE, BigInteger.TEN);
        wagers.put(BOB, BigInteger.TEN);
        BlackjackRound round = new BlackjackRound(rules(false), wagers,
            draws("8C", "TC", "6C", "8D", "6D", "TD", "3C", "TS", "KC", "TH"));

        assertEquals(ALICE, round.currentPlayer());
        assertTrue(round.view(BOB).actions().isEmpty());
        assertTrue(round.view(null).actions().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> round.act(BOB, STAND));
        assertThrows(IllegalArgumentException.class, () -> round.requiredAdditionalWager(BOB, SPLIT));
        assertEquals(BigInteger.TEN, round.requiredAdditionalWager(ALICE, SPLIT));
        round.act(ALICE, SPLIT);
        assertEquals(2, round.view(ALICE).players().getFirst().hands().size());
        assertEquals(BigInteger.TEN, round.requiredAdditionalWager(ALICE, DOUBLE));
        round.act(ALICE, DOUBLE);
        assertEquals(1, round.view(ALICE).players().getFirst().activeHand());
        assertEquals(BigInteger.valueOf(20), round.view(ALICE).players().getFirst().hands().getFirst().wager());
        assertEquals(BigInteger.TEN, round.view(ALICE).players().getFirst().hands().getLast().wager());
        round.timeout();
        assertEquals(BOB, round.currentPlayer());
        assertEquals(List.of(card("6C")), round.view(ALICE).dealerCards());
        assertEquals(List.of(card("6C")), round.view(BOB).dealerCards());
        assertEquals(List.of(card("6C")), round.view(null).dealerCards());
        assertTrue(round.payouts().isEmpty());
        round.timeout();

        assertTrue(round.finished());
        assertEquals(List.of(card("6C"), card("TD"), card("TH")), round.view(null).dealerCards());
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
            draws("8C", "5C", "8D", "9D", "8H", "3S"));
        active.act(ALICE, SPLIT);
        assertFalse(active.actions(ALICE).contains(DOUBLE), "Double after split disabled");
        assertFalse(active.actions(ALICE).contains(SPLIT), "A pair cannot split past the hand limit");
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
        // This deal reaches card 53 when each pair is split and every active hand hits.
        Random random = new Random(28308);
        List<Integer> bounds = new ArrayList<>();
        BlackjackRound round = new BlackjackRound(rules(true), wagers, bound -> {
            bounds.add(bound);
            return random.nextInt(bound);
        });
        for (int action = 0; action < 60 && !round.finished(); action++) {
            UUID current = round.currentPlayer();
            round.act(current, round.actions(current).contains(SPLIT) ? SPLIT : HIT);
        }
        assertTrue(round.finished());
        assertEquals(102, bounds.size());
        assertEquals(52, bounds.getFirst());
        assertEquals(52, bounds.get(51));
        var result = round.view(null);
        List<Card> dealt = new ArrayList<>(result.dealerCards());
        result.players().forEach(player -> player.hands().forEach(hand -> dealt.addAll(hand.cards())));
        assertEquals(54, dealt.size());
        assertEquals(52, dealt.stream().distinct().count());
        assertEquals(wagers.keySet(), round.payouts().keySet());
    }

    @Test
    void enforcesRuleBoundsOnProfitRatioAndHandCounts() {
        assertThrows(IllegalArgumentException.class, () -> new BlackjackRound.Rules(6, 7, false, 0, 2, true, 4, true, true));
        assertThrows(IllegalArgumentException.class, () -> new BlackjackRound.Rules(6, 7, false, 1001, 2, true, 4, true, true));
        assertThrows(IllegalArgumentException.class, () -> new BlackjackRound.Rules(6, 7, false, 3, 2, true, 5, true, true));
    }

    private static void assertScore(BlackjackRound round, int total, boolean soft) {
        var hand = round.view(ALICE).players().getFirst().hands().getFirst();
        assertEquals(total, hand.total());
        assertEquals(soft, hand.soft());
    }

    private static BlackjackRound.Rules rules(boolean hitSoftSeventeen) {
        return new BlackjackRound.Rules(1, 7, hitSoftSeventeen, 3, 2, true, 4, true, true);
    }
}
