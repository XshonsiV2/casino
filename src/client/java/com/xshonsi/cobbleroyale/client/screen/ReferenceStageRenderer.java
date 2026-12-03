package com.xshonsi.cobbleroyale.client.screen;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.client.render.ReelAnimation;
import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotPayline;
import com.xshonsi.cobbleroyale.game.slots.SlotRules;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.Cards;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Renders the reference-structured Slots (5 paylines + rails + stars + paytable),
 * Blackjack (4-slot hands + live totals + chip stack + shoe + banner), and
 * Poker (opponent/AI seat + 5 community cards + own hand + pot) stages using
 * 100% original Cobble Royale art and pixel-crisp chrome.
 */
final class ReferenceStageRenderer {
    private static final int GOLD = TableStage.GOLD;
    private static final int TEXT = TableStage.TEXT;
    private static final int MUTED = TableStage.MUTED_TEXT;
    private static final int INK = 0xff191a2b;
    private static final int CARD_W = 20;
    private static final int CARD_H = 28;
    private static final ResourceLocation MARQUEE = CobbleRoyale.id("textures/gui/marquee.png");
    private static final ResourceLocation CARD_ART = CobbleRoyale.id("textures/gui/cards.png");

    record SlotCabinetMetrics(int centerX, int reelLeft, int reelTop, int reelWidth, int reelHeight,
                              int cellW, int rowStride, int symbolSize, TableStage.Area lever) {
        int reelRight() {
            return reelLeft + reelWidth;
        }
    }

    private ReferenceStageRenderer() {}

    static SlotCabinetMetrics computeSlotMetrics(TableStage.Area stage) {
        int topDecorH = stage.height() >= 140 ? 28 : stage.height() >= 100 ? 18 : 6;
        int availH = Math.max(24, stage.height() - topDecorH - 12);
        int reelHeight = Math.min(168, availH);
        int symbolSize = Math.max(12, Math.min(44, (reelHeight - 16) / 3));
        int rowStride = symbolSize + Math.max(2, (reelHeight - 8 - symbolSize * 3) / 3);
        int railWidth = stage.width() >= 260 ? 20 : 14;
        int leverSpace = stage.width() >= 240 ? 26 : 16;
        int maxReelsW = Math.max(48, stage.width() - 2 * railWidth - leverSpace - 24);
        int cellW = Math.max(16, Math.min(72, Math.min(maxReelsW / 3, symbolSize + 24)));
        int reelWidth = cellW * 3;
        int centerX = stage.x() + (stage.width() - leverSpace / 2) / 2;
        int reelLeft = centerX - reelWidth / 2;
        int reelTop = stage.y() + topDecorH + Math.max(2, (stage.height() - topDecorH - reelHeight - 6) / 2);
        TableStage.Area lever = new TableStage.Area(reelLeft + reelWidth + railWidth + 4, reelTop + 2, 22, reelHeight);
        return new SlotCabinetMetrics(centerX, reelLeft, reelTop, reelWidth, reelHeight,
                cellW, rowStride, symbolSize, lever);
    }

