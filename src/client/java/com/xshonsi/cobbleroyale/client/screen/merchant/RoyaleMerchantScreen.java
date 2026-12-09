package com.xshonsi.cobbleroyale.client.screen.merchant;

import com.xshonsi.cobbleroyale.merchant.MerchantNetworking;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Luxury Casinomon Royale merchant screen.
 * Strictly read-only presentation of server-authoritative SnapshotPayload:
 * - Zero client economy calls
 * - Never renders locked/blocked offers as active
 * - Displays category, price/cost, server balance, stock, preview, and real error/status states
 */
public final class RoyaleMerchantScreen extends Screen {
    private static final int PANEL_W = 376;
    private static final int PANEL_H = 232;
    private static final int VISIBLE_ROWS = 6;
    private static final int ROW_H = 22;

    private SnapshotPayload snapshot;
    private List<String> categories = List.of("ALL");
    private String selectedCategory = "ALL";
    private int scrollOffset = 0;
    private int selectedOfferIndex = 0;
    private Component noticeComponent = Component.empty();
    private boolean noticeSuccess = true;
    private Button actionButton;
    private Button scrollUpButton;
    private Button scrollDownButton;

    public RoyaleMerchantScreen(SnapshotPayload snapshot) {
        super(Component.translatable("screen.cobbleroyale.merchant.title",
                Component.translatable(snapshot.villagerTranslationKey())));
        this.snapshot = snapshot;
        rebuildCategories();
        selectFirstActiveOffer();
    }

