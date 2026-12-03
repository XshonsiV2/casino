package com.xshonsi.cobbleroyale.client.screen;

import com.mojang.math.Axis;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.client.render.ReelAnimation;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

final class RouletteStageRenderer {
    private static final ResourceLocation EUROPEAN_WHEEL = CobbleRoyale.id("textures/entity/european_roulette_wheel.png");
    private static final ResourceLocation AMERICAN_WHEEL = CobbleRoyale.id("textures/entity/american_roulette_wheel.png");
    private static final List<Pocket> NUMBERS = IntStream.rangeClosed(0, 37).mapToObj(Pocket::new).toList();

    private static final int GOLD = TableStage.GOLD;
    private static final int TEXT = TableStage.TEXT;
    private static final int INK = 0xff191a2b;
    private static final int RED_CELL = 0xffa6344a;
    private static final int BLACK_CELL = 0xff242636;
    private static final int GREEN_CELL = 0xff1f7554;
    private static final int OUTSIDE_CELL = 0xff1c4a46;
    private static final int BORDER = 0xff6e637f;

    /** 7 chip denomination colors: 10, 100, 1K, 10K, 100K, 1M, 10M */
    static final int[] CHIP_FILLS = {
            0xffeae4d5, // 10 - ivory/white
            0xffc93b4b, // 100 - crimson red
            0xff3272b8, // 1K - sapphire blue
            0xff2d8b57, // 10K - emerald green
            0xff2e283b, // 100K - obsidian/plum
            0xff7b46b8, // 1M - royal purple
            0xffe3a83b  // 10M - royal gold
    };

    /** 8 distinct player ring colors for shared roulette tables */
    static final int[] PLAYER_RINGS = {
            0xffffd56b, // seat 0 - gold
            0xff5ce1e6, // seat 1 - cyan
            0xffff7a9a, // seat 2 - rose
            0xff8cff7a, // seat 3 - lime
            0xffc792ff, // seat 4 - violet
            0xffffa654, // seat 5 - tangerine
            0xffffffff, // seat 6 - white
            0xff7aa8ff  // seat 7 - sky
    };

    private RouletteStageRenderer() {}

    static void drawHistory(GuiGraphics graphics, Font font, TableStage.Area area,
                            List<Integer> history, TableStage.Theme theme) {
        TableChrome.panel(graphics, area, 0xff1c1f30, theme.rim);
        Component label = Component.translatable("screen.cobbleroyale.roulette.history");
        int x = area.x() + 5;
        int y = area.y() + (area.height() - font.lineHeight) / 2;
        graphics.drawString(font, label, x, y, TableStage.MUTED_TEXT, false);
        x += font.width(label) + 6;
        if (history.isEmpty()) {
            graphics.drawString(font, "—", x, y, TableStage.MUTED_TEXT, false);
            return;
        }
        int pillH = Math.max(9, area.height() - 4);
        int pillY = area.y() + (area.height() - pillH) / 2;
        for (int index = 0; index < history.size(); index++) {
            int num = history.get(index);
            if (num < 0 || num >= NUMBERS.size()) {
                continue;
            }
            Pocket pocket = NUMBERS.get(num);
            String txt = pocket.uiLabel();
            int pillW = Math.max(15, font.width(txt) + 6);
            if (x + pillW > area.right() - 4) {
                break;
            }
            int bg = pocketColor(pocket);
            int border = index == 0 ? GOLD : BORDER;
            graphics.fill(x, pillY, x + pillW, pillY + pillH, border);
            graphics.fill(x + 1, pillY + 1, x + pillW - 1, pillY + pillH - 1, bg);
            graphics.drawCenteredString(font, txt, x + pillW / 2, pillY + (pillH - font.lineHeight) / 2 + 1, TEXT);
            x += pillW + 2;
        }
    }

