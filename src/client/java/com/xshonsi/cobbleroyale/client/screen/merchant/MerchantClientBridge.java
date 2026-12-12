package com.xshonsi.cobbleroyale.client.screen.merchant;

import com.xshonsi.cobbleroyale.merchant.MerchantNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** Client-side receiver bridge for RoyaleMerchantScreen. */
public final class MerchantClientBridge {
    private MerchantClientBridge() {}

    public static void register() {
        MerchantNetworking.registerPayloadTypes();
        CapsuleOpeningOverlay.register();
        ClientPlayNetworking.registerGlobalReceiver(MerchantNetworking.SnapshotPayload.TYPE, (payload, context) -> {
            Minecraft mc = context.client();
            if (mc.screen instanceof RoyaleMerchantScreen screen && screen.matches(payload.merchantEntityId())) {
                screen.acceptSnapshot(payload);
            } else if (payload.open()) {
                mc.setScreen(new RoyaleMerchantScreen(payload));
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(MerchantNetworking.NoticePayload.TYPE, (payload, context) -> {
            Minecraft mc = context.client();
            if (mc.screen instanceof RoyaleMerchantScreen screen && screen.matches(payload.merchantEntityId())) {
                screen.showNotice(payload);
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (client.screen instanceof RoyaleMerchantScreen) {
                client.setScreen(null);
            }
        });
    }
}
