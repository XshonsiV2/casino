package com.xshonsi.cobbleroyale.merchant;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import io.netty.handler.codec.DecoderException;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/** Cosmetic reveal sent to the claimant only after successful native delivery. */
public record CapsuleOpeningPayload(CapsulePresentation tier, ResourceLocation speciesId, List<String> aspects)
        implements CustomPacketPayload {
    static final int MAX_ASPECTS = 32;
    static final int MAX_ASPECT_LENGTH = 64;
    public static final Type<CapsuleOpeningPayload> TYPE = new Type<>(CobbleRoyale.id("capsule_opening"));
    public static final StreamCodec<FriendlyByteBuf, CapsuleOpeningPayload> CODEC = StreamCodec.of(
            CapsuleOpeningPayload::write, CapsuleOpeningPayload::read);

    public CapsuleOpeningPayload {
        aspects = List.copyOf(aspects);
    }

    @Override
    public Type<CapsuleOpeningPayload> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, CapsuleOpeningPayload payload) {
        buf.writeEnum(payload.tier());
        buf.writeResourceLocation(payload.speciesId());
        buf.writeVarInt(payload.aspects().size());
        for (String aspect : payload.aspects()) {
            buf.writeUtf(aspect, MAX_ASPECT_LENGTH);
        }
    }

    private static CapsuleOpeningPayload read(FriendlyByteBuf buf) {
        var tier = buf.readEnum(CapsulePresentation.class);
        var species = buf.readResourceLocation();
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ASPECTS) {
            throw new DecoderException("Invalid capsule appearance size: " + size);
        }
        List<String> aspects = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            aspects.add(buf.readUtf(MAX_ASPECT_LENGTH));
        }
        return new CapsuleOpeningPayload(tier, species, aspects);
    }

    static void register() {
        PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
    }

    static void send(ServerPlayer player, CapsulePresentation tier, PokemonRewardDelivery.Appearance appearance) {
        if (player.connection != null && ServerPlayNetworking.canSend(player, TYPE)) {
            List<String> aspects = appearance.aspects().stream()
                    .filter(aspect -> aspect.length() <= MAX_ASPECT_LENGTH)
                    .sorted().limit(MAX_ASPECTS).toList();
            ServerPlayNetworking.send(player, new CapsuleOpeningPayload(tier, appearance.speciesId(), aspects));
        }
    }
}
