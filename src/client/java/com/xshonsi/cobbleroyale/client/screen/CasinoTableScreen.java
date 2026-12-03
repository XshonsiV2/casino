package com.xshonsi.cobbleroyale.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.xshonsi.cobbleroyale.ai.RouletteSimulator;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.roulette.RouletteBoardGeometry;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.net.ControlInput;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableControl;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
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

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Slim screen coordinator built on the Cobble Royale Design System:
 * - {@link TableUiState}: parsed server state and readouts
 * - {@link TableClientBridge}: packet dispatch and acknowledgment timeouts
 * - {@link CasinoUiComponents}: reusable headers, meters, badges, coins, and modals
 * - {@link RouletteStageRenderer} / {@link ReferenceStageRenderer}: per-game stages
 */
public final class CasinoTableScreen extends Screen {
    private static final String TEXT_PREFIX = "screen.cobbleroyale.";
    private static final int TEXT = TableStage.TEXT;
    private static final int GOLD = TableStage.GOLD;
    private static final int MUTED_TEXT = TableStage.MUTED_TEXT;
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

    private static final int AMBER_BUTTON = 0xffd17c22;
    private static final int BLUE_BUTTON = 0xff2d66a8;
    private static final int RED_BUTTON = 0xff943c4d;
    private static final int GREEN_BUTTON = 0xff2b7d55;
    private static final int TEAL_BUTTON = 0xff276e75;

    private final TableStage.Theme theme;
    private final TableUiState uiState = new TableUiState();
    private final TableClientBridge bridge = new TableClientBridge();

    private TableSnapshot snapshot;
    private TableVisualSnapshot.Cards cards;
    private TableVisualSnapshot.RouletteState rouletteState;

    // Roulette layout & widgets
    private RouletteScreenLayout rouletteLayout;
    private RouletteBoardGeometry rouletteGeometry;
    private RouletteBoardGeometry.Anchor focusedAnchor;
    private boolean rouletteWheelTab;
    private int selectedChipIndex;
    private final List<Button> chipButtons = new ArrayList<>();
    private final Map<String, Button> rouletteActionButtons = new HashMap<>();
    private Button tabBoardButton;
    private Button tabWheelButton;
    private boolean showRouletteStats;
    private RouletteSimulator.Report rouletteSimReport;

    // Reference layout & widgets (Slots, Blackjack, Poker)
    private ReferenceScreenLayout refLayout;
    private ReferenceStageRenderer.SlotCabinetMetrics slotMetrics;
    private boolean showInfoModal;
    private boolean reducedMotion;
    private final Map<String, Button> blackjackButtons = new HashMap<>();
    private final Map<String, Button> pokerModeButtons = new HashMap<>();
    private Button pokerAiButton;
    private final List<Button> pokerActionButtons = new ArrayList<>();
    private final List<TableControl> pokerActionControls = new ArrayList<>();

    // Shared header / wager / footer widgets
    private Button seatButton;
    private Button practiceButton;
    private Button infoButton;
    private EditBox wager;
    private Button wagerMinus;
    private Button wagerPlus;
    private Button spin;
    private final Map<String, AbstractWidget> widgetsById = new HashMap<>();

    private String savedWager = "10";
    private String savedRaise = "";
    private TableText notice;
    private int noticeTicks;
    private boolean raiseInput;
    private String displayedTitle = "";
    private int headerStatusRight;