    private void selectFirstActiveOffer() {
        List<OfferView> list = filteredOffers();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).active()) {
                selectedOfferIndex = i;
                scrollOffset = Math.max(0, Math.min(Math.max(0, list.size() - VISIBLE_ROWS), i));
                return;
            }
        }
        for (int i = 0; i < list.size(); i++) {
            if ("GACHA_POKEMON".equals(list.get(i).tradeClass())) {
                selectedOfferIndex = i;
                scrollOffset = Math.max(0, Math.min(Math.max(0, list.size() - VISIBLE_ROWS), i));
                return;
            }
        }
        selectedOfferIndex = list.isEmpty() ? -1 : 0;
        scrollOffset = 0;
    }

    public boolean matches(int entityId) {
        return snapshot != null && snapshot.merchantEntityId() == entityId;
    }

    public void acceptSnapshot(SnapshotPayload next) {
        this.snapshot = next;
        rebuildCategories();
        clampSelection();
        refreshButtons();
    }

    public void showNotice(NoticePayload notice) {
        this.noticeSuccess = notice.success();
        if (!notice.arg2().isEmpty()) {
            this.noticeComponent = Component.translatable(notice.translationKey(), notice.arg1(), notice.arg2());
        } else if (!notice.arg1().isEmpty()) {
            this.noticeComponent = Component.translatable(notice.translationKey(), notice.arg1());
        } else {
            this.noticeComponent = Component.translatable(notice.translationKey());
        }
    }

    private void rebuildCategories() {
        Set<String> cats = new LinkedHashSet<>();
        cats.add("ALL");
        for (OfferView o : snapshot.offers()) {
            cats.add(o.category());
        }
        this.categories = new ArrayList<>(cats);
        if (!this.categories.contains(selectedCategory)) {
            this.selectedCategory = "ALL";
        }
    }

    private List<OfferView> filteredOffers() {
        if ("ALL".equals(selectedCategory)) {
            return snapshot.offers();
        }
        return snapshot.offers().stream().filter(o -> selectedCategory.equals(o.category())).toList();
    }

    private void clampSelection() {
        List<OfferView> list = filteredOffers();
        if (list.isEmpty()) {
            selectedOfferIndex = -1;
            scrollOffset = 0;
        } else {
            selectedOfferIndex = Math.max(0, Math.min(list.size() - 1, selectedOfferIndex));
            scrollOffset = Math.max(0, Math.min(Math.max(0, list.size() - VISIBLE_ROWS), scrollOffset));
        }
    }

    @Override
    protected void init() {
        int left = (width - PANEL_W) / 2;
        int top = (height - PANEL_H) / 2;

        // Category tabs (up to 4 compact tabs)
        int cx = left + 10;
        int cy = top + 34;
        for (int i = 0; i < Math.min(categories.size(), 4); i++) {
            final String cat = categories.get(i);
            int btnW = Math.min(86, (PANEL_W - 28) / Math.min(categories.size(), 4) - 4);
            addRenderableWidget(Button.builder(Component.literal(truncate(cat, 11)), b -> {
                selectedCategory = cat;
                selectedOfferIndex = 0;
                scrollOffset = 0;
                refreshButtons();
            }).bounds(cx, cy, btnW, 18).build());
            cx += btnW + 4;
        }

        scrollUpButton = addRenderableWidget(Button.builder(Component.literal("^"), b -> {
            scrollOffset = Math.max(0, scrollOffset - 1);
            refreshButtons();
        }).bounds(left + 216, top + 58, 16, 18).build());

        scrollDownButton = addRenderableWidget(Button.builder(Component.literal("v"), b -> {
            int maxScroll = Math.max(0, filteredOffers().size() - VISIBLE_ROWS);
            scrollOffset = Math.min(maxScroll, scrollOffset + 1);
            refreshButtons();
        }).bounds(left + 216, top + 58 + (VISIBLE_ROWS * ROW_H) - 18, 16, 18).build());

        actionButton = addRenderableWidget(Button.builder(Component.translatable("screen.cobbleroyale.merchant.locked"), b -> {
            OfferView selected = currentOffer();
            if (selected != null && selected.active()) {
                ClientPlayNetworking.send(new PurchaseRequestPayload(
                        snapshot.merchantEntityId(),
                        selected.offerId(),
                        snapshot.catalogVersion(),
                        snapshot.purchaseToken(),
                        UUID.randomUUID().toString()));
            }
        }).bounds(left + 242, top + 178, 122, 20).build());

        addRenderableWidget(Button.builder(Component.literal("X"), b -> onClose())
                .bounds(left + PANEL_W - 24, top + 7, 18, 16).build());

        clampSelection();
        refreshButtons();
    }

    private OfferView currentOffer() {
        List<OfferView> list = filteredOffers();
        if (selectedOfferIndex < 0 || selectedOfferIndex >= list.size()) {
            return null;
        }
        return list.get(selectedOfferIndex);
    }

    private void refreshButtons() {
        if (actionButton == null) return;
        OfferView selected = currentOffer();
        if (selected == null || !selected.active()) {
            actionButton.active = false;
            actionButton.setMessage(Component.translatable("screen.cobbleroyale.merchant.locked"));
        } else {
            actionButton.active = true;
            String key = "ITEM_FOR_ITEM".equals(selected.tradeClass())
                    ? "screen.cobbleroyale.merchant.trade"
                    : "screen.cobbleroyale.merchant.buy";
            actionButton.setMessage(Component.translatable(key));
        }
        int maxScroll = Math.max(0, filteredOffers().size() - VISIBLE_ROWS);
        if (scrollUpButton != null) scrollUpButton.active = scrollOffset > 0;
        if (scrollDownButton != null) scrollDownButton.active = scrollOffset < maxScroll;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int left = (width - PANEL_W) / 2;
        int top = (height - PANEL_H) / 2;
        int listX = left + 10;
        int listY = top + 58;
        int listW = 202;
        List<OfferView> offers = filteredOffers();
        for (int row = 0; row < VISIBLE_ROWS; row++) {
            int idx = scrollOffset + row;
            if (idx >= offers.size()) break;
            int ry = listY + row * ROW_H;
            if (mouseX >= listX && mouseX <= listX + listW && mouseY >= ry && mouseY < ry + ROW_H - 2) {
                selectedOfferIndex = idx;
                refreshButtons();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxScroll = Math.max(0, filteredOffers().size() - VISIBLE_ROWS);
        if (scrollY < 0) {
            scrollOffset = Math.min(maxScroll, scrollOffset + 1);
            refreshButtons();
            return true;
        } else if (scrollY > 0) {
            scrollOffset = Math.max(0, scrollOffset - 1);
            refreshButtons();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Clean dark scrim (overrides Minecraft 1.21.1 menu blur so panel text & Cobblemon icons stay razor-sharp)
        renderTransparentBackground(g);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int left = (width - PANEL_W) / 2;
        int top = (height - PANEL_H) / 2;
        int accent = 0xFF000000 | (snapshot.accentColor() & 0xFFFFFF);

        // Luxury Royale dark walnut panel + aged gold border + role accent header bar
        g.fill(left - 2, top - 2, left + PANEL_W + 2, top + PANEL_H + 2, 0xFFE5BF5E);
        g.fill(left, top, left + PANEL_W, top + PANEL_H, 0xF5191220);
        g.fill(left, top, left + PANEL_W, top + 28, accent);
        g.fill(left, top + 28, left + PANEL_W, top + 29, 0xFFE5BF5E);

        // Title & server-authoritative balance
        g.drawString(font, title, left + 10, top + 9, 0xFFFDF2D0, true);
        Component bal = Component.translatable("screen.cobbleroyale.merchant.balance", snapshot.balanceText());
        int balW = font.width(bal);
        g.drawString(font, bal, left + PANEL_W - 30 - balW, top + 9, 0xFFFFE082, true);

        // Left offer list
        int listX = left + 10;
        int listY = top + 58;
        int listW = 202;
        List<OfferView> offers = filteredOffers();
        for (int row = 0; row < VISIBLE_ROWS; row++) {
            int idx = scrollOffset + row;
            if (idx >= offers.size()) break;
            OfferView o = offers.get(idx);
            int ry = listY + row * ROW_H;
            boolean sel = idx == selectedOfferIndex;
            int bg = sel ? 0xFF3A2848 : (o.active() ? 0xFF231D2D : 0xFF1D1724);
            int border = sel ? 0xFFE5BF5E : (o.active() ? 0xFF42A86C : 0xFF4E3D52);
            g.fill(listX, ry, listX + listW, ry + ROW_H - 2, border);
            g.fill(listX + 1, ry + 1, listX + listW - 1, ry + ROW_H - 3, bg);

            ItemStack icon = resolveIcon(o.rewardItemId(), o.tradeClass());
            g.renderFakeItem(icon, listX + 3, ry + 2);
            String label = truncate(shortItemLabel(o.rewardItemId(), o.rewardQuantity()), 17);
            int txtCol = o.active() ? 0xFFF4EFE4 : 0xFFA59AA8;
            g.drawString(font, label, listX + 22, ry + 6, txtCol, false);

            String costTag = "ITEM_FOR_ITEM".equals(o.tradeClass())
                    ? (o.costQuantity() + "x " + shortPath(o.costItemId()))
                    : (formatCompactCd(o.priceCd()) + " CD");
            int tagCol = o.active() ? 0xFF8EF0AE : 0xFFE59A9A;
            int cw = font.width(costTag);
            g.drawString(font, costTag, listX + listW - 4 - cw, ry + 6, tagCol, false);
        }

        // Right detail / preview pane
        int detX = left + 238;
        int detY = top + 58;
        int detW = 130;
        int detH = 144;
        g.fill(detX, detY, detX + detW, detY + detH, 0xFF3E304B);
        g.fill(detX + 1, detY + 1, detX + detW - 1, detY + detH - 1, 0xFF1D1626);

        OfferView cur = currentOffer();
        if (cur != null) {
            ItemStack icon = resolveIcon(cur.rewardItemId(), cur.tradeClass());
            g.renderFakeItem(icon, detX + 6, detY + 6);
            g.drawString(font, truncate(shortItemLabel(cur.rewardItemId(), cur.rewardQuantity()), 16),
                    detX + 26, detY + 10, 0xFFFCEBC0, true);
            g.drawString(font, truncate(cur.category() + " · " + cur.tradeClass(), 20), detX + 6, detY + 28, 0xFFB8AFC4, false);
            g.drawString(font, Component.translatable("screen.cobbleroyale.merchant.stock",
                    Integer.toString(cur.remainingStock()), Integer.toString(cur.maxStock())),
                    detX + 6, detY + 40, 0xFFD9D0E3, false);

            int badgeCol = cur.active() ? 0xFF56D68B : 0xFFE87A7A;
            String badge = cur.active() ? "ACTIVE" : "LOCKED / PREVIEW";
            g.drawString(font, badge, detX + 6, detY + 53, badgeCol, true);
            int maxTextY = detY + 112;
            int textY = detY + 64;
            int wrapW = detW - 12;
            for (var line : font.split(Component.literal(cur.statusReason()), wrapW)) {
                if (textY + 9 > maxTextY) break;
                g.drawString(font, line, detX + 6, textY, 0xFFD0C4DC, false);
                textY += 9;
            }
            textY += 3;
            for (var line : font.split(Component.literal(cur.previewSummary()), wrapW)) {
                if (textY + 9 > maxTextY) break;
                g.drawString(font, line, detX + 6, textY, 0xFF9EDAE6, false);
                textY += 9;
            }
        }

        // Bottom notice bar
        g.fill(left + 10, top + PANEL_H - 22, left + PANEL_W - 10, top + PANEL_H - 6, 0xFF120D18);
        if (!noticeComponent.getString().isEmpty()) {
            g.drawString(font, noticeComponent, left + 14, top + PANEL_H - 18,
                    noticeSuccess ? 0xFF88F5A8 : 0xFFFF8F8F, false);
        }

        // Render buttons on top of the panel
        for (var child : this.children()) {
            if (child instanceof net.minecraft.client.gui.components.Renderable r) {
                r.render(g, mouseX, mouseY, partialTick);
            }
        }
    }

    @Override
    public void onClose() {
        if (snapshot != null && ClientPlayNetworking.canSend(ClosePayload.TYPE)) {
            ClientPlayNetworking.send(new ClosePayload(snapshot.merchantEntityId()));
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static ItemStack resolveIcon(String itemId, String tradeClass) {
        ResourceLocation rl = ResourceLocation.tryParse(itemId);
        if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
            Item item = BuiltInRegistries.ITEM.get(rl);
            if (item != Items.AIR) {
                return new ItemStack(item);
            }
        }
        return switch (tradeClass) {
            case "GACHA_POKEMON", "DIRECT_TRADE_POKEMON" -> new ItemStack(Items.NETHER_STAR);
            case "ITEM_GACHA" -> new ItemStack(Items.CHEST);
            default -> new ItemStack(Items.GOLD_INGOT);
        };
    }

    private static String shortPath(String id) {
        int i = id.indexOf(':');
        return (i >= 0 ? id.substring(i + 1) : id).replace('_', ' ');
    }

    private static String shortItemLabel(String id, int qty) {
        String base = shortPath(id);
        return qty > 1 ? qty + "x " + base : base;
    }

    private static String formatCompactCd(long v) {
        if (v >= 1_000_000L) return (v / 1_000_000L) + "M";
        if (v >= 1_000L) return (v / 1_000L) + "k";
        return Long.toString(v);
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, Math.max(0, max - 1)) + "…";
    }
}
