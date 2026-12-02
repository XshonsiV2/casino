package com.xshonsi.cobbleroyale.client;

import com.xshonsi.cobbleroyale.client.render.CasinoRenderers;
import com.xshonsi.cobbleroyale.client.screen.CasinoTableScreen;
import com.xshonsi.cobbleroyale.mc.net.TableNotice;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class CobbleRoyaleClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        CasinoRenderers.register();
        ClientPlayNetworking.registerGlobalReceiver(TableSnapshot.TYPE, (snapshot, context) -> {
            var client = context.client();
            if (client.screen instanceof CasinoTableScreen screen && screen.matches(snapshot)) {
                screen.accept(snapshot);
            } else if (snapshot.open()) {
                client.setScreen(new CasinoTableScreen(snapshot));
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(TableNotice.TYPE, (notice, context) -> {
            var client = context.client();
            if (client.screen instanceof CasinoTableScreen screen && screen.matches(notice.pos())) {
                screen.showNotice(notice.text());
            } else {
                client.gui.setOverlayMessage(notice.text().component(), false);
            }
        });
    }
}
