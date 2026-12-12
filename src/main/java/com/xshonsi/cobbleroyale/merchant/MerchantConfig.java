package com.xshonsi.cobbleroyale.merchant;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Isolated merchant configuration persisted at config/cobbleroyale_merchants.json.
 * Never touches frozen CasinoConfig or economy settlement settings.
 *
 * Owner-authorized active defaults (V4.1):
 * - cdPurchasesEnabled = true (backed by SIGKILL-verified CasinoJournal + playerdata checkpoint flow)
 * - pokemonRewardsEnabled = true (backed by physical SIGKILL-verified Royale Capsules/Contracts + idempotent claim)
 * - itemForItemTradesEnabled = true (safe 1-way vanilla/Cobblemon item trades with zero arbitrage)
 */
public final class MerchantConfig {
    public static final int SCHEMA_VERSION = 4;
    private static final int DEFAULT_INTERVAL_SECONDS = 86_400;
    private static final String DEFAULT_ZONE = "America/Bogota";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private int schemaVersion = SCHEMA_VERSION;
    private boolean cdPurchasesEnabled = true;
    private boolean pokemonRewardsEnabled = true;
    private boolean itemForItemTradesEnabled = true;
    private int maxDistanceBlocks = 8;
    private int rotationIntervalSeconds = DEFAULT_INTERVAL_SECONDS;
    private String rotationZone = DEFAULT_ZONE;
    private int minRequestIntervalTicks = 5;
    private int defaultOfferStock = 16;
    private Map<String, Boolean> roleEnabled = defaultRoleFlags();
    private Map<String, Long> priceOverridesCd = new LinkedHashMap<>();
    private Map<String, Integer> stockOverrides = new LinkedHashMap<>();
    private Map<String, Integer> specialSlotWeights = defaultSpecialSlotWeights();

    public static MerchantConfig defaults() {
        return new MerchantConfig();
    }

    public static MerchantConfig loadOrCreate(Path path) throws IOException {
        if (path == null) {
            return defaults();
        }
        if (!Files.exists(path)) {
            MerchantConfig cfg = defaults();
            cfg.save(path);
            return cfg;
        }
        String raw = Files.readString(path, StandardCharsets.UTF_8);
        try {
            MerchantConfig loaded = GSON.fromJson(raw, MerchantConfig.class);
            if (loaded == null) {
                return defaults();
            }
            boolean migrated = loaded.schemaVersion < SCHEMA_VERSION;
            if (migrated && loaded.rotationIntervalSeconds == 14_400) {
                loaded.rotationIntervalSeconds = DEFAULT_INTERVAL_SECONDS;
            }
            loaded.normalize();
            if (migrated) {
                loaded.save(path);
            }
            return loaded;
        } catch (JsonParseException e) {
            throw new IOException("Invalid JSON in merchant config " + path + ": " + e.getMessage(), e);
        }
    }

    public void save(Path path) throws IOException {
        normalize();
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        Files.writeString(path, GSON.toJson(this) + "\n", StandardCharsets.UTF_8);
    }

    private void normalize() {
        schemaVersion = SCHEMA_VERSION;
        maxDistanceBlocks = Math.max(3, Math.min(16, maxDistanceBlocks));
        if (rotationIntervalSeconds < 60 || rotationIntervalSeconds > 86_400) {
            rotationIntervalSeconds = DEFAULT_INTERVAL_SECONDS;
        }
        if (rotationZone == null) {
            rotationZone = DEFAULT_ZONE;
        }
        try {
            ZoneId.of(rotationZone);
        } catch (DateTimeException invalidZone) {
            rotationZone = DEFAULT_ZONE;
        }
        minRequestIntervalTicks = Math.max(1, minRequestIntervalTicks);
        defaultOfferStock = Math.max(1, defaultOfferStock);
        if (roleEnabled == null) {
            roleEnabled = defaultRoleFlags();
        } else {
            for (MerchantRole role : MerchantRole.values()) {
                roleEnabled.putIfAbsent(role.key(), true);
            }
        }
        if (priceOverridesCd == null) {
            priceOverridesCd = new LinkedHashMap<>();
        }
        if (stockOverrides == null) {
            stockOverrides = new LinkedHashMap<>();
        }
        if (specialSlotWeights == null) {
            specialSlotWeights = defaultSpecialSlotWeights();
        }
        defaultSpecialSlotWeights().forEach(specialSlotWeights::putIfAbsent);
    }

