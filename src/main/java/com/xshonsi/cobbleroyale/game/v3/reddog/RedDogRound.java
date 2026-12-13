package com.xshonsi.cobbleroyale.game.v3.reddog;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.Deck;
import com.xshonsi.cobbleroyale.game.common.RngService;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

/**
 * Pure domain engine for Red Dog · Scarlet Hound (banking variant, Pagat reference).
 * Rules (ratified in RULES_V3.md):
 * - Single 52-card deck, Ace-High (2=2 .. K=13, A=14).
 * - Two boundary cards are dealt and ordered (low <= high).
 * - Equal ranks (pair): player explicitly draws 3rd card; matching rank -> PAIR_TRIPLE (+50 pts), else PAIR_PUSH (0 pts).
 * - Consecutive ranks (high - low == 1): immediate CONSECUTIVE_PUSH (0 pts).
 * - Positive spread (high - low - 1 >= 1): player chooses draw_third or pass (0 pts).
 *   Strictly between (low < third < high) wins tiered bounded points: spread 1->+40, 2->+30, 3->+20, >=4->+10.
 */
public final class RedDogRound {
    public enum Outcome {
        CONSECUTIVE_PUSH("consecutive_push"),
        PAIR_TRIPLE("pair_triple"),
        PAIR_PUSH("pair_push"),
        IN_SPREAD("in_spread"),
        OUT_OF_SPREAD("out_of_spread"),
        PASSED("passed");

        private final String id;

        Outcome(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    private final Deque<Card> deck = new ArrayDeque<>();
    private final Card lowCard;
    private final Card highCard;
    private final int spread;
    private final boolean pair;
    private Card thirdCard;
    private Outcome outcome;
    private int roundPoints;
    private boolean finished;

    public RedDogRound(RngService rng) {
        Deck shuffled = Deck.shuffled(1, Objects.requireNonNull(rng, "rng"));
        for (int i = 0; i < 3; i++) {
            deck.addLast(shuffled.draw());
        }
        Card first = deck.removeFirst();
        Card second = deck.removeFirst();
        if (first.rank().highValue() <= second.rank().highValue()) {
            this.lowCard = first;
            this.highCard = second;
        } else {
            this.lowCard = second;
            this.highCard = first;
        }
        int diff = highCard.rank().highValue() - lowCard.rank().highValue();
        this.pair = diff == 0;
        this.spread = Math.max(0, diff - 1);
        if (diff == 1) {
            this.outcome = Outcome.CONSECUTIVE_PUSH;
            this.roundPoints = 0;
            this.finished = true;
        }
    }

    /** Package-private deterministic constructor for unit tests. */
    RedDogRound(List<Card> orderedThreeCards) {
        Objects.requireNonNull(orderedThreeCards, "orderedThreeCards");
        if (orderedThreeCards.size() < 3) {
            throw new IllegalArgumentException("Red Dog requires at least 3 cards");
        }
        deck.addAll(orderedThreeCards);
        Card first = deck.removeFirst();
        Card second = deck.removeFirst();
        if (first.rank().highValue() <= second.rank().highValue()) {
            this.lowCard = first;
            this.highCard = second;
        } else {
            this.lowCard = second;
            this.highCard = first;
        }
        int diff = highCard.rank().highValue() - lowCard.rank().highValue();
        this.pair = diff == 0;
        this.spread = Math.max(0, diff - 1);
        if (diff == 1) {
            this.outcome = Outcome.CONSECUTIVE_PUSH;
            this.roundPoints = 0;
            this.finished = true;
        }
    }

    public Outcome drawThird() {
        if (finished) {
            throw new IllegalStateException("Red Dog round is already finished");
        }
        thirdCard = deck.removeFirst();
        int val = thirdCard.rank().highValue();
        if (pair) {
            if (val == lowCard.rank().highValue()) {
                outcome = Outcome.PAIR_TRIPLE;
                roundPoints = 50;
            } else {
                outcome = Outcome.PAIR_PUSH;
                roundPoints = 0;
            }
        } else if (val > lowCard.rank().highValue() && val < highCard.rank().highValue()) {
            outcome = Outcome.IN_SPREAD;
            roundPoints = pointsForSpread(spread);
        } else {
            outcome = Outcome.OUT_OF_SPREAD;
            roundPoints = 0;
        }
        finished = true;
        return outcome;
    }

    public Outcome pass() {
        if (finished) {
            throw new IllegalStateException("Red Dog round is already finished");
        }
        if (pair) {
            throw new IllegalArgumentException("Red Dog requires drawing a third card for a pair");
        }
        outcome = Outcome.PASSED;
        roundPoints = 0;
        finished = true;
        return outcome;
    }

    public int grossPermille(boolean raised) {
        int grossUnits = switch (outcome) {
            case CONSECUTIVE_PUSH, PAIR_PUSH -> 1;
            case PAIR_TRIPLE -> 12;
            case IN_SPREAD -> switch (spread) {
                case 1 -> 6;
                case 2 -> 5;
                case 3 -> 3;
                default -> 2;
            };
            case OUT_OF_SPREAD, PASSED -> 0;
        };
        return (raised ? grossUnits * 2 : grossUnits + 1) * 1_000;
    }

    public static int pointsForSpread(int spread) {
        return switch (spread) {
            case 1 -> 40;
            case 2 -> 30;
            case 3 -> 20;
            default -> spread >= 4 ? 10 : 0;
        };
    }

    public Card lowCard() {
        return lowCard;
    }

    public Card highCard() {
        return highCard;
    }

    public Card thirdCard() {
        return thirdCard;
    }

    public int spread() {
        return spread;
    }

    public boolean isPair() {
        return pair;
    }

    public Outcome outcome() {
        return outcome;
    }

    public int roundPoints() {
        return roundPoints;
    }

    public boolean finished() {
        return finished;
    }
}
