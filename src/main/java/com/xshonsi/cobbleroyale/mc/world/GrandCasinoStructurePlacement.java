package com.xshonsi.cobbleroyale.mc.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.Optional;
import java.util.Set;

/**
 * Config-aware, Minecraft 1.21.1 {@link RandomSpreadStructurePlacement} subclass for Grand casinos.
 *
 * <p>Because this extends {@link RandomSpreadStructurePlacement}, both chunk generation and
 * vanilla {@code /locate structure} work natively while obeying:
 * <ul>
 *   <li>Master enable/disable switch {@code v3NaturalGenerationEnabled} (default {@code false}).</li>
 *   <li>Per-building toggles ({@code palaceEnabled} / {@code salonEnabled}).</li>
 *   <li>Configured {@code spacing} and {@code separation} via {@link GrandWorldgenPlanner} math.</li>
 *   <li>Deterministic inter-casino separation preventing Palace/Salon overlap despite distinct grids.</li>
 *   <li>Exclusion against vanilla surface structures (villages, outposts, mansions, temples, etc.)
 *       and Cobblemon surface structure sets.</li>
 * </ul>
 */
public final class GrandCasinoStructurePlacement extends RandomSpreadStructurePlacement {
    private static final int VILLAGE_AVOID_CHUNKS = 8;
    private static final int OUTPOST_AVOID_CHUNKS = 6;
    private static final int COBBLEMON_TOWER_AVOID_CHUNKS = 5;
    private static final int SURFACE_FEATURE_AVOID_CHUNKS = 4;

    private static final Set<String> SURFACE_AVOID_SETS = Set.of(
            "minecraft:ruined_portals",
            "cobblemon:habitats/habitats",
            "cobblemon:ruins/avoid_villages"
    );

    public static final MapCodec<GrandCasinoStructurePlacement> CODEC = RecordCodecBuilder.mapCodec(instance -> {
        var base = placementCodec(instance);
        return instance.group(
                base.t1(), base.t2(), base.t3(), base.t4(), base.t5(),
                Codec.STRING.fieldOf("structure_id").forGetter(GrandCasinoStructurePlacement::structureId),
                Codec.intRange(16, 512).fieldOf("spacing").forGetter(GrandCasinoStructurePlacement::defaultSpacing),
                Codec.intRange(8, 511).fieldOf("separation").forGetter(GrandCasinoStructurePlacement::defaultSeparation),
                RandomSpreadType.CODEC.optionalFieldOf("spread_type", RandomSpreadType.LINEAR)
                        .forGetter(GrandCasinoStructurePlacement::spreadType)
        ).apply(instance, GrandCasinoStructurePlacement::new);
    });

    public static final StructurePlacementType<GrandCasinoStructurePlacement> TYPE = () -> CODEC;

    private final String structureId;
    private final int defaultSpacing;
    private final int defaultSeparation;

    public GrandCasinoStructurePlacement(
            Vec3i locateOffset,
            FrequencyReductionMethod frequencyReductionMethod,
            float frequency,
            int salt,
            Optional<ExclusionZone> exclusionZone,
            String structureId,
            int spacing,
            int separation,
            RandomSpreadType spreadType
    ) {
        super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone, spacing, separation, spreadType);
        this.structureId = structureId;
        this.defaultSpacing = spacing;
        this.defaultSeparation = separation;
    }

    public String structureId() {
        return structureId;
    }

    private int defaultSpacing() {
        return defaultSpacing;
    }

    private int defaultSeparation() {
        return defaultSeparation;
    }

    private GrandWorldgenPlanner.WorldgenProfile activeProfile() {
        try {
            return GrandWorldgenRuntime.profileFor(structureId);
        } catch (IllegalArgumentException ignored) {
            return "grand_royale_palace".equals(structureId)
                    ? GrandWorldgenPlanner.WorldgenProfile.palaceDefaults()
                    : GrandWorldgenPlanner.WorldgenProfile.salonDefaults();
        }
    }

    @Override
    public int spacing() {
        return activeProfile().spacingChunks();
    }

    @Override
    public int separation() {
        return activeProfile().separationChunks();
    }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int regionChunkX, int regionChunkZ) {
        GrandWorldgenPlanner.WorldgenProfile profile = activeProfile();
        int[] candidate = GrandWorldgenPlanner.candidateChunkForChunk(seed, regionChunkX, regionChunkZ, profile);
        return new ChunkPos(candidate[0], candidate[1]);
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        if (!GrandWorldgenRuntime.isStructureEnabled(structureId)) {
            return false;
        }
        ChunkPos candidate = getPotentialStructureChunk(state.getLevelSeed(), chunkX, chunkZ);
        return candidate.x == chunkX && candidate.z == chunkZ;
    }

    @Override
    public boolean applyInteractionsWithOtherStructures(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        if (!super.applyInteractionsWithOtherStructures(state, chunkX, chunkZ)) {
            return false;
        }
        // Asymmetric cross-casino separation: Salon yields to Palace without recursion
        if ("salon_royale".equals(structureId) && GrandWorldgenRuntime.isStructureEnabled("grand_royale_palace")) {
            GrandWorldgenPlanner.WorldgenProfile palaceProfile =
                    GrandWorldgenRuntime.profileFor("grand_royale_palace");
            if (GrandWorldgenPlanner.conflictsWithPriorityProfile(
                    state.getLevelSeed(), chunkX, chunkZ, palaceProfile, GrandWorldgenRuntime.minInterCasinoChunks())) {
                return false;
            }
        }
        // Avoid vanilla surface structures and Cobblemon structure sets (acyclic — they never reference cobbleroyale)
        for (Holder<StructureSet> setHolder : state.possibleStructureSets()) {
            ResourceLocation setId = setHolder.unwrapKey().map(k -> k.location()).orElse(null);
            if (setId == null || "cobbleroyale".equals(setId.getNamespace())) {
                continue;
            }
            int avoidRadius = avoidanceRadiusFor(setId);
            if (avoidRadius > 0 && state.hasStructureChunkInRange(setHolder, chunkX, chunkZ, avoidRadius)) {
                return false;
            }
        }
        return true;
    }

    private static int avoidanceRadiusFor(ResourceLocation setId) {
        String full = setId.toString();
        if ("minecraft:villages".equals(full)) {
            return VILLAGE_AVOID_CHUNKS;
        }
        if ("minecraft:pillager_outposts".equals(full)) {
            return OUTPOST_AVOID_CHUNKS;
        }
        if ("cobblemon:ruins/gimmi_towers".equals(full)) {
            return COBBLEMON_TOWER_AVOID_CHUNKS;
        }
        if (SURFACE_AVOID_SETS.contains(full)) {
            return SURFACE_FEATURE_AVOID_CHUNKS;
        }
        return 0;
    }

    @Override
    public StructurePlacementType<?> type() {
        return TYPE;
    }
}
