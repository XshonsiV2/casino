package com.xshonsi.cobbleroyale.merchant;

import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Rarity;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;

/** Registers the collectible pin items declared by the Cashier's original Royale series. */
final class RoyalePinSeries {
    static final String RESOURCE = "/data/cobbleroyale/merchants/rotating_royale_offers.json";
    private static final String ITEM_PREFIX = "cobbleroyale:royale_pin_";

    private RoyalePinSeries() {}

    static void registerExpandedPins(Map<String, RoyalePinItem> pins) {
        try (var input = Objects.requireNonNull(RoyalePinSeries.class.getResourceAsStream(RESOURCE), RESOURCE);
             var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            var offers = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("entries");
            for (var element : offers) {
                var offer = element.getAsJsonObject();
                if (!"cashier".equals(offer.get("role").getAsString())) {
                    continue;
                }
                String id = offer.get("rewardItemId").getAsString();
                if (!id.startsWith(ITEM_PREFIX)) {
                    throw new IllegalStateException("Invalid Royale pin " + id);
                }
                String species = id.substring(ITEM_PREFIX.length());
                if (pins.containsKey(species)) {
                    throw new IllegalStateException("Duplicate Royale pin " + id);
                }
                String grade = offer.get("rarity").getAsString();
                Rarity rarity = switch (grade) {
                    case "COMMON" -> Rarity.COMMON;
                    case "UNCOMMON" -> Rarity.UNCOMMON;
                    case "RARE" -> Rarity.RARE;
                    case "EPIC", "LEGENDARY", "EXCLUSIVE" -> Rarity.EPIC;
                    default -> throw new IllegalStateException("Invalid Royale pin rarity " + grade);
                };
                boolean foil = "LEGENDARY".equals(grade) || "EXCLUSIVE".equals(grade);
                RoyalePinItem pin = Registry.register(BuiltInRegistries.ITEM, CobbleRoyale.id("royale_pin_" + species),
                        new RoyalePinItem(rarity, foil, species));
                pins.put(species, pin);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read the Royale pin series", e);
        }
    }
}
