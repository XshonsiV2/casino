package com.xshonsi.cobbleroyale.merchant;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.xshonsi.cobbleroyale.merchant.MerchantCatalog.OfferDefinition;
import com.xshonsi.cobbleroyale.merchant.MerchantCatalog.OfferStatus;
import com.xshonsi.cobbleroyale.merchant.MerchantCatalog.ResolvedOffer;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.AdminResolutionAction;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.OperationRecord;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.OperationState;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.ReconciliationSummary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * F8 comprehensive JUnit suite for Casinomon Royale Merchant Expansion V3:
 * - 8 roles, UV/alpha overlay bounds, 8 Atelier assets/blockstates/loot/.bbmodel
 * - EN / ES_ES / ES_MX translation parity
 * - Exclusive catalogs, preserved reference IDs, dependency matrix, zero arbitrage cycles
 * - 270/270 Pokemon catalog pool integrity (no invented event pool)
 * - Durable ledger crash reconciliation, corrupt line quarantine, idempotent admin resolution
 * - Real OS SIGKILL child-process crash-recovery harness
 */
public final class MerchantExpansionUnitTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path ASSETS = RESOURCES.resolve("assets/cobbleroyale");
    private static final Path DATA = RESOURCES.resolve("data");

    @Test
    void allEightRolesHaveUniqueIdsAndDistinctIdentifiers() {
        assertEquals(8, MerchantRole.values().length);
        Set<String> keys = new HashSet<>();
        Set<String> profs = new HashSet<>();
        Set<String> blocks = new HashSet<>();
        for (MerchantRole r : MerchantRole.values()) {
            assertTrue(keys.add(r.key()), "Duplicate role key: " + r.key());
            assertTrue(profs.add(r.professionId().toString()), "Duplicate profession ID: " + r.professionId());
            assertTrue(blocks.add(r.atelierBlockId().toString()), "Duplicate block ID: " + r.atelierBlockId());
        }
    }

    @Test
    void allEightVillagerAndZombieOverlaysPass64x64AlphaAnd1211UvBounds() throws IOException {
        boolean[][] validUv = build1211VillagerOverlayMask();
        Gson gson = new Gson();
        for (MerchantRole r : MerchantRole.values()) {
            for (String entityDir : List.of("villager", "zombie_villager")) {
                Path png = ASSETS.resolve("textures/entity/" + entityDir + "/profession/" + r.professionPath() + ".png");
                Path mcmeta = ASSETS.resolve("textures/entity/" + entityDir + "/profession/" + r.professionPath() + ".png.mcmeta");
                assertTrue(Files.exists(png), "Missing profession skin: " + png);
                assertTrue(Files.exists(mcmeta), "Missing profession mcmeta: " + mcmeta);

                JsonObject meta = gson.fromJson(Files.readString(mcmeta, StandardCharsets.UTF_8), JsonObject.class);
                assertEquals("full", meta.getAsJsonObject("villager").get("hat").getAsString());

                BufferedImage img = ImageIO.read(png.toFile());
                assertNotNull(img, "Unreadable PNG: " + png);
                assertEquals(64, img.getWidth(), "Width must be 64 for " + png);
                assertEquals(64, img.getHeight(), "Height must be 64 for " + png);

                int opaque = 0;
                for (int y = 0; y < 64; y++) {
                    for (int x = 0; x < 64; x++) {
                        int alpha = (img.getRGB(x, y) >>> 24) & 0xFF;
                        if (alpha > 0) {
                            opaque++;
                            assertTrue(validUv[y][x],
                                    "Illegal opaque pixel at (" + x + "," + y + ") outside valid 1.21.1 VillagerModel UV in " + png);
                        }
                    }
                }
                assertTrue(opaque >= 1500, "Overlay appears empty/sparse (" + opaque + " px): " + png);
            }
        }
    }

    @Test
    void allEightAtelierWorkstationsHaveCompleteAssetsRotationsLootPoiTagAndTranslations() throws IOException {
        Gson gson = new Gson();
        JsonObject poiTag = gson.fromJson(
                Files.readString(DATA.resolve("minecraft/tags/point_of_interest_type/acquirable_job_site.json"), StandardCharsets.UTF_8),
                JsonObject.class);
        assertFalse(poiTag.get("replace").getAsBoolean(), "acquirable_job_site must have replace=false");
        Set<String> poiValues = new HashSet<>();
        poiTag.getAsJsonArray("values").forEach(e -> poiValues.add(e.getAsString()));

        JsonObject en = gson.fromJson(Files.readString(ASSETS.resolve("lang/en_us.json"), StandardCharsets.UTF_8), JsonObject.class);
        JsonObject es = gson.fromJson(Files.readString(ASSETS.resolve("lang/es_es.json"), StandardCharsets.UTF_8), JsonObject.class);
        JsonObject mx = gson.fromJson(Files.readString(ASSETS.resolve("lang/es_mx.json"), StandardCharsets.UTF_8), JsonObject.class);
        JsonObject sounds = gson.fromJson(Files.readString(ASSETS.resolve("sounds.json"), StandardCharsets.UTF_8), JsonObject.class);

        for (MerchantRole r : MerchantRole.values()) {
            String blockPath = r.atelierBlockPath();
            assertTrue(poiValues.contains(r.poiId().toString()), "Missing POI in acquirable_job_site: " + r.poiId());
            assertTrue(Files.exists(ASSETS.resolve("textures/block/merchant/atelier_" + r.key() + ".png")));
            assertTrue(Files.exists(ASSETS.resolve("models/block/merchant/" + blockPath + ".json")));
            assertTrue(Files.exists(ASSETS.resolve("models/item/" + blockPath + ".json")));
            assertTrue(Files.exists(DATA.resolve("cobbleroyale/loot_table/blocks/" + blockPath + ".json")));
            assertTrue(Files.exists(Path.of("art/merchants/blockbench/" + blockPath + ".bbmodel")));

            JsonObject bs = gson.fromJson(
                    Files.readString(ASSETS.resolve("blockstates/" + blockPath + ".json"), StandardCharsets.UTF_8),
                    JsonObject.class);
            JsonObject variants = bs.getAsJsonObject("variants");
            for (String facing : List.of("facing=north", "facing=east", "facing=south", "facing=west")) {
                assertTrue(variants.has(facing), "Missing rotation " + facing + " in " + blockPath);
            }

            assertTrue(sounds.has("entity.villager.work_" + r.professionPath()), "Missing work sound: " + r.professionPath());
            for (String key : List.of(r.atelierTranslationKey(), r.villagerTranslationKey(),
                    "subtitles.cobbleroyale.work_" + r.professionPath(),
                    "screen.cobbleroyale.merchant.category.specialty_" + r.key(),
                    "screen.cobbleroyale.merchant.specialty." + r.key())) {
                assertTrue(en.has(key), "Missing EN key: " + key);
                assertTrue(es.has(key), "Missing ES_ES key: " + key);
                assertTrue(mx.has(key), "Missing ES_MX key: " + key);
            }
        }
    }

    @Test
    void allMerchantsHaveExclusiveProductsAndValidPricesAcrossProfiles() {
        MerchantCatalog catalog = MerchantCatalog.loadSpecialties();
        assertEquals(53, catalog.allOffers().size());
        assertEquals(53, catalog.allOffers().stream().map(OfferDefinition::productKey).distinct().count());

        MerchantConfig defaults = MerchantConfig.defaults();
        assertTrue(defaults.cdPurchasesEnabled());
        assertTrue(defaults.pokemonRewardsEnabled());
        assertTrue(defaults.itemForItemTradesEnabled());
        List<ResolvedOffer> base = catalog.allOffers().stream()
                .map(o -> catalog.resolve(o, defaults, o.maxStock(), mod -> !"cobblecuisine".equals(mod), item -> true))
                .toList();
        assertEquals(49, base.stream().filter(ResolvedOffer::active).count());
        assertEquals(4, base.stream().filter(r -> r.status() == OfferStatus.LOCKED_MISSING_DEP).count());

        for (MerchantRole role : MerchantRole.values()) {
            var offers = catalog.offersFor(role);
            assertFalse(offers.isEmpty(), role.key());
            assertTrue(offers.stream().allMatch(o -> o.category().equals("specialty_" + role.key())));
            assertTrue(offers.stream().allMatch(o -> o.rewardQuantity() > 0 && o.maxStock() > 0
                    && o.referencePriceCd() > 0 && o.costItemId().isBlank()));
            assertTrue(base.stream().anyMatch(r -> r.definition().role() == role && r.active()), role.key());
        }
        assertTrue(catalog.offersFor(MerchantRole.CASHIER).stream()
                .allMatch(o -> o.rewardItemId().startsWith("cobbleroyale:royale_pin_")));
        assertTrue(catalog.offersFor(MerchantRole.CHIP_DEALER).stream()
                .allMatch(o -> o.rewardItemId().startsWith("cobbleroyale:royale_")));
        assertEquals(6, catalog.offersFor(MerchantRole.PRIZE_DEALER).size());
        assertTrue(catalog.offersFor(MerchantRole.PRIZE_DEALER).stream()
                .allMatch(o -> o.tradeClass() == MerchantCatalog.TradeClass.DIRECT_TRADE_POKEMON));
        assertEquals(6, catalog.offersFor(MerchantRole.MR_LUCKY).size());
        assertTrue(catalog.offersFor(MerchantRole.MR_LUCKY).stream()
                .allMatch(o -> o.tradeClass() == MerchantCatalog.TradeClass.GACHA_POKEMON));
        assertEquals(6, catalog.offersFor(MerchantRole.TM_INSTRUCTOR).size());
        assertTrue(catalog.offersFor(MerchantRole.TM_INSTRUCTOR).stream()
                .allMatch(o -> o.tradeClass() == MerchantCatalog.TradeClass.CD_FOR_TM));

        MerchantConfig locked = defaults.withGates(false, false, true);
        List<ResolvedOffer> gated = catalog.allOffers().stream()
                .map(o -> catalog.resolve(o, locked, o.maxStock(), mod -> true, item -> true)).toList();
        assertEquals(41, gated.stream().filter(r -> r.status() == OfferStatus.LOCKED_GATE_CD).count());
        assertEquals(12, gated.stream().filter(r -> r.status() == OfferStatus.LOCKED_GATE_POKEMON).count());
        assertTrue(catalog.auditArbitrageCycles(base).isEmpty());

        OfferDefinition badItem = new OfferDefinition(0, "test_invalid_item", MerchantRole.BATTLE_GEAR, "Test",
                MerchantCatalog.TradeClass.CD_FOR_ITEM, "cobblemon:nonexistent_item_xyz", 1, 100L,
                "", 0, true, "cobblemon", "", 10, "test");
        ResolvedOffer resolvedBad = catalog.resolve(badItem, defaults, 10, m -> true, i -> false);
        assertEquals(OfferStatus.LOCKED_INVALID_ITEM, resolvedBad.status());
    }

    @Test
    void preservedPhysicalRewardsKeepTheirStableOfferIds() {
        MerchantCatalog catalog = MerchantCatalog.get();
        assertEquals(MerchantRole.CASHIER, catalog.byId("ref_035_prize_dealer_litwick_pin").orElseThrow().role());
        assertEquals("cobbleroyale:royale_pin_litwick",
                catalog.byId("ref_035_prize_dealer_litwick_pin").orElseThrow().rewardItemId());
        assertEquals("eevee", catalog.byId("direct_prize_eevee").orElseThrow().pokemonPoolId());
        assertEquals("common", catalog.byId("ref_126_mr_lucky_pokemon_poke_gachapon").orElseThrow().pokemonPoolId());
        assertTrue(catalog.byId("ref_011_chip_dealer_basic_chip").isEmpty());
    }

    @Test
    void allOriginalRoyaleItemsAndFallbackIconsHaveTheirAuthoredAssetsAndTranslations() throws IOException {
        Gson gson = new Gson();
        JsonObject en = gson.fromJson(Files.readString(ASSETS.resolve("lang/en_us.json"), StandardCharsets.UTF_8), JsonObject.class);
        JsonObject es = gson.fromJson(Files.readString(ASSETS.resolve("lang/es_es.json"), StandardCharsets.UTF_8), JsonObject.class);
        JsonObject mx = gson.fromJson(Files.readString(ASSETS.resolve("lang/es_mx.json"), StandardCharsets.UTF_8), JsonObject.class);

        List<String> itemIds = new java.util.ArrayList<>();
        MerchantRegistry.CAPSULE_TIERS.forEach(t -> itemIds.add("royale_capsule_" + t));
        MerchantRegistry.DIRECT_CONTRACT_SPECIES.forEach(s -> itemIds.add("royale_contract_" + s));
        MerchantRegistry.COLLECTIBLE_PIN_SPECIES.forEach(s -> itemIds.add("royale_pin_" + s));
        assertEquals(22, itemIds.size());

        for (String id : itemIds) {
            Path tex = ASSETS.resolve("textures/item/" + id + ".png");
            Path model = ASSETS.resolve("models/item/" + id + ".json");
            assertTrue(Files.exists(tex), "Missing item texture: " + tex);
            assertTrue(Files.exists(model), "Missing item model: " + model);
            BufferedImage img = ImageIO.read(tex.toFile());
            assertNotNull(img);
            int expectedAtlasSize = id.startsWith("royale_capsule_") ? 64 : 32;
            assertEquals(expectedAtlasSize, img.getWidth(), id);
            assertEquals(expectedAtlasSize, img.getHeight(), id);
            String langKey = "item.cobbleroyale." + id;
            assertTrue(en.has(langKey), "Missing EN translation: " + langKey);
            assertTrue(es.has(langKey), "Missing ES_ES translation: " + langKey);
            assertTrue(mx.has(langKey), "Missing ES_MX translation: " + langKey);
        }

        for (String icon : List.of("icon_tm_attack", "icon_tm_status", "icon_curry", "icon_sandwich", "icon_dessert")) {
            Path tex = ASSETS.resolve("textures/gui/merchant/" + icon + ".png");
            assertTrue(Files.exists(tex), "Missing GUI fallback icon: " + tex);
            BufferedImage img = ImageIO.read(tex.toFile());
            assertNotNull(img);
            assertEquals(32, img.getWidth());
            assertEquals(32, img.getHeight());
        }
    }

    @Test
    void pokemonRewardsCatalogPreservesExact270RowsAndSixPoolsWithZeroInventedEventPool() {
        PokemonRewardCatalog cat = PokemonRewardCatalog.get();
        assertEquals(270, cat.rawEntries().size());
        Map<String, Long> byPool = cat.rawEntries().stream()
                .collect(Collectors.groupingBy(PokemonRewardCatalog.RawEntry::pool, Collectors.counting()));
        assertEquals(45L, byPool.get("common"));
        assertEquals(41L, byPool.get("uncommon"));
        assertEquals(47L, byPool.get("rare"));
        assertEquals(45L, byPool.get("ultrarare"));
        assertEquals(49L, byPool.get("legendary"));
        assertEquals(43L, byPool.get("bonus"));
        assertNull(byPool.get("event"), "Must NEVER invent an event pool");
    }

    @Test
    void ledgerHandlesCorruptTrailingWritesFailClosedReconciliationAndIdempotentAdminResolve(@TempDir Path dir) throws IOException {
        MerchantOperationLedger ledger = MerchantOperationLedger.open(dir);
        String p = UUID.randomUUID().toString();
        String s = UUID.randomUUID().toString();
        String m = UUID.randomUUID().toString();
        long now = Instant.now().toEpochMilli();

        // Record one operation in each critical crash window
        ledger.recordDurable(new OperationRecord("op-req", p, s, m, "battle_gear", "o1", 1, "CD_FOR_ITEM", 500, "n1", "ITEM:x", "", OperationState.VALIDATED, now, ""));
        ledger.recordDurable(new OperationRecord("op-prep", p, s, m, "battle_gear", "o2", 1, "CD_FOR_ITEM", 500, "n2", "ITEM:x", "", OperationState.ECONOMY_PREPARED, now, ""));
        ledger.recordDurable(new OperationRecord("op-deb", p, s, m, "battle_gear", "o3", 1, "CD_FOR_ITEM", 500, "n3", "ITEM:x", "", OperationState.DEBIT_CONFIRMED, now, ""));
        ledger.recordDurable(new OperationRecord("op-del", p, s, m, "battle_gear", "o4", 1, "CD_FOR_ITEM", 500, "n4", "ITEM:x", "", OperationState.DELIVERY_ATTEMPTED, now, ""));
        ledger.recordDurable(new OperationRecord("op-conf", p, s, m, "battle_gear", "o5", 1, "CD_FOR_ITEM", 500, "n5", "ITEM:x", "ITEM:ok", OperationState.DELIVERY_CONFIRMED, now, ""));

        // Simulate partial torn write at EOF
        Files.writeString(ledger.ledgerFile(), "{\"operationId\":\"torn-partial", StandardCharsets.UTF_8, StandardOpenOption.APPEND);

        // Reopen & reconcile
        MerchantOperationLedger reopened = MerchantOperationLedger.open(dir);
        ReconciliationSummary sum = reopened.reconcileOnStartup();
        assertEquals(5, sum.totalLoaded());
        assertEquals(1, sum.cancelledBeforeDebit());
        assertEquals(1, sum.frozenAmbiguousDebit());
        assertEquals(1, sum.compensationQueued());
        assertEquals(1, sum.frozenAmbiguousDelivery());
        assertEquals(1, sum.finalizedConfirmed());
        assertEquals(1, sum.corruptLinesQuarantined());

        assertEquals(OperationState.CANCELLED, reopened.find("op-req").orElseThrow().state());
        assertEquals(OperationState.MANUAL_REVIEW_REQUIRED, reopened.find("op-prep").orElseThrow().state());
        assertEquals(OperationState.COMPENSATION_PENDING, reopened.find("op-deb").orElseThrow().state());
        assertEquals(OperationState.MANUAL_REVIEW_REQUIRED, reopened.find("op-del").orElseThrow().state());
        assertEquals(OperationState.COMPLETED, reopened.find("op-conf").orElseThrow().state());

        // Audited idempotent admin resolution on frozen op-del
        OperationRecord r1 = reopened.resolveManualReview("op-del", "AdminQA", AdminResolutionAction.MARK_COMPLETED, "Verified item in inventory");
        OperationRecord r2 = reopened.resolveManualReview("op-del", "AdminQA", AdminResolutionAction.MARK_COMPLETED, "Repeat call");
        assertEquals(OperationState.COMPLETED, r1.state());
        assertEquals(r1.state(), r2.state());
    }

    @Test
    void realSigkillSubprocessCrashHarnessVerifiesDurableSurvivalAndFailClosedFreeze(@TempDir Path dir) throws Exception {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String cp = System.getProperty("java.class.path");

        Process proc = new ProcessBuilder(javaBin, "-cp", cp, SigkillWorker.class.getName(), dir.toString())
                .redirectErrorStream(true)
                .start();

        // Wait until the child prints READY_FOR_SIGKILL after fsyncing critical window states
        StringBuilder out = new StringBuilder();
        boolean ready = false;
        long deadline = System.currentTimeMillis() + 10_000L;
        while (System.currentTimeMillis() < deadline) {
            if (proc.getInputStream().available() > 0) {
                out.append((char) proc.getInputStream().read());
                if (out.toString().contains("READY_FOR_SIGKILL")) {
                    ready = true;
                    break;
                }
            } else {
                Thread.sleep(20);
            }
        }
        assertTrue(ready, "Child process did not reach READY_FOR_SIGKILL. Output: " + out);

        // Deliver real OS SIGKILL (kill -9)
        proc.destroyForcibly();
        assertTrue(proc.waitFor(5, TimeUnit.SECONDS), "Child process did not terminate after SIGKILL");

        // Reopen ledger after SIGKILL and assert fail-closed reconciliation
        MerchantOperationLedger recovered = MerchantOperationLedger.open(dir);
        ReconciliationSummary sum = recovered.reconcileOnStartup();
        assertEquals(3, sum.totalLoaded(), "All 3 fsynced ops must survive SIGKILL");
        assertEquals(1, sum.frozenAmbiguousDebit());
        assertEquals(1, sum.compensationQueued());
        assertEquals(1, sum.frozenAmbiguousDelivery());
        assertEquals(OperationState.MANUAL_REVIEW_REQUIRED, recovered.find("sigkill-prep").orElseThrow().state());
        assertEquals(OperationState.COMPENSATION_PENDING, recovered.find("sigkill-deb").orElseThrow().state());
        assertEquals(OperationState.MANUAL_REVIEW_REQUIRED, recovered.find("sigkill-del").orElseThrow().state());
    }

    /** Isolated child process invoked by realSigkillSubprocessCrashHarness and killed via SIGKILL. */
    public static final class SigkillWorker {
        public static void main(String[] args) throws Exception {
            Path dir = Path.of(args[0]);
            MerchantOperationLedger ledger = MerchantOperationLedger.open(dir);
            long now = Instant.now().toEpochMilli();
            String p = UUID.randomUUID().toString();
            String s = UUID.randomUUID().toString();
            String m = UUID.randomUUID().toString();
            ledger.recordDurable(new OperationRecord("sigkill-prep", p, s, m, "battle_gear", "o1", 1, "CD_FOR_ITEM", 1000, "k1", "ITEM:a", "", OperationState.ECONOMY_PREPARED, now, "pre-kill"));
            ledger.recordDurable(new OperationRecord("sigkill-deb", p, s, m, "battle_gear", "o2", 1, "CD_FOR_ITEM", 1000, "k2", "ITEM:b", "", OperationState.DEBIT_CONFIRMED, now, "pre-kill"));
            ledger.recordDurable(new OperationRecord("sigkill-del", p, s, m, "battle_gear", "o3", 1, "CD_FOR_ITEM", 1000, "k3", "ITEM:c", "", OperationState.DELIVERY_ATTEMPTED, now, "pre-kill"));
            System.out.println("READY_FOR_SIGKILL");
            System.out.flush();
            Thread.sleep(60_000L);
        }
    }

    private static boolean[][] build1211VillagerOverlayMask() {
        boolean[][] mask = new boolean[64][64];
        int[][] allowedBoxes = {
                {32, 0, 8, 10, 8},    // hat
                {30, 47, 16, 16, 1},  // hat_rim
                {16, 20, 8, 12, 6},   // body
                {0, 38, 8, 20, 6},    // jacket
                {44, 22, 4, 8, 4},    // arms_upper
                {40, 38, 8, 4, 4},    // arms_mid
                {0, 22, 4, 12, 4},    // legs
        };
        for (int[] b : allowedBoxes) {
            markBox(mask, b[0], b[1], b[2], b[3], b[4], true);
        }
        // Strictly forbid head (0,0,8,10,8) & nose (24,0,2,4,2)
        markBox(mask, 0, 0, 8, 10, 8, false);
        markBox(mask, 24, 0, 2, 4, 2, false);
        return mask;
    }

    private static void markBox(boolean[][] mask, int u, int v, int w, int h, int d, boolean val) {
        int[][] rects = {
                {u + d, v, u + d + w, v + d},
                {u + d + w, v, u + d + 2 * w, v + d},
                {u, v + d, u + d, v + d + h},
                {u + d, v + d, u + d + w, v + d + h},
                {u + d + w, v + d, u + 2 * d + w, v + d + h},
                {u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h},
        };
        for (int[] r : rects) {
            int x0 = Math.max(0, r[0]), y0 = Math.max(0, r[1]);
            int x1 = Math.min(64, r[2]), y1 = Math.min(64, r[3]);
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    mask[y][x] = val;
                }
            }
        }
    }
}
