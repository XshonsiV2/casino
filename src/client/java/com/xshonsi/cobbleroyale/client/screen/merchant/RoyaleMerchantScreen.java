package com.xshonsi.cobbleroyale.client.screen.merchant;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.client.gui.PokemonGuiUtilsKt;
import com.cobblemon.mod.common.client.gui.ProfileTransformType;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.RenderablePokemon;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.ClosePayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.NoticePayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.OfferView;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.PurchaseRequestPayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.SnapshotPayload;
import com.xshonsi.cobbleroyale.merchant.MerchantTechnicalMachines;
import com.xshonsi.cobbleroyale.merchant.PokemonRewardCatalog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class RoyaleMerchantScreen extends Screen {
    private static final String KEY = "screen.cobbleroyale.merchant.";
    private static final String ALL = "all";
    private static final int GOLD = 0xFFE7C87B;
    private static final int CREAM = 0xFFF9EBD2;
    private static final int MUTED = 0xFFBEB0C3;
    private static final int ROW_HEIGHT = 22;

    private static final ResourceLocation ICON_TM_ATTACK = CobbleRoyale.id("textures/gui/merchant/icon_tm_attack.png");
    private static final ResourceLocation ICON_TM_STATUS = CobbleRoyale.id("textures/gui/merchant/icon_tm_status.png");
    private static final ResourceLocation ICON_CURRY = CobbleRoyale.id("textures/gui/merchant/icon_curry.png");
    private static final ResourceLocation ICON_SANDWICH = CobbleRoyale.id("textures/gui/merchant/icon_sandwich.png");
    private static final ResourceLocation ICON_DESSERT = CobbleRoyale.id("textures/gui/merchant/icon_dessert.png");

    private record PreviewMon(String speciesId, String displayName, Set<String> aspects) {}
    private static final Map<String, List<PreviewMon>> POOL_PREVIEW_CACHE = new ConcurrentHashMap<>();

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
    private int animTicks;
    private Component notice = Component.empty();
    private int noticeColor = CREAM;
    private final FloatingState portraitState = new FloatingState();

    public RoyaleMerchantScreen(SnapshotPayload snapshot) {
        super(Component.translatable(snapshot.villagerTranslationKey()));
        this.snapshot = snapshot;
        rebuildOffers(null);
        int firstPokemon = -1;
        for (int index = 0; index < offers.size(); index++) {
            OfferView o = offers.get(index);
            if (isRandomPokemon(o) || isDirectPokemon(o)) {
                firstPokemon = index;
                if (o.active()) {
                    selection = index;
                    return;
                }
            }
        }
        for (int index = 0; index < offers.size(); index++) {
            if (offers.get(index).active()) {
                selection = index;
                return;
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
        animTicks++;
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
        categoryButton.visible = categories.size() > 2;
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
        // The scrim is rendered cleanly before the panel in render() without 1.21.1 menu blur.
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

        if (categories.size() == 2) {
            int x = left + 10;
            int y = top + 40;
            g.fill(x, y, x + listWidth, y + 18, 0xFF392B3B);
            g.fill(x, y, x + 3, y + 18, accent);
            line(g, Component.translatable(KEY + "category." + categoryKey(categories.get(1))),
                    x + 8, y + 5, listWidth - 14, CREAM);
            if (mouseX >= x && mouseX < x + listWidth && mouseY >= y && mouseY < y + 18) {
                g.renderTooltip(font, font.split(Component.translatable(KEY + "specialty." + snapshot.roleKey()), 180),
                        mouseX, mouseY);
            }
        }

        for (int row = 0; row < rows && scroll + row < offers.size(); row++) {
            int index = scroll + row;
            OfferView offer = offers.get(index);
            int x = left + 10;
            int y = listTop + row * ROW_HEIGHT;
            boolean selected = index == selection;
            g.fill(x, y, x + listWidth, y + 20, selected ? GOLD : 0xFF524054);
            g.fill(x + 1, y + 1, x + listWidth - 1, y + 19, selected ? 0xFF443044 : 0xFF281E2D);
            renderOfferIcon(g, offer, x + 3, y + 2);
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
        renderOfferIcon(g, offer, x + 6, y + 8);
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
        int previewBottom = actionButton.getY() - 3;
        if (previewBottom - textY >= 42
                && !renderPokemonShowcase(g, offer, x + 6, textY + 2, right - 6, previewBottom, tickDelta)) {
            renderProductShowcase(g, offer, x + 6, textY + 2, right - 6, previewBottom);
        }
    }

    private void renderProductShowcase(GuiGraphics g, OfferView offer, int x, int y, int right, int bottom) {
        g.fill(x, y, right, bottom, 0xFF4C3A52);
        g.fill(x + 1, y + 1, right - 1, bottom - 1, 0xFF2B1C32);
        float scale = Math.min(3.0F, (bottom - y - 8) / 16.0F);
        g.enableScissor(x + 2, y + 2, right - 2, bottom - 2);
        g.pose().pushPose();
        try {
            g.pose().translate((x + right) * 0.5 - 8 * scale, (y + bottom) * 0.5 - 8 * scale, 0);
            g.pose().scale(scale, scale, 1.0F);
            renderOfferIcon(g, offer, 0, 0);
        } finally {
            g.pose().popPose();
            g.disableScissor();
        }
    }

    private boolean renderPokemonShowcase(GuiGraphics g, OfferView offer, int x, int y, int right, int bottom, float tickDelta) {
        PreviewMon preview = resolveShowcaseMon(offer);
        if (preview == null) {
            return false;
        }
        var species = PokemonSpecies.INSTANCE.getByName(preview.speciesId());
        if (species == null) {
            return false;
        }
        g.fill(x, y, right, bottom, 0xFF4C3A52);
        g.fill(x + 1, y + 1, right - 1, bottom - 1, 0xFF2B1C32);
        Component header;
        if (isRandomPokemon(offer)) {
            int count = poolPreviewList(offer.previewSummary()).size();
            header = Component.translatable(KEY + "pool_showcase", preview.displayName(), Integer.toString(count));
        } else {
            header = Component.literal(preview.displayName());
        }
        line(g, header, x + 5, y + 4, right - x - 10, GOLD);

        int modelTop = y + 15;
        int modelH = bottom - modelTop - 2;
        if (modelH < 24) {
            return true;
        }
        float rotY = (float) Math.toRadians(22.0 + Math.sin((animTicks + tickDelta) * 0.04) * 28.0);
        g.enableScissor(x + 2, modelTop, right - 2, bottom - 2);
        g.pose().pushPose();
        try {
            g.pose().translate((x + right) / 2.0, modelTop + modelH * 0.22, 50.0);
            float scale = Math.min(28.0f, modelH * 0.50f);
            PokemonGuiUtilsKt.drawProfilePokemon(
                    new RenderablePokemon(species, preview.aspects(), ItemStack.EMPTY),
                    g.pose(),
                    new Quaternionf().rotateZ((float) Math.PI).rotateY(rotY),
                    PoseType.PROFILE,
                    portraitState,
                    tickDelta,
                    scale,
                    ProfileTransformType.PROFILE,
                    false,
                    1f, 1f, 1f, 1f, 0f, 0f, 13);
        } finally {
            g.pose().popPose();
            g.disableScissor();
        }
        return true;
    }

    private PreviewMon resolveShowcaseMon(OfferView offer) {
        if (isRandomPokemon(offer)) {
            List<PreviewMon> pool = poolPreviewList(offer.previewSummary());
            if (pool.isEmpty()) {
                return null;
            }
            int idx = (animTicks / 55) % pool.size();
            return pool.get(idx);
        }
        if (isDirectPokemon(offer)) {
            String sp = offer.previewSummary();
            return new PreviewMon(sp, prettyId(sp), Set.of());
        }
        if (offer.rewardItemId().startsWith("cobbleroyale:royale_pin_")) {
            String sp = offer.rewardItemId().substring("cobbleroyale:royale_pin_".length());
            return new PreviewMon(sp, prettyId(sp), Set.of());
        }
        return null;
    }

    private static List<PreviewMon> poolPreviewList(String pool) {
        return POOL_PREVIEW_CACHE.computeIfAbsent(pool, p -> {
            List<PreviewMon> list = new ArrayList<>();
            for (PokemonRewardCatalog.RawEntry raw : PokemonRewardCatalog.get().entriesInPool(p)) {
                String props = PokemonRewardCatalog.toExplicitPropertiesString(raw.rawPokemonId());
                if (props.isBlank()) continue;
                String[] tokens = props.split("\\s+");
                String spId = tokens[0];
                var species = PokemonSpecies.INSTANCE.getByName(spId);
                if (species == null) continue;
                Set<String> aspects = new LinkedHashSet<>();
                for (int i = 1; i < tokens.length; i++) {
                    final String tok = tokens[i];
                    if (List.of("alolan", "galarian", "hisuian", "paldean").contains(tok)) {
                        boolean validAspect = species.getForms().stream().anyMatch(f ->
                                f.getAspects().contains(tok) || f.getName().toLowerCase(Locale.ROOT).contains(tok));
                        if (!validAspect) {
                            species = null;
                            break;
                        }
                        aspects.add(tok);
                    }
                }
                if (species != null) {
                    list.add(new PreviewMon(spId, species.getName(), Set.copyOf(aspects)));
                }
            }
            return List.copyOf(list);
        });
    }

    private void renderOfferIcon(GuiGraphics g, OfferView offer, int x, int y) {
        ItemStack stack = isNativeTm(offer)
                ? MerchantTechnicalMachines.stack(offer.previewSummary(), 1) : item(offer.rewardItemId());
        if (!stack.isEmpty()) {
            g.renderFakeItem(stack, x, y);
            return;
        }
        ResourceLocation fallback = fallbackGuiIcon(offer);
        if (fallback != null) {
            g.blit(fallback, x, y, 0, 0, 16, 16, 16, 16);
            return;
        }
        g.renderFakeItem(new ItemStack(Items.GOLD_INGOT), x, y);
    }

    private static ResourceLocation fallbackGuiIcon(OfferView offer) {
        String id = offer.rewardItemId();
        String cat = offer.category().toLowerCase(Locale.ROOT);
        if (isNativeTm(offer) || id.startsWith("tmcraft:") || cat.contains("tm")) {
            return cat.contains("status") ? ICON_TM_STATUS : ICON_TM_ATTACK;
        }
        if (id.startsWith("cobblecuisine:") || cat.contains("curr") || cat.contains("sandwich") || cat.contains("food")) {
            if (cat.contains("sandwich")) return ICON_SANDWICH;
            if (id.contains("flan") || id.contains("eclair")) return ICON_DESSERT;
            return ICON_CURRY;
        }
        return null;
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

    private static boolean isDirectPokemon(OfferView offer) {
        return "DIRECT_TRADE_POKEMON".equals(offer.tradeClass());
    }

    private static boolean isNativeTm(OfferView offer) {
        return "CD_FOR_TM".equals(offer.tradeClass());
    }

    private static Component offerName(OfferView offer) {
        if (isNativeTm(offer)) {
            return Component.translatable(KEY + "move_disc", MerchantTechnicalMachines.moveName(offer.previewSummary()));
        }
        if (isRandomPokemon(offer)) {
            return Component.translatable(KEY + "pool." + offer.previewSummary());
        }
        if (isDirectPokemon(offer)) {
            return Component.translatable(KEY + "direct_pokemon", prettyId(offer.previewSummary()));
        }
        return itemName(offer.rewardItemId(), offer.rewardQuantity());
    }

    private static Component price(OfferView offer) {
        return isBarter(offer) ? itemName(offer.costItemId(), offer.costQuantity())
                : Component.translatable(KEY + "price_cd", Long.toString(offer.priceCd()));
    }

    private static Component itemName(String id, int count) {
        ItemStack stack = item(id);
        String nameKey = KEY + "product." + id.replace(':', '.');
        Component name;
        if (I18n.exists(nameKey)) {
            name = Component.translatable(nameKey);
        } else {
            name = stack.isEmpty() ? Component.literal(prettyItemFallback(id)) : stack.getHoverName();
        }
        return count > 1 ? Component.translatable(KEY + "quantity", count, name) : name;
    }

    private static String prettyItemFallback(String id) {
        int colon = id.indexOf(':');
        String path = colon >= 0 ? id.substring(colon + 1) : id;
        if (path.startsWith("tm_")) {
            return "TM " + prettyId(path.substring(3));
        }
        return prettyId(path);
    }

    private static String prettyId(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String[] parts = raw.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    private static ItemStack item(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key)
                ? new ItemStack(BuiltInRegistries.ITEM.get(key)) : ItemStack.EMPTY;
    }

    private static String categoryKey(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("_$", "");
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
