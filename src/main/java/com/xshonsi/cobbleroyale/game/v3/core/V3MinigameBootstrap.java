package com.xshonsi.cobbleroyale.game.v3.core;

/**
 * Registers all implemented Grand V3 minigame handlers into {@link MinigameRegistry}.
 */
public final class V3MinigameBootstrap {
    private static boolean initialized;

    private V3MinigameBootstrap() {}

    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        // Phase A, B, C registrations added as each vertical is implemented.
    }
}
