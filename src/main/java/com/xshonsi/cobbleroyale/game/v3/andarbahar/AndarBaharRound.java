package com.xshonsi.cobbleroyale.game.v3.andarbahar;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.Deck;
import com.xshonsi.cobbleroyale.game.common.RngService;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Pure domain engine for Andar Bahar · Twin Palaces.
 * Rules (ratified in RULES_V3.md):
 * - Single 52-card server deck; first card is the face-up reference jokerCard.
 * - Starting side: black joker (CLUBS, SPADES) starts on ANDAR; red joker (HEARTS, DIAMONDS) starts on BAHAR.
 * - Cards are revealed progressively via {@link #revealNext()}, strictly alternating sides until rank matches jokerCard.
 * - Only already-revealed cards are exposed by getters; future deck order is never leaked.
 * - If a custom/short deck empties with no rank match, round concludes cleanly as DECK_EXHAUSTED (0 points).
 */
public final class AndarBaharRound {
    // A winner on the first tray is more likely; the reference card is public before bets close.
    public static final int FIRST_TRAY_GROSS_PERMILLE = 1_850;
    public static final int SECOND_TRAY_GROSS_PERMILLE = 2_000;

    public static final int WIN_POINTS = 15;

    public static int winningGrossPermille(boolean firstTray) {
        return firstTray ? FIRST_TRAY_GROSS_PERMILLE : SECOND_TRAY_GROSS_PERMILLE;
    }

    public enum Side {
        ANDAR("andar", 0),
        BAHAR("bahar", 1);

        private final String id;
        private final int visualCode;

        Side(String id, int visualCode) {
            this.id = id;
            this.visualCode = visualCode;
        }

        public String id() {
            return id;
        }

        public int visualCode() {
            return visualCode;
        }

        public Side opposite() {
            return this == ANDAR ? BAHAR : ANDAR;
        }

        public static Side parse(String raw) {
            if (raw == null) {
                throw new IllegalArgumentException("Andar Bahar side is required");
            }
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "andar" -> ANDAR;
                case "bahar" -> BAHAR;
                default -> throw new IllegalArgumentException("Invalid Andar Bahar side: " + raw);
            };
        }
    }

    public record DealtStep(Side side, Card card, boolean matched) {}

    private final Deque<Card> hiddenDeck = new ArrayDeque<>();
    private final Card jokerCard;
    private final Side startingSide;
    private final List<DealtStep> revealedSteps = new ArrayList<>();
    private Side nextSide;
    private Side matchedSide;
    private boolean deckExhausted;
    private boolean finished;

    public AndarBaharRound(RngService rng) {
        Deck shuffled = Deck.shuffled(1, Objects.requireNonNull(rng, "rng"));
        while (!shuffled.isEmpty()) {
            hiddenDeck.addLast(shuffled.draw());
        }
        this.jokerCard = hiddenDeck.removeFirst();
        this.startingSide = startingSideFor(jokerCard);
        this.nextSide = this.startingSide;
    }

    /** Package-private deterministic constructor for unit tests (index 0 = jokerCard). */
    AndarBaharRound(List<Card> orderedCards) {
        Objects.requireNonNull(orderedCards, "orderedCards");
        if (orderedCards.isEmpty()) {
            throw new IllegalArgumentException("Andar Bahar requires at least a reference card");
        }
        hiddenDeck.addAll(orderedCards);
        this.jokerCard = hiddenDeck.removeFirst();
        this.startingSide = startingSideFor(jokerCard);
        this.nextSide = this.startingSide;
    }

    public static Side startingSideFor(Card joker) {
        return (joker.suit() == Card.Suit.CLUBS || joker.suit() == Card.Suit.SPADES)
                ? Side.ANDAR : Side.BAHAR;
    }

    /** Reveals exactly one card to the current alternating wing. Returns null if already finished or deck empty. */
    public DealtStep revealNext() {
        if (finished) {
            return null;
        }
        if (hiddenDeck.isEmpty()) {
            deckExhausted = true;
            finished = true;
            return null;
        }
        Card drawn = hiddenDeck.removeFirst();
        Side side = nextSide;
        boolean matched = drawn.rank() == jokerCard.rank();
        DealtStep step = new DealtStep(side, drawn, matched);
        revealedSteps.add(step);
        if (matched) {
            matchedSide = side;
            finished = true;
        } else if (hiddenDeck.isEmpty()) {
            deckExhausted = true;
            finished = true;
        } else {
            nextSide = side.opposite();
        }
        return step;
    }

    public void revealAll() {
        while (!finished) {
            revealNext();
        }
    }

    public Card jokerCard() {
        return jokerCard;
    }

    public Side startingSide() {
        return startingSide;
    }

    public List<DealtStep> revealedSteps() {
        return List.copyOf(revealedSteps);
    }

    public int andarCount() {
        int count = 0;
        for (DealtStep step : revealedSteps) {
            if (step.side() == Side.ANDAR) {
                count++;
            }
        }
        return count;
    }

    public int baharCount() {
        int count = 0;
        for (DealtStep step : revealedSteps) {
            if (step.side() == Side.BAHAR) {
                count++;
            }
        }
        return count;
    }

    public Side matchedSide() {
        return matchedSide;
    }

    public boolean deckExhausted() {
        return deckExhausted;
    }

    public boolean finished() {
        return finished;
    }

    public int pointsFor(Side chosen) {
        if (!finished || matchedSide == null || chosen == null) {
            return 0;
        }
        return chosen == matchedSide ? WIN_POINTS : 0;
    }
}
