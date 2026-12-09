package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandClassicGameBlock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandFurnitureBlock;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Unified registry of all 31 Codex Grand V3 assemblies:
 * - 5 monumental Grand Classic blocks (connected to CobbleDollars {@link CasinoBlockEntity})
 * - 12 Grand V3 minigame blocks (connected to {@link MinigameBlockEntity})
 * - 14 monumental Grand Furniture blocks (0 BlockEntities, 0 tickers)
 */
public final class MinigameBlocks {
    private static final Map<GameKind, GrandClassicGameBlock> CLASSIC_GRAND_BLOCKS = new EnumMap<>(GameKind.class);
    private static final Map<MinigameId, GrandMinigameBlock> MINIGAME_BLOCKS = new EnumMap<>(MinigameId.class);
    private static final Map<String, GrandFurnitureBlock> FURNITURE_BLOCKS = new LinkedHashMap<>();
    public static final BlockEntityType<MinigameBlockEntity> MINIGAME_TABLE_ENTITY;

    static {
        // 1. Register 5 Grand Classic games (slots_grand, blackjack_grand, poker_grand, *_roulette_grand_v3)
        for (GameKind kind : GameKind.values()) {
            GrandAssemblySpec spec = GrandAssemblyCatalog.forClassic(kind);
            SoundType sound = kind == GameKind.SLOTS ? SoundType.METAL : SoundType.WOOD;
            GrandClassicGameBlock block = GrandClassicGameBlock.create(kind, spec,
                    BlockBehaviour.Properties.of()
                            .strength(2.5F).sound(sound).noOcclusion().pushReaction(PushReaction.BLOCK));
            GrandClassicGameBlock registered = Registry.register(
                    BuiltInRegistries.BLOCK, CobbleRoyale.id(spec.blockId()), block);
            Registry.register(BuiltInRegistries.ITEM, CobbleRoyale.id(spec.blockId()),
                    new BlockItem(registered, new Item.Properties()));
            CLASSIC_GRAND_BLOCKS.put(kind, registered);
        }

        // 2. Register 12 Grand V3 minigames
        List<Block> minigameEntityBlocks = new ArrayList<>();
        for (MinigameId id : MinigameId.values()) {
            GrandAssemblySpec spec = GrandAssemblyCatalog.forMinigame(id);
            SoundType sound = switch (id) {
                case COIN_FLIP, CHUCK_A_LUCK, LIMBO, CRASH -> SoundType.METAL;
                case MINES -> SoundType.STONE;
                default -> SoundType.WOOD;
            };
            GrandMinigameBlock block = GrandMinigameBlock.create(id, spec,
                    BlockBehaviour.Properties.of()
                            .strength(2.5F).sound(sound).noOcclusion().pushReaction(PushReaction.BLOCK));
            GrandMinigameBlock registered = Registry.register(
                    BuiltInRegistries.BLOCK, CobbleRoyale.id(spec.blockId()), block);
            Registry.register(BuiltInRegistries.ITEM, CobbleRoyale.id(spec.blockId()),
                    new BlockItem(registered, new Item.Properties()));
            MINIGAME_BLOCKS.put(id, registered);
            minigameEntityBlocks.add(registered);
        }

        // 3. Register all 44 Grand static furniture assemblies (14 original + 30 interior expansion, ZERO BlockEntities!)
        for (String key : GrandAssemblyCatalog.FURNITURE_KEYS) {
            GrandAssemblySpec spec = GrandAssemblyCatalog.byKey(key);
            SoundType sound = switch (key) {
                case "royale_automaton_grand", "royale_chandelier", "royale_floor_lamp",
                     "royale_grand_chandelier", "royale_wall_sconce", "royale_elemental_lamp",
                     "royale_velvet_stanchion", "royale_crown_monument" -> SoundType.METAL;
                case "royale_column", "royale_sculpture_flame", "royale_sculpture_tide",
                     "royale_sculpture_astral", "royale_sculpture_nature", "royale_accent_fountain" -> SoundType.STONE;
                case "royale_carpet", "royale_ottoman_bench", "royale_vip_booth",
                     "royale_vip_standard", "royale_wall_banner" -> SoundType.WOOL;
                case "royale_vitrine", "royale_trophy_vitrine" -> SoundType.GLASS;
                default -> SoundType.WOOD;
            };
            GrandFurnitureBlock block = GrandFurnitureBlock.create(spec,
                    BlockBehaviour.Properties.of()
                            .strength(1.8F).sound(sound).noOcclusion().pushReaction(PushReaction.BLOCK));
            GrandFurnitureBlock registered = Registry.register(
                    BuiltInRegistries.BLOCK, CobbleRoyale.id(spec.blockId()), block);
            Registry.register(BuiltInRegistries.ITEM, CobbleRoyale.id(spec.blockId()),
                    new BlockItem(registered, new Item.Properties()));
            FURNITURE_BLOCKS.put(key, registered);
        }

        MINIGAME_TABLE_ENTITY = Registry.register(
                BuiltInRegistries.BLOCK_ENTITY_TYPE,
                CobbleRoyale.id("minigame_table"),
                FabricBlockEntityTypeBuilder.create(
                        MinigameBlockEntity::new,
                        minigameEntityBlocks.toArray(Block[]::new)
                ).build()
        );
    }

    private MinigameBlocks() {}

    public static void initialize() {}

    public static GrandClassicGameBlock classicGrandBlock(GameKind kind) {
        return CLASSIC_GRAND_BLOCKS.get(kind);
    }

    public static Map<GameKind, GrandClassicGameBlock> allClassicGrandBlocks() {
        return Collections.unmodifiableMap(CLASSIC_GRAND_BLOCKS);
    }

    public static GrandMinigameBlock rootBlock(MinigameId id) {
        return MINIGAME_BLOCKS.get(id);
    }

    public static Map<MinigameId, GrandMinigameBlock> allRootBlocks() {
        return Collections.unmodifiableMap(MINIGAME_BLOCKS);
    }

    public static GrandFurnitureBlock furnitureBlock(String key) {
        return FURNITURE_BLOCKS.get(key);
    }

    public static Map<String, GrandFurnitureBlock> allFurnitureBlocks() {
        return Collections.unmodifiableMap(FURNITURE_BLOCKS);
    }
}
