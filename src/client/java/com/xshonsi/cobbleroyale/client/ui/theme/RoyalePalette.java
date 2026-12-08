package com.xshonsi.cobbleroyale.client.ui.theme;

/**
 * Global Cobble Royale V4.3 Phase 7 Art Déco Pokémon Luxury palette and semantic tokens.
 * Master identity: Midnight Royal Navy, Obsidian Plum, Brushed Art Déco Gold, Crisp Ivory,
 * and Poké Ball Crimson, with rich secondary game accents.
 */
public final class RoyalePalette {
    // Master Phase 7 Art Déco Pokémon Luxury palette
    public static final int OBSIDIAN = 0xFF0B0D1A;
    public static final int CHARCOAL = 0xFF171830;
    public static final int MIDNIGHT_NAVY = 0xFF111428;
    public static final int PLUM_PANEL = 0xFF1F1736;
    public static final int DARK_EMERALD = 0xFF0E3E2B;
    public static final int FELT_GREEN = 0xFF176342;
    public static final int ANTIQUE_GOLD = 0xFFC9973A;
    public static final int BRIGHT_GOLD = 0xFFF5D06A;
    public static final int IVORY = 0xFFF8F2E4;
    public static final int BURGUNDY = 0xFF741A32;
    public static final int POKE_CRIMSON = 0xFFD63244;

    // Supporting material tones (noble woods, brushed gold/bronze, royal plum, obsidian)
    public static final int WALNUT_DARK = 0xFF331D15;
    public static final int WALNUT_TRIM = 0xFF7A4B2E;
    public static final int MAHOGANY_DARK = 0xFF3A181B;
    public static final int MAHOGANY_TRIM = 0xFF8C4634;
    public static final int BRONZE_DARK = 0xFF66441E;
    public static final int BRONZE_BRIGHT = 0xFFD19A42;
    public static final int SLOTS_PLUM_DARK = 0xFF1A112A;
    public static final int SLOTS_PLUM_MID = 0xFF2D1B46;
    public static final int SLOTS_PLUM_TRIM = 0xFF8E52C4;
    public static final int BURGUNDY_DEEP = 0xFF3B101F;

    // Functional typography & surface tokens
    public static final int TEXT_PRIMARY = IVORY;
    public static final int TEXT_MUTED = 0xFFC8C2D6;
    public static final int TEXT_DARK = 0xFF121222;
    public static final int SURFACE_WELL = 0xFF0E1022;
    public static final int SURFACE_DISABLED = 0xFF282B3E;
    public static final int BORDER_DISABLED = 0xFF52566E;

    // Semantic action & feedback palette (matching Phase 7 Concept Sheets 3 & 4)
    public static final int POSITIVE = 0xFF4EE08A;
    public static final int POSITIVE_BG = 0xFF196E45;
    public static final int WARNING = BRIGHT_GOLD;
    public static final int DANGER = 0xFFFF5E6E;
    public static final int DANGER_BG = 0xFF8E2135;
    public static final int INFO_ACCENT = 0xFF5AD4FF;
    public static final int INFO_BG = 0xFF1E4470;
    public static final int ACTION_PRIMARY = 0xFFBC8628;
    public static final int ACTION_PURPLE = 0xFF6836A4;
    public static final int ACTION_EMERALD = 0xFF1D7448;
    public static final int ACTION_CRIMSON = 0xFF9C2438;
    public static final int SCRIM = 0xC4070812;
    public static final int DROP_SHADOW = 0xB804050C;

    private RoyalePalette() {}

    public static int withAlpha(int argb, int alpha) {
        return (Math.clamp(alpha, 0, 255) << 24) | (argb & 0x00FFFFFF);
    }

    public static int mix(int from, int to, float factor) {
        float t = Math.clamp(factor, 0.0F, 1.0F);
        int a1 = (from >>> 24) & 0xFF;
        int r1 = (from >>> 16) & 0xFF;
        int g1 = (from >>> 8) & 0xFF;
        int b1 = from & 0xFF;
        int a2 = (to >>> 24) & 0xFF;
        int r2 = (to >>> 16) & 0xFF;
        int g2 = (to >>> 8) & 0xFF;
        int b2 = to & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * t);
        int r = Math.round(r1 + (r2 - r1) * t);
        int g = Math.round(g1 + (g2 - g1) * t);
        int b = Math.round(b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int brighten(int argb, float amount) {
        return mix(argb, 0xFFFFFFFF, amount);
    }

    public static int darken(int argb, float amount) {
        return mix(argb, OBSIDIAN, amount);
    }
}
