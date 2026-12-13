package com.xshonsi.cobbleroyale.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.xshonsi.cobbleroyale.client.render.chips.ChipRenderer;
import com.xshonsi.cobbleroyale.client.render.textures.RoyaleIcons;
import com.xshonsi.cobbleroyale.client.screen.blackjack.BlackjackTableView;
import com.xshonsi.cobbleroyale.client.screen.poker.PokerTableView;
import com.xshonsi.cobbleroyale.client.screen.roulette.RouletteTableView;
import com.xshonsi.cobbleroyale.client.screen.slots.SlotsTableView;
import com.xshonsi.cobbleroyale.client.ui.animation.UiMotion;
import com.xshonsi.cobbleroyale.client.ui.components.ControlVisualState;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleButton;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleChrome;
import com.xshonsi.cobbleroyale.client.ui.layout.BlackjackTableLayout;
import com.xshonsi.cobbleroyale.client.ui.layout.LayoutCache;
import com.xshonsi.cobbleroyale.client.ui.layout.PokerOvalLayout;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.GameTheme;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import com.xshonsi.cobbleroyale.game.roulette.RouletteBoardGeometry;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.net.ControlInput;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableControl;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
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
 * Modular, event-invalidated client screen coordinator for all 5 Casinomon Royale tables:
 * - {@link GameTheme} / {@link RoyalePalette}: Master brand + 5 per-game chromatic identities.
 * - {@link UiMotion}: FPS-independent wall-clock animations and Reduced Motion support.
 * - {@link LayoutCache}: Cached geometry invalidated only on resize or structural changes.
 * - {@link RoyaleButton} / {@link RoyaleChrome} / {@link RoyaleIcons}: Stateful pixel-art UI kit.
 * - {@link SlotsTableView} / {@link BlackjackTableView} / {@link PokerTableView} / {@link RouletteTableView}.
 */
public final class CasinoTableScreen extends Screen {
    private static final String TEXT_PREFIX = "screen.cobbleroyale.";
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

    private final GameTheme theme;
    private final TableUiState uiState = new TableUiState();
    private final TableClientBridge bridge = new TableClientBridge();
    private final UiMotion motion = new UiMotion();

    // Event-invalidated layout caches (zero per-frame recalculation)
    private final LayoutCache<ReferenceScreenLayout> refLayoutCache = new LayoutCache<>();
    private final LayoutCache<RouletteScreenLayout> rouletteLayoutCache = new LayoutCache<>();
    private final LayoutCache<SlotsTableView.CabinetMetrics> slotsMetricsCache = new LayoutCache<>();
    private final LayoutCache<BlackjackTableLayout> blackjackLayoutCache = new LayoutCache<>();
    private final LayoutCache<PokerOvalLayout> pokerLayoutCache = new LayoutCache<>();

    private TableSnapshot snapshot;
    private TableVisualSnapshot.Cards cards;
    private TableVisualSnapshot.RouletteState rouletteState;

    // Roulette controls & cached board geometry
    private RouletteScreenLayout rouletteLayout;
    private RouletteBoardGeometry rouletteGeometry;
    private RouletteBoardGeometry.Anchor focusedAnchor;
    private boolean rouletteWheelTab;
    private int selectedChipIndex;
    private final List<Button> chipButtons = new ArrayList<>();
    private final Map<String, Button> rouletteActionButtons = new HashMap<>();
    private Button tabBoardButton;
    private Button tabWheelButton;

    // Reference screen controls (Slots, Blackjack, Poker)
    private ReferenceScreenLayout refLayout;
    private SlotsTableView.CabinetMetrics slotMetrics;
    private boolean showPaytable;
    private final Map<String, Button> blackjackButtons = new HashMap<>();
    private final Map<String, Button> pokerModeButtons = new HashMap<>();
    private Button pokerAiButton;
    private final List<Button> pokerActionButtons = new ArrayList<>();
    private final List<TableControl> pokerActionControls = new ArrayList<>();

    // Shared header / wager / footer widgets
    private Button seatButton;
    private Button practiceButton;
    private RouletteRules rouletteRules;
    private final CasinoRulesPanel rulesPanel = new CasinoRulesPanel();
    private Button paytableButton;
    private EditBox wager;
    private Button wagerMinus;
    private Button wagerPlus;
    private Button spin;
    private final Map<String, AbstractWidget> widgetsById = new HashMap<>();

    private String savedWager = "10";
    private String savedRaise = "";
    private String cachedCompactWagerInput = "";
    private String lastFormattedWagerRaw = "";
    private TableText notice;
    private int noticeTicks;
    private boolean raiseInput;
    private String displayedTitle = "";
    private int headerStatusRight;

    private UiRect panelArea = UiRect.EMPTY;
    private UiRect balanceMeter = UiRect.EMPTY;
    private UiRect totalBetMeter = UiRect.EMPTY;
    private UiRect payoutMeter = UiRect.EMPTY;

    public CasinoTableScreen(TableVisualSnapshot snapshot) {
        super(Component.translatable("block.cobbleroyale." + snapshot.table().game()));
        this.snapshot = snapshot.table();
        this.cards = snapshot.cards();
        this.rouletteState = snapshot.roulette();
        this.theme = GameTheme.forGame(this.snapshot.game());
        if (theme.isRoulette()) {
            rouletteRules = readRouletteRules();
        }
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
        if (linesChanged && theme.isRoulette()) {
            rouletteRules = readRouletteRules();
        }
        cards = update.cards();
        rouletteState = update.roulette();
        bridge.acknowledge(incoming);
        motion.observeCards(cards.shared().size(), cards.own().size(), cards.hiddenDealerCard());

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
        String selfName = minecraft != null && minecraft.player != null
                ? minecraft.player.getGameProfile().getName() : "";
        uiState.update(snapshot, theme.game, uiLocale(), selfName);
    }

