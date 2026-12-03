package com.xshonsi.cobbleroyale.client.screen.grand;

import com.xshonsi.cobbleroyale.client.ui.components.ControlVisualState;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleButton;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleChrome;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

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
    private GrandPresentation presentation = GrandPresentation.awaiting();
    private GrandLayout layout;
    private boolean pendingInput;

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
                    Component.empty(), ignored -> submit(actionAt(index)), game.tint(), null, null);
            button.withStateOverride(() -> (pendingInput || presentation.waiting()) ? ControlVisualState.WAITING : null);
            actions.add(addRenderableWidget(button));
        }
        refreshWidgets();
    }

    private void refreshWidgets() {
        for (int i = 0; i < tileButtons.size(); i++) {
            GrandTile button = tileButtons.get(i);
            Tile tile = tileAt(i);
            button.visible = tile != null && tile.state() != TileState.EMPTY;
            button.active = tile != null && enabled(tile.action());
            if (tile != null) {
                Component description = tile.action() == null || tile.state() == TileState.HIDDEN
                        ? tile.label() : tile.action().title();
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
            button.visible = action != null;
            button.active = enabled(action);
            button.setMessage(action == null ? Component.empty() : action.title());
            button.setTooltip(action == null ? null : Tooltip.create(action.title()));
        }
    }

    private Tile tileAt(int index) {
        return index < presentation.tiles().size() ? presentation.tiles().get(index) : null;
    }

    private Action actionAt(int index) {
        return index < presentation.controls().size() ? presentation.controls().get(index) : null;
    }

    private boolean enabled(Action action) {
        return action != null && action.enabled() && !pendingInput && presentation.acceptsInput();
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
        graphics.fill(0, 0, width, height, 0xb0151318);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        RoyaleChrome.drawOrnateFrame(graphics, layout.shell(), RoyalePalette.CHARCOAL,
                RoyalePalette.ANTIQUE_GOLD, true);
        RoyaleChrome.drawOrnateFrame(graphics, layout.stage(), game.tint(), RoyalePalette.ANTIQUE_GOLD, false);
        drawBaize(graphics);
        drawHeader(graphics);
        drawReadout(graphics);
        drawMeter(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawBaize(GuiGraphics graphics) {
        UiRect board = layout.stage().inset(2);
        int design = game.ordinal();
        graphics.blit(BAIZE, board.x(), board.y(), board.width(), board.height(),
                design % 4 * BOARD_SIZE, design / 4 * BOARD_SIZE, BOARD_SIZE, BOARD_SIZE, 256, 192);
    }

    private void drawHeader(GuiGraphics graphics) {
        UiRect header = layout.header();
        String mode = presentation.practice() ? Component.translatable(TEXT + "practice").getString() : "";
        int reserve = mode.isEmpty() ? 0 : font.width(mode) + 8;
        RoyaleChrome.drawFit(graphics, font, getTitle().getString(), header.x(), header.y() + 2,
                header.width() - reserve, RoyalePalette.TEXT_PRIMARY, false);
        if (!mode.isEmpty()) {
            graphics.drawString(font, mode, header.right() - font.width(mode), header.y() + 2,
                    RoyalePalette.TEXT_MUTED, false);
        }
    }

    private void drawReadout(GuiGraphics graphics) {
        UiRect area = layout.readout();
        Component status = switch (presentation.connection()) {
            case CONNECTED -> (pendingInput || presentation.waiting()) ? Component.translatable(TEXT + "pending") : presentation.status();
            case WAITING -> Component.translatable(TEXT + "waiting");
            case DISCONNECTED -> Component.translatable(TEXT + "disconnected");
            case ERROR -> presentation.status().getString().isEmpty() ? Component.translatable(TEXT + "error")
                    : presentation.status();
        };
        String points = RoyaleChrome.fit(font, presentation.points().getString(), area.width() / 2);
        int right = points.isEmpty() ? 0 : font.width(points) + 8;
        int statusColor = presentation.connection() == Connection.ERROR ? RoyalePalette.DANGER : RoyalePalette.TEXT_PRIMARY;
        RoyaleChrome.drawFit(graphics, font, status.getString(), area.x(), area.y() + 2,
                area.width() - right, statusColor, false);
        if (!points.isEmpty()) {
            graphics.drawString(font, points, area.right() - font.width(points), area.y() + 2,
                    RoyalePalette.BRIGHT_GOLD, false);
        }
    }

    private void drawMeter(GuiGraphics graphics) {
        UiRect box = layout.meter();
        Meter meter = presentation.meter();
        if (box.isEmpty() || meter == null) {
            return;
        }
        RoyaleChrome.drawWell(graphics, box, RoyalePalette.ANTIQUE_GOLD);
        int x = box.x() + 3;
        int y = box.y() + 3;
        int width = box.width() - 6;
        int height = box.height() - 6;
        if (game == GrandLayout.Game.LIMBO) {
            if (meter.target() != null) {
                int marker = x + (int) Math.round(meter.target() * (width - 1));
                graphics.vLine(marker, y, y + height - 1, RoyalePalette.TEXT_PRIMARY);
            }
            if (!meter.samples().isEmpty()) {
                int result = x + (int) Math.round(meter.samples().getLast() * (width - 1));
                graphics.fill(result, y + height / 2, result + 2, y + height, RoyalePalette.BRIGHT_GOLD);
            }
        } else {
            List<Double> samples = meter.samples();
            for (int i = 0; i < samples.size(); i++) {
                int markX = x + i * (width - 1) / Math.max(1, samples.size() - 1);
                int markY = y + (int) Math.round((1.0 - samples.get(i)) * (height - 1));
                graphics.fill(markX, markY, markX + 2, markY + 2, RoyalePalette.BRIGHT_GOLD);
            }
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
                    ignored -> GrandTableScreen.this.submit(GrandTableScreen.this.tileAt(index).action()),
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
                case EMPTY, HIDDEN -> RoyalePalette.SURFACE_WELL;
                case DISPLAY -> game.tint();
                case SELECTED -> 0xff624724;
                case REVEALED -> 0xff346249;
                case ERROR -> RoyalePalette.DANGER_BG;
            };
            int rim = isFocused() || (active && isHoveredOrFocused()) ? RoyalePalette.BRIGHT_GOLD
                    : tile.state() == TileState.REVEALED ? RoyalePalette.TEXT_PRIMARY : RoyalePalette.ANTIQUE_GOLD;
            graphics.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), rim);
            graphics.fill(rect.x() + 1, rect.y() + 1, rect.right() - 1, rect.bottom() - 1, fill);
            String label = tile.label().getString();
            int y = rect.centerY() - font.lineHeight / 2;
            if (tile.icon() != null) {
                boolean stacked = !label.isEmpty() && rect.height() >= 26;
                int size = Math.max(6, Math.min(ICON_SIZE, rect.height() - (stacked ? 12 : 2)));
                int top = stacked ? rect.y() + 2 : rect.centerY() - size / 2;
                drawIcon(graphics, tile.icon(), rect.centerX() - size / 2, top, size);
                if (!stacked) {
                    return;
                }
                y = top + size + 1;
            }
            if (!label.isEmpty()) {
                graphics.drawCenteredString(font, RoyaleChrome.fit(font, label, rect.width() - 4),
                        rect.centerX(), y, RoyalePalette.TEXT_PRIMARY);
            }
        }
    }
}
