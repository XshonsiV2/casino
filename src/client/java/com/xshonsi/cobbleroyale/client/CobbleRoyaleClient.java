package com.xshonsi.cobbleroyale.client;

import com.xshonsi.cobbleroyale.client.render.CasinoRenderers;
import com.xshonsi.cobbleroyale.client.screen.CasinoTableScreen;
import com.xshonsi.cobbleroyale.mc.net.TableNotice;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

public final class CobbleRoyaleClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        CasinoRenderers.register();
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
    }

    private static void show(Minecraft client, TableVisualSnapshot snapshot) {
        if (client.screen instanceof CasinoTableScreen screen && screen.matches(snapshot.table())) {
            screen.accept(snapshot);
        } else if (snapshot.table().open()) {
            client.setScreen(new CasinoTableScreen(snapshot));
        }
    }
}
