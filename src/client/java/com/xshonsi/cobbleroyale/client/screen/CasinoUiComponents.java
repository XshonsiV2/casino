package com.xshonsi.cobbleroyale.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Reusable Cobble Royale Design System primitives: headers, meters, badges, pills,
 * gold coin readouts, modal overlays, and safe width-fitted typography.
 */
final class CasinoUiComponents {
    static final int GOLD = TableStage.GOLD;
    static final int TEXT = TableStage.TEXT;
    static final int MUTED = TableStage.MUTED_TEXT;

    private CasinoUiComponents() {}

    static void drawHeader(GuiGraphics graphics, Font font, TableStage.Theme theme, TableStage.Area header,
                           String displayedTitle, String statusText, boolean noticeActive, int statusRight) {
        int emblemSize = Math.min(18, header.height());
        int emblemY = header.y() + (header.height() - emblemSize) / 2;
        TableChrome.panel(graphics, new TableStage.Area(header.x(), emblemY, emblemSize, emblemSize), 0xffffe1ba, theme.rim);
        TableStage.symbol(graphics, theme.emblem, header.x() + 2, emblemY + 2, emblemSize - 4);
        int titleX = header.x() + emblemSize + 6;
        int titleY = header.y() + (header.height() - font.lineHeight) / 2;
        graphics.drawString(font, displayedTitle, titleX, titleY, TEXT, true);

        int statusLeft = titleX + font.width(displayedTitle) + 8;
        if (statusText != null && !statusText.isEmpty() && statusRight - statusLeft > 24) {
            int statusColor = noticeActive ? 0xffffa6b8 : GOLD;
            drawFit(graphics, font, statusText, statusLeft, titleY, statusRight - statusLeft, statusColor);
        }
    }

    static void drawMeter(GuiGraphics graphics, Font font, TableStage.Theme theme,
                          TableStage.Area area, Component label, String amount, int ink) {
        TableChrome.panel(graphics, area, 0xff29263d, theme.rim);
        if (area.height() <= 20) {
            String combined = label.getString() + ": " + amount;
            int valueY = area.y() + (area.height() - font.lineHeight) / 2;
            drawFit(graphics, font, combined, area.x() + 5, valueY, area.width() - 10, ink);
            return;
        }
        int valueY = area.bottom() - 11;
        graphics.fill(area.x() + 3, valueY, area.right() - 3, area.bottom() - 2, 0xff171829);
        drawFit(graphics, font, label.getString(), area.x() + 5, area.y() + 2, area.width() - 10, TEXT);
        drawFit(graphics, font, amount, area.x() + 5, valueY + 1, area.width() - 10, ink);
    }

    static void drawCoinBadge(GuiGraphics graphics, Font font, int x, int centerY, int maxWidth, String compactAmount) {
        if (compactAmount == null || compactAmount.isEmpty() || maxWidth < 16) {
            return;
        }
        graphics.fill(x, centerY - 4, x + 8, centerY + 4, GOLD);
        graphics.fill(x + 1, centerY - 3, x + 7, centerY + 3, 0xffd18824);
        graphics.fill(x + 2, centerY - 2, x + 5, centerY + 1, 0xfffff2a6);
        drawFit(graphics, font, compactAmount, x + 11, centerY - font.lineHeight / 2, maxWidth - 11, GOLD);
    }

    static void drawBadge(GuiGraphics graphics, Font font, int x, int y, String text, int bg, int border, int fg) {
        int w = font.width(text) + 8;
        int h = font.lineHeight + 3;
        graphics.fill(x, y, x + w, y + h, border);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, bg);
        graphics.drawCenteredString(font, text, x + w / 2, y + 2, fg);
    }

    static TableStage.Area drawModal(GuiGraphics graphics, Font font, TableStage.Area stage, Component title, int borderColor) {
        int pad = Math.min(12, Math.max(4, stage.width() / 24));
        TableStage.Area box = new TableStage.Area(stage.x() + pad, stage.y() + pad,
                stage.width() - 2 * pad, stage.height() - 2 * pad);
        graphics.fill(stage.x() + 3, stage.y() + 3, stage.right() - 3, stage.bottom() - 3, 0xc2100e1c);
        TableChrome.panel(graphics, box, 0xff1e1930, borderColor);
        graphics.drawCenteredString(font, fit(font, title.getString(), box.width() - 16),
                box.x() + box.width() / 2, box.y() + 6, GOLD);
        return box;
    }

    static void drawFit(GuiGraphics graphics, Font font, String value, int x, int y, int maxWidth, int color) {
        graphics.drawString(font, fit(font, value, maxWidth), x, y, color, false);
    }

    static String fit(Font font, String value, int maxWidth) {
        if (value == null || maxWidth <= 4 || font.width(value) <= maxWidth) {
            return value == null ? "" : value;
        }
        return font.plainSubstrByWidth(value, Math.max(1, maxWidth - font.width("…"))) + "…";
    }
}
