package com.xshonsi.cobbleroyale.client.ui.components;

import com.xshonsi.cobbleroyale.client.render.textures.RoyaleIcons;
import com.xshonsi.cobbleroyale.client.ui.animation.UiMotion;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.GameTheme;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Physical Cobble Royale UI primitives: beveled wood/obsidian/gold frames,
 * corner rivets, recessed counters, compact status badges, turn rings, modals,
 * connection indicators, and safe width-fitted typography.
 */
public final class RoyaleChrome {
    private RoyaleChrome() {}

    /** Renders a physical outer casino cabinet/table panel with beveled border and corner rivets. */
    public static void drawOrnateFrame(GuiGraphics graphics, UiRect area, int fill, int trim, boolean rivets) {
        if (area.isEmpty()) {
            return;
        }
        int x = area.x();
        int y = area.y();
        int r = area.right();
        int b = area.bottom();

        // Soft drop shadow
        graphics.fill(x + 2, y + 3, r + 2, b + 3, RoyalePalette.DROP_SHADOW);
        // Chamfered obsidian outer contour
        graphics.fill(x + 1, y, r - 1, b, RoyalePalette.OBSIDIAN);
        graphics.fill(x, y + 1, r, b - 1, RoyalePalette.OBSIDIAN);
        // Metallic / wooden rim
        graphics.fill(x + 2, y + 1, r - 2, b - 1, trim);
        graphics.fill(x + 1, y + 2, r - 1, b - 2, trim);
        // Top highlight bevel & bottom shade bevel
        graphics.fill(x + 2, y + 1, r - 2, y + 2, RoyalePalette.brighten(trim, 0.35F));
        graphics.fill(x + 2, b - 2, r - 2, b - 1, RoyalePalette.darken(trim, 0.45F));
        // Interior surface
        graphics.fill(x + 2, y + 2, r - 2, b - 2, fill);

        if (rivets && area.width() >= 28 && area.height() >= 24) {
            int rivetHi = RoyalePalette.BRIGHT_GOLD;
            int rivetLo = RoyalePalette.OBSIDIAN;
            drawRivet(graphics, x + 4, y + 4, rivetHi, rivetLo);
            drawRivet(graphics, r - 6, y + 4, rivetHi, rivetLo);
            drawRivet(graphics, x + 4, b - 6, rivetHi, rivetLo);
            drawRivet(graphics, r - 6, b - 6, rivetHi, rivetLo);
        }
    }

    private static void drawRivet(GuiGraphics graphics, int x, int y, int hi, int lo) {
        graphics.fill(x, y, x + 2, y + 2, lo);
        graphics.fill(x, y, x + 1, y + 1, hi);
    }

    /** Renders a recessed dark well for balances, pots, and numeric readouts. */
    public static void drawWell(GuiGraphics graphics, UiRect area, int border) {
        if (area.isEmpty()) {
            return;
        }
        int x = area.x();
        int y = area.y();
        int r = area.right();
        int b = area.bottom();
        graphics.fill(x, y, r, b, border);
        graphics.fill(x + 1, y + 1, r - 1, b - 1, RoyalePalette.SURFACE_WELL);
        graphics.fill(x + 1, y + 1, r - 1, y + 2, RoyalePalette.OBSIDIAN);
        graphics.fill(x + 1, b - 2, r - 1, b - 1, RoyalePalette.mix(RoyalePalette.SURFACE_WELL, border, 0.25F));
    }

