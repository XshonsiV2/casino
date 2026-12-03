package com.xshonsi.cobbleroyale.client.render.effects;

import com.xshonsi.cobbleroyale.client.ui.animation.UiMotion;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import com.xshonsi.cobbleroyale.game.slots.SlotPayline;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Set;

/**
 * Discreet, budget-bounded visual effects: winning payline beams, marquee bulbs,
 * and subtle golden win highlights that strictly honor reduced motion.
 */
public final class TableEffectsRenderer {
    private TableEffectsRenderer() {}

    /** Renders crisp winning payline frames and beams across a 3x3 slot grid. */
    public static void drawWinningPaylines(GuiGraphics graphics, int[] colCenters, int[] rowCenters,
                                           int symbolSize, Set<SlotPayline> winners, UiMotion motion) {
        if (winners.isEmpty()) {
            return;
        }
        float pulse = motion == null ? 0.7F : 0.65F + 0.35F * motion.gentlePulse(2.0F);
        int alpha = Math.round(235 * pulse);
        for (SlotPayline line : winners) {
            int base = switch (line.marker()) {
                case 1 -> RoyalePalette.BRIGHT_GOLD;
                case 2 -> 0xFF6CF0D8;
                default -> 0xFFE88CB4;
            };
            int color = RoyalePalette.withAlpha(base, alpha);
            int half = symbolSize / 2 + 2;
            for (int reel = 0; reel < 3; reel++) {
                int cx = colCenters[reel];
                int cy = rowCenters[line.rowForReel(reel)];
                graphics.fill(cx - half, cy - half, cx + half, cy - half + 2, color);
                graphics.fill(cx - half, cy + half - 2, cx + half, cy + half, color);
                graphics.fill(cx - half, cy - half, cx - half + 2, cy + half, color);
                graphics.fill(cx + half - 2, cy - half, cx + half, cy + half, color);
            }
            drawPixelBeam(graphics, colCenters[0], rowCenters[line.rowForReel(0)],
                    colCenters[1], rowCenters[line.rowForReel(1)], color);
            drawPixelBeam(graphics, colCenters[1], rowCenters[line.rowForReel(1)],
                    colCenters[2], rowCenters[line.rowForReel(2)], color);
        }
    }

    /** Renders flanking warm incandescent marquee stars (static under reduced motion). */
    public static void drawMarqueeLamp(GuiGraphics graphics, int cx, int cy, boolean lit, UiMotion motion) {
        float glow = lit ? (motion == null ? 1.0F : 0.65F + 0.35F * motion.gentlePulse(1.5F)) : 0.35F;
        int outer = RoyalePalette.mix(RoyalePalette.ANTIQUE_GOLD, RoyalePalette.BRIGHT_GOLD, glow);
        graphics.fill(cx - 1, cy - 3, cx + 2, cy + 4, outer);
        graphics.fill(cx - 3, cy - 1, cx + 4, cy + 2, outer);
        graphics.fill(cx - 1, cy - 1, cx + 2, cy + 2, lit ? 0xFFFFF8DC : RoyalePalette.IVORY);
    }

    private static void drawPixelBeam(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps <= 0) {
            return;
        }
        int stride = Math.max(2, steps / 32);
        for (int i = 0; i <= steps; i += stride) {
            int px = x0 + (x1 - x0) * i / steps;
            int py = y0 + (y1 - y0) * i / steps;
            graphics.fill(px - 1, py - 1, px + 2, py + 2, color);
        }
    }
}
