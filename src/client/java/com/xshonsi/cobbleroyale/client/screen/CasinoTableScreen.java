package com.xshonsi.cobbleroyale.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import com.xshonsi.cobbleroyale.game.roulette.RouletteBoardGeometry;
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
    private static final Component CURRENCY_LABEL = text("currency");
    private static final Component WAITING_LABEL = text("waiting");
    private static final Component WAGER_GUIDE = text("wager_hint");
    private static final Component RAISE_GUIDE = text("raise_hint");
    private static final Component BALANCE_LABEL = text("balance");
    private static final Component TOTAL_BET_LABEL = text("total_bet");
    private static final Component PAYOUT_LABEL = text("last_payout");
    private static final Component WAGER_DECREASE = text("wager_decrease");
    private static final Component WAGER_INCREASE = text("wager_increase");
    private static final Component TAB_BOARD = text("roulette.tab_board");
    private static final Component TAB_WHEEL = text("roulette.tab_wheel");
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
    private TableVisualSnapshot.RouletteState rouletteState;
    private TableStage.Layout content;
    private TableStage.Board board;
    private TableStage.Cabinet cabinet;
    private RouletteScreenLayout rouletteLayout;
    private RouletteBoardGeometry rouletteGeometry;
    private RouletteBoardGeometry.Anchor focusedAnchor;
    private boolean rouletteWheelTab;
    private int selectedChipIndex;
    private final List<Button> chipButtons = new ArrayList<>();
    private final Map<String, Button> rouletteActionButtons = new HashMap<>();
    private Button rouletteSeatButton;
    private Button tabBoardButton;
    private Button tabWheelButton;
    private EditBox wager;
    private Button spin;
    private final List<Button> actionButtons = new ArrayList<>();
    private final Map<String, AbstractWidget> widgetsById = new HashMap<>();
    private String savedWager = "10";
    private String savedRaise = "";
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
    private String totalBet = "0";
    private String totalBetExact = "0";
    private String lastPayout = "—";
    private String lastPayoutExact = "";
    private String rouletteStatusLine = "";
    private BigInteger minWagerBound = BigInteger.ONE;
    private BigInteger maxWagerBound = MoneyFormat.DEFAULT_MAXIMUM_WAGER;
    private Button wagerMinus;
    private Button wagerPlus;
    private TableStage.Area balanceMeter;
    private TableStage.Area totalBetMeter;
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
        rouletteState = snapshot.roulette();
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
        boolean rouletteChanged = !rouletteState.equals(update.roulette());
        snapshot = incoming;
        cards = update.cards();
        rouletteState = update.roulette();
        boolean acknowledged = pendingTicks > 0 && (incoming.open() || incoming.revision() > pendingRevision);
        if (acknowledged) {
            pendingTicks = 0;
        }
        if (controlsChanged) {
            init();
        } else {
            if (linesChanged || rouletteChanged) {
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
        boolean wasRaiseInput = raiseInput;
        clearFocus();
        clearWidgets();
        actionButtons.clear();
        chipButtons.clear();
        rouletteActionButtons.clear();
        widgetsById.clear();
        wager = null;
        spin = null;
        wagerMinus = null;
        wagerPlus = null;
        rouletteSeatButton = null;
        tabBoardButton = null;
        tabWheelButton = null;
        totalBetMeter = null;

        if (theme.roulette()) {
            initRoulette(focusedId, wagerCursor);
            return;
        }

        List<TableControl> controls = snapshot.controls();
        boolean canBet = controls.stream().anyMatch(control -> control.input() != ControlInput.NONE);
        raiseInput = controls.stream().anyMatch(control -> control.action().equals("raise"));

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
            int reserved = stepButtonWidth + stepGap;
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

    private void initRoulette(String focusedId, int wagerCursor) {
        rouletteLayout = RouletteScreenLayout.fit(width, height);
        rouletteGeometry = rouletteLayout.boardGeometry(isAmericanRoulette());
        if (focusedAnchor != null) {
            focusedAnchor = rouletteGeometry.anchor(focusedAnchor.bet().id());
        }
        TableStage.Area panel = rouletteLayout.panel();
        left = panel.x();
        top = panel.y();
        panelWidth = panel.width();
        panelHeight = panel.height();
        headerBottom = rouletteLayout.header().bottom();
        inlineInput = true;
        raiseInput = false;
        pageCount = 1;
        page = 0;
        visibleControls = snapshot.controls();

        TableStage.Area header = rouletteLayout.header();
        int btnH = Math.min(header.height(), rouletteLayout.buttonHeight());
        int closeW = Math.max(38, font.width(text("close")) + 10);
        Button close = new TableButton(header.right() - closeW, header.y(), closeW, btnH,
                text("close"), ignored -> onClose(), 0xff90414f);
        registerWidget("close", close);

        TableControl seatControl = findControl("leave");
        if (seatControl == null) {
            seatControl = findControl("join");
        }
        int titleRightLimit = close.getX() - 6;
        if (seatControl != null) {
            TableControl resolvedSeat = seatControl;
            Component seatLabel = resolvedSeat.label().component();
            int seatW = Math.min(96, Math.max(52, font.width(seatLabel) + 12));
            int seatColor = resolvedSeat.action().equals("leave") ? 0xff874353 : theme.button;
            rouletteSeatButton = new TableButton(close.getX() - seatW - 4, header.y(), seatW, btnH,
                    seatLabel, ignored -> send(resolvedSeat), seatColor);
            setLabelTooltip(rouletteSeatButton, seatLabel);
            registerWidget("action." + resolvedSeat.action(), rouletteSeatButton);
            titleRightLimit = rouletteSeatButton.getX() - 6;
        }
        displayedTitle = font.substrByWidth(title, Math.max(24, titleRightLimit - header.x() - 24)).getString();

        // Tab buttons if small viewport fallback is active
        if (rouletteLayout.tabbed()) {
            TableStage.Area stage = rouletteLayout.stage();
            int tabH = rouletteLayout.panel().height() < 170 ? 14 : 16;
            int tabW = Math.min(84, (stage.width() - 12) / 2);
            int tabX = stage.x() + (stage.width() - tabW * 2 - 4) / 2;
            tabBoardButton = new TableButton(tabX, stage.y() + 1, tabW, tabH, TAB_BOARD,
                    ignored -> { rouletteWheelTab = false; refreshActions(); }, theme.button);
            tabWheelButton = new TableButton(tabX + tabW + 4, stage.y() + 1, tabW, tabH, TAB_WHEEL,
                    ignored -> { rouletteWheelTab = true; refreshActions(); }, theme.button);
            registerWidget("tab_board", tabBoardButton);
            registerWidget("tab_wheel", tabWheelButton);
        }

        // Control bar: 7 chips + (- / wager / +) + Undo / Clear / Repeat / Double
        TableStage.Area bar = rouletteLayout.controlBar();
        int rowH = rouletteLayout.buttonHeight();
        boolean twoRows = rouletteLayout.twoRowControls();
        int chipRowY = bar.y();
        int actionRowY = twoRows ? bar.y() + rowH + 2 : bar.y();
        Locale locale = uiLocale();

        int chipGap = 2;
        int chipCount = MoneyFormat.CHIP_DENOMINATIONS.size();
        int stepW = 14;
        int wagerBoxW = twoRows ? Math.min(66, Math.max(44, bar.width() - chipCount * 22 - 2 * stepW - 22)) : 56;
        int chipsBudget = twoRows
                ? bar.width() - (2 * stepW + wagerBoxW + 8)
                : Math.min(224, (int) (bar.width() * 0.40));
        int chipW = Math.max(16, (chipsBudget - (chipCount - 1) * chipGap) / chipCount);

        int cursorX = bar.x();
        for (int index = 0; index < chipCount; index++) {
            int chipIdx = index;
            String label = RouletteStageRenderer.chipLabel(index, locale);
            int fill = RouletteStageRenderer.CHIP_FILLS[index];
            Button chipBtn = new TableButton(cursorX, chipRowY, chipW, rowH,
                    Component.literal(label), ignored -> selectChip(chipIdx), fill);
            BigInteger denom = MoneyFormat.CHIP_DENOMINATIONS.get(index);
            chipBtn.setTooltip(Tooltip.create(Component.literal(
                    MoneyFormat.exact(denom, locale) + " " + CURRENCY_LABEL.getString() + " [" + (index + 1) + "]")));
            chipButtons.add(registerWidget("chip_" + index, chipBtn));
            cursorX += chipW + chipGap;
        }

        cursorX += 2;
        wagerMinus = new TableButton(cursorX, chipRowY, stepW, rowH,
                Component.literal("−"), ignored -> stepWager(-1), theme.button);
        wagerMinus.setTooltip(Tooltip.create(WAGER_DECREASE));
        registerWidget("wager_minus", wagerMinus);
        cursorX += stepW + 1;

        int actualWagerW = twoRows ? Math.max(36, bar.right() - stepW - 1 - cursorX) : wagerBoxW;
        wager = new EditBox(font, cursorX, chipRowY, actualWagerW, rowH, wagerLabel());
        wager.setTextColor(TEXT);
        wager.setMaxLength(TableAction.MAX_AMOUNT_LENGTH);
        wager.setFilter(CasinoTableScreen::digitsOnly);
        if (savedWager.isEmpty()) {
            savedWager = MoneyFormat.CHIP_DENOMINATIONS.get(selectedChipIndex).toString();
        }
        wager.setValue(savedWager);
        if (wagerCursor >= 0) {
            wager.moveCursorTo(wagerCursor, false);
        }
        wager.setResponder(value -> {
            savedWager = value;
            syncChipSelectionFromWager();
            refreshActions();
        });
        registerWidget("wager", wager);
        cursorX += actualWagerW + 1;

        wagerPlus = new TableButton(cursorX, chipRowY, stepW, rowH,
                Component.literal("+"), ignored -> stepWager(1), theme.button);
        wagerPlus.setTooltip(Tooltip.create(WAGER_INCREASE));
        registerWidget("wager_plus", wagerPlus);

        // 4 Roulette action buttons (Undo, Clear, Repeat, Double)
        String[] rouletteActions = {"roulette_undo", "roulette_clear", "roulette_repeat", "roulette_double"};
        int actionStartX = twoRows ? bar.x() : wagerPlus.getRight() + 4;
        int actionAvailW = bar.right() - actionStartX;
        int actionGap = 2;
        int actionW = Math.max(24, (actionAvailW - (rouletteActions.length - 1) * actionGap) / rouletteActions.length);
        for (int index = 0; index < rouletteActions.length; index++) {
            String actionId = rouletteActions[index];
            int bx = actionStartX + index * (actionW + actionGap);
            Component label = Component.translatable("casino.cobbleroyale.action." + actionId);
            int color = actionId.equals("roulette_clear") ? 0xff874353
                    : actionId.equals("roulette_double") ? AMBER_BUTTON : theme.button;
            Button btn = new TableButton(bx, actionRowY, actionW, rowH, label,
                    ignored -> sendDirectAction(actionId, "", ""), color);
            setLabelTooltip(btn, label);
            rouletteActionButtons.put(actionId, registerWidget("action." + actionId, btn));
        }

        // Footer: Balance | Total Bet | Last Payout
        TableStage.Area footer = rouletteLayout.footer();
        int fg = rouletteLayout.gap();
        int meterW = (footer.width() - 2 * fg) / 3;
        balanceMeter = new TableStage.Area(footer.x(), footer.y(), meterW, footer.height());
        totalBetMeter = new TableStage.Area(balanceMeter.right() + fg, footer.y(), meterW, footer.height());
        payoutMeter = new TableStage.Area(totalBetMeter.right() + fg, footer.y(),
                footer.right() - (totalBetMeter.right() + fg), footer.height());

        syncChipSelectionFromWager();
        wrapNotice();
        wrapLines();
        refreshActions();
        restoreFocus(focusedId);
    }

    private TableControl findControl(String actionId) {
        for (TableControl control : snapshot.controls()) {
            if (control.action().equals(actionId)) {
                return control;
            }
        }
        return null;
    }

    private void selectChip(int index) {
        selectedChipIndex = Math.max(0, Math.min(MoneyFormat.CHIP_DENOMINATIONS.size() - 1, index));
        BigInteger amount = MoneyFormat.CHIP_DENOMINATIONS.get(selectedChipIndex);
        if (wager != null) {
            wager.setValue(amount.toString());
        } else {
            savedWager = amount.toString();
        }
        refreshActions();
    }

    private void syncChipSelectionFromWager() {
        BigInteger parsed = parseAmount(savedWager);
        if (parsed == null) {
            return;
        }
        int idx = MoneyFormat.CHIP_DENOMINATIONS.indexOf(parsed);
        if (idx >= 0) {
            selectedChipIndex = idx;
        }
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

        var entity = minecraft.level == null ? null : minecraft.level.getBlockEntity(snapshot.pos());
        CasinoBlockEntity table = entity instanceof CasinoBlockEntity casino && casino.kind() == theme.game ? casino : null;
        TableStage.Motion motion = TableStage.Motion.at(table, partialTick, minecraft.options.screenEffectScale().get() > 0);

        if (theme.roulette()) {
            renderRouletteBackground(graphics, motion, mouseX, mouseY);
            return;
        }

        renderHeader(graphics);
        renderStatus(graphics);
        TableStage.draw(graphics, font, theme, content.play(), board, cabinet, motion, cards,
                null, mouseX, mouseY, spin != null && spin.active);
        if (wager != null) {
            TableChrome.panel(graphics, wagerStrip, TableChrome.mix(theme.caseColor, theme.rim, 3), theme.rim);
            drawWagerLabel(graphics, wagerLabel());
            if (wagerPlus != null) {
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

    private void renderRouletteBackground(GuiGraphics graphics, TableStage.Motion motion, int mouseX, int mouseY) {
        TableStage.Area header = rouletteLayout.header();
        int emblemSize = Math.min(18, header.height());
        int emblemY = header.y() + (header.height() - emblemSize) / 2;
        TableChrome.panel(graphics, new TableStage.Area(header.x(), emblemY, emblemSize, emblemSize), 0xffffe1ba, theme.rim);
        TableStage.symbol(graphics, theme.emblem, header.x() + 2, emblemY + 2, emblemSize - 4);
        int titleX = header.x() + emblemSize + 5;
        int titleY = header.y() + (header.height() - font.lineHeight) / 2;
        graphics.drawString(font, displayedTitle, titleX, titleY, TEXT, true);

        // Compact status / notice inline in header
        Component activeNotice = activeNotice();
        String statusText = activeNotice != null ? activeNotice.getString() : rouletteStatusLine;
        int statusLeft = titleX + font.width(displayedTitle) + 8;
        int statusRight = (rouletteSeatButton != null ? rouletteSeatButton.getX() : header.right() - 50) - 6;
        if (!statusText.isEmpty() && statusRight - statusLeft > 30) {
            int statusColor = activeNotice != null ? 0xffffa6b8 : GOLD;
            drawFit(graphics, statusText, statusLeft, titleY, statusRight - statusLeft, statusColor);
        }

        RouletteStageRenderer.drawHistory(graphics, font, rouletteLayout.historyBar(), rouletteState.history(), theme);

        RouletteBoardGeometry.Anchor hovered = (!rouletteLayout.tabbed() || !rouletteWheelTab)
                && motion.phase() != 1 ? rouletteGeometry.hitTest(mouseX, mouseY) : null;
        RouletteBoardGeometry.Anchor activeAnchor = hovered != null ? hovered : focusedAnchor;
        RouletteStageRenderer.drawStage(graphics, font, theme, rouletteLayout, rouletteGeometry, motion,
                rouletteState, activeAnchor, rouletteWheelTab, rouletteState.bettingOpen());

        renderMeter(graphics, balanceMeter, BALANCE_LABEL, balance, 0xffa2f0ac);
        if (totalBetMeter != null) {
            renderMeter(graphics, totalBetMeter, TOTAL_BET_LABEL, totalBet, 0xff8ad8ff);
        }
        renderMeter(graphics, payoutMeter, PAYOUT_LABEL, lastPayout, GOLD);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (balanceMeter != null && balanceMeter.contains(mouseX, mouseY) && !balanceExact.isEmpty()) {
            graphics.renderTooltip(font, Component.literal(balanceExact + " " + CURRENCY_LABEL.getString()), mouseX, mouseY);
        } else if (totalBetMeter != null && totalBetMeter.contains(mouseX, mouseY) && !totalBetExact.isEmpty()) {
            graphics.renderTooltip(font, Component.literal(totalBetExact + " " + CURRENCY_LABEL.getString()), mouseX, mouseY);
        } else if (payoutMeter != null && payoutMeter.contains(mouseX, mouseY) && !lastPayoutExact.isEmpty()) {
            graphics.renderTooltip(font, Component.literal(lastPayoutExact + " " + CURRENCY_LABEL.getString()), mouseX, mouseY);
        } else if (theme.roulette() && rouletteGeometry != null && (!rouletteLayout.tabbed() || !rouletteWheelTab)) {
            var entity = minecraft.level == null ? null : minecraft.level.getBlockEntity(snapshot.pos());
            CasinoBlockEntity table = entity instanceof CasinoBlockEntity casino && casino.kind() == theme.game ? casino : null;
            boolean spinning = table != null && table.visualPhase() == 1;
            if (!spinning) {
                RouletteBoardGeometry.Anchor hovered = rouletteGeometry.hitTest(mouseX, mouseY);
                if (hovered != null) {
                    List<Component> tip = new ArrayList<>(2);
                    tip.add(RouletteStageRenderer.describeBet(hovered.bet(), isAmericanRoulette()));
                    BigInteger ownOnZone = ownAmountOnZone(hovered.bet().id());
                    if (ownOnZone.signum() > 0) {
                        Locale loc = uiLocale();
                        tip.add(Component.translatable("screen.cobbleroyale.roulette.zone_stake",
                                MoneyFormat.exact(ownOnZone, loc)));
                    }
                    graphics.renderComponentTooltip(font, tip, mouseX, mouseY);
                }
            }
        }
    }

    private BigInteger ownAmountOnZone(String betId) {
        BigInteger sum = BigInteger.ZERO;
        for (TableVisualSnapshot.RouletteChip chip : rouletteState.chips()) {
            if (chip.mine() && chip.betId().equals(betId)) {
                sum = sum.add(chip.amount());
            }
        }
        return sum;
    }

    private void drawWagerLabel(GuiGraphics graphics, Component label) {
        int anchorX = wagerMinus != null ? wagerMinus.getX() : wager.getX();
        int x = inlineInput ? anchorX - font.width(label) - 4 : anchorX;
        int y = inlineInput ? wager.getY() + (wager.getHeight() - font.lineHeight) / 2 : headerBottom + 2;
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
        if (area.height() <= 20) {
            String combined = label.getString() + ": " + amount;
            int valueY = area.y() + (area.height() - font.lineHeight) / 2;
            drawFit(graphics, combined, area.x() + 5, valueY, area.width() - 10, ink);
            return;
        }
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
        if (!theme.roulette() && content != null && content.info().contains(mouseX, mouseY) && verticalScroll != 0) {
            scrollLine += verticalScroll > 0 ? -1 : 1;
            clampScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalScroll, verticalScroll);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && spin != null && spin.active && cabinet != null && cabinet.lever().contains(mouseX, mouseY)) {
            spin.playDownSound(minecraft.getSoundManager());
            spin.onPress();
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && theme.roulette() && rouletteGeometry != null
                && (!rouletteLayout.tabbed() || !rouletteWheelTab)
                && rouletteState.bettingOpen() && pendingTicks == 0) {
            RouletteBoardGeometry.Anchor anchor = rouletteGeometry.hitTest(mouseX, mouseY);
            if (anchor != null) {
                focusedAnchor = anchor;
                placeRouletteBet(anchor);
                return true;
            }
        }
        return false;
    }

    private void placeRouletteBet(RouletteBoardGeometry.Anchor anchor) {
        if (wager == null || !TableAction.isPositiveAmount(wager.getValue())) {
            showNotice(new TableText(TEXT_PREFIX + "wager_hint"));
            return;
        }
        sendDirectAction("roulette_bet", wager.getValue(), anchor.bet().id());
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (theme.roulette() && (wager == null || !wager.isFocused())) {
            if (key >= InputConstants.KEY_1 && key <= InputConstants.KEY_7) {
                selectChip(key - InputConstants.KEY_1);
                return true;
            }
            if (key == InputConstants.KEY_DELETE && findControl("roulette_undo") != null && pendingTicks == 0) {
                sendDirectAction("roulette_undo", "", "");
                return true;
            }
            if (rouletteGeometry != null && (!rouletteLayout.tabbed() || !rouletteWheelTab)) {
                int dx = key == InputConstants.KEY_LEFT ? -1 : key == InputConstants.KEY_RIGHT ? 1 : 0;
                int dy = key == InputConstants.KEY_UP ? -1 : key == InputConstants.KEY_DOWN ? 1 : 0;
                if (dx != 0 || dy != 0) {
                    focusedAnchor = rouletteGeometry.navigate(focusedAnchor, dx, dy);
                    triggerImmediateNarration(true);
                    return true;
                }
                if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)
                        && focusedAnchor != null && rouletteState.bettingOpen() && pendingTicks == 0) {
                    placeRouletteBet(focusedAnchor);
                    return true;
                }
            }
        }
        if (!theme.roulette() && (key == InputConstants.KEY_PAGEUP || key == InputConstants.KEY_PAGEDOWN)) {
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
        totalBet = "0";
        totalBetExact = "0";
        minWagerBound = BigInteger.ONE;
        maxWagerBound = MoneyFormat.DEFAULT_MAXIMUM_WAGER;
        List<String> statusBits = new ArrayList<>();
        for (TableText line : snapshot.lines()) {
            if (line.key().startsWith("casino.cobbleroyale.phase.")
                    || line.key().equals("casino.cobbleroyale.round.seconds")
                    || line.key().equals("casino.cobbleroyale.result.roulette")
                    || line.key().equals("casino.cobbleroyale.wager.pending")
                    || line.key().equals("casino.cobbleroyale.economy.unavailable")
                    || line.key().equals("casino.cobbleroyale.economy.disabled")
                    || line.key().equals("casino.cobbleroyale.economy.starting")
                    || line.key().equals("casino.cobbleroyale.economy.provider_missing")
                    || line.key().equals("casino.cobbleroyale.economy.storage_failed")) {
                statusBits.add(line.component().getString());
            }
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
                case WAGER_PROPOSED_KEY, WAGER_RESERVED_KEY, WAGER_TOTAL_KEY -> {
                    String raw = line.args().getFirst();
                    BigInteger parsed = parseAmount(raw);
                    totalBet = parsed != null ? MoneyFormat.compact(parsed, locale) : raw;
                    totalBetExact = parsed != null ? MoneyFormat.exact(parsed, locale) : raw;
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
        rouletteStatusLine = String.join(" · ", statusBits);
        if (theme.roulette() || content == null) {
            renderedLines = List.of();
            return;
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
        if (theme.roulette() || content == null) {
            noticeLines = List.of();
            return;
        }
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
        return content == null ? 0 : Math.max(0, (content.info().height() - 8) / LINE_HEIGHT);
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
        boolean rouletteCanBet = theme.roulette() && rouletteState.bettingOpen() && pendingTicks == 0;
        if (wagerMinus != null) {
            wagerMinus.active = theme.roulette() ? rouletteCanBet : pendingTicks == 0;
        }
        if (wagerPlus != null) {
            wagerPlus.active = theme.roulette() ? rouletteCanBet : pendingTicks == 0;
        }
        for (int index = 0; index < chipButtons.size(); index++) {
            chipButtons.get(index).active = rouletteCanBet;
        }
        for (Map.Entry<String, Button> entry : rouletteActionButtons.entrySet()) {
            entry.getValue().active = pendingTicks == 0 && findControl(entry.getKey()) != null;
        }
        if (rouletteSeatButton != null) {
            rouletteSeatButton.active = pendingTicks == 0;
        }
        if (tabBoardButton != null && tabWheelButton != null) {
            tabBoardButton.active = rouletteWheelTab;
            tabWheelButton.active = !rouletteWheelTab;
        }
        for (int index = 0; index < actionButtons.size(); index++) {
            ControlInput input = visibleControls.get(index).input();
            actionButtons.get(index).active = pendingTicks == 0 && switch (input) {
                case NONE -> true;
                case WAGER -> hasWager;
            };
        }
    }

    private boolean isAmericanRoulette() {
        return theme == TableStage.Theme.AMERICAN;
    }

    private void send(TableControl control) {
        String wagerValue = control.input() == ControlInput.NONE ? "" : wager.getValue();
        sendDirectAction(control.action(), wagerValue, "");
    }

    private void sendDirectAction(String actionId, String wagerValue, String option) {
        if (!ClientPlayNetworking.canSend(TableAction.TYPE)) {
            showNotice(new TableText(TEXT_PREFIX + "disconnected"));
            return;
        }
        ClientPlayNetworking.send(new TableAction(snapshot.pos(), snapshot.revision(), actionId, wagerValue, option));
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
        if (theme.roulette() && focusedAnchor != null) {
            narration.add(NarratedElementType.TITLE,
                    RouletteStageRenderer.describeBet(focusedAnchor.bet(), isAmericanRoulette()));
        }
        Component message = activeNotice();
        if (message != null) {
            narration.add(NarratedElementType.HINT, message);
        } else if (!theme.roulette() && renderedLines.size() > visibleLineCount()) {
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
            boolean chipSelected = false;
            if (theme.roulette()) {
                int idx = chipButtons.indexOf(this);
                chipSelected = idx >= 0 && idx == selectedChipIndex;
            }
            boolean focused = (active && isHoveredOrFocused()) || chipSelected;
            int face = !active ? 0xff4a4557 : focused ? TableChrome.mix(body, 0xffffff, 1) : body;
            TableChrome.button(graphics, new TableStage.Area(getX(), getY(), getWidth(), getHeight()), face, focused);
            Font buttonFont = CasinoTableScreen.this.font;
            int textColor = !active ? MUTED_TEXT : (body == RouletteStageRenderer.CHIP_FILLS[0] ? 0xff191a2b : TEXT);
            renderString(graphics, buttonFont, textColor);
        }
    }
}
