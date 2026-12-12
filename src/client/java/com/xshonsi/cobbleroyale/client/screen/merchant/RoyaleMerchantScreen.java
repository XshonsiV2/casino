package com.xshonsi.cobbleroyale.client.screen.merchant;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.client.ui.animation.UiMotion;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleButton;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleChrome;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.ClosePayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.NoticePayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.OfferView;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.PurchaseRequestPayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.SnapshotPayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.SpeciesOdds;
import com.xshonsi.cobbleroyale.merchant.MerchantTechnicalMachines;
import com.xshonsi.cobbleroyale.merchant.PokemonRewardCatalog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.math.BigInteger;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class RoyaleMerchantScreen extends Screen {
    private static final String KEY = "screen.cobbleroyale.merchant.";
    private static final int GOLD = RoyalePalette.BRIGHT_GOLD;
    private static final int CREAM = RoyalePalette.IVORY;
    private static final int MUTED = RoyalePalette.TEXT_MUTED;
    private static final int CARD_COUNT = MerchantGridLayout.CAPACITY;
    private static final int COLUMN_COUNT = MerchantGridLayout.COLUMNS;
    private static final int ODDS_ROW_HEIGHT = 13;
    private static final Set<String> REGIONAL_FORMS = Set.of("alolan", "galarian", "hisuian", "paldean");
    private static final String PIN_PREFIX = "cobbleroyale:royale_pin_";

    private static final ResourceLocation ICON_TM_ATTACK = CobbleRoyale.id("textures/gui/merchant/icon_tm_attack.png");
    private static final ResourceLocation ICON_TM_STATUS = CobbleRoyale.id("textures/gui/merchant/icon_tm_status.png");
    private static final ResourceLocation ICON_CURRY = CobbleRoyale.id("textures/gui/merchant/icon_curry.png");
    private static final ResourceLocation ICON_SANDWICH = CobbleRoyale.id("textures/gui/merchant/icon_sandwich.png");
    private static final ResourceLocation ICON_DESSERT = CobbleRoyale.id("textures/gui/merchant/icon_dessert.png");
    private static final ItemStack FALLBACK_ICON = new ItemStack(Items.GOLD_INGOT);

    private record PreviewMon(String speciesId, Component displayName, Set<String> aspects) {}
    private record OddsRow(String variant, Component name, String chance, int weight, int totalWeight) {}

    private SnapshotPayload snapshot;
    private List<OfferView> offers;
    private final Map<String, ItemStack> offerIcons = new HashMap<>();
    private final Map<String, Component> offerNames = new HashMap<>();
    private final Map<String, PreviewMon> previews = new HashMap<>();
    private final List<OfferCard> cards = new ArrayList<>(CARD_COUNT);
    private final UiMotion motion = new UiMotion();
    private final MerchantPokemonPortrait portrait = new MerchantPokemonPortrait();
    private Locale locale = Locale.US;
    private long snapshotNanos;
    private long remainingMillisAtSnapshot;
    private long countdownSeconds = -1;
    private Component countdown = Component.empty();
    private Component balance = Component.empty();
    private int selection;
    private UiRect frame;
    private UiRect showcase;
    private UiRect portraitFrame;
    private UiRect oddsArea;
    private int gridWidth;
    private Button actionButton;
    private Button oddsButton;
    private Button oddsUp;
    private Button oddsDown;
    private OfferView confirming;
    private String confirmingToken;
    private boolean waiting;
    private boolean oddsOpen;
    private boolean draggingPortrait;
    private int oddsScroll;
    private String exampleVariant;
    private List<OddsRow> oddsRows = List.of();
    private int noticeTicks;
    private Component notice = Component.empty();
    private int noticeColor = CREAM;

    public RoyaleMerchantScreen(SnapshotPayload snapshot) {
        super(Component.translatable(snapshot.villagerTranslationKey()));
        this.snapshot = snapshot;
        offers = visibleOffers(snapshot);
        selectPreferred(null);
        syncClock(snapshot);
    }

    private static List<OfferView> visibleOffers(SnapshotPayload value) {
        return value.offers().stream().limit(CARD_COUNT).toList();
    }

    public boolean matches(int entityId) {
        return snapshot.merchantEntityId() == entityId;
    }

    public void acceptSnapshot(SnapshotPayload next) {
        OfferView oldSelection = selected();
        boolean newCycle = next.cycleId() != snapshot.cycleId();
        boolean selectionStillExists = oldSelection != null
                && next.offers().stream().anyMatch(offer -> offer.offerId().equals(oldSelection.offerId()));
        snapshot = next;
        offers = visibleOffers(next);
        syncClock(next);
        selectPreferred(selectionStillExists ? oldSelection.offerId() : null);
        if (newCycle) {
            waiting = false;
            offerIcons.clear();
            offerNames.clear();
            previews.clear();
        }
        if (newCycle || !selectionStillExists) {
            resetDetails();
        }
        if (newCycle || confirming != null && (!confirming.equals(selected()) || !next.purchaseToken().equals(confirmingToken))) {
            clearConfirmation();
        }
        refreshWidgets();
    }

    private void selectPreferred(String previousId) {
        selection = 0;
        for (int i = 0; i < offers.size(); i++) {
            if (offers.get(i).offerId().equals(previousId)) {
                selection = i;
                return;
            }
        }
        for (int i = 0; i < offers.size(); i++) {
            if (offers.get(i).active()) {
                selection = i;
                return;
            }
        }
    }

    public void showNotice(NoticePayload reply) {
        waiting = false;
        notice = Component.translatable(reply.translationKey(), reply.arg1(), reply.arg2());
        noticeColor = reply.success() ? 0xFF94E8AB : 0xFFFFAEAB;
        if (reply.success()) {
            motion.triggerBannerPulse();
        }
        noticeTicks = 140;
        refreshWidgets();
    }

    @Override
    protected void init() {
        locale = MoneyFormat.localeForMinecraftCode(minecraft.getLanguageManager().getSelected());
        var layout = MerchantGridLayout.fit(width, height);
        frame = layout.frame();
        showcase = layout.showcase();
        gridWidth = layout.gridWidth();
        cards.clear();
        for (int i = 0; i < CARD_COUNT; i++) {
            UiRect box = layout.card(i);
            cards.add(addRenderableWidget(new OfferCard(i, box.x(), box.y(), box.width(), box.height())));
        }

        int buttonsX = showcase.x() + 6;
        int buttonsWidth = showcase.width() - 12;
        int buyY = showcase.bottom() - 25;
        actionButton = addRenderableWidget(new RoyaleButton(buttonsX, buyY, buttonsWidth, 18,
                Component.empty(), button -> confirmOrBuy(), 0xFF765321, null, motion));
        oddsButton = addRenderableWidget(new RoyaleButton(buttonsX, buyY - 20, buttonsWidth, 16,
                Component.translatable(KEY + "odds"), button -> toggleOdds(), 0xFF2D3650, null, motion));
        oddsButton.setTooltip(Tooltip.create(Component.translatable(KEY + "odds_help")));
        oddsUp = addRenderableWidget(new RoyaleButton(showcase.right() - 41, buyY, 15, 18,
                Component.literal("▲"), button -> scrollOdds(-1), 0xFF2D3650, null, motion));
        oddsUp.setTooltip(Tooltip.create(Component.translatable(KEY + "odds_previous")));
        oddsDown = addRenderableWidget(new RoyaleButton(showcase.right() - 22, buyY, 15, 18,
                Component.literal("▼"), button -> scrollOdds(1), 0xFF2D3650, null, motion));
        oddsDown.setTooltip(Tooltip.create(Component.translatable(KEY + "odds_next")));
        addRenderableWidget(new RoyaleButton(frame.right() - 27, frame.y() + 9, 16, 16, Component.literal("×"),
                button -> onClose(), 0xFF493045, null, motion))
                .setTooltip(Tooltip.create(Component.translatable(KEY + "close")));
        oddsArea = new UiRect(showcase.x() + 6, showcase.y() + 22, buttonsWidth, oddsButton.getY() - showcase.y() - 25);
        refreshWidgets();
    }

    @Override
    public void tick() {
        portrait.tick();
        if (updateCountdown() && countdownSeconds == 0) {
            clearConfirmation();
            refreshWidgets();
        }
        if (noticeTicks > 0) {
            noticeTicks--;
        }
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
        if (offer == null || !offer.active() || waiting || countdownSeconds == 0 || oddsOpen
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
        refreshWidgets();
    }

    private void refreshWidgets() {
        if (actionButton == null) {
            return;
        }
        balance = Component.translatable(KEY + "balance", formatBalance());
        for (OfferCard card : cards) {
            card.sync();
        }
        OfferView offer = selected();
        oddsButton.visible = offer != null && isRandomPokemon(offer);
        oddsButton.active = oddsButton.visible && !offer.speciesOdds().isEmpty();
        oddsButton.setMessage(Component.translatable(KEY + (oddsOpen ? "back_preview" : "odds")));
        oddsUp.visible = oddsOpen;
        oddsDown.visible = oddsOpen;
        oddsUp.active = oddsScroll > 0;
        oddsDown.active = oddsScroll < maxOddsScroll();
        actionButton.visible = !oddsOpen;
        actionButton.active = offer != null && offer.active() && !waiting && countdownSeconds != 0;
        String label = waiting ? "pending" : countdownSeconds == 0 ? "renewing" : confirming != null ? "confirm"
                : offer != null && offer.soldOut() ? "status.sold_out" : offer == null || !offer.active() ? "locked"
                : isBarter(offer) ? "trade" : "buy";
        actionButton.setMessage(Component.translatable(KEY + label));
    }

    private String formatBalance() {
        BigInteger number = parseBalance();
        return number == null ? snapshot.balanceText() : MoneyFormat.exact(number, locale);
    }

    private BigInteger parseBalance() {
        try {
            return new BigInteger(snapshot.balanceText());
        } catch (NumberFormatException unknown) {
            return null;
        }
    }

    private void select(int index) {
        if (index < 0 || index >= offers.size()) {
            return;
        }
        if (selection != index) {
            selection = index;
            clearConfirmation();
            resetDetails();
            refreshWidgets();
        }
    }

    private void resetDetails() {
        oddsOpen = false;
        oddsScroll = 0;
        oddsRows = List.of();
        exampleVariant = null;
        portrait.resetView();
    }

    private void toggleOdds() {
        OfferView offer = selected();
        if (offer == null || offer.speciesOdds().isEmpty()) {
            return;
        }
        oddsOpen = !oddsOpen;
        clearConfirmation();
        if (oddsOpen) {
            NumberFormat percent = NumberFormat.getPercentInstance(locale);
            percent.setMaximumFractionDigits(2);
            oddsRows = offer.speciesOdds().stream().map(row -> {
                PreviewMon preview = preview(row.variant());
                Component label = preview == null ? Component.literal(prettyId(row.variant())) : preview.displayName();
                String chance = percent.format((double) row.weight() / row.totalWeight());
                return new OddsRow(row.variant(), label, chance, row.weight(), row.totalWeight());
            }).toList();
        }
        refreshWidgets();
    }

    private int visibleOddsRows() {
        return oddsArea == null ? 1 : Math.max(1, oddsArea.height() / ODDS_ROW_HEIGHT);
    }

    private int maxOddsScroll() {
        return Math.max(0, oddsRows.size() - visibleOddsRows());
    }

    private void scrollOdds(int delta) {
        oddsScroll = Math.clamp(oddsScroll + delta, 0, maxOddsScroll());
        refreshWidgets();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && oddsOpen && inside(oddsArea, mouseX, mouseY)) {
            int index = oddsScroll + (int) (mouseY - oddsArea.y()) / ODDS_ROW_HEIGHT;
            if (index < oddsRows.size()) {
                exampleVariant = oddsRows.get(index).variant();
                portrait.resetView();
                oddsOpen = false;
                refreshWidgets();
            }
            return true;
        }
        if (button == 0 && !oddsOpen && inside(portraitFrame, mouseX, mouseY)) {
            draggingPortrait = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (button == 0 && draggingPortrait) {
            portrait.rotate(dx, dy);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && draggingPortrait) {
            draggingPortrait = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (scrollY != 0 && oddsOpen && inside(oddsArea, x, y)) {
            scrollOdds(scrollY < 0 ? 1 : -1);
            return true;
        }
        if (scrollY != 0 && !oddsOpen && inside(portraitFrame, x, y)) {
            portrait.zoom(scrollY);
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    private static boolean inside(UiRect area, double x, double y) {
        return area != null && x >= area.x() && x < area.right() && y >= area.y() && y < area.bottom();
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE && oddsOpen) {
            toggleOdds();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && confirming != null) {
            clearConfirmation();
            refreshWidgets();
            return true;
        }
        if (oddsOpen && (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN)) {
            scrollOdds(key == GLFW.GLFW_KEY_PAGE_UP ? -visibleOddsRows() : visibleOddsRows());
            return true;
        }
        if (!offers.isEmpty() && getFocused() instanceof OfferCard card && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN
                || key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            int step = switch (key) {
                case GLFW.GLFW_KEY_UP -> -COLUMN_COUNT;
                case GLFW.GLFW_KEY_DOWN -> COLUMN_COUNT;
                case GLFW.GLFW_KEY_LEFT -> -1;
                default -> 1;
            };
            int next = Math.clamp(card.index + step, 0, offers.size() - 1);
            select(next);
            setFocused(cards.get(next));
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Keep the counter visible behind the market instead of applying the full menu blur.
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        motion.setReducedMotion(minecraft.options.screenEffectScale().get() == 0);
        motion.beginFrame(System.nanoTime());
        motion.updateModal(confirming != null);
        renderTransparentBackground(g);
        RoyaleChrome.drawOrnateFrame(g, frame, RoyalePalette.MIDNIGHT_NAVY, GOLD, true);
        int accent = 0xFF000000 | snapshot.accentColor() & 0xFFFFFF;
        g.fill(frame.x() + 8, frame.y() + 11, frame.x() + 10, frame.y() + 39, accent);
        int titleX = frame.x() + 16;
        int max = frame.width() - 53;
        line(g, title, titleX, frame.y() + 11, max, CREAM);
        line(g, balance, titleX, frame.y() + 25, max, GOLD);
        var specialty = Component.translatable(KEY + "category.specialty_" + snapshot.roleKey());
        line(g, specialty, titleX, frame.y() + 38, gridWidth, accent);
        if (offers.isEmpty()) {
            line(g, Component.translatable(KEY + "empty"), titleX, showcase.y() + 17, gridWidth - 8, MUTED);
        }

        renderShowcase(g, selected(), mouseX, mouseY, partialTick);
        int footerY = frame.bottom() - 19;
        int clockWidth = countdownSeconds < 0 ? 0 : font.width(countdown);
        int clockX = frame.right() - 11 - clockWidth;
        if (clockWidth > 0) {
            g.fill(clockX - 4, footerY, clockX + clockWidth, footerY + 12, RoyalePalette.SURFACE_WELL);
            line(g, countdown, clockX, footerY + 2, clockWidth, MUTED);
        }
        int receiptRight = clockWidth == 0 ? clockX : clockX - 9;
        UiRect receipt = new UiRect(frame.x() + 11, footerY, receiptRight - frame.x() - 11, 12);
        if (noticeTicks > 0) {
            g.fill(receipt.x(), receipt.y(), receipt.right(), receipt.bottom(),
                    RoyalePalette.mix(RoyalePalette.SURFACE_WELL, noticeColor, motion.bannerGlow() * 0.18F));
            line(g, notice, receipt.x() + 4, receipt.y() + 2, receipt.width() - 8, noticeColor);
        }
        super.render(g, mouseX, mouseY, partialTick);
        if (noticeTicks > 0 && inside(receipt, mouseX, mouseY) && font.width(notice) > receipt.width() - 8) {
            g.renderTooltip(font, font.split(notice, 180), mouseX, mouseY);
        }
    }

    private void renderShowcase(GuiGraphics g, OfferView offer, int mouseX, int mouseY, float partialTick) {
        portraitFrame = null;
        RoyaleChrome.drawOrnateFrame(g, showcase, RoyalePalette.PLUM_PANEL, 0xFF73646E, false);
        if (offer == null) {
            return;
        }
        int x = showcase.x() + 6;
        int y = showcase.y() + 6;
        int inner = showcase.width() - 12;
        if (oddsOpen) {
            renderOdds(g, x, y, inner, mouseX, mouseY);
            return;
        }
        var nameLines = font.split(offerName(offer), inner);
        int headerRows = Math.min(2, nameLines.size());
        for (int i = 0; i < headerRows; i++) {
            g.drawString(font, nameLines.get(i), x, y + 10 * i, CREAM, false);
        }
        var priceText = price(offer);
        int amountY = y + 10 * headerRows + 3;
        line(g, priceText, x, amountY, inner, GOLD);
        int nextY = amountY + 11;
        if (!offer.active()) {
            var status = Component.translatable(offer.soldOut() ? KEY + "status.sold_out" : offer.statusTranslationKey(),
                    offer.previewSummary());
            line(g, status, x, nextY, inner, 0xFFFFAEAB);
            nextY += 11;
        }
        if (confirming != null && !isBarter(offer)) {
            BigInteger funds = parseBalance();
            if (funds != null) {
                BigInteger after = funds.subtract(BigInteger.valueOf(offer.priceCd()));
                var remaining = Component.translatable(KEY + "balance_after", MoneyFormat.exact(after, locale));
                int fill = RoyalePalette.mix(RoyalePalette.SURFACE_WELL, GOLD, motion.modalAlpha() * 0.18F);
                g.fill(x - 2, nextY - 2, x + inner + 2, nextY + 10, fill);
                line(g, remaining, x, nextY, inner, after.signum() >= 0 ? CREAM : 0xFFFFAEAB);
                nextY += 13;
            }
        }
        int previewBottom = (oddsButton.visible ? oddsButton.getY() : actionButton.getY()) - 4;
        if (previewBottom - nextY < 18) {
            return;
        }
        PreviewMon display = resolveShowcaseMon(offer);
        var species = display == null ? null : PokemonSpecies.INSTANCE.getByName(display.speciesId());
        var well = new UiRect(x, nextY, inner, previewBottom - nextY);
        RoyaleChrome.drawWell(g, well, 0xFF637084);
        if (species != null && well.height() >= 32) {
            int labelY = well.y() + 4;
            if (isRandomPokemon(offer)) {
                line(g, Component.translatable(KEY + "example_species"), x + 4, labelY, inner - 8, GOLD);
                labelY += 10;
            }
            line(g, display.displayName(), x + 4, labelY, inner - 8, MUTED);
            int modelTop = labelY + 10;
            if (well.bottom() - modelTop >= 14) {
                portraitFrame = new UiRect(x + 2, modelTop, inner - 4, well.bottom() - modelTop - 2);
                renderHologram(g, portraitFrame);
                portrait.draw(g, species, display.aspects(), portraitFrame.x(), portraitFrame.y(),
                        portraitFrame.right(), portraitFrame.bottom(), partialTick, motion.isReducedMotion());
            }
            if (inside(well, mouseX, mouseY) && mouseY < modelTop) {
                g.renderTooltip(font, font.split(Component.translatable(KEY + "preview_controls"), 165), mouseX, mouseY);
            }
        } else {
            renderProductShowcase(g, offer, well);
        }
    }

    private void renderHologram(GuiGraphics g, UiRect area) {
        if (area.height() < 12) {
            return;
        }
        int cx = area.x() + area.width() / 2;
        int cy = area.bottom() - 5;
        int radius = Math.min(area.width() / 4, 29);
        int glowAlpha = 110 + (int) (35 * motion.gentlePulse(0.32F));
        for (int dy = -3; dy <= 3; dy++) {
            int width = radius * (4 - Math.abs(dy)) / 4;
            g.fill(cx - width, cy + dy, cx + width + 1, cy + dy + 1,
                    RoyalePalette.withAlpha(0xFF376A88, glowAlpha));
        }
        g.hLine(cx - radius + 3, cx + radius - 3, cy, 0xFF71BCD6);
    }

    private void renderProductShowcase(GuiGraphics g, OfferView offer, UiRect bounds) {
        float scale = Math.max(0.8F, Math.min(3.0F, (bounds.height() - 5) / 16.0F));
        int cx = bounds.x() + bounds.width() / 2;
        int cy = bounds.y() + bounds.height() / 2;
        g.enableScissor(bounds.x() + 2, bounds.y() + 2, bounds.right() - 2, bounds.bottom() - 2);
        g.pose().pushPose();
        try {
            g.pose().translate(cx - 8 * scale, cy - 8 * scale, 0);
            g.pose().scale(scale, scale, 1.0F);
            renderOfferIcon(g, offer, 0, 0);
        } finally {
            g.pose().popPose();
            g.disableScissor();
        }
    }

    private void renderOdds(GuiGraphics g, int x, int y, int inner, int mouseX, int mouseY) {
        line(g, Component.translatable(KEY + "odds"), x, y + 2, inner, GOLD);
        for (int i = 0; i < visibleOddsRows() && i + oddsScroll < oddsRows.size(); i++) {
            OddsRow row = oddsRows.get(i + oddsScroll);
            int rowY = oddsArea.y() + i * ODDS_ROW_HEIGHT;
            boolean hover = mouseX >= x && mouseX < x + inner && mouseY >= rowY && mouseY < rowY + ODDS_ROW_HEIGHT;
            g.fill(x, rowY, x + inner, rowY + ODDS_ROW_HEIGHT - 1, hover ? 0xFF373451 : 0xFF25233C);
            int chanceWidth = font.width(row.chance());
            line(g, row.name(), x + 2, rowY + 2, inner - chanceWidth - 8, CREAM);
            g.drawString(font, row.chance(), x + inner - chanceWidth - 2, rowY + 2, GOLD, false);
        }
        int bottomIndex = Math.min(oddsScroll + visibleOddsRows(), oddsRows.size());
        var range = Component.translatable(KEY + "odds_range", oddsScroll + 1, bottomIndex, oddsRows.size());
        line(g, range, x + 1, oddsUp.getY() + 5, inner - 40, MUTED);
        if (inside(oddsArea, mouseX, mouseY)) {
            int hovered = oddsScroll + (mouseY - oddsArea.y()) / ODDS_ROW_HEIGHT;
            if (hovered < oddsRows.size()) {
                OddsRow row = oddsRows.get(hovered);
                Component detail = Component.translatable(KEY + "odds_detail", row.name(), row.weight(), row.totalWeight());
                g.renderTooltip(font, font.split(detail, 165), mouseX, mouseY);
            }
        }
    }

    private PreviewMon resolveShowcaseMon(OfferView offer) {
        if (isRandomPokemon(offer)) {
            if (exampleVariant != null) {
                return preview(exampleVariant);
            }
            SpeciesOdds sample = offer.speciesOdds().stream()
                    .max(java.util.Comparator.comparingInt(SpeciesOdds::weight)).orElse(null);
            return sample == null ? null : preview(sample.variant());
        }
        if (isDirectPokemon(offer)) {
            return preview(offer.previewSummary());
        }
        if (offer.rewardItemId().startsWith(PIN_PREFIX)) {
            return preview(offer.rewardItemId().substring(PIN_PREFIX.length()));
        }
        return null;
    }

    private PreviewMon preview(String variant) {
        return previews.computeIfAbsent(variant, RoyaleMerchantScreen::pokemonPreview);
    }

    private final class OfferCard extends Button {
        private final int index;
        private List<FormattedCharSequence> nameLines = List.of();
        private Component cost = Component.empty();
        private Component rarity = Component.empty();
        private Component stock = Component.empty();

        OfferCard(int index, int x, int y, int width, int height) {
            super(x, y, width, height, Component.empty(), button -> select(index), DEFAULT_NARRATION);
            this.index = index;
        }

        void sync() {
            visible = index < offers.size();
            active = visible;
            if (!visible) {
                return;
            }
            OfferView offer = offers.get(index);
            Component name = offerName(offer);
            cost = price(offer);
            rarity = rarityName(offer.rarity());
            stock = offer.soldOut() ? Component.translatable(KEY + "status.sold_out")
                    : Component.translatable(KEY + "stock", offer.remainingStock(), offer.maxStock());
            nameLines = font.split(cardName(offer, name), getWidth() - (compact() ? 27 : 12));
            Component description = Component.translatable(KEY + "card_details", name, rarity, cost, stock);
            setMessage(description);
            setTooltip(Tooltip.create(description));
        }

        private boolean compact() {
            return getHeight() < 63;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            OfferView offer = offers.get(index);
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            int color = rarityColor(offer.rarity());
            boolean featured = index == selection;
            int fill = featured ? 0xFF37304B : isHoveredOrFocused() ? 0xFF2C2947 : 0xFF22213C;
            RoyaleChrome.drawOrnateFrame(g, new UiRect(x, y, w, h), fill,
                    featured ? GOLD : isHoveredOrFocused() ? color : 0xFF4F4A75, false);
            g.fill(x + 2, y + 4, x + 4, y + h - 4, color);
            boolean compact = compact();
            int iconSize = h >= 94 ? Math.min(27, (h - 48) / 2) : 16;
            int iconX = compact ? x + 6 : x + (w - iconSize) / 2;
            int iconY = y + 5;
            g.fill(iconX - 2, iconY - 1, iconX + iconSize + 2, iconY + iconSize + 2,
                    RoyalePalette.mix(fill, color, featured ? 0.30F : 0.17F));
            g.pose().pushPose();
            try {
                float scale = iconSize / 16.0F;
                g.pose().translate(iconX, iconY, 0);
                g.pose().scale(scale, scale, 1);
                renderOfferIcon(g, offer, 0, 0);
            } finally {
                g.pose().popPose();
            }
            int availableNameWidth = w - (compact ? 27 : 12);
            for (int i = 0; i < Math.min(nameLines.size(), 2); i++) {
                FormattedCharSequence line = nameLines.get(i);
                int textX = compact ? x + 24 : x + (w - font.width(line)) / 2;
                int textY = y + (compact ? 5 : iconSize + 9) + 9 * i;
                g.drawString(font, line, textX, textY, offer.active() ? CREAM : MUTED, false);
                if (i == 1 && nameLines.size() > 2 && availableNameWidth >= 22) {
                    g.fill(x + w - 13, textY, x + w - 5, textY + 8, fill);
                    g.drawString(font, "…", x + w - 13, textY, MUTED, false);
                }
            }
            int footer = y + h - 20;
            centerLine(g, cost, x + 5, footer, w - 10, offer.active() ? GOLD : MUTED);
            int stockWidth = font.width(stock);
            int rarityWidth = font.width(rarity);
            if (!offer.soldOut() && stockWidth + rarityWidth + 14 <= w) {
                line(g, rarity, x + 6, footer + 10, rarityWidth, color);
                line(g, stock, x + w - 6 - stockWidth, footer + 10, stockWidth, MUTED);
            } else {
                centerLine(g, stock, x + 5, footer + 10, w - 10, offer.soldOut() ? 0xFFFFAEAB : MUTED);
            }
        }
    }

    private Component cardName(OfferView offer, Component fullName) {
        if (isDirectPokemon(offer)) {
            PreviewMon featured = preview(offer.previewSummary());
            return featured == null ? Component.literal(prettyId(offer.previewSummary())) : featured.displayName();
        }
        if (isRandomPokemon(offer)) {
            return Component.translatable(KEY + "card_capsule." + offer.previewSummary());
        }
        return fullName;
    }

    private void centerLine(GuiGraphics g, Component text, int x, int y, int available, int color) {
        String fitted = fit(text.getString(), available);
        g.drawString(font, fitted, x + (available - font.width(fitted)) / 2, y, color, false);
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
            } else if ("shiny".equals(token) || "shiny=true".equals(token)) {
                aspects.add("shiny");
            } else if (token.startsWith("gender=")) {
                aspects.add(token.substring("gender=".length()));
            }
        }
        return new PreviewMon(tokens[0], displayName, Set.copyOf(aspects));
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
        g.renderFakeItem(FALLBACK_ICON, x, y);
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

    private Component price(OfferView offer) {
        return isBarter(offer) ? itemName(offer.costItemId(), offer.costQuantity())
                : Component.translatable(KEY + "price_cd", MoneyFormat.exact(BigInteger.valueOf(offer.priceCd()), locale));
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
