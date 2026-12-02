package com.xshonsi.cobbleroyale.game.roulette;

public enum BetType {
    STRAIGHT("straight", 1, 36),
    SPLIT("split", 2, 18),
    STREET("street", 3, 12),
    TRIO("trio", 3, 12),
    CORNER("corner", 4, 9),
    FIRST_FOUR("firstfour", 4, 9),
    SIX_LINE("sixline", 6, 6),
    OUTSIDE("outside", -1, -1);

    private final String prefix;
    private final int pocketCount;
    private final int totalMultiplier;

    BetType(String prefix, int pocketCount, int totalMultiplier) {
        this.prefix = prefix;
        this.pocketCount = pocketCount;
        this.totalMultiplier = totalMultiplier;
    }

    public String prefix() {
        return prefix;
    }

    public int pocketCount() {
        return pocketCount;
    }

    /** Total return including returned stake (e.g. 36 for 35:1 straight). Returns -1 for OUTSIDE (depends on group/even). */
    public int defaultTotalMultiplier() {
        return totalMultiplier;
    }

    public boolean isInside() {
        return this != OUTSIDE;
    }
}
