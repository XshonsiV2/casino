package com.xshonsi.cobbleroyale.client;

import com.xshonsi.cobbleroyale.client.render.CasinoRenderers;
import com.xshonsi.cobbleroyale.client.audio.RoyaleRoomAudio;
import com.xshonsi.cobbleroyale.client.screen.CasinoTableScreen;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandClientBridge;
import com.xshonsi.cobbleroyale.client.screen.merchant.MerchantClientBridge;
import com.xshonsi.cobbleroyale.mc.net.TableNotice;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameEconomySnapshotPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameNoticePayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

public final class CobbleRoyaleClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        CasinoRenderers.register();
        var roomAudio = new RoyaleRoomAudio();
        ClientTickEvents.END_CLIENT_TICK.register(roomAudio::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> roomAudio.stop(client));
        ClientPlayNetworking.registerGlobalReceiver(TableSnapshot.TYPE, (snapshot, context) ->
                show(context.client(), new TableVisualSnapshot(snapshot, TableVisualSnapshot.Cards.EMPTY)));
        ClientPlayNetworking.registerGlobalReceiver(TableVisualSnapshot.TYPE,
                (snapshot, context) -> show(context.client(), snapshot));
        ClientPlayNetworking.registerGlobalReceiver(TableNotice.TYPE, (notice, context) -> {
            var client = context.client();
            if (client.screen instanceof CasinoTableScreen screen && screen.matches(notice.pos())) {
                screen.showNotice(notice.text());
            } else {
                client.gui.setOverlayMessage(notice.text().component(), false);
            }
        });

        // Grand V3 additive protocol receivers & disconnect cleanup
        ClientPlayNetworking.registerGlobalReceiver(MinigameSnapshotPayload.TYPE,
                (snapshot, context) -> GrandClientBridge.onSnapshot(context.client(), snapshot));
        ClientPlayNetworking.registerGlobalReceiver(MinigameEconomySnapshotPayload.TYPE,
                (payload, context) -> GrandClientBridge.onSnapshot(context.client(), payload.snapshot()));
        ClientPlayNetworking.registerGlobalReceiver(MinigameNoticePayload.TYPE,
                (notice, context) -> GrandClientBridge.onNotice(context.client(), notice));
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> GrandClientBridge.onDisconnect(client));
        ClientTickEvents.END_CLIENT_TICK.register(GrandClientBridge::onClientTick);
        MerchantClientBridge.register();
    }

    private static void show(Minecraft client, TableVisualSnapshot snapshot) {
        if (client.screen instanceof CasinoTableScreen screen && screen.matches(snapshot.table())) {
            screen.accept(snapshot);
        } else if (snapshot.table().open()) {
            client.setScreen(new CasinoTableScreen(snapshot));
        }
    }
}
