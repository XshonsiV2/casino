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
    private int actionPage;
    private Action confirmation;
    private RoyaleButton previous;
    private RoyaleButton next;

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
        refreshWidgets();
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
            button.setTooltip(button.visible ? Tooltip.create(label) : null);
        }
        if (previous != null) {
            previous.visible = next.visible = confirmation == null && lastPage() > 0;
            previous.active = previous.visible && actionPage > 0;
            next.active = next.visible && actionPage < lastPage();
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
        drawCaptions(graphics);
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
        RoyaleChrome.drawFit(graphics, font, getTitle().getString(), header.x(), header.y() + 2,
                header.width(), RoyalePalette.TEXT_PRIMARY, false);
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
            case CONNECTED -> (pendingInput || presentation.waiting()) ? Component.translatable(TEXT + "pending") : presentation.status();
            case WAITING -> Component.translatable(TEXT + "waiting");
            case DISCONNECTED -> Component.translatable(TEXT + "disconnected");
            case ERROR -> presentation.status().getString().isEmpty() ? Component.translatable(TEXT + "error")
                    : presentation.status();
        };
        if (confirmation != null) {
            status = Component.translatable(TEXT + "confirm_action", confirmation.title());
        }
        String points = RoyaleChrome.fit(font, presentation.points().getString(), area.width() / 2);
        int right = points.isEmpty() ? 0 : font.width(points) + 8;
        int statusColor = presentation.connection() == Connection.ERROR || presentation.connection() == Connection.DISCONNECTED
                ? RoyalePalette.DANGER : pendingInput || confirmation != null ? RoyalePalette.WARNING : RoyalePalette.TEXT_PRIMARY;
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
        int mid = y+height/2;
        graphics.hLine(x, x+width-1, mid, RoyalePalette.BORDER_DISABLED);
        for (int i = 0; i <= 10; i++) {
            int tick = x+i*(width-1)/10;
            graphics.vLine(tick, mid-2, mid+2, RoyalePalette.ANTIQUE_GOLD);
        }
        if (game == GrandLayout.Game.LIMBO) {
            if (meter.target() != null) {
                int marker = x + (int) Math.round(meter.target() * (width - 1));
                graphics.vLine(marker, y, y + height - 1, RoyalePalette.TEXT_PRIMARY);
            }
            if (!meter.samples().isEmpty()) {
                int result = x + (int) Math.round(meter.samples().getLast() * (width - 1));
                graphics.fill(result, mid, result + 2, y + height, RoyalePalette.BRIGHT_GOLD);
            }
        } else if (!meter.samples().isEmpty()) {
            int marker = x + (int) Math.round(meter.samples().getLast() * (width - 1));
            graphics.vLine(marker, y, y+height-1, RoyalePalette.IVORY);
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
                case EMPTY, HIDDEN -> RoyalePalette.SURFACE_WELL;
                case DISPLAY -> game.tint();
                case SELECTED -> 0xff624724;
                case REVEALED -> 0xff346249;
                case ERROR -> RoyalePalette.DANGER_BG;
            };
            int rim = isFocused() || (active && isHoveredOrFocused()) ? RoyalePalette.BRIGHT_GOLD
                    : tile.state() == TileState.REVEALED ? RoyalePalette.TEXT_PRIMARY : RoyalePalette.ANTIQUE_GOLD;
            String label = tile.label().getString();
            boolean card = label.endsWith("♠") || label.endsWith("♣") || label.endsWith("♥") || label.endsWith("♦");
            int notch = switch (game) {
                case COIN_FLIP, BOULE -> Math.min(5, rect.height()/4);
                case STUD, OMAHA, HILO, RED_DOG, ANDAR_BAHAR -> card ? 2 : 0;
                default -> 0;
            };
            cutCorners(graphics, rect, notch, rim);
            cutCorners(graphics, rect.inset(1), Math.max(0, notch-1), card ? RoyalePalette.IVORY : fill);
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
                int color = card ? (label.endsWith("♥") || label.endsWith("♦") ? 0xff8b2940 : RoyalePalette.TEXT_DARK)
                        : RoyalePalette.TEXT_PRIMARY;
                graphics.drawCenteredString(font, RoyaleChrome.fit(font, label, rect.width() - 4),
                        rect.centerX(), y, color);
            }
        }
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
