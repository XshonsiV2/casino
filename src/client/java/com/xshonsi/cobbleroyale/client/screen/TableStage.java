package com.xshonsi.cobbleroyale.client.screen;

import com.mojang.math.Axis;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.client.render.ReelAnimation;
import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.Cards;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.stream.IntStream;

public final class TableStage {
    static final int GOLD = 0xffffd18b;
    static final int TEXT = 0xffffefce;
    static final int MUTED_TEXT = 0xffc3bcae;
    private static final int INK = 0xff191a2b;
    private static final int BOARD_HEIGHT = 45;
    private static final int POCKET_ROW = BOARD_HEIGHT / 3;
    private static final int MIN_POCKET = 13;
    private static final int CARD_W = 20;
    private static final int CARD_H = 28;
    private static final ResourceLocation MARQUEE = gui("marquee");
    private static final ResourceLocation CARD_ART = gui("cards");
    private static final ResourceLocation EUROPEAN_WHEEL = entity("european_roulette_wheel");
    private static final ResourceLocation AMERICAN_WHEEL = entity("american_roulette_wheel");
    private static final List<Pocket> NUMBERS = IntStream.rangeClosed(0, 37).mapToObj(Pocket::new).toList();
    private static final Component DEALER = Component.translatable("screen.cobbleroyale.dealer");
    private static final Component COMMUNITY = Component.translatable("screen.cobbleroyale.community");
    private static final Component YOUR_CARDS = Component.translatable("screen.cobbleroyale.your_cards");

    enum Theme {
        SLOTS(GameKind.SLOTS, 2, 0xff35234e, 0xff9569cf, 0xff6746b6),
        BLACKJACK(GameKind.BLACKJACK, 0, 0xff16443a, 0xffba8e54, 0xff287553),
        EUROPEAN(GameKind.EUROPEAN_ROULETTE, 0, 0xff19484d, 0xff69ac9e, 0xff317b64),
        AMERICAN(GameKind.AMERICAN_ROULETTE, 2, 0xff442741, 0xffb478a1, 0xffab466c),
        POKER(GameKind.POKER, 1, 0xff243456, 0xff7d9cd8, 0xff4469a5);

        final GameKind game;
        final int emblem;
        final int caseColor;
        final int rim;
        final int button;
        final ResourceLocation felt;

        Theme(GameKind game, int emblem, int caseColor, int rim, int button) {
            this.game = game;
            this.emblem = emblem;
            this.caseColor = caseColor;
            this.rim = rim;
            this.button = button;
            felt = gui("felt_" + game.id());
        }

        static Theme forGame(String game) {
            for (Theme theme : values()) {
                if (theme.game.id().equals(game)) {
                    return theme;
                }
            }
            return SLOTS;
        }

        boolean roulette() {
            return this == EUROPEAN || this == AMERICAN;
        }
    }

    public record Area(int x, int y, int width, int height) {
        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }

