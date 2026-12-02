package com.xshonsi.cobbleroyale.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.net.ControlInput;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableControl;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.Font;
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

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class CasinoTableScreen extends Screen {
    private static final String TEXT_PREFIX = "screen.cobbleroyale.";
    private static final int TEXT = TableStage.TEXT;
    private static final int GOLD = TableStage.GOLD;
    private static final int MUTED_TEXT = TableStage.MUTED_TEXT;
    private static final int LINE_HEIGHT = 12;
    private static final int ACK_TIMEOUT = 100;
    private static final int NOTICE_TICKS = 100;
    private static final Component WAGER_LABEL = text("wager");
    private static final Component RAISE_LABEL = text("raise_to");
    private static final Component POCKET_LABEL = text("option");
    private static final Component CURRENCY_LABEL = text("currency");
    private static final Component WAITING_LABEL = text("waiting");
    private static final Component WAGER_GUIDE = text("wager_hint");
    private static final Component RAISE_GUIDE = text("raise_hint");
    private static final Component POCKET_GUIDE = text("pocket_hint");
    private static final Component BALANCE_LABEL = text("balance");
    private static final Component PAYOUT_LABEL = text("last_payout");
    private static final Component WAGER_DECREASE = text("wager_decrease");
    private static final Component WAGER_INCREASE = text("wager_increase");
    private static final String BALANCE_KEY = "casino.cobbleroyale.balance";
    private static final String PAYOUT_KEY = "casino.cobbleroyale.result.payout";
    private static final String WAGER_RANGE_KEY = "casino.cobbleroyale.wager.range";
    private static final String WAGER_PROPOSED_KEY = "casino.cobbleroyale.wager.proposed";
    private static final String WAGER_RESERVED_KEY = "casino.cobbleroyale.wager.reserved";
    private static final String WAGER_TOTAL_KEY = "casino.cobbleroyale.wager.total";
    private static final int AMBER_BUTTON = 0xffc87b30;

    private final TableStage.Theme theme;
    private TableSnapshot snapshot;
    private TableVisualSnapshot.Cards cards;
    private TableStage.Layout content;
    private TableStage.Board board;
    private TableStage.Cabinet cabinet;
    private EditBox wager;
    private EditBox pocket;
    private Button spin;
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
    private String displayedTitle;
    private String balance = "—";
    private String balanceExact = "";
    private String lastPayout = "—";
    private String lastPayoutExact = "";
    private BigInteger minWagerBound = BigInteger.ONE;
    private BigInteger maxWagerBound = MoneyFormat.DEFAULT_MAXIMUM_WAGER;
    private Button wagerMinus;
    private Button wagerPlus;
    private TableStage.Area balanceMeter;
    private TableStage.Area payoutMeter;
    private TableStage.Area wagerStrip;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int headerBottom;
    private boolean inlineInput;

    public CasinoTableScreen(TableVisualSnapshot snapshot) {
        super(Component.translatable("block.cobbleroyale." + snapshot.table().game()));
        this.snapshot = snapshot.table();
        cards = snapshot.cards();
        theme = TableStage.Theme.forGame(this.snapshot.game());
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

    public void accept(TableVisualSnapshot update) {
        TableSnapshot incoming = update.table();
        if (!incoming.open() && incoming.revision() < snapshot.revision()) {
            return;
        }
        boolean controlsChanged = !snapshot.controls().equals(incoming.controls());
        boolean linesChanged = !snapshot.lines().equals(incoming.lines());
        snapshot = incoming;
        cards = update.cards();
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
        spin = null;
        wagerMinus = null;
        wagerPlus = null;

        List<TableControl> controls = snapshot.controls();
        boolean canBet = controls.stream().anyMatch(control -> control.input() != ControlInput.NONE);
        raiseInput = controls.stream().anyMatch(control -> control.action().equals("raise"));
        boolean canPickPocket = controls.stream().anyMatch(control -> control.input() == ControlInput.WAGER_AND_OPTION);

        TablePanelLayout layout = TablePanelLayout.fit(width, height, controls.size(), canBet);
        left = layout.left();
        top = layout.top();
        panelWidth = layout.width();
        panelHeight = layout.height();
        headerBottom = layout.headerBottom();
        inlineInput = layout.inlineInput();
        content = TableStage.Layout.fit(layout);
        board = TableStage.Board.fit(content.play(), isAmericanRoulette());
        cabinet = theme == TableStage.Theme.SLOTS ? TableStage.Cabinet.fit(content.play()) : null;
        int innerLeft = left + 10;
        int innerWidth = panelWidth - 20;
        int gap = layout.gap();
        int buttonHeight = layout.buttonHeight();

        if (canBet) {
            int inset = 5;
            int stepButtonWidth = inlineInput ? 16 : 18;
            int stepGap = 2;
            int labelOffset = inlineInput ? font.width(wagerLabel()) + 5 : 0;
            int minusX = innerLeft + inset + labelOffset;
            int wagerX = minusX + stepButtonWidth + stepGap;
            int pocketLabelWidth = inlineInput ? font.width(POCKET_LABEL) + 5 : 0;
            int pocketWidth = inlineInput ? 24 : 50;
            int reserved = stepButtonWidth + stepGap + (canPickPocket ? pocketWidth + pocketLabelWidth + gap : 0);
            int wagerWidth = Math.max(54, Math.min(180, innerLeft + innerWidth - inset - wagerX - reserved));
            int fieldY = headerBottom + (inlineInput ? 0 : 13);
            int fieldH = layout.inputFieldHeight();
            wagerStrip = new TableStage.Area(innerLeft, headerBottom - 1, innerWidth,
                    layout.statusTop() - headerBottom - gap + 2);
            wagerMinus = new TableButton(minusX, fieldY, stepButtonWidth, fieldH,
                    Component.literal("−"), ignored -> stepWager(-1), theme.button);
            wagerMinus.setTooltip(Tooltip.create(WAGER_DECREASE));
            registerWidget("wager_minus", wagerMinus);

            wager = new EditBox(font, wagerX, fieldY, wagerWidth, fieldH, wagerLabel());
            wager.setTextColor(TEXT);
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

            wagerPlus = new TableButton(wager.getRight() + stepGap, fieldY, stepButtonWidth, fieldH,
                    Component.literal("+"), ignored -> stepWager(1), theme.button);
            wagerPlus.setTooltip(Tooltip.create(WAGER_INCREASE));
            registerWidget("wager_plus", wagerPlus);
        }
        if (canPickPocket) {
            int width = inlineInput ? 24 : 50;
            int x = wagerPlus.getRight() + gap + (inlineInput ? font.width(POCKET_LABEL) + 5 : 0);
            pocket = new EditBox(font, x, wager.getY(), width, layout.inputFieldHeight(), POCKET_LABEL);
            pocket.setTextColor(TEXT);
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
        int spinWidth = theme == TableStage.Theme.SLOTS && visibleControls.stream().anyMatch(control -> control.action().equals("bet"))
                ? Math.min(96, innerWidth / 3) : 0;
        int navWidth = pageCount > 1 ? 20 : 0;
        int meterWidth = (innerWidth - spinWidth - (spinWidth == 0 ? gap : 2 * gap)
                - (navWidth == 0 ? 0 : 2 * navWidth + 2 * gap)) / 2;
        balanceMeter = new TableStage.Area(innerLeft, layout.footerTop(), meterWidth, layout.footerHeight());
        payoutMeter = new TableStage.Area(balanceMeter.right() + gap + (spinWidth == 0 ? 0 : spinWidth + gap),
                layout.footerTop(), meterWidth, layout.footerHeight());
        int buttonWidth = (innerWidth - (columns - 1) * gap) / columns;
        for (int index = 0; index < visibleControls.size(); index++) {
            TableControl control = visibleControls.get(index);
            int x = innerLeft + (index % columns) * (buttonWidth + gap);
            int y = layout.actionsTop() + (index / columns) * (buttonHeight + gap);
            boolean spinAction = theme == TableStage.Theme.SLOTS && control.action().equals("bet");
            Component label = spinAction ? text("spin") : control.label().component();
            Button button = spinAction
                    ? new TableButton(balanceMeter.right() + gap, layout.footerTop(), spinWidth, layout.footerHeight(),
                            label, ignored -> send(control), AMBER_BUTTON)
                    : new TableButton(x, y, buttonWidth, buttonHeight, label, ignored -> send(control), actionColor(control));
            if (spinAction) {
                spin = button;
            }
            setLabelTooltip(button, label);
            actionButtons.add(registerWidget("action." + control.action(), button));
        }

        int closeWidth = Math.max(46, font.width(text("close")) + 12);
        Button close = new TableButton(innerLeft + innerWidth - closeWidth, top + 3, closeWidth, buttonHeight,
                text("close"), ignored -> onClose(), 0xff90414f);
        registerWidget("close", close);
        if (pageCount > 1) {
            int nextX = innerLeft + innerWidth - navWidth;
            int prevX = nextX - gap - navWidth;
            Button previous = new TableButton(prevX, layout.footerTop(), navWidth, layout.footerHeight(),
                    Component.literal("<"), ignored -> changePage(-1), theme.button);
            Button next = new TableButton(nextX, layout.footerTop(), navWidth, layout.footerHeight(),
                    Component.literal(">"), ignored -> changePage(1), theme.button);
            previous.setTooltip(Tooltip.create(text("prev")));
            next.setTooltip(Tooltip.create(text("next")));
            previous.active = page > 0;
            next.active = page + 1 < pageCount;
            registerWidget("previous", previous);
            registerWidget("next", next);
        }

        displayedTitle = font.substrByWidth(title, Math.max(1, close.getX() - left - 44)).getString();
        wrapNotice();
        wrapLines();
        refreshActions();
        restoreFocus(focusedId);
    }

    private int actionColor(TableControl control) {
        return switch (control.action()) {
            case "leave", "fold" -> 0xff874353;
            case "join", "bet", "bet_exact", "hit", "call", "check" -> theme.button;
            default -> TableChrome.mix(theme.rim, 0, 3);
        };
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
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x8112162a);
        TableChrome.panel(graphics, new TableStage.Area(left, top, panelWidth, panelHeight), theme.caseColor, theme.rim);
        renderHeader(graphics);
        renderStatus(graphics);

        var entity = minecraft.level == null ? null : minecraft.level.getBlockEntity(snapshot.pos());
        CasinoBlockEntity table = entity instanceof CasinoBlockEntity casino && casino.kind() == theme.game ? casino : null;
        TableStage.Motion motion = TableStage.Motion.at(table, partialTick, minecraft.options.screenEffectScale().get() > 0);
        TableStage.draw(graphics, font, theme, content.play(), board, cabinet, motion, cards,
                pocket == null ? null : pocket.getValue(), mouseX, mouseY, spin != null && spin.active);
        if (wager != null) {
            TableChrome.panel(graphics, wagerStrip, TableChrome.mix(theme.caseColor, theme.rim, 3), theme.rim);
            drawWagerLabel(graphics, wagerLabel());
            if (pocket != null) {
                drawInputLabel(graphics, pocket, POCKET_LABEL);
            } else if (wagerPlus != null) {
                String compactBadge = formatCompactWagerInput();
                int rightStart = wagerPlus.getRight() + 8;
                int availableRight = wagerStrip.right() - rightStart - 4;
                if (!compactBadge.isEmpty() && availableRight >= font.width(compactBadge)) {
                    graphics.drawString(font, compactBadge, rightStart, wager.getY() + 5, GOLD, true);
                    int afterBadge = rightStart + font.width(compactBadge) + 6;
                    if (wagerStrip.right() - afterBadge >= font.width(CURRENCY_LABEL) + 4) {
                        graphics.drawString(font, CURRENCY_LABEL, afterBadge, wager.getY() + 5, TEXT, true);
                    }
                } else if (availableRight >= font.width(CURRENCY_LABEL)) {
                    graphics.drawString(font, CURRENCY_LABEL, rightStart, wager.getY() + 5, TEXT, true);
                }
            }
        }
        renderMeter(graphics, balanceMeter, BALANCE_LABEL, balance, 0xffa2f0ac);
        renderMeter(graphics, payoutMeter, PAYOUT_LABEL, lastPayout, GOLD);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (balanceMeter != null && balanceMeter.contains(mouseX, mouseY) && !balanceExact.isEmpty()) {
            graphics.renderTooltip(font, Component.literal(balanceExact + " " + CURRENCY_LABEL.getString()), mouseX, mouseY);
        } else if (payoutMeter != null && payoutMeter.contains(mouseX, mouseY) && !lastPayoutExact.isEmpty()) {
            graphics.renderTooltip(font, Component.literal(lastPayoutExact + " " + CURRENCY_LABEL.getString()), mouseX, mouseY);
        }
    }

    private void drawWagerLabel(GuiGraphics graphics, Component label) {
        int anchorX = wagerMinus != null ? wagerMinus.getX() : wager.getX();
        int x = inlineInput ? anchorX - font.width(label) - 4 : anchorX;
        int y = inlineInput ? wager.getY() + (wager.getHeight() - font.lineHeight) / 2 : headerBottom + 2;
        graphics.drawString(font, label, x, y, TEXT, true);
    }

    private void drawInputLabel(GuiGraphics graphics, EditBox field, Component label) {
        int x = inlineInput ? field.getX() - font.width(label) - 4 : field.getX();
        int y = inlineInput ? field.getY() + (field.getHeight() - font.lineHeight) / 2 : headerBottom + 2;
        graphics.drawString(font, label, x, y, TEXT, true);
    }

    private void renderHeader(GuiGraphics graphics) {
        int size = Math.min(24, headerBottom - top - 7);
        int x = left + 10;
        int y = top + (headerBottom - top - size) / 2 - 1;
        TableChrome.panel(graphics, new TableStage.Area(x, y, size, size), 0xffffe1ba, theme.rim);
        TableStage.symbol(graphics, theme.emblem, x + 2, y + 2, size - 4);
        graphics.drawString(font, displayedTitle, left + 43,
                y + (size - font.lineHeight) / 2, TEXT, true);
    }

    private void renderMeter(GuiGraphics graphics, TableStage.Area area, Component label, String amount, int ink) {
        TableChrome.panel(graphics, area, 0xff29263d, theme.rim);
        int valueY = area.bottom() - 11;
        graphics.fill(area.x() + 3, valueY, area.right() - 3, area.bottom() - 2, 0xff171829);
        drawFit(graphics, label.getString(), area.x() + 5, area.y() + 2, area.width() - 10, TEXT);
        drawFit(graphics, amount, area.x() + 5, valueY + 1, area.width() - 10, ink);
    }

    private void drawFit(GuiGraphics graphics, String value, int x, int y, int maxWidth, int color) {
        String shown = font.width(value) <= maxWidth ? value
                : font.plainSubstrByWidth(value, Math.max(1, maxWidth - font.width("…"))) + "…";
        graphics.drawString(font, shown, x, y, color, false);
    }

    private void renderStatus(GuiGraphics graphics) {
        TableStage.Area info = content.info();
        int x1 = info.x();
        int x2 = info.right();
        int statusTop = info.y();
        int textBottom = info.bottom();
        if (info.height() == 0) {
            return;
        }
        TableChrome.panel(graphics, info, 0xff222336, theme.rim);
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
                    notice == null ? theme.button : 0xff78334d);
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
            graphics.fill(x2 - 5, trackTop, x2 - 3, textBottom - 4, theme.rim);
            graphics.fill(x2 - 5, thumbTop, x2 - 3, thumbTop + thumb, GOLD);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalScroll, double verticalScroll) {
        if (content.info().contains(mouseX, mouseY) && verticalScroll != 0) {
            scrollLine += verticalScroll > 0 ? -1 : 1;
            clampScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalScroll, verticalScroll);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && spin != null && spin.active && cabinet.lever().contains(mouseX, mouseY)) {
            spin.playDownSound(minecraft.getSoundManager());
            spin.onPress();
            return true;
        }
        if (button == 0 && pocket != null) {
            String selected = board.at(mouseX, mouseY);
            if (selected != null) {
                pocket.setValue(selected);
                return true;
            }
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
        Locale locale = uiLocale();
        balance = "—";
        balanceExact = "";
        minWagerBound = BigInteger.ONE;
        maxWagerBound = MoneyFormat.DEFAULT_MAXIMUM_WAGER;
        for (TableText line : snapshot.lines()) {
            if (line.args().isEmpty()) {
                continue;
            }
            switch (line.key()) {
                case BALANCE_KEY -> {
                    String raw = line.args().getFirst();
                    BigInteger parsed = parseAmount(raw);
                    balance = parsed != null ? MoneyFormat.compact(parsed, locale) : raw;
                    balanceExact = parsed != null ? MoneyFormat.exact(parsed, locale) : raw;
                }
                case PAYOUT_KEY -> {
                    String raw = line.args().getFirst();
                    BigInteger parsed = parseAmount(raw);
                    lastPayout = parsed != null ? MoneyFormat.compact(parsed, locale) : raw;
                    lastPayoutExact = parsed != null ? MoneyFormat.exact(parsed, locale) : raw;
                }
                case WAGER_RANGE_KEY -> {
                    if (line.args().size() >= 2) {
                        BigInteger min = parseAmount(line.args().get(0));
                        BigInteger max = parseAmount(line.args().get(1));
                        if (min != null) {
                            minWagerBound = min;
                        }
                        if (max != null && max.compareTo(minWagerBound) >= 0) {
                            maxWagerBound = max;
                        }
                    }
                }
            }
        }
        renderedLines = snapshot.lines().stream()
            .filter(this::needsStatusLine)
            .map(line -> formatStatusLine(line, locale))
            .flatMap(component -> font.split(component, Math.max(1, content.info().width() - 20)).stream())
            .toList();
        clampScroll();
    }

    private Component formatStatusLine(TableText line, Locale locale) {
        return switch (line.key()) {
            case WAGER_RANGE_KEY -> {
                if (line.args().size() >= 2) {
                    yield Component.translatable(line.key(),
                            formatCompactOrRaw(line.args().get(0), locale),
                            formatCompactOrRaw(line.args().get(1), locale));
                }
                yield line.component();
            }
            case WAGER_PROPOSED_KEY, WAGER_RESERVED_KEY, WAGER_TOTAL_KEY, BALANCE_KEY, PAYOUT_KEY -> {
                if (!line.args().isEmpty()) {
                    yield Component.translatable(line.key(), formatCompactOrRaw(line.args().getFirst(), locale));
                }
                yield line.component();
            }
            default -> line.component();
        };
    }

    private Locale uiLocale() {
        String langCode = minecraft == null ? "en_us" : minecraft.getLanguageManager().getSelected();
        return MoneyFormat.localeForMinecraftCode(langCode);
    }

    private static BigInteger parseAmount(String raw) {
        if (raw == null || raw.isEmpty() || !digitsOnly(raw)) {
            return null;
        }
        try {
            return new BigInteger(raw);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String formatCompactOrRaw(String raw, Locale locale) {
        BigInteger parsed = parseAmount(raw);
        return parsed == null ? raw : MoneyFormat.compact(parsed, locale);
    }

    private String formatCompactWagerInput() {
        if (wager == null) {
            return "";
        }
        BigInteger parsed = parseAmount(wager.getValue());
        return parsed == null || parsed.signum() <= 0 ? "" : MoneyFormat.compact(parsed, uiLocale());
    }

    private void stepWager(int direction) {
        if (wager == null) {
            return;
        }
        BigInteger current = parseAmount(wager.getValue());
        BigInteger min = minWagerBound;
        BigInteger max = maxWagerBound.compareTo(min) >= 0 ? maxWagerBound : min;
        BigInteger next = direction > 0
                ? MoneyFormat.stepUp(current, min, max)
                : MoneyFormat.stepDown(current, min, max);
        wager.setValue(next.toString());
    }

    private boolean needsStatusLine(TableText line) {
        return switch (line.key()) {
            case BALANCE_KEY -> font.width(balance) > balanceMeter.width() - 10;
            case PAYOUT_KEY -> font.width(lastPayout) > payoutMeter.width() - 10;
            default -> true;
        };
    }

    private void wrapNotice() {
        Component message = activeNotice();
        noticeLines = message == null ? List.of() : font.split(message, Math.max(1, content.info().width() - 20));
        clampScroll();
    }

    private Component activeNotice() {
        if (notice != null) {
            return notice.component();
        }
        return pendingTicks > 0 ? WAITING_LABEL : null;
    }

    private int totalVisibleLines() {
        return Math.max(0, (content.info().height() - 8) / LINE_HEIGHT);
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
        if (wager != null) {
            BigInteger parsed = parseAmount(wager.getValue());
            Component guide = raiseInput ? RAISE_GUIDE : WAGER_GUIDE;
            if (parsed != null && parsed.signum() > 0) {
                wager.setTooltip(Tooltip.create(Component.literal(
                        MoneyFormat.exact(parsed, uiLocale()) + " " + CURRENCY_LABEL.getString())));
            } else {
                wager.setTooltip(Tooltip.create(guide));
            }
        }
        if (wagerMinus != null) {
            wagerMinus.active = pendingTicks == 0;
        }
        if (wagerPlus != null) {
            wagerPlus.active = pendingTicks == 0;
        }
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
        return theme == TableStage.Theme.AMERICAN;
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

    private final class TableButton extends Button {
        private final int body;

        private TableButton(int x, int y, int width, int height, Component label, OnPress action, int body) {
            super(x, y, width, height, label, action, DEFAULT_NARRATION);
            this.body = body;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean focused = active && isHoveredOrFocused();
            int face = !active ? 0xff4a4557 : focused ? TableChrome.mix(body, 0xffffff, 1) : body;
            TableChrome.button(graphics, new TableStage.Area(getX(), getY(), getWidth(), getHeight()), face, focused);
            Font buttonFont = CasinoTableScreen.this.font;
            renderString(graphics, buttonFont, active ? TEXT : MUTED_TEXT);
        }
    }
}
