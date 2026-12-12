package com.xshonsi.cobbleroyale.gametest;

import com.cobblemon.mod.common.CobblemonItemComponents;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.merchant.MerchantCatalog;
import com.xshonsi.cobbleroyale.merchant.MerchantConfig;
import com.xshonsi.cobbleroyale.merchant.MerchantModule;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.OperationState;
import com.xshonsi.cobbleroyale.merchant.MerchantRegistry;
import com.xshonsi.cobbleroyale.merchant.MerchantRole;
import com.xshonsi.cobbleroyale.merchant.MerchantService;
import com.xshonsi.cobbleroyale.merchant.MerchantTechnicalMachines;
import com.xshonsi.cobbleroyale.merchant.PokemonRewardCatalog;
import com.xshonsi.cobbleroyale.merchant.PokemonRewardDelivery;
import com.xshonsi.cobbleroyale.merchant.RoyalePokemonCapsuleItem;
import com.xshonsi.cobbleroyale.merchant.RoyaleTradeAtelierBlock;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.math.BigInteger;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * F8 Fabric GameTests verifying Merchant Expansion V3 in a real Minecraft 1.21.1 + Cobblemon + CobbleDollars server:
 * 1. Disjoint POIs & deterministic professions for all 8 Royale Trade Ateliers.
 * 2. Live POI acquisition/release, 4 rotations, collision, and villager assignment.
 * 3. Live native TM purchases, fail-closed gates, replay rejection and two-player concurrency.
 * 4. Full 270/270 Pokemon validation against live Cobblemon 1.8.4 + idempotent Party/PC delivery with NBT opId.
 */
