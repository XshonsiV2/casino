package com.xshonsi.cobbleroyale.game.v3.boule;

import java.util.List;
import java.util.Locale;

/**
 * Authentic 9-sector French Boule wheel domain (numbers 1..9 ONLY — never reuses Roulette Pocket).
 * Number 5 is Gold (neutral house sector) and loses all outside zones (red, black, odd, even, low, high).
 */
public enum BouleSector {
    ONE(1, Color.RED, 0),
    FOUR(4, Color.BLACK, 1),
    SEVEN(7, Color.BLACK, 2),
    TWO(2, Color.BLACK, 3),
    FIVE(5, Color.GOLD, 4),
    EIGHT(8, Color.RED, 5),
    THREE(3, Color.RED, 6),
    SIX(6, Color.RED, 7),
    NINE(9, Color.BLACK, 8);

    public enum Color {
        RED("red"),
        BLACK("black"),
        GOLD("gold");

        private final String id;

        Color(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    public static final List<BouleSector> WHEEL_ORDER = List.of(
            ONE, FOUR, SEVEN, TWO, FIVE, EIGHT, THREE, SIX, NINE
    );
    public static final String WHEEL_ORDER_CSV = "1,4,7,2,5,8,3,6,9";

    private static final BouleSector[] BY_NUMBER = new BouleSector[10];

    static {
        for (BouleSector sector : values()) {
            BY_NUMBER[sector.number] = sector;
        }
    }

    private final int number;
    private final Color color;
    private final int wheelIndex;

    BouleSector(int number, Color color, int wheelIndex) {
        this.number = number;
        this.color = color;
        this.wheelIndex = wheelIndex;
    }

    public int number() {
        return number;
    }

    public Color color() {
        return color;
    }

    public int wheelIndex() {
        return wheelIndex;
    }

    public boolean isGoldFive() {
        return number == 5;
    }

    public boolean isRed() {
        return color == Color.RED;
    }

    public boolean isBlack() {
        return color == Color.BLACK;
    }

    public boolean isOdd() {
        return !isGoldFive() && (number % 2 == 1);
    }

    public boolean isEven() {
        return !isGoldFive() && (number % 2 == 0);
    }

    public boolean isLow() {
        return number >= 1 && number <= 4;
    }

    public boolean isHigh() {
        return number >= 6 && number <= 9;
    }

    public static BouleSector ofNumber(int number) {
        if (number < 1 || number > 9) {
            throw new IllegalArgumentException("Boule sector must be 1..9, got: " + number);
        }
        return BY_NUMBER[number];
    }

    public static BouleSector atWheelIndex(int index) {
        if (index < 0 || index >= WHEEL_ORDER.size()) {
            throw new IllegalArgumentException("Boule wheel index must be 0..8, got: " + index);
        }
        return WHEEL_ORDER.get(index);
    }

    public static BouleSector parseNumberString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Boule number is required");
        }
        try {
            return ofNumber(Integer.parseInt(raw.trim().toLowerCase(Locale.ROOT)));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid Boule number: " + raw);
        }
    }
}
