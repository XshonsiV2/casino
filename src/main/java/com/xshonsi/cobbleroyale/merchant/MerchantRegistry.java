package com.xshonsi.cobbleroyale.merchant;

import com.google.common.collect.ImmutableSet;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.world.poi.PointOfInterestHelper;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Isolated F4/V4 registry for the 8 Royale Trade Atelier workstations, 8 disjoint PoiTypes,
 * 8 deterministic VillagerProfessions, 8 work SoundEvents, and 22 Royale merchant reward items
 * (6 tiered Pokemon capsules, 6 direct Pokemon contracts, and 10 collectible Pokemon enamel pins).
 * Does not modify CasinoBlocks, MinigameBlocks, or any frozen game/economy classes.
 */
public final class MerchantRegistry {
    public static final List<String> CAPSULE_TIERS = List.of(
            "common", "uncommon", "rare", "ultrarare", "legendary", "bonus");
    public static final List<String> DIRECT_CONTRACT_SPECIES = List.of(
            "eevee", "scyther", "dratini", "rotom", "ditto", "porygon");
    public static final List<String> COLLECTIBLE_PIN_SPECIES = List.of(
            "litwick", "staryu", "bellsprout", "tyrogue", "scyther",
            "eevee", "dratini", "rotom", "ditto", "porygon");

    private static final Map<MerchantRole, RoyaleTradeAtelierBlock> BLOCKS = new EnumMap<>(MerchantRole.class);
    private static final Map<MerchantRole, BlockItem> ITEMS = new EnumMap<>(MerchantRole.class);
    private static final Map<MerchantRole, PoiType> POIS = new EnumMap<>(MerchantRole.class);
    private static final Map<MerchantRole, ResourceKey<PoiType>> POI_KEYS = new EnumMap<>(MerchantRole.class);
    private static final Map<MerchantRole, VillagerProfession> PROFESSIONS = new EnumMap<>(MerchantRole.class);
    private static final Map<MerchantRole, SoundEvent> WORK_SOUNDS = new EnumMap<>(MerchantRole.class);
    private static final Map<String, RoyalePokemonCapsuleItem> CAPSULES = new LinkedHashMap<>();
    private static final Map<String, RoyalePokemonCapsuleItem> DIRECT_CONTRACTS = new LinkedHashMap<>();
    private static final Map<String, RoyalePinItem> COLLECTIBLE_PINS = new LinkedHashMap<>();
    private static boolean initialized;

    private MerchantRegistry() {}

    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;

        for (MerchantRole role : MerchantRole.values()) {
            // 1. Work sound event
            ResourceLocation soundId = role.workSoundId();
            SoundEvent sound = Registry.register(
                    BuiltInRegistries.SOUND_EVENT,
                    soundId,
                    SoundEvent.createVariableRangeEvent(soundId));
            WORK_SOUNDS.put(role, sound);

            // 2. 1x1 Royale Trade Atelier workstation block + BlockItem (0 BlockEntities, moderate warm lamp light=10)
            BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.WOOD)
                    .noOcclusion()
                    .lightLevel(state -> 10)
                    .pushReaction(PushReaction.BLOCK);
            RoyaleTradeAtelierBlock block = Registry.register(
                    BuiltInRegistries.BLOCK,
                    role.atelierBlockId(),
                    new RoyaleTradeAtelierBlock(role, props));
            BLOCKS.put(role, block);

            BlockItem item = Registry.register(
                    BuiltInRegistries.ITEM,
                    role.atelierBlockId(),
                    new BlockItem(block, new Item.Properties()));
            ITEMS.put(role, item);