    /** Renders a stateful physical button surface. */
    public static void drawButtonSurface(GuiGraphics graphics, UiRect area, int baseFill,
                                         ControlVisualState state, float hoverBlend, UiMotion motion) {
        if (area.isEmpty()) {
            return;
        }
        int x = area.x();
        int y = area.y();
        int r = area.right();
        int b = area.bottom();

        int face;
        int trim;
        int pressOffset = 0;

        switch (state) {
            case DISABLED -> {
                face = RoyalePalette.SURFACE_DISABLED;
                trim = RoyalePalette.BORDER_DISABLED;
            }
            case ERROR -> {
                face = RoyalePalette.DANGER_BG;
                trim = RoyalePalette.DANGER;
            }
            case WAITING -> {
                float pulse = motion == null ? 0.5F : motion.gentlePulse(1.6F);
                face = RoyalePalette.mix(RoyalePalette.CHARCOAL, baseFill, 0.45F + 0.25F * pulse);
                trim = RoyalePalette.mix(RoyalePalette.ANTIQUE_GOLD, RoyalePalette.BRIGHT_GOLD, pulse);
            }
            case PRESSED -> {
                face = RoyalePalette.darken(baseFill, 0.22F);
                trim = RoyalePalette.BRIGHT_GOLD;
                pressOffset = 1;
            }
            case SELECTED -> {
                face = RoyalePalette.brighten(baseFill, 0.14F + 0.08F * hoverBlend);
                trim = RoyalePalette.BRIGHT_GOLD;
            }
            case HOVER -> {
                face = RoyalePalette.brighten(baseFill, 0.16F * Math.max(0.5F, hoverBlend));
                trim = RoyalePalette.mix(RoyalePalette.ANTIQUE_GOLD, RoyalePalette.BRIGHT_GOLD, Math.max(0.5F, hoverBlend));
            }
            default -> {
                face = hoverBlend > 0.01F ? RoyalePalette.brighten(baseFill, 0.14F * hoverBlend) : baseFill;
                trim = hoverBlend > 0.01F
                        ? RoyalePalette.mix(RoyalePalette.darken(baseFill, 0.35F), RoyalePalette.ANTIQUE_GOLD, hoverBlend)
                        : RoyalePalette.darken(baseFill, 0.35F);
            }
        }

        // Shadow under unpressed button
        if (pressOffset == 0 && state != ControlVisualState.DISABLED) {
            graphics.fill(x + 1, y + 2, r + 1, b + 2, RoyalePalette.DROP_SHADOW);
        }
        int ty = y + pressOffset;
        int tb = b + pressOffset - (pressOffset > 0 ? 1 : 0);

        graphics.fill(x + 1, ty, r - 1, tb, RoyalePalette.OBSIDIAN);
        graphics.fill(x, ty + 1, r, tb - 1, RoyalePalette.OBSIDIAN);
        graphics.fill(x + 1, ty + 1, r - 1, tb - 1, trim);
        graphics.fill(x + 2, ty + 2, r - 2, tb - 2, face);

        // Specular top bevel + bottom edge depth
        if (tb - ty >= 6 && r - x >= 6) {
            int topBevel = pressOffset > 0 ? RoyalePalette.darken(face, 0.25F) : RoyalePalette.brighten(face, 0.24F);
            int botBevel = RoyalePalette.darken(face, 0.35F);
            graphics.fill(x + 2, ty + 2, r - 2, ty + 3, topBevel);
            graphics.fill(x + 2, tb - 3, r - 2, tb - 2, botBevel);
        }
    }

    /** Renders the top table header with game crest, concise title, live status, and connection dot. */
    public static void drawHeader(GuiGraphics graphics, Font font, GameTheme theme, UiRect header,
                                  String title, String conciseStatus, boolean isErrorNotice,
                                  boolean waitingResponse, boolean connected, int statusRight, UiMotion motion) {
        int emblemSize = Math.min(18, header.height());
        int emblemY = header.y() + (header.height() - emblemSize) / 2;

        // Crest badge
        UiRect crest = new UiRect(header.x(), emblemY, emblemSize, emblemSize);
        drawOrnateFrame(graphics, crest, RoyalePalette.CHARCOAL, theme.accentGold, false);
        RoyaleIcons crestIcon = switch (theme.game) {
            case SLOTS -> RoyaleIcons.PAYOUT;
            case BLACKJACK, POKER -> RoyaleIcons.CARDS;
            case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> RoyaleIcons.CHIP;
        };
        int iconSize = Math.max(10, emblemSize - 4);
        crestIcon.draw(graphics, crest.x() + (emblemSize - iconSize) / 2, crest.y() + (emblemSize - iconSize) / 2, iconSize);

        int titleX = crest.right() + 6;
        int textY = header.y() + (header.height() - font.lineHeight) / 2;
        graphics.drawString(font, title, titleX, textY, RoyalePalette.TEXT_PRIMARY, true);

        // Connection / waiting indicator dot right after title
        int statusLeft = titleX + font.width(title) + 7;
        if (statusRight - statusLeft >= 14) {
            int dotY = header.centerY() - 2;
            int dotColor;
            if (!connected) {
                dotColor = RoyalePalette.DANGER;
            } else if (waitingResponse) {
                float p = motion == null ? 0.5F : motion.gentlePulse(2.2F);
                dotColor = RoyalePalette.mix(RoyalePalette.ANTIQUE_GOLD, RoyalePalette.BRIGHT_GOLD, p);
            } else {
                dotColor = RoyalePalette.POSITIVE;
            }
            graphics.fill(statusLeft, dotY, statusLeft + 4, dotY + 4, RoyalePalette.OBSIDIAN);
            graphics.fill(statusLeft + 1, dotY + 1, statusLeft + 3, dotY + 3, dotColor);
            statusLeft += 8;
        }

        if (conciseStatus != null && !conciseStatus.isEmpty() && statusRight - statusLeft > 22) {
            int statusColor = isErrorNotice ? RoyalePalette.DANGER
                    : waitingResponse ? RoyalePalette.BRIGHT_GOLD : theme.accentGold;
            drawFit(graphics, font, conciseStatus, statusLeft, textY, statusRight - statusLeft, statusColor, false);
        }
    }

