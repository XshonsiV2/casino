package com.xshonsi.cobbleroyale.mc.net.v3;

import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;

/**
 * Additive V3 networking registration alongside unchanged v2 CasinoNetworking.
 */
public final class MinigameNetworking {
    /** V3.1 wire protocol version (4): adds strict sessionId binding to C2S actions and S2C notices. */
    public static final int PROTOCOL_VERSION_V3 = 4;

    private MinigameNetworking() {}

    public static void requireV3Protocol(int version) {
        if (version != PROTOCOL_VERSION_V3) {
            throw new IllegalArgumentException(
                    "Incompatible Casinomon Royale V3 protocol version " + version
                            + " (expected " + PROTOCOL_VERSION_V3 + ")");
        }
    }

    public static void registerServer(BiConsumer<ServerPlayer, MinigameActionPayload> handler) {
        PayloadTypeRegistry.playC2S().register(MinigameActionPayload.TYPE, MinigameActionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MinigameSnapshotPayload.TYPE, MinigameSnapshotPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MinigameNoticePayload.TYPE, MinigameNoticePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MinigameEconomySnapshotPayload.TYPE, MinigameEconomySnapshotPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(
                MinigameActionPayload.TYPE,
                (action, context) -> handler.accept(context.player(), action)
        );
    }

    public static boolean supportsV3(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, MinigameSnapshotPayload.TYPE);
    }

    public static boolean supportsEconomy(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, MinigameEconomySnapshotPayload.TYPE);
    }

    public static void notifyEconomyClientRequired(ServerPlayer player) {
        player.displayClientMessage(new TableText("casino.cobbleroyale.v3.economy.client_required").component(), true);
    }

    public static void notifyIncompatibleV3(ServerPlayer player) {
        TableText msg = new TableText("casino.cobbleroyale.protocol.incompatible",
                Integer.toString(PROTOCOL_VERSION_V3));
        player.displayClientMessage(msg.component(), false);
    }

    public static void sendSnapshot(ServerPlayer player, MinigameSnapshotPayload snapshot) {
        if ("cobbledollars".equals(snapshot.publicFields().get("economy_mode"))) {
            if (supportsEconomy(player)) {
                ServerPlayNetworking.send(player, new MinigameEconomySnapshotPayload(snapshot));
            } else if (snapshot.open()) {
                notifyEconomyClientRequired(player);
            }
        } else if (supportsV3(player)) {
            ServerPlayNetworking.send(player, snapshot);
        } else {
            notifyIncompatibleV3(player);
        }
    }

    public static void sendNotice(ServerPlayer player, BlockPos pos, TableText text) {
        sendNotice(player, pos, "", text);
    }

    public static void sendNotice(ServerPlayer player, BlockPos pos, String sessionId, TableText text) {
        if (ServerPlayNetworking.canSend(player, MinigameNoticePayload.TYPE)) {
            ServerPlayNetworking.send(player, new MinigameNoticePayload(pos, sessionId, text));
        } else {
            player.displayClientMessage(text.component(), true);
        }
    }
}
