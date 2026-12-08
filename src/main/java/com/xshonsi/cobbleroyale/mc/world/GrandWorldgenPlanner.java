package com.xshonsi.cobbleroyale.mc.world;

import com.xshonsi.cobbleroyale.config.CasinoConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;

import java.util.Objects;
import java.util.Set;

/**
 * Deterministic 1.21.1-compatible worldgen planning, inter-casino separation, and site-suitability
 * evaluator for Grand Royale Palace and Salon Royale.
 *
 * <p>Natural worldgen remains <b>DISABLED BY DEFAULT</b> ({@code v3NaturalGenerationEnabled = false}).
 * When enabled, {@link GrandCasinoStructurePlacement}, {@link GrandCasinoStructure}, and
 * {@link GrandCasinoStructurePiece} integrate directly into Minecraft 1.21.1's native structure
 * generation lifecycle. The administrative {@link GrandStructurePlacer} is NEVER used as an
 * improvised chunk generator.
 */
public final class GrandWorldgenPlanner {
    public static final int DEFAULT_SPACING_CHUNKS = CasinoConfig.WorldgenSettings.DEFAULT_PALACE_SPACING;
    public static final int DEFAULT_SEPARATION_CHUNKS = CasinoConfig.WorldgenSettings.DEFAULT_PALACE_SEPARATION;
    public static final int DEFAULT_MIN_SPAWN_DISTANCE_BLOCKS = CasinoConfig.WorldgenSettings.DEFAULT_MIN_SPAWN_DISTANCE_BLOCKS;
    public static final int DEFAULT_MIN_Y = CasinoConfig.WorldgenSettings.DEFAULT_MIN_Y;
    public static final int DEFAULT_MAX_Y = CasinoConfig.WorldgenSettings.DEFAULT_MAX_Y;
    public static final int DEFAULT_MAX_TERRAIN_SLOPE = CasinoConfig.WorldgenSettings.DEFAULT_MAX_TERRAIN_SLOPE;
    public static final int DEFAULT_MIN_INTER_CASINO_CHUNKS = CasinoConfig.WorldgenSettings.DEFAULT_MIN_INTER_CASINO_CHUNKS;
    public static final long PALACE_SALT = 0x524F59414C453331L;
    public static final long SALON_SALT = 0x53414C4F4E563331L;
    public static final int PALACE_INT_SALT = 1380927809;
    public static final int SALON_INT_SALT = 1396788289;

    public static final Set<String> ALLOWED_BIOMES = Set.copyOf(CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_BIOMES);
    public static final Set<String> ALLOWED_DIMENSIONS = Set.copyOf(CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_DIMENSIONS);

    public record WorldgenProfile(
            String structureId,
            int spacingChunks,
            int separationChunks,
            int minSpawnDistanceBlocks,
            int minY,
            int maxY,
            int maxTerrainSlope,
            Set<String> allowedBiomes,
            Set<String> allowedDimensions,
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
            allowedDimensions = allowedDimensions == null || allowedDimensions.isEmpty()
                    ? ALLOWED_DIMENSIONS
                    : Set.copyOf(allowedDimensions);
        }

