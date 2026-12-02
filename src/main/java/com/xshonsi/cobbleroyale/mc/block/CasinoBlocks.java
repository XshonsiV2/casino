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

import java.util.EnumMap;
import java.util.Map;

public final class CasinoBlocks {
    private static final Map<GameKind, CasinoBlock> BLOCKS = new EnumMap<>(GameKind.class);
    public static final BlockEntityType<CasinoBlockEntity> TABLE_ENTITY;
    public static final EntityType<CasinoSeat> SEAT_ENTITY;

    static {
        for (GameKind kind : GameKind.values()) {
            CasinoBlock block = new CasinoBlock(kind, BlockBehaviour.Properties.of()
                    .strength(2.0F).sound(SoundType.WOOD).noOcclusion());
            BLOCKS.put(kind, Registry.register(BuiltInRegistries.BLOCK, CobbleRoyale.id(kind.id()), block));
            Registry.register(BuiltInRegistries.ITEM, CobbleRoyale.id(kind.id()),
                    new BlockItem(block, new Item.Properties()));
        }
        TABLE_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, CobbleRoyale.id("table"),
                FabricBlockEntityTypeBuilder.create(CasinoBlockEntity::new,
                        BLOCKS.values().toArray(Block[]::new)).build());
        SEAT_ENTITY = Registry.register(BuiltInRegistries.ENTITY_TYPE, CobbleRoyale.id("seat"),
                EntityType.Builder.<CasinoSeat>of(CasinoSeat::new, MobCategory.MISC)
                        .sized(0.01F, 0.01F).noSave().noSummon().clientTrackingRange(4)
                        .build(CobbleRoyale.id("seat").toString()));
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, CobbleRoyale.id("casino"),
                FabricItemGroup.builder()
                        .title(Component.translatable("itemGroup.cobbleroyale.casino"))
                        .icon(() -> BLOCKS.get(GameKind.EUROPEAN_ROULETTE).asItem().getDefaultInstance())
                        .displayItems((parameters, output) -> BLOCKS.values().forEach(output::accept))
                        .build());
    }

    private CasinoBlocks() {}

    public static void initialize() {}

    public static CasinoBlock block(GameKind kind) {
        return BLOCKS.get(kind);
    }
}
