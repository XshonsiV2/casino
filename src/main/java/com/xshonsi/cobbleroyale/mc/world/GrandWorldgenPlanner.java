package com.xshonsi.cobbleroyale.mc.world;

import com.xshonsi.cobbleroyale.config.CasinoConfig;
import net.minecraft.core.BlockPos;

import java.util.Objects;
import java.util.Set;

/**
 * Deterministic 1.21.1-compatible worldgen planning & site-suitability architecture for
 * Grand Royale Palace and Salon Royale.
 *
 * <p><b>Honest Status (V3.1):</b>
 * <ul>
 *   <li>Natural worldgen is <b>DISABLED BY DEFAULT</b> ({@code v3NaturalGenerationEnabled = false}).</li>
 *   <li>This planner defines deterministic spacing/separation, biome filtering, terrain slope/altitude
 *       validation, spawn exclusion, anti-floating foundation verification, and existing-structure protection.</li>
 *   <li>Full chunk-lifecycle Minecraft 1.21.1 structure-set generation requires live in-world runtime validation
 *       and therefore remains explicitly classified as <b>PENDING IN-GAME VALIDATION (NOT RUN)</b>.</li>
 *   <li>The administrative {@link GrandStructurePlacer} is NEVER used as an improvised chunk generator.</li>
 * </ul>
 */
public final class GrandWorldgenPlanner {
    public static final int DEFAULT_SPACING_CHUNKS = 96;
    public static final int DEFAULT_SEPARATION_CHUNKS = 64;
    public static final int DEFAULT_MIN_SPAWN_DISTANCE_BLOCKS = 512;
    public static final int DEFAULT_MIN_Y = 62;
    public static final int DEFAULT_MAX_Y = 120;
    public static final int DEFAULT_MAX_TERRAIN_SLOPE = 3;
    public static final long PALACE_SALT = 0x524F59414C453331L;
    public static final long SALON_SALT = 0x53414C4F4E563331L;

    public static final Set<String> ALLOWED_BIOMES = Set.of(
            "minecraft:plains",
            "minecraft:sunflower_plains",
            "minecraft:meadow",
            "minecraft:savanna",
            "minecraft:cherry_grove"
    );

    public record WorldgenProfile(
            String structureId,
            int spacingChunks,
            int separationChunks,
            int minSpawnDistanceBlocks,
            int minY,
            int maxY,
            int maxTerrainSlope,
            Set<String> allowedBiomes,
            long salt
    ) {
        public WorldgenProfile {
            Objects.requireNonNull(structureId, "structureId");
            if (spacingChunks < 16 || separationChunks < 8 || separationChunks >= spacingChunks) {
                throw new IllegalArgumentException("Invalid worldgen spacing/separation");
            }
            if (minSpawnDistanceBlocks < 0 || maxY <= minY || maxTerrainSlope < 0 || maxTerrainSlope > 12) {
                throw new IllegalArgumentException("Invalid worldgen altitude/slope constraints");
            }
            allowedBiomes = Set.copyOf(Objects.requireNonNull(allowedBiomes, "allowedBiomes"));
        }

        public static WorldgenProfile palaceDefaults() {
            return new WorldgenProfile(
                    "grand_royale_palace",
                    DEFAULT_SPACING_CHUNKS,
                    DEFAULT_SEPARATION_CHUNKS,
                    DEFAULT_MIN_SPAWN_DISTANCE_BLOCKS,
                    DEFAULT_MIN_Y,
                    DEFAULT_MAX_Y,
                    DEFAULT_MAX_TERRAIN_SLOPE,
                    ALLOWED_BIOMES,
                    PALACE_SALT
            );
        }

        public static WorldgenProfile salonDefaults() {
            return new WorldgenProfile(
                    "salon_royale",
                    72,
                    48,
                    384,
                    DEFAULT_MIN_Y,
                    DEFAULT_MAX_Y,
                    DEFAULT_MAX_TERRAIN_SLOPE,
                    ALLOWED_BIOMES,
                    SALON_SALT
            );
        }
    }

    public record SiteSample(
            String dimensionId,
            String biomeId,
            BlockPos spawnPos,
            int minSurfaceY,
            int maxSurfaceY,
            double solidFoundationRatio,
            boolean intersectsExistingStructure
    ) {}

