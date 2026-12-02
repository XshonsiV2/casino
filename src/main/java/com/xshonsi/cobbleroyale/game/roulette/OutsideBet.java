package com.xshonsi.cobbleroyale.game.roulette;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

public enum OutsideBet {
    RED,
    BLACK,
    ODD,
    EVEN,
    LOW,
    HIGH,
    FIRST_DOZEN,
    SECOND_DOZEN,
    THIRD_DOZEN,
    FIRST_COLUMN,
    SECOND_COLUMN,
    THIRD_COLUMN;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static OutsideBet fromId(String id) {
        for (OutsideBet bet : values()) {
            if (bet.id().equals(id)) {
                return bet;
            }
        }
        throw new IllegalArgumentException("Invalid outside bet: " + id);
    }

    public boolean matches(Pocket pocket) {
        int number = pocket.number();
        if (pocket.color() == Pocket.Color.GREEN) {
            return false;
        }
        return switch (this) {
            case RED -> pocket.color() == Pocket.Color.RED;
            case BLACK -> pocket.color() == Pocket.Color.BLACK;
            case ODD -> number % 2 == 1;
            case EVEN -> number % 2 == 0;
            case LOW -> number <= 18;
            case HIGH -> number >= 19;
            case FIRST_DOZEN -> number <= 12;
            case SECOND_DOZEN -> number >= 13 && number <= 24;
            case THIRD_DOZEN -> number >= 25;
            case FIRST_COLUMN -> number % 3 == 1;
            case SECOND_COLUMN -> number % 3 == 2;
            case THIRD_COLUMN -> number % 3 == 0;
        };
    }

    public boolean isDozenOrColumn() {
        return switch (this) {
            case FIRST_DOZEN, SECOND_DOZEN, THIRD_DOZEN, FIRST_COLUMN, SECOND_COLUMN, THIRD_COLUMN -> true;
            case RED, BLACK, ODD, EVEN, LOW, HIGH -> false;
        };
    }

    public List<Pocket> pockets() {
        return IntStream.rangeClosed(1, 36)
                .mapToObj(Pocket::new)
                .filter(this::matches)
                .toList();
    }
}