    @Override
    protected void repositionElements() {
        refLayoutCache.invalidate();
        rouletteLayoutCache.invalidate();
        slotsMetricsCache.invalidate();
        blackjackLayoutCache.invalidate();
        pokerLayoutCache.invalidate();
        init();
    }

    @Override
    protected void init() {
        var focusedWidget = getFocused();
        String focusedId = "";
        for (Map.Entry<String, AbstractWidget> entry : widgetsById.entrySet()) {
            if (entry.getValue() == focusedWidget) {
                focusedId = entry.getKey();
                break;
            }
        }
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
        paytableButton = null;
        pokerAiButton = null;
        tabBoardButton = null;
        tabWheelButton = null;
        totalBetMeter = UiRect.EMPTY;
        rouletteLayout = null;
        rouletteGeometry = null;
        refLayout = null;
        slotMetrics = null;

        refreshUiState();

        if (theme.isRoulette()) {
            initRoulette(focusedId, wagerCursor);
            return;
        }
        initReferenceScreen(focusedId, wagerCursor, wasRaiseInput);
    }

    private void initHeaderControls(UiRect header, int btnH, boolean includePaytable) {
        int cursorRight = header.right();
        boolean narrow = header.width() < 300;
        TableControl seatCtrl = findControl("leave");
        if (seatCtrl == null) {
            seatCtrl = findControl("join");
        }
        TableControl practiceCtrl = findControl("practice_toggle");
        int count = 1 + (seatCtrl != null ? 1 : 0) + (practiceCtrl != null ? 1 : 0)
                + (includePaytable ? 1 : 0) + 1;
        int buttonLimit = narrow ? (header.width() - 62 - count * 3) / count : 96;

        int closeW = Math.min(buttonLimit, Math.max(44, font.width(text("close")) + 20));
        Button close = new RoyaleButton(cursorRight - closeW, header.y(), closeW, btnH,
                text("close"), ignored -> onClose(), RoyalePalette.DANGER_BG, RoyaleIcons.CLOSE, motion);
        registerWidget("close", close);
        cursorRight = close.getX() - 3;

        setLabelTooltip(close, text("close"));
        boolean showHeaderSeat = seatCtrl != null && (seatCtrl.action().equals("leave") || theme.isRoulette());
        if (showHeaderSeat) {
            TableControl resolved = seatCtrl;
            Component label = resolved.label().component();
            boolean leaving = resolved.action().equals("leave");
            int seatW = Math.min(buttonLimit, Math.max(52, font.width(label) + 20));
            Button btn = new RoyaleButton(cursorRight - seatW, header.y(), seatW, btnH, label,
                    ignored -> send(resolved),
                    leaving ? RoyalePalette.DANGER_BG : RoyalePalette.ACTION_EMERALD,
                    RoyaleIcons.SEAT, motion)
                    .withStateOverride(() -> bridge.isPending() ? ControlVisualState.WAITING : null);
            setLabelTooltip(btn, label);
            seatButton = registerWidget("action." + resolved.action(), btn);
            cursorRight = seatButton.getX() - 3;
        }

        if (practiceCtrl != null) {
            Component pLabel = text(uiState.practiceMode() ? "practice.on" : "practice.off");
            int pw = Math.min(Math.min(76, buttonLimit), Math.max(46, font.width(pLabel) + 12));
            RoyaleButton btn = new RoyaleButton(cursorRight - pw, header.y(), pw, btnH, pLabel,
                    ignored -> send(practiceCtrl),
                    uiState.practiceMode() ? RoyalePalette.INFO_BG : RoyalePalette.CHARCOAL,
                    null, motion)
                    .withStateOverride(() -> uiState.practiceMode() ? ControlVisualState.SELECTED : null);
            btn.setTooltip(Tooltip.create(text("practice.tooltip")));
            practiceButton = registerWidget("action.practice_toggle", btn);
            cursorRight = practiceButton.getX() - 3;
        }

        if (includePaytable) {
            Component lbl = text(showPaytable ? "slots.back" : "slots.paytable");
            int iw = Math.min(Math.min(76, buttonLimit), Math.max(46, font.width(lbl) + 20));
            RoyaleButton btn = new RoyaleButton(cursorRight - iw, header.y(), iw, btnH, lbl,
                    ignored -> { showPaytable = !showPaytable; init(); },
                    RoyalePalette.CHARCOAL,
                    showPaytable ? RoyaleIcons.BACK : RoyaleIcons.INFO, motion)
                    .withStateOverride(() -> showPaytable ? ControlVisualState.SELECTED : null);
            setLabelTooltip(btn, lbl);
            paytableButton = registerWidget("slots_paytable", btn);
            cursorRight = paytableButton.getX() - 3;
        }

        int rulesWidth = Math.min(buttonLimit, 23);
        Button rules = new RoyaleButton(cursorRight - rulesWidth, header.y(), rulesWidth, btnH,
                Component.literal("?"), ignored -> rulesPanel.toggle(), RoyalePalette.CHARCOAL,
                null, motion);
        rules.setTooltip(Tooltip.create(CasinoRulesPanel.TITLE));
        registerWidget("table_rules", rules);
        cursorRight = rules.getX() - 3;
        headerStatusRight = cursorRight - 2;
        displayedTitle = font.substrByWidth(title, Math.max(24, cursorRight - header.x() - 28)).getString();
    }

