package com.xshonsi.cobbleroyale.game.poker;

import static com.xshonsi.cobbleroyale.game.cards.ScriptedDeck.draws;
import static com.xshonsi.cobbleroyale.game.poker.HoldemRound.Action.ALL_IN;
import static com.xshonsi.cobbleroyale.game.poker.HoldemRound.Action.CALL;
import static com.xshonsi.cobbleroyale.game.poker.HoldemRound.Action.CHECK;
import static com.xshonsi.cobbleroyale.game.poker.HoldemRound.Action.RAISE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class HoldemRoundTest {
    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);
    private static final UUID CASEY = new UUID(0, 3);
    private static final UUID DANI = new UUID(0, 4);

    @Test
    void settlesMainPotSidePotAndUncalledExcess() {
        HoldemRound round = new HoldemRound(HoldemRound.Rules.defaults(),
            List.of(seat(ALICE, 120), seat(BOB, 80), seat(CASEY, 40)), 0,
            draws("KC", "AC", "QC", "KD", "AD", "QD", "2C", "3C", "4D", "8H", "5C", "9D", "6C", "JH"));

        assertEquals(ALICE, round.currentPlayer());
        round.act(ALICE, ALL_IN, null);
        round.act(BOB, CALL, null);
        round.act(CASEY, CALL, null);

        assertTrue(round.finished());
        assertEquals(5, round.view(null).board().size());
        assertEquals(Map.of(ALICE, amount(40), BOB, amount(80), CASEY, amount(120)), round.payouts());
        assertEquals(List.of(amount(120), amount(80), amount(40)), round.pots().stream()
            .map(HoldemRound.Pot::amount).toList());
    }

    @Test
    void splitsTiedHandsWithOddChipStartingLeftOfDealer() {
        HoldemRound round = new HoldemRound(HoldemRound.Rules.defaults(),
            List.of(seat(ALICE, 5), seat(BOB, 5), seat(CASEY, 5)), 0,
            draws("AC", "AD", "KC", "3C", "4C", "QC", "6C", "5C", "5D", "5H", "7C", "5S", "8C", "9C"));
        assertEquals(amount(5), round.view(ALICE).amountToCall());
        round.act(ALICE, CALL, null);

        assertTrue(round.finished());
        assertEquals(Map.of(ALICE, BigInteger.ZERO, BOB, amount(8), CASEY, amount(7)), round.payouts());
    }

    @Test
    void shortAllInDoesNotReopenPlayersWhoAlreadyActed() {
        HoldemRound round = new HoldemRound(HoldemRound.Rules.defaults(),
            List.of(seat(ALICE, 100), seat(BOB, 25), seat(CASEY, 100), seat(DANI, 100)), 0,
            new Random(82)::nextInt);
        assertEquals(DANI, round.currentPlayer());
        assertThrows(IllegalArgumentException.class, () -> round.act(DANI, RAISE, amount(19)));
        round.act(DANI, RAISE, amount(20));
        round.act(ALICE, CALL, null);
        assertFalse(round.actions(BOB).contains(RAISE));
        round.act(BOB, ALL_IN, null);
        assertTrue(round.actions(CASEY).contains(RAISE));
        round.act(CASEY, CALL, null);
        assertEquals(DANI, round.currentPlayer());
        assertFalse(round.actions(DANI).contains(RAISE));
        assertFalse(round.actions(DANI).contains(ALL_IN));
        round.act(DANI, CALL, null);
        round.act(ALICE, CALL, null);
        assertEquals(HoldemRound.Street.FLOP, round.view(null).street());
        assertEquals(CASEY, round.currentPlayer());
    }

    @Test
    void cumulativeShortAllInsReopenBettingAtTheFullRaiseThreshold() {
        UUID erin = new UUID(0, 5);
        HoldemRound round = new HoldemRound(HoldemRound.Rules.defaults(),
            List.of(seat(ALICE, 100), seat(BOB, 24), seat(CASEY, 30), seat(DANI, 100), seat(erin, 100)),
            0, new Random(92)::nextInt);
        round.act(DANI, RAISE, amount(20));
        round.act(erin, CALL, null);
        round.act(ALICE, CALL, null);
        round.act(BOB, ALL_IN, null);
        assertEquals(amount(34), round.view(CASEY).minimumRaiseTo());
        assertFalse(round.actions(CASEY).contains(RAISE));
        round.act(CASEY, ALL_IN, null);

        assertEquals(DANI, round.currentPlayer());
        assertEquals(amount(10), round.view(DANI).amountToCall());
        assertEquals(amount(40), round.view(DANI).minimumRaiseTo());
        assertTrue(round.actions(DANI).contains(RAISE));
        assertThrows(IllegalArgumentException.class, () -> round.act(DANI, RAISE, amount(39)));
        round.act(DANI, RAISE, amount(40));
        assertEquals(erin, round.currentPlayer());
    }

    @Test
    void fullOpenTableRotatesTurnsAndKeepsEachHandPrivateUntilShowdown() {
        List<HoldemRound.Seat> seats = IntStream.range(0, 9)
            .mapToObj(index -> seat(new UUID(0, index + 10), 100)).toList();
        HoldemRound round = new HoldemRound(HoldemRound.Rules.defaults(), seats, 0, new Random(45)::nextInt);
        UUID observer = new UUID(0, 19);

        for (int step = 0; step < seats.size(); step++) {
            UUID player = seats.get((step + 3) % seats.size()).player();
            assertEquals(player, round.currentPlayer());
            round.act(player, step == 8 ? CHECK : CALL, null);
        }

        assertEquals(HoldemRound.Street.FLOP, round.view(observer).street());
        assertTrue(round.view(observer).seats().stream().allMatch(seat -> seat.cards().isEmpty()));
        for (HoldemRound.Seat seat : seats) {
            HoldemRound.View privateView = round.view(seat.player());
            assertEquals(List.of(seat.player()), privateView.seats().stream()
                .filter(other -> other.cards().size() == 2).map(HoldemRound.SeatView::player).toList());
        }

        for (HoldemRound.Street street : List.of(HoldemRound.Street.FLOP, HoldemRound.Street.TURN, HoldemRound.Street.RIVER)) {
            assertEquals(street, round.view(observer).street());
            assertTrue(round.view(observer).actions().isEmpty());
            for (int step = 1; step <= seats.size(); step++) {
                UUID player = seats.get(step % seats.size()).player();
                assertEquals(player, round.currentPlayer());
                round.act(player, CHECK, null);
            }
        }

        HoldemRound.View showdown = round.view(observer);
        assertEquals(HoldemRound.Street.FINISHED, showdown.street());
        assertEquals(5, showdown.board().size());
        assertTrue(showdown.seats().stream().allMatch(seat -> seat.cards().size() == 2));
        assertEquals(amount(900), round.payouts().values().stream().reduce(BigInteger.ZERO, BigInteger::add));
    }

    @Test
    void headsUpButtonActsFirstPreflopAndFoldsOnFacingBetAtTimeout() {
        HoldemRound round = new HoldemRound(HoldemRound.Rules.defaults(),
            List.of(seat(ALICE, 100), seat(BOB, 100)), 0, new Random(1)::nextInt);
        assertEquals(ALICE, round.currentPlayer());
        assertTrue(round.view(null).seats().stream().allMatch(seat -> seat.cards().isEmpty()));
        assertEquals(2, round.view(ALICE).seats().getFirst().cards().size());
        assertTrue(round.view(ALICE).seats().getLast().cards().isEmpty());

        round.act(ALICE, CALL, null);
        assertEquals(BOB, round.currentPlayer());
        round.timeout();
        assertEquals(HoldemRound.Street.FLOP, round.view(null).street());
        assertEquals(BOB, round.currentPlayer());
        round.act(BOB, RAISE, BigInteger.TEN);
        round.timeout();
        assertTrue(round.finished());
        assertEquals(Map.of(ALICE, amount(90), BOB, amount(110)), round.payouts());
        assertTrue(round.view(null).seats().stream().allMatch(seat -> seat.cards().isEmpty()));
    }

    @Test
    void preservesEveryUnitAcrossVariedTableSizesAndLegalActions() {
        Random random = new Random(443);
        for (int hand = 0; hand < 300; hand++) {
            int seatCount = random.nextInt(2, 10);
            List<HoldemRound.Seat> seats = new ArrayList<>();
            for (int seat = 0; seat < seatCount; seat++) {
                BigInteger stack = hand % 2 == 0 ? amount(random.nextInt(1, 200)) : BigInteger.TEN.pow(30);
                seats.add(new HoldemRound.Seat(new UUID(0, seat), stack));
            }
            HoldemRound round = new HoldemRound(HoldemRound.Rules.defaults(), seats,
                random.nextInt(seatCount), random::nextInt);
            int turns = 0;
            while (!round.finished() && turns++ < 200) {
                UUID player = round.currentPlayer();
                List<HoldemRound.Action> actions = round.actions(player).stream().sorted().toList();
                HoldemRound.Action action = actions.get(random.nextInt(actions.size()));
                BigInteger raise = action == RAISE ? round.view(player).minimumRaiseTo() : null;
                round.act(player, action, raise);
            }
            assertTrue(round.finished(), "Hand did not finish: " + hand);
            BigInteger initial = seats.stream().map(HoldemRound.Seat::buyIn).reduce(BigInteger.ZERO, BigInteger::add);
            BigInteger finalBalance = round.payouts().values().stream().reduce(BigInteger.ZERO, BigInteger::add);
            assertEquals(initial, finalBalance, "Hand: " + hand);
            assertTrue(round.payouts().values().stream().allMatch(amount -> amount.signum() >= 0));
        }
    }

    @Test
    void enforcesOutOfTurnRejectionAndNeverLeaksFoldedHoleCardsAtShowdown() {
        HoldemRound round = new HoldemRound(HoldemRound.Rules.defaults(),
                List.of(seat(ALICE, 100), seat(BOB, 100), seat(CASEY, 100)), 0,
                draws("AS", "KH", "2C", "AD", "KD", "7D", "3C", "9S", "TC", "JC", "4H", "5S", "6D", "8C"));
        assertEquals(ALICE, round.currentPlayer());
        assertThrows(IllegalArgumentException.class, () -> round.act(BOB, CALL, null));
        assertThrows(IllegalArgumentException.class, () -> round.act(CASEY, HoldemRound.Action.FOLD, null));
        assertEquals(ALICE, round.currentPlayer());

        // Spectator and opponents cannot see private hole cards before showdown
        assertTrue(round.view(null).seats().stream().allMatch(s -> s.cards().isEmpty()));
        assertEquals(2, round.view(ALICE).seats().get(0).cards().size());
        assertTrue(round.view(ALICE).seats().get(1).cards().isEmpty());
        assertTrue(round.view(ALICE).seats().get(2).cards().isEmpty());

        // Alice goes all-in, Bob calls all-in, Casey folds -> showdown reveals Alice & Bob only, never Casey
        round.act(ALICE, ALL_IN, null);
        round.act(BOB, CALL, null);
        round.act(CASEY, HoldemRound.Action.FOLD, null);
        assertTrue(round.finished());
        HoldemRound.View spectatorShowdown = round.view(null);
        assertEquals(2, spectatorShowdown.seats().get(0).cards().size());
        assertEquals(2, spectatorShowdown.seats().get(1).cards().size());
        assertTrue(spectatorShowdown.seats().get(2).cards().isEmpty(), "Folded player hole cards must stay private");
        assertEquals(List.of(
            new HoldemRound.Pot(amount(30), Map.of(ALICE, amount(30))),
            new HoldemRound.Pot(amount(180), Map.of(ALICE, amount(180)))), round.pots());
        assertEquals(Map.of(ALICE, amount(210), BOB, BigInteger.ZERO, CASEY, amount(90)), round.payouts());
    }

    private static HoldemRound.Seat seat(UUID player, long stack) {
        return new HoldemRound.Seat(player, amount(stack));
    }

    private static BigInteger amount(long value) {
        return BigInteger.valueOf(value);
    }
}
