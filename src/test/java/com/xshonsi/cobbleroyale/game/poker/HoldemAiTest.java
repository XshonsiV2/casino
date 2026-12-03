package com.xshonsi.cobbleroyale.game.poker;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.RngService;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HoldemAiTest {
    @Test
    void alwaysProducesLegalActionsAndConservesChipsAcross200SimulatedHands() {
        Random random = new Random(20261202L);
        RngService rng = random::nextInt;
        UUID human = UUID.randomUUID();
        UUID ai = UUID.randomUUID();
        HoldemRound.Rules rules = HoldemRound.Rules.defaults();
        BigInteger buyIn = BigInteger.valueOf(200);

        for (int hand = 0; hand < 200; hand++) {
            HoldemRound round = new HoldemRound(
                    rules,
                    List.of(new HoldemRound.Seat(human, buyIn), new HoldemRound.Seat(ai, buyIn)),
                    hand % 2,
                    rng
            );
            int guard = 0;
            while (!round.finished()) {
                assertTrue(++guard < 200, "Hand must terminate cleanly");
                UUID turn = round.currentPlayer();
                HoldemRound.View view = round.view(turn);
                HoldemAi.Decision decision = HoldemAi.decide(view, turn, rng);
                assertTrue(view.actions().contains(decision.action()),
                        "AI must choose a legal action: " + decision.action());
                round.act(turn, decision.action(), decision.raiseTo());
            }
            BigInteger totalPaid = round.payouts().values().stream().reduce(BigInteger.ZERO, BigInteger::add);
            assertEquals(buyIn.multiply(BigInteger.TWO), totalPaid, "Total chips must be conserved");
        }
    }

    @Test
    void ranksStrongPreflopHandsAboveWeakTrashHands() {
        double aces = HoldemAi.handStrength(
                List.of(new Card(Card.Rank.ACE, Card.Suit.SPADES), new Card(Card.Rank.ACE, Card.Suit.HEARTS)),
                List.of());
        double trash = HoldemAi.handStrength(
                List.of(new Card(Card.Rank.SEVEN, Card.Suit.CLUBS), new Card(Card.Rank.TWO, Card.Suit.DIAMONDS)),
                List.of());
        assertTrue(aces > 0.85, "Pocket Aces strength should be very high: " + aces);
        assertTrue(trash < 0.30, "7-2 offsuit strength should be low: " + trash);
    }
}
