package com.xshonsi.cobbleroyale.client.ui.theme;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import net.minecraft.resources.ResourceLocation;

/** Regional terminal surfaces for the five CobbleDollars games. */
public enum GameTheme {
    SLOTS(GameKind.SLOTS, 0xFF253846, 0xFF2C495D, 0xFF29475B, 0xFF77B9BD, 0xFFF2A5A7, 0xFF65889D, 0xFF3C647F,
            CobbleRoyale.id("textures/gui/felt_slots.png")),
    BLACKJACK(GameKind.BLACKJACK, 0xFF293A35, 0xFF32473D, 0xFF2C5742, 0xFF89AD97, 0xFFFFBDC2, 0xFFA47B61, 0xFF3A694F,
            CobbleRoyale.id("textures/gui/felt_blackjack.png")),
    POKER(GameKind.POKER, 0xFF253143, 0xFF303E54, 0xFF303F55, 0xFF7A8CA5, 0xFFEBCB68, 0xFF667387, 0xFF3B5270,
            CobbleRoyale.id("textures/gui/felt_poker.png")),
    EUROPEAN_ROULETTE(GameKind.EUROPEAN_ROULETTE, 0xFF293944, 0xFF384953, 0xFF284849, 0xFFD7D1C5, 0xFFF1CAB9, 0xFF8EA8AD, 0xFF416465,
            CobbleRoyale.id("textures/gui/felt_european_roulette.png")),
    AMERICAN_ROULETTE(GameKind.AMERICAN_ROULETTE, 0xFF302F3A, 0xFF492F3B, 0xFF422E3B, 0xFFDCA7A3, 0xFFF2E6D1, 0xFF94696F, 0xFF6E3946,
            CobbleRoyale.id("textures/gui/felt_american_roulette.png"));

    public final GameKind game;
    public final int outerCase;
    public final int barSurface;
    public final int feltTint;
    public final int frameTrim;
    public final int accentGold;
    public final int secondaryTrim;
    public final int buttonFill;
    public final ResourceLocation feltTexture;

    GameTheme(GameKind game, int outerCase, int barSurface, int feltTint,
              int frameTrim, int accentGold, int secondaryTrim, int buttonFill, ResourceLocation feltTexture) {
        this.game = game;
        this.outerCase = outerCase;
        this.barSurface = barSurface;
        this.feltTint = feltTint;
        this.frameTrim = frameTrim;
        this.accentGold = accentGold;
        this.secondaryTrim = secondaryTrim;
        this.buttonFill = buttonFill;
        this.feltTexture = feltTexture;
    }

    public static GameTheme forGame(String gameId) {
        for (GameTheme theme : values()) {
            if (theme.game.id().equals(gameId)) {
                return theme;
            }
        }
        return SLOTS;
    }

    public static GameTheme forGame(GameKind kind) {
        for (GameTheme theme : values()) {
            if (theme.game == kind) {
                return theme;
            }
        }
        return SLOTS;
    }

    public boolean isRoulette() {
        return this == EUROPEAN_ROULETTE || this == AMERICAN_ROULETTE;
    }

    public boolean isAmericanRoulette() {
        return this == AMERICAN_ROULETTE;
    }
}
