package com.xshonsi.cobbleroyale.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.mc.net.ControlInput;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableControl;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    private static final int LINE_HEIGHT = 12;
    private static final int BOARD_HEIGHT = 53;
    private static final int POCKET_GAP = 16;
    private static final int POCKET_HEIGHT = 47;
    private static final int ZERO_SPLIT = 24;
    private static final int ACK_TIMEOUT = 100;
    private static final int NOTICE_TICKS = 100;
    private static final List<PocketCell> NUMBERED_POCKETS = IntStream.rangeClosed(1, 36)
        .mapToObj(Pocket::new)
        .map(value -> new PocketCell(value.uiLabel(), value.color() == Pocket.Color.RED ? 0xFF892F36 : 0xFF202428))
        .toList();
    private static final Component WAGER_LABEL = text("wager");
    private static final Component RAISE_LABEL = text("raise_to");
    private static final Component POCKET_LABEL = text("option");
    private static final Component CURRENCY_LABEL = text("currency");
    private static final Component WAITING_LABEL = text("waiting");
    private static final Component WAGER_GUIDE = text("wager_hint");
    private static final Component RAISE_GUIDE = text("raise_hint");
    private static final Component POCKET_GUIDE = text("pocket_hint");

    private record PocketCell(String label, int color) {}

    private TableSnapshot snapshot;
    private EditBox wager;
    private EditBox pocket;
    private final List<Button> actionButtons = new ArrayList<>();
    private final Map<String, AbstractWidget> widgetsById = new HashMap<>();
    private String savedWager = "";
    private String savedRaise = "";
    private String savedPocket = "";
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
    private long pendingRevision;
    private Component pageLabel;
    private int pageLabelCenter;
    private String displayedTitle;
    private boolean showCurrency;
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
        triggerImmediateNarration(true);
    }

    public void accept(TableSnapshot incoming) {
        if (!incoming.open() && incoming.revision() < snapshot.revision()) {
            return;
        }
        boolean controlsChanged = !snapshot.controls().equals(incoming.controls());
        boolean linesChanged = !snapshot.lines().equals(incoming.lines());
        snapshot = incoming;
        boolean acknowledged = pendingTicks > 0 && (incoming.open() || incoming.revision() > pendingRevision);
        if (acknowledged) {
            pendingTicks = 0;
        }
        if (controlsChanged) {
            init();
        } else {
            if (linesChanged) {
                wrapLines();
            }
            if (acknowledged) {
                wrapNotice();
            }
            refreshActions();
        }
    }

    @Override
    protected void repositionElements() {
        init();
    }

    @Override
    protected void init() {
        var focusedWidget = getFocused();
        String focusedId = widgetsById.entrySet().stream()
            .filter(entry -> entry.getValue() == focusedWidget)
            .map(Map.Entry::getKey)
            .findFirst().orElse("");
        int wagerCursor = wager == null ? -1 : wager.getCursorPosition();
        int pocketCursor = pocket == null ? -1 : pocket.getCursorPosition();
        boolean wasRaiseInput = raiseInput;
        clearFocus();
        clearWidgets();
        actionButtons.clear();
        widgetsById.clear();
        wager = null;
        pocket = null;

        List<TableControl> controls = snapshot.controls();
        boolean canBet = controls.stream().anyMatch(control -> control.input() != ControlInput.NONE);
        raiseInput = controls.stream().anyMatch(control -> control.action().equals("raise"));
        boolean canPickPocket = controls.stream().anyMatch(control -> control.input() == ControlInput.WAGER_AND_OPTION);

        TablePanelLayout layout = TablePanelLayout.fit(width, height, controls.size(), canBet);
        left = layout.left();
        top = layout.top();
        panelWidth = layout.width();
        panelHeight = layout.height();
        footerTop = layout.footerTop();
        wagerTop = layout.inputTop();
        statusTop = layout.statusTop();
        statusBottom = layout.statusBottom();
        int innerLeft = left + 10;
        int innerWidth = panelWidth - 20;
        int gap = layout.gap();
        int buttonHeight = layout.buttonHeight();

        if (canBet) {
            int wagerWidth = canPickPocket ? Math.min(180, innerWidth - 62) : Math.min(260, innerWidth);
            wager = new EditBox(font, innerLeft, wagerTop + 12, wagerWidth, layout.inputFieldHeight(), wagerLabel());
            wager.setMaxLength(TableAction.MAX_AMOUNT_LENGTH);
            wager.setFilter(CasinoTableScreen::digitsOnly);
            wager.setValue(raiseInput ? savedRaise : savedWager);
            if (wasRaiseInput == raiseInput && wagerCursor >= 0) {
                wager.moveCursorTo(wagerCursor, false);
            }
            wager.setResponder(value -> {
                if (raiseInput) {
                    savedRaise = value;
                } else {
                    savedWager = value;
                }
                refreshActions();
            });
            wager.setTooltip(Tooltip.create(raiseInput ? RAISE_GUIDE : WAGER_GUIDE));
            registerWidget("wager", wager);
        }
        if (canPickPocket) {
            pocket = new EditBox(font, innerLeft + wager.getWidth() + gap, wagerTop + 12, 56, layout.inputFieldHeight(), POCKET_LABEL);
            pocket.setMaxLength(2);
            pocket.setFilter(CasinoTableScreen::digitsOnly);
            pocket.setValue(savedPocket);
            if (pocketCursor >= 0) {
                pocket.moveCursorTo(pocketCursor, false);
            }
            pocket.setResponder(value -> {
                savedPocket = value;
                refreshActions();
            });
            pocket.setTooltip(Tooltip.create(POCKET_GUIDE));
            registerWidget("pocket", pocket);
        }

        int columns = layout.columns();
        int perPage = columns * layout.actionRows();
        pageCount = Math.max(1, (controls.size() + perPage - 1) / perPage);
        for (int index = 0; index < controls.size(); index++) {
            if (focusedId.equals("action." + controls.get(index).action())) {
                page = index / perPage;
                break;
            }
        }
        page = Math.min(page, pageCount - 1);
        pageLabel = Component.translatable(TEXT_PREFIX + "page", page + 1, pageCount);
        int start = page * perPage;
        visibleControls = controls.subList(start, Math.min(start + perPage, controls.size()));
        int buttonWidth = (innerWidth - (columns - 1) * gap) / columns;
        for (int index = 0; index < visibleControls.size(); index++) {
            TableControl control = visibleControls.get(index);
            int x = innerLeft + (index % columns) * (buttonWidth + gap);
            int y = layout.actionsTop() + (index / columns) * (buttonHeight + gap);
            Component label = control.label().component();
            Button button = Button.builder(label, ignored -> send(control))
                .bounds(x, y, buttonWidth, buttonHeight)
                .build();
            setLabelTooltip(button, label);
            actionButtons.add(registerWidget("action." + control.action(), button));
        }

        int footerButtonWidth = Math.min(panelWidth >= 300 ? 70 : 57, (innerWidth - 2 * gap) / 3);
        Button close = Button.builder(text("close"), ignored -> onClose())
            .bounds(innerLeft, footerTop, footerButtonWidth, buttonHeight).build();
        setLabelTooltip(close, close.getMessage());
        registerWidget("close", close);
        pageLabelCenter = -1;
        if (pageCount > 1) {
            int nextX = left + panelWidth - 10 - footerButtonWidth;
            int prevX = nextX - gap - footerButtonWidth;
            if (font.width(pageLabel) + 8 <= prevX - close.getRight()) {
                pageLabelCenter = (close.getRight() + prevX) / 2;
            }
            Button previous = Button.builder(text("prev"), ignored -> changePage(-1))
                .bounds(prevX, footerTop, footerButtonWidth, buttonHeight).build();
            Button next = Button.builder(text("next"), ignored -> changePage(1))
                .bounds(nextX, footerTop, footerButtonWidth, buttonHeight).build();
            setLabelTooltip(previous, previous.getMessage());
            setLabelTooltip(next, next.getMessage());
            previous.active = page > 0;
            next.active = page + 1 < pageCount;
            registerWidget("previous", previous);
            registerWidget("next", next);
        }

        boolean showBoard = canPickPocket && panelWidth >= 338 && statusBottom - statusTop >= BOARD_HEIGHT + 42;
        cellWidth = showBoard ? (innerWidth - 14) / 13 : 0;
        boardLeft = innerLeft + (innerWidth - 13 * cellWidth) / 2;
        boardTop = statusBottom - BOARD_HEIGHT;
        textBottom = showBoard ? boardTop - gap : statusBottom;
        displayedTitle = font.substrByWidth(title, Math.max(1, panelWidth - 47)).getString();
        showCurrency = wager != null && pocket == null
            && left + panelWidth - wager.getRight() > font.width(CURRENCY_LABEL) + 18;
        wrapNotice();
        wrapLines();
        refreshActions();
        restoreFocus(focusedId);
    }

    private <T extends AbstractWidget> T registerWidget(String id, T widget) {
        widgetsById.put(id, widget);
        return addRenderableWidget(widget);
    }

    private void setLabelTooltip(Button button, Component label) {
        if (font.width(label) > button.getWidth() - 6) {
            button.setTooltip(Tooltip.create(label));
        }
    }

    private void restoreFocus(String focusedId) {
        AbstractWidget target = widgetsById.get(focusedId);
        if (target != null && !target.active && focusedId.equals("previous")) {
            target = widgetsById.get("next");
        } else if (target != null && !target.active && focusedId.equals("next")) {
            target = widgetsById.get("previous");
        }
        if (target != null && target.active) {
            setInitialFocus(target);
        }
    }

    @Override
    public void tick() {
        if (pendingTicks > 0 && --pendingTicks == 0) {
            showNotice(new TableText(TEXT_PREFIX + "no_response"));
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
                graphics.drawString(font, POCKET_LABEL, pocket.getX(), wagerTop, TEXT, false);
            } else if (showCurrency) {
                graphics.drawString(font, CURRENCY_LABEL, wager.getRight() + 7, wager.getY() + 6, MUTED_TEXT, false);
            }
        }
        if (pageLabelCenter >= 0) {
            graphics.drawCenteredString(font, pageLabel, pageLabelCenter, footerTop + 5, MUTED_TEXT);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void renderHeader(GuiGraphics graphics) {
        int emblemX = left + 13;
        int emblemY = top + (statusTop - top - 16) / 2;
        graphics.fill(emblemX + 3, emblemY, emblemX + 13, emblemY + 16, GOLD);
        graphics.fill(emblemX, emblemY + 3, emblemX + 16, emblemY + 13, GOLD);
        graphics.fill(emblemX + 2, emblemY + 3, emblemX + 14, emblemY + 8, 0xFFAE3738);
        graphics.fill(emblemX + 2, emblemY + 8, emblemX + 14, emblemY + 10, 0xFF151819);
        graphics.fill(emblemX + 2, emblemY + 10, emblemX + 14, emblemY + 13, 0xFFF2DDAE);
        graphics.fill(emblemX + 6, emblemY + 7, emblemX + 10, emblemY + 11, GOLD);
        graphics.drawString(font, displayedTitle, left + 36, top + (statusTop - top - font.lineHeight) / 2, TEXT, false);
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

        int noticeRows = visibleNoticeCount();
        int contentTop = statusTop + 5 + noticeRows * LINE_HEIGHT;
        int lines = visibleLineCount();
        graphics.enableScissor(x1 + 2, statusTop + 2, x2 - 2, textBottom);
        try {
            if (noticeRows > 0) {
                graphics.fill(x1 + 3, statusTop + 3, x2 - 4, statusTop + 6 + noticeRows * LINE_HEIGHT,
                    notice == null ? DARK_GOLD : 0xFF623131);
                for (int index = 0; index < noticeRows; index++) {
                    graphics.drawString(font, noticeLines.get(index), x1 + 8,
                        statusTop + 5 + index * LINE_HEIGHT, TEXT, false);
                }
            }
            for (int index = 0; index < lines && index + scrollLine < renderedLines.size(); index++) {
                graphics.drawString(
                    font, renderedLines.get(index + scrollLine),
                    x1 + 8, contentTop + index * LINE_HEIGHT, TEXT, false
                );
            }
        } finally {
            graphics.disableScissor();
        }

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
                PocketCell wheelPocket = NUMBERED_POCKETS.get(number - 1);
                drawPocket(
                    graphics, wheelPocket.label(), boardLeft + (column + 1) * cellWidth,
                    boardTop + row * POCKET_GAP, cellWidth, POCKET_GAP - 1, wheelPocket.color(), mouseX, mouseY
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

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == InputConstants.KEY_PAGEUP || key == InputConstants.KEY_PAGEDOWN) {
            int step = Math.max(1, visibleLineCount() - 1);
            scrollLine += key == InputConstants.KEY_PAGEUP ? -step : step;
            clampScroll();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    private void changePage(int delta) {
        page += delta;
        init();
        triggerImmediateNarration(true);
    }

    private void wrapLines() {
        renderedLines = snapshot.lines().stream()
            .flatMap(line -> font.split(line.component(), Math.max(1, panelWidth - 40)).stream())
            .toList();
        clampScroll();
    }

    private void wrapNotice() {
        Component message = activeNotice();
        noticeLines = message == null ? List.of() : font.split(message, Math.max(1, panelWidth - 40));
        clampScroll();
    }

    private Component activeNotice() {
        if (notice != null) {
            return notice.component();
        }
        return pendingTicks > 0 ? WAITING_LABEL : null;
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
            showNotice(new TableText(TEXT_PREFIX + "disconnected"));
            return;
        }
        String wagerValue = control.input() == ControlInput.NONE ? "" : wager.getValue();
        String option = control.input() == ControlInput.WAGER_AND_OPTION ? pocket.getValue() : "";
        ClientPlayNetworking.send(new TableAction(snapshot.pos(), snapshot.revision(), control.action(), wagerValue, option));
        pendingTicks = ACK_TIMEOUT;
        pendingRevision = snapshot.revision();
        notice = null;
        noticeTicks = 0;
        wrapNotice();
        refreshActions();
        triggerImmediateNarration(true);
    }

    @Override
    public void removed() {
        if (ClientPlayNetworking.canSend(TableAction.TYPE)) {
            ClientPlayNetworking.send(new TableAction(snapshot.pos(), snapshot.revision(), "close", "", ""));
        }
    }

    @Override
    protected void updateNarrationState(NarrationElementOutput narration) {
        super.updateNarrationState(narration);
        Component message = activeNotice();
        if (message != null) {
            narration.add(NarratedElementType.HINT, message);
        } else if (renderedLines.size() > visibleLineCount()) {
            narration.add(NarratedElementType.HINT, text("scroll_hint"));
        }
        if (pageCount > 1) {
            narration.add(NarratedElementType.POSITION, pageLabel);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private Component wagerLabel() {
        return raiseInput ? RAISE_LABEL : WAGER_LABEL;
    }

    private static boolean digitsOnly(String value) {
        return value.chars().allMatch(digit -> digit >= '0' && digit <= '9');
    }

    private static Component text(String key) {
        return Component.translatable(TEXT_PREFIX + key);
    }
}
