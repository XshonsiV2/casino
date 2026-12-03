package com.xshonsi.cobbleroyale.ai;

/**
 * Verifiable behavioral profiles for Texas Hold'em AI opponents.
 * All profiles share the exact same public+private visibility rules (zero hidden advantage);
 * differences come strictly from documented thresholds, aggression, and equity estimation.
 */
public enum AiProfile {
    BEGINNER("beginner", 0.22, 0.84, 0.02, 0.14, 0),
    CONSERVATIVE("conservative", 0.44, 0.82, 0.03, 0.04, 0),
    BALANCED("balanced", 0.34, 0.72, 0.08, 0.08, 0),
    UNPREDICTABLE("unpredictable", 0.24, 0.60, 0.22, 0.14, 0),
    ADVANCED("advanced", 0.36, 0.68, 0.12, 0.05, 40);

    private final String id;
    private final double callMargin;
    private final double raiseThreshold;
    private final double bluffRate;
    private final double noiseAmplitude;
    private final int equityRollouts;

    AiProfile(String id, double callMargin, double raiseThreshold, double bluffRate,
              double noiseAmplitude, int equityRollouts) {
        this.id = id;
        this.callMargin = callMargin;
        this.raiseThreshold = raiseThreshold;
        this.bluffRate = bluffRate;
        this.noiseAmplitude = noiseAmplitude;
        this.equityRollouts = equityRollouts;
    }

    public String id() { return id; }
    public double callMargin() { return callMargin; }
    public double raiseThreshold() { return raiseThreshold; }
    public double bluffRate() { return bluffRate; }
    public double noiseAmplitude() { return noiseAmplitude; }
    public int equityRollouts() { return equityRollouts; }

    public AiProfile next() {
        AiProfile[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public static AiProfile fromId(String id) {
        if (id != null) {
            for (AiProfile profile : values()) {
                if (profile.id.equalsIgnoreCase(id) || profile.name().equalsIgnoreCase(id)) {
                    return profile;
                }
            }
        }
        return BALANCED;
    }
}
