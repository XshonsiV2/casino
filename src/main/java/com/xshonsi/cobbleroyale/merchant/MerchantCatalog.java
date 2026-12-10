package com.xshonsi.cobbleroyale.merchant;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Authoritative merchant catalog containing:
 * 1. All 131 exact rows extracted statically from the functional reference JAR (categorized strictly
 *    as ITEM_FOR_ITEM, CD_FOR_ITEM, DIRECT_TRADE_POKEMON, GACHA_POKEMON, or ITEM_GACHA).
 * 2. Safe 1-way ITEM_FOR_ITEM barters using strictly audited Cobblemon items (zero reverse conversion,
 *    zero arbitrage cycles, zero second currency).
 *
 * Every offer is validated against real item registries, optional mod presence, and fail-closed gates.
 */
public final class MerchantCatalog {
    public static final int CATALOG_VERSION = 3;
    private static final String RESOURCE_PATH = "/data/cobbleroyale/merchants/reference_trades_defaults.json";

    private record Replacement(String category, String item, long priceCd, String dep, String tradeClass, String pool, Integer maxStock) {}
    private static final Map<Integer, Replacement> REPLACEMENTS = loadReplacements();

    public enum TradeClass {
        ITEM_FOR_ITEM,
        CD_FOR_ITEM,
        DIRECT_TRADE_POKEMON,
        GACHA_POKEMON,
        ITEM_GACHA
    }

    public enum OfferStatus {
        ACTIVE("screen.cobbleroyale.merchant.status.active"),
        LOCKED_GATE_CD("screen.cobbleroyale.merchant.status.gate_cd"),
        LOCKED_GATE_POKEMON("screen.cobbleroyale.merchant.status.gate_pokemon"),
        LOCKED_MISSING_DEP("screen.cobbleroyale.merchant.status.missing_dep"),
        LOCKED_NOT_COPIED("screen.cobbleroyale.merchant.status.not_copied"),
        LOCKED_DISABLED_REF("screen.cobbleroyale.merchant.status.disabled_ref"),
        LOCKED_INVALID_ITEM("screen.cobbleroyale.merchant.status.invalid_item"),
        LOCKED_ROLE_DISABLED("screen.cobbleroyale.merchant.err.invalid");

        private final String translationKey;

        OfferStatus(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }

        public boolean purchasable() {
            return this == ACTIVE;
        }
    }

    public record OfferDefinition(
            int sourceRowIndex,
            String offerId,
            MerchantRole role,
            String category,
            TradeClass tradeClass,
            String rewardItemId,
            int rewardQuantity,
            long referencePriceCd,
            String costItemId,
            int costQuantity,
            boolean referenceEnabledByDefault,
            String dependencyModId,
            String pokemonPoolId,
            int maxStock,
            String notes
    ) {
        public boolean isReferenceRow() {
            return sourceRowIndex > 0;
        }
    }

    public record ResolvedOffer(
            OfferDefinition definition,
            OfferStatus status,
            long effectivePriceCd,
            int remainingStock,
            String statusReason
    ) {
        public boolean active() {
            return status.purchasable() && remainingStock > 0;
        }
    }

    private final List<OfferDefinition> allOffers;
    private final Map<String, OfferDefinition> byId;
    private final Map<MerchantRole, List<OfferDefinition>> byRole;

    private static volatile MerchantCatalog INSTANCE;

    public static MerchantCatalog get() {
        MerchantCatalog current = INSTANCE;
        if (current == null) {
            synchronized (MerchantCatalog.class) {
                current = INSTANCE;
                if (current == null) {
                    current = loadDefault();
                    INSTANCE = current;
                }
            }
        }
        return current;
    }