    static void drawSlotsStage(GuiGraphics graphics, Font font, TableStage.Theme theme, TableStage.Area stage,
                               SlotCabinetMetrics m, TableStage.Motion motion, boolean hoverLever,
                               boolean showPaytable, String wagerRangeText, String statusBanner) {
        TableChrome.panel(graphics, stage, theme.caseColor, theme.rim);
        graphics.blit(theme.felt, stage.x() + 3, stage.y() + 3,
                stage.width() - 6, stage.height() - 6, 0, 0, 64, 64, 64, 64);

        boolean revealed = motion.phase() == 2 && motion.result() >= 0;
        List<SlotPayline> winners = revealed ? SlotGame.winningTriplePaylines(motion.result()) : List.of();
        Set<SlotPayline> winningSet = winners.isEmpty() ? Set.of() : EnumSet.copyOf(winners);
        boolean jackpot = ReelAnimation.jackpot(motion.revealed());
        int trim = jackpot ? 0xfffff099 : 0xfff2b350;

        // Decorative stars + marquee above reels
        int marqueeSpace = m.reelTop() - stage.y() - 4;
        if (marqueeSpace >= 14) {
            int marqueeH = Math.min(22, marqueeSpace);
            int marqueeW = marqueeH * 4;
            int mx = m.centerX() - marqueeW / 2;
            int my = stage.y() + 4 + (marqueeSpace - marqueeH) / 2;
            graphics.blit(MARQUEE, mx, my, marqueeW, marqueeH, 0, 0, 96, 24, 96, 24);
            // Flanking golden pixel stars
            if (mx - stage.x() > 26) {
                drawStar(graphics, mx - 16, my + marqueeH / 2, jackpot ? 0xffffffff : GOLD);
                drawStar(graphics, mx + marqueeW + 16, my + marqueeH / 2, jackpot ? 0xffffffff : GOLD);
                if (mx - stage.x() > 46) {
                    drawStar(graphics, mx - 34, my + marqueeH / 2 + 2, 0xffe8a64e);
                    drawStar(graphics, mx + marqueeW + 34, my + marqueeH / 2 + 2, 0xffe8a64e);
                }
            }
        }

        // Cabinet surround + vertical payline rails
        int railW = stage.width() >= 260 ? 18 : 13;
        int cabinetLeft = m.reelLeft() - railW - 4;
        int cabinetW = m.reelWidth() + 2 * railW + 8;
        TableChrome.panel(graphics, new TableStage.Area(cabinetLeft, m.reelTop() - 4, cabinetW, m.reelHeight() + 8),
                0xff4c2966, 0xffa66cc7);
        graphics.fill(m.reelLeft() - 3, m.reelTop() - 2, m.reelRight() + 3, m.reelTop() + m.reelHeight() + 2, trim);

        int centerY = m.reelTop() + m.reelHeight() / 2;
        int[] rowCenters = {centerY - m.rowStride(), centerY, centerY + m.rowStride()};

        // Draw the 3 reels (3 visible rows each)
        for (int reel = 0; reel < ReelAnimation.REELS; reel++) {
            int x = m.reelLeft() + reel * m.cellW();
            ReelAnimation.Frame frame = ReelAnimation.frame(reel, motion.phase(), motion.result(), motion.progress());
            graphics.fill(x, m.reelTop(), x + m.cellW(), m.reelTop() + m.reelHeight(), INK);
            graphics.fill(x + 1, m.reelTop(), x + m.cellW() - 1, m.reelTop() + m.reelHeight(), trim);
            graphics.fill(x + 3, m.reelTop() + 2, x + m.cellW() - 3, m.reelTop() + m.reelHeight() - 2, 0xffe4dfef);

            // Soft horizontal payline row guide
            int bandHalf = Math.max(4, m.symbolSize() / 2);
            graphics.fill(x + 3, centerY - bandHalf, x + m.cellW() - 3, centerY + bandHalf, 0xfffff2d4);

            graphics.enableScissor(x + 2, m.reelTop() + 2, x + m.cellW() - 2, m.reelTop() + m.reelHeight() - 2);
            try {
                int iconX = x + (m.cellW() - m.symbolSize()) / 2;
                int shift = frame.rolling() ? Math.round(frame.offset() * m.rowStride()) : 0;
                for (int row = -1; row <= 1; row++) {
                    int iy = centerY - m.symbolSize() / 2 + row * m.rowStride() - shift;
                    TableStage.symbol(graphics, frame.symbol(row), iconX, iy, m.symbolSize());
                }
                int shadow = Math.min(12, (m.reelHeight() - 4) / 6);
                graphics.fill(x + 3, m.reelTop() + 2, x + m.cellW() - 3, m.reelTop() + shadow + 2, 0x66382c52);
                graphics.fill(x + 3, m.reelTop() + m.reelHeight() - shadow - 2,
                        x + m.cellW() - 3, m.reelTop() + m.reelHeight() - 2, 0x66382c52);
            } finally {
                graphics.disableScissor();
            }
        }

        // Symmetrical 3-2-1-2-3 payline markers on left and right rails
        int[] markerY = {
                m.reelTop() + 8,
                rowCenters[0],
                rowCenters[1],
                rowCenters[2],
                m.reelTop() + m.reelHeight() - 8
        };
        int[] markerNum = {3, 2, 1, 2, 3};
        boolean[] markerLit = {
                winningSet.contains(SlotPayline.DIAGONAL_DOWN),
                winningSet.contains(SlotPayline.TOP),
                winningSet.contains(SlotPayline.MIDDLE),
                winningSet.contains(SlotPayline.BOTTOM),
                winningSet.contains(SlotPayline.DIAGONAL_UP)
        };
        int leftRailX = m.reelLeft() - railW - 2;
        int rightRailX = m.reelRight() + 3;
        for (int i = 0; i < 5; i++) {
            boolean litLeft = markerLit[i];
            boolean litRight = i == 0 ? winningSet.contains(SlotPayline.DIAGONAL_UP)
                    : i == 4 ? winningSet.contains(SlotPayline.DIAGONAL_DOWN) : markerLit[i];
            drawPaylineBadge(graphics, font, leftRailX, markerY[i], railW - 1, markerNum[i], litLeft);
            drawPaylineBadge(graphics, font, rightRailX, markerY[i], railW - 1, markerNum[i], litRight);
        }

        // Highlight winning paylines across the 3x3 reels
        if (!winningSet.isEmpty()) {
            drawWinningPaylines(graphics, m, rowCenters, winningSet);
        }

        // Corner Cobble Royale mascot medallions (original art from slot_symbols.png)
        if (cabinetLeft - stage.x() >= 34 && stage.height() >= 100) {
            int badge = Math.min(28, cabinetLeft - stage.x() - 8);
            int by = stage.bottom() - badge - 6;
            TableChrome.panel(graphics, new TableStage.Area(stage.x() + 6, by, badge, badge), 0xff2c1f44, GOLD);
            TableStage.symbol(graphics, SlotSymbol.POKE_BALL.ordinal(), stage.x() + 8, by + 2, badge - 4);

            int rx = stage.right() - badge - 6;
            if (rx > m.lever().right() + 2) {
                TableChrome.panel(graphics, new TableStage.Area(rx, by, badge, badge), 0xff2c1f44, GOLD);
                TableStage.symbol(graphics, SlotSymbol.STAR.ordinal(), rx + 2, by + 2, badge - 4);
            }
        }

        // Interactive pull lever on the right
        int leverX = m.lever().x() + 10;
        int knob = m.reelTop() + 2 + (motion.phase() == 1 ? Math.min(16, m.reelHeight() / 4) : 0);
        int base = m.reelTop() + m.reelHeight() - 5;
        graphics.fill(leverX - 7, base - 1, leverX + 7, base + 6, INK);
        graphics.fill(leverX - 2, knob + 5, leverX + 2, base + 2, trim);
        int knobColor = hoverLever ? GOLD : 0xffd75a58;
        graphics.fill(leverX - 6, knob + 2, leverX + 6, knob + 9, knobColor);
        graphics.fill(leverX - 4, knob, leverX + 4, knob + 7, knobColor);
        graphics.fill(leverX - 3, knob + 1, leverX + 2, knob + 3, 0xffffa977);

        // Status / win toast inside stage bottom-center
        if (statusBanner != null && !statusBanner.isEmpty() && stage.height() >= 90) {
            int bw = Math.min(stage.width() - 24, font.width(statusBanner) + 16);
            int bx = m.centerX() - bw / 2;
            int by = Math.min(stage.bottom() - 15, m.reelTop() + m.reelHeight() + 6);
            if (by + 12 <= stage.bottom() - 2) {
                TableChrome.panel(graphics, new TableStage.Area(bx, by, bw, 13),
                        winningSet.isEmpty() ? 0xd81f1a33 : 0xe84d3512, winningSet.isEmpty() ? theme.rim : GOLD);
                graphics.drawCenteredString(font, statusBanner, m.centerX(), by + 3, winningSet.isEmpty() ? TEXT : GOLD);
            }
        }

        if (showPaytable) {
            drawPaytableOverlay(graphics, font, stage, wagerRangeText);
        }
    }

