package com.xshonsi.cobbleroyale.client.screen;

import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.mc.net.ControlInput;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableControl;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

public final class CasinoTableScreen extends Screen {
    private static final String TEXT_PREFIX = "screen.cobbleroyale.";
    private static final int PANEL = 0xFF191C20;
    private static final int GOLD = 0xFFDCB569;
    private static final int DARK_GOLD = 0xFF5D4829;
    private static final int FELT = 0xFF15382E;
    private static final int FELT_EDGE = 0xFF38614C;
    private static final int TEXT = 0xFFF4ECDA;
    private static final int MUTED_TEXT = 0xFFB7B9AA;
    private static final int GAP = 6;
    private static final int LINE_HEIGHT = 12;
    private static final int BOARD_HEIGHT = 53;
    private static final int POCKET_GAP = 16;
    private static final int POCKET_HEIGHT = 47;
    private static final int ZERO_SPLIT = 24;
    private static final int ACTION_HEIGHT = 20;
    private static final int ACK_TIMEOUT = 32;
    private static final int NOTICE_TICKS = 100;
    private static final List<Pocket> NUMBERED_POCKETS = IntStream.rangeClosed(1, 36).mapToObj(Pocket::new).toList();

    private TableSnapshot snapshot;
    private EditBox wager;
    private EditBox pocket;
    private final List<Button> actionButtons = new ArrayList<>();
    private List<TableControl> visibleControls = List.of();
    private List<FormattedCharSequence> renderedLines = List.of();
    private TableText notice;
    private List<FormattedCharSequence> noticeLines = List.of();
    private int noticeTicks;
    private boolean raiseInput;
    private int page;
    private int pageCount;
    private int scrollLine;
    private int pendingTicks;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int statusTop;
    private int statusBottom;
    private int textBottom;
    private int boardLeft;
    private int boardTop;
    private int cellWidth;
    private int wagerTop;
    private int footerTop;

    public CasinoTableScreen(TableSnapshot snapshot) {
        super(Component.translatable("block.cobbleroyale." + snapshot.game()));
        this.snapshot = snapshot;
    }

    public boolean matches(TableSnapshot incoming) {
        return matches(incoming.pos()) && snapshot.game().equals(incoming.game());
    }

    public boolean matches(BlockPos position) {
        return snapshot.pos().equals(position);
    }

    public void showNotice(TableText message) {
        notice = message;
        noticeTicks = NOTICE_TICKS;
        pendingTicks = 0;
        wrapNotice();
        refreshActions();
    }

    public void accept(TableSnapshot incoming) {
        if (!incoming.open() && incoming.revision() < snapshot.revision()) {
            return;
        }
        boolean controlsChanged = !snapshot.controls().equals(incoming.controls());
        boolean linesChanged = !snapshot.lines().equals(incoming.lines());
        snapshot = incoming;
        pendingTicks = 0;
        if (controlsChanged) {
            init();
        } else {
            if (linesChanged) {
                wrapLines();
            }
            refreshActions();
        }
    }

