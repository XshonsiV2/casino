package com.xshonsi.cobbleroyale.client.screen.slots;

import com.xshonsi.cobbleroyale.client.render.ReelAnimation;
import com.xshonsi.cobbleroyale.client.render.effects.TableEffectsRenderer;
import com.xshonsi.cobbleroyale.client.render.textures.RoyaleTextures;
import com.xshonsi.cobbleroyale.client.screen.TableUiState;
import com.xshonsi.cobbleroyale.client.ui.animation.UiMotion;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleChrome;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.GameTheme;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotPayline;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Physical Slot Machine cabinet view:
 * - Obsidian, dark purple, and bright gold chassis with ornate upper marquee.
 * - 3x3 recessed reels with depth shading and cubic-eased vertical scroll.
 * - 5 discreet payline indicators (3-2-1-2-3) illuminating ONLY on server wins.
 * - Interactive animated side lever + secondary server-authoritative paytable modal.
 */
public final class SlotsTableView {
    public record CabinetMetrics(
            int centerX,
            int reelLeft,
            int reelTop,
            int reelWidth,
            int reelHeight,
            int cellWidth,
            int rowStride,
            int symbolSize,
            int railWidth,
            UiRect cabinetBox,
            UiRect leverHitbox
    ) {
        public int reelRight() {
            return reelLeft + reelWidth;
        }
    }

    private SlotsTableView() {}

    public static CabinetMetrics computeMetrics(UiRect stage) {
        int topDecorH = stage.height() >= 140 ? 28 : stage.height() >= 96 ? 18 : 6;
        int availH = Math.max(24, stage.height() - topDecorH - 12);
        int reelHeight = Math.min(168, availH);
        int symbolSize = Math.max(12, Math.min(44, (reelHeight - 16) / 3));
        int rowStride = symbolSize + Math.max(2, (reelHeight - 8 - symbolSize * 3) / 3);
        int railWidth = stage.width() >= 260 ? 18 : 13;
        int leverSpace = stage.width() >= 240 ? 28 : 18;
        int maxReelsW = Math.max(48, stage.width() - 2 * railWidth - leverSpace - 24);
        int cellW = Math.max(16, Math.min(72, Math.min(maxReelsW / 3, symbolSize + 24)));
        int reelWidth = cellW * 3;
        int centerX = stage.x() + (stage.width() - leverSpace / 2) / 2;
        int reelLeft = centerX - reelWidth / 2;
        int reelTop = stage.y() + topDecorH + Math.max(2, (stage.height() - topDecorH - reelHeight - 6) / 2);

        UiRect cabinetBox = new UiRect(reelLeft - railWidth - 5, reelTop - 5,
                reelWidth + 2 * railWidth + 10, reelHeight + 10);
        UiRect leverHitbox = new UiRect(cabinetBox.right() + 2, reelTop, Math.max(16, leverSpace - 2), reelHeight);

        return new CabinetMetrics(centerX, reelLeft, reelTop, reelWidth, reelHeight,
                cellW, rowStride, symbolSize, railWidth, cabinetBox, leverHitbox);
    }

