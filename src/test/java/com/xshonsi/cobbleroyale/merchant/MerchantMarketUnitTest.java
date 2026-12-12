package com.xshonsi.cobbleroyale.merchant;

import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.OperationRecord;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.OperationState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MerchantMarketUnitTest {
    private static final long MIDNIGHT = Instant.parse("2026-12-11T05:00:00Z").toEpochMilli();
    private static final long DAY = TimeUnit.DAYS.toMillis(1);

    @Test
    void renewsAtExactBogotaBoundaryInsteadOfMinecraftTime() {
        var defaults = MerchantConfig.defaults();
        var before = MerchantMarket.windowAt(MIDNIGHT + DAY - 1, defaults.rotationZone(), defaults.rotationIntervalSeconds());
        var after = MerchantMarket.windowAt(MIDNIGHT + DAY, defaults.rotationZone(), defaults.rotationIntervalSeconds());
        assertEquals(MIDNIGHT, before.startsAt());
        assertEquals(MIDNIGHT + DAY, before.renewsAt());
        assertEquals(before.renewsAt(), after.startsAt());
        assertEquals(MIDNIGHT + 2 * DAY, after.renewsAt());
        var daylightSaving = MerchantMarket.windowAt(Instant.parse("2026-03-08T06:00:00Z").toEpochMilli(),
                ZoneId.of("America/New_York"), 14_400);
        assertEquals(TimeUnit.HOURS.toMillis(3), daylightSaving.renewsAt() - daylightSaving.startsAt());
    }

    @Test
    void restartAndClockRollbackPreserveAssortmentAndOfflineGapSkipsExpiredCycles(@TempDir Path directory) throws IOException {
        var defaults = MerchantConfig.defaults();
        var offers = MerchantCatalog.get().allOffers();
        var market = new MerchantMarket(directory, new Random(2));
        var first = market.renew(MIDNIGHT, defaults, offers);
        var restarted = new MerchantMarket(directory, new Random(44));
        assertEquals(first, restarted.renew(MIDNIGHT + DAY - 1, defaults, List.of()));
        assertEquals(first, restarted.renew(MIDNIGHT - DAY, defaults, offers));
        long later = MIDNIGHT + 29 * DAY;
        var current = restarted.renew(later + 120, defaults, offers);
        assertEquals(later, current.startsAt());
        assertEquals(later + DAY, current.renewsAt());
        assertEquals(first.turn() + 1, current.turn());
        assertEquals(current, new MerchantMarket(directory, new Random(0)).current());
    }

    @Test
    void reservationSurvivesRestartAndSettlementOfPriorCycleNeverConsumesCurrentCycle(@TempDir Path directory)
            throws IOException {
        var ledger = MerchantOperationLedger.open(directory);
        var prepared = pending("a", MIDNIGHT);
        ledger.recordDurable(prepared);
        assertEquals(1, ledger.reservedStock(MIDNIGHT, "last-unit"));

        var restarted = MerchantOperationLedger.open(directory);
        restarted.reconcileOnStartup();
        assertEquals(1, restarted.reservedStock(MIDNIGHT, "last-unit"));
        assertEquals(0, restarted.reservedStock(MIDNIGHT + DAY, "last-unit"));
        var paid = prepared.transition(OperationState.ITEM_DELIVERY_PENDING, null, "");
        restarted.recordDurable(paid);
        var delivered = paid.transition(OperationState.COMPLETED, "receipt", "");
        restarted.recordDurable(delivered);
        restarted.recordDurable(delivered);
        assertEquals(1, restarted.reservedStock(MIDNIGHT, "last-unit"));
        assertEquals(0, restarted.reservedStock(MIDNIGHT + DAY, "last-unit"));

        var secondCycle = pending("b", MIDNIGHT + DAY);
        restarted.recordDurable(secondCycle);
        assertEquals(1, restarted.reservedStock(MIDNIGHT + DAY, "last-unit"));
        restarted.recordDurable(secondCycle.transition(OperationState.CANCELLED, null, ""));
        assertEquals(0, restarted.reservedStock(MIDNIGHT + DAY, "last-unit"));
        assertEquals(1, restarted.reservedStock(MIDNIGHT, "last-unit"));
    }

    @Test
    void oldConfigKeepsDisabledRolesAndPaymentGatesWhileReplacingTickTimer(@TempDir Path directory)
            throws IOException {
        Path configFile = directory.resolve("merchants.json");
        Files.writeString(configFile, """
                {"schemaVersion":2,"cdPurchasesEnabled":false,"pokemonRewardsEnabled":false,
                 "restockIntervalTicks":200,"roleEnabled":{"banker":false},"priceOverridesCd":{"last-unit":777}}
                """);
        var config = MerchantConfig.loadOrCreate(configFile);
        assertFalse(config.cdPurchasesEnabled());
        assertFalse(config.pokemonRewardsEnabled());
        assertFalse(config.isRoleEnabled(MerchantRole.BANKER));
        assertTrue(config.isRoleEnabled(MerchantRole.CASHIER));
        assertEquals(777L, config.resolvePriceCd("last-unit", 10L));
        assertEquals(86_400, config.rotationIntervalSeconds());
        assertEquals(ZoneId.of("America/Bogota"), config.rotationZone());
        assertFalse(Files.readString(configFile).contains("restockIntervalTicks"));
    }

    @Test
    void migratedMarketKeepsLegacyReservationsAndLimitsDisplayImmediately(@TempDir Path directory) throws IOException {
        var configPath = directory.resolve("merchant-config.json");
        Files.writeString(configPath, """
                {"schemaVersion":3,"rotationIntervalSeconds":14400,
                 "stockOverrides":{"ref_126_mr_lucky_pokemon_poke_gachapon":2},
                 "specialSlotWeights":{"LEGENDARY":0}}
                """);
        var config = MerchantConfig.loadOrCreate(configPath);
        assertEquals(86_400, config.rotationIntervalSeconds());
        var offers = MerchantCatalog.get();
        var legacyLots = offers.offersFor(MerchantRole.CASHIER).stream().limit(10)
                .map(offer -> new MerchantMarket.Lot(offer.offerId(), "cashier", offer.maxStock())).toList();
        var first = legacyLots.getFirst();
        Files.writeString(directory.resolve("market-cycle.json"), new com.google.gson.Gson().toJson(
                new MerchantMarket.Cycle(1, MIDNIGHT, MIDNIGHT + TimeUnit.HOURS.toMillis(4), 1L,
                        legacyLots, Map.of())));
        var market = new MerchantMarket(directory, new Random(5));
        assertEquals(6, market.lots().size());
        assertEquals(first, market.lot(first.id()));
        assertEquals(MIDNIGHT, market.renew(MIDNIGHT + TimeUnit.HOURS.toMillis(4), config, offers.allOffers()).startsAt());
        market.renew(MIDNIGHT + DAY, config, offers.allOffers());
        assertEquals(2, market.lot("ref_126_mr_lucky_pokemon_poke_gachapon").initialStock());
        assertNull(market.lot("ref_130_mr_lucky_pokemon_cherish_gachapon"));
        Files.writeString(configPath, "{\"schemaVersion\":3,\"rotationIntervalSeconds\":7200}");
        assertEquals(7200, MerchantConfig.loadOrCreate(configPath).rotationIntervalSeconds());
    }

    @Test
    void twoCatalogProfilesComplete180DaysWithoutStarvationOrDuplicateLots() throws IOException {
        var all = MerchantCatalog.get().allOffers();
        assertTrue(all.size() > 400);
        assertEquals(all.size(), all.stream().map(MerchantCatalog.OfferDefinition::productKey).distinct().count());
        assertEquals(6, MerchantCatalog.get().offersFor(MerchantRole.MR_LUCKY).size());
        var base = all.stream().filter(offer -> !"cobblecuisine".equals(offer.dependencyModId())).toList();
        StringBuilder output = new StringBuilder("perfil,comerciante,oferta,rareza,peso,apariciones,mayor_ausencia_ciclos\n");
        simulate("base", base, output);
        simulate("cobblecuisine", all, output);
        String target = System.getenv("ROYALE_MARKET_SIMULATION_OUTPUT");
        if (target != null) {
            Files.writeString(Path.of(target), output);
        }
    }

    private static void simulate(String profile, List<MerchantCatalog.OfferDefinition> offers, StringBuilder output) {
        final int rounds = 180;
        var random = new Random(20261211);
        var appearances = new HashMap<String, Integer>();
        var longestGap = new HashMap<String, Long>();
        Map<String, Long> history = Map.of();
        var byId = offers.stream().collect(java.util.stream.Collectors.toMap(MerchantCatalog.OfferDefinition::offerId, o -> o));
        for (int turn = 1; turn <= rounds; turn++) {
            long start = MIDNIGHT + (turn - 1) * DAY;
            var cycle = MerchantMarket.select(new MerchantMarket.Window(start, start + DAY),
                    turn, history, offers, random);
            assertEquals(cycle.lots().size(), new HashSet<>(cycle.lots().stream().map(MerchantMarket.Lot::id).toList()).size());
            for (MerchantRole role : MerchantRole.values()) {
                var selected = cycle.lots().stream().filter(lot -> lot.role().equals(role.key())).toList();
                assertFalse(selected.isEmpty(), role.key());
                assertTrue(selected.size() <= 6, role.key());
                assertTrue(selected.stream().filter(lot -> byId.get(lot.id()).rarity().ordinal() >= 3).count() <= 1,
                        role.key() + " reserved more than one premium position");
            }
            for (var lot : cycle.lots()) {
                appearances.merge(lot.id(), 1, Integer::sum);
                longestGap.merge(lot.id(), turn - history.getOrDefault(lot.id(), 0L) - 1, Math::max);
            }
            history = cycle.lastShown();
        }
        for (var offer : offers) {
            String id = offer.offerId();
            int count = appearances.getOrDefault(id, 0);
            long gap = Math.max(longestGap.getOrDefault(id, 0L), rounds - history.getOrDefault(id, 0L));
            if (offer.rarity().ordinal() < 3) {
                assertTrue(count > 0, id + " ordinary product did not appear in 180 days");
            }
            if (offer.role() == MerchantRole.MR_LUCKY && offer.rarity() == MerchantCatalog.MarketRarity.LEGENDARY) {
                assertTrue(count > 0 && count < rounds / 4, "Legendary capsule must remain occasional");
            }
            output.append(profile).append(',').append(offer.role().key()).append(',').append(id).append(',')
                    .append(offer.rarity()).append(',').append(offer.weight()).append(',')
                    .append(count).append(',').append(gap).append('\n');
        }
    }

    @Test
    void sigkillPreservesReservationAndDiscardsUncommittedRenewal(@TempDir Path directory) throws Exception {
        killAtMarker(directory, "before-renewal-commit");
        var persisted = new MerchantMarket(directory, new Random(2));
        assertEquals(MIDNIGHT, persisted.current().startsAt());
        assertEquals(1, MerchantOperationLedger.open(directory).reservedStock(MIDNIGHT, "last-unit"));
        killAtMarker(directory, "after-renewal-commit");
        var renewed = new MerchantMarket(directory, new Random(3));
        assertEquals(MIDNIGHT + DAY, renewed.current().startsAt());
        assertEquals(1, MerchantOperationLedger.open(directory).reservedStock(MIDNIGHT, "last-unit"));
        assertEquals(0, MerchantOperationLedger.open(directory).reservedStock(renewed.current().startsAt(), "last-unit"));
    }

    private static void killAtMarker(Path directory, String phase) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Path output = directory.resolve(phase + ".log");
        Process child = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                CrashChild.class.getName(), directory.toString(), phase)
                .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            while (child.isAlive() && System.nanoTime() < deadline
                    && (!Files.exists(output) || !Files.readString(output).contains("READY"))) {
                Thread.sleep(20);
            }
            assertTrue(child.isAlive() && Files.readString(output).contains("READY"), Files.readString(output));
            child.destroyForcibly();
            assertTrue(child.waitFor(10, TimeUnit.SECONDS));
            assertNotEquals(0, child.exitValue());
        } finally {
            if (child.isAlive()) {
                child.destroyForcibly();
            }
        }
    }

    public static final class CrashChild {
        public static void main(String[] args) throws Exception {
            Path directory = Path.of(args[0]);
            var market = new MerchantMarket(directory, new Random(88));
            if ("before-renewal-commit".equals(args[1])) {
                market.renew(MIDNIGHT, MerchantConfig.defaults(), List.of());
                MerchantOperationLedger.open(directory).recordDurable(pending("crash", MIDNIGHT));
                // Represent a torn staging file from an interrupted next-cycle write.
                Files.writeString(directory.resolve("market-cycle.json.tmp"), "{\"format\":1,");
            } else {
                market.renew(MIDNIGHT + DAY, MerchantConfig.defaults(), List.of());
            }
            System.out.println("READY");
            Thread.sleep(TimeUnit.MINUTES.toMillis(1));
        }
    }

    private static OperationRecord pending(String opId, long cycle) {
        return new OperationRecord(opId, "player", "session", "merchant", "banker", "last-unit", 5,
                "CD_FOR_ITEM", 100, opId, "cobblemon:jaw_fossil|1", "", OperationState.ITEM_PAYMENT_PENDING,
                cycle, "Reserved before debit", cycle);
    }
}