    @Override
    protected void init() {
        String wagerValue = wager == null ? "" : wager.getValue();
        String pocketValue = pocket == null ? "" : pocket.getValue();
        boolean wagerFocused = wager != null && getFocused() == wager;
        boolean pocketFocused = pocket != null && getFocused() == pocket;
        clearWidgets();
        clearFocus();
        actionButtons.clear();
        wager = null;
        pocket = null;

        panelWidth = Math.min(572, width - 10);
        panelHeight = Math.min(410, height - 10);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        footerTop = top + panelHeight - 26;
        int innerLeft = left + 10;
        int innerWidth = panelWidth - 20;

        List<TableControl> controls = snapshot.controls();
        int columns = panelWidth >= 406 ? 3 : 2;
        int rows = panelHeight >= 188 ? 2 : 1;
        int perPage = columns * rows;
        pageCount = Math.max(1, (controls.size() + perPage - 1) / perPage);
        page = Math.min(page, pageCount - 1);
        int start = page * perPage;
        visibleControls = controls.subList(start, Math.min(start + perPage, controls.size()));
        int occupiedRows = Math.min(rows, (controls.size() + columns - 1) / columns);
        int actionsTop = footerTop - GAP - occupiedRows * (ACTION_HEIGHT + GAP);
        int buttonWidth = (innerWidth - (columns - 1) * GAP) / columns;
        for (int index = 0; index < visibleControls.size(); index++) {
            TableControl control = visibleControls.get(index);
            int x = innerLeft + (index % columns) * (buttonWidth + GAP);
            int y = actionsTop + (index / columns) * (ACTION_HEIGHT + GAP);
            Button button = Button.builder(control.label().component(), ignored -> send(control))
                .bounds(x, y, buttonWidth, ACTION_HEIGHT)
                .build();
            actionButtons.add(addRenderableWidget(button));
        }

        boolean canBet = controls.stream().anyMatch(control -> control.input() != ControlInput.NONE);
        raiseInput = controls.stream().anyMatch(control -> control.action().equals("raise"));
        boolean canPickPocket = controls.stream().anyMatch(control -> control.input() == ControlInput.WAGER_AND_OPTION);
        wagerTop = actionsTop;
        if (canBet) {
            wagerTop -= 35;
            int wagerWidth = canPickPocket ? Math.min(180, innerWidth - 65) : Math.min(260, innerWidth);
            wager = new EditBox(font, innerLeft, wagerTop + 12, wagerWidth, 19, wagerLabel());
            wager.setMaxLength(TableAction.MAX_AMOUNT_LENGTH);
            wager.setFilter(input -> input.chars().allMatch(value -> value >= '0' && value <= '9'));
            wager.setValue(wagerValue);
            wager.setResponder(ignored -> refreshActions());
            addRenderableWidget(wager);
        }
        if (canPickPocket) {
            pocket = new EditBox(font, innerLeft + wager.getWidth() + GAP, wagerTop + 12, 56, 19, text("option"));
            pocket.setMaxLength(2);
            pocket.setFilter(input -> input.chars().allMatch(value -> value >= '0' && value <= '9'));
            pocket.setValue(pocketValue);
            pocket.setResponder(ignored -> refreshActions());
            addRenderableWidget(pocket);
        }

        int footerButtonWidth = panelWidth >= 300 ? 70 : 57;
        addRenderableWidget(Button.builder(text("close"), ignored -> onClose())
            .bounds(innerLeft, footerTop, footerButtonWidth, ACTION_HEIGHT)
            .build());
        if (pageCount > 1) {
            int nextX = left + panelWidth - 10 - footerButtonWidth;
            int prevX = nextX - GAP - footerButtonWidth;
            Button previous = addRenderableWidget(Button.builder(text("prev"), ignored -> changePage(-1))
                .bounds(prevX, footerTop, footerButtonWidth, ACTION_HEIGHT)
                .build());
            Button next = addRenderableWidget(Button.builder(text("next"), ignored -> changePage(1))
                .bounds(nextX, footerTop, footerButtonWidth, ACTION_HEIGHT)
                .build());
            previous.active = page > 0;
            next.active = page + 1 < pageCount;
        }

        statusTop = top + 35;
        statusBottom = Math.max(statusTop, wagerTop - GAP);
        boolean showBoard = canPickPocket && panelWidth >= 338 && statusBottom - statusTop >= BOARD_HEIGHT + 42;
        cellWidth = showBoard ? (innerWidth - 14) / 13 : 0;
        boardLeft = innerLeft + (innerWidth - 13 * cellWidth) / 2;
        boardTop = statusBottom - BOARD_HEIGHT;
        textBottom = showBoard ? boardTop - GAP : statusBottom;
        wrapNotice();
        wrapLines();
        refreshActions();
        if (wager != null && wagerFocused) {
            setInitialFocus(wager);
        } else if (pocket != null && pocketFocused) {
            setInitialFocus(pocket);
        }
    }

