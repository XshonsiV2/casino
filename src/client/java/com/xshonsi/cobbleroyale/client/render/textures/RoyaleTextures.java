package com.xshonsi.cobbleroyale.client.render.textures;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import net.minecraft.resources.ResourceLocation;

/**
 * Central registry of cached 2D GUI texture atlas {@link ResourceLocation}s.
 * Keeps all texture identifiers allocated once to avoid per-frame object churn.
 */
public final class RoyaleTextures {
    public static final ResourceLocation UI_ICONS = CobbleRoyale.id("textures/gui/ui_icons.png");
    public static final ResourceLocation UI_CHIPS = CobbleRoyale.id("textures/gui/ui_chips.png");
    public static final ResourceLocation AI_AVATARS = CobbleRoyale.id("textures/gui/ai_avatars.png");
    public static final ResourceLocation CARDS = CobbleRoyale.id("textures/gui/cards.png");
    public static final ResourceLocation MARQUEE = CobbleRoyale.id("textures/gui/marquee.png");
    public static final ResourceLocation SLOT_SYMBOLS = CobbleRoyale.id("textures/gui/slot_symbols.png");
    public static final ResourceLocation EUROPEAN_WHEEL = CobbleRoyale.id("textures/entity/european_roulette_wheel.png");
    public static final ResourceLocation AMERICAN_WHEEL = CobbleRoyale.id("textures/entity/american_roulette_wheel.png");

    public static final int ICONS_ATLAS_W = 256;
    public static final int ICONS_ATLAS_H = 32;
    public static final int ICON_CELL = 16;

    public static final int CHIPS_ATLAS_W = 128;
    public static final int CHIPS_ATLAS_H = 32;
    public static final int CHIP_CELL = 16;

    public static final int AVATARS_ATLAS_W = 144;
    public static final int AVATARS_ATLAS_H = 24;
    public static final int AVATAR_CELL = 24;

    public static final int CARDS_ATLAS_W = 64;
    public static final int CARDS_ATLAS_H = 48;
    public static final int CARD_W = 20;
    public static final int CARD_H = 28;

    private RoyaleTextures() {}
}
