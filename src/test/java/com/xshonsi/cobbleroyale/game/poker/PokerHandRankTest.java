package com.xshonsi.cobbleroyale.game.poker;

import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.FLUSH;
import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.FULL_HOUSE;
import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.STRAIGHT;
import static com.xshonsi.cobbleroyale.game.poker.PokerHandRank.Category.STRAIGHT_FLUSH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.xshonsi.cobbleroyale.game.cards.ScriptedDeck;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class PokerHandRankTest {
    @Test
    void ranksWheelBelowHigherStraightsAndFindsBestFiveOfSeven() {
        PokerHandRank wheel = rank("AS", "2C", "3S", "4D", "5S", "9H", "KS");
        PokerHandRank six = rank("2S", "3C", "4S", "5D", "6S", "9H", "KS");
        PokerHandRank straightFlush = rank("AH", "2H", "3H", "4H", "5H", "KC", "3S");

        assertEquals(new PokerHandRank(STRAIGHT, List.of(5)), wheel);
        assertTrue(six.compareTo(wheel) > 0);
        assertEquals(new PokerHandRank(STRAIGHT_FLUSH, List.of(5)), straightFlush);
    }

    @Test
    void picksHigherTripletForFullHouseAndUsesEveryFlushKicker() {
        PokerHandRank twoTriplets = rank("7C", "7D", "7H", "KC", "KD", "KH", "8D");
        PokerHandRank strong = rank("AS", "KS", "JS", "8S", "6S", "7D", "9D");
        PokerHandRank weak = rank("AS", "KS", "JS", "8S", "5S", "7D", "9D");

        assertEquals(new PokerHandRank(FULL_HOUSE, List.of(13, 7)), twoTriplets);
        assertEquals(FLUSH, strong.category());
        assertTrue(strong.compareTo(weak) > 0);
        assertTrue(twoTriplets.compareTo(strong) > 0);
    }

    @Test
    void rejectsRepeatedCards() {
        assertThrows(IllegalArgumentException.class, () -> rank("7C", "7C", "7H", "KC", "KD"));
    }

    private static PokerHandRank rank(String... cards) {
        return PokerHandRank.bestOf(Arrays.stream(cards).map(ScriptedDeck::card).toList());
    }
}
