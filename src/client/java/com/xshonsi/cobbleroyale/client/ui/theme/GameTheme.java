package com.xshonsi.cobbleroyale.client.ui.theme;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import net.minecraft.resources.ResourceLocation;

/**
 * Per-game visual identity tokens matching the Cobble Royale specification:
 * - Slots: Obsidian, dark purple, bright gold.
 * - Blackjack: Classic emerald felt, ivory, warm walnut wood.
 * - Poker: Dark emerald, aged bronze, obsidian.
 * - European Roulette: Elegant emerald felt, dark mahogany wood, antique gold.
 * - American Roulette: Deep burgundy, charcoal black, bright gold.
 */
public enum GameTheme {
    SLOTS(
            GameKind.SLOTS,
            2,
            RoyalePalette.OBSIDIAN,
            RoyalePalette.SLOTS_PLUM_DARK,
            RoyalePalette.SLOTS_PLUM_MID,
            RoyalePalette.ANTIQUE_GOLD,
            RoyalePalette.BRIGHT_GOLD,
            RoyalePalette.SLOTS_PLUM_TRIM,
            0xFFD08228,
            CobbleRoyale.id("textures/gui/felt_slots.png")
    ),
    BLACKJACK(
            GameKind.BLACKJACK,
            0,
            RoyalePalette.WALNUT_DARK,
            RoyalePalette.CHARCOAL,
            RoyalePalette.FELT_GREEN,
            RoyalePalette.WALNUT_TRIM,
            RoyalePalette.IVORY,
            RoyalePalette.ANTIQUE_GOLD,
            RoyalePalette.POSITIVE_BG,
            CobbleRoyale.id("textures/gui/felt_blackjack.png")
    ),
    POKER(
            GameKind.POKER,
            1,
            RoyalePalette.OBSIDIAN,
            RoyalePalette.CHARCOAL,
            RoyalePalette.DARK_EMERALD,
            RoyalePalette.BRONZE_BRIGHT,
            RoyalePalette.BRIGHT_GOLD,
            RoyalePalette.BRONZE_DARK,
            0xFF1F5A45,
            CobbleRoyale.id("textures/gui/felt_poker.png")
    ),
    EUROPEAN_ROULETTE(
            GameKind.EUROPEAN_ROULETTE,
            0,
            RoyalePalette.MAHOGANY_DARK,
            RoyalePalette.CHARCOAL,
            RoyalePalette.DARK_EMERALD,
            RoyalePalette.MAHOGANY_TRIM,
            RoyalePalette.ANTIQUE_GOLD,
            RoyalePalette.FELT_GREEN,
            0xFF1D6249,
            CobbleRoyale.id("textures/gui/felt_european_roulette.png")
    ),
    AMERICAN_ROULETTE(
            GameKind.AMERICAN_ROULETTE,
            2,
            RoyalePalette.OBSIDIAN,
            RoyalePalette.BURGUNDY_DEEP,
            RoyalePalette.BURGUNDY,
            RoyalePalette.ANTIQUE_GOLD,
            RoyalePalette.BRIGHT_GOLD,
            0xFF8C2E4B,
            RoyalePalette.BURGUNDY,
            CobbleRoyale.id("textures/gui/felt_american_roulette.png")
    );

    public final GameKind game;
    public final int emblemIndex;
    public final int outerCase;
    public final int barSurface;
    public final int feltTint;
    public final int frameTrim;
    public final int accentGold;
    public final int secondaryTrim;
    public final int buttonFill;
    public final ResourceLocation feltTexture;

    GameTheme(GameKind game, int emblemIndex, int outerCase, int barSurface, int feltTint,
              int frameTrim, int accentGold, int secondaryTrim, int buttonFill, ResourceLocation feltTexture) {
        this.game = game;
        this.emblemIndex = emblemIndex;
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
