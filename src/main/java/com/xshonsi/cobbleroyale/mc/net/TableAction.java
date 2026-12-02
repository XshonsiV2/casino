package com.xshonsi.cobbleroyale.mc.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.regex.Pattern;

public record TableAction(BlockPos pos, long revision, String action, String amount, String option)
    implements CustomPacketPayload {

    static final int MAX_ID_LENGTH = 40;
    public static final int MAX_AMOUNT_LENGTH = 32;
    public static final int MAX_OPTION_LENGTH = 40;
    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_]+");
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("[0-9]*");
    private static final Pattern OPTION_PATTERN = Pattern.compile("[a-zA-Z0-9_:-]*");

    public static final Type<TableAction> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath("cobbleroyale", "table_action_v2")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, TableAction> CODEC = StreamCodec.of(
        (buffer, action) -> {
            buffer.writeVarInt(CasinoNetworking.PROTOCOL_VERSION);
            buffer.writeBlockPos(action.pos);
            buffer.writeVarLong(action.revision);
            buffer.writeUtf(action.action, MAX_ID_LENGTH);
            buffer.writeUtf(action.amount, MAX_AMOUNT_LENGTH);
            buffer.writeUtf(action.option, MAX_OPTION_LENGTH);
        },
        buffer -> {
            CasinoNetworking.requireProtocolVersion(buffer.readVarInt());
            return new TableAction(
                buffer.readBlockPos(),
                buffer.readVarLong(),
                buffer.readUtf(MAX_ID_LENGTH),
                buffer.readUtf(MAX_AMOUNT_LENGTH),
                buffer.readUtf(MAX_OPTION_LENGTH)
            );
        }
    );

    public TableAction {
        pos = pos.immutable();
        validateId(action);
        if (revision < 0) {
            throw new IllegalArgumentException("Invalid table revision");
        }
        if (amount.length() > MAX_AMOUNT_LENGTH || !AMOUNT_PATTERN.matcher(amount).matches()) {
            throw new IllegalArgumentException("Invalid table wager");
        }
        if (option.length() > MAX_OPTION_LENGTH || !OPTION_PATTERN.matcher(option).matches()) {
            throw new IllegalArgumentException("Invalid table option");
        }
    }

    public BigInteger amountValue() {
        return amount.isEmpty() ? BigInteger.ZERO : new BigInteger(amount);
    }

    public static boolean isPositiveAmount(String input) {
        if (input.isEmpty() || input.length() > MAX_AMOUNT_LENGTH || !AMOUNT_PATTERN.matcher(input).matches()) {
            return false;
        }
        return new BigInteger(input).signum() > 0;
    }

    static void validateId(String id) {
        if (id.length() > MAX_ID_LENGTH || !ID_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException("Invalid table identifier");
        }
    }

    @Override
    public Type<TableAction> type() {
        return TYPE;
    }
}
