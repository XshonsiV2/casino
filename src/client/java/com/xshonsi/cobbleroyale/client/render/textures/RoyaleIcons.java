package com.xshonsi.cobbleroyale.client.render.textures;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Custom pixel-art icon library backed by {@code textures/gui/ui_icons.png}.
 * Replaces emojis and ad-hoc rectangles with consistent 16x16 outlined icons.
 */
public enum RoyaleIcons {
    CHIP(0),
    CARDS(1),
    BALANCE(2),
    PAYOUT(3),
    WAGER(4),
    POT(5),
    SEAT(6),
    SPECTATOR(7),
    PLAYER(8),
    SOUND_ON(9),
    SOUND_OFF(10),
    CLOSE(11),
    BACK(12),
    INFO(13),
    ERROR(14),
    CONNECTION(15);

    private final int index;

    RoyaleIcons(int index) {
        this.index = index;
    }

    public int index() {
        return index;
    }

    public void draw(GuiGraphics graphics, int x, int y, int size) {
        graphics.blit(
                RoyaleTextures.UI_ICONS,
                x,
                y,
                size,
                size,
                index * RoyaleTextures.ICON_CELL,
                0,
                RoyaleTextures.ICON_CELL,
                RoyaleTextures.ICON_CELL,
                RoyaleTextures.ICONS_ATLAS_W,
                RoyaleTextures.ICONS_ATLAS_H
        );
    }

    public static void drawAvatar(GuiGraphics graphics, int avatarIndex, int x, int y, int size) {
        int clamped = Math.clamp(avatarIndex, 0, 5);
        graphics.blit(
                RoyaleTextures.AI_AVATARS,
                x,
                y,
                size,
                size,
                clamped * RoyaleTextures.AVATAR_CELL + 2,
                2,
                20,
                20,
                RoyaleTextures.AVATARS_ATLAS_W,
                RoyaleTextures.AVATARS_ATLAS_H
        );
    }
}
