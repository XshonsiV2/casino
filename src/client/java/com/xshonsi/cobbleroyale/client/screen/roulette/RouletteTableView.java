package com.xshonsi.cobbleroyale.client.screen.roulette;

import com.mojang.math.Axis;
import com.xshonsi.cobbleroyale.client.render.ReelAnimation;
import com.xshonsi.cobbleroyale.client.render.chips.ChipRenderer;
import com.xshonsi.cobbleroyale.client.render.textures.RoyaleTextures;
import com.xshonsi.cobbleroyale.client.screen.RouletteScreenLayout;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleChrome;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.GameTheme;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.BetType;
import com.xshonsi.cobbleroyale.game.roulette.OutsideBet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteBoardGeometry;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.roulette.RouletteLayout;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.RouletteChip;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.RouletteState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Distinct European (emerald + dark wood, single 0) and American (burgundy + charcoal + gold, 0/00)
 * Roulette views with zero spin overlap, pixel-exact board hit geometry, non-obscuring chip stacks,
 * metallic wheel framing, and compact non-predictive history strip.
 */
public final class RouletteTableView {
    private static final Pocket[] POCKETS = new Pocket[38];
    private static final int[] EURO_WHEEL_INDEX = new int[38];
    private static final int[] AMER_WHEEL_INDEX = new int[38];

    private static final int RED_CELL = 0xFFA4293E;
    private static final int BLACK_CELL = 0xFF1B1E26;
    private static final int GREEN_CELL = 0xFF166B4B;

    static {
        for (int i = 0; i < POCKETS.length; i++) {
            POCKETS[i] = new Pocket(i);
        }
        List<Pocket> euro = RouletteGame.wheelOrder(false);
        for (int i = 0; i < euro.size(); i++) {
            EURO_WHEEL_INDEX[euro.get(i).number()] = i;
        }
        List<Pocket> amer = RouletteGame.wheelOrder(true);
        for (int i = 0; i < amer.size(); i++) {
            AMER_WHEEL_INDEX[amer.get(i).number()] = i;
        }
    }

    private RouletteTableView() {}

    public static void drawHistory(GuiGraphics graphics, Font font, UiRect area,
                                   List<Integer> history, GameTheme theme) {
        RoyaleChrome.drawOrnateFrame(graphics, area, RoyalePalette.CHARCOAL, theme.frameTrim, false);
        Component label = Component.translatable("screen.cobbleroyale.roulette.history");
        int x = area.x() + 6;
        int y = area.centerY() - font.lineHeight / 2;
        graphics.drawString(font, label, x, y, RoyalePalette.TEXT_MUTED, false);
        x += font.width(label) + 6;
        if (history.isEmpty()) {
            graphics.drawString(font, "—", x, y, RoyalePalette.TEXT_MUTED, false);
            return;
        }
        int pillH = Math.max(9, area.height() - 4);
        int pillY = area.y() + (area.height() - pillH) / 2;
        for (int index = 0; index < history.size(); index++) {
            int num = history.get(index);
            if (num < 0 || num >= POCKETS.length) {
                continue;
            }
            Pocket pocket = POCKETS[num];
            String txt = pocket.uiLabel();
            int pillW = Math.max(15, font.width(txt) + 6);
            if (x + pillW > area.right() - 4) {
                break;
            }
            int bg = pocketColor(pocket);
            int border = index == 0 ? RoyalePalette.BRIGHT_GOLD : RoyalePalette.BORDER_DISABLED;
            graphics.fill(x, pillY, x + pillW, pillY + pillH, border);
            graphics.fill(x + 1, pillY + 1, x + pillW - 1, pillY + pillH - 1, bg);
            graphics.drawCenteredString(font, txt, x + pillW / 2,
                    pillY + (pillH - font.lineHeight) / 2 + 1, RoyalePalette.TEXT_PRIMARY);
            x += pillW + 2;
        }
    }