    private void initReferenceScreen(String focusedId, int wagerCursor, boolean wasRaiseInput) {
        refLayout = refLayoutCache.get(width, height, theme.game, 0,
                () -> ReferenceScreenLayout.fit(width, height, theme.game));
        panelArea = toRect(refLayout.panel());
        raiseInput = theme.game == GameKind.POKER && findControl("raise") != null;

        UiRect header = toRect(refLayout.header());
        int btnH = Math.min(header.height(), refLayout.buttonHeight());
        initHeaderControls(header, btnH, theme.game == GameKind.SLOTS);

        // Top Bar: Poker mode + AI profile pills & wager input stepper
        UiRect topBar = toRect(refLayout.topBar());
        int barBtnH = Math.min(topBar.height() - 2, refLayout.buttonHeight());
        boolean stackedPoker = theme.game == GameKind.POKER && topBar.height() > barBtnH * 2;
        int barY = stackedPoker ? topBar.y() + 1 : topBar.y() + (topBar.height() - barBtnH) / 2;
        int leftEdge = topBar.x() + 4;

        if (theme.game == GameKind.POKER && findControl("poker_mode_ai") != null) {
            String[] modeIds = {"poker_mode_ai", "poker_mode_1v1", "poker_mode_open"};
            int modeGap = 2;
            TableControl aiCtrl = findControl("poker_ai_cycle");
            int pillCount = aiCtrl != null ? 4 : 3;
            int maxBudget = stackedPoker ? topBar.width() - 8 : Math.min(254, topBar.width() * 52 / 100);
            int pillW = (maxBudget - (pillCount - 1) * modeGap) / pillCount;
            for (String modeId : modeIds) {
                TableControl ctrl = findControl(modeId);
                if (ctrl == null) continue;
                Component lbl = ctrl.label().component();
                String idRef = modeId;
                RoyaleButton btn = new RoyaleButton(leftEdge, barY, pillW, barBtnH, lbl,
                        ignored -> send(ctrl), RoyalePalette.INFO_BG, null, motion)
                        .withStateOverride(() -> isPokerModeSelected(idRef) ? ControlVisualState.SELECTED : null);
                setLabelTooltip(btn, lbl);
                pokerModeButtons.put(modeId, registerWidget("action." + modeId, btn));
                leftEdge += pillW + modeGap;
            }
            if (aiCtrl != null) {
                Component aiLbl = Component.translatable(uiState.pokerAiProfileKey());
                pokerAiButton = new RoyaleButton(leftEdge, barY, pillW, barBtnH, aiLbl,
                        ignored -> send(aiCtrl), RoyalePalette.BRONZE_DARK, null, motion);
                pokerAiButton.setTooltip(Tooltip.create(text("poker.ai_cycle_tip")));
                registerWidget("action.poker_ai_cycle", pokerAiButton);
                leftEdge += pokerAiButton.getWidth() + modeGap;
            }
            leftEdge += 4;
        }

        if (stackedPoker) {
            leftEdge = topBar.x() + 4;
            barY += barBtnH + 1;
        }
        int stepW = refLayout.compact() ? 13 : 19;
        int labelW = refLayout.compact() ? Math.min(33, font.width(wagerLabel()) + 4)
                : font.width(wagerLabel()) + 6;
        int availBarW = topBar.right() - leftEdge - 4;
        int meterReserve = availBarW >= 190 ? 48 : 0;
        int fieldW = Math.max(30, Math.min(106, availBarW - labelW - 2 * stepW - 4 - meterReserve));
        int totalControlW = labelW + stepW + 2 + fieldW + 2 + stepW;
        int startX = theme.game == GameKind.POKER && !pokerModeButtons.isEmpty() && !stackedPoker
                ? leftEdge
                : topBar.x() + Math.max(4, (topBar.width() - totalControlW - meterReserve) / 2);

        int minusX = startX + labelW;
        wagerMinus = new RoyaleButton(minusX, barY, stepW, barBtnH,
                Component.literal("−"), ignored -> stepWager(-1), theme.buttonFill, null, motion);
        wagerMinus.setTooltip(Tooltip.create(WAGER_DECREASE));
        registerWidget("wager_minus", wagerMinus);

        wager = new EditBox(font, minusX + stepW + 2, barY, fieldW, barBtnH, wagerLabel());
        wager.setTextColor(RoyalePalette.TEXT_PRIMARY);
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

        wagerPlus = new RoyaleButton(wager.getRight() + 2, barY, stepW, barBtnH,
                Component.literal("+"), ignored -> stepWager(1), theme.buttonFill, null, motion);
        wagerPlus.setTooltip(Tooltip.create(WAGER_INCREASE));
        registerWidget("wager_plus", wagerPlus);

        // Footer & Game-specific action controls
        UiRect footer = toRect(refLayout.footer());
        int fg = refLayout.gap();

        if (theme.game == GameKind.SLOTS) {
            UiRect stageRect = toRect(refLayout.stage());
            slotMetrics = slotsMetricsCache.get(stageRect.width(), stageRect.height(), GameKind.SLOTS, 0,
                    () -> SlotsTableView.computeMetrics(stageRect));
            int spinW = Math.max(82, Math.min(136, footer.width() / 3));
            int meterW = (footer.width() - spinW - 2 * fg) / 2;
            balanceMeter = new UiRect(footer.x(), footer.y(), meterW, footer.height());
            payoutMeter = new UiRect(balanceMeter.right() + fg + spinW + fg, footer.y(),
                    footer.right() - (balanceMeter.right() + fg + spinW + fg), footer.height());

            boolean joinNeeded = findControl("bet") == null && findControl("join") != null;
            Component spinLabel = joinNeeded ? findControl("join").label().component() : text("spin");
            spin = new RoyaleButton(balanceMeter.right() + fg, footer.y(), spinW, footer.height(),
                    spinLabel, ignored -> {
                        if (findControl("bet") == null && findControl("join") != null) {
                            send(findControl("join"));
                        } else {
                            triggerSlotSpin();
                        }
                    },
                    joinNeeded ? RoyalePalette.POSITIVE_BG : RoyalePalette.ACTION_PRIMARY,
                    joinNeeded ? RoyaleIcons.SEAT : RoyaleIcons.WAGER, motion)
                    .withStateOverride(() -> bridge.isPending() ? ControlVisualState.WAITING : null);
            setLabelTooltip(spin, spinLabel);
            registerWidget("action.bet", spin);
        } else if (theme.game == GameKind.BLACKJACK) {
            int meterW = (footer.width() - fg) / 2;
            balanceMeter = new UiRect(footer.x(), footer.y(), meterW, footer.height());
            payoutMeter = new UiRect(balanceMeter.right() + fg, footer.y(),
                    footer.right() - (balanceMeter.right() + fg), footer.height());

            UiRect col = toRect(refLayout.actionBox());
            // Keep all 4 core Blackjack action slots in stable positions; add Split when legal
            List<String> bjIds = findControl("split") != null
                    ? List.of("play_or_deal", "hit", "stand", "double", "split")
                    : List.of("play_or_deal", "hit", "stand", "double");
            int btnGap = col.height() >= 100 ? 4 : col.height() >= 68 ? 2 : 1;
            int eachH = Math.min(24, (col.height() - (bjIds.size() - 1) * btnGap) / bjIds.size());
            int totalH = bjIds.size() * eachH + (bjIds.size() - 1) * btnGap;
            int y = col.y() + Math.max(0, (col.height() - totalH) / 2);

            for (String id : bjIds) {
                Component lbl = blackjackButtonLabel(id);
                int color = switch (id) {
                    case "play_or_deal" -> findControl("bet") == null && findControl("join") != null
                            ? RoyalePalette.POSITIVE_BG : RoyalePalette.ACTION_PRIMARY;
                    case "hit" -> RoyalePalette.POSITIVE_BG;
                    case "stand" -> RoyalePalette.DANGER_BG;
                    case "double" -> 0xFF9C6120;
                    default -> RoyalePalette.INFO_BG;
                };
                Button btn = new RoyaleButton(col.x(), y, col.width(), eachH, lbl,
                        ignored -> triggerBlackjackAction(id), color, null, motion)
                        .withStateOverride(() -> bridge.isPending() ? ControlVisualState.WAITING : null);
                setLabelTooltip(btn, lbl);
                blackjackButtons.put(id, registerWidget("bj." + id, btn));
                y += eachH + btnGap;
            }
        } else {
            int meterW = (footer.width() - fg) / 2;
            balanceMeter = new UiRect(footer.x(), footer.y(), meterW, footer.height());
            payoutMeter = new UiRect(balanceMeter.right() + fg, footer.y(),
                    footer.right() - (balanceMeter.right() + fg), footer.height());

            UiRect bar = toRect(refLayout.actionBox());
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
                int eachW = (bar.width() - (count - 1) * actGap) / count;
                int actH = Math.min(bar.height(), refLayout.buttonHeight());
                int actY = bar.y() + (bar.height() - actH) / 2;
                for (int i = 0; i < count; i++) {
                    TableControl ctrl = pokerActionControls.get(i);
                    Component lbl = pokerActionLabel(ctrl);
                    int x = bar.x() + i * (eachW + actGap);
                    Button btn = new RoyaleButton(x, actY, eachW, actH, lbl,
                            ignored -> send(ctrl), actionColor(ctrl), null, motion)
                            .withStateOverride(() -> bridge.isPending() ? ControlVisualState.WAITING : null);
                    setLabelTooltip(btn, lbl);
                    pokerActionButtons.add(registerWidget("action." + ctrl.action(), btn));
                }
            }
        }

