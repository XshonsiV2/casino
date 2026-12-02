package com.xshonsi.cobbleroyale.game.roulette;

public record RouletteRules(boolean doubleZero, int straightMultiplier, int outsideMultiplier, int groupMultiplier) {
    public RouletteRules {
        if (straightMultiplier < 1 || outsideMultiplier < 1 || groupMultiplier < 1) {
            throw new IllegalArgumentException("Roulette payout multipliers must be positive");
        }
    }

    public static RouletteRules european() {
        return new RouletteRules(false, 36, 2, 3);
    }

    public static RouletteRules american() {
        return new RouletteRules(true, 36, 2, 3);
    }
}
