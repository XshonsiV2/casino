package com.xshonsi.cobbleroyale.qa;

import com.xshonsi.cobbleroyale.client.screen.merchant.RoyaleMerchantScreen;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.SnapshotPayload;
import com.xshonsi.cobbleroyale.merchant.MerchantRegistry;
import com.xshonsi.cobbleroyale.merchant.MerchantRole;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Drives real client packets and screenshots against the local, disposable merchant QA server. */
final class DedicatedMerchantQa {
    private static final String ADDRESS = "127.0.0.1:25576";
    private final Path output = Path.of(System.getProperty("cobbleroyale.qa.out"));
    private final int targetScale = Integer.getInteger("cobbleroyale.qa.scale", 2);
    private Field snapshotField;
    private int ticks;
    private int phase;
    private int confirmTick;
    private SnapshotPayload before;

    void initialize() {
        try {
            Files.createDirectories(output);
            snapshotField = RoyaleMerchantScreen.class.getDeclaredField("snapshot");
            snapshotField.setAccessible(true);
        } catch (IOException | ReflectiveOperationException failure) {
            throw new IllegalStateException("Unable to initialize dedicated merchant QA", failure);
        }
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        try {
            if (client.screen instanceof DisconnectedScreen && Files.deleteIfExists(output.resolve("reconnect"))) {
                phase = 0;
                client.setScreen(new TitleScreen());
            }
            if (phase == 0 && client.screen instanceof TitleScreen) {
                client.options.renderDistance().set(4);
                client.options.framerateLimit().set(30);
                client.options.guiScale().set(targetScale);
                client.getWindow().setWindowed(Integer.getInteger("cobbleroyale.qa.width", 960),
                        Integer.getInteger("cobbleroyale.qa.height", 540));
                ConnectScreen.startConnecting(client.screen, client, ServerAddress.parseString(ADDRESS),
                        new ServerData("Merchant QA", ADDRESS, ServerData.Type.OTHER), false, null);
                phase = 1;
            }
            if (client.player == null || client.level == null || client.gameMode == null) {
                return;
            }
            ticks++;
            if (phase == 1 && ticks % 20 == 0 && client.screen == null && Files.exists(output.resolve("open"))) {
                Path role = output.resolve("role");
                MerchantRole target = Files.exists(role) ? MerchantRole.valueOf(Files.readString(role).strip())
                        : MerchantRole.CHIP_DEALER;
                var merchants = client.level.getEntitiesOfClass(Villager.class, client.player.getBoundingBox().inflate(5));
                for (Villager merchant : merchants) {
                    if (MerchantRegistry.roleOf(merchant.getVillagerData().getProfession()).orElse(null) == target) {
                        client.gameMode.interact(client.player, merchant, InteractionHand.MAIN_HAND);
                        break;
                    }
                }
            }
            if (client.screen instanceof RoyaleMerchantScreen screen) {
                exercise(client, screen, (SnapshotPayload) snapshotField.get(screen));
            }
        } catch (ReflectiveOperationException | IOException failure) {
            throw new IllegalStateException("Dedicated merchant QA failed", failure);
        }
    }

    private void exercise(Minecraft client, RoyaleMerchantScreen screen, SnapshotPayload snapshot) throws IOException {
        if (phase == 1 && (ticks % 20 == 10)) {
            before = snapshot;
            record(client, "before", snapshot);
            phase = 2;
        }
        if ((phase == 2 || phase == 6) && Files.deleteIfExists(output.resolve("buy"))) {
            before = snapshot;
            purchaseButton(screen).onPress();
            confirmTick = ticks;
            phase = 3;
        }
        if (phase == 3 && ticks - confirmTick == 12) {
            record(client, "confirm", snapshot);
            purchaseButton(screen).onPress();
            phase = 4;
        }
        if (phase == 4 && !snapshot.balanceText().equals(before.balanceText()) && countPokeballs(client) > 0) {
            record(client, "after", snapshot);
            confirmTick = ticks;
            phase = 7;
        }
        if (phase == 7 && ticks - confirmTick == 12) {
            var offer = before.offers().getFirst();
            ClientPlayNetworking.send(new MerchantNetworking.PurchaseRequestPayload(before.merchantEntityId(),
                    offer.offerId(), before.catalogVersion(), before.purchaseToken(), UUID.randomUUID().toString()));
            confirmTick = ticks;
            phase = 5;
        }
        if (phase == 5 && ticks - confirmTick == 20) {
            record(client, "replay", snapshot);
            phase = 6;
        }
        if (Files.exists(output.resolve("observe")) && Files.notExists(output.resolve("observe.txt"))) {
            record(client, "observe", snapshot);
        }
    }

    private static Button purchaseButton(RoyaleMerchantScreen screen) {
        return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> {
                    return button.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                            && (text.getKey().endsWith(".buy") || text.getKey().endsWith(".confirm"));
                }).findFirst().orElseThrow();
    }

    private static int countPokeballs(Minecraft client) {
        return client.player.getInventory().countItem(BuiltInRegistries.ITEM.get(ResourceLocation.parse("cobblemon:poke_ball")));
    }

    private void record(Minecraft client, String filename, SnapshotPayload snapshot) throws IOException {
        var first = snapshot.offers().getFirst();
        String content = "player=" + client.player.getGameProfile().getName() + "\n"
                + "uuid=" + client.player.getUUID() + "\n"
                + "balance=" + snapshot.balanceText() + "\n"
                + "poke_balls=" + countPokeballs(client) + "\n"
                + "price=" + first.priceCd() + "\n"
                + "stock=" + first.remainingStock() + "/" + first.maxStock() + "\n"
                + "gui=" + client.getWindow().getGuiScaledWidth() + "x" + client.getWindow().getGuiScaledHeight() + "\n";
        Files.writeString(output.resolve(filename + ".txt"), content);
        Screenshot.grab(output.toFile(), filename + ".png", client.getMainRenderTarget(), ignored -> {});
    }
}