        refreshActions();
        restoreFocus(focusedId);
    }

    private void initRoulette(String focusedId, int wagerCursor) {
        rouletteLayout = rouletteLayoutCache.get(width, height, theme.game, 0,
                () -> RouletteScreenLayout.fit(width, height));
        rouletteGeometry = rouletteLayout.boardGeometry(theme.isAmericanRoulette());
        if (focusedAnchor != null) {
            focusedAnchor = rouletteGeometry.anchor(focusedAnchor.bet().id());
        }
        panelArea = toRect(rouletteLayout.panel());
        raiseInput = false;

        UiRect header = toRect(rouletteLayout.header());
        int btnH = Math.min(header.height(), rouletteLayout.buttonHeight());
        initHeaderControls(header, btnH, false);

        if (rouletteLayout.tabbed()) {
            UiRect stage = toRect(rouletteLayout.stage());
            boolean micro = rouletteLayout.buttonHeight() == 13;
            int tabH = micro ? 12 : rouletteLayout.panel().height() < 170 ? 14 : 16;
            int tabW = micro ? 38 : Math.min(84, (stage.width() - 12) / 2);
            int tabX = micro ? stage.right() - tabW * 2 - 4 : stage.x() + (stage.width() - tabW * 2 - 4) / 2;
            int tabY = micro ? rouletteLayout.historyBar().y() : stage.y() + 1;
            tabBoardButton = new RoyaleButton(tabX, tabY, tabW, tabH, TAB_BOARD,
                    ignored -> { rouletteWheelTab = false; refreshActions(); }, theme.buttonFill, null, motion)
                    .withStateOverride(() -> !rouletteWheelTab ? ControlVisualState.SELECTED : null);
            tabWheelButton = new RoyaleButton(tabX + tabW + 4, tabY, tabW, tabH, TAB_WHEEL,
                    ignored -> { rouletteWheelTab = true; refreshActions(); }, theme.buttonFill, null, motion)
                    .withStateOverride(() -> rouletteWheelTab ? ControlVisualState.SELECTED : null);
            registerWidget("tab_board", tabBoardButton);
            registerWidget("tab_wheel", tabWheelButton);
        }

        UiRect bar = toRect(rouletteLayout.controlBar());
        int rowH = rouletteLayout.buttonHeight();
        boolean twoRows = rouletteLayout.twoRowControls();
        int chipRowY = bar.y();
        int actionRowY = twoRows ? bar.y() + rowH + 2 : bar.y();
        Locale locale = uiLocale();

        int chipGap = 2;
        int chipCount = MoneyFormat.CHIP_DENOMINATIONS.size();
        int stepW = 15;
        int wagerBoxW = twoRows ? Math.min(66, Math.max(44, bar.width() - chipCount * 22 - 2 * stepW - 22)) : 56;
        int chipsBudget = twoRows
                ? bar.width() - (2 * stepW + wagerBoxW + 8)
                : Math.min(224, (int) (bar.width() * 0.40));
        int chipW = Math.max(12, (chipsBudget - (chipCount - 1) * chipGap) / chipCount);

        int cursorX = bar.x();
        for (int index = 0; index < chipCount; index++) {
            int chipIdx = index;
            BigInteger denom = MoneyFormat.CHIP_DENOMINATIONS.get(index);
            String label = MoneyFormat.compact(denom, locale);
            int fill = ChipRenderer.CHIP_COLORS[index];
            int textCol = index == 0 || index == 6 ? RoyalePalette.OBSIDIAN : RoyalePalette.TEXT_PRIMARY;
            RoyaleButton chipBtn = new RoyaleButton(cursorX, chipRowY, chipW, rowH,
                    Component.literal(label), ignored -> selectChip(chipIdx), fill, textCol, null, motion)
                    .withStateOverride(() -> selectedChipIndex == chipIdx ? ControlVisualState.SELECTED : null);
            chipBtn.setTooltip(Tooltip.create(Component.literal(
                    MoneyFormat.exact(denom, locale) + " " + CURRENCY_LABEL.getString() + " [" + (index + 1) + "]")));
            chipButtons.add(registerWidget("chip_" + index, chipBtn));
            cursorX += chipW + chipGap;
        }

        cursorX += 2;
        wagerMinus = new RoyaleButton(cursorX, chipRowY, stepW, rowH,
                Component.literal("−"), ignored -> stepWager(-1), theme.buttonFill, null, motion);
        wagerMinus.setTooltip(Tooltip.create(WAGER_DECREASE));
        registerWidget("wager_minus", wagerMinus);
        cursorX += stepW + 1;

        int actualWagerW = twoRows ? bar.right() - stepW - 1 - cursorX : wagerBoxW;
        wager = new EditBox(font, cursorX, chipRowY, actualWagerW, rowH, wagerLabel());
        wager.setTextColor(RoyalePalette.TEXT_PRIMARY);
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

        wagerPlus = new RoyaleButton(cursorX, chipRowY, stepW, rowH,
                Component.literal("+"), ignored -> stepWager(1), theme.buttonFill, null, motion);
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
            int color = actionId.equals("roulette_clear") ? RoyalePalette.DANGER_BG
                    : actionId.equals("roulette_double") ? RoyalePalette.ACTION_PRIMARY : theme.buttonFill;
            Button btn = new RoyaleButton(bx, actionRowY, actionW, rowH, label,
                    ignored -> sendDirectAction(actionId, "", ""), color, null, motion)
                    .withStateOverride(() -> bridge.isPending() ? ControlVisualState.WAITING : null);
            setLabelTooltip(btn, label);
            rouletteActionButtons.put(actionId, registerWidget("action." + actionId, btn));
        }

        UiRect footer = toRect(rouletteLayout.footer());
        int fg = rouletteLayout.gap();
        int meterW = (footer.width() - 2 * fg) / 3;
        balanceMeter = new UiRect(footer.x(), footer.y(), meterW, footer.height());
        totalBetMeter = new UiRect(balanceMeter.right() + fg, footer.y(), meterW, footer.height());
        payoutMeter = new UiRect(totalBetMeter.right() + fg, footer.y(),
                footer.right() - (totalBetMeter.right() + fg), footer.height());

        syncChipSelectionFromWager();
        refreshActions();
        restoreFocus(focusedId);
    }

    private boolean isPokerModeSelected(String modeId) {
        return (modeId.equals("poker_mode_ai") && uiState.pokerModeKey().endsWith(".vs_ai"))
                || (modeId.equals("poker_mode_1v1") && uiState.pokerModeKey().endsWith(".heads_up_1v1"))
                || (modeId.equals("poker_mode_open") && uiState.pokerModeKey().endsWith(".open_table"));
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
        showPaytable = false;
        motion.triggerLeverPull();
        send(bet);
    }

    private void triggerBlackjackAction(String id) {
        String actual = id.equals("play_or_deal")
                ? (findControl("deal_now") != null ? "deal_now" : findControl("bet") != null ? "bet" : "join")
                : id;
        TableControl ctrl = findControl(actual);
        if (ctrl != null) {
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
        selectedChipIndex = Math.clamp(index, 0, MoneyFormat.CHIP_DENOMINATIONS.size() - 1);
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
            case "leave", "fold" -> RoyalePalette.DANGER_BG;
            case "bet", "deal_now", "all_in" -> RoyalePalette.ACTION_PRIMARY;
            case "join", "hit", "call", "check" -> RoyalePalette.POSITIVE_BG;
            case "raise" -> RoyalePalette.INFO_BG;
            default -> theme.buttonFill;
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
        motion.beginFrame(System.nanoTime());
        motion.updateModal(showPaytable);

        graphics.fill(0, 0, width, height, RoyalePalette.SCRIM);
        RoyaleChrome.drawOrnateFrame(graphics, panelArea, theme.outerCase, theme.frameTrim, true);

        var entity = minecraft.level == null ? null : minecraft.level.getBlockEntity(snapshot.pos());
        CasinoBlockEntity table = entity instanceof CasinoBlockEntity casino && casino.kind() == theme.game ? casino : null;
        boolean animate = !motion.isReducedMotion() && minecraft.options.screenEffectScale().get() > 0;
        TableStage.Motion stageMotion = TableStage.Motion.at(table, partialTick, animate);

        if (theme.isRoulette()) {
            renderRouletteBackground(graphics, stageMotion, mouseX, mouseY);
            return;
        }
        renderReferenceBackground(graphics, stageMotion, table, mouseX, mouseY);
    }

    private void drawTableHeader(GuiGraphics graphics, UiRect header, String status, boolean error, boolean connected) {
        if (header.width() >= 300) {
            RoyaleChrome.drawHeader(graphics, font, theme, header, displayedTitle, status, error,
                    bridge.isPending(), connected, headerStatusRight, motion);
            return;
        }
        int iconSize = Math.min(12, header.height());
        RoyaleChrome.drawTerminalIcon(graphics, theme.ordinal(), header.x(), header.y(), iconSize);
        int x = header.x() + iconSize + 2;
        int room = headerStatusRight - x;
        int titleHeight = header.height() * 3 / 5;
        String compactTitle = text("compact." + theme.game.id()).getString();
        RoyaleChrome.drawReadout(graphics, font, compactTitle,
                new UiRect(x, header.y(), room, titleHeight), RoyalePalette.TEXT_PRIMARY, 1.0F);
        int accent = error || !connected ? RoyalePalette.DANGER
                : bridge.isPending() ? RoyalePalette.WARNING : theme.accentGold;
        RoyaleChrome.drawReadout(graphics, font, status,
                new UiRect(x, header.y() + titleHeight, room, header.height() - titleHeight), accent, 1.0F);
    }

    private void renderReferenceBackground(GuiGraphics graphics, TableStage.Motion stageMotion,
                                           CasinoBlockEntity table, int mouseX, int mouseY) {
        Component activeNotice = activeNotice();
        String statusText = activeNotice != null ? activeNotice.getString() : uiState.headerStatusLine();
        boolean connected = minecraft.getConnection() != null;
        drawTableHeader(graphics, toRect(refLayout.header()),
                statusText, activeNotice != null || uiState.headerIsError(), connected);

        UiRect topBar = toRect(refLayout.topBar());
        RoyaleChrome.drawOrnateFrame(graphics, topBar, theme.barSurface, theme.secondaryTrim, false);
        if (wagerMinus != null && wager != null) {
            Component lbl = wagerLabel();
            int labelWidth = refLayout.compact() ? Math.min(33, font.width(lbl) + 4) : font.width(lbl) + 6;
            RoyaleChrome.drawReadout(graphics, font, lbl.getString(),
                    new UiRect(wagerMinus.getX() - labelWidth, wager.getY(), labelWidth - 2, wager.getHeight()),
                    RoyalePalette.TEXT_MUTED, 1.0F);
            if (wagerPlus != null) {
                String compactInput = cachedCompactWagerInput();
                int rx = wagerPlus.getRight() + 5;
                int avail = topBar.right() - rx - 4;
                if (!compactInput.isEmpty() && avail >= 22) {
                    RoyaleIcons.CHIP.draw(graphics, rx, wager.getY() + (wager.getHeight() - 10) / 2, 10);
                    RoyaleChrome.drawFit(graphics, font, compactInput, rx + 12,
                            wager.getY() + (wager.getHeight() - font.lineHeight) / 2,
                            avail - 12, RoyalePalette.BRIGHT_GOLD, false);
                }
            }
        }

        UiRect stageRect = toRect(refLayout.stage());
        switch (theme.game) {
            case SLOTS -> {
                boolean canPull = spin != null && spin.active && !showPaytable;
                boolean hoverLever = canPull && slotMetrics != null && slotMetrics.leverHitbox().contains(mouseX, mouseY);
                SlotsTableView.render(graphics, font, theme, stageRect, slotMetrics,
                        stageMotion.phase(), stageMotion.result(), stageMotion.progress(),
                        table == null || stageMotion.phase() != 2 ? null : table.visualState(),
                        hoverLever, canPull, showPaytable, uiState, motion);
            }
            case BLACKJACK -> {
                int splitCount = Math.max(1, uiState.blackjackOwnHands().size());
                UiRect actionRect = toRect(refLayout.actionBox());
                BlackjackTableLayout bjLayout = blackjackLayoutCache.get(
                        stageRect.width(), stageRect.height(), GameKind.BLACKJACK, splitCount,
                        () -> BlackjackTableLayout.fit(stageRect, actionRect, splitCount));
                BlackjackTableView.render(graphics, font, theme, stageRect, bjLayout, cards, uiState, motion);
            }
            case POKER -> {
                int oppCount = Math.max(1, (int) uiState.pokerSeats().stream().filter(s -> !s.localPlayer()).count());
                PokerOvalLayout pokerLayout = pokerLayoutCache.get(
                        stageRect.width(), stageRect.height(), GameKind.POKER, oppCount,
                        () -> PokerOvalLayout.fit(stageRect, oppCount));
                PokerTableView.render(graphics, font, theme, stageRect, pokerLayout, cards, uiState, motion);
            }
            default -> { }
        }

        String shownBalance = uiState.practiceMode() ? text("practice.virtual").getString() : uiState.balance();
        RoyaleChrome.drawCurrencyMeter(graphics, font, theme, balanceMeter,
                RoyaleIcons.BALANCE, BALANCE_LABEL, shownBalance, RoyalePalette.POSITIVE);
        RoyaleChrome.drawCurrencyMeter(graphics, font, theme, payoutMeter,
                RoyaleIcons.PAYOUT, PAYOUT_LABEL, uiState.lastPayout(), RoyalePalette.BRIGHT_GOLD);
    }

    private void renderRouletteBackground(GuiGraphics graphics, TableStage.Motion stageMotion, int mouseX, int mouseY) {
        Component activeNotice = activeNotice();
        String statusText = activeNotice != null ? activeNotice.getString() : uiState.headerStatusLine();
        boolean connected = minecraft.getConnection() != null;
        drawTableHeader(graphics, toRect(rouletteLayout.header()),
                statusText, activeNotice != null || uiState.headerIsError(), connected);

        UiRect history = toRect(rouletteLayout.historyBar());
        if (rouletteLayout.tabbed() && rouletteLayout.buttonHeight() == 13) {
            history = new UiRect(history.x(), history.y(), tabBoardButton.getX() - history.x() - 3, history.height());
        }
        RouletteBoardGeometry.Anchor hovered = (!rouletteLayout.tabbed() || !rouletteWheelTab)
                && stageMotion.phase() != 1 ? rouletteGeometry.hitTest(mouseX, mouseY) : null;
        if (rouletteLayout.buttonHeight() == 13 && hovered != null) {
            RoyaleChrome.drawWell(graphics, history, theme.secondaryTrim);
            String description = RouletteTableView.describeBet(hovered.bet(), rouletteRules).getString();
            BigInteger placed = ownAmountOnZone(hovered.bet().id());
            if (placed.signum() > 0) {
                description += " · " + Component.translatable("screen.cobbleroyale.roulette.zone_stake",
                        MoneyFormat.exact(placed, uiLocale())).getString();
            }
            RoyaleChrome.drawReadout(graphics, font, description, history.inset(2),
                    RoyalePalette.TEXT_PRIMARY, 1.0F);
        } else {
            RouletteTableView.drawHistory(graphics, font, history, rouletteState.history(), theme);
        }
        RouletteBoardGeometry.Anchor activeAnchor = hovered != null ? hovered : focusedAnchor;
        RouletteTableView.renderStage(graphics, font, theme, rouletteLayout, rouletteGeometry,
                stageMotion.phase(), stageMotion.result(), stageMotion.progress(),
                rouletteState, activeAnchor, rouletteWheelTab, rouletteState.bettingOpen());

        String shownBalance = uiState.practiceMode() ? text("practice.virtual").getString() : uiState.balance();
        RoyaleChrome.drawCurrencyMeter(graphics, font, theme, balanceMeter,
                RoyaleIcons.BALANCE, BALANCE_LABEL, shownBalance, RoyalePalette.POSITIVE);
        RoyaleChrome.drawCurrencyMeter(graphics, font, theme, totalBetMeter,
                RoyaleIcons.WAGER, TOTAL_BET_LABEL, uiState.totalBet(), RoyalePalette.INFO_ACCENT);
        RoyaleChrome.drawCurrencyMeter(graphics, font, theme, payoutMeter,
                RoyaleIcons.PAYOUT, PAYOUT_LABEL, uiState.lastPayout(), RoyalePalette.BRIGHT_GOLD);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (rulesPanel.isOpen()) {
            rulesPanel.render(graphics, font, width, height, getTitle(), theme.game.id(), snapshot.lines());
            return;
        }
        if (balanceMeter.contains(mouseX, mouseY) && !uiState.balanceExact().isEmpty()) {
            graphics.renderTooltip(font, Component.literal(uiState.balanceExact() + " " + CURRENCY_LABEL.getString()), mouseX, mouseY);
        } else if (totalBetMeter.contains(mouseX, mouseY) && !uiState.totalBetExact().isEmpty()) {
            graphics.renderTooltip(font, Component.literal(uiState.totalBetExact() + " " + CURRENCY_LABEL.getString()), mouseX, mouseY);
        } else if (payoutMeter.contains(mouseX, mouseY) && !uiState.lastPayoutExact().isEmpty()) {
            graphics.renderTooltip(font, Component.literal(uiState.lastPayoutExact() + " " + CURRENCY_LABEL.getString()), mouseX, mouseY);
        } else if (theme.isRoulette() && rouletteGeometry != null && rouletteLayout.buttonHeight() > 13
                && (!rouletteLayout.tabbed() || !rouletteWheelTab)) {
            var entity = minecraft.level == null ? null : minecraft.level.getBlockEntity(snapshot.pos());
            CasinoBlockEntity table = entity instanceof CasinoBlockEntity casino && casino.kind() == theme.game ? casino : null;
            boolean spinning = table != null && table.visualPhase() == 1;
            if (!spinning) {
                RouletteBoardGeometry.Anchor hovered = rouletteGeometry.hitTest(mouseX, mouseY);
                if (hovered != null) {
                    List<Component> tip = new ArrayList<>(2);
                    tip.add(RouletteTableView.describeBet(hovered.bet(), rouletteRules));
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

    private RouletteRules readRouletteRules() {
        boolean american = theme.isAmericanRoulette();
        List<String> straight = List.of();
        List<String> outside = List.of();
        for (TableText line : snapshot.lines()) {
            if (line.key().equals(CasinoRulesPanel.PREFIX + "roulette_straight")) {
                straight = line.args();
            } else if (line.key().equals(CasinoRulesPanel.PREFIX + "roulette_outside")) {
                outside = line.args();
            }
        }
        if (!straight.isEmpty() && outside.size() >= 2) {
            try {
                return new RouletteRules(american, Integer.parseInt(straight.getFirst()),
                        Integer.parseInt(outside.get(1)), Integer.parseInt(outside.getFirst()));
            } catch (IllegalArgumentException malformed) {
                // Older or malformed previews fall back to the wheel's standard terms.
            }
        }
        return american ? RouletteRules.american() : RouletteRules.european();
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
        if (rulesPanel.click(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && spin != null && spin.active && slotMetrics != null
                && !showPaytable && slotMetrics.leverHitbox().contains(mouseX, mouseY)) {
            spin.playDownSound(minecraft.getSoundManager());
            spin.onPress();
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && theme.isRoulette() && rouletteGeometry != null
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
    public boolean charTyped(char letter, int modifiers) {
        return rulesPanel.isOpen() || super.charTyped(letter, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        return rulesPanel.isOpen() || super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (rulesPanel.key(key)) {
            return true;
        }
        if (key == InputConstants.KEY_F1) {
            rulesPanel.toggle();
            return true;
        }
        boolean typingWager = wager != null && wager.isFocused();
        if (!typingWager) {
            if (key == InputConstants.KEY_M) {
                boolean next = !motion.isReducedMotion();
                motion.setReducedMotion(next);
                showNotice(new TableText(TEXT_PREFIX + (next ? "reduced_motion.on" : "reduced_motion.off")));
                return true;
            }
            if (theme.isRoulette()) {
                if (key >= InputConstants.KEY_1 && key <= InputConstants.KEY_7) {
                    selectChip(key - InputConstants.KEY_1);
                    return true;
                }
                if (key == InputConstants.KEY_DELETE && findControl("roulette_undo") != null && !bridge.isPending()) {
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
                if (key == InputConstants.KEY_P && paytableButton != null) {
                    paytableButton.onPress();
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

    private String cachedCompactWagerInput() {
        if (wager == null) return "";
        String raw = wager.getValue();
        if (!raw.equals(lastFormattedWagerRaw)) {
            lastFormattedWagerRaw = raw;
            BigInteger parsed = TableUiState.parseAmount(raw);
            cachedCompactWagerInput = parsed == null || parsed.signum() <= 0
                    ? "" : MoneyFormat.compact(parsed, uiLocale());
        }
        return cachedCompactWagerInput;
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

        boolean wagerEditable = theme.isRoulette()
                ? rouletteState.bettingOpen() && !pending
                : !pending && (findControl("bet") != null || findControl("raise") != null);
        if (wagerMinus != null) wagerMinus.active = wagerEditable;
        if (wagerPlus != null) wagerPlus.active = wagerEditable;
        if (wager != null && !theme.isRoulette()) wager.setEditable(wagerEditable);
        if (seatButton != null) seatButton.active = !pending;
        if (practiceButton != null) practiceButton.active = !pending;

        boolean rouletteCanBet = theme.isRoulette() && rouletteState.bettingOpen() && !pending;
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
        if (theme.isRoulette() && focusedAnchor != null) {
            narration.add(NarratedElementType.TITLE,
                    RouletteTableView.describeBet(focusedAnchor.bet(), rouletteRules));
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

    private static UiRect toRect(TableStage.Area area) {
        return new UiRect(area.x(), area.y(), area.width(), area.height());
    }

    private static Component text(String key) {
        return Component.translatable(TEXT_PREFIX + key);
    }
}
