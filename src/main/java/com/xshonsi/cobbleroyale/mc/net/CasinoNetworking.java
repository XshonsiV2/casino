package com.xshonsi.cobbleroyale.mc.net;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;

public final class CasinoNetworking {
    private CasinoNetworking() {
    }

    public static void registerServer(BiConsumer<ServerPlayer, TableAction> handler) {
        PayloadTypeRegistry.playC2S().register(TableAction.TYPE, TableAction.CODEC);
        PayloadTypeRegistry.playS2C().register(TableSnapshot.TYPE, TableSnapshot.CODEC);
        PayloadTypeRegistry.playS2C().register(TableVisualSnapshot.TYPE, TableVisualSnapshot.CODEC);
        PayloadTypeRegistry.playS2C().register(TableNotice.TYPE, TableNotice.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
            TableAction.TYPE, (action, context) -> handler.accept(context.player(), action)
        );
    }

    public static void notice(ServerPlayer player, BlockPos pos, TableText text) {
        if (ServerPlayNetworking.canSend(player, TableNotice.TYPE)) {
            ServerPlayNetworking.send(player, new TableNotice(pos, text));
        } else {
            player.displayClientMessage(text.component(), true);
        }
    }

    public static void send(ServerPlayer player, TableVisualSnapshot snapshot) {
        if (ServerPlayNetworking.canSend(player, TableVisualSnapshot.TYPE)) {
            ServerPlayNetworking.send(player, snapshot);
        } else if (ServerPlayNetworking.canSend(player, TableSnapshot.TYPE)) {
            ServerPlayNetworking.send(player, snapshot.table());
        }
    }
}
