package com.xshonsi.cobbleroyale.client.ui.theme;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import net.minecraft.resources.ResourceLocation;

/**
 * Distinct Phase 7 Art Déco Pokémon Luxury terminal themes for the five CobbleDollars classics:
 * - Slots: Pokédex Royale (Midnight Crimson-Plum + Poké Ball Red + Brushed Gold)
 * - Blackjack: Luxury Trainer Club (Deep Mahogany + Emerald Velvet + Gold)
 * - Texas Hold'em: Elite Four Poker Lounge (Midnight Royal Navy + Tournament Emerald + Gold)
 * - European Roulette: Poké Ball Royal Wheel (Regal Crimson + Classic Emerald + Gold)
 * - American Roulette: Ultra Ball Royal Wheel (Obsidian Black + Luminous Gold)
 */
public enum GameTheme {
    SLOTS(GameKind.SLOTS, 0xFF1D132B, 0xFF281838, 0xFF231533, 0xFFD9A648, 0xFFF5D06A, 0xFFD63244, 0xFF7B233B,
            CobbleRoyale.id("textures/gui/felt_slots.png")),
    BLACKJACK(GameKind.BLACKJACK, 0xFF191523, 0xFF241D2E, 0xFF124D34, 0xFFD09F42, 0xFFF5D06A, 0xFF8C5330, 0xFF1D7448,
            CobbleRoyale.id("textures/gui/felt_blackjack.png")),
    POKER(GameKind.POKER, 0xFF12162C, 0xFF1A2040, 0xFF153E3B, 0xFFD0A044, 0xFFF5D06A, 0xFF5D4696, 0xFF6836A4,
            CobbleRoyale.id("textures/gui/felt_poker.png")),
    EUROPEAN_ROULETTE(GameKind.EUROPEAN_ROULETTE, 0xFF1F1322, 0xFF2D182C, 0xFF134E36, 0xFFD8A648, 0xFFF5D06A, 0xFFC93345, 0xFF8E2135,
            CobbleRoyale.id("textures/gui/felt_european_roulette.png")),
    AMERICAN_ROULETTE(GameKind.AMERICAN_ROULETTE, 0xFF121218, 0xFF1C1B24, 0xFF241A24, 0xFFE8BE4E, 0xFFFFDE7A, 0xFFB0842A, 0xFF9E7022,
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