    private static void drawPaylineBadge(GuiGraphics graphics, Font font, int x, int centerY, int width,
                                         int number, boolean lit) {
        int h = 11;
        int y = centerY - h / 2;
        int border = lit ? 0xfffff28a : 0xff755890;
        int bg = lit ? 0xffd68b24 : 0xff281b3b;
        int fg = lit ? 0xff1a1224 : TEXT;
        graphics.fill(x, y, x + width, y + h, border);
        graphics.fill(x + 1, y + 1, x + width - 1, y + h - 1, bg);
        graphics.drawCenteredString(font, Integer.toString(number), x + width / 2, y + 2, fg);
    }

    private static void drawWinningPaylines(GuiGraphics graphics, SlotCabinetMetrics m, int[] rowCenters,
                                            Set<SlotPayline> winners) {
        int[] colCenters = {
                m.reelLeft() + m.cellW() / 2,
                m.reelLeft() + m.cellW() + m.cellW() / 2,
                m.reelLeft() + 2 * m.cellW() + m.cellW() / 2
        };
        for (SlotPayline line : winners) {
            int color = switch (line.marker()) {
                case 1 -> 0xeeffe46b;
                case 2 -> 0xee6cf0e8;
                default -> 0xeeff87b2;
            };
            // Frame the 3 winning cells
            for (int reel = 0; reel < 3; reel++) {
                int row = line.rowForReel(reel);
                int cx = colCenters[reel];
                int cy = rowCenters[row];
                int half = m.symbolSize() / 2 + 2;
                graphics.fill(cx - half, cy - half, cx + half, cy - half + 2, color);
                graphics.fill(cx - half, cy + half - 2, cx + half, cy + half, color);
                graphics.fill(cx - half, cy - half, cx - half + 2, cy + half, color);
                graphics.fill(cx + half - 2, cy - half, cx + half, cy + half, color);
            }
            // Draw crisp pixel beam between reel 0 -> reel 1 -> reel 2 centers
            drawLineSegment(graphics, colCenters[0], rowCenters[line.rowForReel(0)],
                    colCenters[1], rowCenters[line.rowForReel(1)], color);
            drawLineSegment(graphics, colCenters[1], rowCenters[line.rowForReel(1)],
                    colCenters[2], rowCenters[line.rowForReel(2)], color);
        }
    }

