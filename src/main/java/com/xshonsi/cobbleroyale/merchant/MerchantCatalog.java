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
    public static final int CATALOG_VERSION = 4;
    private static final String RESOURCE_PATH = "/data/cobbleroyale/merchants/exclusive_offers.json";

    public enum TradeClass {
        ITEM_FOR_ITEM,
        CD_FOR_ITEM,
        CD_FOR_TM,
        DIRECT_TRADE_POKEMON,
        GACHA_POKEMON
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
            String notes
    ) {
        public String pokemonPoolId() {
            return tradeClass == TradeClass.DIRECT_TRADE_POKEMON || tradeClass == TradeClass.GACHA_POKEMON
                    ? rewardVariant : "";
        }

        public String productKey() {
            return tradeClass == TradeClass.CD_FOR_TM ? rewardItemId + "#" + rewardVariant : rewardItemId;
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
                        row.get("variant").getAsString(), row.get("maxStock").getAsInt(), row.get("notes").getAsString()));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load bundled merchant catalog", e);
        }
        Set<String> products = new HashSet<>();
        for (OfferDefinition offer : offers) {
            if (!products.add(offer.productKey())) {
                throw new IllegalStateException("Duplicate merchant product: " + offer.productKey());
            }
        }
        return new MerchantCatalog(offers);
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

    public List<OfferDefinition> offersFor(MerchantRole role) {
        return byRole.getOrDefault(role, List.of());
    }

    public Optional<OfferDefinition> byId(String offerId) {
        return offerId == null ? Optional.empty() : Optional.ofNullable(byId.get(offerId));
    }

    /** Runtime resolver using live FabricLoader + BuiltInRegistries.ITEM. */
    public ResolvedOffer resolveLive(OfferDefinition offer, MerchantConfig config, int remainingStock) {
        ResolvedOffer result = resolve(
                offer,
                config,
                remainingStock,
                modId -> "minecraft".equals(modId) || "cobbleroyale".equals(modId) || FabricLoader.getInstance().isModLoaded(modId),
                itemId -> {
                    ResourceLocation rl = ResourceLocation.tryParse(itemId);
                    return rl != null && BuiltInRegistries.ITEM.containsKey(rl);
                });
        if (result.status().purchasable() && offer.tradeClass() == TradeClass.CD_FOR_TM
                && MerchantTechnicalMachines.stack(offer.rewardVariant(), 1).isEmpty()) {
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