        public boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < right() && mouseY >= y && mouseY < bottom();
        }
    }

    record Layout(Area play, Area info) {
        static Layout fit(TablePanelLayout panel) {
            Area inner = new Area(panel.left() + 10, panel.statusTop(), panel.width() - 20,
                    panel.statusBottom() - panel.statusTop());
            int gap = panel.gap();
            if (inner.width() >= 370 && inner.height() >= 55) {
                int playWidth = inner.width() - Math.max(110, inner.width() / 4) - gap;
                return new Layout(new Area(inner.x(), inner.y(), playWidth, inner.height()),
                        new Area(inner.x() + playWidth + gap, inner.y(), inner.width() - playWidth - gap, inner.height()));
            }
            int playHeight = inner.height() - gap - 38;
            if (playHeight >= 43) {
                return new Layout(new Area(inner.x(), inner.y(), inner.width(), playHeight),
                        new Area(inner.x(), inner.y() + playHeight + gap, inner.width(), 38));
            }
            return new Layout(new Area(inner.x(), inner.y(), 0, 0), inner);
        }
    }

    record Board(int x, int y, int cell, boolean american, boolean stacked) {
        static Board fit(Area area, boolean american) {
            if (area.height() >= 116 && area.width() >= 13 * MIN_POCKET + 12) {
                int cell = Math.min((area.width() - 12) / 13, 25);
                return new Board(area.x() + (area.width() - cell * 13) / 2, area.bottom() - BOARD_HEIGHT - 8,
                        cell, american, true);
            }
            int cell = Math.min((area.width() - 70) / 13, 25);
            if (cell < MIN_POCKET || area.height() < BOARD_HEIGHT + 8) {
                return new Board(area.x(), area.y(), 0, american, false);
            }
            return new Board(area.right() - cell * 13 - 6, area.y() + (area.height() - BOARD_HEIGHT) / 2, cell, american, false);
        }

        String at(double mouseX, double mouseY) {
            if (cell == 0 || mouseX < x || mouseX >= x + cell * 13 || mouseY < y || mouseY >= y + BOARD_HEIGHT) {
                return null;
            }
            int column = ((int) mouseX - x) / cell;
            int row = (int) mouseY - y;
            return column == 0 ? (american && row < 23 ? "00" : "0") : NUMBERS.get(column * 3 - row / POCKET_ROW).uiLabel();
        }
    }

    record Cabinet(int center, int marqueeWidth, int marqueeTop, int reelTop, int reelHeight, int cell) {
        static Cabinet fit(Area area) {
            int marqueeLimit = Math.min(area.height() > 85 ? 156 : 104, Math.max(64, (area.height() - 30) * 4));
            int marqueeWidth = Math.max(0, Math.min(area.width() - 40, marqueeLimit));
            int marqueeHeight = marqueeWidth / 4;
            int reelHeight = Math.min(146, area.height() - marqueeHeight - 17);
            int top = area.y() + (area.height() - reelHeight - marqueeHeight - 3) / 2;
            int cell = Math.min(76, (area.width() - 62) / ReelAnimation.REELS);
            return new Cabinet(area.x() + area.width() / 2 - 8, marqueeWidth, top,
                    top + marqueeHeight + 3, reelHeight, cell);
        }

        int left() {
            return center - cell * ReelAnimation.REELS / 2;
        }

        int right() {
            return left() + cell * ReelAnimation.REELS;
        }

        Area lever() {
            return new Area(right() + 5, reelTop, 24, Math.max(0, reelHeight + 4));
        }
    }

    record Motion(int phase, int result, float progress) {
        static Motion at(CasinoBlockEntity table, float partialTick, boolean animate) {
            if (table == null || (!animate && table.visualPhase() == 1)) {
                return new Motion(0, -1, 0);
            }
            int duration = table.visualDuration() > 0 ? table.visualDuration() : 40;
            return new Motion(table.visualPhase(), table.visualResult(), (table.visualTicks() + partialTick) / duration);
        }

        int revealed() {
            return phase == 2 ? result : -1;
        }
    }

    private TableStage() {}

    static void draw(GuiGraphics graphics, Font font, Theme theme, Area area, Board board, Cabinet cabinet,
                     Motion motion, Cards cards, String selected, int mouseX, int mouseY, boolean canSpin) {
        if (area.height() == 0) {
            return;
        }
        TableChrome.panel(graphics, area, theme.caseColor, theme.rim);
        graphics.blit(theme.felt, area.x() + 3, area.y() + 3, area.width() - 6, area.height() - 6, 0, 0, 64, 64, 64, 64);
        switch (theme.game) {
            case SLOTS -> slots(graphics, cabinet, motion, canSpin && cabinet.lever().contains(mouseX, mouseY));
            case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> roulette(graphics, font, area, board, motion, selected, mouseX, mouseY);
            case BLACKJACK, POKER -> cards(graphics, font, theme == Theme.POKER, area, cards);
        }
    }

    static void symbol(GuiGraphics graphics, int symbol, int x, int y, int size) {
        int cell = ReelAnimation.SYMBOL_SIZE;
        graphics.blit(ReelAnimation.TEXTURE, x, y, size, size, symbol * cell, 0,
                cell, cell, ReelAnimation.ATLAS_WIDTH, ReelAnimation.ATLAS_HEIGHT);
    }

    private static void slots(GuiGraphics graphics, Cabinet cabinet, Motion motion, boolean hoverLever) {
        boolean jackpot = ReelAnimation.jackpot(motion.revealed());
        int reelTop = cabinet.reelTop();
        int reelHeight = cabinet.reelHeight();
        int reelBottom = reelTop + reelHeight;
        int bannerWidth = cabinet.marqueeWidth();
        graphics.blit(MARQUEE, cabinet.center() - bannerWidth / 2, cabinet.marqueeTop(),
                bannerWidth, bannerWidth / 4, 0, 0, 96, 24, 96, 24);
        if (reelHeight < 14) {
            return;
        }
        int cell = cabinet.cell();
        int left = cabinet.left();
        int right = cabinet.right();
        int centerY = (reelTop + reelBottom) / 2;
        int trim = jackpot ? 0xffffedb0 : 0xfff2b350;
        TableChrome.panel(graphics, new Area(left - 12, reelTop - 2, right - left + 24, reelHeight + 5),
                0xff573070, 0xffa46ac4);
        graphics.fill(left - 3, reelTop - 2, right + 3, reelBottom + 2, trim);

        for (int reel = 0; reel < ReelAnimation.REELS; reel++) {
            int x = left + reel * cell;
            int size = Math.min(cell - 10, Math.min(47, reelHeight - 4));
            ReelAnimation.Frame frame = ReelAnimation.frame(reel, motion.phase(), motion.result(), motion.progress());
            graphics.fill(x, reelTop, x + cell, reelBottom, INK);
            graphics.fill(x + 1, reelTop, x + cell - 1, reelBottom, trim);
            graphics.fill(x + 3, reelTop + 2, x + cell - 3, reelBottom - 2, 0xffded8e9);
            int stripe = Math.max(3, size / 2);
            graphics.fill(x + 3, centerY - stripe, x + cell - 3, centerY + stripe, 0xfffff0ce);
            graphics.fill(x + 3, centerY - stripe, x + cell - 3, centerY - stripe + 1, 0xfffffae3);
            graphics.enableScissor(x + 2, reelTop + 2, x + cell - 2, reelBottom - 2);
            try {
                int y = centerY - size / 2;
                int iconX = x + (cell - size) / 2;
                if (frame.rolling() || reelHeight >= 65) {
                    int stride = size + 2;
                    int shift = Math.round(frame.offset() * stride);
                    for (int row = -1; row <= 1; row++) {
                        symbol(graphics, frame.symbol(row), iconX, y + row * stride - shift, size);
                    }
                } else {
                    symbol(graphics, frame.symbol(0), iconX, y, size);
                }
                int shadow = Math.min(12, (reelHeight - 4) / 5);
                graphics.fill(x + 3, reelTop + 2, x + cell - 3, reelTop + shadow + 2, 0x70443862);
                graphics.fill(x + 3, reelBottom - shadow - 2, x + cell - 3, reelBottom - 2, 0x70443862);
            } finally {
                graphics.disableScissor();
            }
        }
        int payline = jackpot ? trim : 0xff83f3e9;
        graphics.fill(left - 10, centerY - 3, left - 5, centerY + 4, payline);
        graphics.fill(left - 5, centerY - 1, left - 3, centerY + 2, payline);
        graphics.fill(right + 5, centerY - 3, right + 10, centerY + 4, payline);
        graphics.fill(right + 3, centerY - 1, right + 5, centerY + 2, payline);
        int leverX = cabinet.lever().x() + 12;
        int knob = reelTop + 1 + (motion.phase() == 1 ? Math.min(12, reelHeight / 4) : 0);
        int base = reelBottom - 5;
        graphics.fill(leverX - 8, base - 1, leverX + 7, base + 6, INK);
        graphics.fill(leverX - 2, knob + 4, leverX + 2, base + 2, trim);
        graphics.fill(leverX - 6, knob + 2, leverX + 6, knob + 9, hoverLever ? GOLD : 0xffd75a58);
        graphics.fill(leverX - 4, knob, leverX + 4, knob + 7, hoverLever ? GOLD : 0xffd75a58);
        graphics.fill(leverX - 3, knob + 1, leverX + 2, knob + 3, 0xffffa977);
    }

    private static void roulette(GuiGraphics graphics, Font font, Area area, Board board, Motion motion,
                                 String selected, int mouseX, int mouseY) {
        boolean besideBoard = board.cell() != 0 && !board.stacked();
        int available = besideBoard ? board.x() - area.x() : area.width();
        int availableHeight = board.stacked() ? board.y() - area.y() : area.height();
        int size = Math.min(Math.min(availableHeight - 10, available - 8), 130);
        int centerX = area.x() + available / 2;
        int centerY = area.y() + availableHeight / 2;
        int result = motion.result();
        var wheel = RouletteGame.wheelOrder(board.american());
        int index = result >= 0 && result < NUMBERS.size() ? Math.max(0, wheel.indexOf(NUMBERS.get(result))) : 0;
        float target = 360F * index / wheel.size();
        float angle = motion.phase() == 1 ? -(1440 + target) * ReelAnimation.easeOut(motion.progress()) : -target;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(centerX, centerY, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        graphics.blit(board.american() ? AMERICAN_WHEEL : EUROPEAN_WHEEL, -size / 2, -size / 2, size, size,
                0, 0, 256, 256, 256, 256);
        pose.popPose();
        int pointer = centerY - size / 2;
        graphics.fill(centerX - 3, pointer - 1, centerX + 4, pointer + 1, GOLD);
        graphics.fill(centerX - 1, pointer + 1, centerX + 2, pointer + 4, GOLD);
        if (motion.revealed() >= 0 && result < NUMBERS.size()) {
            String value = NUMBERS.get(result).uiLabel();
            int half = font.width(value) / 2 + 5;
            graphics.fill(centerX - half, centerY - 7, centerX + half + 1, centerY + 7, GOLD);
            graphics.fill(centerX - half + 1, centerY - 6, centerX + half, centerY + 6, INK);
            graphics.drawCenteredString(font, value, centerX, centerY - 4, TEXT);
        }
        if (board.cell() == 0) {
            return;
        }
        String hovered = board.at(mouseX, mouseY);
        boolean american = board.american();
        if (american) {
            pocket(graphics, font, board, Pocket.DOUBLE_ZERO, 0, 0, 22, selected, hovered, motion.revealed());
            pocket(graphics, font, board, NUMBERS.getFirst(), 0, 23, 21, selected, hovered, motion.revealed());
        } else {
            pocket(graphics, font, board, NUMBERS.getFirst(), 0, 0, BOARD_HEIGHT - 1, selected, hovered, motion.revealed());
        }
        for (int column = 1; column <= 12; column++) {
            for (int row = 0; row < 3; row++) {
                pocket(graphics, font, board, NUMBERS.get(column * 3 - row), column, row * POCKET_ROW,
                        POCKET_ROW - 1, selected, hovered, motion.revealed());
            }
        }
    }

    private static void pocket(GuiGraphics graphics, Font font, Board board, Pocket pocket, int column, int top,
                               int height, String selected, String hovered, int winner) {
        int x = board.x() + column * board.cell();
        int y = board.y() + top;
        String label = pocket.uiLabel();
        int color = switch (pocket.color()) {
            case RED -> 0xffa13952;
            case BLACK -> 0xff262638;
            case GREEN -> 0xff237353;
        };
        boolean focused = label.equals(selected) || selected != null && label.equals(hovered);
        int trim = pocket.number() == winner || focused ? GOLD : 0xff615370;
        graphics.fill(x, y, x + board.cell() - 1, y + height, trim);
        graphics.fill(x + 1, y + 1, x + board.cell() - 2, y + height - 1, color);
        graphics.drawCenteredString(font, label, x + board.cell() / 2, y + (height - font.lineHeight) / 2, TEXT);
    }

    private static void cards(GuiGraphics graphics, Font font, boolean poker, Area area, Cards cards) {
        boolean stacked = area.height() >= 82 || area.width() < 144;
        int gap = 7;
        int rowHeight = stacked ? (area.height() - 2 * gap) / 2 : area.height() - 2 * gap;
        int rowWidth = stacked ? area.width() - 2 * gap : (area.width() - 3 * gap) / 2;
        int x = area.x() + gap;
        int y = area.y() + gap;
        boolean rack = stacked && rowWidth >= 224 && rowHeight >= 46;
        int inset = rack ? 30 : 0;
        int trim = poker ? 0xff719acf : 0xffd4a057;
        int handPlaces = !poker && rack ? 3 : 2;
        cardRow(graphics, font, poker ? COMMUNITY : DEALER, new Area(x + inset, y, rowWidth - 2 * inset, rowHeight),
                cards.shared(), poker ? 5 : handPlaces, cards.hiddenDealerCard(), trim);
        int nextX = stacked ? x : x + rowWidth + gap;
        int nextY = stacked ? y + rowHeight + gap : y;
        cardRow(graphics, font, YOUR_CARDS, new Area(nextX + inset, nextY, rowWidth - 2 * inset, rowHeight),
                cards.own(), handPlaces, false, trim);
        if (rack) {
            graphics.blit(CARD_ART, x + rowWidth - 23, y + 8, 20, 28, CARD_W, 0, CARD_W, CARD_H, 64, 48);
            graphics.blit(CARD_ART, x + rowWidth - 26, y + 5, 20, 28, CARD_W, 0, CARD_W, CARD_H, 64, 48);
            graphics.blit(CARD_ART, x + 3, y + 10, 24, 32, 32, 32, 12, 16, 64, 48);
        }
    }

    private static void cardRow(GuiGraphics graphics, Font font, Component caption, Area row, List<Card> faces,
                                int places, boolean hidden, int trim) {
        int count = Math.max(places, faces.size() + (hidden ? 1 : 0));
        int h = Math.min(row.height() - 12, 52);
        String label = font.substrByWidth(caption, row.width() - 4).getString();
        int middle = row.x() + row.width() / 2;
        int halfLabel = Math.min(row.width() / 2, (font.width(label) + 18) / 2);
        if (halfLabel > 6) {
            TableChrome.panel(graphics, new Area(middle - halfLabel, row.y() - 2, 2 * halfLabel, 13), 0xff233b40, trim);
        }
        graphics.drawCenteredString(font, label, middle, row.y(), TEXT);
        if (h < 10) {
            return;
        }
        int w = Math.max(10, h * CARD_W / CARD_H);
        int stride = Math.min(w + 4, (row.width() - w - 2) / Math.max(1, count - 1));
        int left = row.x() + (row.width() - w - (count - 1) * stride) / 2;
        int y = row.y() + 11;
        for (int index = 0; index < count; index++) {
            Card card = index < faces.size() ? faces.get(index) : null;
            int tile = card != null ? 0 : (hidden && index == faces.size() ? 1 : 2);
            int x = left + index * stride;
            if (tile == 2) {
                TableChrome.panel(graphics, new Area(x, y, w, h), 0xff193b39, trim);
                continue;
            }
            graphics.blit(CARD_ART, x, y, w, h, tile * CARD_W, 0, CARD_W, CARD_H, 64, 48);
            if (card != null) {
                face(graphics, font, card, x, y, w, h);
            }
        }
    }

    private static void face(GuiGraphics graphics, Font font, Card card, int x, int y, int width, int height) {
        String rank = switch (card.rank()) {
            case ACE -> "A";
            case KING -> "K";
            case QUEEN -> "Q";
            case JACK -> "J";
            default -> Integer.toString(card.rank().highValue());
        };
        int ink = card.suit() == Card.Suit.DIAMONDS || card.suit() == Card.Suit.HEARTS ? 0xff9f294b : INK;
        int suit = card.suit().ordinal() * 8;
        int size = Math.max(4, Math.min(16, height / 3));
        if (height < 21) {
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(x + 2, y + 2, 0);
            pose.scale(.67F, .67F, 1);
            graphics.drawString(font, rank, 0, 0, ink, false);
            pose.popPose();
        } else {
            graphics.drawString(font, rank, x + 4, y + 5, ink, false);
        }
        graphics.blit(CARD_ART, x + (width - size) / 2, y + height * 2 / 3 - size / 2, size, size,
                suit, 32, 8, 8, 64, 48);
    }

    private static ResourceLocation gui(String name) {
        return CobbleRoyale.id("textures/gui/" + name + ".png");
    }

    private static ResourceLocation entity(String name) {
        return CobbleRoyale.id("textures/entity/" + name + ".png");
    }
}
