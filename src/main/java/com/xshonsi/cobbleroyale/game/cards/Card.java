package com.xshonsi.cobbleroyale.game.cards;

import java.util.Objects;

/** A card from a standard 52-card deck. */
public record Card(Rank rank, Suit suit) {
    public Card {
        Objects.requireNonNull(rank, "rank");
        Objects.requireNonNull(suit, "suit");
    }

    public enum Suit {
        CLUBS, DIAMONDS, HEARTS, SPADES
    }

    public enum Rank {
        TWO, THREE, FOUR, FIVE, SIX, SEVEN, EIGHT, NINE, TEN, JACK, QUEEN, KING, ACE;

        public int highValue() {
            return ordinal() + 2;
        }

        public int blackjackValue() {
            return this == ACE ? 1 : Math.min(10, highValue());
        }
    }
}
