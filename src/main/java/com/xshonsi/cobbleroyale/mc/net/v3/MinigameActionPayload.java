package com.xshonsi.cobbleroyale.mc.net.v3;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * C2S V3 minigame action payload. Strictly versioned and bounded, zero enum ordinals on wire.
 */
public record MinigameActionPayload(
        BlockPos pos,
        long revision,
        String gameId,
        String actionId,
        String option
) implements CustomPacketPayload {

    public static final Type<MinigameActionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "minigame_action_v3")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, MinigameActionPayload> CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(MinigameNetworking.PROTOCOL_VERSION_V3);
                buffer.writeBlockPos(payload.pos);
                buffer.writeVarLong(payload.revision);
                buffer.writeUtf(payload.gameId, MinigameControl.MAX_ID_LENGTH);
                buffer.writeUtf(payload.actionId, MinigameControl.MAX_ID_LENGTH);
                buffer.writeUtf(payload.option, MinigameControl.MAX_OPTION_LENGTH);
            },
            buffer -> {
                MinigameNetworking.requireV3Protocol(buffer.readVarInt());
                return new MinigameActionPayload(
                        buffer.readBlockPos(),
                        buffer.readVarLong(),
                        buffer.readUtf(MinigameControl.MAX_ID_LENGTH),
                        buffer.readUtf(MinigameControl.MAX_ID_LENGTH),
                        buffer.readUtf(MinigameControl.MAX_OPTION_LENGTH)
                );
            }
    );

    public MinigameActionPayload {
        pos = Objects.requireNonNull(pos, "pos").immutable();
        if (revision < 0) {
            throw new IllegalArgumentException("Invalid V3 table revision");
        }
        MinigameControl.validateId(gameId, "gameId");
        MinigameControl.validateId(actionId, "actionId");
        option = option == null ? "" : option;
        if (option.length() > MinigameControl.MAX_OPTION_LENGTH
                || !MinigameControl.OPTION_PATTERN.matcher(option).matches()) {
            throw new IllegalArgumentException("Invalid V3 action option");
        }
    }

    @Override
    public Type<MinigameActionPayload> type() {
        return TYPE;
    }
}
