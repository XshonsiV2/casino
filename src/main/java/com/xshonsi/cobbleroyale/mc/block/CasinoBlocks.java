package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class CasinoBlocks {
    private static final Map<GameKind, CasinoBlock> BLOCKS = new EnumMap<>(GameKind.class);
    private static final Map<CasinoDecorBlock.DecorKind, CasinoDecorBlock> DECOR_BLOCKS =
            new EnumMap<>(CasinoDecorBlock.DecorKind.class);
    public static final GrandRouletteBlock EUROPEAN_ROULETTE_GRAND;
    public static final GrandRouletteBlock AMERICAN_ROULETTE_GRAND;
    public static final BlockEntityType<CasinoBlockEntity> TABLE_ENTITY;
    public static final EntityType<CasinoSeat> SEAT_ENTITY;

    static {
        List<Block> entityBlocks = new ArrayList<>();
        for (GameKind kind : GameKind.values()) {
            CasinoBlock block = new CasinoBlock(kind, BlockBehaviour.Properties.of()
                    .strength(2.0F).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK));
            BLOCKS.put(kind, Registry.register(BuiltInRegistries.BLOCK, CobbleRoyale.id(kind.id()), block));
            Registry.register(BuiltInRegistries.ITEM, CobbleRoyale.id(kind.id()),
                    new BlockItem(block, new Item.Properties()));
            entityBlocks.add(block);
        }

        EUROPEAN_ROULETTE_GRAND = registerGrand(GameKind.EUROPEAN_ROULETTE, "european_roulette_grand");
        AMERICAN_ROULETTE_GRAND = registerGrand(GameKind.AMERICAN_ROULETTE, "american_roulette_grand");
        entityBlocks.add(EUROPEAN_ROULETTE_GRAND);
        entityBlocks.add(AMERICAN_ROULETTE_GRAND);
        entityBlocks.addAll(MinigameBlocks.allClassicGrandBlocks().values());

        for (CasinoDecorBlock.DecorKind decorKind : CasinoDecorBlock.DecorKind.values()) {
            BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
                    .strength(1.5F)
                    .sound(decorKind == CasinoDecorBlock.DecorKind.ART_DECO_LAMP
                            || decorKind == CasinoDecorBlock.DecorKind.ROYALE_AUTOMATON
                            ? SoundType.METAL : SoundType.WOOD)
                    .noOcclusion();
            if (decorKind == CasinoDecorBlock.DecorKind.ART_DECO_LAMP) {
                props = props.lightLevel(state -> 14);
            }
            CasinoDecorBlock decor = new CasinoDecorBlock(decorKind, props);
            DECOR_BLOCKS.put(decorKind, Registry.register(BuiltInRegistries.BLOCK,
                    CobbleRoyale.id(decorKind.id()), decor));
            Registry.register(BuiltInRegistries.ITEM, CobbleRoyale.id(decorKind.id()),
                    new BlockItem(decor, new Item.Properties()));
        }

        TABLE_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, CobbleRoyale.id("table"),
                FabricBlockEntityTypeBuilder.create(CasinoBlockEntity::new,
                        entityBlocks.toArray(Block[]::new)).build());
        SEAT_ENTITY = Registry.register(BuiltInRegistries.ENTITY_TYPE, CobbleRoyale.id("seat"),
                EntityType.Builder.<CasinoSeat>of(CasinoSeat::new, MobCategory.MISC)
                        .sized(0.01F, 0.01F).noSave().noSummon().clientTrackingRange(4)
                        .build(CobbleRoyale.id("seat").toString()));
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, CobbleRoyale.id("casino"),
                FabricItemGroup.builder()
                        .title(Component.translatable("itemGroup.cobbleroyale.casino"))
                        .icon(() -> BLOCKS.get(GameKind.EUROPEAN_ROULETTE).asItem().getDefaultInstance())
                        .displayItems((parameters, output) -> {
                            BLOCKS.values().forEach(output::accept);
                            output.accept(EUROPEAN_ROULETTE_GRAND);
                            output.accept(AMERICAN_ROULETTE_GRAND);
                            MinigameBlocks.allClassicGrandBlocks().values().forEach(output::accept);
                            MinigameBlocks.allRootBlocks().values().forEach(output::accept);
                            DECOR_BLOCKS.values().forEach(output::accept);
                            MinigameBlocks.allFurnitureBlocks().values().forEach(output::accept);
                        })
                        .build());
    }

    private static GrandRouletteBlock registerGrand(GameKind kind, String id) {
        GrandRouletteBlock block = new GrandRouletteBlock(kind, BlockBehaviour.Properties.of()
                .strength(2.5F).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK));
        GrandRouletteBlock registered = Registry.register(BuiltInRegistries.BLOCK, CobbleRoyale.id(id), block);
        Registry.register(BuiltInRegistries.ITEM, CobbleRoyale.id(id),
                new BlockItem(registered, new Item.Properties()));
        return registered;
    }

    private CasinoBlocks() {}

    public static void initialize() {
        MinigameBlocks.initialize();
    }

    public static CasinoBlock block(GameKind kind) {
        return BLOCKS.get(kind);
    }

    public static CasinoDecorBlock decor(CasinoDecorBlock.DecorKind kind) {
        return DECOR_BLOCKS.get(kind);
    }

    public static GrandRouletteBlock grandRoulette(boolean american) {
        return american ? AMERICAN_ROULETTE_GRAND : EUROPEAN_ROULETTE_GRAND;
    }
}
