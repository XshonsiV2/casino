package com.xshonsi.cobbleroyale.client.ui.components;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.client.render.textures.RoyaleIcons;
import com.xshonsi.cobbleroyale.client.ui.animation.UiMotion;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.GameTheme;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Shared terminal frames, control states, connection feedback, and fitted text. */
public final class RoyaleChrome {
    private static final ResourceLocation TERMINAL_ICONS =
            CobbleRoyale.id("textures/gui/grand_v3/terminal_icons.png");

    private RoyaleChrome() {}

    public static void drawTerminalIcon(GuiGraphics graphics, int index, int x, int y, int size) {
        graphics.blit(TERMINAL_ICONS, x, y, size, size, index % 8 * 16, index / 8 * 16,
                16, 16, 128, 48);
    }

    public static void drawOrnateFrame(GuiGraphics graphics, UiRect area, int fill, int trim, boolean shell) {
        if (area.isEmpty()) {
            return;
        }
        int x = area.x();
        int y = area.y();
        int r = area.right();
        int b = area.bottom();

        if (!shell || area.height() < 19 || area.width() < 25) {
            int outerGold = RoyalePalette.mix(RoyalePalette.ANTIQUE_GOLD, trim, 0.55F);
            int topSpec = RoyalePalette.brighten(outerGold, 0.25F);
            graphics.fill(x, y, r, b, RoyalePalette.darken(outerGold, 0.42F));
            graphics.fill(x + 1, y + 1, r - 1, b - 1, fill);
            if (r - x >= 6 && b - y >= 6) {
                graphics.hLine(x + 1, r - 2, y, outerGold);
                graphics.hLine(x + 1, r - 2, b - 1, RoyalePalette.darken(outerGold, 0.28F));
                // Subtle Art Déco corner pips
                graphics.fill(x + 1, y + 1, x + 3, y + 2, topSpec);
                graphics.fill(r - 3, y + 1, r - 1, y + 2, topSpec);
                graphics.fill(x + 1, b - 2, x + 3, b - 1, outerGold);
                graphics.fill(r - 3, b - 2, r - 1, b - 1, outerGold);
            }
            return;
        }

        // Art Déco Pokémon Luxury outer shell: deep drop shadow + double beveled gold frame + corner filigree
        int goldOuter = RoyalePalette.mix(RoyalePalette.ANTIQUE_GOLD, trim, 0.35F);
        int goldBright = RoyalePalette.mix(RoyalePalette.BRIGHT_GOLD, trim, 0.25F);
        int goldDark = RoyalePalette.darken(goldOuter, 0.45F);
        int fillTop = RoyalePalette.brighten(fill, 0.05F);
        int fillBot = RoyalePalette.darken(fill, 0.14F);

        graphics.fill(x + 4, y + 4, r + 3, b + 3, RoyalePalette.DROP_SHADOW);
        // Chamfered obsidian outer rim
        graphics.fill(x + 2, y, r - 2, b, RoyalePalette.OBSIDIAN);
        graphics.fill(x, y + 2, r, b - 2, RoyalePalette.OBSIDIAN);
        // Primary gold Art Déco frame
        graphics.fill(x + 2, y + 1, r - 2, b - 1, goldOuter);
        graphics.fill(x + 1, y + 2, r - 1, b - 2, goldOuter);
        // Specular top/left bevel & dark bottom/right depth
        graphics.hLine(x + 3, r - 4, y + 1, goldBright);
        graphics.hLine(x + 3, r - 4, b - 2, goldDark);
        // Deep midnight interior panel with subtle vertical luxury gradient
        graphics.fillGradient(x + 3, y + 3, r - 3, b - 3, fillTop, fillBot);
        // Fine inner Art Déco gold pinstripe inset by 3px
        int pinColor = RoyalePalette.withAlpha(goldOuter, 120);
        graphics.hLine(x + 6, r - 7, y + 3, pinColor);
        graphics.hLine(x + 6, r - 7, b - 4, pinColor);
        graphics.vLine(x + 3, y + 6, b - 7, pinColor);
        graphics.vLine(r - 4, y + 6, b - 7, pinColor);

        // Stepped Art Déco gold corner filigree diamonds on all four corners
        drawCornerFiligree(graphics, x + 2, y + 2, 1, 1, goldBright, goldOuter);
        drawCornerFiligree(graphics, r - 3, y + 2, -1, 1, goldBright, goldOuter);
        drawCornerFiligree(graphics, x + 2, b - 3, 1, -1, goldBright, goldOuter);
        drawCornerFiligree(graphics, r - 3, b - 3, -1, -1, goldBright, goldOuter);
    }

