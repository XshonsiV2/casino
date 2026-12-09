package com.xshonsi.cobbleroyale.config;

/**
 * Explicit administrative intent for Grand V3 minigame funding in {@link CasinoConfig} schema 7+.
 * Replaces the legacy ambiguity where an absent key in {@code minigameWagers} could mean either
 * explicit practice mode, a partial allowlist, or an incomplete historical configuration.
 */
public enum MinigameFundingPolicy {
    /**
     * All 12 canonical Grand V3 minigames are funded with CobbleDollars by default
     * (100 CD each, 1000 CD for Omaha, adapted to configured wager bounds).
     * Missing keys never degrade silently to practice mode.
     */
    DEFAULT_FUNDED,

    /**
     * Administrative per-game configuration: listed canonical minigames use their configured
     * CobbleDollars wagers while unlisted minigames remain in explicit practice mode with a
     * startup warning listing unfunded IDs.
     */
    CUSTOM,

    /**
     * Explicit practice-only mode for all 12 Grand V3 minigames (no CobbleDollars wagers).
     */
    PRACTICE
}
