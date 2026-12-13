package com.xshonsi.cobbleroyale.game.roulette;

public record RouletteRules(boolean doubleZero, int straightMultiplier, int outsideMultiplier, int groupMultiplier) {
    public static final int MAX_MULTIPLIER = 10_000;

    public RouletteRules {
        if (straightMultiplier < 1 || outsideMultiplier < 1 || groupMultiplier < 1
                || straightMultiplier > MAX_MULTIPLIER
                || outsideMultiplier > MAX_MULTIPLIER
                || groupMultiplier > MAX_MULTIPLIER) {
            throw new IllegalArgumentException("Roulette payout multipliers must be between 1 and " + MAX_MULTIPLIER);
        }
    }

    public int pocketCount() {
        return doubleZero ? 38 : 37;
    }

    public boolean hasHouseEdge() {
        return Math.max(straightMultiplier, Math.max(18 * outsideMultiplier, 12 * groupMultiplier)) < pocketCount();
    }

    public static RouletteRules european() {
        return new RouletteRules(false, 36, 2, 3);
    }

    public static RouletteRules american() {
        return new RouletteRules(true, 36, 2, 3);
    }
}