    private static Map<String, Integer> defaultSpecialSlotWeights() {
        Map<String, Integer> weights = new LinkedHashMap<>();
        weights.put("EPIC", 12);
        weights.put("LEGENDARY", 2);
        weights.put("EXCLUSIVE", 4);
        return weights;
    }

    int cycleStock(MerchantCatalog.OfferDefinition offer) {
        Integer value = stockOverrides.get(offer.offerId());
        return value != null && value > 0 ? Math.min(256, value) : offer.maxStock();
    }

    int specialWeight(MerchantCatalog.MarketRarity rarity) {
        Integer weight = specialSlotWeights.get(rarity.name());
        return weight == null ? 0 : Math.clamp(weight, 0, 1000);
    }

    private static Map<String, Boolean> defaultRoleFlags() {
        Map<String, Boolean> map = new LinkedHashMap<>();
        for (MerchantRole role : MerchantRole.values()) {
            map.put(role.key(), true);
        }
        return map;
    }

    public int schemaVersion() {
        return schemaVersion;
    }

    public boolean cdPurchasesEnabled() {
        return cdPurchasesEnabled;
    }

    public boolean pokemonRewardsEnabled() {
        return pokemonRewardsEnabled;
    }

    public boolean itemForItemTradesEnabled() {
        return itemForItemTradesEnabled;
    }

    public int maxDistanceBlocks() {
        return maxDistanceBlocks;
    }

    public int rotationIntervalSeconds() {
        return rotationIntervalSeconds;
    }

    public ZoneId rotationZone() {
        return ZoneId.of(rotationZone);
    }

    public int minRequestIntervalTicks() {
        return minRequestIntervalTicks;
    }

    public int defaultOfferStock() {
        return defaultOfferStock;
    }

    public boolean isRoleEnabled(MerchantRole role) {
        return role != null && Boolean.TRUE.equals(roleEnabled.getOrDefault(role.key(), true));
    }

    public long resolvePriceCd(String offerId, long defaultPrice) {
        Long override = priceOverridesCd.get(offerId);
        return (override != null && override > 0L) ? override : defaultPrice;
    }

    public Map<String, Boolean> roleEnabled() {
        return Collections.unmodifiableMap(roleEnabled);
    }

    public Map<String, Long> priceOverridesCd() {
        return Collections.unmodifiableMap(priceOverridesCd);
    }

    /** Test/admin builder for isolated verification without touching production config files. */
    public MerchantConfig withGates(boolean cdEnabled, boolean pokemonEnabled, boolean itemForItemEnabled) {
        MerchantConfig copy = new MerchantConfig();
        copy.cdPurchasesEnabled = cdEnabled;
        copy.pokemonRewardsEnabled = pokemonEnabled;
        copy.itemForItemTradesEnabled = itemForItemEnabled;
        copy.maxDistanceBlocks = this.maxDistanceBlocks;
        copy.rotationIntervalSeconds = this.rotationIntervalSeconds;
        copy.rotationZone = this.rotationZone;
        copy.minRequestIntervalTicks = this.minRequestIntervalTicks;
        copy.defaultOfferStock = this.defaultOfferStock;
        copy.roleEnabled = new LinkedHashMap<>(this.roleEnabled);
        copy.priceOverridesCd = new LinkedHashMap<>(this.priceOverridesCd);
        copy.stockOverrides = new LinkedHashMap<>(this.stockOverrides);
        copy.specialSlotWeights = new LinkedHashMap<>(this.specialSlotWeights);
        return copy;
    }
}