    private static void drawLineSegment(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps == 0) {
            return;
        }
        for (int i = 0; i <= steps; i += 2) {
            int px = x0 + (x1 - x0) * i / steps;
            int py = y0 + (y1 - y0) * i / steps;
            graphics.fill(px - 1, py - 1, px + 2, py + 2, color);
        }
    }

    private static void drawStar(GuiGraphics graphics, int cx, int cy, int color) {
        graphics.fill(cx - 1, cy - 4, cx + 2, cy + 5, color);
        graphics.fill(cx - 4, cy - 1, cx + 5, cy + 2, color);
        graphics.fill(cx - 2, cy - 2, cx + 3, cy + 3, color);
        graphics.fill(cx, cy, cx + 1, cy + 1, 0xffffffff);
    }

    private static void drawPaytableOverlay(GuiGraphics graphics, Font font, TableStage.Area stage, String wagerRangeText) {
        int pad = 12;
        TableStage.Area box = new TableStage.Area(stage.x() + pad, stage.y() + pad,
                stage.width() - 2 * pad, stage.height() - 2 * pad);
        graphics.fill(stage.x() + 3, stage.y() + 3, stage.right() - 3, stage.bottom() - 3, 0xb8120c20);
        TableChrome.panel(graphics, box, 0xff221836, GOLD);

        int cx = box.x() + box.width() / 2;
        graphics.drawCenteredString(font, Component.translatable("screen.cobbleroyale.slots.paytable_title"),
                cx, box.y() + 6, GOLD);
        graphics.drawCenteredString(font, Component.translatable("screen.cobbleroyale.slots.paytable_lines"),
                cx, box.y() + 18, MUTED);

        SlotRules defaults = SlotRules.defaults();
        SlotSymbol[] order = {SlotSymbol.STAR, SlotSymbol.BERRY, SlotSymbol.ULTRA_BALL, SlotSymbol.GREAT_BALL, SlotSymbol.POKE_BALL};
        int startY = box.y() + 32;
        int rowH = Math.max(14, Math.min(22, (box.height() - 48) / order.length));
        int iconSize = Math.min(16, rowH - 2);
        int leftCol = box.x() + 14;
        for (int i = 0; i < order.length; i++) {
            SlotSymbol sym = order[i];
            int y = startY + i * rowH;
            if (y + rowH > box.bottom() - 14) {
                break;
            }
            for (int k = 0; k < 3; k++) {
                TableStage.symbol(graphics, sym.ordinal(), leftCol + k * (iconSize + 2), y, iconSize);
            }
            Component symName = Component.translatable("casino.cobbleroyale.symbol." + sym.id());
            graphics.drawString(font, symName, leftCol + 3 * (iconSize + 2) + 8, y + (iconSize - font.lineHeight) / 2, TEXT, false);
            String payoutTxt = "×" + defaults.tripleMultipliers().get(sym);
            graphics.drawString(font, payoutTxt, box.right() - font.width(payoutTxt) - 14,
                    y + (iconSize - font.lineHeight) / 2, sym == SlotSymbol.STAR ? GOLD : 0xff9ef0ac, false);
        }
        String footerTxt = Component.translatable("screen.cobbleroyale.slots.paytable_footer",
                wagerRangeText == null || wagerRangeText.isEmpty() ? "1–10M" : wagerRangeText).getString();
        graphics.drawCenteredString(font, footerTxt, cx, box.bottom() - 12, MUTED);
    }

    static void drawBlackjackStage(GuiGraphics graphics, Font font, TableStage.Theme theme,
                                   ReferenceScreenLayout layout, Cards cards,
                                   String dealerScore, String ownScore, String activeStake,
                                   String seatsInfo, String bannerText, boolean bannerWin,
                                   String handTypeLabel, String tutorTip, boolean showGuide) {
        TableStage.Area stage = layout.stage();
        TableChrome.panel(graphics, stage, theme.caseColor, theme.rim);
        graphics.blit(theme.felt, stage.x() + 3, stage.y() + 3,
                stage.width() - 6, stage.height() - 6, 0, 0, 64, 64, 64, 64);

        // Subtle gold inner table line
        graphics.fill(stage.x() + 7, stage.y() + 7, stage.right() - 7, stage.y() + 8, 0x55ffd18b);
        graphics.fill(stage.x() + 7, stage.bottom() - 8, stage.right() - 7, stage.bottom() - 7, 0x55ffd18b);

        int rightReserve = layout.actionBox().width() + 14;
        int leftReserve = stage.width() >= 300 ? 64 : 8;
        int centerX = stage.x() + leftReserve;
        int centerW = Math.max(80, stage.width() - leftReserve - rightReserve);

        // Left decorative chip stack + current bet readout
        if (leftReserve >= 50) {
            int chipCx = stage.x() + 28;
            int chipBaseY = stage.y() + stage.height() / 2 - 4;
            drawFeltChipStack(graphics, chipCx, chipBaseY);
            if (activeStake != null && !activeStake.isEmpty() && !activeStake.equals("0")) {
                graphics.drawCenteredString(font, activeStake, chipCx, chipBaseY + 14, GOLD);
            }
            if (seatsInfo != null && !seatsInfo.isEmpty()) {
                graphics.drawCenteredString(font, seatsInfo, chipCx, stage.bottom() - 18, MUTED);
            }
        }

        // Right top deck stack above action buttons
        if (stage.height() >= 100 && layout.actionBox().y() - stage.y() >= 22) {
            int deckX = layout.actionBox().x() + layout.actionBox().width() / 2 - 11;
            int deckY = stage.y() + 6;
            graphics.blit(CARD_ART, deckX + 3, deckY + 2, 18, 24, CARD_W, 0, CARD_W, CARD_H, 64, 48);
            graphics.blit(CARD_ART, deckX, deckY, 18, 24, CARD_W, 0, CARD_W, CARD_H, 64, 48);
        }

        // Center green felt: Dealer's Hand (4 slots), central BLACKJACK ribbon, Player's Hand (4 slots)
        int tipReserve = tutorTip != null && !tutorTip.isEmpty() && stage.height() >= 120 ? 15 : 0;
        int midBannerH = stage.height() >= 130 ? 20 : 14;
        int handAvailH = Math.max(24, (stage.height() - midBannerH - tipReserve - 20) / 2);
        int dealerTop = stage.y() + 8;
        int bannerY = dealerTop + handAvailH + 2;
        int playerTop = bannerY + midBannerH + 2;

        String dealerCaption = Component.translatable("screen.cobbleroyale.blackjack.dealer_hand",
                dealerScore == null || dealerScore.isEmpty() ? "?" : dealerScore).getString();
        drawCardSlotsRow(graphics, font, dealerCaption, new TableStage.Area(centerX, dealerTop, centerW, handAvailH),
                cards.shared(), 4, cards.hiddenDealerCard(), 0xffd4a057);

        // Center BLACKJACK emblem / live result banner
        String midLabel = bannerText != null && !bannerText.isEmpty()
                ? bannerText
                : Component.translatable("screen.cobbleroyale.blackjack.banner").getString();
        int bw = Math.min(centerW - 8, Math.max(96, font.width(midLabel) + 22));
        int bx = centerX + (centerW - bw) / 2;
        TableChrome.panel(graphics, new TableStage.Area(bx, bannerY, bw, midBannerH),
                bannerWin ? 0xff4c3814 : 0xff12332c, bannerWin ? GOLD : 0xffba8e54);
        graphics.drawCenteredString(font, midLabel, centerX + centerW / 2,
                bannerY + (midBannerH - font.lineHeight) / 2, bannerWin ? 0xfffff29e : GOLD);

        String ownBase = Component.translatable("screen.cobbleroyale.blackjack.player_hand",
                ownScore == null || ownScore.isEmpty() ? "0" : ownScore).getString();
        String ownCaption = handTypeLabel != null && !handTypeLabel.isEmpty()
                ? ownBase + " (" + handTypeLabel + ")"
                : ownBase;
        drawCardSlotsRow(graphics, font, ownCaption, new TableStage.Area(centerX, playerTop, centerW, handAvailH),
                cards.own(), 4, false, 0xffd4a057);

        if (tipReserve > 0) {
            int ty = stage.bottom() - 16;
            TableChrome.panel(graphics, new TableStage.Area(centerX + 4, ty, centerW - 8, 13), 0xd8182e2b, 0xff69c9a8);
            graphics.drawCenteredString(font, fit(font, tutorTip, centerW - 18),
                    centerX + centerW / 2, ty + 2, 0xffb6f7dc);
        }

        if (showGuide) {
            drawBlackjackGuideModal(graphics, font, stage);
        }
    }

    private static void drawBlackjackGuideModal(GuiGraphics graphics, Font font, TableStage.Area stage) {
        TableStage.Area box = CasinoUiComponents.drawModal(graphics, font, stage,
                Component.translatable("screen.cobbleroyale.blackjack.guide_title"), GOLD);
        String[] keys = {
                "screen.cobbleroyale.blackjack.guide_1",
                "screen.cobbleroyale.blackjack.guide_2",
                "screen.cobbleroyale.blackjack.guide_3",
                "screen.cobbleroyale.blackjack.guide_4",
                "screen.cobbleroyale.blackjack.guide_5"
        };
        int y = box.y() + 22;
        int lineStep = Math.max(12, (box.height() - 32) / keys.length);
        for (String key : keys) {
            if (y + 10 > box.bottom() - 6) break;
            CasinoUiComponents.drawFit(graphics, font, Component.translatable(key).getString(),
                    box.x() + 10, y, box.width() - 20, TEXT);
            y += lineStep;
        }
    }

    static void drawPokerStage(GuiGraphics graphics, Font font, TableStage.Theme theme,
                               ReferenceScreenLayout layout, Cards cards,
                               String opponentSummary, String aiLastMove, String potInfo,
                               String ownSummary, boolean opponentHasHiddenCards,
                               String dealerName, String educationalNote, boolean vsAiMode) {
        TableStage.Area stage = layout.stage();
        TableChrome.panel(graphics, stage, theme.caseColor, theme.rim);
        graphics.blit(theme.felt, stage.x() + 3, stage.y() + 3,
                stage.width() - 6, stage.height() - 6, 0, 0, 64, 64, 64, 64);

        int pad = 6;
        int innerX = stage.x() + pad;
        int innerW = stage.width() - 2 * pad;
        int cx = stage.x() + stage.width() / 2;

        // Top opponent bar + optional 2 face-down cards + explicit [AI] & Dealer (D) badges
        int oppH = stage.height() >= 150 ? 28 : 16;
        TableStage.Area oppBar = new TableStage.Area(innerX, stage.y() + 5, innerW, oppH);
        TableChrome.panel(graphics, oppBar, 0xff192642, 0xff6e92cc);
        String oppText = opponentSummary != null && !opponentSummary.isEmpty()
                ? opponentSummary
                : Component.translatable("screen.cobbleroyale.poker.waiting_opponent").getString();
        int textLeft = oppBar.x() + 6;
        if (oppH >= 24 && opponentHasHiddenCards) {
            int cardY = oppBar.y() + 3;
            graphics.blit(CARD_ART, oppBar.x() + 6, cardY, 15, 21, CARD_W, 0, CARD_W, CARD_H, 64, 48);
            graphics.blit(CARD_ART, oppBar.x() + 23, cardY, 15, 21, CARD_W, 0, CARD_W, CARD_H, 64, 48);
            textLeft = oppBar.x() + 44;
        }
        if (vsAiMode) {
            CasinoUiComponents.drawBadge(graphics, font, textLeft, oppBar.y() + 3, "IA", 0xff284f8c, GOLD, GOLD);
            textLeft += font.width("IA") + 12;
        }
        if (dealerName != null && !dealerName.isEmpty() && oppText.contains(dealerName)) {
            CasinoUiComponents.drawBadge(graphics, font, textLeft, oppBar.y() + 3, "D", 0xffd9a13b, 0xfffff4b8, INK);
            textLeft += font.width("D") + 12;
        }
        int availOppW = Math.max(20, oppBar.right() - textLeft - 6);
        if (oppH >= 24) {
            graphics.drawString(font, fit(font, oppText, availOppW), textLeft, oppBar.y() + 4, TEXT, false);
            String secondLine = educationalNote != null && !educationalNote.isEmpty() ? educationalNote : aiLastMove;
            if (secondLine != null && !secondLine.isEmpty()) {
                graphics.drawString(font, fit(font, secondLine, availOppW), textLeft, oppBar.y() + 16, GOLD, false);
            }
        } else {
            graphics.drawString(font, fit(font, oppText, availOppW), textLeft,
                    oppBar.y() + (oppBar.height() - font.lineHeight) / 2, TEXT, false);
        }

        // Community cards (5 slots) + Your cards (2 slots)
        int bodyTop = oppBar.bottom() + 4;
        int bodyBottom = stage.bottom() - (ownSummary != null && !ownSummary.isEmpty() ? 18 : 6);
        int bodyH = Math.max(36, bodyBottom - bodyTop);
        int commH = bodyH * 54 / 100;
        int ownH = Math.max(20, bodyH - commH - 4);

        String commLabel = potInfo != null && !potInfo.isEmpty()
                ? Component.translatable("screen.cobbleroyale.community").getString() + " · " + potInfo
                : Component.translatable("screen.cobbleroyale.community").getString();
        drawCardSlotsRow(graphics, font, commLabel, new TableStage.Area(innerX, bodyTop, innerW, commH),
                cards.shared(), 5, false, 0xff719acf);

        String ownLabel = Component.translatable("screen.cobbleroyale.your_cards").getString();
        if (dealerName != null && !dealerName.isEmpty() && ownSummary != null && ownSummary.contains(dealerName)) {
            ownLabel = "[D] " + ownLabel;
        }
        drawCardSlotsRow(graphics, font, ownLabel,
                new TableStage.Area(innerX, bodyTop + commH + 4, innerW, ownH),
                cards.own(), 2, false, 0xff719acf);

        if (ownSummary != null && !ownSummary.isEmpty()) {
            graphics.drawCenteredString(font, fit(font, ownSummary, innerW - 8), cx, stage.bottom() - 13, 0xffa6f0b2);
        }
    }

    private static void drawFeltChipStack(GuiGraphics graphics, int cx, int baseY) {
        int[] fills = {0xffeae4d5, 0xff3272b8, 0xffc93b4b};
        int[] offsets = {-8, 0, 8};
        for (int s = 0; s < 3; s++) {
            int sx = cx + offsets[s];
            int count = s == 1 ? 5 : 4;
            for (int layer = 0; layer < count; layer++) {
                int y = baseY - layer * 3 + (s == 1 ? 3 : 0);
                graphics.fill(sx - 6, y - 3, sx + 7, y + 4, INK);
                graphics.fill(sx - 5, y - 2, sx + 6, y + 3, GOLD);
                graphics.fill(sx - 4, y - 2, sx + 5, y + 2, fills[s]);
                graphics.fill(sx - 2, y - 1, sx + 3, y + 1, TableChrome.mix(fills[s], 0xffffff, 3));
            }
        }
    }

    private static void drawCardSlotsRow(GuiGraphics graphics, Font font, String caption, TableStage.Area row,
                                         List<Card> faces, int minSlots, boolean hiddenHole, int trim) {
        int count = Math.max(minSlots, faces.size() + (hiddenHole ? 1 : 0));
        int middle = row.x() + row.width() / 2;
        String fitted = fit(font, caption, row.width() - 8);
        int pillW = Math.min(row.width(), font.width(fitted) + 16);
        int pillH = 12;
        TableChrome.panel(graphics, new TableStage.Area(middle - pillW / 2, row.y(), pillW, pillH), 0xff1e373a, trim);
        graphics.drawCenteredString(font, fitted, middle, row.y() + 2, TEXT);

        int cardTop = row.y() + pillH + 3;
        int availH = row.bottom() - cardTop - 2;
        if (availH < 12) {
            return;
        }
        int h = Math.min(availH, 54);
        int w = Math.max(12, h * CARD_W / CARD_H);
        int maxStride = w + 5;
        int stride = count <= 1 ? 0 : Math.min(maxStride, Math.max(10, (row.width() - w - 4) / (count - 1)));
        int totalW = w + (count - 1) * stride;
        int startX = row.x() + (row.width() - totalW) / 2;

        for (int idx = 0; idx < count; idx++) {
            int x = startX + idx * stride;
            Card card = idx < faces.size() ? faces.get(idx) : null;
            boolean drawBack = card == null && hiddenHole && idx == faces.size();
            if (card == null && !drawBack) {
                // Crisp empty card slot outline
                TableChrome.panel(graphics, new TableStage.Area(x, cardTop, w, h), 0x8814322d, trim);
                continue;
            }
            int tile = drawBack ? 1 : 0;
            graphics.blit(CARD_ART, x, cardTop, w, h, tile * CARD_W, 0, CARD_W, CARD_H, 64, 48);
            if (card != null) {
                drawCardFace(graphics, font, card, x, cardTop, w, h);
            }
        }
    }

    private static void drawCardFace(GuiGraphics graphics, Font font, Card card, int x, int y, int width, int height) {
        String rank = switch (card.rank()) {
            case ACE -> "A";
            case KING -> "K";
            case QUEEN -> "Q";
            case JACK -> "J";
            default -> Integer.toString(card.rank().highValue());
        };
        int ink = card.suit() == Card.Suit.DIAMONDS || card.suit() == Card.Suit.HEARTS ? 0xffa82548 : INK;
        int suit = card.suit().ordinal() * 8;
        int size = Math.max(5, Math.min(16, height / 3));
        if (height < 24) {
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(x + 2, y + 2, 0);
            pose.scale(0.68F, 0.68F, 1.0F);
            graphics.drawString(font, rank, 0, 0, ink, false);
            pose.popPose();
        } else {
            graphics.drawString(font, rank, x + 4, y + 4, ink, false);
        }
        graphics.blit(CARD_ART, x + (width - size) / 2, y + height * 2 / 3 - size / 2, size, size,
                suit, 32, 8, 8, 64, 48);
    }

    private static String fit(Font font, String value, int maxWidth) {
        if (maxWidth <= 4 || font.width(value) <= maxWidth) {
            return value;
        }
        return font.plainSubstrByWidth(value, Math.max(1, maxWidth - font.width("…"))) + "…";
    }
}