    public static void render(GuiGraphics graphics, Font font, GameTheme theme, UiRect stage,
                              CabinetMetrics m, int phase, int result, float progress,
                              boolean hoverLever, boolean canPull, boolean showPaytable,
                              TableUiState uiState, UiMotion motion) {
        RoyaleChrome.drawOrnateFrame(graphics, stage, theme.outerCase, theme.frameTrim, true);
        graphics.blit(theme.feltTexture, stage.x() + 3, stage.y() + 3,
                stage.width() - 6, stage.height() - 6, 0, 0, 64, 64, 64, 64);

        boolean revealed = phase == 2 && result >= 0;
        List<SlotPayline> winners = revealed ? SlotGame.winningTriplePaylines(result) : List.of();
        Set<SlotPayline> winningSet = winners.isEmpty() ? Set.of() : EnumSet.copyOf(winners);
        boolean jackpot = revealed && ReelAnimation.jackpot(result);
        int brassTrim = jackpot ? 0xFFFFF0A0 : RoyalePalette.ANTIQUE_GOLD;

        // Upper ornate marquee with warm incandescent lamps
        int marqueeSpace = m.reelTop() - stage.y() - 5;
        if (marqueeSpace >= 14) {
            int marqueeH = Math.min(22, marqueeSpace);
            int marqueeW = Math.min(stage.width() - 16, marqueeH * 4);
            int mx = m.centerX() - marqueeW / 2;
            int my = stage.y() + 4 + (marqueeSpace - marqueeH) / 2;
            graphics.blit(RoyaleTextures.MARQUEE, mx, my, marqueeW, marqueeH, 0, 0, 96, 24, 96, 24);
            if (mx - stage.x() > 24) {
                boolean lampLit = jackpot || phase == 1 || !winningSet.isEmpty();
                TableEffectsRenderer.drawMarqueeLamp(graphics, mx - 14, my + marqueeH / 2, lampLit, motion);
                TableEffectsRenderer.drawMarqueeLamp(graphics, mx + marqueeW + 14, my + marqueeH / 2, lampLit, motion);
            }
        }

        // Physical cabinet casing & recessed gold reel bezel
        RoyaleChrome.drawOrnateFrame(graphics, m.cabinetBox(), RoyalePalette.SLOTS_PLUM_MID, RoyalePalette.SLOTS_PLUM_TRIM, true);
        graphics.fill(m.reelLeft() - 3, m.reelTop() - 3, m.reelRight() + 3, m.reelTop() + m.reelHeight() + 3, RoyalePalette.OBSIDIAN);
        graphics.fill(m.reelLeft() - 2, m.reelTop() - 2, m.reelRight() + 2, m.reelTop() + m.reelHeight() + 2, brassTrim);

        int centerY = m.reelTop() + m.reelHeight() / 2;
        int[] rowCenters = {centerY - m.rowStride(), centerY, centerY + m.rowStride()};
        int[] colCenters = {
                m.reelLeft() + m.cellWidth() / 2,
                m.reelLeft() + m.cellWidth() + m.cellWidth() / 2,
                m.reelLeft() + 2 * m.cellWidth() + m.cellWidth() / 2
        };

        // 3 physical recessed reels with top/bottom cylindrical shading
        for (int reel = 0; reel < ReelAnimation.REELS; reel++) {
            int x = m.reelLeft() + reel * m.cellWidth();
            ReelAnimation.Frame frame = ReelAnimation.frame(reel, phase, result, progress);
            graphics.fill(x, m.reelTop(), x + m.cellWidth(), m.reelTop() + m.reelHeight(), RoyalePalette.OBSIDIAN);
            graphics.fill(x + 1, m.reelTop(), x + m.cellWidth() - 1, m.reelTop() + m.reelHeight(), brassTrim);
            // Warm ivory drum face
            graphics.fill(x + 2, m.reelTop() + 1, x + m.cellWidth() - 2, m.reelTop() + m.reelHeight() - 1, 0xFFEDE4D4);

            // Discreet center payline track tint
            int bandHalf = Math.max(4, m.symbolSize() / 2);
            graphics.fill(x + 2, centerY - bandHalf, x + m.cellWidth() - 2, centerY + bandHalf, 0xFFFBF3E4);

            graphics.enableScissor(x + 2, m.reelTop() + 1, x + m.cellWidth() - 2, m.reelTop() + m.reelHeight() - 1);
            try {
                int iconX = x + (m.cellWidth() - m.symbolSize()) / 2;
                int shift = frame.rolling() ? Math.round(frame.offset() * m.rowStride()) : 0;
                for (int row = -1; row <= 1; row++) {
                    int iy = centerY - m.symbolSize() / 2 + row * m.rowStride() - shift;
                    drawSymbol(graphics, frame.symbol(row), iconX, iy, m.symbolSize());
                }
                // Cylindrical drum depth shading at top and bottom edges
                int shadeH = Math.min(14, (m.reelHeight() - 4) / 5);
                graphics.fill(x + 2, m.reelTop() + 1, x + m.cellWidth() - 2, m.reelTop() + 1 + shadeH, 0x5A101216);
                graphics.fill(x + 2, m.reelTop() + 1, x + m.cellWidth() - 2, m.reelTop() + 1 + shadeH / 2, 0x44101216);
                graphics.fill(x + 2, m.reelTop() + m.reelHeight() - 1 - shadeH,
                        x + m.cellWidth() - 2, m.reelTop() + m.reelHeight() - 1, 0x5A101216);
                graphics.fill(x + 2, m.reelTop() + m.reelHeight() - 1 - shadeH / 2,
                        x + m.cellWidth() - 2, m.reelTop() + m.reelHeight() - 1, 0x44101216);
            } finally {
                graphics.disableScissor();
            }
        }

        // Discreet symmetrical 3-2-1-2-3 payline rails (light up ONLY on real server wins)
        int[] markerY = {
                m.reelTop() + 7,
                rowCenters[0],
                rowCenters[1],
                rowCenters[2],
                m.reelTop() + m.reelHeight() - 7
        };
        int[] markerNum = {3, 2, 1, 2, 3};
        boolean[] leftLit = {
                winningSet.contains(SlotPayline.DIAGONAL_DOWN),
                winningSet.contains(SlotPayline.TOP),
                winningSet.contains(SlotPayline.MIDDLE),
                winningSet.contains(SlotPayline.BOTTOM),
                winningSet.contains(SlotPayline.DIAGONAL_UP)
        };
        int leftRailX = m.reelLeft() - m.railWidth() - 2;
        int rightRailX = m.reelRight() + 3;
        for (int i = 0; i < 5; i++) {
            boolean litR = i == 0 ? winningSet.contains(SlotPayline.DIAGONAL_UP)
                    : i == 4 ? winningSet.contains(SlotPayline.DIAGONAL_DOWN) : leftLit[i];
            drawPaylineLamp(graphics, font, leftRailX, markerY[i], m.railWidth() - 1, markerNum[i], leftLit[i]);
            drawPaylineLamp(graphics, font, rightRailX, markerY[i], m.railWidth() - 1, markerNum[i], litR);
        }

        // Highlight ONLY real server-awarded paylines
        if (!winningSet.isEmpty()) {
            TableEffectsRenderer.drawWinningPaylines(graphics, colCenters, rowCenters, m.symbolSize(), winningSet, motion);
        }

        // Physical interactive right-side pull lever
        drawLever(graphics, m, phase == 1, hoverLever && canPull, canPull, brassTrim, motion);

        // Concise round result pill (win / outcome) — never show stale banner while spinning
        String banner = phase == 1 ? "" : uiState.slotsBanner();
        if (banner != null && !banner.isEmpty() && stage.height() >= 86) {
            int bw = Math.min(stage.width() - 24, font.width(banner) + 18);
            int bx = m.centerX() - bw / 2;
            int by = Math.min(stage.bottom() - 15, m.cabinetBox().bottom() + 2);
            if (by + 12 <= stage.bottom() - 2) {
                boolean won = !winningSet.isEmpty();
                RoyaleChrome.drawOrnateFrame(graphics, new UiRect(bx, by, bw, 13),
                        won ? 0xFF3E2B10 : RoyalePalette.CHARCOAL,
                        won ? RoyalePalette.BRIGHT_GOLD : theme.secondaryTrim, false);
                graphics.drawCenteredString(font, RoyaleChrome.fit(font, banner, bw - 10),
                        m.centerX(), by + 2, won ? RoyalePalette.BRIGHT_GOLD : RoyalePalette.TEXT_PRIMARY);
            }
        }

        // Secondary Paytable modal (server-authoritative SlotRules ONLY — no hardcoded defaults!)
        float modalAlpha = motion == null ? (showPaytable ? 1.0F : 0.0F) : motion.modalAlpha();
        if (showPaytable || modalAlpha > 0.02F) {
            // GuiGraphics batches text and blits separately. Move the modal above the reel labels.
            graphics.flush();
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(0.0F, 0.0F, 20.0F);
                drawServerPaytableModal(graphics, font, stage, uiState, modalAlpha);
                graphics.flush();
            } finally {
                graphics.pose().popPose();
            }
        }
    }

    private static void drawLever(GuiGraphics graphics, CabinetMetrics m, boolean spinning,
                                  boolean hovered, boolean enabled, int trimColor, UiMotion motion) {
        int lx = m.leverHitbox().x() + Math.min(10, m.leverHitbox().width() / 2);
        int baseTop = m.reelTop() + m.reelHeight() - 10;
        int travel = Math.min(24, Math.max(10, m.reelHeight() / 3));
        float pullT = motion != null ? motion.leverPull() : (spinning ? 1.0F : 0.0F);
        if (spinning) {
            pullT = Math.max(pullT, 0.72F);
        }
        int knobY = m.reelTop() + 2 + Math.round(travel * pullT);

        // Housing bracket attached to cabinet
        graphics.fill(m.cabinetBox().right() - 1, baseTop - 3, lx + 4, baseTop + 9, RoyalePalette.OBSIDIAN);
        graphics.fill(m.cabinetBox().right(), baseTop - 2, lx + 3, baseTop + 8, RoyalePalette.CHARCOAL);
        graphics.fill(m.cabinetBox().right(), baseTop - 2, lx + 3, baseTop - 1, trimColor);

        // Chrome/brass shaft
        graphics.fill(lx - 2, knobY + 5, lx + 3, baseTop + 4, RoyalePalette.OBSIDIAN);
        graphics.fill(lx - 1, knobY + 5, lx + 2, baseTop + 3, trimColor);
        graphics.fill(lx, knobY + 5, lx + 1, baseTop + 2, RoyalePalette.BRIGHT_GOLD);

        // Tactile spherical handle knob
        int knobMain = !enabled ? RoyalePalette.SURFACE_DISABLED
                : hovered ? RoyalePalette.BRIGHT_GOLD : 0xFFC43045;
        int knobHi = !enabled ? RoyalePalette.BORDER_DISABLED
                : hovered ? 0xFFFFF8DC : 0xFFEA7482;
        graphics.fill(lx - 5, knobY - 1, lx + 6, knobY + 9, RoyalePalette.OBSIDIAN);
        graphics.fill(lx - 4, knobY, lx + 5, knobY + 8, knobMain);
        graphics.fill(lx - 3, knobY + 1, lx + 2, knobY + 3, knobHi);
    }

    private static void drawPaylineLamp(GuiGraphics graphics, Font font, int x, int centerY,
                                        int width, int number, boolean lit) {
        int h = 11;
        int y = centerY - h / 2;
        int border = lit ? RoyalePalette.BRIGHT_GOLD : RoyalePalette.SLOTS_PLUM_TRIM;
        int bg = lit ? RoyalePalette.ACTION_PRIMARY : RoyalePalette.OBSIDIAN;
        int fg = lit ? RoyalePalette.OBSIDIAN : RoyalePalette.TEXT_MUTED;
        graphics.fill(x, y, x + width, y + h, border);
        graphics.fill(x + 1, y + 1, x + width - 1, y + h - 1, bg);
        graphics.drawCenteredString(font, Integer.toString(number), x + width / 2, y + 2, fg);
    }

    private static void drawServerPaytableModal(GuiGraphics graphics, Font font, UiRect stage,
                                                TableUiState uiState, float alpha) {
        UiRect box = RoyaleChrome.drawModal(graphics, font, stage,
                Component.translatable("screen.cobbleroyale.slots.paytable_title"),
                RoyalePalette.ANTIQUE_GOLD, alpha);

        int cx = box.centerX();
        List<TableUiState.SlotPaytableRow> rows = uiState.slotPaytable();
        if (rows.isEmpty()) {
            // Never fabricate SlotRules.defaults() — explicitly indicate server rules haven't synced
            graphics.drawCenteredString(font,
                    RoyaleChrome.fit(font, Component.translatable("screen.cobbleroyale.slots.rule_unavailable").getString(),
                            box.width() - 20),
                    cx, box.centerY(), RoyalePalette.WARNING);
        } else {
            Component maxTriple = Component.translatable("screen.cobbleroyale.slots.paytable_lines",
                    uiState.slotMaxTripleMultiplier());
            graphics.drawCenteredString(font, RoyaleChrome.fit(font, maxTriple.getString(), box.width() - 16),
                    cx, box.y() + 20, RoyalePalette.TEXT_MUTED);
            int startY = box.y() + 34;
            int rowH = Math.max(14, Math.min(22, (box.height() - 50) / rows.size()));
            int iconSize = Math.min(16, rowH - 2);
            int leftCol = box.x() + 14;
            for (int i = 0; i < rows.size(); i++) {
                TableUiState.SlotPaytableRow row = rows.get(i);
                int y = startY + i * rowH;
                if (y + rowH > box.bottom() - 14) {
                    break;
                }
                for (int k = 0; k < 3; k++) {
                    drawSymbol(graphics, row.symbol().ordinal(), leftCol + k * (iconSize + 2), y, iconSize);
                }
                Component symName = Component.translatable("casino.cobbleroyale.symbol." + row.symbol().id());
                int textY = y + (iconSize - font.lineHeight) / 2;
                int nameX = leftCol + 3 * (iconSize + 2) + 8;
                String payoutTxt = "×" + row.tripleMultiplier();
                int payoutW = font.width(payoutTxt);
                RoyaleChrome.drawFit(graphics, font, symName.getString(), nameX, textY,
                        Math.max(16, box.right() - payoutW - 22 - nameX), RoyalePalette.TEXT_PRIMARY, false);
                graphics.drawString(font, payoutTxt, box.right() - payoutW - 14, textY,
                        row.tripleMultiplier() == uiState.slotMaxTripleMultiplier()
                                ? RoyalePalette.BRIGHT_GOLD : RoyalePalette.TEXT_PRIMARY, false);
            }
        }

        String footerTxt = Component.translatable("screen.cobbleroyale.slots.paytable_footer",
                uiState.wagerRangeLabel()).getString();
        graphics.drawCenteredString(font, RoyaleChrome.fit(font, footerTxt, box.width() - 16),
                cx, box.bottom() - 12, RoyalePalette.TEXT_MUTED);
    }

    private static void drawSymbol(GuiGraphics graphics, int symbolIndex, int x, int y, int size) {
        int cell = ReelAnimation.SYMBOL_SIZE;
        graphics.blit(RoyaleTextures.SLOT_SYMBOLS, x, y, size, size, symbolIndex * cell, 0,
                cell, cell, ReelAnimation.ATLAS_WIDTH, ReelAnimation.ATLAS_HEIGHT);
    }
}
