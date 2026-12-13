package com.xshonsi.cobbleroyale.game.v3.hilo;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.Deck;
import com.xshonsi.cobbleroyale.game.common.RngService;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Pure domain engine for Hi-Lo · Crown Duel.
 * Rules (ratified in RULES_V3.md):
 * - Single 52-card server deck, Ace-High (2=2 .. K=13, A=14).
 * - Each comparison requires an explicit player guess (higher | lower) or voluntary finish.
 * - Tie (equal rank) is a neutral push: 0 point delta, round continues with currentCard = nextCard.
 * - Correct guess awards flat +10 round points (capped at 200, no exponential/loss-chasing multipliers).
 * - Wrong guess ends the round with 0 finalized round points; voluntary finish or deck exhaustion locks accumulated points.
 */
public final class HiLoRound {
    public static final int POINTS_PER_CORRECT = 10;
    public static final int MAX_ROUND_POINTS = 200;

    public enum DirectionGuess {
        HIGHER("higher"),
        LOWER("lower");

        private final String id;

        DirectionGuess(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public static DirectionGuess parse(String raw) {
            if (raw == null) {
                throw new IllegalArgumentException("Hi-Lo guess is required");
            }
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "higher" -> HIGHER;
                case "lower" -> LOWER;
                default -> throw new IllegalArgumentException("Invalid Hi-Lo guess: " + raw);
            };
        }
    }

    public enum StepOutcome {
        CORRECT("correct"),
        TIE("tie"),
        MISS("miss"),
        FINISHED("finished"),
        DECK_EXHAUSTED("deck_exhausted");

        private final String id;

        StepOutcome(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    private final Deque<Card> deck = new ArrayDeque<>();
    private final int[] exposedRanks = new int[15];
    private int fairGrossPermille = 1_000;
    private Card currentCard;
    private Card previousCard;
    private int streak;
    private int accumulatedPoints;
    private int finalizedPoints;
    private StepOutcome lastOutcome;
    private boolean finished;

    public HiLoRound(RngService rng) {
        Deck shuffled = Deck.shuffled(1, Objects.requireNonNull(rng, "rng"));
        while (!shuffled.isEmpty()) {
            deck.addLast(shuffled.draw());
        }
        this.currentCard = deck.removeFirst();
        exposedRanks[currentCard.rank().highValue()]++;
    }

    /** Package-private deterministic constructor for unit tests (index 0 drawn first). */
    HiLoRound(List<Card> orderedCards) {
        Objects.requireNonNull(orderedCards, "orderedCards");
        if (orderedCards.isEmpty()) {
            throw new IllegalArgumentException("Hi-Lo requires at least one card");
        }
        deck.addAll(orderedCards);
        this.currentCard = deck.removeFirst();
        exposedRanks[currentCard.rank().highValue()]++;
        if (deck.isEmpty()) {
            this.finished = true;
            this.lastOutcome = StepOutcome.DECK_EXHAUSTED;
        }
    }

    public StepOutcome guess(DirectionGuess guess) {
        Objects.requireNonNull(guess, "guess");
        if (finished) {
            throw new IllegalStateException("Hi-Lo round is already finished");
        }
        if (deck.isEmpty()) {
            finishWithOutcome(StepOutcome.DECK_EXHAUSTED, accumulatedPoints);
            return lastOutcome;
        }
        Card next = deck.removeFirst();
        int cmp = Integer.compare(next.rank().highValue(), currentCard.rank().highValue());
        previousCard = currentCard;
        currentCard = next;
        exposedRanks[next.rank().highValue()]++;

        if (cmp == 0) {
            lastOutcome = StepOutcome.TIE;
            if (deck.isEmpty()) {
                finishWithOutcome(StepOutcome.DECK_EXHAUSTED, accumulatedPoints);
            }
            return lastOutcome;
        }
        boolean correct = (guess == DirectionGuess.HIGHER && cmp > 0)
                || (guess == DirectionGuess.LOWER && cmp < 0);
        if (!correct) {
            finishWithOutcome(StepOutcome.MISS, 0);
            return lastOutcome;
        }
        growReturn(guess, previousCard.rank().highValue(), next.rank().highValue());
        streak++;
        accumulatedPoints = Math.min(MAX_ROUND_POINTS, accumulatedPoints + POINTS_PER_CORRECT);
        lastOutcome = StepOutcome.CORRECT;
        if (deck.isEmpty()) {
            finishWithOutcome(StepOutcome.DECK_EXHAUSTED, accumulatedPoints);
        }
        return lastOutcome;
    }

    public record Odds(int higher, int lower, int tie) {
        public int grossIfCorrect(int fairGross, DirectionGuess direction) {
            int correct = direction == DirectionGuess.HIGHER ? higher : lower;
            return correct == 0 ? 0 : (int) Math.min(100_000L, (long) fairGross * (higher + lower) / correct);
        }
    }

    public Odds nextOdds() {
        return odds(currentCard.rank().highValue(), 0);
    }

    public int nextGrossPermille(DirectionGuess direction) {
        return nextOdds().grossIfCorrect(fairGrossPermille, direction) * 97 / 100;
    }

    private Odds odds(int reference, int restoreRank) {
        int lower = 0;
        int higher = 0;
        for (int rank = 2; rank <= 14; rank++) {
            // Exclude ties and restore the just-revealed card when pricing the decision.
            int unseen = Math.max(0, 4 - exposedRanks[rank] + (rank == restoreRank ? 1 : 0));
            if (rank < reference) {
                lower += unseen;
            } else if (rank > reference) {
                higher += unseen;
            }
        }
        return new Odds(higher, lower, 4 - exposedRanks[reference] + (reference == restoreRank ? 1 : 0));
    }

    private void growReturn(DirectionGuess guess, int reference, int revealed) {
        fairGrossPermille = odds(reference, revealed).grossIfCorrect(fairGrossPermille, guess);
    }

    public int grossPermille() {
        if (lastOutcome == StepOutcome.MISS) {
            return 0;
        }
        return streak == 0 ? 0 : fairGrossPermille * 97 / 100;
    }

    public int finishVoluntarily() {
        if (finished) {
            throw new IllegalStateException("Hi-Lo round is already finished");
        }
        finishWithOutcome(StepOutcome.FINISHED, accumulatedPoints);
        return finalizedPoints;
    }

    private void finishWithOutcome(StepOutcome outcome, int points) {
        this.finished = true;
        this.lastOutcome = outcome;
        this.finalizedPoints = points;
    }

    public Card currentCard() {
        return currentCard;
    }

    public Card previousCard() {
        return previousCard;
    }

    public int remainingCards() {
        return deck.size();
    }

    public int streak() {
        return streak;
    }

    public int currentPoints() {
        return finished ? finalizedPoints : accumulatedPoints;
    }

    public StepOutcome lastOutcome() {
        return lastOutcome;
    }

    public boolean finished() {
        return finished;
    }
}
