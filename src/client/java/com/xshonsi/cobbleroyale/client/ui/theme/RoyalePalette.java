package com.xshonsi.cobbleroyale.client.ui.theme;

/**
 * Global Cobble Royale color palette and functional semantic tokens.
 * Every 2D interface draws from this single source of truth so all five games
 * share an unmistakable physical craft identity without looking like clones.
 */
public final class RoyalePalette {
    // Master brand palette
    public static final int OBSIDIAN = 0xFF101216;
    public static final int CHARCOAL = 0xFF191C22;
    public static final int DARK_EMERALD = 0xFF103E30;
    public static final int FELT_GREEN = 0xFF19533D;
    public static final int ANTIQUE_GOLD = 0xFFC49A52;
    public static final int BRIGHT_GOLD = 0xFFE8C77A;
    public static final int IVORY = 0xFFF1E7D3;
    public static final int BURGUNDY = 0xFF641F35;

    // Supporting material tones (wood, bronze, violet obsidian, slate)
    public static final int WALNUT_DARK = 0xFF3A251B;
    public static final int WALNUT_TRIM = 0xFF6B4631;
    public static final int MAHOGANY_DARK = 0xFF341E1A;
    public static final int MAHOGANY_TRIM = 0xFF7B4A32;
    public static final int BRONZE_DARK = 0xFF563D24;
    public static final int BRONZE_BRIGHT = 0xFFA67947;
    public static final int SLOTS_PLUM_DARK = 0xFF1B1328;
    public static final int SLOTS_PLUM_MID = 0xFF2B1C42;
    public static final int SLOTS_PLUM_TRIM = 0xFF6E4A96;
    public static final int BURGUNDY_DEEP = 0xFF32111D;

    // Functional typography & state tokens
    public static final int TEXT_PRIMARY = IVORY;
    public static final int TEXT_MUTED = 0xFFB5AA98;
    public static final int TEXT_DARK = OBSIDIAN;
    public static final int SURFACE_WELL = 0xFF0C0E12;
    public static final int SURFACE_DISABLED = 0xFF2A2D36;
    public static final int BORDER_DISABLED = 0xFF454957;

    // Semantic feedback
    public static final int POSITIVE = 0xFF58C785;
    public static final int POSITIVE_BG = 0xFF174D36;
    public static final int WARNING = BRIGHT_GOLD;
    public static final int DANGER = 0xFFD95B6E;
    public static final int DANGER_BG = 0xFF6E2233;
    public static final int INFO_ACCENT = 0xFF5FA8D3;
    public static final int INFO_BG = 0xFF1F4263;
    public static final int ACTION_PRIMARY = 0xFFC97A24;
    public static final int SCRIM = 0xB8090B0E;
    public static final int DROP_SHADOW = 0x9906070A;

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