    public static void renderStage(GuiGraphics graphics, Font font, GameTheme theme,
                                   RouletteScreenLayout layout, RouletteBoardGeometry geometry,
                                   int phase, int result, float progress, RouletteState state,
                                   RouletteBoardGeometry.Anchor activeAnchor, boolean showWheelTab,
                                   boolean bettingOpen) {
        UiRect stage = new UiRect(layout.stage().x(), layout.stage().y(), layout.stage().width(), layout.stage().height());
        RoyaleChrome.drawOrnateFrame(graphics, stage, theme.outerCase, theme.frameTrim, true);
        graphics.blit(theme.feltTexture, stage.x() + 3, stage.y() + 3,
                stage.width() - 6, stage.height() - 6, 0, 0, 64, 64, 64, 64);

        boolean american = theme.isAmericanRoulette();
        boolean spinning = phase == 1;
        boolean showing = phase == 2 && result >= 0 && result < POCKETS.length;
        Pocket winner = showing ? POCKETS[result] : null;

        if (layout.tabbed()) {
            if (showWheelTab || spinning) {
                drawWheel(graphics, font,
                        layout.wheelBox().x() + layout.wheelBox().width() / 2,
                        layout.wheelBox().y() + layout.wheelBox().height() / 2,
                        layout.wheelDiameter(), american, phase, result, progress);
            } else {
                drawBoard(graphics, font, theme, geometry, state, activeAnchor, winner, bettingOpen);
            }
            return;
        }

        // Stacked desktop layout: during spin, wheel smoothly takes center stage WITHOUT overlapping the board
        if (spinning) {
            float zoom = ReelAnimation.easeOut(Math.min(1.0F, progress * 5.0F));
            int baseCx = layout.wheelBox().x() + layout.wheelBox().width() / 2;
            int baseCy = layout.wheelBox().y() + layout.wheelBox().height() / 2;
            int targetDiam = Math.max(layout.wheelDiameter(),
                    Math.min(stage.width() - 18, (int) (stage.height() * 0.88F)));
            int cx = Math.round(Mth.lerp(zoom, baseCx, stage.centerX()));
            int cy = Math.round(Mth.lerp(zoom, baseCy, stage.centerY()));
            int diam = Math.round(Mth.lerp(zoom, layout.wheelDiameter(), targetDiam));
            drawWheel(graphics, font, cx, cy, diam, american, phase, result, progress);
            return;
        }

        drawBoard(graphics, font, theme, geometry, state, activeAnchor, winner, bettingOpen);
        drawWheel(graphics, font,
                layout.wheelBox().x() + layout.wheelBox().width() / 2,
                layout.wheelBox().y() + layout.wheelBox().height() / 2,
                layout.wheelDiameter(), american, phase, result, progress);
    }

