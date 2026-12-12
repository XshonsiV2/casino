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
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public final class RoyaleMerchantScreen extends Screen {
    private static final String KEY = "screen.cobbleroyale.merchant.";
    private static final String ALL = "all";
    private static final int GOLD = 0xFFE7C87B;
    private static final int CREAM = 0xFFF9EBD2;
    private static final int MUTED = 0xFFBEB0C3;
    private static final int ROW_HEIGHT = 22;
    private static final List<String> RARITIES = List.of("common", "uncommon", "rare", "epic", "legendary", "exclusive");
    private static final Set<String> REGIONAL_FORMS = Set.of("alolan", "galarian", "hisuian", "paldean");
    private static final String PIN_PREFIX = "cobbleroyale:royale_pin_";
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}");

    private static final ResourceLocation ICON_TM_ATTACK = CobbleRoyale.id("textures/gui/merchant/icon_tm_attack.png");
    private static final ResourceLocation ICON_TM_STATUS = CobbleRoyale.id("textures/gui/merchant/icon_tm_status.png");
    private static final ResourceLocation ICON_CURRY = CobbleRoyale.id("textures/gui/merchant/icon_curry.png");
    private static final ResourceLocation ICON_SANDWICH = CobbleRoyale.id("textures/gui/merchant/icon_sandwich.png");
    private static final ResourceLocation ICON_DESSERT = CobbleRoyale.id("textures/gui/merchant/icon_dessert.png");

    private record PreviewMon(String speciesId, Component displayName, Set<String> aspects) {}
    private static final Map<String, List<PreviewMon>> POOL_PREVIEW_CACHE = new ConcurrentHashMap<>();

    private SnapshotPayload snapshot;
    private List<String> rarityOptions = List.of(ALL);
    private List<OfferView> offers = List.of();
    private final Map<String, ItemStack> offerIcons = new HashMap<>();
    private final Map<String, Component> offerNames = new HashMap<>();
    private final Map<String, PreviewMon> fixedPreviews = new HashMap<>();
    private String rarityFilter = ALL;
    private String query = "";
    private long snapshotNanos;
    private long remainingMillisAtSnapshot;
    private long countdownSeconds = -1;
    private Component countdown = Component.empty();
    private int selection;
    private int scroll;
    private int rows = 1;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int listWidth;
    private int listTop;
    private EditBox search;
    private Button rarityButton;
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
        syncClock(snapshot);
        rebuildOffers(null);
        for (int index = 0; index < offers.size(); index++) {
            if (offers.get(index).active()) {
                selection = index;
                return;
            }
        }
    }

    public boolean matches(int entityId) {
        return snapshot.merchantEntityId() == entityId;
    }

    public void acceptSnapshot(SnapshotPayload next) {
        OfferView current = selected();
        boolean newCycle = next.cycleId() != snapshot.cycleId();
        snapshot = next;
        syncClock(next);
        offerIcons.clear();
        offerNames.clear();
        fixedPreviews.clear();
        rebuildOffers(current == null ? null : current.offerId());
        if (newCycle) {
            waiting = false;
            revealSelection();
        }
        if (newCycle || confirming != null && (!confirming.equals(selected()) || !next.purchaseToken().equals(confirmingToken))) {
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
        listTop = top + 84;
        rows = Math.max(1, (panelHeight - 109) / ROW_HEIGHT);
        int rarityWidth = Math.min(88, listWidth / 2);
        Component searchLabel = Component.translatable(KEY + "search");
        search = addRenderableWidget(new EditBox(font, left + 10, top + 61, listWidth - rarityWidth - 3, 18, searchLabel));
        search.setHint(searchLabel);
        search.setTextColor(CREAM);
        search.setMaxLength(56);
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            clearConfirmation();
            rebuildOffers(null);
            refreshButtons();
        });
        rarityButton = addRenderableWidget(Button.builder(Component.empty(), button -> cycleRarity())
                .bounds(left + 10 + listWidth - rarityWidth, top + 61, rarityWidth, 18).build());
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
        if (updateCountdown() && countdownSeconds == 0) {
            clearConfirmation();
            refreshButtons();
        }
        if (noticeTicks > 0) {
            noticeTicks--;
        }
    }

    private void rebuildOffers(String keepId) {
        List<String> availableRarities = new ArrayList<>(RARITIES.size() + 1);
        availableRarities.add(ALL);
        for (String rarity : RARITIES) {
            if (snapshot.offers().stream().anyMatch(offer -> rarity.equals(offer.rarity()))) {
                availableRarities.add(rarity);
            }
        }
        rarityOptions = List.copyOf(availableRarities);
        if (!rarityOptions.contains(rarityFilter)) {
            rarityFilter = ALL;
        }
        String normalizedQuery = normalize(query.trim());
        offers = snapshot.offers().stream()
                .filter(offer -> ALL.equals(rarityFilter) || rarityFilter.equals(offer.rarity()))
                .filter(offer -> normalizedQuery.isEmpty() || normalize(offerName(offer).getString()).contains(normalizedQuery))
                .toList();
        if (keepId == null) {
            selection = 0;
            scroll = 0;
        }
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

    private void cycleRarity() {
        rarityFilter = rarityOptions.get((rarityOptions.indexOf(rarityFilter) + 1) % rarityOptions.size());
        clearConfirmation();
        rebuildOffers(null);
        refreshButtons();
    }

    private static String normalize(String text) {
        return ACCENTS.matcher(Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)).replaceAll("");
    }

    private void syncClock(SnapshotPayload next) {
        snapshotNanos = System.nanoTime();
        remainingMillisAtSnapshot = next.nextRenewalEpochMs() > next.serverNowEpochMs() && next.serverNowEpochMs() >= 0
                ? next.nextRenewalEpochMs() - next.serverNowEpochMs() : 0;
        updateCountdown();
    }

    private boolean updateCountdown() {
        if (snapshot.nextRenewalEpochMs() <= 0) {
            return false;
        }
        long remainingMs = Math.max(0, remainingMillisAtSnapshot - (System.nanoTime() - snapshotNanos) / 1_000_000);
        long seconds = Math.ceilDiv(remainingMs, 1_000);
        if (countdownSeconds == seconds) {
            return false;
        }
        countdownSeconds = seconds;
        countdown = Component.translatable(KEY + "renewal",
                String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60));
        return true;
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
        if (offer == null || !offer.active() || waiting || countdownSeconds == 0
                || !ClientPlayNetworking.canSend(PurchaseRequestPayload.TYPE)) {
            return;
        }
        if (confirming == null) {
            confirming = offer;
            confirmingToken = snapshot.purchaseToken();
            noticeTicks = 0;
        } else {
            ClientPlayNetworking.send(new PurchaseRequestPayload(snapshot.merchantEntityId(), offer.offerId(),
                    snapshot.catalogVersion(), confirmingToken, UUID.randomUUID().toString(), snapshot.cycleId()));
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
        rarityButton.active = rarityOptions.size() > 2 || !ALL.equals(rarityFilter);
        Component selectedRarity = rarityName(rarityFilter);
        rarityButton.setMessage(Component.literal(fit(selectedRarity.getString(), rarityButton.getWidth() - 8)));
        rarityButton.setTooltip(Tooltip.create(Component.translatable(KEY + "filter_rarity", selectedRarity)));
        upButton.active = scroll > 0;
        downButton.active = scroll < maxScroll();
        actionButton.active = offer != null && offer.active() && !waiting && countdownSeconds != 0;
        String label = waiting ? "pending" : countdownSeconds == 0 ? "renewing" : confirming != null ? "confirm"
                : offer != null && offer.soldOut() ? "status.sold_out" : offer == null || !offer.active() ? "locked"
                : isBarter(offer) ? "trade" : "buy";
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
                setFocused(null);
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
        if (!search.isFocused() && !offers.isEmpty() && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN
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
        int balanceWidth = panelWidth - 42;
        if (countdownSeconds >= 0) {
            int clockWidth = Math.min(font.width(countdown), (panelWidth - 49) / 2);
            int clockX = right - 32 - clockWidth;
            line(g, countdown, clockX, top + 21, clockWidth, countdownSeconds == 0 ? CREAM : MUTED);
            balanceWidth = clockX - left - 16;
        }
        line(g, Component.translatable(KEY + "balance", snapshot.balanceText()), left + 10, top + 21,
                balanceWidth, GOLD);

        int specialtyX = left + 10;
        int specialtyY = top + 40;
        g.fill(specialtyX, specialtyY, specialtyX + listWidth, specialtyY + 18, 0xFF392B3B);
        g.fill(specialtyX, specialtyY, specialtyX + 3, specialtyY + 18, accent);
        line(g, Component.translatable(KEY + "category.specialty_" + snapshot.roleKey()), specialtyX + 8,
                specialtyY + 5, listWidth - 14, CREAM);
        if (mouseX >= specialtyX && mouseX < specialtyX + listWidth && mouseY >= specialtyY && mouseY < specialtyY + 18) {
            g.renderTooltip(font, font.split(Component.translatable(KEY + "specialty." + snapshot.roleKey()), 180),
                    mouseX, mouseY);
        }

        if (offers.isEmpty() && !snapshot.offers().isEmpty()) {
            line(g, Component.translatable(KEY + "no_matches"), specialtyX + 4, listTop + 4, listWidth - 8, MUTED);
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
            int priceWidth = listWidth - 28;
            if (offer.soldOut()) {
                Component sold = Component.translatable(KEY + "status.sold_out");
                int soldWidth = Math.min(font.width(sold), priceWidth / 2);
                line(g, sold, x + listWidth - 5 - soldWidth, y + 11, soldWidth, 0xFFFFAEAB);
                priceWidth -= soldWidth + 5;
            }
            line(g, price(offer), x + 23, y + 11, priceWidth, offer.active() ? GOLD : MUTED);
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
        int textWidth = detailWidth - 12;
        g.fill(x, y, right, bottom, 0xFF524054);
        g.fill(x + 1, y + 1, right - 1, bottom - 1, 0xFF231929);
        if (offer == null) {
            line(g, Component.translatable(KEY + "empty"), x + 6, y + 8, detailWidth - 12, MUTED);
            return;
        }
        renderOfferIcon(g, offer, x + 6, y + 8);
        Component name = offerName(offer);
        line(g, name, x + 26, y + 12, detailWidth - 32, CREAM);
        line(g, price(offer), x + 6, y + 30, textWidth, GOLD);
        Component stock = Component.translatable(KEY + "stock", offer.remainingStock(), offer.maxStock());
        Component rarity = rarityName(offer.rarity());
        int rarityWidth = font.width(rarity);
        boolean sharedLine = font.width(stock) + rarityWidth + 8 <= textWidth;
        line(g, stock, x + 6, y + 43, textWidth, MUTED);
        line(g, rarity, sharedLine ? right - 6 - rarityWidth : x + 6, sharedLine ? y + 43 : y + 54,
                textWidth, rarityColor(offer.rarity()));
        Component availability = offer.soldOut()
                ? Component.translatable(KEY + "status.sold_out")
                : Component.translatable(offer.statusTranslationKey(), offer.previewSummary());
        int textY = y + (sharedLine ? 56 : 66);
        for (var part : font.split(availability, textWidth)) {
            if (textY + 9 >= actionButton.getY()) {
                break;
            }
            g.drawString(font, part, x + 6, textY, offer.active() ? 0xFF94E8AB : 0xFFFFAEAB, false);
            textY += 10;
        }
        int previewBottom = actionButton.getY() - 3;
        int previewHeight = previewBottom - textY;
        if (previewHeight >= 28 && (previewHeight < 44
                || !renderPokemonShowcase(g, offer, x + 6, textY + 2, right - 6, previewBottom, tickDelta))) {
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
            header = preview.displayName();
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
            return fixedPreviews.computeIfAbsent(offer.offerId(), ignored -> pokemonPreview(offer.previewSummary()));
        }
        if (offer.rewardItemId().startsWith(PIN_PREFIX)) {
            String species = offer.rewardItemId().substring(PIN_PREFIX.length());
            return fixedPreviews.computeIfAbsent(offer.offerId(), ignored -> pokemonPreview(species));
        }
        return null;
    }

    private static PreviewMon pokemonPreview(String rawId) {
        String properties = PokemonRewardCatalog.toExplicitPropertiesString(rawId);
        if (properties.isBlank()) {
            return null;
        }
        String[] tokens = properties.split("\\s+");
        var species = PokemonSpecies.INSTANCE.getByName(tokens[0]);
        if (species == null) {
            return null;
        }
        Component displayName = species.getTranslatedName();
        Set<String> aspects = new LinkedHashSet<>();
        for (int i = 1; i < tokens.length; i++) {
            String token = tokens[i];
            if (REGIONAL_FORMS.contains(token)) {
                boolean validAspect = species.getForms().stream().anyMatch(form ->
                        form.getAspects().contains(token) || form.getName().toLowerCase(Locale.ROOT).contains(token));
                if (!validAspect) {
                    return null;
                }
                aspects.add(token);
                displayName = Component.translatable(KEY + "pokemon_form." + token, displayName);
            } else if (token.startsWith("gender=")) {
                aspects.add(token.substring("gender=".length()));
            }
        }
        return new PreviewMon(tokens[0], displayName, Set.copyOf(aspects));
    }

    private static List<PreviewMon> poolPreviewList(String pool) {
        return POOL_PREVIEW_CACHE.computeIfAbsent(pool, p -> {
            List<PreviewMon> list = new ArrayList<>();
            for (PokemonRewardCatalog.RawEntry raw : PokemonRewardCatalog.get().entriesInPool(p)) {
                PreviewMon preview = pokemonPreview(raw.rawPokemonId());
                if (preview != null) {
                    list.add(preview);
                }
            }
            return List.copyOf(list);
        });
    }

    private void renderOfferIcon(GuiGraphics g, OfferView offer, int x, int y) {
        ItemStack stack = offerIcons.computeIfAbsent(offer.offerId(), id -> isNativeTm(offer)
                ? MerchantTechnicalMachines.stack(offer.previewSummary(), 1) : item(offer.rewardItemId()));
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

    private Component offerName(OfferView offer) {
        return offerNames.computeIfAbsent(offer.offerId(), ignored -> resolveOfferName(offer));
    }

    private Component resolveOfferName(OfferView offer) {
        if (isNativeTm(offer)) {
            return Component.translatable(KEY + "move_disc", MerchantTechnicalMachines.moveName(offer.previewSummary()));
        }
        if (isRandomPokemon(offer)) {
            return Component.translatable(KEY + "pool." + offer.previewSummary());
        }
        if (isDirectPokemon(offer)) {
            PreviewMon preview = resolveShowcaseMon(offer);
            return Component.translatable(KEY + "direct_pokemon",
                    preview == null ? Component.literal(prettyId(offer.previewSummary())) : preview.displayName());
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

    private static Component rarityName(String rarity) {
        return Component.translatable(KEY + "rarity." + rarity);
    }

    private static int rarityColor(String rarity) {
        return switch (rarity) {
            case "uncommon" -> 0xFF94E8AB;
            case "rare" -> 0xFF9BD3FF;
            case "epic" -> 0xFFDCB2FF;
            case "legendary" -> GOLD;
            case "exclusive" -> 0xFFFFB0DB;
            default -> MUTED;
        };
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
