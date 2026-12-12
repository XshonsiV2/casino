package com.xshonsi.cobbleroyale.qa;

import com.xshonsi.cobbleroyale.client.screen.merchant.RoyaleMerchantScreen;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.OfferView;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.PurchaseRequestPayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.SnapshotPayload;
import com.xshonsi.cobbleroyale.merchant.MerchantRegistry;
import com.xshonsi.cobbleroyale.merchant.MerchantRole;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.UUID;

/** Drives graphical clients against a disposable local dedicated server. This class is excluded from release JARs. */
final class DedicatedMerchantQa {
    private static final String ADDRESS = "127.0.0.1:25576";
    private static final String DEFAULT_OFFER = "ref_130_mr_lucky_pokemon_cherish_gachapon";
    private static final String ACCEPTED = "screen.cobbleroyale.merchant.ok.purchased";
    private static final String SOLD_OUT = "screen.cobbleroyale.merchant.err.out_of_stock";
    private static final String REPLAY_REJECTED = "screen.cobbleroyale.merchant.err.replay";
    private static final long RESULT_TIMEOUT_MS = 15_000;

    private enum Phase { CONNECT, OPEN, CAPTURE, READY, BUYING, RESULT, REPLAYING, DONE }

    private final Path output = Path.of(System.getProperty("cobbleroyale.qa.out"));
    private final int targetScale = Integer.getInteger("cobbleroyale.qa.scale", 2);
    private Field snapshotField;
    private Field noticeField;
    private Method selectOffer;
    private Phase phase = Phase.CONNECT;
    private int ticks;
    private int frameReadyTick;
    private String offerId;
    private MerchantRole role;
    private SnapshotPayload before;
    private OfferView beforeOffer;
    private int beforeCount;
    private long sentAt;
    private String resultNotice = "";
    private Component previousNotice;
    private PurchaseRequestPayload request;

