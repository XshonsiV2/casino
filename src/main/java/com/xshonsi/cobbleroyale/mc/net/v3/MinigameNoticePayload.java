package com.xshonsi.cobbleroyale.mc.net.v3;

import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * S2C V3 localized notice payload for minigame feedback.
 */
public record MinigameNoticePayload(BlockPos pos, TableText message) implements CustomPacketPayload {
    public static final Type<MinigameNoticePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "minigame_notice_v3")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, MinigameNoticePayload> CODEC = StreamCodec.of(
            (buffer, notice) -> {
                buffer.writeVarInt(MinigameNetworking.PROTOCOL_VERSION_V3);
                buffer.writeBlockPos(notice.pos);
                MinigameControl.writeTableText(buffer, notice.message);
            },
            buffer -> {
                MinigameNetworking.requireV3Protocol(buffer.readVarInt());
                return new MinigameNoticePayload(buffer.readBlockPos(), MinigameControl.readTableText(buffer));
            }
    );

    public MinigameNoticePayload {
        pos = Objects.requireNonNull(pos, "pos").immutable();
        Objects.requireNonNull(message, "message");
    }

    @Override
    public Type<MinigameNoticePayload> type() {
        return TYPE;
    }
}
