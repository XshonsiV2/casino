package com.xshonsi.cobbleroyale.mc.net;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;

public final class CasinoNetworking {
    public static final int PROTOCOL_VERSION = 2;

    /** Legacy v1 channel IDs used solely to detect outdated clients and report a clear version error. */
    private static final CustomPacketPayload.Type<LegacyAction> LEGACY_ACTION_TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "table_action")
    );
    private static final CustomPacketPayload.Type<LegacySnapshot> LEGACY_SNAPSHOT_TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "table_snapshot")
    );

    private static final StreamCodec<RegistryFriendlyByteBuf, LegacyAction> LEGACY_ACTION_CODEC = StreamCodec.of(
            (buf, payload) -> {},
            buf -> {
                buf.skipBytes(buf.readableBytes());
                return new LegacyAction();
            }
    );
    private static final StreamCodec<RegistryFriendlyByteBuf, LegacySnapshot> LEGACY_SNAPSHOT_CODEC = StreamCodec.of(
            (buf, payload) -> {},
            buf -> {
                buf.skipBytes(buf.readableBytes());
                return new LegacySnapshot();
            }
    );

    private record LegacyAction() implements CustomPacketPayload {
        @Override
        public Type<LegacyAction> type() {
            return LEGACY_ACTION_TYPE;
        }
    }

    private record LegacySnapshot() implements CustomPacketPayload {
        @Override
        public Type<LegacySnapshot> type() {
            return LEGACY_SNAPSHOT_TYPE;
        }
    }

    private CasinoNetworking() {}

    public static void requireProtocolVersion(int version) {
        if (version != PROTOCOL_VERSION) {
            throw new IllegalArgumentException(
                    "Incompatible Casinomon Royale protocol version " + version + " (expected " + PROTOCOL_VERSION + ")");
        }
    }

    public static void registerServer(BiConsumer<ServerPlayer, TableAction> handler) {
        PayloadTypeRegistry.playC2S().register(TableAction.TYPE, TableAction.CODEC);
        PayloadTypeRegistry.playS2C().register(TableSnapshot.TYPE, TableSnapshot.CODEC);
        PayloadTypeRegistry.playS2C().register(TableVisualSnapshot.TYPE, TableVisualSnapshot.CODEC);
        PayloadTypeRegistry.playS2C().register(TableNotice.TYPE, TableNotice.CODEC);

        PayloadTypeRegistry.playC2S().register(LEGACY_ACTION_TYPE, LEGACY_ACTION_CODEC);
        PayloadTypeRegistry.playS2C().register(LEGACY_SNAPSHOT_TYPE, LEGACY_SNAPSHOT_CODEC);

        ServerPlayNetworking.registerGlobalReceiver(
                TableAction.TYPE, (action, context) -> handler.accept(context.player(), action)
        );
        ServerPlayNetworking.registerGlobalReceiver(
                LEGACY_ACTION_TYPE, (ignored, context) -> notifyIncompatible(context.player())
        );
    }

    public static boolean isLegacyClient(ServerPlayer player) {
        return !ServerPlayNetworking.canSend(player, TableVisualSnapshot.TYPE)
                && ServerPlayNetworking.canSend(player, LEGACY_SNAPSHOT_TYPE);
    }

    public static void notifyIncompatible(ServerPlayer player) {
        TableText message = new TableText("casino.cobbleroyale.protocol.incompatible",
                Integer.toString(PROTOCOL_VERSION));
        player.displayClientMessage(message.component(), false);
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
        } else if (ServerPlayNetworking.canSend(player, LEGACY_SNAPSHOT_TYPE)) {
            notifyIncompatible(player);
        }
    }
}