            // 3. Exclusive PoiType covering all 4 horizontal rotations of this Atelier block ONLY
            ResourceLocation poiId = role.poiId();
            ResourceKey<PoiType> poiKey = ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, poiId);
            PoiType poi = PointOfInterestHelper.register(poiId, 1, 1, block);
            POIS.put(role, poi);
            POI_KEYS.put(role, poiKey);

            // 4. Deterministic VillagerProfession bound strictly to this exclusive PoiType
            ResourceLocation profId = role.professionId();
            VillagerProfession profession = Registry.register(
                    BuiltInRegistries.VILLAGER_PROFESSION,
                    profId,
                    new VillagerProfession(
                            profId.toString(),
                            holder -> holder.is(poiKey),
                            holder -> holder.is(poiKey),
                            ImmutableSet.of(),
                            ImmutableSet.of(),
                            sound));
            PROFESSIONS.put(role, profession);
        }

        // 5. Register 6 tiered Royale Pokemon Gacha Capsules (SIGKILL-durable physical containers)
        registerCapsule("common", Rarity.COMMON, false);
        registerCapsule("uncommon", Rarity.UNCOMMON, false);
        registerCapsule("rare", Rarity.RARE, false);
        registerCapsule("ultrarare", Rarity.EPIC, true);
        registerCapsule("legendary", Rarity.EPIC, true);
        registerCapsule("bonus", Rarity.RARE, false);

        // 6. Register 6 Direct Featured Pokemon Contracts (Prize Dealer classic Game Corner showcase)
        registerContract("eevee", 15, 20, "boosted", Rarity.UNCOMMON);
        registerContract("scyther", 20, 20, "boosted", Rarity.UNCOMMON);
        registerContract("dratini", 20, 22, "boosted", Rarity.RARE);
        registerContract("rotom", 25, 22, "boosted", Rarity.RARE);
        registerContract("ditto", 25, 24, "boosted", Rarity.EPIC);
        registerContract("porygon", 25, 24, "boosted", Rarity.EPIC);
        Registry.register(BuiltInRegistries.ITEM, ResourceLocation.parse(RotatingContracts.ITEM_ID),
                new RoyalePokemonCapsuleItem("direct", "", 1, 0, "default", Rarity.UNCOMMON, true));

        // 7. Register 10 original pixel-art Collectible Royale Pokemon Enamel Pins
        for (String species : COLLECTIBLE_PIN_SPECIES) {
            boolean prestigious = List.of("rotom", "ditto", "porygon").contains(species);
            Rarity rarity = prestigious ? Rarity.EPIC
                    : List.of("eevee", "dratini", "scyther").contains(species) ? Rarity.RARE : Rarity.UNCOMMON;
            RoyalePinItem pin = Registry.register(
                    BuiltInRegistries.ITEM,
                    CobbleRoyale.id("royale_pin_" + species),
                    new RoyalePinItem(rarity, prestigious));
            COLLECTIBLE_PINS.put(species, pin);
        }

        RoyalePinSeries.registerExpandedPins(COLLECTIBLE_PINS);

        // Append the Atelier workstations and merchant items to the existing creative tab.
        ResourceKey<CreativeModeTab> casinoTab = ResourceKey.create(
                Registries.CREATIVE_MODE_TAB, CobbleRoyale.id("casino"));
        ItemGroupEvents.modifyEntriesEvent(casinoTab).register(entries -> {
            for (MerchantRole role : MerchantRole.values()) {
                entries.accept(ITEMS.get(role));
            }
            CAPSULES.values().forEach(entries::accept);
            DIRECT_CONTRACTS.values().forEach(entries::accept);
            COLLECTIBLE_PINS.values().forEach(entries::accept);
        });

        CobbleRoyale.LOGGER.info(
                "Registered {} Royale Trade Atelier blocks/POIs/professions, {} Pokemon capsules, {} direct contracts, and {} collector pins",
                MerchantRole.values().length, CAPSULES.size(), DIRECT_CONTRACTS.size(), COLLECTIBLE_PINS.size());
    }

    private static void registerCapsule(String tier, Rarity rarity, boolean foil) {
        RoyalePokemonCapsuleItem item = Registry.register(
                BuiltInRegistries.ITEM,
                CobbleRoyale.id("royale_capsule_" + tier),
                new RoyalePokemonCapsuleItem(tier, "", 15, 15, "default", rarity, foil));
        CAPSULES.put(tier, item);
    }

    private static void registerContract(String species, int level, int iv, String shinyMode, Rarity rarity) {
        RoyalePokemonCapsuleItem item = Registry.register(
                BuiltInRegistries.ITEM,
                CobbleRoyale.id("royale_contract_" + species),
                new RoyalePokemonCapsuleItem("direct", species, level, iv, shinyMode, rarity, true));
        DIRECT_CONTRACTS.put(species, item);
    }

    public static RoyalePokemonCapsuleItem capsuleItem(String tier) {
        return CAPSULES.get(tier);
    }

    public static RoyalePokemonCapsuleItem contractItem(String species) {
        return DIRECT_CONTRACTS.get(species);
    }

    public static RoyalePinItem pinItem(String species) {
        return COLLECTIBLE_PINS.get(species);
    }

    public static RoyaleTradeAtelierBlock atelierBlock(MerchantRole role) {
        return BLOCKS.get(role);
    }

    public static BlockItem atelierItem(MerchantRole role) {
        return ITEMS.get(role);
    }

    public static PoiType poi(MerchantRole role) {
        return POIS.get(role);
    }

    public static ResourceKey<PoiType> poiKey(MerchantRole role) {
        return POI_KEYS.get(role);
    }

    public static VillagerProfession profession(MerchantRole role) {
        return PROFESSIONS.get(role);
    }

    public static SoundEvent workSound(MerchantRole role) {
        return WORK_SOUNDS.get(role);
    }

    public static Optional<MerchantRole> roleOf(VillagerProfession profession) {
        if (profession == null) {
            return Optional.empty();
        }
        for (Map.Entry<MerchantRole, VillagerProfession> entry : PROFESSIONS.entrySet()) {
            if (entry.getValue() == profession) {
                return Optional.of(entry.getKey());
            }
        }
        return Optional.empty();
    }

    public static Map<MerchantRole, RoyaleTradeAtelierBlock> allBlocks() {
        return Collections.unmodifiableMap(BLOCKS);
    }

    public static Map<MerchantRole, VillagerProfession> allProfessions() {
        return Collections.unmodifiableMap(PROFESSIONS);
    }

    public static Map<MerchantRole, PoiType> allPois() {
        return Collections.unmodifiableMap(POIS);
    }
}