    void initialize() {
        try {
            Files.createDirectories(output);
            offerId = readOption("offer", DEFAULT_OFFER);
            role = MerchantRole.valueOf(readOption("role", MerchantRole.MR_LUCKY.name()));
            snapshotField = field("snapshot");
            noticeField = field("notice");
            selectOffer = RoyaleMerchantScreen.class.getDeclaredMethod("select", int.class);
            selectOffer.setAccessible(true);
        } catch (IOException | ReflectiveOperationException failure) {
            throw new IllegalStateException("Unable to initialize dedicated merchant QA", failure);
        }
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private static Field field(String name) throws ReflectiveOperationException {
        Field field = RoyaleMerchantScreen.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private String readOption(String key, String fallback) throws IOException {
        Path file = output.resolve(key);
        return Files.exists(file) ? Files.readString(file).strip() : fallback;
    }

    private void tick(Minecraft client) {
        try {
            if (client.screen instanceof DisconnectedScreen && Files.deleteIfExists(output.resolve("reconnect"))) {
                phase = Phase.CONNECT;
                client.setScreen(new TitleScreen());
            }
            if (phase == Phase.CONNECT && client.screen instanceof TitleScreen) {
                client.options.renderDistance().set(4);
                client.options.framerateLimit().set(30);
                client.options.guiScale().set(targetScale);
                client.getWindow().setWindowed(Integer.getInteger("cobbleroyale.qa.width", 960),
                        Integer.getInteger("cobbleroyale.qa.height", 540));
                ConnectScreen.startConnecting(client.screen, client, ServerAddress.parseString(ADDRESS),
                        new ServerData("Merchant QA", ADDRESS, ServerData.Type.OTHER), false, null);
                phase = Phase.OPEN;
            }
            if (client.player == null || client.level == null || client.gameMode == null) {
                return;
            }
            if (++ticks % 10 == 0 && phase == Phase.OPEN && client.screen == null && Files.exists(output.resolve("open"))) {
                openNearest(client);
            }
            if (client.screen instanceof RoyaleMerchantScreen screen) {
                exercise(client, screen, (SnapshotPayload) snapshotField.get(screen));
            }
        } catch (ReflectiveOperationException | IOException failure) {
            throw new IllegalStateException("Dedicated merchant QA failed", failure);
        }
    }

    private void openNearest(Minecraft client) {
        client.level.getEntitiesOfClass(Villager.class, client.player.getBoundingBox().inflate(5)).stream()
                .filter(merchant -> MerchantRegistry.roleOf(merchant.getVillagerData().getProfession()).orElse(null) == role)
                .min(Comparator.comparingDouble(merchant -> merchant.distanceToSqr(client.player)))
                .ifPresent(merchant -> client.gameMode.interact(client.player, merchant, InteractionHand.MAIN_HAND));
    }

    private void exercise(Minecraft client, RoyaleMerchantScreen screen, SnapshotPayload snapshot)
            throws IOException, ReflectiveOperationException {
        if (snapshot.cycleId() <= 0 || !role.key().equals(snapshot.roleKey())) {
            return;
        }
        OfferView offer = snapshot.offers().stream().filter(view -> view.offerId().equals(offerId)).findFirst().orElse(null);
        if (offer == null) {
            return;
        }
        long now = System.currentTimeMillis();
        switch (phase) {
            case OPEN -> {
                selectOffer.invoke(screen, snapshot.offers().indexOf(offer));
                frameReadyTick = ticks + 2;
                phase = Phase.CAPTURE;
            }
            case CAPTURE -> {
                if (ticks < frameReadyTick) return;
                before = snapshot;
                beforeOffer = offer;
                beforeCount = countReward(client, offer);
                String capture = Files.exists(output.resolve("before.txt")) ? "reconnected" : "before";
                record(client, capture, snapshot, offer, "");
                phase = Phase.READY;
            }
            case READY -> {
                String start = readOption("buy_at", "");
                if (!start.isEmpty() && now >= Long.parseLong(start)) {
                    if (!beforeOffer.active() || beforeOffer.remainingStock() != 1 || snapshot.cycleId() != before.cycleId()) {
                        throw new IllegalStateException("Both clients must observe the same cycle and its last unit before the race");
                    }
                    Files.delete(output.resolve("buy_at"));
                    request = new PurchaseRequestPayload(before.merchantEntityId(), offerId, before.catalogVersion(),
                            before.purchaseToken(), UUID.randomUUID().toString(), before.cycleId());
                    send(screen, request, now);
                    frameReadyTick = 0;
                    Files.writeString(output.resolve("submitted.txt"), Long.toString(now) + "\n");
                    phase = Phase.BUYING;
                }
            }
            case BUYING -> {
                String notice = freshNotice(screen);
                if (!notice.isEmpty() && offer.soldOut() && resultSettled(client, snapshot, offer, notice)) {
                    if (frameReadyTick == 0) {
                        frameReadyTick = ticks + 2;
                    } else if (ticks >= frameReadyTick) {
                        record(client, "after", snapshot, offer, notice);
                        resultNotice = notice;
                        phase = Phase.RESULT;
                    }
                } else if (now - sentAt >= RESULT_TIMEOUT_MS) {
                    record(client, "failed", snapshot, offer, notice);
                    throw new IllegalStateException("The graphical last-unit purchase did not settle as expected");
                }
            }
            case RESULT -> {
                if (Files.deleteIfExists(output.resolve("replay"))) {
                    send(screen, request, now);
                    phase = Phase.REPLAYING;
                }
            }
            case REPLAYING -> {
                String notice = freshNotice(screen);
                String expected = ACCEPTED.equals(resultNotice) ? REPLAY_REJECTED : SOLD_OUT;
                if (expected.equals(notice) && offer.soldOut() && resultSettled(client, snapshot, offer, resultNotice)) {
                    record(client, "replay", snapshot, offer, notice);
                    phase = Phase.DONE;
                } else if (now - sentAt >= RESULT_TIMEOUT_MS) {
                    record(client, "failed_replay", snapshot, offer, notice);
                    throw new IllegalStateException("The graphical retry did not leave balance, stock and inventory intact");
                }
            }
            default -> { }
        }
        if (Files.deleteIfExists(output.resolve("observe"))) {
            record(client, "observe", snapshot, offer, freshNotice(screen));
        }
    }

    private void send(RoyaleMerchantScreen screen, PurchaseRequestPayload payload, long now)
            throws IllegalAccessException {
        previousNotice = (Component) noticeField.get(screen);
        sentAt = now;
        ClientPlayNetworking.send(payload);
    }

    private String freshNotice(RoyaleMerchantScreen screen) throws IllegalAccessException {
        Component message = (Component) noticeField.get(screen);
        return message != previousNotice && message.getContents() instanceof TranslatableContents text ? text.getKey() : "";
    }

    private boolean resultSettled(Minecraft client, SnapshotPayload snapshot, OfferView offer, String notice) {
        boolean accepted = ACCEPTED.equals(notice);
        if (!accepted && !SOLD_OUT.equals(notice)) {
            return false;
        }
        long balance = Long.parseLong(snapshot.balanceText());
        long openingBalance = Long.parseLong(before.balanceText());
        return snapshot.cycleId() == before.cycleId()
                && balance == openingBalance - (accepted ? beforeOffer.priceCd() : 0)
                && countReward(client, offer) == beforeCount + (accepted ? beforeOffer.rewardQuantity() : 0);
    }

    private static int countReward(Minecraft client, OfferView offer) {
        return client.player.getInventory().countItem(BuiltInRegistries.ITEM.get(ResourceLocation.parse(offer.rewardItemId())));
    }

    private void record(Minecraft client, String filename, SnapshotPayload snapshot, OfferView offer, String notice)
            throws IOException {
        String content = "player=" + client.player.getGameProfile().getName() + "\n"
                + "merchant_id=" + snapshot.merchantEntityId() + "\n"
                + "role=" + snapshot.roleKey() + "\n"
                + "cycle_id=" + snapshot.cycleId() + "\n"
                + "renewal_epoch_ms=" + snapshot.nextRenewalEpochMs() + "\n"
                + "balance=" + snapshot.balanceText() + "\n"
                + "offer=" + offer.offerId() + "\n"
                + "reward_item=" + offer.rewardItemId() + "\n"
                + "reward_count=" + countReward(client, offer) + "\n"
                + "price=" + offer.priceCd() + "\n"
                + "stock=" + offer.remainingStock() + "/" + offer.maxStock() + "\n"
                + "notice=" + notice + "\n"
                + "sent_epoch_ms=" + sentAt + "\n"
                + "gui=" + client.getWindow().getGuiScaledWidth() + "x" + client.getWindow().getGuiScaledHeight() + "\n";
        Files.writeString(output.resolve(filename + ".txt"), content);
        Screenshot.grab(output.toFile(), filename + ".png", client.getMainRenderTarget(), ignored -> {});
    }
}
