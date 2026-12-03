package com.xshonsi.cobbleroyale.game.v3.core;

import com.xshonsi.cobbleroyale.game.v3.andarbahar.AndarBaharHandler;
import com.xshonsi.cobbleroyale.game.v3.boule.BouleHandler;
import com.xshonsi.cobbleroyale.game.v3.chuckaluck.ChuckALuckHandler;
import com.xshonsi.cobbleroyale.game.v3.coinflip.CoinFlipHandler;
import com.xshonsi.cobbleroyale.game.v3.crash.CrashHandler;
import com.xshonsi.cobbleroyale.game.v3.fantan.FanTanHandler;
import com.xshonsi.cobbleroyale.game.v3.hilo.HiLoHandler;
import com.xshonsi.cobbleroyale.game.v3.limbo.LimboHandler;
import com.xshonsi.cobbleroyale.game.v3.mines.MinesHandler;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaHandler;
import com.xshonsi.cobbleroyale.game.v3.reddog.RedDogHandler;
import com.xshonsi.cobbleroyale.game.v3.stud.StudHandler;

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
        // Phase B
        MinigameRegistry.register(MinigameId.FAN_TAN, FanTanHandler::new);
        MinigameRegistry.register(MinigameId.ANDAR_BAHAR, AndarBaharHandler::new);
        MinigameRegistry.register(MinigameId.BOULE, BouleHandler::new);
        MinigameRegistry.register(MinigameId.STUD, StudHandler::new);
        // Phase C
        MinigameRegistry.register(MinigameId.MINES, MinesHandler::new);
        MinigameRegistry.register(MinigameId.LIMBO, LimboHandler::new);
        MinigameRegistry.register(MinigameId.CRASH, CrashHandler::new);
        MinigameRegistry.register(MinigameId.OMAHA, OmahaHandler::new);
    }
}
