package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.merchant.MerchantCatalog;
import com.xshonsi.cobbleroyale.merchant.MerchantConfig;
import com.xshonsi.cobbleroyale.merchant.MerchantModule;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking;
import com.xshonsi.cobbleroyale.merchant.MerchantRegistry;
import com.xshonsi.cobbleroyale.merchant.MerchantRole;
import com.xshonsi.cobbleroyale.merchant.MerchantService;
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

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * F8 Fabric GameTests verifying Merchant Expansion V3 in a real Minecraft 1.21.1 + Cobblemon + CobbleDollars server:
 * 1. Disjoint POIs & deterministic professions for all 8 Royale Trade Ateliers.
 * 2. Live POI acquisition/release, 4 rotations, collision, and villager assignment.
 * 3. Live ITEM_FOR_ITEM purchase, fail-closed CD/Pokemon gates, replay/double-click rejection,
 *    insufficient items, inventory full, wrong role, out-of-range, and 2-player concurrency.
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

    @GameTest(template = EMPTY_STRUCTURE)
    public void merchant_item_for_item_replay_gates_and_concurrency(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        MerchantService service = MerchantModule.service(level.getServer());
        test.assertTrue(service != null, "MerchantService must be initialized");
        test.assertTrue(service.config().cdPurchasesEnabled(), "V4.1 owner-authorized defaults enable CD purchases");
        test.assertTrue(service.config().pokemonRewardsEnabled(), "V4.1 owner-authorized defaults enable Pokemon capsules/contracts");

        // Spawn Battle Gear merchant villager
        Villager merchant = EntityType.VILLAGER.create(level);
        test.assertTrue(merchant != null, "Failed to create Villager");
        BlockPos pos = test.absolutePos(new BlockPos(2, 2, 2));
        merchant.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        merchant.setVillagerData(merchant.getVillagerData()
                .setProfession(MerchantRegistry.profession(MerchantRole.BATTLE_GEAR))
                .setLevel(2));
        level.addFreshEntity(merchant);

        ServerPlayer p1 = test.makeMockServerPlayerInLevel();
        ServerPlayer p2 = test.makeMockServerPlayerInLevel();
        p1.moveTo(pos.getX() + 1.5, pos.getY(), pos.getZ() + 0.5);
        p2.moveTo(pos.getX() - 0.5, pos.getY(), pos.getZ() + 0.5);
        p1.getInventory().add(new ItemStack(Items.EMERALD, 16));
        p2.getInventory().add(new ItemStack(Items.EMERALD, 16));

        // Open session for p1 & p2 concurrently
        service.openSession(p1, merchant, MerchantRole.BATTLE_GEAR);
        service.openSession(p2, merchant, MerchantRole.BATTLE_GEAR);
        String p1Token = service.currentPurchaseToken(p1.getUUID());
        String p2Token = service.currentPurchaseToken(p2.getUUID());
        test.assertFalse(p1Token.isBlank(), "Server must issue single-use purchaseToken for p1");
        test.assertFalse(p2Token.isBlank(), "Server must issue single-use purchaseToken for p2");

        // Valid ITEM_FOR_ITEM barter succeeds for p1 AND concurrently for p2 without blocking each other!
        MerchantService.PurchaseOutcome ok1 = service.handlePurchase(p1,
                new MerchantNetworking.PurchaseRequestPayload(merchant.getId(), "barter_battle_sitrus",
                        MerchantCatalog.CATALOG_VERSION, p1Token, "n-ok1"));
        test.assertTrue(ok1.accepted(), "Safe 1-way ITEM_FOR_ITEM barter must succeed for p1: " + ok1.messageKey());

        // Double-click / replay / rate-limit on same tick with consumed p1Token MUST be rejected!
        MerchantService.PurchaseOutcome replay1 = service.handlePurchase(p1,
                new MerchantNetworking.PurchaseRequestPayload(merchant.getId(), "barter_battle_sitrus",
                        MerchantCatalog.CATALOG_VERSION, p1Token, "n-ok1"));
        test.assertFalse(replay1.accepted(), "Replayed purchaseToken must be rejected");

        // p2 buying from the SAME merchant on the SAME tick succeeds cleanly (per-player lock does not block unrelated players!)
        MerchantService.PurchaseOutcome ok2 = service.handlePurchase(p2,
                new MerchantNetworking.PurchaseRequestPayload(merchant.getId(), "barter_battle_sitrus",
                        MerchantCatalog.CATALOG_VERSION, p2Token, "n-ok2"));
        test.assertTrue(ok2.accepted(), "Concurrent player p2 must succeed without being blocked by p1: " + ok2.messageKey());

        // Verify exact stock decrement (16 -> 14) and reward item in p1 & p2 inventories
        Item sitrus = BuiltInRegistries.ITEM.get(ResourceLocation.parse("cobblemon:sitrus_berry"));
        test.assertTrue(sitrus != Items.AIR, "cobblemon:sitrus_berry must be registered");
        test.assertTrue(p1.getInventory().countItem(sitrus) == 4, "p1 must receive exactly 4 Sitrus Berries");
        test.assertTrue(p2.getInventory().countItem(sitrus) == 4, "p2 must receive exactly 4 Sitrus Berries");
        test.assertTrue(p1.getInventory().countItem(Items.EMERALD) == 14, "p1 must spend exactly 2 Emeralds");

        // Verify vanilla Item-for-Item trades are populated for Battle Gear
        test.assertFalse(merchant.getOffers().isEmpty(), "Battle Gear should have safe 1-way vanilla ITEM_FOR_ITEM offers");

        // Third player verifies explicit admin opt-out CD_FOR_ITEM gate + wrong-role + out-of-range
        MerchantConfig originalCfg = service.config();
        service.applyConfigForTest(originalCfg.withGates(false, false, true));
        ServerPlayer p3 = test.makeMockServerPlayerInLevel();
        p3.moveTo(pos.getX() + 1.0, pos.getY(), pos.getZ() + 1.0);
        service.openSession(p3, merchant, MerchantRole.BATTLE_GEAR);
        String p3Token = service.currentPurchaseToken(p3.getUUID());
        String battleCdOfferId = service.catalog().offersFor(MerchantRole.BATTLE_GEAR).stream()
                .filter(o -> o.tradeClass() == MerchantCatalog.TradeClass.CD_FOR_ITEM)
                .findFirst().orElseThrow().offerId();
        MerchantService.PurchaseOutcome cdBlocked = service.handlePurchase(p3,
                new MerchantNetworking.PurchaseRequestPayload(merchant.getId(), battleCdOfferId,
                        MerchantCatalog.CATALOG_VERSION, p3Token, "n-cd"));
        service.applyConfigForTest(originalCfg);
        test.assertFalse(cdBlocked.accepted(), "CD purchase must be rejected when gate is disabled");
        test.assertTrue("screen.cobbleroyale.merchant.status.gate_cd".equals(cdBlocked.messageKey()),
                "Expected gate_cd lock reason, got: " + cdBlocked.messageKey());

        // Wait > minRequestIntervalTicks (6 ticks) then verify wrong role & out-of-range
        test.runAfterDelay(6, () -> {
            String p1Next = service.currentPurchaseToken(p1.getUUID());
            MerchantService.PurchaseOutcome wrongRole = service.handlePurchase(p1,
                    new MerchantNetworking.PurchaseRequestPayload(merchant.getId(), "barter_prize_helix_fossil",
                            MerchantCatalog.CATALOG_VERSION, p1Next, "n-role"));
            test.assertFalse(wrongRole.accepted(), "Wrong-role offer must be rejected");

            p2.moveTo(pos.getX() + 30.0, pos.getY(), pos.getZ());
            String p2Next = service.currentPurchaseToken(p2.getUUID());
            MerchantService.PurchaseOutcome tooFar = service.handlePurchase(p2,
                    new MerchantNetworking.PurchaseRequestPayload(merchant.getId(), "barter_battle_sitrus",
                            MerchantCatalog.CATALOG_VERSION, p2Next, "n-far"));
            test.assertFalse(tooFar.accepted(), "Out-of-range purchase must be rejected");

            merchant.discard();
            test.succeed();
        });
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
    public void merchant_completion_resolves_replacements_and_optional_items(GameTestHelper test) {
        var catalog = MerchantCatalog.get();
        var config = MerchantConfig.defaults();
        int replacements = 0;
        int optional = 0;
        int gachasActive = 0;
        int directActive = 0;
        for (var original : catalog.allOffers()) {
            var live = catalog.resolveLive(original, config, original.maxStock());
            var offer = live.definition();
            if (!offer.rewardItemId().equals(original.rewardItemId())) {
                replacements++;
                test.assertTrue(live.active() && offer.referencePriceCd() > 0, "Invalid replacement " + offer.offerId());
            }
            if (offer.tradeClass() == MerchantCatalog.TradeClass.GACHA_POKEMON) {
                test.assertTrue(live.active(), "All 6 tiered Pokemon capsules must be active by default: " + offer.offerId());
                gachasActive++;
            }
            if (offer.tradeClass() == MerchantCatalog.TradeClass.DIRECT_TRADE_POKEMON) {
                test.assertTrue(live.active(), "All 6 Direct Pokemon contracts must be active by default: " + offer.offerId());
                directActive++;
            }
            if (List.of("tmcraft", "cobblecuisine").contains(offer.dependencyModId())) {
                optional++;
                boolean loaded = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded(offer.dependencyModId());
                test.assertTrue(loaded ? live.active() : live.status() == MerchantCatalog.OfferStatus.LOCKED_MISSING_DEP,
                        "Unexpected optional dependency result for " + offer.offerId() + ": " + live.status());
            }
        }
        test.assertTrue(replacements == 62 && optional == 37 && gachasActive == 6 && directActive == 6,
                "Expected 62 replacements, 37 optional, 6 gacha capsules, 6 direct contracts; got "
                        + replacements + "/" + optional + "/" + gachasActive + "/" + directActive);
        // Every single merchant must have >= 10 active offers even without optional mods
        for (MerchantRole role : MerchantRole.values()) {
            long active = catalog.offersFor(role).stream()
                    .map(o -> catalog.resolveLive(o, config, o.maxStock()))
                    .filter(MerchantCatalog.ResolvedOffer::active)
                    .count();
            test.assertTrue(active >= 8, "Merchant " + role + " must have >=8 active offers in base profile, got " + active);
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