        /** Backwards-compatible 9-arg constructor defaulting allowedDimensions to Overworld. */
        public WorldgenProfile(
                String structureId, int spacingChunks, int separationChunks, int minSpawnDistanceBlocks,
                int minY, int maxY, int maxTerrainSlope, Set<String> allowedBiomes, long salt
        ) {
            this(structureId, spacingChunks, separationChunks, minSpawnDistanceBlocks,
                    minY, maxY, maxTerrainSlope, allowedBiomes, ALLOWED_DIMENSIONS, salt);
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
                    ALLOWED_DIMENSIONS,
                    PALACE_SALT
            );
        }

        public static WorldgenProfile salonDefaults() {
            return new WorldgenProfile(
                    "salon_royale",
                    CasinoConfig.WorldgenSettings.DEFAULT_SALON_SPACING,
                    CasinoConfig.WorldgenSettings.DEFAULT_SALON_SEPARATION,
                    384,
                    DEFAULT_MIN_Y,
                    DEFAULT_MAX_Y,
                    DEFAULT_MAX_TERRAIN_SLOPE,
                    ALLOWED_BIOMES,
                    ALLOWED_DIMENSIONS,
                    SALON_SALT
            );
        }

        public static WorldgenProfile fromConfig(CasinoConfig config, String structureId) {
            CasinoConfig.WorldgenSettings wg = config == null || config.worldgen() == null
                    ? CasinoConfig.WorldgenSettings.defaults()
                    : config.worldgen();
            if ("grand_royale_palace".equals(structureId)) {
                return new WorldgenProfile(
                        "grand_royale_palace",
                        wg.palaceSpacingChunks(),
                        wg.palaceSeparationChunks(),
                        wg.minSpawnDistanceBlocks(),
                        wg.minY(),
                        wg.maxY(),
                        wg.maxTerrainSlope(),
                        Set.copyOf(wg.allowedBiomes()),
                        Set.copyOf(wg.allowedDimensions()),
                        PALACE_SALT
                );
            }
            if ("salon_royale".equals(structureId)) {
                int salonSpawnDist = wg.minSpawnDistanceBlocks() == 0
                        ? 0 : Math.max(0, (wg.minSpawnDistanceBlocks() * 3) / 4);
                return new WorldgenProfile(
                        "salon_royale",
                        wg.salonSpacingChunks(),
                        wg.salonSeparationChunks(),
                        salonSpawnDist,
                        wg.minY(),
                        wg.maxY(),
                        wg.maxTerrainSlope(),
                        Set.copyOf(wg.allowedBiomes()),
                        Set.copyOf(wg.allowedDimensions()),
                        SALON_SALT
                );
            }
            throw new IllegalArgumentException("Unknown structureId for worldgen profile: " + structureId);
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
     * based on {@code worldSeed} and {@code profile.salt()}, guaranteeing {@code >= separationChunks}
     * between neighboring grid cells across both positive and negative coordinates.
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

    public static int[] candidateChunkForChunk(long worldSeed, int chunkX, int chunkZ, WorldgenProfile profile) {
        int cellX = Math.floorDiv(chunkX, profile.spacingChunks());
        int cellZ = Math.floorDiv(chunkZ, profile.spacingChunks());
        return candidateChunkForGridCell(worldSeed, cellX, cellZ, profile);
    }

    public static boolean isCandidateChunk(long worldSeed, int chunkX, int chunkZ, WorldgenProfile profile) {
        int[] candidate = candidateChunkForChunk(worldSeed, chunkX, chunkZ, profile);
        return candidate[0] == chunkX && candidate[1] == chunkZ;
    }

    /**
     * Deterministically chooses one of the 4 horizontal Minecraft rotations for a candidate chunk.
     * Independent of chunk generation order and world restart state.
     */
    public static Rotation rotationForChunk(long worldSeed, int chunkX, int chunkZ, long salt) {
        long mixed = mix64(worldSeed ^ (chunkX * 0x9E3779B97F4A7C15L) ^ (chunkZ * 0xBF58476D1CE4E5B9L) ^ (salt * 31L));
        return Rotation.values()[Math.floorMod((int) mixed, 4)];
    }

    /**
     * Deterministic O(1) inter-casino collision guard: checks whether a candidate chunk for one
     * casino type (e.g. {@code salon_royale}) falls within {@code minInterCasinoChunks} Chebyshev
     * chunk distance of any candidate chunk of the priority casino type ({@code grand_royale_palace}).
     *
     * <p>Asymmetric priority (Salon yields to Palace) guarantees zero circular dependencies and
     * complete independence from chunk generation order.
     */
    public static boolean conflictsWithPriorityProfile(long worldSeed, int chunkX, int chunkZ,
                                                       WorldgenProfile priorityProfile,
                                                       int minInterCasinoChunks) {
        if (minInterCasinoChunks <= 0) {
            return false;
        }
        int spacing = priorityProfile.spacingChunks();
        int cellRadius = Math.max(1, (minInterCasinoChunks + spacing - 1) / spacing);
        int centerCellX = Math.floorDiv(chunkX, spacing);
        int centerCellZ = Math.floorDiv(chunkZ, spacing);
        for (int dx = -cellRadius; dx <= cellRadius; dx++) {
            for (int dz = -cellRadius; dz <= cellRadius; dz++) {
                int[] other = candidateChunkForGridCell(worldSeed, centerCellX + dx, centerCellZ + dz, priorityProfile);
                int chebyshev = Math.max(Math.abs(chunkX - other[0]), Math.abs(chunkZ - other[1]));
                if (chebyshev < minInterCasinoChunks) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Evaluates whether a candidate chunk & terrain sample satisfies every natural generation constraint,
     * including cross-casino separation when evaluating {@code salon_royale}.
     */
    public static SiteDecision evaluateSite(CasinoConfig config, long worldSeed, int chunkX, int chunkZ,
                                            WorldgenProfile profile, SiteSample sample) {
        if (config == null || !config.v3NaturalGenerationEnabled()) {
            return new SiteDecision(false, "v3NaturalGenerationEnabled is disabled", BlockPos.ZERO);
        }
        CasinoConfig.WorldgenSettings wg = config.worldgen();
        if ("grand_royale_palace".equals(profile.structureId()) && !wg.palaceEnabled()) {
            return new SiteDecision(false, "Palace natural generation is disabled in config", BlockPos.ZERO);
        }
        if ("salon_royale".equals(profile.structureId()) && !wg.salonEnabled()) {
            return new SiteDecision(false, "Salon natural generation is disabled in config", BlockPos.ZERO);
        }
        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(profile.structureId());
        if (spec == null) {
            return new SiteDecision(false, "Unknown structure profile: " + profile.structureId(), BlockPos.ZERO);
        }
        if (!profile.allowedDimensions().contains(sample.dimensionId())) {
            return new SiteDecision(false, "Dimension not permitted: " + sample.dimensionId(), BlockPos.ZERO);
        }
        if (!isCandidateChunk(worldSeed, chunkX, chunkZ, profile)) {
            return new SiteDecision(false, "Chunk is not the deterministic grid candidate", BlockPos.ZERO);
        }
        if ("salon_royale".equals(profile.structureId()) && wg.palaceEnabled()) {
            WorldgenProfile palaceProfile = WorldgenProfile.fromConfig(config, "grand_royale_palace");
            if (conflictsWithPriorityProfile(worldSeed, chunkX, chunkZ, palaceProfile, wg.minInterCasinoChunks())) {
                return new SiteDecision(false, "Too close to Grand Royale Palace candidate cell", BlockPos.ZERO);
            }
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
        return new SiteDecision(true, "Eligible candidate site", origin);
    }

    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
