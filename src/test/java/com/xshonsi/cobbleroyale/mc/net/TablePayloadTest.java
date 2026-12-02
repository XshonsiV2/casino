package com.xshonsi.cobbleroyale.mc.net;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class TablePayloadTest {
    @Test
    void actionPreservesFullWagerPrecisionAndDoubleZero() {
        String wager = "12345678901234567890123456789012";
        TableAction action = new TableAction(new BlockPos(-42, 64, 14), 180, "bet_exact", wager, "00");

        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            TableAction.CODEC.encode(buffer, action);
            TableAction decoded = TableAction.CODEC.decode(buffer);
            assertEquals(action, decoded);
            assertEquals(new BigInteger(wager), decoded.amountValue());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void snapshotRoundTripsControlsAndLocalizedArguments() {
        TableSnapshot snapshot = new TableSnapshot(
            BlockPos.ZERO, 42, "american_roulette", true,
            List.of(new TableText("casino.cobbleroyale.result", "Lucía", "00")),
            List.of(new TableControl("bet_exact", new TableText("casino.cobbleroyale.action.bet_exact"), ControlInput.WAGER_AND_OPTION))
        );
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            TableSnapshot.CODEC.encode(buffer, snapshot);
            assertEquals(snapshot, TableSnapshot.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void noticeUsesTheSameLocalizedWireFormat() {
        TableNotice notice = new TableNotice(
            new BlockPos(6, 2, -5),
            TableText.withTranslatedArgs("casino.cobbleroyale.result.slots", "casino.cobbleroyale.symbol.star")
        );
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            TableNotice.CODEC.encode(buffer, notice);
            assertEquals(notice, TableNotice.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void rejectsMalformedActionAndOversizedSnapshot() {
        assertThrows(IllegalArgumentException.class, () ->
            new TableAction(BlockPos.ZERO, 0, "bet_exact", "23".repeat(20), "0")
        );
        assertThrows(IllegalArgumentException.class, () ->
            new TableAction(BlockPos.ZERO, 0, "bet_exact", "1e5", "0")
        );
        assertThrows(IllegalArgumentException.class, () ->
            new TableSnapshot(BlockPos.ZERO, 0, "slots", false,
                Collections.nCopies(65, new TableText("casino.cobbleroyale.result")), List.of()
            )
        );
    }
}
