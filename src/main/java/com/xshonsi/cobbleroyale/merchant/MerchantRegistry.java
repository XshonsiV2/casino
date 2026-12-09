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
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Isolated F4 registry for the 8 Royale Trade Atelier workstations, 8 disjoint PoiTypes,
 * 8 deterministic VillagerProfessions, and 8 work SoundEvents.
 * Does not modify CasinoBlocks, MinigameBlocks, or any frozen game/economy classes.
 */
public final class MerchantRegistry {
    private static final Map<MerchantRole, RoyaleTradeAtelierBlock> BLOCKS = new EnumMap<>(MerchantRole.class);
    private static final Map<MerchantRole, BlockItem> ITEMS = new EnumMap<>(MerchantRole.class);
    private static final Map<MerchantRole, PoiType> POIS = new EnumMap<>(MerchantRole.class);
    private static final Map<MerchantRole, ResourceKey<PoiType>> POI_KEYS = new EnumMap<>(MerchantRole.class);
    private static final Map<MerchantRole, VillagerProfession> PROFESSIONS = new EnumMap<>(MerchantRole.class);
    private static final Map<MerchantRole, SoundEvent> WORK_SOUNDS = new EnumMap<>(MerchantRole.class);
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

        // Append the 8 Atelier workstations to the existing Casinomon Royale creative tab without modifying CasinoBlocks
        ResourceKey<CreativeModeTab> casinoTab = ResourceKey.create(
                Registries.CREATIVE_MODE_TAB, CobbleRoyale.id("casino"));
        ItemGroupEvents.modifyEntriesEvent(casinoTab).register(entries -> {
            for (MerchantRole role : MerchantRole.values()) {
                entries.accept(ITEMS.get(role));
            }
        });

        CobbleRoyale.LOGGER.info("Registered {} Royale Trade Atelier blocks, disjoint POIs, and deterministic villager professions",
                MerchantRole.values().length);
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
