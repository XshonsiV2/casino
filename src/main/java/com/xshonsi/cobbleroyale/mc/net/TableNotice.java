package com.xshonsi.cobbleroyale.mc.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

public record TableNotice(BlockPos pos, TableText text) implements CustomPacketPayload {
    public static final Type<TableNotice> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath("cobbleroyale", "table_notice_v2")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, TableNotice> CODEC = StreamCodec.of(
        (buffer, notice) -> {
            buffer.writeVarInt(CasinoNetworking.PROTOCOL_VERSION);
            buffer.writeBlockPos(notice.pos);
            notice.text.write(buffer);
        },
        buffer -> {
            CasinoNetworking.requireProtocolVersion(buffer.readVarInt());
            return new TableNotice(buffer.readBlockPos(), TableText.read(buffer));
        }
    );

    public TableNotice {
        pos = pos.immutable();
        Objects.requireNonNull(text);
    }

    @Override
    public Type<TableNotice> type() {
        return TYPE;
    }
}