    private static void drawCornerFiligree(GuiGraphics graphics, int cx, int cy, int dx, int dy, int bright, int mid) {
        graphics.fill(cx, cy, cx + 1, cy + 1, bright);
        graphics.fill(cx + dx, cy, cx + dx + 1, cy + 1, mid);
        graphics.fill(cx, cy + dy, cx + 1, cy + dy + 1, mid);
        graphics.fill(cx + dx * 2, cy, cx + dx * 2 + 1, cy + 1, bright);
        graphics.fill(cx, cy + dy * 2, cx + 1, cy + dy * 2 + 1, bright);
        graphics.fill(cx + dx * 2, cy + dy * 2, cx + dx * 2 + 1, cy + dy * 2 + 1, mid);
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
        int iconSize = Math.max(10, emblemSize - 4);
        drawTerminalIcon(graphics, theme.ordinal(), crest.x() + (emblemSize - iconSize) / 2,
                crest.y() + (emblemSize - iconSize) / 2, iconSize);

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
            int labelWidth = Math.min(font.width(label), contentW * 2 / 5);
            drawReadout(graphics, font, label.getString(),
                    new UiRect(contentX, area.y() + 1, labelWidth, area.height() - 2),
                    RoyalePalette.TEXT_MUTED, 1.0F);
            drawReadout(graphics, font, amount,
                    new UiRect(contentX + labelWidth + 2, area.y() + 1,
                            contentW - labelWidth - 2, area.height() - 2), valueColor, 1.0F);
            return;
        }

        drawFit(graphics, font, label.getString(), contentX, area.y() + 3, contentW, RoyalePalette.TEXT_MUTED, false);
        UiRect well = new UiRect(contentX - 1, area.bottom() - 12, contentW + 2, 10);
        drawWell(graphics, well, RoyalePalette.darken(theme.frameTrim, 0.35F));
        drawReadout(graphics, font, amount, well.inset(1), valueColor, 1.0F);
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

    /** Fit a complete action or value into its bounds, retaining every glyph. */
    public static void drawReadout(GuiGraphics graphics, Font font, String text, UiRect area,
                                   int color, float maxScale) {
        if (text == null || text.isEmpty() || area.isEmpty()) {
            return;
        }
        int textWidth = font.width(text);
        float scale = Math.min(maxScale, Math.min((float) area.width() / Math.max(1, textWidth),
                (float) area.height() / font.lineHeight));
        if (scale == 1.0F) {
            graphics.drawString(font, text, area.x() + (area.width() - textWidth) / 2,
                    area.y() + (area.height() - font.lineHeight) / 2, color, false);
            return;
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(area.x() + (area.width() - textWidth * scale) / 2,
                area.y() + (area.height() - font.lineHeight * scale) / 2, 0);
        pose.scale(scale, scale, 1.0F);
        graphics.drawString(font, text, 0, 0, color, false);
        pose.popPose();
    }

    public static void drawFit(GuiGraphics graphics, Font font, String value, int x, int y,
                               int maxWidth, int color, boolean shadow) {
        graphics.drawString(font, fit(font, value, maxWidth), x, y, color, shadow);
    }

    public static String fit(Font font, String value, int maxWidth) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        if (maxWidth <= 0) {
            return "";
        }
        if (font.width(value) <= maxWidth) {
            return value;
        }
        int ellipsis = font.width("…");
        return maxWidth < ellipsis ? "" : font.plainSubstrByWidth(value, maxWidth - ellipsis) + "…";
    }
}
