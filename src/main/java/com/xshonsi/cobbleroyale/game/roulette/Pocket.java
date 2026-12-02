package com.xshonsi.cobbleroyale.game.roulette;

public record Pocket(int number) {
    private static final int DOUBLE_ZERO_NUMBER = 37;
    public static final Pocket DOUBLE_ZERO = new Pocket(DOUBLE_ZERO_NUMBER);

    public enum Color {
        RED,
        BLACK,
        GREEN
    }

    public Pocket {
        if (number < 0 || number > DOUBLE_ZERO_NUMBER) {
            throw new IllegalArgumentException("Pocket must be between 0 and 36 or double zero");
        }
    }

    public String uiLabel() {
        return number == DOUBLE_ZERO_NUMBER ? "00" : Integer.toString(number);
    }

    public static Pocket fromLabel(String label) {
        if ("00".equals(label)) {
            return DOUBLE_ZERO;
        }
        Pocket pocket = new Pocket(Integer.parseInt(label));
        if (!pocket.uiLabel().equals(label)) {
            throw new IllegalArgumentException("Invalid pocket label: " + label);
        }
        return pocket;
    }

    public Color color() {
        return switch (number) {
            case 0, DOUBLE_ZERO_NUMBER -> Color.GREEN;
            case 1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36 -> Color.RED;
            default -> Color.BLACK;
        };
    }
}