    static void drawStage(GuiGraphics graphics, Font font, TableStage.Theme theme,
                          RouletteScreenLayout layout, RouletteBoardGeometry geometry,
                          TableStage.Motion motion, RouletteState state,
                          RouletteBoardGeometry.Anchor activeAnchor, boolean showWheelTab,
                          boolean bettingOpen) {
        TableStage.Area stage = layout.stage();
        TableChrome.panel(graphics, stage, theme.caseColor, theme.rim);
        graphics.blit(theme.felt, stage.x() + 3, stage.y() + 3,
                stage.width() - 6, stage.height() - 6, 0, 0, 64, 64, 64, 64);

        boolean american = theme == TableStage.Theme.AMERICAN;
        boolean spinning = motion.phase() == 1;
        boolean showing = motion.phase() == 2 && motion.result() >= 0 && motion.result() < NUMBERS.size();
        Pocket winner = showing ? NUMBERS.get(motion.result()) : null;

        if (layout.tabbed()) {
            if (showWheelTab || spinning) {
                drawWheel(graphics, font, layout.wheelBox().x() + layout.wheelBox().width() / 2,
                        layout.wheelBox().y() + layout.wheelBox().height() / 2,
                        layout.wheelDiameter(), american, motion);
            } else {
                drawBoard(graphics, font, geometry, state, activeAnchor, winner, bettingOpen);
            }
            return;
        }

        // Stacked mode: clear the board while spinning so the zoomed wheel owns the stage cleanly.
        if (spinning) {
            float zoom = ReelAnimation.easeOut(Math.min(1.0F, motion.progress() * 5.0F));
            int baseCx = layout.wheelBox().x() + layout.wheelBox().width() / 2;
            int baseCy = layout.wheelBox().y() + layout.wheelBox().height() / 2;
            int targetCx = stage.x() + stage.width() / 2;
            int targetCy = stage.y() + stage.height() / 2;
            int targetDiam = Math.max(layout.wheelDiameter(),
                    Math.min(stage.width() - 16, (int) (stage.height() * 0.88F)));
            int cx = Math.round(Mth.lerp(zoom, baseCx, targetCx));
            int cy = Math.round(Mth.lerp(zoom, baseCy, targetCy));
            int diam = Math.round(Mth.lerp(zoom, layout.wheelDiameter(), targetDiam));
            drawWheel(graphics, font, cx, cy, diam, american, motion);
            return;
        }

        drawBoard(graphics, font, geometry, state, activeAnchor, winner, bettingOpen);
        int cx = layout.wheelBox().x() + layout.wheelBox().width() / 2;
        int cy = layout.wheelBox().y() + layout.wheelBox().height() / 2;
        drawWheel(graphics, font, cx, cy, layout.wheelDiameter(), american, motion);
    }

