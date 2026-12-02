package com.xshonsi.cobbleroyale.mc.net;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.Cards;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.RouletteChip;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.RouletteState;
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
    void actionPreservesFullWagerPrecisionAndCanonicalBetOption() {
        String wager = "12345678901234567890123456789012";
        TableAction action = new TableAction(new BlockPos(-42, 64, 14), 180, "roulette_bet", wager, "corner:17-18-20-21");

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
            List.of(new TableControl("roulette_undo", new TableText("casino.cobbleroyale.action.roulette_undo"), ControlInput.NONE))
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
    void graphicalSnapshotKeepsVisibleCardsAndRouletteChipsAndHistory() {
        Card dealer = new Card(Card.Rank.QUEEN, Card.Suit.SPADES);
        Card own = new Card(Card.Rank.ACE, Card.Suit.HEARTS);
        TableSnapshot base = new TableSnapshot(BlockPos.ZERO, 14, "european_roulette", true, List.of(), List.of());
        RouletteState roulette = new RouletteState(
                true,
                List.of(
                        new RouletteChip("straight:17", 0, BigInteger.valueOf(10_000_000), true),
                        new RouletteChip("split:17-20", 2, BigInteger.valueOf(250_000), false),
                        new RouletteChip("outside:red", 1, BigInteger.valueOf(1_000), false)
                ),
                List.of(17, 0, 32, 36)
        );
        TableVisualSnapshot snapshot = new TableVisualSnapshot(base, new Cards(List.of(dealer), List.of(own), true), roulette);

        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            TableVisualSnapshot.CODEC.encode(buffer, snapshot);
            assertEquals(snapshot, TableVisualSnapshot.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void rejectsIncompatibleProtocolVersions() {
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            buffer.writeVarInt(1); // Legacy v1 version
            assertThrows(IllegalArgumentException.class, () -> TableAction.CODEC.decode(buffer));
            buffer.clear();
            buffer.writeVarInt(99);
            assertThrows(IllegalArgumentException.class, () -> TableSnapshot.CODEC.decode(buffer));
            buffer.clear();
            buffer.writeVarInt(1);
            assertThrows(IllegalArgumentException.class, () -> TableVisualSnapshot.CODEC.decode(buffer));
            buffer.clear();
            buffer.writeVarInt(1);
            assertThrows(IllegalArgumentException.class, () -> TableNotice.CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }

    @Test
    void invalidCardFacesAndUnboundedHandsAreRejected() {
        TableSnapshot base = new TableSnapshot(BlockPos.ZERO, 1, "poker", true, List.of(), List.of());
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            buffer.writeVarInt(CasinoNetworking.PROTOCOL_VERSION);
            TableSnapshot.CODEC.encode(buffer, base);
            buffer.writeVarInt(1);
            buffer.writeByte(52);
            assertThrows(IllegalArgumentException.class, () -> TableVisualSnapshot.CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
        Card card = new Card(Card.Rank.TWO, Card.Suit.CLUBS);
        assertThrows(IllegalArgumentException.class, () -> new Cards(List.of(), Collections.nCopies(22, card), false));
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
            new TableAction(BlockPos.ZERO, 0, "roulette_bet", "23".repeat(20), "straight:0")
        );
        assertThrows(IllegalArgumentException.class, () ->
            new TableAction(BlockPos.ZERO, 0, "roulette_bet", "1e5", "straight:0")
        );
        assertThrows(IllegalArgumentException.class, () ->
            new TableSnapshot(BlockPos.ZERO, 0, "slots", false,
                Collections.nCopies(65, new TableText("casino.cobbleroyale.result")), List.of()
            )
        );
        assertThrows(IllegalArgumentException.class, () ->
            new RouletteChip("split:1-5", 0, BigInteger.TEN, true)
        );
    }
}
