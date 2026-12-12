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

    @Test
    void soldOutCapsuleOddsMatchTheServerValidatedPopulation() {
        var first = new PokemonRewardCatalog.RawEntry(1, "bonus", "rattata", 5, 18, "default", 7);
        var duplicate = new PokemonRewardCatalog.RawEntry(2, "bonus", "rattata", 12, 20, "boosted", 3);
        var second = new PokemonRewardCatalog.RawEntry(3, "bonus", "alolan_rattata", 6, 18, "default", 2);
        var excluded = new PokemonRewardCatalog.RawEntry(4, "bonus", "absent", 5, 18, "default", 100);
        var entries = List.of(
                new PokemonRewardCatalog.ValidatedEntry(first, "Rattata", "rattata", true, ""),
                new PokemonRewardCatalog.ValidatedEntry(duplicate, "Rattata", "rattata", true, ""),
                new PokemonRewardCatalog.ValidatedEntry(second, "Rattata", "rattata alolan", true, ""),
                new PokemonRewardCatalog.ValidatedEntry(excluded, "", "", false, "Missing"));
        var probabilities = PokemonRewardCatalog.speciesOdds(entries).get("bonus");
        assertEquals(List.of(new MerchantNetworking.SpeciesOdds("rattata", 10, 12),
                new MerchantNetworking.SpeciesOdds("alolan_rattata", 2, 12)), probabilities);
        var offer = new OfferView("capsule", "capsules", "GACHA_POKEMON", "cobbleroyale:royale_capsule_bonus",
                1, 70_000, "", 0, 0, 1, "ACTIVE", "active", "", "bonus", "exclusive", probabilities);
        var snapshot = new SnapshotPayload(12, "mr_lucky", "mr_lucky", 0, "100000", "token", 6, true,
                List.of(offer), 100, 86_400_100L, 200);
        assertEquals(snapshot, roundTrip(SnapshotPayload.CODEC, snapshot));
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