    /** Renders a monetary readout counter (Balance / Total Bet / Last Win) with pixel-art icon. */
    public static void drawCurrencyMeter(GuiGraphics graphics, Font font, GameTheme theme, UiRect area,
                                         RoyaleIcons icon, Component label, String amount, int valueColor) {
        if (area.isEmpty()) {
            return;
        }
        drawOrnateFrame(graphics, area, RoyalePalette.CHARCOAL, theme.frameTrim, false);

        int iconSize = area.height() >= 22 ? 12 : 10;
        int iconX = area.x() + 5;
        int iconY = area.centerY() - iconSize / 2;
        boolean showIcon = area.width() >= 58;
        if (showIcon) {
            icon.draw(graphics, iconX, iconY, iconSize);
        }
        int contentX = showIcon ? iconX + iconSize + 4 : area.x() + 5;
        int contentW = Math.max(12, area.right() - contentX - 4);

        if (area.height() <= 20) {
            String compact = label.getString() + " " + amount;
            drawFit(graphics, font, compact, contentX, area.centerY() - font.lineHeight / 2, contentW, valueColor, false);
            return;
        }

        drawFit(graphics, font, label.getString(), contentX, area.y() + 3, contentW, RoyalePalette.TEXT_MUTED, false);
        UiRect well = new UiRect(contentX - 1, area.bottom() - 12, contentW + 2, 10);
        drawWell(graphics, well, RoyalePalette.darken(theme.frameTrim, 0.35F));
        drawFit(graphics, font, amount, contentX + 2, well.y() + 1, Math.max(8, well.width() - 4), valueColor, false);
    }

    /** Renders a compact pill badge (e.g., AI, D, ALL-IN, TURN, PRACTICE). */
    public static int drawPill(GuiGraphics graphics, Font font, int x, int y, String text,
                               int bg, int border, int fg) {
        int w = font.width(text) + 8;
        int h = font.lineHeight + 3;
        graphics.fill(x, y, x + w, y + h, border);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, bg);
        graphics.drawCenteredString(font, text, x + w / 2, y + 2, fg);
        return w;
    }

    /** Renders a translucent dimmed backdrop and ornamental modal box with animated opacity. */
    public static UiRect drawModal(GuiGraphics graphics, Font font, UiRect stage, Component title,
                                   int borderColor, float alpha) {
        float a = Math.clamp(alpha, 0.0F, 1.0F);
        int scrimAlpha = Math.round(0xC8 * a);
        graphics.fill(stage.x() + 2, stage.y() + 2, stage.right() - 2, stage.bottom() - 2,
                RoyalePalette.withAlpha(RoyalePalette.OBSIDIAN, scrimAlpha));

        int padX = Math.min(18, Math.max(6, stage.width() / 16));
        int padY = Math.min(14, Math.max(5, stage.height() / 16));
        UiRect box = new UiRect(stage.x() + padX, stage.y() + padY,
                Math.max(40, stage.width() - 2 * padX), Math.max(36, stage.height() - 2 * padY));
        drawOrnateFrame(graphics, box, RoyalePalette.CHARCOAL, borderColor, true);

        // Title bar strip
        graphics.fill(box.x() + 3, box.y() + 16, box.right() - 3, box.y() + 17,
                RoyalePalette.withAlpha(borderColor, 160));
        graphics.drawCenteredString(font, fit(font, title.getString(), box.width() - 20),
                box.centerX(), box.y() + 5, RoyalePalette.BRIGHT_GOLD);
        return box;
    }

    public static void drawFit(GuiGraphics graphics, Font font, String value, int x, int y,
                               int maxWidth, int color, boolean shadow) {
        graphics.drawString(font, fit(font, value, maxWidth), x, y, color, shadow);
    }

    public static String fit(Font font, String value, int maxWidth) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        if (maxWidth <= 4 || font.width(value) <= maxWidth) {
            return value;
        }
        int ellipsis = font.width("…");
        return font.plainSubstrByWidth(value, Math.max(1, maxWidth - ellipsis)) + "…";
    }
}
