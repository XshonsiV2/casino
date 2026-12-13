package com.xshonsi.cobbleroyale.client.screen.grand;

import com.mojang.blaze3d.platform.InputConstants;
import com.xshonsi.cobbleroyale.client.screen.CasinoRulesPanel;
import com.xshonsi.cobbleroyale.mc.net.TableText;

import com.xshonsi.cobbleroyale.client.ui.components.ControlVisualState;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleButton;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleChrome;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.*;

public final class GrandTableScreen extends Screen {
    private static final String TEXT = "screen.cobbleroyale.grand.";
    private static final ResourceLocation ICONS =
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "textures/gui/grand_v3/instruments.png");
    private static final ResourceLocation BAIZE =
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "textures/gui/grand_v3/baize.png");
    private static final int ICON_SIZE = 16;
    private static final int BOARD_SIZE = 64;
    private static final int ATLAS_COLUMNS = 8;

    private final GrandLayout.Game game;
    private final Runnable onCloseCallback;
    private final List<GrandTile> tileButtons = new ArrayList<>();
    private final List<RoyaleButton> actions = new ArrayList<>();
    private final CasinoRulesPanel rulesPanel = new CasinoRulesPanel();
    private List<TableText> rulesSnapshot = List.of();
    private GrandPresentation presentation = GrandPresentation.awaiting();
    private GrandLayout layout;
    private boolean pendingInput;
    private int actionPage;
    private Action confirmation;
    private RoyaleButton previous;
    private RoyaleButton next;
    private EditBox wagerAmount;
    private RoyaleButton applyWager;
    private WagerOffer wagerOffer;
    private UiRect modeBadgeRect = UiRect.EMPTY;

    record WagerOffer(BigInteger offered, BigInteger minimum, BigInteger maximum, BigInteger step,
                      Consumer<BigInteger> submit) {
        boolean accepts(BigInteger value) {
            return value != null && value.compareTo(minimum) >= 0 && value.compareTo(maximum) <= 0
                    && value.mod(step).signum() == 0;
        }
    }

    public GrandTableScreen(GrandLayout.Game game) {
        this(game, null);
    }

    public GrandTableScreen(GrandLayout.Game game, Runnable onCloseCallback) {
        super(Component.translatable(TEXT + game.id()));
        this.game = game;
        this.onCloseCallback = onCloseCallback;
    }

    public GrandLayout.Game game() {
        return game;
    }

    @Override
    public void onClose() {
        if (confirmation != null) {
            confirmation = null;
            refreshWidgets();
            return;
        }
        if (onCloseCallback != null) {
            onCloseCallback.run();
        }
        super.onClose();
    }

    public void present(GrandPresentation state) {
        if (state.tiles().size() > game.tiles()) {
            throw new IllegalArgumentException("Too many tiles for " + game.id());
        }
        presentation = state;
        pendingInput = false;
        confirmation = null;
        actionPage = Math.min(actionPage, lastPage());
        refreshWidgets();
    }

    void presentRules(List<TableText> lines) {
        rulesSnapshot = lines;
    }

    void presentWager(WagerOffer offer) {
        boolean amountChanged = wagerOffer == null || offer != null && !offer.offered().equals(wagerOffer.offered());
        wagerOffer = offer;
        if (amountChanged && wagerOffer != null && wagerAmount != null) {
            wagerAmount.setValue(wagerOffer.offered().toString());
        }
    }

    /** Updates live telemetry (e.g. Crash flight curve & multiplier) without cancelling confirmation or input lock. */
    public void presentTelemetry(GrandPresentation state) {
        if (state.tiles().size() > game.tiles()) {
            throw new IllegalArgumentException("Too many tiles for " + game.id());
        }
        presentation = state;
        refreshWidgets();
    }

    @Override
    protected void init() {
        layout = GrandLayout.calculate(width, height, game);
        tileButtons.clear();
        for (int i = 0; i < layout.tiles().size(); i++) {
            tileButtons.add(addRenderableWidget(new GrandTile(layout.tiles().get(i), i)));
        }
        actions.clear();
        for (int i = 0; i < layout.controls().size(); i++) {
            int index = i;
            UiRect rect = layout.controls().get(i);
            RoyaleButton button = new RoyaleButton(rect.x(), rect.y(), rect.width(), rect.height(),
                    Component.empty(), ignored -> pressControl(index), game.tint(), null, null);
            button.withStateOverride(() -> (pendingInput || presentation.waiting()) ? ControlVisualState.WAITING : null);
            actions.add(addRenderableWidget(button));
        }
        previous = pageButton(layout.previous(), "‹", "previous_actions", -1);
        next = pageButton(layout.next(), "›", "next_actions", 1);
        initWagerWidgets();
        UiRect header = layout.header();
        Button rules = addRenderableWidget(new RoyaleButton(header.right() - 16, header.y(), 16, header.height(),
                Component.literal("?"), ignored -> rulesPanel.toggle(), game.tint(), null, null));
        rules.setTooltip(Tooltip.create(CasinoRulesPanel.TITLE));
        refreshWidgets();
    }

    private void initWagerWidgets() {
        UiRect row = layout.wagerBar();
        int buttonWidth = Math.min(110, row.width() / 2);
        int fieldWidth = Math.min(176, row.width() - buttonWidth - 4);
        int fieldX = row.centerX() - (fieldWidth + buttonWidth + 4) / 2;
        String value = wagerAmount == null ? (wagerOffer == null ? "" : wagerOffer.offered().toString())
                : wagerAmount.getValue();
        Component label = Component.translatable(TEXT + "wager_amount");
        wagerAmount = addRenderableWidget(new EditBox(font, fieldX, row.y(), fieldWidth, row.height(), label));
        wagerAmount.setMaxLength(TableAction.MAX_AMOUNT_LENGTH);
        wagerAmount.setFilter(input -> input.chars().allMatch(c -> c >= '0' && c <= '9'));
        wagerAmount.setValue(value);
        Component apply = Component.translatable(TEXT + "wager_apply");
        applyWager = addRenderableWidget(new RoyaleButton(fieldX + fieldWidth + 4, row.y(), buttonWidth,
                row.height(), apply, ignored -> applyWagerAmount(),
                RoyalePalette.ANTIQUE_GOLD, RoyalePalette.TEXT_DARK, null, null));
        wagerAmount.setResponder(ignored -> refreshWagerWidgets());
    }

    private void applyWagerAmount() {
        BigInteger amount = enteredWager();
        if (applyWager.active && wagerOffer.accepts(amount)) {
            wagerOffer.submit().accept(amount);
        }
    }

    private BigInteger enteredWager() {
        String raw = wagerAmount.getValue();
        return TableAction.isPositiveAmount(raw) ? new BigInteger(raw) : null;
    }

    private void refreshWagerWidgets() {
        if (wagerAmount == null || applyWager == null) {
            return;
        }
        boolean visible = wagerOffer != null && confirmation == null
                && presentation.connection() == Connection.CONNECTED;
        wagerAmount.visible = applyWager.visible = visible;
        if (!visible && getFocused() == wagerAmount) {
            setFocused(null);
        }
        boolean editable = visible && !pendingInput && presentation.acceptsInput();
        wagerAmount.setEditable(editable);
        BigInteger amount = enteredWager();
        applyWager.active = editable && wagerOffer.accepts(amount) && !wagerOffer.offered().equals(amount);
        if (visible) {
            Component hint = Component.translatable(TEXT + "wager_range", wagerOffer.minimum(), wagerOffer.maximum());
            if (!wagerOffer.step().equals(BigInteger.ONE)) {
                hint = hint.copy().append(Component.literal(" ")).append(
                        Component.translatable("casino.cobbleroyale.v3.economy.wager_step", wagerOffer.step()));
            }
            Tooltip tooltip = Tooltip.create(hint);
            wagerAmount.setTooltip(tooltip);
            applyWager.setTooltip(tooltip);
        }
    }

    private RoyaleButton pageButton(UiRect area, String glyph, String label, int delta) {
        RoyaleButton button = new RoyaleButton(area.x(), area.y(), area.width(), area.height(),
                Component.literal(glyph), ignored -> {
                    actionPage = Math.clamp(actionPage + delta, 0, lastPage());
                    refreshWidgets();
                }, RoyalePalette.SURFACE_WELL, null, null);
        button.setTooltip(Tooltip.create(Component.translatable(TEXT + label)));
        return addRenderableWidget(button);
    }

    private int lastPage() {
        return presentation.lastControlPage();
    }

    private void refreshWidgets() {
        for (int i = 0; i < tileButtons.size(); i++) {
            GrandTile button = tileButtons.get(i);
            Tile tile = tileAt(i);
            button.visible = tile != null && tile.state() != TileState.EMPTY;
            button.active = confirmation == null && tile != null && enabled(tile.action());
            if (tile != null) {
                Component description = tile.action() == null ? tile.label() : tile.action().title();
                if (tile.label().getString().isEmpty() && tile.action() == null && game == GrandLayout.Game.MINES) {
                    description = Component.translatable(TEXT + switch (tile.state()) {
                        case REVEALED -> "safe";
                        case ERROR -> "mine";
                        default -> "covered";
                    });
                }
                button.setMessage(description);
                button.setTooltip(description.getString().isEmpty() ? null : Tooltip.create(description));
            } else {
                button.setMessage(Component.empty());
                button.setTooltip(null);
            }
        }
        for (int i = 0; i < actions.size(); i++) {
            RoyaleButton button = actions.get(i);
            Action action = actionAt(i);
            Component label = confirmation == null ? (action == null ? Component.empty() : action.title())
                    : switch (i) {
                        case 0 -> Component.translatable(TEXT + "confirm");
                        case 1 -> Component.translatable(TEXT + "go_back");
                        default -> Component.empty();
                    };
            button.visible = !label.getString().isEmpty();
            button.active = confirmation == null ? enabled(action) : i < 2;
            button.setMessage(label);
            applyActionStyle(button, action == null ? ActionTone.NEUTRAL : action.tone(), i, confirmation != null);
            button.setTooltip(button.visible ? Tooltip.create(label) : null);
        }
        if (previous != null) {
            previous.visible = next.visible = confirmation == null && lastPage() > 0;
            previous.active = previous.visible && actionPage > 0;
            next.active = next.visible && actionPage < lastPage();
        }
        refreshWagerWidgets();
    }

    private void applyActionStyle(RoyaleButton button, ActionTone tone, int index, boolean confirming) {
        if (confirming) {
            button.setStyle(index == 0 ? RoyalePalette.ANTIQUE_GOLD : RoyalePalette.ACTION_CRIMSON,
                    index == 0 ? RoyalePalette.TEXT_DARK : RoyalePalette.IVORY);
            return;
        }
        switch (tone) {
            case PRIMARY -> button.setStyle(RoyalePalette.ANTIQUE_GOLD, RoyalePalette.TEXT_DARK);
            case POSITIVE -> button.setStyle(RoyalePalette.ACTION_EMERALD, RoyalePalette.IVORY);
            case CAUTION -> button.setStyle(RoyalePalette.BRONZE_BRIGHT, RoyalePalette.TEXT_DARK);
            case DANGER -> button.setStyle(RoyalePalette.ACTION_CRIMSON, RoyalePalette.IVORY);
            case SECONDARY -> button.setStyle(RoyalePalette.ACTION_PURPLE, RoyalePalette.IVORY);
            case NEUTRAL -> button.setStyle(
                    RoyalePalette.mix(game.tint(), index == 0 ? RoyalePalette.ACTION_PURPLE : RoyalePalette.MIDNIGHT_NAVY, 0.35F),
                    RoyalePalette.IVORY);
        }
    }

    private Tile tileAt(int index) {
        return index < presentation.tiles().size() ? presentation.tiles().get(index) : null;
    }

    private Action actionAt(int index) {
        List<Action> page = presentation.controls(actionPage);
        return index < page.size() ? page.get(index) : null;
    }

    private boolean enabled(Action action) {
        return action != null && action.enabled() && !pendingInput && presentation.acceptsInput();
    }

    private void pressControl(int index) {
        if (confirmation != null) {
            Action action = confirmation;
            confirmation = null;
            if (index == 0) {
                submit(action);
            } else {
                refreshWidgets();
            }
            return;
        }
        Action action = actionAt(index);
        if (enabled(action) && action.confirm()) {
            confirmation = action;
            refreshWidgets();
            setFocused(actions.get(1));
            return;
        }
        submit(action);
    }

    private void submit(Action action) {
        if (enabled(action)) {
            pendingInput = true;
            refreshWidgets();
            try {
                action.submit().run();
            } catch (RuntimeException failure) {
                pendingInput = false;
                refreshWidgets();
                throw failure;
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xBC080A14);
        RoyaleChrome.drawOrnateFrame(graphics, layout.shell(), RoyalePalette.MIDNIGHT_NAVY, RoyalePalette.ANTIQUE_GOLD, true);
        RoyaleChrome.drawOrnateFrame(graphics, layout.stage(), game.tint(), game.accent(), false);
        drawBaize(graphics);
        drawHeader(graphics);
        drawCaptions(graphics);
        drawReadout(graphics);
        drawMeter(graphics);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (rulesPanel.isOpen()) {
            rulesPanel.render(graphics, font, width, height, getTitle(), game.id(), rulesSnapshot);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return rulesPanel.click(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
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
        return super.keyPressed(key, scanCode, modifiers);
    }

    private void drawBaize(GuiGraphics graphics) {
        UiRect board = layout.stage().inset(2);
        int design = game.ordinal();
        graphics.blit(BAIZE, board.x(), board.y(), board.width(), board.height(),
                design % 4 * BOARD_SIZE, design / 4 * BOARD_SIZE, BOARD_SIZE, BOARD_SIZE, 256, 192);
    }

    private void drawHeader(GuiGraphics graphics) {
        UiRect header = layout.header();
        modeBadgeRect = UiRect.EMPTY;
        int titleMaxWidth = header.width() - 20;
        String badge = presentation.headerBadge().getString();
        if (!badge.isEmpty() && header.width() >= 100) {
            int maxBadgeW = header.width() * 3 / 5;
            int badgeW = Math.min(font.width(badge) + 18, maxBadgeW);
            if (badgeW >= 36) {
                int bx = header.right() - 20 - badgeW;
                int by = header.y() + 1;
                int borderColor = switch (presentation.economyTone()) {
                    case ERROR -> RoyalePalette.DANGER;
                    case WARNING, PENDING -> RoyalePalette.WARNING;
                    case CONFIRMED -> RoyalePalette.POSITIVE;
                    case PRACTICE -> RoyalePalette.INFO_ACCENT;
                    case NORMAL -> RoyalePalette.ANTIQUE_GOLD;
                };
                int textColor = switch (presentation.economyTone()) {
                    case ERROR -> RoyalePalette.DANGER;
                    case WARNING -> RoyalePalette.WARNING;
                    case PENDING -> RoyalePalette.BRIGHT_GOLD;
                    case CONFIRMED -> RoyalePalette.POSITIVE;
                    case PRACTICE -> RoyalePalette.INFO_ACCENT;
                    case NORMAL -> RoyalePalette.BRIGHT_GOLD;
                };
                graphics.fill(bx, by, bx + badgeW, by + 11, borderColor);
                graphics.fill(bx + 1, by + 1, bx + badgeW - 1, by + 10, RoyalePalette.OBSIDIAN);
                com.xshonsi.cobbleroyale.client.render.textures.RoyaleIcons.BALANCE.draw(graphics, bx + 3, by + 1, 9);
                RoyaleChrome.drawFit(graphics, font, badge, bx + 14, by + 2, badgeW - 16, textColor, false);
                modeBadgeRect = new UiRect(bx, by, badgeW, 11);
                titleMaxWidth = Math.max(24, bx - header.x() - 6);
            }
        }
        int iconSize = 11;
        int titleX = header.x() + iconSize + 7;
        RoyaleChrome.drawOrnateFrame(graphics, new UiRect(header.x(), header.y(), 14, 13),
                game.tint(), game.accent(), false);
        RoyaleChrome.drawTerminalIcon(graphics, 5 + game.ordinal(), header.x() + 1, header.y() + 1, iconSize);
        RoyaleChrome.drawFit(graphics, font, getTitle().getString(), titleX, header.y() + 2,
                titleMaxWidth - (titleX - header.x()), RoyalePalette.IVORY, false);
    }

    private void drawCaptions(GuiGraphics graphics) {
        for (GrandLayout.Caption caption : layout.captions()) {
            UiRect box = caption.bounds();
            String label = Component.translatable(TEXT + caption.key()).getString();
            RoyaleChrome.drawFit(graphics, font, label, box.x()+2, box.centerY()-4,
                    box.width()-4, RoyalePalette.TEXT_PRIMARY, false);
        }
    }

    private void drawReadout(GuiGraphics graphics) {
        UiRect area = layout.readout();
        Component status = switch (presentation.connection()) {
            case CONNECTED -> pendingInput
                    ? Component.translatable(TEXT + "pending")
                    : presentation.waiting()
                            ? (presentation.status().getString().isEmpty()
                                    ? Component.translatable(TEXT + "pending") : presentation.status())
                            : presentation.status();
            case WAITING -> Component.translatable(TEXT + "waiting");
            case DISCONNECTED -> Component.translatable(TEXT + "disconnected");
            case ERROR -> presentation.status().getString().isEmpty() ? Component.translatable(TEXT + "error")
                    : presentation.status();
        };
        if (confirmation != null) {
            status = Component.translatable(TEXT + "confirm_action", confirmation.title());
        }
        String points = presentation.points().getString();
        int right = points.isEmpty() ? 0 : Math.min(font.width(points) + 8, area.width() * 2 / 5);
        int statusColor = (presentation.connection() == Connection.ERROR
                || presentation.connection() == Connection.DISCONNECTED
                || presentation.economyTone() == EconomyTone.ERROR)
                ? RoyalePalette.DANGER
                : (pendingInput || confirmation != null
                        || presentation.economyTone() == EconomyTone.WARNING
                        || presentation.economyTone() == EconomyTone.PENDING)
                        ? RoyalePalette.WARNING
                        : presentation.economyTone() == EconomyTone.CONFIRMED
                                ? RoyalePalette.POSITIVE : RoyalePalette.TEXT_PRIMARY;
        UiRect live = new UiRect(area.x(), area.y(), area.width() - right - 2, area.height());
        RoyaleChrome.drawWell(graphics, live, RoyalePalette.darken(game.accent(), 0.5F));
        RoyaleChrome.drawReadout(graphics, font, status.getString(), live.inset(2), statusColor, 1.0F);
        if (!points.isEmpty()) {
            UiRect counter = new UiRect(area.right() - right, area.y(), right, area.height());
            RoyaleChrome.drawWell(graphics, counter, RoyalePalette.ANTIQUE_GOLD);
            RoyaleChrome.drawReadout(graphics, font, points, counter.inset(2), RoyalePalette.BRIGHT_GOLD, 1.0F);
        }
    }

    private void drawMeter(GuiGraphics graphics) {
        UiRect box = layout.meter();
        Meter meter = presentation.meter();
        if (box.isEmpty()) {
            return;
        }
        if (game == GrandLayout.Game.CRASH) {
            drawCrashGraph(graphics, box, meter);
            return;
        }
        if (meter == null) {
            return;
        }
        RoyaleChrome.drawWell(graphics, box, game == GrandLayout.Game.LIMBO ? 0xFFC770FF : RoyalePalette.ANTIQUE_GOLD);
        int x = box.x() + 4;
        int y = box.y() + 3;
        int width = Math.max(4, box.width() - 8);
        int height = Math.max(4, box.height() - 6);
        int mid = y + height / 2;
        if (game == GrandLayout.Game.LIMBO) {
            int trackTop = Math.max(y, mid - 2);
            int trackBottom = Math.min(y + height, mid + 3);
            graphics.fill(x, trackTop, x + width, trackBottom, 0xFF1C1030);
            double fillRatio = meter.target() != null ? meter.target()
                    : (!meter.samples().isEmpty() ? meter.samples().getLast() : 0.35);
            int fillPx = Math.clamp((int) Math.round(fillRatio * width), 2, width);
            for (int dx = 0; dx < fillPx; dx++) {
                float t = width <= 1 ? 1.0F : (float) dx / (float) width;
                int c = RoyalePalette.mix(0xFF7B38CC, 0xFFE684FF, t);
                graphics.fill(x + dx, trackTop + 1, x + dx + 1, trackBottom - 1, c);
            }
            if (meter.target() != null) {
                int marker = x + (int) Math.round(meter.target() * (width - 1));
                graphics.fill(marker - 3, mid - 3, marker + 4, mid + 4, RoyalePalette.ANTIQUE_GOLD);
                graphics.fill(marker - 2, mid - 2, marker + 3, mid + 3, RoyalePalette.BRIGHT_GOLD);
                graphics.fill(marker - 1, mid - 1, marker + 2, mid + 2, RoyalePalette.IVORY);
            }
            if (!meter.samples().isEmpty()) {
                int result = x + (int) Math.round(meter.samples().getLast() * (width - 1));
                graphics.fill(result - 1, y, result + 2, y + height, RoyalePalette.POSITIVE);
            }
            return;
        }
        graphics.hLine(x, x + width - 1, mid, RoyalePalette.BORDER_DISABLED);
        for (int i = 0; i <= 10; i++) {
            int tick = x + i * (width - 1) / 10;
            graphics.vLine(tick, mid - 2, mid + 2, RoyalePalette.ANTIQUE_GOLD);
        }
        if (!meter.samples().isEmpty()) {
            int marker = x + (int) Math.round(meter.samples().getLast() * (width - 1));
            graphics.fill(marker - 1, y, marker + 2, y + height, RoyalePalette.BRIGHT_GOLD);
        }
    }

    private void drawCrashGraph(GuiGraphics graphics, UiRect box, Meter meter) {
        Tile hero = tileAt(0);
        boolean crashed = hero != null && hero.state() == TileState.ERROR;
        boolean playerSafe = meter != null && meter.target() != null && !crashed;
        int border = crashed ? RoyalePalette.DANGER : playerSafe ? RoyalePalette.POSITIVE : 0xFFE074FF;
        RoyaleChrome.drawWell(graphics, box, border);
        graphics.fillGradient(box.x() + 1, box.y() + 1, box.right() - 1, box.bottom() - 1, 0xFF150C2B, 0xFF0A0718);

        int padL = box.width() >= 140 ? 28 : 4;
        int padR = 5;
        int padT = 4;
        int padB = 4;
        int gx = box.x() + padL;
        int gy = box.y() + padT;
        int gw = Math.max(8, box.width() - padL - padR);
        int gh = Math.max(6, box.height() - padT - padB);
        int bottomY = gy + gh - 1;

        // Subtle starlit celestial dust points inside the Crash chart
        for (int s = 0; s < 10; s++) {
            int sx = gx + 6 + ((s * 37 + 13) % Math.max(1, gw - 10));
            int sy = gy + 3 + ((s * 23 + 7) % Math.max(1, gh - 8));
            graphics.fill(sx, sy, sx + 1, sy + 1, s % 3 == 0 ? 0x66F5D06A : 0x44C8D4FF);
        }

        // Dynamic auto-scaling Y-axis so early flights (1x..5x) fill ~75% of chart height
        // and high flights (10x..60x) zoom out smoothly in real time.
        double peakNorm = 0.0;
        if (meter != null) {
            for (double s : meter.samples()) {
                if (s > peakNorm) peakNorm = s;
            }
            if (meter.target() != null && meter.target() > peakNorm) {
                peakNorm = meter.target();
            }
        }
        double minWindowNorm = GrandPresentationAdapter.normalizeCrashAltitude(260);
        double scaleNorm = Math.min(1.0, Math.max(minWindowNorm, peakNorm * 1.28));

        // Horizontal log-scale reference gridlines filtered dynamically to current zoom window
        int[] refMultipliers = {100, 150, 200, 300, 500, 1000, 2000, 6000};
        String[] refLabels = {"1x", "1.5x", "2x", "3x", "5x", "10x", "20x", "60x"};
        boolean drawAxisLabels = padL >= 24 && gh >= 36;
        int lastLabelY = Integer.MAX_VALUE;
        for (int i = 0; i < refMultipliers.length; i++) {
            double norm = GrandPresentationAdapter.normalizeCrashAltitude(refMultipliers[i]);
            if (i > 0 && norm > scaleNorm * 0.98) {
                continue;
            }
            double scaled = Math.min(1.0, norm / scaleNorm);
            int ly = bottomY - (int) Math.round(scaled * (gh - 1));
            graphics.hLine(gx, gx + gw - 1, ly, i == 0 ? 0xFF563B78 : 0xFF281940);
            if (drawAxisLabels && Math.abs(lastLabelY - ly) >= 11) {
                int textY = Math.clamp(ly - 4, box.y() + 2, box.bottom() - font.lineHeight - 1);
                graphics.drawString(font, refLabels[i], box.x() + 4, textY, RoyalePalette.TEXT_MUTED, false);
                lastLabelY = ly;
            }
        }
        // Subtle vertical telemetry divisions
        for (int i = 1; i < 4; i++) {
            int vx = gx + i * gw / 4;
            graphics.vLine(vx, gy, bottomY, 0xFF231538);
        }
        // Axis borders
        graphics.vLine(gx, gy, bottomY, 0xFF6B4D94);
        graphics.hLine(gx, gx + gw - 1, bottomY, 0xFF6B4D94);

        if (meter == null || meter.samples().isEmpty()) {
            graphics.fill(gx + 1, bottomY - 2, gx + 4, bottomY + 1, RoyalePalette.BRIGHT_GOLD);
            return;
        }

        // Player's confirmed manual eject altitude reference line (if ejected)
        if (meter.target() != null) {
            double scaledTarget = Math.min(1.0, meter.target() / scaleNorm);
            int ejectY = bottomY - (int) Math.round(scaledTarget * (gh - 1));
            for (int dx = gx + 1; dx < gx + gw - 2; dx += 6) {
                graphics.hLine(dx, Math.min(dx + 3, gx + gw - 2), ejectY, RoyalePalette.POSITIVE);
            }
        }

        List<Double> samples = meter.samples();
        int count = samples.size();
        int baseColor = crashed ? RoyalePalette.DANGER : playerSafe ? RoyalePalette.POSITIVE : 0xFFE074FF;
        int tipColor = crashed ? 0xFFFF8866 : playerSafe ? RoyalePalette.BRIGHT_GOLD : RoyalePalette.BRIGHT_GOLD;

        // Horizontal span grows smoothly with curve progress while keeping readable slope
        double maxSpan = Math.min(1.0, Math.max(0.24, count / 22.0));
        int spanPx = Math.max(2, (int) Math.round((gw - 3) * maxSpan));

        int prevX = gx;
        int prevY = bottomY - (int) Math.round(Math.min(1.0, samples.getFirst() / scaleNorm) * (gh - 1));
        for (int i = 0; i < count; i++) {
            int px = count == 1 ? gx + 2 : gx + (int) Math.round((double) i / (count - 1) * spanPx);
            int py = bottomY - (int) Math.round(Math.min(1.0, samples.get(i) / scaleNorm) * (gh - 1));
            if (i > 0) {
                float segT = (float) i / Math.max(1, count - 1);
                int lineColor = RoyalePalette.mix(baseColor, tipColor, segT * 0.72F);
                int fillColor = RoyalePalette.withAlpha(lineColor, 62);
                drawSegmentAndFill(graphics, prevX, prevY, px, py, bottomY, lineColor, fillColor);
            }
            prevX = px;
            prevY = py;
        }
        // Celestial Poké-Orb beacon at confirmed curve head
        graphics.fill(prevX - 3, prevY - 3, prevX + 4, prevY + 4, RoyalePalette.withAlpha(tipColor, 72));
        graphics.fill(prevX - 2, prevY - 2, prevX + 3, prevY + 1, crashed ? RoyalePalette.DANGER : RoyalePalette.POKE_CRIMSON);
        graphics.fill(prevX - 2, prevY + 1, prevX + 3, prevY + 3, RoyalePalette.IVORY);
        graphics.fill(prevX - 2, prevY, prevX + 3, prevY + 1, RoyalePalette.OBSIDIAN);
        graphics.fill(prevX, prevY, prevX + 1, prevY + 1, RoyalePalette.BRIGHT_GOLD);
    }

    private static void drawSegmentAndFill(GuiGraphics graphics, int x0, int y0, int x1, int y1,
                                           int bottomY, int lineColor, int fillColor) {
        int steps = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        int lastCol = Integer.MIN_VALUE;
        for (int s = 0; s <= steps; s++) {
            int x = x0 + (x1 - x0) * s / steps;
            int y = y0 + (y1 - y0) * s / steps;
            if (x != lastCol && y < bottomY) {
                graphics.fill(x, y + 1, x + 1, bottomY, fillColor);
                lastCol = x;
            }
            graphics.fill(x, Math.max(y - 1, 0), x + 2, y + 1, lineColor);
        }
    }

    private void drawIcon(GuiGraphics graphics, Icon icon, int x, int y, int size) {
        graphics.blit(ICONS, x, y, size, size, icon.ordinal() % ATLAS_COLUMNS * ICON_SIZE,
                icon.ordinal() / ATLAS_COLUMNS * ICON_SIZE, ICON_SIZE, ICON_SIZE, 128, 48);
    }

    private final class GrandTile extends Button {
        private final int index;
        private final UiRect rect;

        GrandTile(UiRect rect, int index) {
            super(rect.x(), rect.y(), rect.width(), rect.height(), Component.empty(),
                    ignored -> {
                        Tile tile = GrandTableScreen.this.tileAt(index);
                        if (tile != null) GrandTableScreen.this.submit(tile.action());
                    },
                    DEFAULT_NARRATION);
            this.index = index;
            this.rect = rect;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            Tile tile = tileAt(index);
            if (tile == null) {
                return;
            }
            int fill = switch (tile.state()) {
                case EMPTY, HIDDEN -> game == GrandLayout.Game.MINES ? 0xFF281E4A
                        : RoyalePalette.mix(RoyalePalette.SURFACE_WELL, game.tint(), 0.25F);
                case DISPLAY -> game == GrandLayout.Game.LIMBO ? RoyalePalette.PLUM_PANEL : game.tint();
                case SELECTED -> RoyalePalette.mix(RoyalePalette.ANTIQUE_GOLD, game.tint(), 0.30F);
                case REVEALED -> game == GrandLayout.Game.MINES ? 0xFF19586A : 0xFF1D6644;
                case ERROR -> RoyalePalette.DANGER_BG;
            };
            int rim = isFocused() || (active && isHoveredOrFocused()) ? RoyalePalette.BRIGHT_GOLD
                    : tile.state() == TileState.SELECTED ? RoyalePalette.BRIGHT_GOLD
                    : tile.state() == TileState.REVEALED ? RoyalePalette.POSITIVE
                    : tile.state() == TileState.ERROR ? RoyalePalette.DANGER
                    : RoyalePalette.mix(game.accent(), RoyalePalette.ANTIQUE_GOLD, 0.45F);
            String label = tile.label().getString();
            if (game == GrandLayout.Game.CRASH) {
                RoyaleChrome.drawOrnateFrame(graphics, rect, RoyalePalette.PLUM_PANEL, rim, false);
                int lead = Math.min(22, rect.height() - 3);
                drawIcon(graphics, Icon.ROCKET, rect.x() + 4, rect.centerY() - lead / 2, lead);
                RoyaleChrome.drawReadout(graphics, font, label,
                        new UiRect(rect.x() + lead + 7, rect.y() + 1, rect.width() - lead - 14, rect.height() - 2),
                        tile.state() == TileState.ERROR ? RoyalePalette.DANGER : RoyalePalette.BRIGHT_GOLD, 2.7F);
                return;
            }
            if (game == GrandLayout.Game.LIMBO && !label.isEmpty()) {
                int limboFill = tile.state() == TileState.ERROR ? RoyalePalette.DANGER_BG
                        : tile.state() == TileState.REVEALED ? 0xFF134430
                        : RoyalePalette.PLUM_PANEL;
                int limboRim = tile.state() == TileState.SELECTED ? RoyalePalette.BRIGHT_GOLD
                        : tile.state() == TileState.ERROR ? RoyalePalette.DANGER
                        : tile.state() == TileState.REVEALED ? RoyalePalette.POSITIVE
                        : 0xFFC770FF;
                RoyaleChrome.drawOrnateFrame(graphics, rect, limboFill, limboRim, tile.state() == TileState.SELECTED);
                int textCol = tile.state() == TileState.ERROR ? RoyalePalette.DANGER
                        : tile.state() == TileState.REVEALED ? RoyalePalette.POSITIVE
                        : index == 0 ? RoyalePalette.BRIGHT_GOLD : RoyalePalette.IVORY;
                RoyaleChrome.drawReadout(graphics, font, label, rect.inset(3), textCol, rect.height() >= 34 ? 2.2F : 1.35F);
                return;
            }
            boolean card = label.endsWith("♠") || label.endsWith("♣") || label.endsWith("♥") || label.endsWith("♦");
            int notch = switch (game) {
                case COIN_FLIP, BOULE -> Math.min(5, rect.height()/4);
                case STUD, OMAHA, HILO, RED_DOG, ANDAR_BAHAR -> card ? 2 : 0;
                default -> 0;
            };
            cutCorners(graphics, rect, notch, rim);
            cutCorners(graphics, rect.inset(1), Math.max(0, notch-1), card ? RoyalePalette.IVORY : fill);
            if (!card && rect.width() >= 14 && rect.height() >= 14) {
                // Subtle top specular bevel on luxury tiles
                graphics.hLine(rect.x() + notch + 1, rect.right() - notch - 2, rect.y() + 1,
                        RoyalePalette.withAlpha(RoyalePalette.brighten(fill, 0.28F), 170));
            }
            int y = rect.centerY() - font.lineHeight / 2;
            if (tile.icon() != null && !card) {
                boolean stacked = !label.isEmpty() && rect.height() >= 26;
                boolean labelFits = font.width(label) <= rect.width()-4;
                boolean iconOnly = label.isEmpty() || (!labelFits && game == GrandLayout.Game.MINES);
                if (stacked || iconOnly) {
                    int size = Math.max(5, Math.min(ICON_SIZE, Math.min(rect.width()-2,
                            rect.height()-(stacked ? 13 : 2))));
                    int top = stacked ? rect.centerY()-(size+font.lineHeight)/2 : rect.centerY()-size/2;
                    drawIcon(graphics, tile.icon(), rect.centerX()-size/2, top, size);
                    if (iconOnly) return;
                    y = top+size+1;
                }
            }
            if (!label.isEmpty()) {
                int color = card ? (label.endsWith("♥") || label.endsWith("♦") ? RoyalePalette.POKE_CRIMSON : RoyalePalette.TEXT_DARK)
                        : tile.state() == TileState.SELECTED ? RoyalePalette.IVORY : RoyalePalette.TEXT_PRIMARY;
                if (card && rect.width() >= 24 && rect.height() >= 26) {
                    drawCardLabel(graphics, label, rect, color);
                } else {
                    int labelHeight = Math.min(font.lineHeight + 1, rect.height() - 2);
                    RoyaleChrome.drawReadout(graphics, font, label,
                            new UiRect(rect.x() + 2, Math.max(rect.y() + 1, y), rect.width() - 4, labelHeight),
                            color, 1.0F);
                }
            }
        }
    }

    private void drawCardLabel(GuiGraphics graphics, String label, UiRect rect, int color) {
        String rank = label.substring(0, label.length() - 1);
        String suit = label.substring(label.length() - 1);
        graphics.drawString(font, rank, rect.x() + 3, rect.y() + 3, color, false);
        float scale = rect.height() >= 39 ? 1.65F : 1.35F;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(rect.centerX() - font.width(suit) * scale / 2,
                rect.centerY() - font.lineHeight * scale / 2 + 2, 0);
        pose.scale(scale, scale, 1);
        graphics.drawString(font, suit, 0, 0, color, false);
        pose.popPose();
    }

    private static void cutCorners(GuiGraphics graphics, UiRect rect, int notch, int color) {
        graphics.fill(rect.x(), rect.y()+notch, rect.right(), rect.bottom()-notch, color);
        for (int i = 0; i < notch; i++) {
            int trim = notch-i;
            graphics.fill(rect.x()+trim, rect.y()+i, rect.right()-trim, rect.y()+i+1, color);
            graphics.fill(rect.x()+trim, rect.bottom()-i-1, rect.right()-trim, rect.bottom()-i, color);
        }
    }
}