    public record SiteDecision(boolean eligible, String reason, BlockPos origin) {}

    private GrandWorldgenPlanner() {}

    /**
     * Deterministically maps a worldgen grid cell {@code (cellX, cellZ)} to its single candidate chunk
     * based on {@code worldSeed} and {@code profile.salt()}, matching vanilla RandomSpreadStructurePlacement
     * invariants (guaranteed >= separationChunks between neighboring grid cells).
     */
    public static int[] candidateChunkForGridCell(long worldSeed, int cellX, int cellZ, WorldgenProfile profile) {
        Objects.requireNonNull(profile, "profile");
        int spread = profile.spacingChunks() - profile.separationChunks();
        long mixed = mix64(worldSeed ^ (cellX * 341873128712L) ^ (cellZ * 132897987541L) ^ profile.salt());
        int offX = Math.floorMod((int) (mixed & 0x7FFFFFFFL), spread);
        int offZ = Math.floorMod((int) ((mixed >>> 32) & 0x7FFFFFFFL), spread);
        return new int[]{
                cellX * profile.spacingChunks() + offX,
                cellZ * profile.spacingChunks() + offZ
        };
    }

    public static boolean isCandidateChunk(long worldSeed, int chunkX, int chunkZ, WorldgenProfile profile) {
        int cellX = Math.floorDiv(chunkX, profile.spacingChunks());
        int cellZ = Math.floorDiv(chunkZ, profile.spacingChunks());
        int[] candidate = candidateChunkForGridCell(worldSeed, cellX, cellZ, profile);
        return candidate[0] == chunkX && candidate[1] == chunkZ;
    }

    /**
     * Evaluates whether a candidate chunk & terrain sample satisfies every V3.1 natural generation constraint.
     */
    public static SiteDecision evaluateSite(CasinoConfig config, long worldSeed, int chunkX, int chunkZ,
                                            WorldgenProfile profile, SiteSample sample) {
        if (config == null || !config.v3NaturalGenerationEnabled()) {
            return new SiteDecision(false, "v3NaturalGenerationEnabled is disabled", BlockPos.ZERO);
        }
        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(profile.structureId());
        if (spec == null) {
            return new SiteDecision(false, "Unknown structure profile: " + profile.structureId(), BlockPos.ZERO);
        }
        if (!"minecraft:overworld".equals(sample.dimensionId())) {
            return new SiteDecision(false, "Natural generation restricted to minecraft:overworld", BlockPos.ZERO);
        }
        if (!isCandidateChunk(worldSeed, chunkX, chunkZ, profile)) {
            return new SiteDecision(false, "Chunk is not the deterministic grid candidate", BlockPos.ZERO);
        }
        if (!profile.allowedBiomes().contains(sample.biomeId())) {
            return new SiteDecision(false, "Biome not permitted: " + sample.biomeId(), BlockPos.ZERO);
        }
        BlockPos origin = new BlockPos(chunkX << 4, sample.minSurfaceY(), chunkZ << 4);
        long dx = origin.getX() - sample.spawnPos().getX();
        long dz = origin.getZ() - sample.spawnPos().getZ();
        long minDist = profile.minSpawnDistanceBlocks();
        if (dx * dx + dz * dz < minDist * minDist) {
            return new SiteDecision(false, "Too close to world spawn", origin);
        }
        if (sample.minSurfaceY() < profile.minY() || sample.maxSurfaceY() > profile.maxY()) {
            return new SiteDecision(false, "Surface altitude outside permitted band", origin);
        }
        int slope = sample.maxSurfaceY() - sample.minSurfaceY();
        if (slope < 0 || slope > profile.maxTerrainSlope()) {
            return new SiteDecision(false, "Terrain slope " + slope + " exceeds maximum " + profile.maxTerrainSlope(), origin);
        }
        if (sample.solidFoundationRatio() < 0.90) {
            return new SiteDecision(false, "Insufficient solid ground support (anti-floating guard)", origin);
        }
        if (sample.intersectsExistingStructure()) {
            return new SiteDecision(false, "Intersects existing structure or protected location", origin);
        }
        return new SiteDecision(true, "Eligible candidate site (pending in-game 1.21.1 chunkgen validation)", origin);
    }

    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
