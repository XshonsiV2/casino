package com.xshonsi.cobbleroyale.mc.world;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * Registers Casinomon Royale's native Minecraft 1.21.1 world generation registries:
 * {@link GrandCasinoStructure}, {@link GrandCasinoStructurePiece}, and {@link GrandCasinoStructurePlacement}.
 */
public final class GrandWorldgen {
    public static final ResourceLocation STRUCTURE_TYPE_ID = CobbleRoyale.id("grand_casino");
    public static final ResourceLocation STRUCTURE_PIECE_ID = CobbleRoyale.id("grand_casino_segment");
    public static final ResourceLocation STRUCTURE_PLACEMENT_ID = CobbleRoyale.id("grand_casino_spread");
    public static final ResourceLocation PALACE_STRUCTURE_ID = CobbleRoyale.id("grand_royale_palace");
    public static final ResourceLocation SALON_STRUCTURE_ID = CobbleRoyale.id("salon_royale");

    private static boolean initialized;

    private GrandWorldgen() {}

    public static void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, STRUCTURE_TYPE_ID, GrandCasinoStructure.TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, STRUCTURE_PIECE_ID, GrandCasinoStructurePiece.TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, STRUCTURE_PLACEMENT_ID, GrandCasinoStructurePlacement.TYPE);
    }
}
