package com.xshonsi.cobbleroyale.mc.world;

import com.xshonsi.cobbleroyale.config.CasinoConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Atomic multi-segment building placer for Grand Royale Palace (96x96x28, 9 segments)
 * and Salon Royale (48x56x23, 4 segments).
 * Pre-validates build height bounds and ALL segment templates before modifying the world
 * so no half-built or orphaned structures can occur.
 * Natural worldgen remains disabled by default via {@link CasinoConfig#v3NaturalGenerationEnabled()}.
 */
public final class GrandStructurePlacer {
    public record PlacementResult(boolean success, String message, int segmentsPlaced) {}

    private GrandStructurePlacer() {}

    public static boolean isNaturalGenerationEnabled(CasinoConfig config) {
        return config != null && config.v3NaturalGenerationEnabled();
    }

    public static PlacementResult place(ServerLevel level, BlockPos origin, String structureId) {
        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(structureId);
        if (spec == null) {
            return new PlacementResult(false, "Unknown Grand V3 structure: " + structureId, 0);
        }
        if (origin.getY() < level.getMinBuildHeight()
                || origin.getY() + spec.sizeY() > level.getMaxBuildHeight()) {
            return new PlacementResult(false,
                    "Structure '" + structureId + "' (" + spec.sizeY() + " high) exceeds world build height at Y=" + origin.getY(),
                    0);
        }

        // Phase 1: pre-load and verify ALL segment templates before placing a single block
        StructureTemplateManager manager = level.getStructureManager();
        List<LoadedSegment> loaded = new ArrayList<>(spec.segments().size());
        for (GrandStructureCatalog.Segment seg : spec.segments()) {
            Optional<StructureTemplate> template = manager.get(seg.template());
            if (template.isEmpty()) {
                return new PlacementResult(false,
                        "Missing structure template '" + seg.template() + "' — placement aborted cleanly.", 0);
            }
            loaded.add(new LoadedSegment(seg, template.get()));
        }

        // Phase 2: place every segment at origin + exact manifest offset, preserving all multiblocks & furniture
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(Rotation.NONE)
                .setMirror(Mirror.NONE)
                .setIgnoreEntities(false);
        RandomSource random = level.getRandom();
        int placed = 0;
        for (LoadedSegment item : loaded) {
            BlockPos segOrigin = origin.offset(item.segment().originOffset());
            item.template().placeInWorld(level, segOrigin, segOrigin, settings, random, Block.UPDATE_CLIENTS);
            placed++;
        }
        return new PlacementResult(true,
                "Placed " + spec.id() + " (" + spec.sizeX() + "x" + spec.sizeZ() + "x" + spec.sizeY()
                        + ", " + placed + " segments) at " + origin.toShortString(),
                placed);
    }

    private record LoadedSegment(GrandStructureCatalog.Segment segment, StructureTemplate template) {}
}
