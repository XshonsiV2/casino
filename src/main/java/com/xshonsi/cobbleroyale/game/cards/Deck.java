package com.xshonsi.cobbleroyale.game.cards;

import com.xshonsi.cobbleroyale.game.common.RngService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class Deck {
    private static final List<Card> STANDARD_CARDS = standardCards();

    private final List<Card> cards;
    private int remaining;

    private Deck(List<Card> cards) {
        this.cards = cards;
        remaining = cards.size();
    }

    /** Fisher-Yates shuffle, with the last position drawn first. */
    public static Deck shuffled(int copies, RngService rng) {
        Objects.requireNonNull(rng, "rng");
        if (copies < 1 || copies > 8) {
            throw new IllegalArgumentException("Deck count must be between 1 and 8");
        }

        List<Card> cards = new ArrayList<>(copies * STANDARD_CARDS.size());
        for (int copy = 0; copy < copies; copy++) {
            cards.addAll(STANDARD_CARDS);
        }
        for (int index = cards.size() - 1; index > 0; index--) {
            Collections.swap(cards, index, rng.nextInt(index + 1));
        }
        return new Deck(cards);
    }

    private static List<Card> standardCards() {
        List<Card> cards = new ArrayList<>(52);
        for (Card.Suit suit : Card.Suit.values()) {
            for (Card.Rank rank : Card.Rank.values()) {
                cards.add(new Card(rank, suit));
            }
        }
        return List.copyOf(cards);
    }

    public boolean isEmpty() {
        return remaining == 0;
    }

    public Card draw() {
        if (isEmpty()) {
            throw new IllegalStateException("No cards remain");
        }
        return cards.get(--remaining);
    }
}