    public static MerchantCatalog loadDefault() {
        List<OfferDefinition> offers = new ArrayList<>();
        try (InputStream in = MerchantCatalog.class.getResourceAsStream(RESOURCE_PATH)) {
            if (in == null) {
                throw new IllegalStateException("Missing bundled merchant catalog resource: " + RESOURCE_PATH);
            }
            JsonObject root = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
            JsonArray entries = root.getAsJsonArray("entries");
            for (JsonElement el : entries) {
                JsonObject obj = el.getAsJsonObject();
                int rowIndex = obj.get("rowIndex").getAsInt();
                String offerId = obj.get("offerId").getAsString();
                MerchantRole role = MerchantRole.byKey(obj.get("role").getAsString())
                        .orElseThrow(() -> new IllegalStateException("Unknown role in catalog: " + obj.get("role")));
                String category = obj.get("category").getAsString();
                TradeClass tradeClass = TradeClass.valueOf(obj.get("tradeClass").getAsString());
                String sourceItemId = obj.get("sourceItemId").getAsString();
                int quantity = obj.get("quantity").getAsInt();
                long priceCd = obj.get("referencePriceCd").getAsLong();
                boolean enabledRef = obj.get("referenceEnabledByDefault").getAsBoolean();
                String dep = obj.get("dependencyModId").getAsString();
                String notes = obj.get("notes").getAsString();
                String pool = tradeClass == TradeClass.GACHA_POKEMON ? mapGachaponToPool(sourceItemId) : "";
                offers.add(new OfferDefinition(
                        rowIndex, offerId, role, category, tradeClass,
                        sourceItemId, quantity, priceCd,
                        "", 0, enabledRef, dep, pool, 16, notes));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load bundled merchant catalog", e);
        }

        // Safe 1-way ITEM_FOR_ITEM showcase offers using ONLY audited native Cobblemon items (zero arbitrage, zero invented items)
        offers.add(new OfferDefinition(0, "barter_battle_sitrus", MerchantRole.BATTLE_GEAR, "Barter (1-Way)",
                TradeClass.ITEM_FOR_ITEM, "cobblemon:sitrus_berry", 4, 0L,
                "minecraft:emerald", 2, true, "cobblemon", "", 16,
                "Safe 1-way vanilla-to-Cobblemon barter using audited Sitrus Berry (no reverse trade)"));
        offers.add(new OfferDefinition(0, "barter_battle_muscle_band", MerchantRole.BATTLE_GEAR, "Barter (1-Way)",
                TradeClass.ITEM_FOR_ITEM, "cobblemon:muscle_band", 1, 0L,
                "minecraft:emerald", 8, true, "cobblemon", "", 8,
                "Safe 1-way barter using audited Muscle Band (no reverse trade)"));
        offers.add(new OfferDefinition(0, "barter_battle_wise_glasses", MerchantRole.BATTLE_GEAR, "Barter (1-Way)",
                TradeClass.ITEM_FOR_ITEM, "cobblemon:wise_glasses", 1, 0L,
                "minecraft:emerald", 8, true, "cobblemon", "", 8,
                "Safe 1-way barter using audited Wise Glasses (no reverse trade)"));
        offers.add(new OfferDefinition(0, "barter_prize_helix_fossil", MerchantRole.PRIZE_DEALER, "Fossil Barter (1-Way)",
                TradeClass.ITEM_FOR_ITEM, "cobblemon:helix_fossil", 1, 0L,
                "minecraft:diamond", 6, true, "cobblemon", "", 4,
                "Safe 1-way barter using audited Helix Fossil (no reverse trade)"));
        offers.add(new OfferDefinition(0, "barter_prize_dome_fossil", MerchantRole.PRIZE_DEALER, "Fossil Barter (1-Way)",
                TradeClass.ITEM_FOR_ITEM, "cobblemon:dome_fossil", 1, 0L,
                "minecraft:diamond", 6, true, "cobblemon", "", 4,
                "Safe 1-way barter using audited Dome Fossil (no reverse trade)"));
        offers.add(new OfferDefinition(0, "barter_prize_old_amber", MerchantRole.PRIZE_DEALER, "Fossil Barter (1-Way)",
                TradeClass.ITEM_FOR_ITEM, "cobblemon:old_amber_fossil", 1, 0L,
                "minecraft:diamond", 10, true, "cobblemon", "", 4,
                "Safe 1-way barter using audited Old Amber Fossil (no reverse trade)"));

        // Direct Featured Pokemon Contracts on Prize Dealer (classic Game Corner showcase, delivered as SIGKILL-durable Royale Contracts)
        offers.add(new OfferDefinition(0, "direct_prize_eevee", MerchantRole.PRIZE_DEALER, "Featured Pokemon",
                TradeClass.DIRECT_TRADE_POKEMON, "cobbleroyale:royale_contract_eevee", 1, 75_000L,
                "", 0, true, "cobblemon", "eevee", 4,
                "Direct Royale Pokemon Contract: Eevee Lv.15 (20 IVs, boosted Shiny 1/512)"));
        offers.add(new OfferDefinition(0, "direct_prize_scyther", MerchantRole.PRIZE_DEALER, "Featured Pokemon",
                TradeClass.DIRECT_TRADE_POKEMON, "cobbleroyale:royale_contract_scyther", 1, 65_000L,
                "", 0, true, "cobblemon", "scyther", 4,
                "Direct Royale Pokemon Contract: Scyther Lv.20 (20 IVs, boosted Shiny 1/512)"));
        offers.add(new OfferDefinition(0, "direct_prize_dratini", MerchantRole.PRIZE_DEALER, "Featured Pokemon",
                TradeClass.DIRECT_TRADE_POKEMON, "cobbleroyale:royale_contract_dratini", 1, 120_000L,
                "", 0, true, "cobblemon", "dratini", 4,
                "Direct Royale Pokemon Contract: Dratini Lv.20 (22 IVs, boosted Shiny 1/512)"));
        offers.add(new OfferDefinition(0, "direct_prize_rotom", MerchantRole.PRIZE_DEALER, "Featured Pokemon",
                TradeClass.DIRECT_TRADE_POKEMON, "cobbleroyale:royale_contract_rotom", 1, 180_000L,
                "", 0, true, "cobblemon", "rotom", 3,
                "Direct Royale Pokemon Contract: Rotom Lv.25 (22 IVs, boosted Shiny 1/512)"));
        offers.add(new OfferDefinition(0, "direct_prize_ditto", MerchantRole.PRIZE_DEALER, "Featured Pokemon",
                TradeClass.DIRECT_TRADE_POKEMON, "cobbleroyale:royale_contract_ditto", 1, 220_000L,
                "", 0, true, "cobblemon", "ditto", 3,
                "Direct Royale Pokemon Contract: Ditto Lv.25 (24 IVs, boosted Shiny 1/512)"));
        offers.add(new OfferDefinition(0, "direct_prize_porygon", MerchantRole.PRIZE_DEALER, "Featured Pokemon",
                TradeClass.DIRECT_TRADE_POKEMON, "cobbleroyale:royale_contract_porygon", 1, 250_000L,
                "", 0, true, "cobblemon", "porygon", 2,
                "Direct Royale Pokemon Contract: Porygon Lv.25 (24 IVs, boosted Shiny 1/512)"));

        // Native Cobblemon Evolution Stones & Ability Tools on TM Instructor (active even without tmcraft)
        offers.add(new OfferDefinition(0, "native_tm_fire_stone", MerchantRole.TM_INSTRUCTOR, "Evolution Stones",
                TradeClass.CD_FOR_ITEM, "cobblemon:fire_stone", 1, 15_000L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon evolution supply"));
        offers.add(new OfferDefinition(0, "native_tm_water_stone", MerchantRole.TM_INSTRUCTOR, "Evolution Stones",
                TradeClass.CD_FOR_ITEM, "cobblemon:water_stone", 1, 15_000L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon evolution supply"));
        offers.add(new OfferDefinition(0, "native_tm_thunder_stone", MerchantRole.TM_INSTRUCTOR, "Evolution Stones",
                TradeClass.CD_FOR_ITEM, "cobblemon:thunder_stone", 1, 15_000L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon evolution supply"));
        offers.add(new OfferDefinition(0, "native_tm_leaf_stone", MerchantRole.TM_INSTRUCTOR, "Evolution Stones",
                TradeClass.CD_FOR_ITEM, "cobblemon:leaf_stone", 1, 15_000L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon evolution supply"));
        offers.add(new OfferDefinition(0, "native_tm_moon_stone", MerchantRole.TM_INSTRUCTOR, "Evolution Stones",
                TradeClass.CD_FOR_ITEM, "cobblemon:moon_stone", 1, 20_000L, "", 0, true, "cobblemon", "", 12, "Native Cobblemon evolution supply"));
        offers.add(new OfferDefinition(0, "native_tm_sun_stone", MerchantRole.TM_INSTRUCTOR, "Evolution Stones",
                TradeClass.CD_FOR_ITEM, "cobblemon:sun_stone", 1, 20_000L, "", 0, true, "cobblemon", "", 12, "Native Cobblemon evolution supply"));
        offers.add(new OfferDefinition(0, "native_tm_dusk_stone", MerchantRole.TM_INSTRUCTOR, "Evolution Stones",
                TradeClass.CD_FOR_ITEM, "cobblemon:dusk_stone", 1, 25_000L, "", 0, true, "cobblemon", "", 10, "Native Cobblemon evolution supply"));
        offers.add(new OfferDefinition(0, "native_tm_shiny_stone", MerchantRole.TM_INSTRUCTOR, "Evolution Stones",
                TradeClass.CD_FOR_ITEM, "cobblemon:shiny_stone", 1, 25_000L, "", 0, true, "cobblemon", "", 10, "Native Cobblemon evolution supply"));
        offers.add(new OfferDefinition(0, "native_tm_ability_capsule", MerchantRole.TM_INSTRUCTOR, "Ability Training",
                TradeClass.CD_FOR_ITEM, "cobblemon:ability_capsule", 1, 75_000L, "", 0, true, "cobblemon", "", 8, "Native Cobblemon ability swap supply"));
        offers.add(new OfferDefinition(0, "native_tm_ability_patch", MerchantRole.TM_INSTRUCTOR, "Ability Training",
                TradeClass.CD_FOR_ITEM, "cobblemon:ability_patch", 1, 200_000L, "", 0, true, "cobblemon", "", 4, "Native Cobblemon hidden-ability supply"));

        // Native Cobblemon Cafe Treats & Berries on Snackmaster (active even without cobblecuisine)
        offers.add(new OfferDefinition(0, "native_snack_berry_juice", MerchantRole.SNACKMASTER, "Royale Cafe",
                TradeClass.CD_FOR_ITEM, "cobblemon:berry_juice", 1, 1_000L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon cafe beverage"));
        offers.add(new OfferDefinition(0, "native_snack_moomoo_milk", MerchantRole.SNACKMASTER, "Royale Cafe",
                TradeClass.CD_FOR_ITEM, "cobblemon:moomoo_milk", 1, 2_500L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon cafe beverage"));
        offers.add(new OfferDefinition(0, "native_snack_rage_candy_bar", MerchantRole.SNACKMASTER, "Royale Cafe",
                TradeClass.CD_FOR_ITEM, "cobblemon:rage_candy_bar", 1, 3_000L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon cafe confection"));
        offers.add(new OfferDefinition(0, "native_snack_lava_cookie", MerchantRole.SNACKMASTER, "Royale Cafe",
                TradeClass.CD_FOR_ITEM, "cobblemon:lava_cookie", 1, 3_000L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon cafe treat"));
        offers.add(new OfferDefinition(0, "native_snack_sweet_heart", MerchantRole.SNACKMASTER, "Royale Cafe",
                TradeClass.CD_FOR_ITEM, "cobblemon:sweet_heart", 1, 2_000L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon cafe chocolate"));
        offers.add(new OfferDefinition(0, "native_snack_oran_berry", MerchantRole.SNACKMASTER, "Royale Cafe",
                TradeClass.CD_FOR_ITEM, "cobblemon:oran_berry", 2, 800L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon berry snack"));
        offers.add(new OfferDefinition(0, "native_snack_lum_berry", MerchantRole.SNACKMASTER, "Royale Cafe",
                TradeClass.CD_FOR_ITEM, "cobblemon:lum_berry", 1, 2_500L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon status berry"));
        offers.add(new OfferDefinition(0, "native_snack_leppa_berry", MerchantRole.SNACKMASTER, "Royale Cafe",
                TradeClass.CD_FOR_ITEM, "cobblemon:leppa_berry", 1, 2_000L, "", 0, true, "cobblemon", "", 16, "Native Cobblemon PP berry"));

        return new MerchantCatalog(offers);
    }

    private static Map<Integer, Replacement> loadReplacements() {
        String path = "/data/cobbleroyale/merchants/provider_price_replacements.json";
        try (InputStream input = MerchantCatalog.class.getResourceAsStream(path)) {
            if (input == null) {
                throw new IllegalStateException("Missing audited merchant replacements: " + path);
            }
            JsonObject root = new Gson().fromJson(new InputStreamReader(input, StandardCharsets.UTF_8), JsonObject.class);
            Map<Integer, Replacement> replacements = new HashMap<>();
            root.entrySet().forEach(entry -> replacements.put(Integer.parseInt(entry.getKey()),
                    new Gson().fromJson(entry.getValue(), Replacement.class)));
            return Map.copyOf(replacements);
        } catch (IOException error) {
            throw new IllegalStateException("Unable to load audited merchant replacements", error);
        }
    }

    public static OfferDefinition liveDefinition(OfferDefinition reference) {
        Replacement replacement = REPLACEMENTS.get(reference.sourceRowIndex());
        if (replacement == null || !"casinorocket".equals(reference.dependencyModId())) {
            return reference;
        }
        TradeClass tc = (replacement.tradeClass() != null && !replacement.tradeClass().isBlank())
                ? TradeClass.valueOf(replacement.tradeClass())
                : TradeClass.CD_FOR_ITEM;
        String dep = (replacement.dep() != null && !replacement.dep().isBlank()) ? replacement.dep() : "cobblemon";
        String pool = (replacement.pool() != null && !replacement.pool().isBlank())
                ? replacement.pool()
                : (tc == TradeClass.GACHA_POKEMON ? reference.pokemonPoolId() : "");
        int stock = replacement.maxStock() != null && replacement.maxStock() > 0
                ? replacement.maxStock()
                : reference.maxStock();
        return new OfferDefinition(reference.sourceRowIndex(), reference.offerId(), reference.role(), replacement.category(),
                tc, replacement.item(), 1, replacement.priceCd(), "", 0,
                true, dep, pool, stock, "Audited Casinomon Royale V4.1 price");
    }

    private static String mapGachaponToPool(String itemId) {
        if (itemId.contains("poke_gachapon")) return "common";
        if (itemId.contains("great_gachapon")) return "uncommon";
        if (itemId.contains("ultra_gachapon")) return "rare";
        if (itemId.contains("master_gachapon")) return "ultrarare";
        if (itemId.contains("cherish_gachapon")) return "legendary";
        if (itemId.contains("premier_gachapon")) return "bonus";
        return "";
    }

    public MerchantCatalog(List<OfferDefinition> offers) {
        this.allOffers = List.copyOf(offers);
        Map<String, OfferDefinition> idMap = new LinkedHashMap<>();
        Map<MerchantRole, List<OfferDefinition>> roleMap = new EnumMap<>(MerchantRole.class);
        for (MerchantRole role : MerchantRole.values()) {
            roleMap.put(role, new ArrayList<>());
        }
        for (OfferDefinition offer : this.allOffers) {
            if (idMap.put(offer.offerId(), offer) != null) {
                throw new IllegalStateException("Duplicate merchant offerId: " + offer.offerId());
            }
            roleMap.get(offer.role()).add(offer);
        }
        this.byId = Collections.unmodifiableMap(idMap);
        Map<MerchantRole, List<OfferDefinition>> frozenByRole = new EnumMap<>(MerchantRole.class);
        roleMap.forEach((k, v) -> frozenByRole.put(k, List.copyOf(v)));
        this.byRole = Collections.unmodifiableMap(frozenByRole);
    }

    public List<OfferDefinition> allOffers() {
        return allOffers;
    }

    public List<OfferDefinition> referenceOffers() {
        return allOffers.stream().filter(OfferDefinition::isReferenceRow).toList();
    }

    public List<OfferDefinition> offersFor(MerchantRole role) {
        return byRole.getOrDefault(role, List.of());
    }

    public Optional<OfferDefinition> byId(String offerId) {
        return offerId == null ? Optional.empty() : Optional.ofNullable(byId.get(offerId));
    }

    /** Runtime resolver using live FabricLoader + BuiltInRegistries.ITEM. */
    public ResolvedOffer resolveLive(OfferDefinition offer, MerchantConfig config, int remainingStock) {
        OfferDefinition effective = liveDefinition(offer);
        ResolvedOffer result = resolve(
                effective,
                config,
                remainingStock,
                modId -> "minecraft".equals(modId) || "cobbleroyale".equals(modId) || FabricLoader.getInstance().isModLoaded(modId),
                itemId -> {
                    ResourceLocation rl = ResourceLocation.tryParse(itemId);
                    return rl != null && BuiltInRegistries.ITEM.containsKey(rl);
                });
        if (result.status().purchasable() && CobbleverseMerchantOverlap.hidesOffer(effective)) {
            return new ResolvedOffer(effective, OfferStatus.LOCKED_NOT_COPIED, result.effectivePriceCd(),
                    result.remainingStock(), "Exact product already sold in Cobbleverse");
        }
        return result;
    }

    /** Pure deterministic resolver (also unit-testable with any dependency matrix without Fabric runtime). */
    public ResolvedOffer resolve(
            OfferDefinition offer,
            MerchantConfig config,
            int remainingStock,
            Predicate<String> modLoaded,
            Predicate<String> itemRegistered
    ) {
        long effectivePrice = offer.tradeClass() == TradeClass.ITEM_FOR_ITEM
                ? 0L
                : config.resolvePriceCd(offer.offerId(), offer.referencePriceCd());
        int clampedStock = Math.max(0, Math.min(offer.maxStock(), remainingStock));

        if (!config.isRoleEnabled(offer.role())) {
            return new ResolvedOffer(offer, OfferStatus.LOCKED_ROLE_DISABLED, effectivePrice, clampedStock,
                    "Role disabled in config/cobbleroyale_merchants.json");
        }
        if ("casinorocket".equals(offer.dependencyModId()) && offer.tradeClass() != TradeClass.GACHA_POKEMON) {
            return new ResolvedOffer(offer, OfferStatus.LOCKED_NOT_COPIED, effectivePrice, clampedStock,
                    "Casino Rocket proprietary currency/item/gacha not duplicated in Casinomon Royale");
        }
        if (!offer.referenceEnabledByDefault()) {
            return new ResolvedOffer(offer, OfferStatus.LOCKED_DISABLED_REF, effectivePrice, clampedStock,
                    "Disabled by default in reference catalog (enableToBuy=false); requires explicit balance approval");
        }
        if (offer.tradeClass() == TradeClass.GACHA_POKEMON || offer.tradeClass() == TradeClass.DIRECT_TRADE_POKEMON) {
            if (!modLoaded.test("cobblemon")) {
                return new ResolvedOffer(offer, OfferStatus.LOCKED_MISSING_DEP, effectivePrice, clampedStock,
                        "Required mod 'cobblemon' not loaded");
            }
            if (!config.pokemonRewardsEnabled()) {
                return new ResolvedOffer(offer, OfferStatus.LOCKED_GATE_POKEMON, effectivePrice, clampedStock,
                        "pokemonRewardsEnabled=false by default until balance approval and durable gate");
            }
            if (!config.cdPurchasesEnabled()) {
                return new ResolvedOffer(offer, OfferStatus.LOCKED_GATE_CD, effectivePrice, clampedStock,
                        "cdPurchasesEnabled=false by default until durable cross-file gate approval");
            }
            return new ResolvedOffer(offer, OfferStatus.ACTIVE, effectivePrice, clampedStock, "Active");
        }

        if (!modLoaded.test(offer.dependencyModId())) {
            return new ResolvedOffer(offer, OfferStatus.LOCKED_MISSING_DEP, effectivePrice, clampedStock,
                    "Optional mod '" + offer.dependencyModId() + "' is not installed");
        }
        if (!itemRegistered.test(offer.rewardItemId())) {
            CobbleRoyale.LOGGER.warn("Disabling merchant offer '{}': reward item '{}' is not registered",
                    offer.offerId(), offer.rewardItemId());
            return new ResolvedOffer(offer, OfferStatus.LOCKED_INVALID_ITEM, effectivePrice, clampedStock,
                    "Reward item '" + offer.rewardItemId() + "' is not registered");
        }
        if (offer.tradeClass() == TradeClass.ITEM_FOR_ITEM) {
            if (!config.itemForItemTradesEnabled()) {
                return new ResolvedOffer(offer, OfferStatus.LOCKED_ROLE_DISABLED, 0L, clampedStock,
                        "itemForItemTradesEnabled=false in config");
            }
            if (offer.costItemId().isBlank() || offer.costQuantity() <= 0 || !itemRegistered.test(offer.costItemId())) {
                return new ResolvedOffer(offer, OfferStatus.LOCKED_INVALID_ITEM, 0L, clampedStock,
                        "Cost item '" + offer.costItemId() + "' is not registered");
            }
            return new ResolvedOffer(offer, OfferStatus.ACTIVE, 0L, clampedStock, "Active (ITEM_FOR_ITEM)");
        }
        if (!config.cdPurchasesEnabled()) {
            return new ResolvedOffer(offer, OfferStatus.LOCKED_GATE_CD, effectivePrice, clampedStock,
                    "cdPurchasesEnabled=false by default (V3 durable cross-file gate)");
        }
        return new ResolvedOffer(offer, OfferStatus.ACTIVE, effectivePrice, clampedStock, "Active (CD_FOR_ITEM)");
    }

    /**
     * Audits the active offer graph for directed item-conversion arbitrage cycles (A -> B -> ... -> A).
     * Returns any detected cycle paths; an empty list proves zero item-conversion arbitrage cycles.
     */
    public List<String> auditArbitrageCycles(List<ResolvedOffer> resolvedOffers) {
        Map<String, Set<String>> edges = new HashMap<>();
        for (ResolvedOffer ro : resolvedOffers) {
            if (!ro.status().purchasable()) {
                continue;
            }
            OfferDefinition d = ro.definition();
            if (d.tradeClass() == TradeClass.ITEM_FOR_ITEM && !d.costItemId().isBlank()) {
                edges.computeIfAbsent(d.costItemId(), k -> new HashSet<>()).add(d.rewardItemId());
            } else if (d.tradeClass() == TradeClass.CD_FOR_ITEM) {
                edges.computeIfAbsent("currency:cobbledollars", k -> new HashSet<>()).add(d.rewardItemId());
            }
        }
        List<String> cycles = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        Set<String> inStack = new HashSet<>();
        for (String node : edges.keySet()) {
            dfsCycle(node, edges, visited, inStack, new ArrayList<>(), cycles);
        }
        return cycles;
    }

    private void dfsCycle(String node, Map<String, Set<String>> edges, Set<String> visited,
                          Set<String> inStack, List<String> path, List<String> cycles) {
        if (inStack.contains(node)) {
            cycles.add(String.join(" -> ", path) + " -> " + node);
            return;
        }
        if (!visited.add(node)) {
            return;
        }
        inStack.add(node);
        path.add(node);
        for (String next : edges.getOrDefault(node, Set.of())) {
            dfsCycle(next, edges, visited, inStack, path, cycles);
        }
        path.remove(path.size() - 1);
        inStack.remove(node);
    }
}
