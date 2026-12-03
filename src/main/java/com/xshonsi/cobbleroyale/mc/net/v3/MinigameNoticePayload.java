package com.xshonsi.cobbleroyale.mc.net.v3;

import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * S2C V3.1 session-scoped localized notice payload for minigame feedback.
 */
public record MinigameNoticePayload(BlockPos pos, String sessionId, TableText message) implements CustomPacketPayload {
    private static final Pattern UUID_OR_EMPTY = Pattern.compile("[a-fA-F0-9-]*");

    public static final Type<MinigameNoticePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "minigame_notice_v3")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, MinigameNoticePayload> CODEC = StreamCodec.of(
            (buffer, notice) -> {
                buffer.writeVarInt(MinigameNetworking.PROTOCOL_VERSION_V3);
                buffer.writeBlockPos(notice.pos);
                buffer.writeUtf(notice.sessionId, MinigameSnapshotPayload.MAX_UUID_LENGTH);
                MinigameControl.writeTableText(buffer, notice.message);
            },
            buffer -> {
                MinigameNetworking.requireV3Protocol(buffer.readVarInt());
                return new MinigameNoticePayload(
                        buffer.readBlockPos(),
                        buffer.readUtf(MinigameSnapshotPayload.MAX_UUID_LENGTH),
                        MinigameControl.readTableText(buffer)
                );
            }
    );

    public MinigameNoticePayload(BlockPos pos, TableText message) {
        this(pos, "", message);
    }

    public MinigameNoticePayload {
        pos = Objects.requireNonNull(pos, "pos").immutable();
        sessionId = sessionId == null ? "" : sessionId;
        if (sessionId.length() > MinigameSnapshotPayload.MAX_UUID_LENGTH
                || !UUID_OR_EMPTY.matcher(sessionId).matches()) {
            throw new IllegalArgumentException("Invalid V3 notice sessionId");
        }
        Objects.requireNonNull(message, "message");
    }

    @Override
    public Type<MinigameNoticePayload> type() {
        return TYPE;
    }
}
