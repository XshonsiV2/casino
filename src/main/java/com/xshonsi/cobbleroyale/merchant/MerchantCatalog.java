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

/** Bundled merchant offers, resolved against server registries and the merchant configuration. */
public final class MerchantCatalog {
    public static final int CATALOG_VERSION = 5;
    private static final String RESOURCES = "/data/cobbleroyale/merchants/";
    private static final String BASE_OFFERS = "exclusive_offers.json";
    private static final List<String> MARKET_OFFERS = List.of(BASE_OFFERS,
            "rotating_native_offers.json", "rotating_royale_offers.json");

    public enum TradeClass {
        ITEM_FOR_ITEM,
        CD_FOR_ITEM,
        CD_FOR_TM,
        DIRECT_TRADE_POKEMON,
        GACHA_POKEMON
    }

    public enum MarketRarity {
        COMMON, UNCOMMON, RARE, EPIC, LEGENDARY, EXCLUSIVE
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
            String rewardVariant,
            int maxStock,
            String notes,
            MarketRarity rarity,
            int weight
    ) {
        public OfferDefinition(int sourceRowIndex, String offerId, MerchantRole role, String category,
                               TradeClass tradeClass, String rewardItemId, int rewardQuantity,
                               long referencePriceCd, String costItemId, int costQuantity,
                               boolean referenceEnabledByDefault, String dependencyModId, String rewardVariant,
                               int maxStock, String notes) {
            this(sourceRowIndex, offerId, role, category, tradeClass, rewardItemId, rewardQuantity,
                    referencePriceCd, costItemId, costQuantity, referenceEnabledByDefault, dependencyModId,
                    rewardVariant, maxStock, notes, MarketRarity.COMMON, 1);
        }

        public String pokemonPoolId() {
            return tradeClass == TradeClass.DIRECT_TRADE_POKEMON || tradeClass == TradeClass.GACHA_POKEMON
                    ? rewardVariant : "";
        }

        public String productKey() {
            return switch (tradeClass) {
                case CD_FOR_TM -> rewardItemId + "#" + rewardVariant;
                case DIRECT_TRADE_POKEMON -> "pokemon-contract:" + rewardVariant;
                default -> rewardItemId;
            };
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
        for (String resource : MARKET_OFFERS) {
            offers.addAll(loadOffers(resource));
        }
        return new MerchantCatalog(offers);
    }

    static MerchantCatalog loadSpecialties() {
        return new MerchantCatalog(loadOffers(BASE_OFFERS));
    }

    private static List<OfferDefinition> loadOffers(String resource) {
        List<OfferDefinition> offers = new ArrayList<>();
        try (InputStream in = MerchantCatalog.class.getResourceAsStream(RESOURCES + resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing bundled merchant catalog " + resource);
            }
            JsonObject root = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
            for (JsonElement element : root.getAsJsonArray("entries")) {
                JsonObject row = element.getAsJsonObject();
                String roleKey = row.get("role").getAsString();
                MerchantRole role = MerchantRole.byKey(roleKey)
                        .orElseThrow(() -> new IllegalStateException("Unknown merchant role: " + roleKey));
                offers.add(new OfferDefinition(
                        row.get("sourceRowIndex").getAsInt(), row.get("offerId").getAsString(), role,
                        "specialty_" + role.key(), TradeClass.valueOf(row.get("tradeClass").getAsString()),
                        row.get("rewardItemId").getAsString(), row.get("quantity").getAsInt(),
                        row.get("priceCd").getAsLong(), "", 0, true, row.get("dependency").getAsString(),
                        row.get("variant").getAsString(), row.get("maxStock").getAsInt(), row.get("notes").getAsString(),
                        MarketRarity.valueOf(row.get("rarity").getAsString()), row.get("weight").getAsInt()));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load bundled merchant catalog " + resource, e);
        }
        return offers;
    }

    public MerchantCatalog(List<OfferDefinition> offers) {
        this.allOffers = List.copyOf(offers);
        Map<String, OfferDefinition> idMap = new LinkedHashMap<>();
        Map<MerchantRole, List<OfferDefinition>> roleMap = new EnumMap<>(MerchantRole.class);
        for (MerchantRole role : MerchantRole.values()) {
            roleMap.put(role, new ArrayList<>());
        }
        Set<String> products = new HashSet<>();
        for (OfferDefinition offer : this.allOffers) {
            if (!products.add(offer.productKey())) {
                throw new IllegalStateException("Duplicate merchant product: " + offer.productKey());
            }
            if (offer.weight() < 1 || offer.maxStock() < 1 || offer.rewardQuantity() < 1
                    || (offer.tradeClass() != TradeClass.ITEM_FOR_ITEM && offer.referencePriceCd() < 1)) {
                throw new IllegalStateException("Invalid balance data for " + offer.offerId());
            }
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

    public List<OfferDefinition> offersFor(MerchantRole role) {
        return byRole.getOrDefault(role, List.of());
    }

    public Optional<OfferDefinition> byId(String offerId) {
        return offerId == null ? Optional.empty() : Optional.ofNullable(byId.get(offerId));
    }

    /** Filters the assortment by real content, independently of current administrative gates. */
    public boolean availableForRotation(OfferDefinition offer) {
        if (!offer.referenceEnabledByDefault() || offer.tradeClass() == TradeClass.ITEM_FOR_ITEM
                || !dependencyLoaded(offer.dependencyModId()) || !itemRegistered(offer.rewardItemId())) {
            return false;
        }
        if (offer.tradeClass() == TradeClass.CD_FOR_TM) {
            return MerchantTechnicalMachines.registered(offer.rewardVariant());
        }
        if (RotatingContracts.ITEM_ID.equals(offer.rewardItemId())) {
            var contract = RotatingContracts.find(offer.rewardVariant());
            return contract != null && contract.validate().valid();
        }
        return true;
    }

    private static boolean dependencyLoaded(String id) {
        return "minecraft".equals(id) || "cobbleroyale".equals(id) || FabricLoader.getInstance().isModLoaded(id);
    }

    private static boolean itemRegistered(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key);
    }

    /** Runtime resolver using live FabricLoader + BuiltInRegistries.ITEM. */
    public ResolvedOffer resolveLive(OfferDefinition offer, MerchantConfig config, int remainingStock) {
        ResolvedOffer result = resolve(
                offer,
                config,
                remainingStock,
                MerchantCatalog::dependencyLoaded, MerchantCatalog::itemRegistered);
        if (result.status().purchasable() && offer.tradeClass() == TradeClass.CD_FOR_TM
                && !MerchantTechnicalMachines.registered(offer.rewardVariant())) {
            return new ResolvedOffer(offer, OfferStatus.LOCKED_INVALID_ITEM, result.effectivePriceCd(),
                    result.remainingStock(), "Native Technical Machine not registered: " + offer.rewardVariant());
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
        return new ResolvedOffer(offer, OfferStatus.ACTIVE, effectivePrice, clampedStock, "Active");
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
            } else if (d.tradeClass() == TradeClass.CD_FOR_ITEM || d.tradeClass() == TradeClass.CD_FOR_TM) {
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
