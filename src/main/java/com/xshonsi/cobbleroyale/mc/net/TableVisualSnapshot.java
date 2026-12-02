package com.xshonsi.cobbleroyale.mc.net;

import com.xshonsi.cobbleroyale.game.cards.Card;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** Card faces are projected by the server for the recipient of this snapshot. */
public record TableVisualSnapshot(TableSnapshot table, Cards cards) implements CustomPacketPayload {
    private static final Card.Rank[] RANKS = Card.Rank.values();
    private static final Card.Suit[] SUITS = Card.Suit.values();
    private static final int MAX_CARDS = 21;

    public static final Type<TableVisualSnapshot> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "table_visual_snapshot")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, TableVisualSnapshot> CODEC = StreamCodec.of(
            (buffer, snapshot) -> {
                TableSnapshot.CODEC.encode(buffer, snapshot.table);
                writeCards(buffer, snapshot.cards.shared);
                writeCards(buffer, snapshot.cards.own);
                buffer.writeBoolean(snapshot.cards.hiddenDealerCard);
            },
            buffer -> new TableVisualSnapshot(TableSnapshot.CODEC.decode(buffer),
                    new Cards(readCards(buffer), readCards(buffer), buffer.readBoolean()))
    );

    public record Cards(List<Card> shared, List<Card> own, boolean hiddenDealerCard) {
        public static final Cards EMPTY = new Cards(List.of(), List.of(), false);

        public Cards {
            shared = List.copyOf(shared);
            own = List.copyOf(own);
            if (shared.size() > MAX_CARDS || own.size() > MAX_CARDS) {
                throw new IllegalArgumentException("Too many visible cards");
            }
        }
    }

    private static List<Card> readCards(RegistryFriendlyByteBuf buffer) {
        int count = TableText.readCount(buffer, MAX_CARDS);
        List<Card> cards = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            int value = buffer.readUnsignedByte();
            if (value >= RANKS.length * SUITS.length) {
                throw new IllegalArgumentException("Invalid card face");
            }
            cards.add(new Card(RANKS[value / SUITS.length], SUITS[value % SUITS.length]));
        }
        return cards;
    }

    private static void writeCards(RegistryFriendlyByteBuf buffer, List<Card> cards) {
        buffer.writeVarInt(cards.size());
        for (Card card : cards) {
            buffer.writeByte(card.rank().ordinal() * SUITS.length + card.suit().ordinal());
        }
    }

    @Override
    public Type<TableVisualSnapshot> type() {
        return TYPE;
    }
}