public final class MerchantExpansionGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void merchant_registry_and_disjoint_pois_8_of_8(GameTestHelper test) {
        Set<BlockState> claimedStates = new HashSet<>();
        for (MerchantRole role : MerchantRole.values()) {
            RoyaleTradeAtelierBlock block = MerchantRegistry.atelierBlock(role);
            PoiType poi = MerchantRegistry.poi(role);
            VillagerProfession prof = MerchantRegistry.profession(role);
            test.assertTrue(block != null, "Missing Atelier block for " + role);
            test.assertTrue(poi != null, "Missing POI for " + role);
            test.assertTrue(prof != null, "Missing profession for " + role);

            // Exactly 4 horizontal rotations per Atelier, strictly disjoint across all 8 POIs
            test.assertTrue(poi.matchingStates().size() == 4,
                    "Expected 4 horizontal states in POI for " + role + ", got " + poi.matchingStates().size());
            for (BlockState st : poi.matchingStates()) {
                test.assertTrue(claimedStates.add(st), "Overlapping POI BlockState detected: " + st);
                Optional<Holder<PoiType>> mapped = PoiTypes.forState(st);
                test.assertTrue(mapped.isPresent() && mapped.get().is(MerchantRegistry.poiKey(role)),
                        "PoiTypes.forState mismatch for " + role);
                test.assertTrue(mapped.get().is(PoiTypeTags.ACQUIRABLE_JOB_SITE),
                        "POI missing from minecraft:acquirable_job_site tag: " + role);
            }

            // Deterministic profession check: profession accepts ONLY its own POI and rejects all other 7
            Holder<PoiType> ownHolder = BuiltInRegistries.POINT_OF_INTEREST_TYPE.getHolderOrThrow(MerchantRegistry.poiKey(role));
            test.assertTrue(prof.heldJobSite().test(ownHolder), "Profession rejected own heldJobSite: " + role);
            test.assertTrue(prof.acquirableJobSite().test(ownHolder), "Profession rejected own acquirableJobSite: " + role);
            for (MerchantRole other : MerchantRole.values()) {
                if (other == role) continue;
                Holder<PoiType> otherHolder = BuiltInRegistries.POINT_OF_INTEREST_TYPE.getHolderOrThrow(MerchantRegistry.poiKey(other));
                test.assertFalse(prof.acquirableJobSite().test(otherHolder),
                        "Non-disjoint profession " + role + " accepted POI of " + other);
            }
        }
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void merchant_poi_placement_rotations_and_release(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        PoiManager poiManager = level.getPoiManager();
        int idx = 0;
        for (MerchantRole role : MerchantRole.values()) {
            BlockPos rel = new BlockPos(1 + (idx % 4) * 2, 2, 1 + (idx / 4) * 2);
            Direction facing = Direction.from2DDataValue(idx % 4);
            BlockState state = MerchantRegistry.atelierBlock(role).defaultBlockState()
                    .setValue(RoyaleTradeAtelierBlock.FACING, facing);
            test.setBlock(rel, state);
            BlockPos abs = test.absolutePos(rel);

            // Verify light level = 10 and non-empty VoxelShape
            test.assertTrue(state.getLightEmission() == 10, "Atelier lamp light emission must be 10");
            test.assertFalse(state.getCollisionShape(level, abs).isEmpty(), "Atelier must have collision shape");

            // Verify PoiManager registers the exact exclusive POI at this block position
            Optional<Holder<PoiType>> atPos = poiManager.getType(abs);
            test.assertTrue(atPos.isPresent() && atPos.get().is(MerchantRegistry.poiKey(role)),
                    "PoiManager did not register exclusive POI for " + role + " at " + abs);

            // Destroy block and verify POI is cleanly released
            test.setBlock(rel, Blocks.AIR);
            test.assertFalse(poiManager.getType(abs).isPresent(),
                    "PoiManager did not release POI after breaking Atelier for " + role);
            idx++;
        }
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "merchant_specialty_tx", timeoutTicks = 1500)
    public void merchant_native_tm_payment_replay_gates_and_concurrency(GameTestHelper test) throws ReflectiveOperationException {
        ServerLevel level = test.getLevel();
        MerchantService service = MerchantModule.service(level.getServer());
        var economy = CobbleRoyale.runtime(level.getServer()).economy();
        var offer = service.currentOffers(MerchantRole.TM_INSTRUCTOR).stream()
                .filter(candidate -> candidate.maxStock() >= 2).findFirst().orElseThrow();
        var tm = MerchantTechnicalMachines.stack(offer.rewardVariant(), 1);
        BigInteger starting = BigInteger.valueOf(100_000);
        BigInteger afterPurchase = starting.subtract(BigInteger.valueOf(offer.referencePriceCd()));

        Villager merchant = EntityType.VILLAGER.create(level);
        test.assertTrue(merchant != null, "Failed to create the TM Instructor");
        BlockPos pos = test.absolutePos(new BlockPos(2, 2, 2));
        merchant.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        merchant.setVillagerData(merchant.getVillagerData().setProfession(MerchantRegistry.profession(offer.role())).setLevel(2));
        merchant.setNoAi(true);
        merchant.setNoGravity(true);
        level.addFreshEntity(merchant);

        Villager secondMerchant = EntityType.VILLAGER.create(level);
        test.assertTrue(secondMerchant != null, "Failed to create the second TM Instructor");
        secondMerchant.moveTo(pos.getX() + 1.5, pos.getY(), pos.getZ() + 1.5);
        secondMerchant.setVillagerData(merchant.getVillagerData());
        secondMerchant.setNoAi(true);
        secondMerchant.setNoGravity(true);
        level.addFreshEntity(secondMerchant);

        ServerPlayer p1 = test.makeMockServerPlayerInLevel();
        ServerPlayer p2 = test.makeMockServerPlayerInLevel();
        for (ServerPlayer player : List.of(p1, p2)) {
            player.setNoGravity(true);
            player.moveTo(pos.getX() + 1.5, pos.getY(), pos.getZ() + 0.5);
            player.getClass().getMethod("cobbleDollars$setCobbleDollars", BigInteger.class).invoke(player, starting);
            service.openSession(player, player == p1 ? merchant : secondMerchant, offer.role());
        }

        MerchantConfig original = service.config();
        service.applyConfigForTest(original.withGates(false, false, true));
        try {
            var locked = service.handlePurchase(p1, purchase(service, p1, merchant, offer.offerId(), "disabled"));
            test.assertValueEqual(locked.messageKey(), "screen.cobbleroyale.merchant.status.gate_cd", "CD gate");
        } finally {
            service.applyConfigForTest(original);
        }

        List<MerchantService.PurchaseOutcome> orders = new ArrayList<>(2);
        test.startSequence().thenIdle(original.minRequestIntervalTicks() + 1).thenExecute(() -> {
            var first = purchase(service, p1, merchant, offer.offerId(), "first");
            orders.add(service.handlePurchase(p1, first));
            orders.add(service.handlePurchase(p2, purchase(service, p2, secondMerchant, offer.offerId(), "second")));
            test.assertTrue(orders.stream().allMatch(MerchantService.PurchaseOutcome::accepted),
                    "Both paid TM orders must be accepted");
            test.assertFalse(service.handlePurchase(p1, first).accepted(), "Replaying the first order must fail");
        }).thenWaitUntil(() -> {
            for (var order : orders) {
                var record = service.ledger().find(order.operationId()).orElseThrow();
                test.assertValueEqual(record.state(), OperationState.COMPLETED, "Durable paid TM delivery");
                test.assertTrue(record.rewardSpec().endsWith("|tm|" + offer.rewardVariant()), "The paid order must persist the move");
            }
            for (ServerPlayer player : List.of(p1, p2)) {
                int count = player.getInventory().items.stream()
                        .filter(stack -> ItemStack.isSameItemSameComponents(stack, tm)).mapToInt(ItemStack::getCount).sum();
                test.assertTrue(count == 1, "One native TM with the correct move component per order");
                test.assertValueEqual(economy.balance(player), afterPurchase, "Exactly one debit");
            }
            test.assertTrue(service.remainingStock(offer) == offer.maxStock() - 2, "Exactly two stock units");
        }).thenIdle(original.minRequestIntervalTicks() + 1).thenExecute(() -> {
            try {
                var wrongRole = service.handlePurchase(p1, purchase(service, p1, merchant, "direct_prize_eevee", "wrong-role"));
                test.assertValueEqual(wrongRole.messageKey(), "screen.cobbleroyale.merchant.err.invalid", "Wrong role");
                p2.moveTo(pos.getX() + 30.0, pos.getY(), pos.getZ());
                var outOfRange = service.handlePurchase(p2, purchase(service, p2, secondMerchant, offer.offerId(), "range"));
                test.assertValueEqual(outOfRange.messageKey(), "screen.cobbleroyale.merchant.err.invalid", "Out of range");
            } finally {
                for (ServerPlayer player : List.of(p1, p2)) {
                    service.onPlayerLeave(player.getUUID());
                    CobbleRoyale.runtime(level.getServer()).onPlayerLeave(player.getUUID());
                    level.getServer().getPlayerList().remove(player);
                }
                merchant.discard();
                secondMerchant.discard();
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "merchant_market_last_slot", timeoutTicks = 1500)
    public void merchant_last_unit_shared_between_two_villagers_and_rejects_stale_cycle(GameTestHelper test)
            throws ReflectiveOperationException, java.io.IOException {
        ServerLevel level = test.getLevel();
        MerchantService service = MerchantModule.service(level.getServer());
        var economy = CobbleRoyale.runtime(level.getServer()).economy();
        var offer = service.currentOffers(MerchantRole.MR_LUCKY).stream()
                .min(java.util.Comparator.comparingInt(service::remainingStock)).orElseThrow();
        long activeCycle = service.currentMarketCycleId();
        // Seed already sold units so the race exercises the last unit regardless of the sampled special.
        for (int sold = service.remainingStock(offer); sold > 1; sold--) {
            String fixture = "historic-merchant-test-" + sold;
            service.ledger().recordDurable(new com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.OperationRecord(
                    fixture, fixture, fixture, fixture, offer.role().key(), offer.offerId(),
                    MerchantCatalog.CATALOG_VERSION, offer.tradeClass().name(), 0, fixture, "", "",
                    OperationState.COMPLETED, activeCycle, "GameTest stock fixture", activeCycle));
        }
        test.assertValueEqual(service.remainingStock(offer), 1, "One globally available unit");
        BigInteger balance = BigInteger.valueOf(offer.referencePriceCd() + 100_000L);
        BlockPos origin = test.absolutePos(new BlockPos(2, 2, 2));
        var sellers = new ArrayList<Villager>();
        var buyers = new ArrayList<ServerPlayer>();
        for (int i = 0; i < 2; i++) {
            Villager seller = EntityType.VILLAGER.create(level);
            test.assertTrue(seller != null, "Cannot make merchant");
            seller.moveTo(origin.getX() + i * 2.0, origin.getY(), origin.getZ());
            seller.setVillagerData(seller.getVillagerData().setProfession(MerchantRegistry.profession(offer.role())).setLevel(2));
            seller.setNoAi(true);
            seller.setNoGravity(true);
            level.addFreshEntity(seller);
            sellers.add(seller);
            ServerPlayer buyer = test.makeMockServerPlayerInLevel();
            buyer.setNoGravity(true);
            buyer.moveTo(origin.getX() + i * 2.0, origin.getY(), origin.getZ() + 1.0);
            buyer.getClass().getMethod("cobbleDollars$setCobbleDollars", BigInteger.class).invoke(buyer, balance);
            buyers.add(buyer);
            service.openSession(buyer, seller, offer.role());
        }

        ServerPlayer firstBuyer = buyers.getFirst();
        var stale = new MerchantNetworking.PurchaseRequestPayload(sellers.getFirst().getId(), offer.offerId(),
                MerchantCatalog.CATALOG_VERSION, service.currentPurchaseToken(firstBuyer.getUUID()),
                "old-cycle", activeCycle - 14_400_000);
        test.assertValueEqual(service.handlePurchase(firstBuyer, stale).messageKey(),
                "screen.cobbleroyale.merchant.err.cycle_changed", "Reject the previous displayed cycle");

        var accepted = new ArrayList<MerchantService.PurchaseOutcome>();
        test.startSequence().thenIdle(service.config().minRequestIntervalTicks() + 1).thenExecute(() -> {
            accepted.add(service.handlePurchase(firstBuyer,
                    purchase(service, firstBuyer, sellers.getFirst(), offer.offerId(), "last-slot")));
            var blocked = service.handlePurchase(buyers.getLast(),
                    purchase(service, buyers.getLast(), sellers.getLast(), offer.offerId(), "same-last-slot"));
            test.assertTrue(accepted.getFirst().accepted(), "First buyer reserves the last unit");
            test.assertValueEqual(blocked.messageKey(), "screen.cobbleroyale.merchant.err.out_of_stock",
                    "A second villager must share the pending reservation");
        }).thenWaitUntil(() -> {
            var order = service.ledger().find(accepted.getFirst().operationId()).orElseThrow();
            test.assertValueEqual(order.state(), OperationState.COMPLETED, "Single durable capsule delivery");
            test.assertValueEqual(order.marketCycleId(), activeCycle, "Cycle persisted with the reservation");
            test.assertValueEqual(service.remainingStock(offer), 0, "One globally sold-out offer");
            test.assertValueEqual(economy.balance(firstBuyer), balance.subtract(BigInteger.valueOf(offer.referencePriceCd())),
                    "Winner charged once");
            test.assertValueEqual(economy.balance(buyers.getLast()), balance, "Other buyer had no debit");
        }).thenExecute(() -> {
            for (ServerPlayer buyer : buyers) {
                service.onPlayerLeave(buyer.getUUID());
                CobbleRoyale.runtime(level.getServer()).onPlayerLeave(buyer.getUUID());
                level.getServer().getPlayerList().remove(buyer);
            }
            sellers.forEach(Villager::discard);
        }).thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "merchant_pokemon_storage")
    public void merchant_rejects_full_pokemon_storage_before_payment(GameTestHelper test)
            throws ReflectiveOperationException {
        var level = test.getLevel();
        var server = level.getServer();
        var service = MerchantModule.service(server);
        var economy = CobbleRoyale.runtime(server).economy();
        var offer = service.currentOffers(MerchantRole.PRIZE_DEALER).getFirst();
        var buyer = test.makeMockServerPlayerInLevel();
        var merchant = EntityType.VILLAGER.create(level);
        test.assertTrue(merchant != null, "Create the test merchant");
        BlockPos anchor = test.absolutePos(new BlockPos(2, 2, 2));
        merchant.moveTo(anchor.getX() + 0.5, anchor.getY(), anchor.getZ() + 0.5);
        merchant.setVillagerData(merchant.getVillagerData().setProfession(MerchantRegistry.profession(offer.role())).setLevel(2));
        merchant.setNoAi(true);
        merchant.setNoGravity(true);
        level.addFreshEntity(merchant);
        buyer.setNoGravity(true);
        buyer.moveTo(anchor.getX() + 1.5, anchor.getY(), anchor.getZ() + 0.5);

        var storage = com.cobblemon.mod.common.Cobblemon.INSTANCE.getStorage();
        Object party = storage.getClass().getMethod("getParty", ServerPlayer.class).invoke(storage, buyer);
        Object pc = storage.getClass().getMethod("getPC", ServerPlayer.class).invoke(storage, buyer);
        try {
            Class<?> pcClass = Class.forName("com.cobblemon.mod.common.api.storage.pc.PCStore");
            Class<?> function = Class.forName("kotlin.jvm.functions.Function1");
            pcClass.getMethod("resize$default", pcClass, int.class, boolean.class, function, int.class, Object.class)
                    .invoke(null, pc, 1, true, null, 4, null);
            List<?> boxes = (List<?>) pc.getClass().getMethod("getBoxes").invoke(pc);
            test.assertValueEqual(boxes.size(), 1, "One controlled PC box for the test");
            fillPokemonSlots(party, 6);
            fillPokemonSlots(boxes.getFirst(), 30);
            test.assertFalse(PokemonRewardDelivery.hasStorageCapacity(buyer), "The native party and PC are both full");

            BigInteger before = BigInteger.valueOf(offer.referencePriceCd() + 5_000);
            buyer.getClass().getMethod("cobbleDollars$setCobbleDollars", BigInteger.class).invoke(buyer, before);
            int stock = service.remainingStock(offer);
            int orders = service.ledger().allRecords().size();
            service.openSession(buyer, merchant, offer.role());
            var outcome = service.handlePurchase(buyer, purchase(service, buyer, merchant, offer.offerId(), "storage-full"));
            test.assertFalse(outcome.accepted(), "Full storage must block contract purchases");
            test.assertValueEqual(outcome.messageKey(), "item.cobbleroyale.royale_capsule.storage_full", "Storage notice");
            test.assertValueEqual(economy.balance(buyer), before, "No provider debit");
            test.assertValueEqual(service.remainingStock(offer), stock, "No stock reservation");
            test.assertValueEqual(service.ledger().allRecords().size(), orders, "No durable order was made");
        } finally {
            party.getClass().getMethod("clearParty").invoke(party);
            pc.getClass().getMethod("clearPC").invoke(pc);
            service.onPlayerLeave(buyer.getUUID());
            CobbleRoyale.runtime(server).onPlayerLeave(buyer.getUUID());
            server.getPlayerList().remove(buyer);
            merchant.discard();
        }
        test.succeed();
    }

    private static void fillPokemonSlots(Object storage, int count) throws ReflectiveOperationException {
        var set = storage.getClass().getMethod("set", int.class, com.cobblemon.mod.common.pokemon.Pokemon.class);
        var properties = com.cobblemon.mod.common.api.pokemon.PokemonProperties.Companion.parse("rattata");
        for (int i = 0; i < count; i++) {
            set.invoke(storage, i, properties.create());
        }
    }

    private static MerchantNetworking.PurchaseRequestPayload purchase(MerchantService service, ServerPlayer player,
                                                                       Villager merchant, String offer, String nonce) {
        return new MerchantNetworking.PurchaseRequestPayload(merchant.getId(), offer, MerchantCatalog.CATALOG_VERSION,
                service.currentPurchaseToken(player.getUUID()), nonce, service.currentMarketCycleId());
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void merchant_pokemon_270_live_cobblemon_validation_and_idempotent_delivery(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        PokemonRewardCatalog.ValidationReport report = PokemonRewardCatalog.get().validateAgainstCobblemon();
        test.assertTrue(report.totalRows() == 270, "Total Pokemon rows must be 270, got " + report.totalRows());
        test.assertTrue(report.validCount() + report.rejectedCount() == 270,
                "Every single row must be accounted for (valid + rejected == 270)");
        test.assertTrue(report.validCount() >= 250,
                "Expected >=250 valid Cobblemon species out of 270, got " + report.validCount());

        // Export live proposal + rejected CSV if export property is configured (or to build dir for evidence collection)
        String exportDir = System.getProperty("cobbleroyale.merchant.exportDir", "");
        if (!exportDir.isBlank()) {
            try {
                Path dir = Path.of(exportDir);
                PokemonRewardCatalog.writeProposalAndRejections(
                        report,
                        dir.resolve("pokemon_rewards_proposal.json"),
                        dir.resolve("pokemon_rejected.csv"));
            } catch (Exception e) {
                throw new RuntimeException("Failed exporting Pokemon proposal", e);
            }
        }

        // Verify real Cobblemon 1.8.4 idempotent delivery with persistent UUID & NBT opId
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        PokemonRewardCatalog.ValidatedEntry sample = report.validEntries().get(0);
        String opId = UUID.randomUUID().toString();

        PokemonRewardDelivery.DeliveryResult first = PokemonRewardDelivery.deliverIdempotent(player, opId, sample, true);
        test.assertTrue(first.delivered(), "First delivery must succeed");
        test.assertTrue(first.pokemonUuid() != null, "Delivered Pokemon must expose persistent UUID");

        Optional<UUID> found = PokemonRewardDelivery.findDeliveredPokemonUuid(player, opId);
        test.assertTrue(found.isPresent() && found.get().equals(first.pokemonUuid()),
                "Delivered Pokemon must be locatable across Party/PC by durable operationId");

        // Second call with SAME opId MUST be idempotent (no duplicate Pokemon!)
        int countBefore = PokemonRewardDelivery.partyOccupiedCount(player);
        PokemonRewardDelivery.DeliveryResult second = PokemonRewardDelivery.deliverIdempotent(player, opId, sample, true);
        test.assertTrue(second.delivered() && "ALREADY_PRESENT".equals(second.destination()),
                "Second delivery with same opId must return ALREADY_PRESENT");
        int countAfter = PokemonRewardDelivery.partyOccupiedCount(player);
        test.assertTrue(countBefore == countAfter, "Idempotent delivery must NEVER duplicate Pokemon");

        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void merchant_specialties_resolve_real_items_moves_and_dependencies(GameTestHelper test) {
        var catalog = MerchantCatalog.get();
        var defaults = MerchantConfig.defaults();
        boolean hasCuisine = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cobblecuisine");
        Set<String> products = new HashSet<>();
        for (var offer : catalog.allOffers()) {
            test.assertTrue(products.add(offer.productKey()), "Duplicate product " + offer.productKey());
            var live = catalog.resolveLive(offer, defaults, offer.maxStock());
            if (!hasCuisine && "cobblecuisine".equals(offer.dependencyModId())) {
                test.assertValueEqual(live.status(), MerchantCatalog.OfferStatus.LOCKED_MISSING_DEP, offer.offerId());
                continue;
            }
            test.assertTrue(live.active(), "Expected registered offer " + offer.offerId() + ": " + live.status());
            test.assertTrue(catalog.availableForRotation(offer), "Expected live product for market rotation: " + offer.offerId());
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(offer.rewardItemId()));
            test.assertTrue(item != Items.AIR && offer.rewardQuantity() <= new ItemStack(item).getMaxStackSize(),
                    "Invalid item or lot quantity for " + offer.offerId());
            if (offer.tradeClass() == MerchantCatalog.TradeClass.CD_FOR_TM) {
                var tm = MerchantTechnicalMachines.stack(offer.rewardVariant(), offer.rewardQuantity());
                var move = tm.get(CobblemonItemComponents.TM_MOVE);
                test.assertTrue(move != null && move.getMoveName().equals(ResourceLocation.parse(offer.rewardVariant()).getPath()),
                        "Expected native move data for " + offer.offerId());
            }
        }
        for (var role : MerchantRole.values()) {
            test.assertTrue(catalog.offersFor(role).stream().anyMatch(offer ->
                    catalog.resolveLive(offer, defaults, offer.maxStock()).active()), "Empty merchant: " + role);
        }
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void merchant_v4_capsule_and_direct_contract_claim_to_party_and_pc(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        // Verify all 22 Royale items are registered
        for (String tier : MerchantRegistry.CAPSULE_TIERS) {
            test.assertTrue(MerchantRegistry.capsuleItem(tier) != null, "Missing capsule item: " + tier);
        }
        for (String sp : MerchantRegistry.DIRECT_CONTRACT_SPECIES) {
            test.assertTrue(MerchantRegistry.contractItem(sp) != null, "Missing contract item: " + sp);
        }
        for (String sp : MerchantRegistry.COLLECTIBLE_PIN_SPECIES) {
            test.assertTrue(MerchantRegistry.pinItem(sp) != null, "Missing pin item: " + sp);
        }

        // Right-click a stamped Direct Eevee Contract -> delivers Eevee to Party and consumes 1 contract
        var eeveeEntry = PokemonRewardCatalog.validateDirect("eevee", 15, 20, "boosted");
        test.assertTrue(eeveeEntry.valid(), "Eevee must be valid in Cobblemon 1.8.4");
        String opDirect = UUID.randomUUID().toString();
        ItemStack contract = RoyalePokemonCapsuleItem.stampReward(
                MerchantRegistry.contractItem("eevee"), opDirect, "direct", eeveeEntry, false, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, contract);
        var resDirect = contract.use(level, player, InteractionHand.MAIN_HAND);
        test.assertTrue(resDirect.getResult().consumesAction(), "Direct contract use must succeed");
        test.assertTrue(player.getMainHandItem().isEmpty(), "Direct contract must be consumed once claimed");
        test.assertTrue(PokemonRewardDelivery.findDeliveredPokemonUuid(player, opDirect).isPresent(),
                "Direct Eevee must exist in Party/PC tagged with opId");

        // Right-click a Legendary Gacha Capsule -> rolls/delivers from legendary pool and consumes 1 capsule
        ItemStack capsule = new ItemStack(MerchantRegistry.capsuleItem("legendary"), 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, capsule);
        var resCapsule = capsule.use(level, player, InteractionHand.MAIN_HAND);
        test.assertTrue(resCapsule.getResult().consumesAction(), "Legendary capsule use must succeed");
        test.assertTrue(player.getMainHandItem().isEmpty(), "Capsule must be consumed once claimed");
        test.assertTrue(PokemonRewardDelivery.partyOccupiedCount(player) >= 2,
                "Player party should now hold both the direct Eevee and the claimed Legendary capsule reward");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void merchant_completion_validates_268_and_uses_native_pc(GameTestHelper test) {
        var report = PokemonRewardCatalog.get().validateAgainstCobblemon();
        Set<String> rejected = new HashSet<>();
        report.rejectedEntries().forEach(entry -> rejected.add(entry.raw().rawPokemonId()));
        test.assertTrue(report.validCount() == 268 && rejected.equals(Set.of("alolan_pikachu", "netherite_gholdengo")),
                "Expected precisely 268 accepted rows and the two unregistered forms: " + rejected);
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        var sample = report.validEntries().getFirst();
        for (int i = 0; i < 6; i++) {
            var result = PokemonRewardDelivery.deliverIdempotent(player, UUID.randomUUID().toString(), sample, false);
            test.assertTrue("PARTY".equals(result.destination()), "Expected six native Party slots");
        }
        String operation = UUID.randomUUID().toString();
        var pc = PokemonRewardDelivery.deliverIdempotent(player, operation, sample, true);
        test.assertTrue("PC".equals(pc.destination()), "Full Party must route to native PC");
        var replay = PokemonRewardDelivery.deliverIdempotent(player, operation, sample, false);
        test.assertTrue("ALREADY_PRESENT".equals(replay.destination()) && pc.pokemonUuid().equals(replay.pokemonUuid()),
                "A retried delivery must find the existing native PC reward");
        test.succeed();
    }
}
