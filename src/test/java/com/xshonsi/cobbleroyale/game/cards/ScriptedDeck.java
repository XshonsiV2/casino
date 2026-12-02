package com.xshonsi.cobbleroyale.game.cards;

import com.xshonsi.cobbleroyale.game.common.RngService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ScriptedDeck {
    private ScriptedDeck() {
    }

    public static Card card(String abbreviation) {
        int rank = "23456789TJQKA".indexOf(abbreviation.charAt(0));
        int suit = "CDHS".indexOf(abbreviation.charAt(1));
        return new Card(Card.Rank.values()[rank], Card.Suit.values()[suit]);
    }

    /** Select Fisher-Yates swap positions that put the given cards first in a one-deck shoe. */
    public static RngService draws(String... cards) {
        List<Card> order = new ArrayList<>();
        for (Card.Suit suit : Card.Suit.values()) {
            for (Card.Rank rank : Card.Rank.values()) {
                order.add(new Card(rank, suit));
            }
        }
        int unshuffledSize = order.size();
        return bound -> {
            int drawIndex = unshuffledSize - bound;
            if (drawIndex >= cards.length) {
                return bound - 1;
            }
            int swapIndex = order.subList(0, bound).indexOf(card(cards[drawIndex]));
            if (swapIndex < 0) {
                throw new IllegalArgumentException("Repeated scripted card: " + cards[drawIndex]);
            }
            Collections.swap(order, swapIndex, bound - 1);
            return swapIndex;
        };
    }
}
