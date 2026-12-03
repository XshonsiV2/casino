package com.xshonsi.cobbleroyale.client.render.chips;

import com.xshonsi.cobbleroyale.client.render.textures.RoyaleTextures;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.math.BigInteger;

/**
 * Physical casino chip & dealer puck renderer backed by {@code textures/gui/ui_chips.png}.
 */
public final class ChipRenderer {
    /** Denomination colors aligned with MoneyFormat.CHIP_DENOMINATIONS (10 .. 10M). */
    public static final int[] CHIP_COLORS = {
            RoyalePalette.IVORY,       // 10
            0xFFC43045,                // 100
            0xFF2E6BB8,                // 1K
            0xFF2B8C59,                // 10K
            0xFF2A2D36,                // 100K
            0xFF6B3E9E,                // 1M
            RoyalePalette.BRIGHT_GOLD  // 10M
    };

    /** 8 distinct player ownership rings for shared multiplayer roulette tables. */
    public static final int[] PLAYER_RINGS = {
            RoyalePalette.BRIGHT_GOLD,
            0xFF5CE1E6,
            0xFFFF7A9A,
            0xFF7BE882,
            0xFFC792FF,
            0xFFFFA654,
            RoyalePalette.IVORY,
            0xFF7AA8FF
    };

    private ChipRenderer() {}

    /** Draws a single textured chip icon from the 16x16 chip atlas. */
    public static void drawChipIcon(GuiGraphics graphics, int denomIndex, int x, int y, int size) {
        int idx = Math.clamp(denomIndex, 0, 6);
        graphics.blit(
                RoyaleTextures.UI_CHIPS,
                x,
                y,
                size,
                size,
                idx * RoyaleTextures.CHIP_CELL,
                0,
                RoyaleTextures.CHIP_CELL,
                RoyaleTextures.CHIP_CELL,
                RoyaleTextures.CHIPS_ATLAS_W,
                RoyaleTextures.CHIPS_ATLAS_H
        );
    }

    /** Draws the physical Dealer button puck ('D') from cell 7 of the chip atlas. */
    public static void drawDealerPuck(GuiGraphics graphics, int x, int y, int size) {
        graphics.blit(
                RoyaleTextures.UI_CHIPS,
                x,
                y,
                size,
                size,
                7 * RoyaleTextures.CHIP_CELL,
                0,
                RoyaleTextures.CHIP_CELL,
                RoyaleTextures.CHIP_CELL,
                RoyaleTextures.CHIPS_ATLAS_W,
                RoyaleTextures.CHIPS_ATLAS_H
        );
    }

    /** Draws a tactile stacked chip column on a roulette cell without obscuring the cell number. */
    public static void drawBoardChipStack(GuiGraphics graphics, Font font, int cx, int cy,
                                          BigInteger amount, int colorIndex, boolean winning) {
        MoneyFormat.ChipStack stack = MoneyFormat.decomposeChips(amount, 5);
        int ring = PLAYER_RINGS[Math.floorMod(colorIndex, PLAYER_RINGS.length)];
        if (winning) {
            graphics.fill(cx - 6, cy - 6, cx + 7, cy + 5, RoyalePalette.withAlpha(RoyalePalette.BRIGHT_GOLD, 140));
        }
        int visible = stack.denominations().size();
        for (int layer = 0; layer < visible; layer++) {
            int denomIdx = stack.denominations().get(visible - 1 - layer);
            int fill = CHIP_COLORS[Math.clamp(denomIdx, 0, CHIP_COLORS.length - 1)];
            int y = cy - layer * 2;
            graphics.fill(cx - 4, y - 2, cx + 5, y + 3, RoyalePalette.OBSIDIAN);
            graphics.fill(cx - 3, y - 2, cx + 4, y + 2, ring);
            graphics.fill(cx - 2, y - 1, cx + 3, y + 1, fill);
        }
        if (stack.totalCount() > 5) {
            String badge = "×" + stack.totalCount();
            int topY = cy - visible * 2 - 7;
            int w = font.width(badge);
            graphics.fill(cx - w / 2 - 1, topY - 1, cx + w / 2 + 2, topY + font.lineHeight - 1,
                    RoyalePalette.withAlpha(RoyalePalette.OBSIDIAN, 220));
            graphics.drawCenteredString(font, badge, cx + 1, topY, RoyalePalette.BRIGHT_GOLD);
        }
    }

    /** Draws a decorative physical 3-column chip stack on Blackjack/Poker felt. */
    public static void drawTableStack(GuiGraphics graphics, int centerX, int baseY) {
        int[] indices = {0, 2, 1};
        int[] offsets = {-9, 0, 9};
        int[] heights = {3, 5, 4};
        for (int col = 0; col < 3; col++) {
            int sx = centerX + offsets[col];
            int fill = CHIP_COLORS[indices[col]];
            int edge = RoyalePalette.darken(fill, 0.35F);
            for (int layer = 0; layer < heights[col]; layer++) {
                int y = baseY - layer * 3 + (col == 1 ? 2 : 0);
                graphics.fill(sx - 5, y - 2, sx + 6, y + 4, RoyalePalette.OBSIDIAN);
                graphics.fill(sx - 4, y - 1, sx + 5, y + 3, edge);
                graphics.fill(sx - 4, y - 2, sx + 5, y + 1, fill);
                graphics.fill(sx - 2, y - 1, sx + 3, y, RoyalePalette.brighten(fill, 0.35F));
            }
        }
    }
}
