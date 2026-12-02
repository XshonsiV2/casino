package com.xshonsi.cobbleroyale.mc.net;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Card faces and roulette board chips are projected by the server for the recipient of this snapshot. */
public record TableVisualSnapshot(TableSnapshot table, Cards cards, RouletteState roulette)
        implements CustomPacketPayload {

    private static final Card.Rank[] RANKS = Card.Rank.values();
    private static final Card.Suit[] SUITS = Card.Suit.values();
    private static final int MAX_CARDS = 21;
    public static final int MAX_ROULETTE_CHIPS = 288;
    public static final int MAX_ROULETTE_HISTORY = 12;
    private static final int MAX_COLOR_INDEX = 15;

    public static final Type<TableVisualSnapshot> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "table_visual_snapshot_v2")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, TableVisualSnapshot> CODEC = StreamCodec.of(
            (buffer, snapshot) -> {
                buffer.writeVarInt(CasinoNetworking.PROTOCOL_VERSION);
                TableSnapshot.CODEC.encode(buffer, snapshot.table);
                writeCards(buffer, snapshot.cards.shared);
                writeCards(buffer, snapshot.cards.own);
                buffer.writeBoolean(snapshot.cards.hiddenDealerCard);
                writeRoulette(buffer, snapshot.roulette);
            },
            buffer -> {
                CasinoNetworking.requireProtocolVersion(buffer.readVarInt());
                TableSnapshot table = TableSnapshot.CODEC.decode(buffer);
                Cards cards = new Cards(readCards(buffer), readCards(buffer), buffer.readBoolean());
                RouletteState roulette = readRoulette(buffer);
                return new TableVisualSnapshot(table, cards, roulette);
            }
    );

    public TableVisualSnapshot(TableSnapshot table, Cards cards) {
        this(table, cards, RouletteState.EMPTY);
    }

    public TableVisualSnapshot {
        Objects.requireNonNull(table, "table");
        Objects.requireNonNull(cards, "cards");
        Objects.requireNonNull(roulette, "roulette");
    }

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

    public record RouletteChip(String betId, int colorIndex, BigInteger amount, boolean mine) {
        public RouletteChip {
            Bet.fromId(Objects.requireNonNull(betId, "betId"));
            if (colorIndex < 0 || colorIndex > MAX_COLOR_INDEX) {
                throw new IllegalArgumentException("Invalid chip color index");
            }
            if (amount == null || amount.signum() <= 0 || amount.toString().length() > TableAction.MAX_AMOUNT_LENGTH) {
                throw new IllegalArgumentException("Invalid chip amount");
            }
        }
    }

    public record RouletteState(boolean bettingOpen, List<RouletteChip> chips, List<Integer> history) {
        public static final RouletteState EMPTY = new RouletteState(false, List.of(), List.of());

        public RouletteState {
            chips = List.copyOf(chips);
            history = List.copyOf(history);
            if (chips.size() > MAX_ROULETTE_CHIPS || history.size() > MAX_ROULETTE_HISTORY) {
                throw new IllegalArgumentException("Too much roulette visual data");
            }
            for (int pocket : history) {
                if (pocket < 0 || pocket > Pocket.DOUBLE_ZERO.number()) {
                    throw new IllegalArgumentException("Invalid roulette history pocket: " + pocket);
                }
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

    private static RouletteState readRoulette(RegistryFriendlyByteBuf buffer) {
        boolean bettingOpen = buffer.readBoolean();
        int chipCount = TableText.readCount(buffer, MAX_ROULETTE_CHIPS);
        List<RouletteChip> chips = new ArrayList<>(chipCount);
        for (int i = 0; i < chipCount; i++) {
            String betId = buffer.readUtf(TableAction.MAX_OPTION_LENGTH);
            int colorIndex = buffer.readVarInt();
            String amountStr = buffer.readUtf(TableAction.MAX_AMOUNT_LENGTH);
            if (!TableAction.isPositiveAmount(amountStr)) {
                throw new IllegalArgumentException("Invalid roulette chip wager");
            }
            boolean mine = buffer.readBoolean();
            chips.add(new RouletteChip(betId, colorIndex, new BigInteger(amountStr), mine));
        }
        int historyCount = TableText.readCount(buffer, MAX_ROULETTE_HISTORY);
        List<Integer> history = new ArrayList<>(historyCount);
        for (int i = 0; i < historyCount; i++) {
            history.add((int) buffer.readUnsignedByte());
        }
        return new RouletteState(bettingOpen, chips, history);
    }

    private static void writeRoulette(RegistryFriendlyByteBuf buffer, RouletteState state) {
        buffer.writeBoolean(state.bettingOpen);
        buffer.writeVarInt(state.chips.size());
        for (RouletteChip chip : state.chips) {
            buffer.writeUtf(chip.betId, TableAction.MAX_OPTION_LENGTH);
            buffer.writeVarInt(chip.colorIndex);
            buffer.writeUtf(chip.amount.toString(), TableAction.MAX_AMOUNT_LENGTH);
            buffer.writeBoolean(chip.mine);
        }
        buffer.writeVarInt(state.history.size());
        for (int pocket : state.history) {
            buffer.writeByte(pocket);
        }
    }

    @Override
    public Type<TableVisualSnapshot> type() {
        return TYPE;
    }
}
