package com.xshonsi.cobbleroyale.merchant;

import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.OfferView;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.PurchaseRequestPayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.SnapshotPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RotatingMerchantWireTest {
    @Test
    void snapshotPreservesCycleDeadlineStockAndRarity() {
        OfferView available = view("rare", 2);
        OfferView soldOut = view("exclusive", 0);
        SnapshotPayload expected = new SnapshotPayload(42, "banker", "entity.cobbleroyale.banker", 0xFFD5B667,
                "500000", "new-cycle-token", 5, false, List.of(available, soldOut),
                1_797_027_200_000L, 1_797_041_600_000L, 1_797_027_200_001L);

        SnapshotPayload actual = roundTrip(SnapshotPayload.CODEC, expected);

        assertEquals(expected, actual);
        assertTrue(actual.offers().getFirst().active());
        assertFalse(actual.offers().getLast().active());
        assertTrue(actual.offers().getLast().soldOut());
    }

    @Test
    void purchasePreservesTheCycleConfirmedByTheClient() {
        PurchaseRequestPayload expected = new PurchaseRequestPayload(42, "rotating_banker_rare", 5,
                "new-cycle-token", "independent-client-nonce", 1_797_027_200_000L);

        assertEquals(expected, roundTrip(PurchaseRequestPayload.CODEC, expected));
    }

    private static OfferView view(String rarity, int remainingStock) {
        return new OfferView("rotating_banker_" + rarity, "specialty_banker", "CD_FOR_ITEM", "cobblemon:armor_fossil",
                1, 22_000, "", 0, remainingStock, 3, "ACTIVE", "screen.cobbleroyale.merchant.status.active",
                "", "cobblemon", rarity);
    }

    private static <T> T roundTrip(StreamCodec<FriendlyByteBuf, T> codec, T value) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            codec.encode(buffer, value);
            T actual = codec.decode(buffer);
            assertFalse(buffer.isReadable());
            return actual;
        } finally {
            buffer.release();
        }
    }
}