    private static void drawWheel(GuiGraphics graphics, Font font, int centerX, int centerY,
                                  int size, boolean american, int phase, int result, float progress) {
        int wheelSize = american ? 38 : 37;
        int index = result >= 0 && result < POCKETS.length
                ? (american ? AMER_WHEEL_INDEX[result] : EURO_WHEEL_INDEX[result])
                : 0;
        float target = 360.0F * index / wheelSize;
        float ease = ReelAnimation.easeOut(progress);
        float angle = phase == 1 ? -(1440.0F + target) * ease : -target;

        // Subtle metallic rim halo & recessed shadow behind wheel
        int half = size / 2;
        graphics.fill(centerX - half - 2, centerY - half - 1, centerX + half + 3, centerY + half + 3,
                RoyalePalette.withAlpha(RoyalePalette.OBSIDIAN, 110));

        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(centerX, centerY, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        graphics.blit(american ? RoyaleTextures.AMERICAN_WHEEL : RoyaleTextures.EUROPEAN_WHEEL,
                -half, -half, size, size, 0, 0, 256, 256, 256, 256);
        pose.popPose();

        // Top gilded brass pointer needle
        int pointerY = centerY - half;
        graphics.fill(centerX - 4, pointerY - 2, centerX + 5, pointerY + 1, RoyalePalette.OBSIDIAN);
        graphics.fill(centerX - 3, pointerY - 1, centerX + 4, pointerY + 1, RoyalePalette.ANTIQUE_GOLD);
        graphics.fill(centerX - 2, pointerY + 1, centerX + 3, pointerY + 4, RoyalePalette.BRIGHT_GOLD);
        graphics.fill(centerX - 1, pointerY + 4, centerX + 2, pointerY + 6, 0xFFFFF8DC);

        // Ivory ball orbiting counter-clockwise and resting cleanly inside server winning pocket
        if (phase == 1 || (phase == 2 && result >= 0 && result < POCKETS.length)) {
            float remaining = phase == 1 ? 1.0F - ease : 0.0F;
            float ballRadians = 5.0F * Mth.TWO_PI * remaining;
            float ballRadius = size * (0.355F + 0.075F * remaining);
            int bx = centerX + Math.round(Mth.sin(ballRadians) * ballRadius);
            int by = centerY - Math.round(Mth.cos(ballRadians) * ballRadius);
            int r = Math.max(2, size / 44);
            graphics.fill(bx - r - 1, by - r - 1, bx + r + 2, by + r + 2, RoyalePalette.OBSIDIAN);
            graphics.fill(bx - r, by - r, bx + r + 1, by + r + 1, RoyalePalette.IVORY);
            graphics.fill(bx - r, by - r, bx, by, 0xFFFFFFFF);
        }

        // Winning pocket crest centered on wheel hub after reveal
        if (phase == 2 && result >= 0 && result < POCKETS.length) {
            Pocket win = POCKETS[result];
            String value = win.uiLabel();
            int bw = Math.max(12, font.width(value) / 2 + 6);
            graphics.fill(centerX - bw - 1, centerY - 9, centerX + bw + 2, centerY + 9, RoyalePalette.OBSIDIAN);
            graphics.fill(centerX - bw, centerY - 8, centerX + bw + 1, centerY + 8, RoyalePalette.BRIGHT_GOLD);
            graphics.fill(centerX - bw + 1, centerY - 7, centerX + bw, centerY + 7, pocketColor(win));
            graphics.drawCenteredString(font, value, centerX, centerY - 4, RoyalePalette.TEXT_PRIMARY);
        }
    }

    private static void drawBoard(GuiGraphics graphics, Font font, GameTheme theme,
                                  RouletteBoardGeometry geometry, RouletteState state,
                                  RouletteBoardGeometry.Anchor activeAnchor, Pocket winner,
                                  boolean bettingOpen) {
        Bet highlighted = activeAnchor == null ? null : activeAnchor.bet();
        int borderDefault = theme.isAmericanRoulette() ? 0xFF7D5D42 : RoyalePalette.ANTIQUE_GOLD;
        int outsideBase = theme.isAmericanRoulette() ? RoyalePalette.BURGUNDY_DEEP : RoyalePalette.DARK_EMERALD;

        // 1. Inside cells (0 / 00 + 1..36) aligned 1:1 with RouletteBoardGeometry
        for (RouletteLayout.CellRect cell : geometry.layout().cells()) {
            int x0 = (int) Math.round(geometry.pixelX(cell.x0()));
            int y0 = (int) Math.round(geometry.pixelY(cell.y0()));
            int x1 = (int) Math.round(geometry.pixelX(cell.x1()));
            int y1 = (int) Math.round(geometry.pixelY(cell.y1()));
            boolean isWinner = cell.pocket().equals(winner);
            boolean isCovered = highlighted != null && highlighted.covers(cell.pocket());
            int fill = pocketColor(cell.pocket());
            if (isCovered) {
                fill = RoyalePalette.brighten(fill, 0.24F);
            }
            int trim = isWinner ? 0xFFFFF4A0 : isCovered ? RoyalePalette.BRIGHT_GOLD : borderDefault;
            graphics.fill(x0, y0, x1 - 1, y1 - 1, trim);
            graphics.fill(x0 + 1, y0 + 1, x1 - 2, y1 - 2, fill);
            if (isWinner) {
                graphics.fill(x0 + 1, y0 + 1, x1 - 2, y0 + 2, RoyalePalette.BRIGHT_GOLD);
                graphics.fill(x0 + 1, y1 - 3, x1 - 2, y1 - 2, RoyalePalette.BRIGHT_GOLD);
            }
        }

        // 2. Outside boxes (2:1, dozens, even money)
        for (RouletteBoardGeometry.OutsideBox box : geometry.outsideBoxes()) {
            int x0 = (int) Math.round(geometry.pixelX(box.x0()));
            int y0 = (int) Math.round(geometry.pixelY(box.y0()));
            int x1 = (int) Math.round(geometry.pixelX(box.x1()));
            int y1 = (int) Math.round(geometry.pixelY(box.y1()));
            boolean isSelected = highlighted != null && highlighted.outside() == box.outside();
            boolean isWinnerBox = winner != null && box.outside().matches(winner);
            int fill = switch (box.outside()) {
                case RED -> RED_CELL;
                case BLACK -> BLACK_CELL;
                default -> outsideBase;
            };
            if (isSelected) {
                fill = RoyalePalette.brighten(fill, 0.24F);
            }
            int trim = isWinnerBox ? 0xFFFFF4A0 : isSelected ? RoyalePalette.BRIGHT_GOLD : borderDefault;
            graphics.fill(x0, y0, x1 - 1, y1 - 1, trim);
            graphics.fill(x0 + 1, y0 + 1, x1 - 2, y1 - 2, fill);
        }

        drawBoardChips(graphics, font, geometry, state.chips(), winner);

        // 4. Crisp hover/focus placement reticle
        if (activeAnchor != null && bettingOpen) {
            int ax = markerX(geometry, activeAnchor, 5, false);
            int ay = (int) Math.round(activeAnchor.py());
            graphics.fill(ax - 3, ay - 3, ax + 4, ay + 4, RoyalePalette.OBSIDIAN);
            graphics.fill(ax - 2, ay - 2, ax + 3, ay + 3, RoyalePalette.BRIGHT_GOLD);
            graphics.fill(ax - 1, ay - 1, ax + 2, ay + 2, 0xFFFFF8DC);
        }
        drawBoardLabels(graphics, font, geometry);
    }

    private static void drawBoardLabels(GuiGraphics graphics, Font font, RouletteBoardGeometry geometry) {
        // Reserve each label the same pixel bounds used by the board hit geometry.
        for (RouletteLayout.CellRect cell : geometry.layout().cells()) {
            RoyaleChrome.drawReadout(graphics, font, cell.pocket().uiLabel(),
                    labelBounds(geometry, cell.x0(), cell.y0(), cell.x1(), cell.y1()),
                    RoyalePalette.TEXT_PRIMARY, 1.0F);
        }
        for (RouletteBoardGeometry.OutsideBox box : geometry.outsideBoxes()) {
            RoyaleChrome.drawReadout(graphics, font, shortOutsideLabel(box.outside()),
                    labelBounds(geometry, box.x0(), box.y0(), box.x1(), box.y1()),
                    RoyalePalette.TEXT_PRIMARY, 1.0F);
        }
    }

    private static UiRect labelBounds(RouletteBoardGeometry geometry, double x0, double y0, double x1, double y1) {
        int left = (int) Math.round(geometry.pixelX(x0));
        int top = (int) Math.round(geometry.pixelY(y0));
        int right = (int) Math.round(geometry.pixelX(x1));
        int bottom = (int) Math.round(geometry.pixelY(y1));
        return new UiRect(left + 1, top, right - left - 2, bottom - top);
    }


    private static int markerX(RouletteBoardGeometry geometry, RouletteBoardGeometry.Anchor anchor,
                               int inset, boolean right) {
        int direction = right ? 1 : -1;
        if (anchor.bet().type() == BetType.OUTSIDE) {
            for (RouletteBoardGeometry.OutsideBox box : geometry.outsideBoxes()) {
                if (box.outside() == anchor.bet().outside()) {
                    return (int) Math.round(geometry.pixelX(right ? box.x1() : box.x0())) - direction * inset;
                }
            }
        }
        double offset = anchor.bet().type() == BetType.STRAIGHT
                ? direction * Math.max(0, geometry.cellWidth() / 2 - inset) : 0;
        return (int) Math.round(anchor.px() + offset);
    }

    private static void drawBoardChips(GuiGraphics graphics, Font font, RouletteBoardGeometry geometry,
                                       List<RouletteChip> chips, Pocket winner) {
        if (chips.isEmpty()) {
            return;
        }
        Map<String, List<RouletteChip>> byZone = new LinkedHashMap<>();
        for (RouletteChip chip : chips) {
            RouletteBoardGeometry.Anchor anchor = geometry.anchor(chip.betId());
            if (anchor == null || (winner != null && !anchor.bet().covers(winner))) {
                continue;
            }
            byZone.computeIfAbsent(chip.betId(), ignored -> new ArrayList<>()).add(chip);
        }

        for (Map.Entry<String, List<RouletteChip>> entry : byZone.entrySet()) {
            RouletteBoardGeometry.Anchor anchor = geometry.anchor(entry.getKey());
            if (anchor == null) {
                continue;
            }
            List<RouletteChip> zoneChips = entry.getValue();
            boolean winningZone = winner != null && anchor.bet().covers(winner);
            int chipLane = markerX(geometry, anchor, 7, true);
            int nudgeY = anchor.bet().type() == BetType.STRAIGHT
                    ? (int) Math.min(4, geometry.cellHeight() * 0.20) : 0;
            for (int idx = 0; idx < zoneChips.size(); idx++) {
                RouletteChip chip = zoneChips.get(idx);
                int spreadX = zoneChips.size() > 1 ? (idx - (zoneChips.size() - 1) / 2) * 5 : 0;
                int cx = chipLane + spreadX;
                int cy = (int) Math.round(anchor.py()) + nudgeY;
                if (geometry.cellHeight() < 14) {
                    int ink = winningZone ? RoyalePalette.BRIGHT_GOLD : ChipRenderer.CHIP_COLORS[chip.colorIndex()];
                    graphics.fill(cx - 1, cy, cx + 2, cy + 2, ink);
                } else {
                    ChipRenderer.drawBoardChipStack(graphics, font, cx, cy, chip.amount(), chip.colorIndex(), winningZone);
                }
            }
        }
    }

    public static Component describeBet(Bet bet, boolean american) {
        RouletteRules rules = american ? RouletteRules.american() : RouletteRules.european();
        int profitRatio = bet.totalMultiplier(rules) - 1;
        String pocketsJoined = bet.pockets().stream().map(Pocket::uiLabel).collect(Collectors.joining(", "));
        Component name = switch (bet.type()) {
            case STRAIGHT -> Component.translatable("screen.cobbleroyale.roulette.bet.straight",
                    bet.pockets().getFirst().uiLabel());
            case SPLIT -> Component.translatable("screen.cobbleroyale.roulette.bet.split",
                    bet.pockets().get(0).uiLabel(), bet.pockets().get(1).uiLabel());
            case STREET -> Component.translatable("screen.cobbleroyale.roulette.bet.street", pocketsJoined);
            case TRIO -> Component.translatable("screen.cobbleroyale.roulette.bet.trio", pocketsJoined);
            case CORNER -> Component.translatable("screen.cobbleroyale.roulette.bet.corner", pocketsJoined);
            case FIRST_FOUR -> Component.translatable("screen.cobbleroyale.roulette.bet.first_four");
            case SIX_LINE -> Component.translatable("screen.cobbleroyale.roulette.bet.six_line",
                    bet.pockets().getFirst().uiLabel(), bet.pockets().getLast().uiLabel());
            case OUTSIDE -> Component.translatable("casino.cobbleroyale.bet." + bet.outside().id());
        };
        return Component.translatable("screen.cobbleroyale.roulette.pays", name, Integer.toString(profitRatio));
    }

    private static int pocketColor(Pocket pocket) {
        return switch (pocket.color()) {
            case RED -> RED_CELL;
            case BLACK -> BLACK_CELL;
            case GREEN -> GREEN_CELL;
        };
    }

    private static String shortOutsideLabel(OutsideBet outside) {
        return switch (outside) {
            case FIRST_COLUMN, SECOND_COLUMN, THIRD_COLUMN -> "2:1";
            case FIRST_DOZEN -> Component.translatable("screen.cobbleroyale.roulette.short.dozen1").getString();
            case SECOND_DOZEN -> Component.translatable("screen.cobbleroyale.roulette.short.dozen2").getString();
            case THIRD_DOZEN -> Component.translatable("screen.cobbleroyale.roulette.short.dozen3").getString();
            case LOW -> "1–18";
            case HIGH -> "19–36";
            case EVEN -> Component.translatable("casino.cobbleroyale.bet.even").getString();
            case ODD -> Component.translatable("casino.cobbleroyale.bet.odd").getString();
            case RED -> Component.translatable("casino.cobbleroyale.bet.red").getString();
            case BLACK -> Component.translatable("casino.cobbleroyale.bet.black").getString();
        };
    }
}