    private static void drawWheel(GuiGraphics graphics, Font font, int centerX, int centerY,
                                  int size, boolean american, TableStage.Motion motion) {
        int result = motion.result();
        List<Pocket> wheel = RouletteGame.wheelOrder(american);
        int index = result >= 0 && result < NUMBERS.size() ? Math.max(0, wheel.indexOf(NUMBERS.get(result))) : 0;
        float target = 360F * index / wheel.size();
        float ease = ReelAnimation.easeOut(motion.progress());
        float angle = motion.phase() == 1 ? -(1440F + target) * ease : -target;

        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(centerX, centerY, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        graphics.blit(american ? AMERICAN_WHEEL : EUROPEAN_WHEEL, -size / 2, -size / 2, size, size,
                0, 0, 256, 256, 256, 256);
        pose.popPose();

        // Top brass pointer
        int pointer = centerY - size / 2;
        graphics.fill(centerX - 4, pointer - 2, centerX + 5, pointer + 1, GOLD);
        graphics.fill(centerX - 2, pointer + 1, centerX + 3, pointer + 4, GOLD);
        graphics.fill(centerX - 1, pointer + 4, centerX + 2, pointer + 6, 0xfffff3cf);

        // Orbiting ivory roulette ball during spin and resting on winning pocket when showing
        if (motion.phase() == 1 || (motion.phase() == 2 && result >= 0 && result < NUMBERS.size())) {
            float remaining = motion.phase() == 1 ? 1.0F - ease : 0.0F;
            float ballRadians = 5.0F * Mth.TWO_PI * remaining;
            float ballRadius = size * (0.355F + 0.075F * remaining);
            int bx = centerX + Math.round(Mth.sin(ballRadians) * ballRadius);
            int by = centerY - Math.round(Mth.cos(ballRadians) * ballRadius);
            int r = Math.max(2, size / 44);
            graphics.fill(bx - r - 1, by - r - 1, bx + r + 2, by + r + 2, INK);
            graphics.fill(bx - r, by - r, bx + r + 1, by + r + 1, 0xfffff7df);
            graphics.fill(bx - r, by - r, bx, by, 0xffffffff);
        }

        // Winning number badge in center after spin
        if (motion.revealed() >= 0 && result < NUMBERS.size()) {
            Pocket win = NUMBERS.get(result);
            String value = win.uiLabel();
            int half = Math.max(12, font.width(value) / 2 + 6);
            graphics.fill(centerX - half, centerY - 8, centerX + half + 1, centerY + 8, GOLD);
            graphics.fill(centerX - half + 1, centerY - 7, centerX + half, centerY + 7, pocketColor(win));
            graphics.drawCenteredString(font, value, centerX, centerY - 4, TEXT);
        }
    }

    private static void drawBoard(GuiGraphics graphics, Font font, RouletteBoardGeometry geometry,
                                  RouletteState state, RouletteBoardGeometry.Anchor activeAnchor,
                                  Pocket winner, boolean bettingOpen) {
        Bet highlighted = activeAnchor == null ? null : activeAnchor.bet();

        // 1. Draw all inside pocket cells (zeros + 1..36)
        for (RouletteLayout.CellRect cell : geometry.layout().cells()) {
            int x0 = (int) Math.round(geometry.pixelX(cell.x0()));
            int y0 = (int) Math.round(geometry.pixelY(cell.y0()));
            int x1 = (int) Math.round(geometry.pixelX(cell.x1()));
            int y1 = (int) Math.round(geometry.pixelY(cell.y1()));
            boolean isWinner = cell.pocket().equals(winner);
            boolean isCovered = highlighted != null && highlighted.covers(cell.pocket());
            int fill = pocketColor(cell.pocket());
            if (isCovered) {
                fill = TableChrome.mix(fill, 0xffffff, 2);
            }
            int trim = isWinner ? 0xfffff08a : isCovered ? GOLD : BORDER;
            graphics.fill(x0, y0, x1 - 1, y1 - 1, trim);
            graphics.fill(x0 + 1, y0 + 1, x1 - 2, y1 - 2, fill);
            if (isWinner) {
                graphics.fill(x0 + 1, y0 + 1, x1 - 2, y0 + 2, GOLD);
                graphics.fill(x0 + 1, y1 - 3, x1 - 2, y1 - 2, GOLD);
            }
            int textY = y0 + (y1 - y0 - font.lineHeight) / 2;
            graphics.drawCenteredString(font, cell.pocket().uiLabel(), (x0 + x1) / 2, textY, TEXT);
        }

        // 2. Draw all outside bet boxes (2:1 columns, dozens, even-money)
        for (RouletteBoardGeometry.OutsideBox box : geometry.outsideBoxes()) {
            int x0 = (int) Math.round(geometry.pixelX(box.x0()));
            int y0 = (int) Math.round(geometry.pixelY(box.y0()));
            int x1 = (int) Math.round(geometry.pixelX(box.x1()));
            int y1 = (int) Math.round(geometry.pixelY(box.y1()));
            boolean isSelected = highlighted != null && highlighted.outside() == box.outside();
            boolean isWinnerBox = winner != null && box.outside().matches(winner);
            int fill = outsideBoxColor(box.outside());
            if (isSelected) {
                fill = TableChrome.mix(fill, 0xffffff, 2);
            }
            int trim = isWinnerBox ? 0xfffff08a : isSelected ? GOLD : BORDER;
            graphics.fill(x0, y0, x1 - 1, y1 - 1, trim);
            graphics.fill(x0 + 1, y0 + 1, x1 - 2, y1 - 2, fill);
            String label = shortOutsideLabel(box.outside());
            int maxW = Math.max(4, x1 - x0 - 4);
            String fitted = font.width(label) <= maxW ? label : font.plainSubstrByWidth(label, maxW);
            graphics.drawCenteredString(font, fitted, (x0 + x1) / 2, y0 + (y1 - y0 - font.lineHeight) / 2, TEXT);
        }

        // 3. Draw stacked chips placed on the board
        drawBoardChips(graphics, font, geometry, state.chips(), winner);

        // 4. Draw crisp anchor reticle when hovering / keyboard focusing an anchor
        if (activeAnchor != null && bettingOpen) {
            int ax = (int) Math.round(activeAnchor.px());
            int ay = (int) Math.round(activeAnchor.py());
            graphics.fill(ax - 3, ay - 3, ax + 4, ay + 4, INK);
            graphics.fill(ax - 2, ay - 2, ax + 3, ay + 3, GOLD);
            graphics.fill(ax - 1, ay - 1, ax + 2, ay + 2, 0xfffff7d6);
        }
    }

    private static void drawBoardChips(GuiGraphics graphics, Font font, RouletteBoardGeometry geometry,
                                       List<RouletteChip> chips, Pocket winner) {
        if (chips.isEmpty()) {
            return;
        }
        Map<String, List<RouletteChip>> byZone = new LinkedHashMap<>();
        for (RouletteChip chip : chips) {
            if (winner != null && !Bet.fromId(chip.betId()).covers(winner)) {
                // Losing chips are removed when the result is shown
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
            for (int idx = 0; idx < zoneChips.size(); idx++) {
                RouletteChip chip = zoneChips.get(idx);
                int offsetX = zoneChips.size() > 1 ? (idx - (zoneChips.size() - 1) / 2) * 5 : 0;
                int cx = (int) Math.round(anchor.px()) + offsetX;
                int cy = (int) Math.round(anchor.py());
                drawChipStack(graphics, font, cx, cy, chip, winningZone);
            }
        }
    }

    private static void drawChipStack(GuiGraphics graphics, Font font, int cx, int cy,
                                      RouletteChip chip, boolean winning) {
        MoneyFormat.ChipStack stack = MoneyFormat.decomposeChips(chip.amount(), 6);
        int ringColor = PLAYER_RINGS[Math.floorMod(chip.colorIndex(), PLAYER_RINGS.length)];
        if (winning) {
            graphics.fill(cx - 7, cy - 6, cx + 8, cy + 5, 0x88ffe875);
        }
        int visible = stack.denominations().size();
        for (int layer = 0; layer < visible; layer++) {
            int denomIdx = stack.denominations().get(visible - 1 - layer);
            int fill = CHIP_FILLS[Math.max(0, Math.min(CHIP_FILLS.length - 1, denomIdx))];
            int y = cy - layer * 2;
            // Chip drop shadow / rim
            graphics.fill(cx - 5, y - 3, cx + 6, y + 4, INK);
            graphics.fill(cx - 4, y - 3, cx + 5, y + 3, ringColor);
            graphics.fill(cx - 3, y - 2, cx + 4, y + 2, fill);
            // Inner highlight pip
            graphics.fill(cx - 1, y - 1, cx + 2, y + 1, TableChrome.mix(fill, 0xffffff, 4));
        }
        if (stack.totalCount() > 6) {
            String badge = "×" + stack.totalCount();
            int topY = cy - visible * 2 - 7;
            int w = font.width(badge);
            graphics.fill(cx - w / 2 - 1, topY - 1, cx + w / 2 + 2, topY + font.lineHeight - 1, 0xd0141624);
            graphics.drawCenteredString(font, badge, cx + 1, topY, GOLD);
        }
    }

    static Component describeBet(Bet bet, boolean american) {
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

    private static int outsideBoxColor(OutsideBet outside) {
        return switch (outside) {
            case RED -> RED_CELL;
            case BLACK -> BLACK_CELL;
            default -> OUTSIDE_CELL;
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

    static void drawStatsOverlay(GuiGraphics graphics, Font font, TableStage.Area stage,
                                 com.xshonsi.cobbleroyale.ai.RouletteSimulator.Report report) {
        TableStage.Area box = CasinoUiComponents.drawModal(graphics, font, stage,
                Component.translatable("screen.cobbleroyale.roulette.stats_title"), GOLD);
        int x = box.x() + 10;
        int w = box.width() - 20;
        int y = box.y() + 22;
        CasinoUiComponents.drawFit(graphics, font,
                Component.translatable("screen.cobbleroyale.roulette.compare_eu").getString(), x, y, w, 0xff9ef0ac);
        y += 14;
        CasinoUiComponents.drawFit(graphics, font,
                Component.translatable("screen.cobbleroyale.roulette.compare_us").getString(), x, y, w, 0xffffb8c6);
        y += 16;
        if (report != null) {
            String simLine = Component.translatable("screen.cobbleroyale.roulette.sim_summary",
                    Integer.toString(report.spins()),
                    String.format(Locale.ROOT, "%.1f%%", report.observedRedPct()),
                    String.format(Locale.ROOT, "%.1f%%", report.observedBlackPct()),
                    String.format(Locale.ROOT, "%.1f%%", report.observedGreenPct())).getString();
            CasinoUiComponents.drawFit(graphics, font, simLine, x, y, w, GOLD);
            y += 14;
            String theoLine = Component.translatable("screen.cobbleroyale.roulette.sim_theory",
                    String.format(Locale.ROOT, "%.2f%%", report.theoreticalRedPct()),
                    String.format(Locale.ROOT, "%.2f%%", report.theoreticalGreenPct()),
                    String.format(Locale.ROOT, "%.2f%%", report.houseEdgePct())).getString();
            CasinoUiComponents.drawFit(graphics, font, theoLine, x, y, w, TableStage.MUTED_TEXT);
            y += 14;
        }
        if (y + 10 <= box.bottom() - 4) {
            CasinoUiComponents.drawFit(graphics, font,
                    Component.translatable("screen.cobbleroyale.roulette.sim_disclaimer").getString(),
                    x, y, w, TEXT);
        }
    }

    static String chipLabel(int index, Locale locale) {
        return MoneyFormat.compact(MoneyFormat.CHIP_DENOMINATIONS.get(index), locale);
    }
}
