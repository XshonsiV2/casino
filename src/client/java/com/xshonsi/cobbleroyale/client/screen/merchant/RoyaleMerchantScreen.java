package com.xshonsi.cobbleroyale.client.screen.merchant;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.client.gui.PokemonGuiUtilsKt;
import com.cobblemon.mod.common.client.gui.ProfileTransformType;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.RenderablePokemon;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.ClosePayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.NoticePayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.OfferView;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.PurchaseRequestPayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.SnapshotPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class RoyaleMerchantScreen extends Screen {
    private static final String KEY = "screen.cobbleroyale.merchant.";
    private static final String ALL = "all";
    private static final int GOLD = 0xFFE7C87B;
    private static final int CREAM = 0xFFF9EBD2;
    private static final int MUTED = 0xFFBEB0C3;
    private static final int ROW_HEIGHT = 22;

    private SnapshotPayload snapshot;
    private List<String> categories = List.of(ALL);
    private List<OfferView> offers = List.of();
    private String category = ALL;
    private int selection;
    private int scroll;
    private int rows = 1;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int listWidth;
    private int listTop;
    private Button categoryButton;
    private Button actionButton;
    private Button upButton;
    private Button downButton;
    private OfferView confirming;
    private String confirmingToken;
    private boolean waiting;
    private int noticeTicks;
    private Component notice = Component.empty();
    private int noticeColor = CREAM;
    private final FloatingState portraitState = new FloatingState();

    public RoyaleMerchantScreen(SnapshotPayload snapshot) {
        super(Component.translatable(snapshot.villagerTranslationKey()));
        this.snapshot = snapshot;
        rebuildOffers(null);
        int firstPokemon = -1;
        for (int index = 0; index < offers.size(); index++) {
            if (offers.get(index).active()) {
                selection = index;
                return;
            }
            if (firstPokemon < 0 && isRandomPokemon(offers.get(index))) {
                firstPokemon = index;
            }
        }
        selection = Math.max(0, firstPokemon);
    }

    public boolean matches(int entityId) {
        return snapshot.merchantEntityId() == entityId;
    }

    public void acceptSnapshot(SnapshotPayload next) {
        OfferView current = selected();
        snapshot = next;
        rebuildOffers(current == null ? null : current.offerId());
        if (confirming != null && (!confirming.equals(selected()) || !next.purchaseToken().equals(confirmingToken))) {
            clearConfirmation();
        }
        refreshButtons();
    }

    public void showNotice(NoticePayload reply) {
        waiting = false;
        notice = Component.translatable(reply.translationKey(), reply.arg1(), reply.arg2());
        noticeColor = reply.success() ? 0xFF94E8AB : 0xFFFFAEAB;
        noticeTicks = 140;
        refreshButtons();
    }

    @Override
    protected void init() {
        panelWidth = Math.min(440, width - 12);
        panelHeight = Math.min(270, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        listWidth = panelWidth * 54 / 100 - 22;
        listTop = top + 63;
        rows = Math.max(1, (panelHeight - 90) / ROW_HEIGHT);
        categoryButton = addRenderableWidget(Button.builder(Component.empty(), button -> cycleCategory())
                .bounds(left + 10, top + 40, listWidth, 18).build());
        upButton = addRenderableWidget(Button.builder(Component.literal("▲"), button -> scrollBy(-1))
                .bounds(left + listWidth + 13, listTop, 16, 18).build());
        downButton = addRenderableWidget(Button.builder(Component.literal("▼"), button -> scrollBy(1))
                .bounds(left + listWidth + 13, listTop + rows * ROW_HEIGHT - 18, 16, 18).build());
        int detail = detailLeft();
        actionButton = addRenderableWidget(Button.builder(Component.empty(), button -> confirmOrBuy())
                .bounds(detail + 5, top + panelHeight - 47, left + panelWidth - detail - 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("×"), button -> onClose())
                .bounds(left + panelWidth - 26, top + 9, 16, 16).build());
        revealSelection();
        refreshButtons();
    }

    @Override
    public void tick() {
        if (noticeTicks > 0) {
            noticeTicks--;
        }
    }

    private void rebuildOffers(String keepId) {
        Set<String> keys = new LinkedHashSet<>();
        keys.add(ALL);
        snapshot.offers().forEach(offer -> keys.add(offer.category()));
        categories = List.copyOf(keys);
        if (!keys.contains(category)) {
            category = ALL;
        }
        offers = ALL.equals(category) ? snapshot.offers()
                : snapshot.offers().stream().filter(offer -> category.equals(offer.category())).toList();
        if (keepId != null) {
            for (int i = 0; i < offers.size(); i++) {
                if (keepId.equals(offers.get(i).offerId())) {
                    selection = i;
                    break;
                }
            }
        }
        selection = Math.clamp(selection, 0, Math.max(0, offers.size() - 1));
        scroll = Math.clamp(scroll, 0, maxScroll());
    }

    private void cycleCategory() {
        category = categories.get((categories.indexOf(category) + 1) % categories.size());
        selection = 0;
        scroll = 0;
        clearConfirmation();
        rebuildOffers(null);
        refreshButtons();
    }

    private OfferView selected() {
        return offers.isEmpty() ? null : offers.get(selection);
    }

    private void clearConfirmation() {
        confirming = null;
        confirmingToken = null;
    }

    private void confirmOrBuy() {
        OfferView offer = selected();
        if (offer == null || !offer.active() || waiting || !ClientPlayNetworking.canSend(PurchaseRequestPayload.TYPE)) {
            return;
        }
        if (confirming == null) {
            confirming = offer;
            confirmingToken = snapshot.purchaseToken();
            noticeTicks = 0;
        } else {
            ClientPlayNetworking.send(new PurchaseRequestPayload(snapshot.merchantEntityId(), offer.offerId(),
                    snapshot.catalogVersion(), confirmingToken, UUID.randomUUID().toString()));
            clearConfirmation();
            waiting = true;
        }
        refreshButtons();
    }

    private void refreshButtons() {
        if (actionButton == null) {
            return;
        }
        OfferView offer = selected();
        categoryButton.active = categories.size() > 1;
        categoryButton.setMessage(Component.literal(fit(Component.translatable(KEY + "category." + categoryKey(category)).getString(),
                listWidth - 12)));
        upButton.active = scroll > 0;
        downButton.active = scroll < maxScroll();
        actionButton.active = offer != null && offer.active() && !waiting;
        String label = waiting ? "pending" : confirming != null ? "confirm"
                : offer == null || !offer.active() ? "locked" : isBarter(offer) ? "trade" : "buy";
        actionButton.setMessage(Component.translatable(KEY + label));
    }

    private int maxScroll() {
        return Math.max(0, offers.size() - rows);
    }

    private void scrollBy(int amount) {
        scroll = Math.clamp(scroll + amount, 0, maxScroll());
        refreshButtons();
    }

    private void revealSelection() {
        if (selection < scroll) {
            scroll = selection;
        } else if (selection >= scroll + rows) {
            scroll = selection - rows + 1;
        }
        scroll = Math.clamp(scroll, 0, maxScroll());
    }

    private void select(int index) {
        selection = index;
        clearConfirmation();
        revealSelection();
        refreshButtons();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= left + 10 && mouseX < left + 10 + listWidth && mouseY >= listTop
                && mouseY < listTop + rows * ROW_HEIGHT) {
            int index = scroll + (int) (mouseY - listTop) / ROW_HEIGHT;
            if (index < offers.size()) {
                select(index);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (x >= left && x < left + panelWidth && y >= listTop && y < listTop + rows * ROW_HEIGHT && scrollY != 0) {
            scrollBy(scrollY < 0 ? 1 : -1);
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE && confirming != null) {
            clearConfirmation();
            refreshButtons();
            return true;
        }
        if (!offers.isEmpty() && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN
                || key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN)) {
            int step = switch (key) {
                case GLFW.GLFW_KEY_UP -> -1;
                case GLFW.GLFW_KEY_DOWN -> 1;
                case GLFW.GLFW_KEY_PAGE_UP -> -rows;
                default -> rows;
            };
            select(Math.clamp(selection + step, 0, offers.size() - 1));
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // The scrim is rendered before the panel in render().
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(g);
        int right = left + panelWidth;
        int bottom = top + panelHeight;
        int accent = 0xFF000000 | snapshot.accentColor() & 0xFFFFFF;
        g.fill(left - 1, top - 1, right + 1, bottom + 1, GOLD);
        g.fill(left, top, right, bottom, 0xFF1B1420);
        g.fill(left, top, right, top + 35, 0xFF30202C);
        g.fill(left, top, left + 4, top + 35, accent);
        g.hLine(left, right - 1, top + 35, GOLD);
        line(g, title, left + 10, top + 7, panelWidth - 40, CREAM);
        line(g, Component.translatable(KEY + "balance", snapshot.balanceText()), left + 10, top + 21,
                panelWidth - 40, GOLD);

        for (int row = 0; row < rows && scroll + row < offers.size(); row++) {
            int index = scroll + row;
            OfferView offer = offers.get(index);
            int x = left + 10;
            int y = listTop + row * ROW_HEIGHT;
            boolean selected = index == selection;
            g.fill(x, y, x + listWidth, y + 20, selected ? GOLD : 0xFF524054);
            g.fill(x + 1, y + 1, x + listWidth - 1, y + 19, selected ? 0xFF443044 : 0xFF281E2D);
            g.renderFakeItem(icon(offer), x + 3, y + 2);
            line(g, offerName(offer), x + 23, y + 3, listWidth - 28, offer.active() ? CREAM : MUTED);
            line(g, price(offer), x + 23, y + 11, listWidth - 28, offer.active() ? GOLD : MUTED);
            if (mouseX >= x && mouseX < x + listWidth && mouseY >= y && mouseY < y + 20
                    && font.width(offerName(offer)) > listWidth - 28) {
                g.renderTooltip(font, offerName(offer), mouseX, mouseY);
            }
        }

        renderDetails(g, selected(), right - 10, bottom - 24, partialTick);
        g.fill(left + 10, bottom - 20, right - 10, bottom - 6, 0xFF140E18);
        if (noticeTicks > 0) {
            line(g, notice, left + 13, bottom - 17, panelWidth - 26, noticeColor);
            if (font.width(notice) > panelWidth - 26 && mouseY >= bottom - 20 && mouseY <= bottom - 6) {
                g.renderTooltip(font, notice, mouseX, mouseY);
            }
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderDetails(GuiGraphics g, OfferView offer, int right, int bottom, float tickDelta) {
        int x = detailLeft();
        int y = top + 40;
        int detailWidth = right - x;
        g.fill(x, y, right, bottom, 0xFF524054);
        g.fill(x + 1, y + 1, right - 1, bottom - 1, 0xFF231929);
        if (offer == null) {
            line(g, Component.translatable(KEY + "empty"), x + 6, y + 8, detailWidth - 12, MUTED);
            return;
        }
        g.renderFakeItem(icon(offer), x + 6, y + 8);
        line(g, offerName(offer), x + 26, y + 12, detailWidth - 32, CREAM);
        line(g, price(offer), x + 6, y + 30, detailWidth - 12, GOLD);
        line(g, Component.translatable(KEY + "stock", offer.remainingStock(), offer.maxStock()),
                x + 6, y + 43, detailWidth - 12, MUTED);
        Component availability = "ACTIVE".equals(offer.statusName()) && offer.remainingStock() == 0
                ? Component.translatable(KEY + "err.out_of_stock")
                : Component.translatable(offer.statusTranslationKey(), offer.previewSummary());
        int textY = y + 56;
        for (var part : font.split(availability, detailWidth - 12)) {
            if (textY + 9 >= actionButton.getY()) {
                break;
            }
            g.drawString(font, part, x + 6, textY, offer.active() ? 0xFF94E8AB : 0xFFFFAEAB, false);
            textY += 10;
        }
        if (isRandomPokemon(offer) && actionButton.getY() - textY >= 39) {
            renderPokemon(g, offer.previewSummary(), x + 6, textY, right - 6, actionButton.getY() - 2, tickDelta);
        }
    }

    private void renderPokemon(GuiGraphics g, String pool, int x, int y, int right, int bottom, float tickDelta) {
        String example = switch (pool) {
            case "common" -> "weedle";
            case "uncommon" -> "caterpie";
            case "rare" -> "rattata";
            default -> "";
        };
        var species = PokemonSpecies.INSTANCE.getByName(example);
        if (species == null) {
            return;
        }
        Set<String> aspects = "rare".equals(pool) ? Set.of("alolan") : Set.of();
        g.fill(x, y + 1, right, bottom, 0xFF342337);
        line(g, Component.translatable(KEY + "example"), x + 4, y + 5, right - x - 8, GOLD);
        g.enableScissor(x + 1, y + 14, right - 1, bottom - 1);
        g.pose().pushPose();
        try {
            g.pose().translate((x + right) / 2.0, y + 18.0, 50);
            PokemonGuiUtilsKt.drawProfilePokemon(new RenderablePokemon(species, aspects, ItemStack.EMPTY),
                    g.pose(), new Quaternionf().rotateZ((float) Math.PI).rotateY((float) Math.toRadians(25)), PoseType.PROFILE, portraitState,
                    tickDelta, Math.min(28, (bottom - y - 16) * 0.55f), ProfileTransformType.PROFILE, false,
                    1, 1, 1, 1, 0, 0, 13);
        } finally {
            g.pose().popPose();
            g.disableScissor();
        }
    }

    private int detailLeft() {
        return left + listWidth + 35;
    }

    private void line(GuiGraphics graphics, Component text, int x, int y, int available, int color) {
        graphics.drawString(font, fit(text.getString(), available), x, y, color, false);
    }

    private String fit(String text, int pixels) {
        if (pixels <= 0 || text.isEmpty()) {
            return "";
        }
        return font.width(text) <= pixels ? text : font.plainSubstrByWidth(text, pixels - font.width("…")) + "…";
    }

    private static boolean isBarter(OfferView offer) {
        return "ITEM_FOR_ITEM".equals(offer.tradeClass());
    }

    private static boolean isRandomPokemon(OfferView offer) {
        return "GACHA_POKEMON".equals(offer.tradeClass());
    }

    private static Component offerName(OfferView offer) {
        if (isRandomPokemon(offer)) {
            return Component.translatable(KEY + "pool." + offer.previewSummary());
        }
        if ("DIRECT_TRADE_POKEMON".equals(offer.tradeClass())) {
            return Component.translatable(KEY + "direct_pokemon", offer.previewSummary());
        }
        return itemName(offer.rewardItemId(), offer.rewardQuantity());
    }

    private static Component price(OfferView offer) {
        return isBarter(offer) ? itemName(offer.costItemId(), offer.costQuantity())
                : Component.translatable(KEY + "price_cd", Long.toString(offer.priceCd()));
    }

    private static Component itemName(String id, int count) {
        ItemStack stack = item(id);
        Component name = stack.isEmpty() ? Component.translatable(KEY + "unavailable_item") : stack.getHoverName();
        return count > 1 ? Component.translatable(KEY + "quantity", count, name) : name;
    }

    private static ItemStack item(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key)
                ? new ItemStack(BuiltInRegistries.ITEM.get(key)) : ItemStack.EMPTY;
    }

    private static ItemStack icon(OfferView offer) {
        if (isRandomPokemon(offer)) {
            return item("cobblemon:" + switch (offer.previewSummary()) {
                case "uncommon" -> "great_ball";
                case "rare" -> "ultra_ball";
                default -> "poke_ball";
            });
        }
        ItemStack icon = item(offer.rewardItemId());
        return icon.isEmpty() ? new ItemStack(Items.PAPER) : icon;
    }

    private static String categoryKey(String name) {
        return name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("_$", "");
    }

    @Override
    public void onClose() {
        if (ClientPlayNetworking.canSend(ClosePayload.TYPE)) {
            ClientPlayNetworking.send(new ClosePayload(snapshot.merchantEntityId()));
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