    @Override
    public void tick() {
        if (pendingTicks > 0 && --pendingTicks == 0) {
            refreshActions();
        }
        if (noticeTicks > 0 && --noticeTicks == 0) {
            notice = null;
            wrapNotice();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xAD070B0B);
        graphics.fill(left - 1, top - 1, left + panelWidth + 1, top + panelHeight + 1, DARK_GOLD);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, PANEL);
        graphics.fill(left + 1, top + 1, left + panelWidth - 1, top + 3, GOLD);
        renderHeader(graphics);
        renderStatus(graphics);
        if (cellWidth > 0) {
            renderBoard(graphics, mouseX, mouseY);
        }
        if (wager != null) {
            graphics.drawString(font, wagerLabel(), wager.getX(), wagerTop, TEXT, false);
            if (pocket != null) {
                graphics.drawString(font, text("option"), pocket.getX(), wagerTop, TEXT, false);
            } else if (left + panelWidth - wager.getX() - wager.getWidth() > font.width(text("currency")) + 18) {
                graphics.drawString(font, text("currency"), wager.getX() + wager.getWidth() + 7, wager.getY() + 6, MUTED_TEXT, false);
            }
        }
        if (pageCount > 1 && panelWidth >= 286) {
            graphics.drawCenteredString(
                font, Component.translatable(TEXT_PREFIX + "page", page + 1, pageCount),
                left + panelWidth / 2 - 12, footerTop + 6, MUTED_TEXT
            );
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void renderHeader(GuiGraphics graphics) {
        int emblemX = left + 13;
        int emblemY = top + 10;
        graphics.fill(emblemX + 3, emblemY, emblemX + 13, emblemY + 16, GOLD);
        graphics.fill(emblemX, emblemY + 3, emblemX + 16, emblemY + 13, GOLD);
        graphics.fill(emblemX + 2, emblemY + 3, emblemX + 14, emblemY + 8, 0xFFAE3738);
        graphics.fill(emblemX + 2, emblemY + 8, emblemX + 14, emblemY + 10, 0xFF151819);
        graphics.fill(emblemX + 2, emblemY + 10, emblemX + 14, emblemY + 13, 0xFFF2DDAE);
        graphics.fill(emblemX + 6, emblemY + 7, emblemX + 10, emblemY + 11, GOLD);
        graphics.drawString(font, title, left + 36, top + 14, TEXT, false);
        if (pendingTicks > 0 && panelWidth > 330) {
            Component waiting = text("waiting");
            graphics.drawString(font, waiting, left + panelWidth - 13 - font.width(waiting), top + 14, GOLD, false);
        }
    }

    private void renderStatus(GuiGraphics graphics) {
        int x1 = left + 10;
        int x2 = left + panelWidth - 10;
        if (statusBottom <= statusTop) {
            return;
        }
        graphics.fill(x1, statusTop, x2, statusBottom, FELT_EDGE);
        graphics.fill(x1 + 1, statusTop + 1, x2 - 1, statusBottom - 1, FELT);
        if (textBottom - statusTop < LINE_HEIGHT + 8) {
            return;
        }

        graphics.enableScissor(x1 + 2, statusTop + 2, x2 - 2, textBottom);
        int noticeRows = visibleNoticeCount();
        if (noticeRows > 0) {
            graphics.fill(x1 + 3, statusTop + 3, x2 - 4, statusTop + 6 + noticeRows * LINE_HEIGHT, 0xFF623131);
            for (int index = 0; index < noticeRows; index++) {
                graphics.drawString(font, noticeLines.get(index), x1 + 8,
                    statusTop + 5 + index * LINE_HEIGHT, TEXT, false);
            }
        }

        int contentTop = statusTop + 5 + noticeRows * LINE_HEIGHT;
        int lines = visibleLineCount();
        for (int index = 0; index < lines && index + scrollLine < renderedLines.size(); index++) {
            graphics.drawString(
                font, renderedLines.get(index + scrollLine),
                x1 + 8, contentTop + index * LINE_HEIGHT, TEXT, false
            );
        }
        graphics.disableScissor();

        int maxScroll = renderedLines.size() - lines;
        if (lines > 0 && maxScroll > 0) {
            int trackTop = contentTop - 1;
            int track = textBottom - trackTop - 4;
            int thumb = Math.max(4, track * lines / renderedLines.size());
            int thumbTop = trackTop + (track - thumb) * scrollLine / maxScroll;
            graphics.fill(x2 - 5, trackTop, x2 - 3, textBottom - 4, FELT_EDGE);
            graphics.fill(x2 - 5, thumbTop, x2 - 3, thumbTop + thumb, GOLD);
        }
    }

    private void renderBoard(GuiGraphics graphics, int mouseX, int mouseY) {
        int zeroHeight = isAmericanRoulette() ? ZERO_SPLIT - 1 : POCKET_HEIGHT;
        drawPocket(graphics, "0", boardLeft, boardTop, cellWidth, zeroHeight, 0xFF2B694E, mouseX, mouseY);
        if (isAmericanRoulette()) {
            drawPocket(
                graphics, "00", boardLeft, boardTop + ZERO_SPLIT,
                cellWidth, POCKET_HEIGHT - ZERO_SPLIT, 0xFF2B694E, mouseX, mouseY
            );
        }
        for (int column = 0; column < 12; column++) {
            for (int row = 0; row < 3; row++) {
                int number = column * 3 + 3 - row;
                Pocket wheelPocket = NUMBERED_POCKETS.get(number - 1);
                int color = wheelPocket.color() == Pocket.Color.RED ? 0xFF892F36 : 0xFF202428;
                drawPocket(
                    graphics, wheelPocket.uiLabel(), boardLeft + (column + 1) * cellWidth,
                    boardTop + row * POCKET_GAP, cellWidth, POCKET_GAP - 1, color, mouseX, mouseY
                );
            }
        }
    }

    private void drawPocket(
        GuiGraphics graphics, String value, int x, int y, int w, int h, int color, int mouseX, int mouseY
    ) {
        boolean selected = pocket.getValue().equals(value);
        boolean hovered = mouseX >= x && mouseX < x + w - 1 && mouseY >= y && mouseY < y + h;
        graphics.fill(x, y, x + w - 1, y + h, selected || hovered ? GOLD : FELT_EDGE);
        graphics.fill(x + 1, y + 1, x + w - 2, y + h - 1, color);
        graphics.drawCenteredString(font, value, x + w / 2, y + (h - font.lineHeight) / 2, TEXT);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalScroll, double verticalScroll) {
        if (mouseX > left && mouseX < left + panelWidth && mouseY >= statusTop && mouseY < textBottom
            && verticalScroll != 0) {
            scrollLine += verticalScroll > 0 ? -1 : 1;
            clampScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalScroll, verticalScroll);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && cellWidth > 0
            && mouseX >= boardLeft && mouseX < boardLeft + cellWidth * 13
            && mouseY >= boardTop && mouseY < boardTop + POCKET_HEIGHT) {
            int column = ((int) mouseX - boardLeft) / cellWidth;
            int vertical = (int) mouseY - boardTop;
            if (column == 0) {
                pocket.setValue(vertical >= ZERO_SPLIT && isAmericanRoulette() ? "00" : "0");
            } else {
                int row = vertical / POCKET_GAP;
                pocket.setValue(Integer.toString((column - 1) * 3 + 3 - row));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void changePage(int delta) {
        page += delta;
        init();
    }

    private void wrapLines() {
        renderedLines = snapshot.lines().stream()
            .flatMap(line -> font.split(line.component(), Math.max(1, panelWidth - 40)).stream())
            .toList();
        clampScroll();
    }

    private void wrapNotice() {
        noticeLines = notice == null ? List.of() : font.split(notice.component(), Math.max(1, panelWidth - 40));
        clampScroll();
    }

    private int totalVisibleLines() {
        return Math.max(0, (textBottom - statusTop - 8) / LINE_HEIGHT);
    }

    private int visibleNoticeCount() {
        return Math.min(Math.min(2, noticeLines.size()), totalVisibleLines());
    }

    private int visibleLineCount() {
        return totalVisibleLines() - visibleNoticeCount();
    }

    private void clampScroll() {
        scrollLine = Math.max(0, Math.min(scrollLine, renderedLines.size() - visibleLineCount()));
    }

    private void refreshActions() {
        boolean hasWager = wager != null && TableAction.isPositiveAmount(wager.getValue());
        boolean hasPocket = pocket != null && validPocket(pocket.getValue());
        for (int index = 0; index < actionButtons.size(); index++) {
            ControlInput input = visibleControls.get(index).input();
            actionButtons.get(index).active = pendingTicks == 0 && switch (input) {
                case NONE -> true;
                case WAGER -> hasWager;
                case WAGER_AND_OPTION -> hasWager && hasPocket;
            };
        }
    }

    private boolean validPocket(String value) {
        if (value.isEmpty()) {
            return false;
        }
        try {
            return !Pocket.fromLabel(value).equals(Pocket.DOUBLE_ZERO) || isAmericanRoulette();
        } catch (IllegalArgumentException invalidLabel) {
            return false;
        }
    }

    private boolean isAmericanRoulette() {
        return snapshot.game().equals("american_roulette");
    }

    private void send(TableControl control) {
        if (!ClientPlayNetworking.canSend(TableAction.TYPE)) {
            return;
        }
        String wagerValue = control.input() == ControlInput.NONE ? "" : wager.getValue();
        String option = control.input() == ControlInput.WAGER_AND_OPTION ? pocket.getValue() : "";
        ClientPlayNetworking.send(new TableAction(snapshot.pos(), snapshot.revision(), control.action(), wagerValue, option));
        pendingTicks = ACK_TIMEOUT;
        refreshActions();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private Component wagerLabel() {
        return text(raiseInput ? "raise_to" : "wager");
    }

    private static Component text(String key) {
        return Component.translatable(TEXT_PREFIX + key);
    }
}
