package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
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
import java.util.List;
import java.util.Map;

/**
 * Registry of all 12 Grand V3 minigame root blocks, secondary part blocks, items, and root-only BlockEntityType.
 */
public final class MinigameBlocks {
    private static final Map<MinigameId, GrandMinigameBlock> ROOT_BLOCKS = new EnumMap<>(MinigameId.class);
    private static final Map<MinigameId, GrandMinigamePartBlock> PART_BLOCKS = new EnumMap<>(MinigameId.class);
    public static final BlockEntityType<MinigameBlockEntity> MINIGAME_TABLE_ENTITY;

    static {
        List<Block> rootEntityBlocks = new ArrayList<>();
        for (MinigameId id : MinigameId.values()) {
            SoundType sound = switch (id) {
                case COIN_FLIP, CHUCK_A_LUCK, LIMBO, CRASH -> SoundType.METAL;
                case MINES -> SoundType.STONE;
                default -> SoundType.WOOD;
            };
            BlockBehaviour.Properties rootProps = BlockBehaviour.Properties.of()
                    .strength(2.5F)
                    .sound(sound)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK);
            GrandMinigameBlock root = Registry.register(
                    BuiltInRegistries.BLOCK,
                    CobbleRoyale.id(id.rootBlockId()),
                    new GrandMinigameBlock(id, rootProps)
            );
            Registry.register(
                    BuiltInRegistries.ITEM,
                    CobbleRoyale.id(id.rootBlockId()),
                    new BlockItem(root, new Item.Properties())
            );
            ROOT_BLOCKS.put(id, root);
            rootEntityBlocks.add(root);

            BlockBehaviour.Properties partProps = BlockBehaviour.Properties.of()
                    .strength(2.5F)
                    .sound(sound)
                    .noOcclusion()
                    .noLootTable()
                    .pushReaction(PushReaction.BLOCK);
            GrandMinigamePartBlock part = Registry.register(
                    BuiltInRegistries.BLOCK,
                    CobbleRoyale.id(id.partBlockId()),
                    GrandMinigamePartBlock.create(id, partProps)
            );
            PART_BLOCKS.put(id, part);
        }

        MINIGAME_TABLE_ENTITY = Registry.register(
                BuiltInRegistries.BLOCK_ENTITY_TYPE,
                CobbleRoyale.id("minigame_table"),
                FabricBlockEntityTypeBuilder.create(
                        MinigameBlockEntity::new,
                        rootEntityBlocks.toArray(Block[]::new)
                ).build()
        );
    }

    private MinigameBlocks() {}

    public static void initialize() {}

    public static GrandMinigameBlock rootBlock(MinigameId id) {
        return ROOT_BLOCKS.get(id);
    }

    public static GrandMinigamePartBlock partBlock(MinigameId id) {
        return PART_BLOCKS.get(id);
    }

    public static Map<MinigameId, GrandMinigameBlock> allRootBlocks() {
        return Collections.unmodifiableMap(ROOT_BLOCKS);
    }
}
