package com.xshonsi.cobbleroyale.mc.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record TableSnapshot(
    BlockPos pos,
    long revision,
    String game,
    boolean open,
    List<TableText> lines,
    List<TableControl> controls
) implements CustomPacketPayload {

    private static final int MAX_LINES = 64;
    private static final int MAX_CONTROLS = 64;

    public static final Type<TableSnapshot> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath("cobbleroyale", "table_snapshot_v2")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, TableSnapshot> CODEC = StreamCodec.of(
        TableSnapshot::write, TableSnapshot::read
    );

    public TableSnapshot {
        pos = pos.immutable();
        TableAction.validateId(game);
        if (revision < 0) {
            throw new IllegalArgumentException("Invalid table revision");
        }
        lines = List.copyOf(lines);
        controls = List.copyOf(controls);
        if (lines.size() > MAX_LINES || controls.size() > MAX_CONTROLS) {
            throw new IllegalArgumentException("Too much table data");
        }
    }

    private static TableSnapshot read(RegistryFriendlyByteBuf buffer) {
        CasinoNetworking.requireProtocolVersion(buffer.readVarInt());
        BlockPos pos = buffer.readBlockPos();
        long revision = buffer.readVarLong();
        String game = buffer.readUtf(TableAction.MAX_ID_LENGTH);
        boolean open = buffer.readBoolean();

        int lineCount = TableText.readCount(buffer, MAX_LINES);
        List<TableText> lines = new ArrayList<>(lineCount);
        for (int i = 0; i < lineCount; i++) {
            lines.add(TableText.read(buffer));
        }

        int controlCount = TableText.readCount(buffer, MAX_CONTROLS);
        List<TableControl> controls = new ArrayList<>(controlCount);
        for (int i = 0; i < controlCount; i++) {
            controls.add(TableControl.read(buffer));
        }
        return new TableSnapshot(pos, revision, game, open, lines, controls);
    }

    private static void write(RegistryFriendlyByteBuf buffer, TableSnapshot snapshot) {
        buffer.writeVarInt(CasinoNetworking.PROTOCOL_VERSION);
        buffer.writeBlockPos(snapshot.pos);
        buffer.writeVarLong(snapshot.revision);
        buffer.writeUtf(snapshot.game, TableAction.MAX_ID_LENGTH);
        buffer.writeBoolean(snapshot.open);
        buffer.writeVarInt(snapshot.lines.size());
        for (TableText line : snapshot.lines) {
            line.write(buffer);
        }
        buffer.writeVarInt(snapshot.controls.size());
        for (TableControl control : snapshot.controls) {
            control.write(buffer);
        }
    }

    @Override
    public Type<TableSnapshot> type() {
        return TYPE;
    }
}
