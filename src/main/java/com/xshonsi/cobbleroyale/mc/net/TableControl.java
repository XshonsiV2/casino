package com.xshonsi.cobbleroyale.mc.net;

import net.minecraft.network.FriendlyByteBuf;

import java.util.Objects;

public record TableControl(String action, TableText label, ControlInput input) {
    private static final ControlInput[] INPUTS = ControlInput.values();

    public TableControl {
        TableAction.validateId(action);
        Objects.requireNonNull(label);
        Objects.requireNonNull(input);
    }

    static TableControl read(FriendlyByteBuf buffer) {
        String action = buffer.readUtf(TableAction.MAX_ID_LENGTH);
        TableText label = TableText.read(buffer);
        int input = TableText.readCount(buffer, INPUTS.length - 1);
        return new TableControl(action, label, INPUTS[input]);
    }

    void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(action, TableAction.MAX_ID_LENGTH);
        label.write(buffer);
        buffer.writeVarInt(input.ordinal());
    }
}
