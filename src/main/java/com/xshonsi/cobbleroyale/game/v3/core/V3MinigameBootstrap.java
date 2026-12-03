package com.xshonsi.cobbleroyale.game.v3.core;

import com.xshonsi.cobbleroyale.game.v3.chuckaluck.ChuckALuckHandler;
import com.xshonsi.cobbleroyale.game.v3.coinflip.CoinFlipHandler;
import com.xshonsi.cobbleroyale.game.v3.hilo.HiLoHandler;
import com.xshonsi.cobbleroyale.game.v3.reddog.RedDogHandler;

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
        // Phase A
        MinigameRegistry.register(MinigameId.COIN_FLIP, CoinFlipHandler::new);
        MinigameRegistry.register(MinigameId.HILO, HiLoHandler::new);
        MinigameRegistry.register(MinigameId.CHUCK_A_LUCK, ChuckALuckHandler::new);
        MinigameRegistry.register(MinigameId.RED_DOG, RedDogHandler::new);
    }
}
