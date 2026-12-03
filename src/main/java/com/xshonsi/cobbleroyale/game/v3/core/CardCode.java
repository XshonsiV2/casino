package com.xshonsi.cobbleroyale.game.v3.core;

import com.xshonsi.cobbleroyale.game.cards.Card;

import java.util.Objects;

/**
 * Canonical string representation of playing cards for V3 protocol and JSON fixtures.
 * Avoids enum ordinals on the wire (e.g. "AS", "10H", "2C", "KD").
 */
public final class CardCode {
    private CardCode() {}

    public static String encode(Card card) {
        Objects.requireNonNull(card, "card");
        String rank = switch (card.rank()) {
            case TWO -> "2";
            case THREE -> "3";
            case FOUR -> "4";
            case FIVE -> "5";
            case SIX -> "6";
            case SEVEN -> "7";
            case EIGHT -> "8";
            case NINE -> "9";
            case TEN -> "10";
            case JACK -> "J";
            case QUEEN -> "Q";
            case KING -> "K";
            case ACE -> "A";
        };
        char suit = switch (card.suit()) {
            case CLUBS -> 'C';
            case DIAMONDS -> 'D';
            case HEARTS -> 'H';
            case SPADES -> 'S';
        };
        return rank + suit;
    }

    public static Card decode(String code) {
        if (code == null || code.length() < 2 || code.length() > 3) {
            throw new IllegalArgumentException("Invalid card code: " + code);
        }
        char suitChar = code.charAt(code.length() - 1);
        String rankStr = code.substring(0, code.length() - 1);
        Card.Suit suit = switch (suitChar) {
            case 'C' -> Card.Suit.CLUBS;
            case 'D' -> Card.Suit.DIAMONDS;
            case 'H' -> Card.Suit.HEARTS;
            case 'S' -> Card.Suit.SPADES;
            default -> throw new IllegalArgumentException("Invalid card suit in code: " + code);
        };
        Card.Rank rank = switch (rankStr) {
            case "2" -> Card.Rank.TWO;
            case "3" -> Card.Rank.THREE;
            case "4" -> Card.Rank.FOUR;
            case "5" -> Card.Rank.FIVE;
            case "6" -> Card.Rank.SIX;
            case "7" -> Card.Rank.SEVEN;
            case "8" -> Card.Rank.EIGHT;
            case "9" -> Card.Rank.NINE;
            case "10" -> Card.Rank.TEN;
            case "J" -> Card.Rank.JACK;
            case "Q" -> Card.Rank.QUEEN;
            case "K" -> Card.Rank.KING;
            case "A" -> Card.Rank.ACE;
            default -> throw new IllegalArgumentException("Invalid card rank in code: " + code);
        };
        return new Card(rank, suit);
    }

    public static String pretty(Card card) {
        Objects.requireNonNull(card, "card");
        String rank = switch (card.rank()) {
            case ACE -> "A";
            case KING -> "K";
            case QUEEN -> "Q";
            case JACK -> "J";
            default -> Integer.toString(card.rank().highValue());
        };
        String suit = switch (card.suit()) {
            case CLUBS -> "♣";
            case DIAMONDS -> "♦";
            case HEARTS -> "♥";
            case SPADES -> "♠";
        };
        return rank + suit;
    }
}