    private TableStage.Area balanceMeter;
    private TableStage.Area totalBetMeter;
    private TableStage.Area payoutMeter;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;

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
        bridge.clearPending();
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
        bridge.acknowledge(incoming);
        if (controlsChanged) {
            init();
        } else {
            if (linesChanged || rouletteChanged) {
                refreshUiState();
            }
            refreshActions();
        }
    }

    private void refreshUiState() {
        String selfName = minecraft != null && minecraft.player != null ? minecraft.player.getGameProfile().getName() : "";
        uiState.update(snapshot, theme.game, uiLocale(), selfName);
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
        chipButtons.clear();
        rouletteActionButtons.clear();
        blackjackButtons.clear();
        pokerModeButtons.clear();
        pokerActionButtons.clear();
        pokerActionControls.clear();
        widgetsById.clear();

        wager = null;
        wagerMinus = null;
        wagerPlus = null;
        spin = null;
        seatButton = null;
        practiceButton = null;
        infoButton = null;
        pokerAiButton = null;
        tabBoardButton = null;
        tabWheelButton = null;
        totalBetMeter = null;
        rouletteLayout = null;
        rouletteGeometry = null;
        refLayout = null;
        slotMetrics = null;

        refreshUiState();

        if (theme.roulette()) {
            initRoulette(focusedId, wagerCursor);
            return;
        }
        initReferenceScreen(focusedId, wagerCursor, wasRaiseInput);
    }

    private void initHeaderControls(TableStage.Area header, int btnH, Component infoLabel, Runnable onInfo) {
        int cursorRight = header.right();

        int closeW = Math.max(40, font.width(text("close")) + 10);
        Button close = new TableButton(cursorRight - closeW, header.y(), closeW, btnH,
                text("close"), ignored -> onClose(), RED_BUTTON);
        registerWidget("close", close);
        cursorRight = close.getX() - 4;

        TableControl seatCtrl = findControl("leave");
        if (seatCtrl == null) {
            seatCtrl = findControl("join");
        }
        if (seatCtrl != null) {
            TableControl resolved = seatCtrl;
            Component label = resolved.label().component();
            int seatW = Math.min(90, Math.max(48, font.width(label) + 10));
            int color = resolved.action().equals("leave") ? RED_BUTTON : GREEN_BUTTON;
            seatButton = new TableButton(cursorRight - seatW, header.y(), seatW, btnH,
                    label, ignored -> send(resolved), color);
            setLabelTooltip(seatButton, label);
            registerWidget("action." + resolved.action(), seatButton);
            cursorRight = seatButton.getX() - 4;
        }

        TableControl practiceCtrl = findControl("practice_toggle");
        if (practiceCtrl != null) {
            Component pLabel = text(uiState.practiceMode() ? "practice.on" : "practice.off");
            int pw = Math.min(74, Math.max(46, font.width(pLabel) + 10));
            practiceButton = new TableButton(cursorRight - pw, header.y(), pw, btnH,
                    pLabel, ignored -> send(practiceCtrl), uiState.practiceMode() ? TEAL_BUTTON : 0xff524a66);
            practiceButton.setTooltip(Tooltip.create(text("practice.tooltip")));
            registerWidget("action.practice_toggle", practiceButton);
            cursorRight = practiceButton.getX() - 4;
        }

        if (infoLabel != null && onInfo != null) {
            int iw = Math.min(68, Math.max(40, font.width(infoLabel) + 10));
            infoButton = new TableButton(cursorRight - iw, header.y(), iw, btnH,
                    infoLabel, ignored -> onInfo.run(), BLUE_BUTTON);
            setLabelTooltip(infoButton, infoLabel);
            registerWidget("info_modal", infoButton);
            cursorRight = infoButton.getX() - 4;
        }

        headerStatusRight = cursorRight - 2;
        displayedTitle = font.substrByWidth(title, Math.max(24, cursorRight - header.x() - 26)).getString();
    }

    private void initReferenceScreen(String focusedId, int wagerCursor, boolean wasRaiseInput) {
        refLayout = ReferenceScreenLayout.fit(width, height, theme.game);
        TableStage.Area panel = refLayout.panel();
        left = panel.x();
        top = panel.y();
        panelWidth = panel.width();
        panelHeight = panel.height();
        raiseInput = theme.game == GameKind.POKER && findControl("raise") != null;

        TableStage.Area header = refLayout.header();
        int btnH = Math.min(header.height(), refLayout.buttonHeight());
        Component infoLbl = switch (theme.game) {
            case SLOTS -> text(showInfoModal ? "slots.back" : "slots.paytable");
            case BLACKJACK -> text(showInfoModal ? "slots.back" : "blackjack.guide");
            default -> null;
        };
        initHeaderControls(header, btnH, infoLbl, infoLbl == null ? null : () -> {
            showInfoModal = !showInfoModal;
            init();
        });

        // Top Bar: Poker mode & AI profile selectors + wager ladder
        TableStage.Area topBar = refLayout.topBar();
        int barBtnH = Math.min(topBar.height() - 2, refLayout.buttonHeight());
        int barY = topBar.y() + (topBar.height() - barBtnH) / 2;
        int leftEdge = topBar.x() + 4;

        if (theme.game == GameKind.POKER && findControl("poker_mode_ai") != null) {
            String[] modeIds = {"poker_mode_ai", "poker_mode_1v1", "poker_mode_open"};
            int modeGap = 2;
            TableControl aiCtrl = findControl("poker_ai_cycle");
            int pillCount = aiCtrl != null ? 4 : 3;
            int maxBudget = Math.min(250, topBar.width() * 52 / 100);
            int pillW = Math.max(30, (maxBudget - (pillCount - 1) * modeGap) / pillCount);
            for (String modeId : modeIds) {
                TableControl ctrl = findControl(modeId);
                if (ctrl == null) continue;
                Component lbl = ctrl.label().component();
                Button btn = new TableButton(leftEdge, barY, pillW, barBtnH, lbl,
                        ignored -> send(ctrl), BLUE_BUTTON);
                setLabelTooltip(btn, lbl);
                pokerModeButtons.put(modeId, registerWidget("action." + modeId, btn));
                leftEdge += pillW + modeGap;
            }
            if (aiCtrl != null) {
                Component aiLbl = Component.translatable(uiState.pokerAiProfileKey());
                pokerAiButton = new TableButton(leftEdge, barY, Math.max(pillW, 44), barBtnH, aiLbl,
                        ignored -> send(aiCtrl), TEAL_BUTTON);
                pokerAiButton.setTooltip(Tooltip.create(text("poker.ai_cycle_tip")));
                registerWidget("action.poker_ai_cycle", pokerAiButton);
                leftEdge += pokerAiButton.getWidth() + modeGap;
            }
            leftEdge += 4;
        }

        int stepW = refLayout.compact() ? 15 : 18;
        int labelW = font.width(wagerLabel()) + 6;
        int availBarW = topBar.right() - leftEdge - 4;
        int fieldW = Math.max(44, Math.min(106, availBarW - labelW - 2 * stepW - 60));
        int totalControlW = labelW + stepW + 2 + fieldW + 2 + stepW;
        int startX = theme.game == GameKind.POKER && !pokerModeButtons.isEmpty()
                ? Math.max(leftEdge, topBar.right() - totalControlW - 4)
                : topBar.x() + Math.max(4, (topBar.width() - totalControlW - 56) / 2);

        int minusX = startX + labelW;
        wagerMinus = new TableButton(minusX, barY, stepW, barBtnH,
                Component.literal("−"), ignored -> stepWager(-1), theme.button);
        wagerMinus.setTooltip(Tooltip.create(WAGER_DECREASE));
        registerWidget("wager_minus", wagerMinus);

        wager = new EditBox(font, minusX + stepW + 2, barY, fieldW, barBtnH, wagerLabel());
        wager.setTextColor(TEXT);
        wager.setMaxLength(TableAction.MAX_AMOUNT_LENGTH);
        wager.setFilter(TableUiState::digitsOnly);
        wager.setValue(raiseInput ? savedRaise : savedWager);
        if (wasRaiseInput == raiseInput && wagerCursor >= 0) {
            wager.moveCursorTo(wagerCursor, false);
        }
        wager.setResponder(value -> {
            if (raiseInput) savedRaise = value;
            else savedWager = value;
            refreshActions();
        });
        registerWidget("wager", wager);

        wagerPlus = new TableButton(wager.getRight() + 2, barY, stepW, barBtnH,
                Component.literal("+"), ignored -> stepWager(1), theme.button);
        wagerPlus.setTooltip(Tooltip.create(WAGER_INCREASE));
        registerWidget("wager_plus", wagerPlus);

        // Footer & Game-specific controls
        TableStage.Area footer = refLayout.footer();
        int fg = refLayout.gap();

        if (theme.game == GameKind.SLOTS) {
            slotMetrics = ReferenceStageRenderer.computeSlotMetrics(refLayout.stage());
            int spinW = Math.max(76, Math.min(130, footer.width() / 3));
            int meterW = (footer.width() - spinW - 2 * fg) / 2;
            balanceMeter = new TableStage.Area(footer.x(), footer.y(), meterW, footer.height());
            payoutMeter = new TableStage.Area(balanceMeter.right() + fg + spinW + fg, footer.y(),
                    footer.right() - (balanceMeter.right() + fg + spinW + fg), footer.height());

            boolean joinNeeded = findControl("bet") == null && findControl("join") != null;
            Component spinLabel = joinNeeded ? findControl("join").label().component() : text("spin");
            spin = new TableButton(balanceMeter.right() + fg, footer.y(), spinW, footer.height(),
                    spinLabel, ignored -> {
                        if (findControl("bet") == null && findControl("join") != null) {
                            send(findControl("join"));
                        } else {
                            triggerSlotSpin();
                        }
                    }, joinNeeded ? GREEN_BUTTON : AMBER_BUTTON);
            setLabelTooltip(spin, spinLabel);
            registerWidget("action.bet", spin);
        } else if (theme.game == GameKind.BLACKJACK) {
            int meterW = (footer.width() - fg) / 2;
            balanceMeter = new TableStage.Area(footer.x(), footer.y(), meterW, footer.height());
            payoutMeter = new TableStage.Area(balanceMeter.right() + fg, footer.y(),
                    footer.right() - (balanceMeter.right() + fg), footer.height());

            TableStage.Area col = refLayout.actionBox();
            boolean showSplit = findControl("split") != null;
            List<String> bjIds = showSplit
                    ? List.of("play_or_deal", "hit", "stand", "double", "split")
                    : List.of("play_or_deal", "hit", "stand", "double");
            int btnGap = col.height() >= 100 ? 4 : 2;
            int eachH = Math.max(13, Math.min(24, (col.height() - (bjIds.size() - 1) * btnGap) / bjIds.size()));
            int totalH = bjIds.size() * eachH + (bjIds.size() - 1) * btnGap;
            int y = col.y() + Math.max(0, (col.height() - totalH) / 2);

            for (String id : bjIds) {
                Component lbl = blackjackButtonLabel(id);
                int color = switch (id) {
                    case "play_or_deal" -> findControl("bet") == null && findControl("join") != null ? GREEN_BUTTON : AMBER_BUTTON;
                    case "hit" -> GREEN_BUTTON;
                    case "stand" -> RED_BUTTON;
                    case "double" -> 0xffb36c28;
                    default -> BLUE_BUTTON;
                };
                Button btn = new TableButton(col.x(), y, col.width(), eachH, lbl,
                        ignored -> triggerBlackjackAction(id), color);
                setLabelTooltip(btn, lbl);
                blackjackButtons.put(id, registerWidget("bj." + id, btn));
                y += eachH + btnGap;
            }
        } else {
            int meterW = (footer.width() - fg) / 2;
            balanceMeter = new TableStage.Area(footer.x(), footer.y(), meterW, footer.height());
            payoutMeter = new TableStage.Area(balanceMeter.right() + fg, footer.y(),
                    footer.right() - (balanceMeter.right() + fg), footer.height());

            TableStage.Area bar = refLayout.actionBox();
            for (TableControl ctrl : snapshot.controls()) {
                String a = ctrl.action();
                if (a.equals("leave") || a.equals("join") || a.equals("practice_toggle")
                        || a.startsWith("poker_mode_") || a.equals("poker_ai_cycle")) {
                    continue;
                }
                pokerActionControls.add(ctrl);
            }
            if (pokerActionControls.isEmpty() && findControl("join") != null) {
                pokerActionControls.add(findControl("join"));
            }
            if (!pokerActionControls.isEmpty()) {
                int actGap = 4;
                int count = pokerActionControls.size();
                int eachW = Math.max(40, (bar.width() - (count - 1) * actGap) / count);
                int actH = Math.min(bar.height(), refLayout.buttonHeight());
                int actY = bar.y() + (bar.height() - actH) / 2;
                for (int i = 0; i < count; i++) {
                    TableControl ctrl = pokerActionControls.get(i);
                    Component lbl = pokerActionLabel(ctrl);
                    int x = bar.x() + i * (eachW + actGap);
                    Button btn = new TableButton(x, actY, eachW, actH, lbl,
                            ignored -> send(ctrl), actionColor(ctrl));
                    setLabelTooltip(btn, lbl);
                    pokerActionButtons.add(registerWidget("action." + ctrl.action(), btn));
                }
            }
        }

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
        raiseInput = false;

        TableStage.Area header = rouletteLayout.header();
        int btnH = Math.min(header.height(), rouletteLayout.buttonHeight());
        Component statsLbl = text(showRouletteStats ? "slots.back" : "roulette.stats_btn");
        initHeaderControls(header, btnH, statsLbl, () -> {
            showRouletteStats = !showRouletteStats;
            if (showRouletteStats) {
                rouletteSimReport = RouletteSimulator.simulate(isAmericanRoulette(), 1_000, RngService.secure());
            }
            init();
        });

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
        wager.setFilter(TableUiState::digitsOnly);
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

        String[] rouletteActions = {"roulette_undo", "roulette_clear", "roulette_repeat", "roulette_double"};
        int actionStartX = twoRows ? bar.x() : wagerPlus.getRight() + 4;
        int actionAvailW = bar.right() - actionStartX;
        int actionGap = 2;
        int actionW = Math.max(24, (actionAvailW - (rouletteActions.length - 1) * actionGap) / rouletteActions.length);
        for (int index = 0; index < rouletteActions.length; index++) {
            String actionId = rouletteActions[index];
            int bx = actionStartX + index * (actionW + actionGap);
            Component label = Component.translatable("casino.cobbleroyale.action." + actionId);
            int color = actionId.equals("roulette_clear") ? RED_BUTTON
                    : actionId.equals("roulette_double") ? AMBER_BUTTON : theme.button;
            Button btn = new TableButton(bx, actionRowY, actionW, rowH, label,
                    ignored -> sendDirectAction(actionId, "", ""), color);
            setLabelTooltip(btn, label);
            rouletteActionButtons.put(actionId, registerWidget("action." + actionId, btn));
        }

        TableStage.Area footer = rouletteLayout.footer();
        int fg = rouletteLayout.gap();
        int meterW = (footer.width() - 2 * fg) / 3;
        balanceMeter = new TableStage.Area(footer.x(), footer.y(), meterW, footer.height());
        totalBetMeter = new TableStage.Area(balanceMeter.right() + fg, footer.y(), meterW, footer.height());
        payoutMeter = new TableStage.Area(totalBetMeter.right() + fg, footer.y(),
                footer.right() - (totalBetMeter.right() + fg), footer.height());

        syncChipSelectionFromWager();
        refreshActions();
        restoreFocus(focusedId);
    }

    private Component blackjackButtonLabel(String id) {
        if (id.equals("play_or_deal")) {
            if (findControl("deal_now") != null) return Component.translatable("casino.cobbleroyale.action.deal_now");
            if (findControl("bet") == null && findControl("join") != null) return findControl("join").label().component();
            return text("blackjack.play");
        }
        return Component.translatable("casino.cobbleroyale.action." + id);
    }

    private Component pokerActionLabel(TableControl ctrl) {
        if (ctrl.action().equals("bet") && uiState.pokerModeKey().endsWith(".vs_ai")) {
            return text("poker.play_ai");
        }
        if (ctrl.action().equals("bet") && uiState.pokerModeKey().endsWith(".heads_up_1v1")) {
            return text("poker.play_1v1");
        }
        return ctrl.label().component();
    }

    private void triggerSlotSpin() {
        TableControl bet = findControl("bet");
        if (bet == null) return;
        showInfoModal = false;
        send(bet);
    }

    private void triggerBlackjackAction(String id) {
        String actual = id.equals("play_or_deal")
                ? (findControl("deal_now") != null ? "deal_now" : findControl("bet") != null ? "bet" : "join")
                : id;
        TableControl ctrl = findControl(actual);
        if (ctrl != null) {
            showInfoModal = false;
            send(ctrl);
        }
    }

    private TableControl findControl(String actionId) {
        for (TableControl control : snapshot.controls()) {
            if (control.action().equals(actionId)) return control;
        }
        return null;
    }

    private void selectChip(int index) {
        selectedChipIndex = Math.max(0, Math.min(MoneyFormat.CHIP_DENOMINATIONS.size() - 1, index));
        BigInteger amount = MoneyFormat.CHIP_DENOMINATIONS.get(selectedChipIndex);
        if (wager != null) wager.setValue(amount.toString());
        else savedWager = amount.toString();
        refreshActions();
    }

    private void syncChipSelectionFromWager() {
        BigInteger parsed = TableUiState.parseAmount(savedWager);
        if (parsed == null) return;
        int idx = MoneyFormat.CHIP_DENOMINATIONS.indexOf(parsed);
        if (idx >= 0) selectedChipIndex = idx;
    }

    private int actionColor(TableControl control) {
        return switch (control.action()) {
            case "leave", "fold" -> RED_BUTTON;
            case "bet", "deal_now", "all_in" -> AMBER_BUTTON;
            case "join", "hit", "call", "check" -> GREEN_BUTTON;
            case "raise" -> BLUE_BUTTON;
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
        if (target != null && target.active) setInitialFocus(target);
    }

    @Override
    public void tick() {
        if (bridge.tick()) {
            showNotice(new TableText(TEXT_PREFIX + "no_response"));
        }
        if (noticeTicks > 0 && --noticeTicks == 0) {
            notice = null;
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x88101324);
        TableChrome.panel(graphics, new TableStage.Area(left, top, panelWidth, panelHeight), theme.caseColor, theme.rim);

        var entity = minecraft.level == null ? null : minecraft.level.getBlockEntity(snapshot.pos());
        CasinoBlockEntity table = entity instanceof CasinoBlockEntity casino && casino.kind() == theme.game ? casino : null;
        boolean animate = !reducedMotion && minecraft.options.screenEffectScale().get() > 0;
        TableStage.Motion motion = TableStage.Motion.at(table, partialTick, animate);

        if (theme.roulette()) {
            renderRouletteBackground(graphics, motion, mouseX, mouseY);
            return;
        }
        renderReferenceBackground(graphics, motion, mouseX, mouseY);
    }

    private void renderReferenceBackground(GuiGraphics graphics, TableStage.Motion motion, int mouseX, int mouseY) {
        Component activeNotice = activeNotice();
        String statusText = activeNotice != null ? activeNotice.getString() : uiState.headerStatusLine();
        CasinoUiComponents.drawHeader(graphics, font, theme, refLayout.header(),
                displayedTitle, statusText, activeNotice != null, headerStatusRight);

        TableStage.Area topBar = refLayout.topBar();
        TableChrome.panel(graphics, topBar, TableChrome.mix(theme.caseColor, theme.rim, 3), theme.rim);
        if (wagerMinus != null && wager != null) {
            Component lbl = wagerLabel();
            int lx = wagerMinus.getX() - font.width(lbl) - 4;
            int ly = wager.getY() + (wager.getHeight() - font.lineHeight) / 2;
            if (lx >= topBar.x() + 2) {
                graphics.drawString(font, lbl, lx, ly, TEXT, true);
            }
            if (wagerPlus != null) {
                int rx = wagerPlus.getRight() + 6;
                CasinoUiComponents.drawCoinBadge(graphics, font, rx, wager.getY() + wager.getHeight() / 2,
                        topBar.right() - rx - 4, formatCompactWagerInput());
            }
        }

        switch (theme.game) {
            case SLOTS -> {
                boolean hoverLever = spin != null && spin.active && slotMetrics != null
                        && !showInfoModal && slotMetrics.lever().contains(mouseX, mouseY);
                ReferenceStageRenderer.drawSlotsStage(graphics, font, theme, refLayout.stage(), slotMetrics,
                        motion, hoverLever, showInfoModal, uiState.wagerRangeLabel(), uiState.slotsBanner());
            }
            case BLACKJACK -> ReferenceStageRenderer.drawBlackjackStage(graphics, font, theme, refLayout, cards,
                    uiState.dealerScore(), uiState.ownScore(), uiState.totalBet(), uiState.seatsSummary(),
                    uiState.blackjackBanner(), uiState.blackjackBannerWin(),
                    uiState.blackjackHandType(), uiState.educationalNote(), showInfoModal);
            case POKER -> ReferenceStageRenderer.drawPokerStage(graphics, font, theme, refLayout, cards,
                    uiState.pokerOpponentSummary(), uiState.pokerAiLastMove(), uiState.pokerPotInfo(),
                    uiState.pokerOwnSummary(), uiState.pokerPlaying(), uiState.pokerDealerName(),
                    uiState.educationalNote(), uiState.pokerModeKey().endsWith(".vs_ai"));
            default -> { }
        }

        String shownBalance = uiState.practiceMode() ? text("practice.virtual").getString() : uiState.balance();
        CasinoUiComponents.drawMeter(graphics, font, theme, balanceMeter, BALANCE_LABEL, shownBalance, 0xffa2f0ac);
        CasinoUiComponents.drawMeter(graphics, font, theme, payoutMeter, PAYOUT_LABEL, uiState.lastPayout(), GOLD);
    }

    private void renderRouletteBackground(GuiGraphics graphics, TableStage.Motion motion, int mouseX, int mouseY) {
        Component activeNotice = activeNotice();
        String statusText = activeNotice != null ? activeNotice.getString() : uiState.headerStatusLine();
        CasinoUiComponents.drawHeader(graphics, font, theme, rouletteLayout.header(),
                displayedTitle, statusText, activeNotice != null, headerStatusRight);

        RouletteStageRenderer.drawHistory(graphics, font, rouletteLayout.historyBar(), rouletteState.history(), theme);

        RouletteBoardGeometry.Anchor hovered = !showRouletteStats && (!rouletteLayout.tabbed() || !rouletteWheelTab)
                && motion.phase() != 1 ? rouletteGeometry.hitTest(mouseX, mouseY) : null;
        RouletteBoardGeometry.Anchor activeAnchor = hovered != null ? hovered : focusedAnchor;
        RouletteStageRenderer.drawStage(graphics, font, theme, rouletteLayout, rouletteGeometry, motion,
                rouletteState, activeAnchor, rouletteWheelTab, rouletteState.bettingOpen());
        if (showRouletteStats) {
            RouletteStageRenderer.drawStatsOverlay(graphics, font, rouletteLayout.stage(), rouletteSimReport);
        }

        String shownBalance = uiState.practiceMode() ? text("practice.virtual").getString() : uiState.balance();
        CasinoUiComponents.drawMeter(graphics, font, theme, balanceMeter, BALANCE_LABEL, shownBalance, 0xffa2f0ac);
        if (totalBetMeter != null) {
            CasinoUiComponents.drawMeter(graphics, font, theme, totalBetMeter, TOTAL_BET_LABEL, uiState.totalBet(), 0xff8ad8ff);
        }
        CasinoUiComponents.drawMeter(graphics, font, theme, payoutMeter, PAYOUT_LABEL, uiState.lastPayout(), GOLD);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (balanceMeter != null && balanceMeter.contains(mouseX, mouseY) && !uiState.balanceExact().isEmpty()) {
            graphics.renderTooltip(font, Component.literal(uiState.balanceExact() + " " + CURRENCY_LABEL.getString()), mouseX, mouseY);
        } else if (totalBetMeter != null && totalBetMeter.contains(mouseX, mouseY) && !uiState.totalBetExact().isEmpty()) {
            graphics.renderTooltip(font, Component.literal(uiState.totalBetExact() + " " + CURRENCY_LABEL.getString()), mouseX, mouseY);
        } else if (payoutMeter != null && payoutMeter.contains(mouseX, mouseY) && !uiState.lastPayoutExact().isEmpty()) {
            graphics.renderTooltip(font, Component.literal(uiState.lastPayoutExact() + " " + CURRENCY_LABEL.getString()), mouseX, mouseY);
        } else if (theme.roulette() && !showRouletteStats && rouletteGeometry != null && (!rouletteLayout.tabbed() || !rouletteWheelTab)) {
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
                        tip.add(Component.translatable("screen.cobbleroyale.roulette.zone_stake",
                                MoneyFormat.exact(ownOnZone, uiLocale())));
                    }
                    graphics.renderComponentTooltip(font, tip, mouseX, mouseY);
                }
            }
        }
    }

    private BigInteger ownAmountOnZone(String betId) {
        BigInteger sum = BigInteger.ZERO;
        for (TableVisualSnapshot.RouletteChip chip : rouletteState.chips()) {
            if (chip.mine() && chip.betId().equals(betId)) sum = sum.add(chip.amount());
        }
        return sum;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && spin != null && spin.active && slotMetrics != null
                && !showInfoModal && slotMetrics.lever().contains(mouseX, mouseY)) {
            spin.playDownSound(minecraft.getSoundManager());
            spin.onPress();
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && theme.roulette() && !showRouletteStats && rouletteGeometry != null
                && (!rouletteLayout.tabbed() || !rouletteWheelTab)
                && rouletteState.bettingOpen() && !bridge.isPending()) {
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
        boolean typingWager = wager != null && wager.isFocused();
        if (!typingWager) {
            if (key == InputConstants.KEY_M) {
                reducedMotion = !reducedMotion;
                showNotice(new TableText(TEXT_PREFIX + (reducedMotion ? "reduced_motion.on" : "reduced_motion.off")));
                return true;
            }
            if (theme.roulette()) {
                if (key >= InputConstants.KEY_1 && key <= InputConstants.KEY_7) {
                    selectChip(key - InputConstants.KEY_1);
                    return true;
                }
                if (key == InputConstants.KEY_DELETE && findControl("roulette_undo") != null && !bridge.isPending()) {
                    sendDirectAction("roulette_undo", "", "");
                    return true;
                }
                if (rouletteGeometry != null && !showRouletteStats && (!rouletteLayout.tabbed() || !rouletteWheelTab)) {
                    int dx = key == InputConstants.KEY_LEFT ? -1 : key == InputConstants.KEY_RIGHT ? 1 : 0;
                    int dy = key == InputConstants.KEY_UP ? -1 : key == InputConstants.KEY_DOWN ? 1 : 0;
                    if (dx != 0 || dy != 0) {
                        focusedAnchor = rouletteGeometry.navigate(focusedAnchor, dx, dy);
                        triggerImmediateNarration(true);
                        return true;
                    }
                    if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)
                            && focusedAnchor != null && rouletteState.bettingOpen() && !bridge.isPending()) {
                        placeRouletteBet(focusedAnchor);
                        return true;
                    }
                }
            } else if (theme.game == GameKind.SLOTS) {
                if ((key == InputConstants.KEY_SPACE || key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)
                        && spin != null && spin.active) {
                    spin.onPress();
                    return true;
                }
                if (key == InputConstants.KEY_P && infoButton != null) {
                    infoButton.onPress();
                    return true;
                }
            } else if (theme.game == GameKind.BLACKJACK) {
                if (key == InputConstants.KEY_H && isBlackjackActive("hit")) { triggerBlackjackAction("hit"); return true; }
                if (key == InputConstants.KEY_S && isBlackjackActive("stand")) { triggerBlackjackAction("stand"); return true; }
                if (key == InputConstants.KEY_D && isBlackjackActive("double")) { triggerBlackjackAction("double"); return true; }
                if (key == InputConstants.KEY_P && isBlackjackActive("split")) { triggerBlackjackAction("split"); return true; }
                if ((key == InputConstants.KEY_SPACE || key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)
                        && isBlackjackActive("play_or_deal")) {
                    triggerBlackjackAction("play_or_deal");
                    return true;
                }
            } else if (theme.game == GameKind.POKER) {
                if (key == InputConstants.KEY_F && trySendPokerKey("fold")) return true;
                if (key == InputConstants.KEY_C && (trySendPokerKey("check") || trySendPokerKey("call"))) return true;
                if (key == InputConstants.KEY_R && trySendPokerKey("raise")) return true;
                if (key == InputConstants.KEY_A && trySendPokerKey("all_in")) return true;
            }
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    private boolean isBlackjackActive(String key) {
        Button btn = blackjackButtons.get(key);
        return btn != null && btn.active;
    }

    private boolean trySendPokerKey(String actionId) {
        TableControl ctrl = findControl(actionId);
        if (ctrl == null || bridge.isPending()) return false;
        if (ctrl.input() == ControlInput.WAGER && (wager == null || !TableAction.isPositiveAmount(wager.getValue()))) {
            return false;
        }
        send(ctrl);
        return true;
    }

    private Locale uiLocale() {
        String langCode = minecraft == null ? "en_us" : minecraft.getLanguageManager().getSelected();
        return MoneyFormat.localeForMinecraftCode(langCode);
    }

    private String formatCompactWagerInput() {
        if (wager == null) return "";
        BigInteger parsed = TableUiState.parseAmount(wager.getValue());
        return parsed == null || parsed.signum() <= 0 ? "" : MoneyFormat.compact(parsed, uiLocale());
    }

    private void stepWager(int direction) {
        if (wager == null) return;
        BigInteger current = TableUiState.parseAmount(wager.getValue());
        BigInteger min = uiState.minWagerBound();
        BigInteger max = uiState.maxWagerBound().compareTo(min) >= 0 ? uiState.maxWagerBound() : min;
        BigInteger next = direction > 0 ? MoneyFormat.stepUp(current, min, max) : MoneyFormat.stepDown(current, min, max);
        wager.setValue(next.toString());
    }

    private Component activeNotice() {
        if (notice != null) return notice.component();
        return bridge.isPending() ? WAITING_LABEL : null;
    }

    private void refreshActions() {
        boolean pending = bridge.isPending();
        boolean hasWager = wager != null && TableAction.isPositiveAmount(wager.getValue());
        if (wager != null) {
            BigInteger parsed = TableUiState.parseAmount(wager.getValue());
            Component guide = raiseInput ? RAISE_GUIDE : WAGER_GUIDE;
            if (parsed != null && parsed.signum() > 0) {
                wager.setTooltip(Tooltip.create(Component.literal(
                        MoneyFormat.exact(parsed, uiLocale()) + " " + CURRENCY_LABEL.getString())));
            } else {
                wager.setTooltip(Tooltip.create(guide));
            }
        }

        boolean wagerEditable = theme.roulette()
                ? rouletteState.bettingOpen() && !pending
                : !pending && (findControl("bet") != null || findControl("raise") != null);
        if (wagerMinus != null) wagerMinus.active = wagerEditable;
        if (wagerPlus != null) wagerPlus.active = wagerEditable;
        if (wager != null && !theme.roulette()) wager.setEditable(wagerEditable);
        if (seatButton != null) seatButton.active = !pending;
        if (practiceButton != null) practiceButton.active = !pending;

        boolean rouletteCanBet = theme.roulette() && rouletteState.bettingOpen() && !pending;
        for (Button chip : chipButtons) chip.active = rouletteCanBet;
        for (Map.Entry<String, Button> entry : rouletteActionButtons.entrySet()) {
            entry.getValue().active = !pending && findControl(entry.getKey()) != null;
        }
        if (tabBoardButton != null && tabWheelButton != null) {
            tabBoardButton.active = rouletteWheelTab;
            tabWheelButton.active = !rouletteWheelTab;
        }

        if (spin != null) {
            spin.active = !pending && ((findControl("bet") != null && hasWager)
                    || (findControl("bet") == null && findControl("join") != null));
        }

        for (Map.Entry<String, Button> entry : blackjackButtons.entrySet()) {
            String key = entry.getKey();
            Button btn = entry.getValue();
            if (key.equals("play_or_deal")) {
                TableControl dealNow = findControl("deal_now");
                TableControl bet = findControl("bet");
                TableControl join = findControl("join");
                btn.active = !pending && (dealNow != null || (bet != null && hasWager)
                        || (bet == null && join != null));
            } else {
                btn.active = !pending && findControl(key) != null;
            }
        }

        for (Map.Entry<String, Button> entry : pokerModeButtons.entrySet()) {
            entry.getValue().active = !pending && findControl(entry.getKey()) != null;
        }
        if (pokerAiButton != null) pokerAiButton.active = !pending && findControl("poker_ai_cycle") != null;
        for (int i = 0; i < pokerActionButtons.size(); i++) {
            TableControl ctrl = pokerActionControls.get(i);
            pokerActionButtons.get(i).active = !pending && switch (ctrl.input()) {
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
        if (!bridge.send(snapshot.pos(), snapshot.revision(), actionId, wagerValue, option)) {
            showNotice(new TableText(TEXT_PREFIX + "disconnected"));
            return;
        }
        notice = null;
        noticeTicks = 0;
        refreshActions();
        triggerImmediateNarration(true);
    }

    @Override
    public void removed() {
        bridge.sendClose(snapshot.pos(), snapshot.revision());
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
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private Component wagerLabel() {
        return raiseInput ? RAISE_LABEL : WAGER_LABEL;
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
            boolean selected = false;
            if (theme.roulette()) {
                int idx = chipButtons.indexOf(this);
                selected = idx >= 0 && idx == selectedChipIndex;
            } else if (theme.game == GameKind.POKER) {
                for (Map.Entry<String, Button> entry : pokerModeButtons.entrySet()) {
                    if (entry.getValue() == this) {
                        selected = (entry.getKey().equals("poker_mode_ai") && uiState.pokerModeKey().endsWith(".vs_ai"))
                                || (entry.getKey().equals("poker_mode_1v1") && uiState.pokerModeKey().endsWith(".heads_up_1v1"))
                                || (entry.getKey().equals("poker_mode_open") && uiState.pokerModeKey().endsWith(".open_table"));
                        break;
                    }
                }
            }
            boolean focused = (active && isHoveredOrFocused()) || selected;
            int face = !active ? 0xff444052 : focused ? TableChrome.mix(body, 0xffffff, 1) : body;
            TableChrome.button(graphics, new TableStage.Area(getX(), getY(), getWidth(), getHeight()), face, focused);
            Font buttonFont = CasinoTableScreen.this.font;
            int textColor = !active ? MUTED_TEXT : (body == RouletteStageRenderer.CHIP_FILLS[0] ? 0xff191a2b : TEXT);
            renderString(graphics, buttonFont, textColor);
        }
    }
}
