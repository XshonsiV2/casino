package com.xshonsi.cobbleroyale.mc.net.v3;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.v3.core.CardCode;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MinigamePayloadV3Test {
    @Test
    void actionPayloadRoundTripsWithoutOrdinals() {
        MinigameActionPayload action = new MinigameActionPayload(
                new BlockPos(12, 65, -8), UUID.randomUUID().toString(), 99L, "boule", "select_zone", "outside:red"
        );
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            MinigameActionPayload.CODEC.encode(buf, action);
            MinigameActionPayload decoded = MinigameActionPayload.CODEC.decode(buf);
            assertEquals(action, decoded);
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    @Test
    void snapshotPayloadRoundTripsPublicAndPrivateSections() {
        Map<String, String> pub = new LinkedHashMap<>();
        pub.put("street", "flop");
        pub.put("pot", "120");
        Map<String, String> priv = new LinkedHashMap<>();
        priv.put("own_stack", "940");
        priv.put("own_best_rank", "two_pair");
        MinigameSnapshotPayload snapshot = new MinigameSnapshotPayload(
                new BlockPos(-4, 70, 22), 14L, "omaha",
                UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                "playing", true, 125, 2, 6, true,
                pub, priv,
                List.of("AS", "KS", "7D"),
                List.of("AH", "KD", "9S", "8C"),
                List.of(new TableText("casino.cobbleroyale.phase.playing")),
                List.of(
                        MinigameControl.button("fold", new TableText("casino.cobbleroyale.action.fold")),
                        MinigameControl.integerInput("raise", new TableText("casino.cobbleroyale.action.raise"), "40-100")
                )
        );
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            MinigameSnapshotPayload.CODEC.encode(buf, snapshot);
            MinigameSnapshotPayload decoded = MinigameSnapshotPayload.CODEC.decode(buf);
            assertEquals(snapshot, decoded);
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    @Test
    void noticePayloadRoundTripsAndRejectsWrongProtocolVersion() {
        MinigameNoticePayload notice = new MinigameNoticePayload(
                BlockPos.ZERO, UUID.randomUUID().toString(), new TableText("casino.cobbleroyale.action.invalid")
        );
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            MinigameNoticePayload.CODEC.encode(buf, notice);
            assertEquals(notice, MinigameNoticePayload.CODEC.decode(buf));
            assertEquals(0, buf.readableBytes());

            buf.clear();
            buf.writeVarInt(3); // old v3 alpha rejected by v3.1 (protocol 4) codec
            assertThrows(IllegalArgumentException.class, () -> MinigameActionPayload.CODEC.decode(buf));
            buf.clear();
            buf.writeVarInt(99);
            assertThrows(IllegalArgumentException.class, () -> MinigameSnapshotPayload.CODEC.decode(buf));
            buf.clear();
            buf.writeVarInt(2);
            assertThrows(IllegalArgumentException.class, () -> MinigameNoticePayload.CODEC.decode(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void rejectsOversizedOrMalformedPayloadsAndInvalidCards() {
        String sid = UUID.randomUUID().toString();
        assertThrows(IllegalArgumentException.class, () ->
                new MinigameActionPayload(BlockPos.ZERO, sid, -1, "coin_flip", "flip", "crown"));
        assertThrows(IllegalArgumentException.class, () ->
                new MinigameActionPayload(BlockPos.ZERO, "not-a-valid-uuid!", 0, "coin_flip", "flip", "crown"));
        assertThrows(IllegalArgumentException.class, () ->
                new MinigameActionPayload(BlockPos.ZERO, sid, 0, "BAD-ID", "flip", "crown"));
        assertThrows(IllegalArgumentException.class, () ->
                new MinigameActionPayload(BlockPos.ZERO, sid, 0, "coin_flip", "flip", "a".repeat(65)));
        assertThrows(IllegalArgumentException.class, () ->
                new MinigameControl("flip", new TableText("casino.cobbleroyale.action.join"), "ordinal_0", ""));
        assertThrows(IllegalArgumentException.class, () ->
                new MinigameSnapshotPayload(BlockPos.ZERO, 0, "hilo", "", "", "playing", true,
                        0, 1, 1, true, Map.of(), Map.of(), List.of("ZZ"), List.of(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () ->
                new MinigameSnapshotPayload(BlockPos.ZERO, 0, "hilo", "", "", "playing", true,
                        0, 1, 1, true, Map.of(), Map.of(), Collections.nCopies(25, "AS"), List.of(), List.of(), List.of()));
    }

    @Test
    void cardCodeRoundTripsAll52CardsAndCatalogHasAllTwelveGames() {
        for (Card.Suit suit : Card.Suit.values()) {
            for (Card.Rank rank : Card.Rank.values()) {
                Card card = new Card(rank, suit);
                assertEquals(card, CardCode.decode(CardCode.encode(card)));
            }
        }
        assertEquals(12, MinigameId.values().length);
        for (MinigameId id : MinigameId.values()) {
            assertEquals(id, MinigameId.byId(id.id()));
            assertNotNull(id.rootBlockId());
            assertTrue(id.width() >= 4 && id.depth() >= 3 && id.height() >= 2);
            assertEquals(id.maxSeats(), id.seats().size());
        }
    }
}
