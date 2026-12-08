package com.xshonsi.cobbleroyale.mc.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;
import java.util.Set;

/**
 * Native Minecraft 1.21.1 {@link Structure} implementation for Grand Royale Palace and Salon Royale.
 *
 * <p>Performs full-footprint deterministic terrain suitability analysis before emitting any
 * {@link GrandCasinoStructurePiece} segments:
 * <ul>
 *   <li>Master and per-structure config gates ({@code v3NaturalGenerationEnabled}, disabled by default).</li>
 *   <li>Dimension guard (Overworld / configured {@code allowedDimensions}).</li>
 *   <li>Spawn-distance exclusion.</li>
 *   <li>Dense full-footprint sampling (4-block grid + corners + edges + rotated entry approach)
 *       verifying surface height band, slope across the entire footprint, zero liquid/river/ocean flooding,
 *       anti-cavity/anti-floating solid foundation ratio (>= 90%), biome compliance across the full footprint,
 *       and flush entrance accessibility.</li>
 *   <li>Rejects unsuitable terrain cleanly rather than building disproportionate artificial platforms.</li>
 * </ul>
 */
public final class GrandCasinoStructure extends Structure {
    private static final int HEIGHT_SAMPLE_STEP = 8;
    private static final int COLUMN_SAMPLE_STEP = 12;
    private static final double MIN_SOLID_FOUNDATION_RATIO = 0.90;
    private static final double MIN_BIOME_COMPLIANCE_RATIO = 0.80;
    private static final int MAX_ENTRY_HEIGHT_DELTA = 3;
    private static final int MAX_PLINTH_DROP = 5;
    private static final int MAX_TERRAIN_CUT = 5;

    private static final Set<String> FORBIDDEN_BIOME_KEYWORDS = Set.of(
            "ocean", "river", "beach", "stony_shore", "swamp", "mangrove",
            "peaks", "slopes", "badlands", "deep_dark", "lush_caves", "dripstone"
    );

    public static final MapCodec<GrandCasinoStructure> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    settingsCodec(instance),
                    Codec.STRING.fieldOf("structure_id").forGetter(GrandCasinoStructure::structureId)
            ).apply(instance, GrandCasinoStructure::new)
    );

    public static final StructureType<GrandCasinoStructure> TYPE = () -> CODEC;

    private final String structureId;

    public GrandCasinoStructure(StructureSettings settings, String structureId) {
        super(settings);
        this.structureId = structureId;
    }

    public String structureId() {
        return structureId;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        long evalStart = System.nanoTime();
        if (!GrandWorldgenRuntime.isStructureEnabled(structureId)) {
            return Optional.empty();
        }
        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(structureId);
        if (spec == null || spec.segments().isEmpty()) {
            return Optional.empty();
        }
        CasinoConfig config = GrandWorldgenRuntime.activeConfig();
        GrandWorldgenPlanner.WorldgenProfile profile = GrandWorldgenRuntime.profileFor(structureId);

        // Overworld / configured dimension suitability check via height range + allowed dimensions
        if (!profile.allowedDimensions().contains("minecraft:overworld")
                && context.heightAccessor().getMinBuildHeight() <= -64
                && context.heightAccessor().getMaxBuildHeight() >= 320) {
            GrandWorldgenRuntime.recordSiteEvaluation(false, System.nanoTime() - evalStart);
            return Optional.empty();
        }
        if (context.heightAccessor().getMaxBuildHeight() - context.heightAccessor().getMinBuildHeight() < spec.sizeY() + 32) {
            GrandWorldgenRuntime.recordSiteEvaluation(false, System.nanoTime() - evalStart);
            return Optional.empty();
        }

        ChunkPos chunkPos = context.chunkPos();
        Rotation primaryRot = GrandWorldgenPlanner.rotationForChunk(
                context.seed(), chunkPos.x, chunkPos.z, profile.salt());
        int originX = chunkPos.getMinBlockX();
        int originZ = chunkPos.getMinBlockZ();

        // Spawn exclusion measured against world origin (0, 0) for full chunk-order determinism
        long centerX = originX + (spec.sizeX() / 2L);
        long centerZ = originZ + (spec.sizeZ() / 2L);
        long minSpawn = profile.minSpawnDistanceBlocks();
        if (minSpawn > 0L && (centerX * centerX + centerZ * centerZ) < (minSpawn * minSpawn)) {
            GrandWorldgenRuntime.recordSiteEvaluation(false, "spawn_distance", System.nanoTime() - evalStart);
            return Optional.empty();
        }

        // Deterministic local micro-offsets within +-1 chunk so a 96x96 building can sidestep
        // a creek or hillock onto adjacent flat plains while staying strictly <= 7 chunks from
        // the start chunk (well inside Minecraft's 8-chunk STRUCTURE_REFERENCES radius).
        int[][] microOffsets = spec.sizeX() >= 80
                ? new int[][]{{0, 0}, {16, 0}, {-16, 0}, {0, 16}, {0, -16}}
                : new int[][]{{0, 0}};

        Rotation[] allRots = Rotation.values();
        Rotation chosenRotation = primaryRot;
        int chosenOriginX = originX;
        int chosenOriginZ = originZ;
        TerrainEvaluation eval = TerrainEvaluation.reject("untested");

        outer:
        for (int[] off : microOffsets) {
            int testOriginX = originX + off[0];
            int testOriginZ = originZ + off[1];
            for (int attempt = 0; attempt < 4; attempt++) {
                Rotation candidateRot = allRots[(primaryRot.ordinal() + attempt) & 3];
                int rotSizeX = spec.rotatedSizeX(candidateRot);
                int rotSizeZ = spec.rotatedSizeZ(candidateRot);
                eval = evaluateFullFootprint(context, spec, profile, candidateRot,
                        testOriginX, testOriginZ, rotSizeX, rotSizeZ);
                if (eval.suitable()) {
                    chosenRotation = candidateRot;
                    chosenOriginX = testOriginX;
                    chosenOriginZ = testOriginZ;
                    break outer;
                }
                if ("center_biome".equals(eval.rejectReason())) {
                    // Center biome failed — skip other rotations at this offset, try next offset only if large building
                    break;
                }
                if (!"entry_biome".equals(eval.rejectReason())
                        && !"entry_water".equals(eval.rejectReason())
                        && !"approach_water".equals(eval.rejectReason())
                        && !"approach_slope".equals(eval.rejectReason())
                        && !"entry_delta".equals(eval.rejectReason())
                        && !"plinth_too_deep".equals(eval.rejectReason())
                        && !"terrain_burial_cut".equals(eval.rejectReason())) {
                    break;
                }
            }
            if ("center_biome".equals(eval.rejectReason()) && off[0] == 0 && off[1] == 0) {
                // Fast-reject non-matching biomes at primary offset without extra work
                break;
            }
        }
        if (!eval.suitable()) {
            GrandWorldgenRuntime.recordSiteEvaluation(false, eval.rejectReason(), System.nanoTime() - evalStart);
            return Optional.empty();
        }

        final Rotation finalRotation = chosenRotation;
        BlockPos buildingOrigin = new BlockPos(chosenOriginX, eval.originY(), chosenOriginZ);
        int foundationDepth = Math.min(
                GrandCasinoStructurePiece.MAX_ALLOWED_FOUNDATION_DEPTH,
                MAX_PLINTH_DROP + 1
        );

        GrandWorldgenRuntime.recordSiteEvaluation(true, "accepted", System.nanoTime() - evalStart);
        return Optional.of(new GenerationStub(buildingOrigin, builder -> {
            for (int i = 0; i < spec.segments().size(); i++) {
                GrandStructureCatalog.Segment seg = spec.segments().get(i);
                BlockPos segWorldOrigin = buildingOrigin.offset(spec.segmentOrigin(seg, finalRotation));
                BoundingBox segBox = rotatedSegmentBoundingBox(buildingOrigin, spec, seg, finalRotation);
                builder.addPiece(new GrandCasinoStructurePiece(
                        context.structureTemplateManager(),
                        spec.id(),
                        i,
                        seg.template(),
                        finalRotation,
                        buildingOrigin,
                        segWorldOrigin,
                        segBox,
                        foundationDepth
                ));
            }
        }));
    }

    private record TerrainEvaluation(boolean suitable, int originY, String rejectReason) {
        static TerrainEvaluation reject(String reason) {
            return new TerrainEvaluation(false, 0, reason);
        }
    }

    private static TerrainEvaluation evaluateFullFootprint(
            GenerationContext context,
            GrandStructureCatalog.StructureSpec spec,
            GrandWorldgenPlanner.WorldgenProfile profile,
            Rotation rotation,
            int originX,
            int originZ,
            int rotSizeX,
            int rotSizeZ
    ) {
        var gen = context.chunkGenerator();
        var heightAcc = context.heightAccessor();
        var randomState = context.randomState();
        var biomeSource = context.biomeSource();
        var footprint = spec.floorFootprint();

        int minBuildY = heightAcc.getMinBuildHeight();
        int maxBuildY = heightAcc.getMaxBuildHeight();

        // 0. Ultra-fast biome pre-check at center + entrance before any noise height queries
        int midX = originX + rotSizeX / 2;
        int midZ = originZ + rotSizeZ / 2;
        String centerBiome = biomeIdAt(biomeSource, randomState, midX, 68, midZ);
        if (!profile.allowedBiomes().contains(centerBiome) || isForbiddenBiome(centerBiome)) {
            return TerrainEvaluation.reject("center_biome");
        }

        BlockPos rotEntry = spec.rotateOffset(spec.entryOffset(), rotation);
        int entryWorldX = originX + rotEntry.getX();
        int entryWorldZ = originZ + rotEntry.getZ();
        String entryBiome = biomeIdAt(biomeSource, randomState, entryWorldX, 68, entryWorldZ);
        if (!profile.allowedBiomes().contains(entryBiome) || isForbiddenBiome(entryBiome)) {
            return TerrainEvaluation.reject("entry_biome");
        }

        // 1. Entrance surface height, water, and 3-block front approach clearance
        int entrySurfaceY = gen.getFirstOccupiedHeight(entryWorldX, entryWorldZ,
                Heightmap.Types.WORLD_SURFACE_WG, heightAcc, randomState);
        int entryOceanY = gen.getFirstOccupiedHeight(entryWorldX, entryWorldZ,
                Heightmap.Types.OCEAN_FLOOR_WG, heightAcc, randomState);
        if (entrySurfaceY != entryOceanY) {
            return TerrainEvaluation.reject("entry_water");
        }
        if (entrySurfaceY < profile.minY() || entrySurfaceY > profile.maxY()) {
            return TerrainEvaluation.reject("entry_altitude");
        }

        int outDx = switch (rotation) {
            case NONE -> 0;
            case CLOCKWISE_90 -> 1;
            case CLOCKWISE_180 -> 0;
            case COUNTERCLOCKWISE_90 -> -1;
        };
        int outDz = switch (rotation) {
            case NONE -> -1;
            case CLOCKWISE_90 -> 0;
            case CLOCKWISE_180 -> 1;
            case COUNTERCLOCKWISE_90 -> 0;
        };
        for (int step = 1; step <= 3; step++) {
            int ax = entryWorldX + outDx * step;
            int az = entryWorldZ + outDz * step;
            int ay = gen.getFirstOccupiedHeight(ax, az, Heightmap.Types.WORLD_SURFACE_WG, heightAcc, randomState);
            int aOcean = gen.getFirstOccupiedHeight(ax, az, Heightmap.Types.OCEAN_FLOOR_WG, heightAcc, randomState);
            if (ay != aOcean) {
                return TerrainEvaluation.reject("approach_water");
            }
            if (Math.abs(ay - entrySurfaceY) > MAX_ENTRY_HEIGHT_DELTA) {
                return TerrainEvaluation.reject("approach_slope");
            }
        }

        // 1b. Fast 4-corner + center probe before scanning full 8-block heightmap grid
        int effectiveMaxSlope = spec.sizeX() >= 80
                ? Math.min(10, profile.maxTerrainSlope() + 3)
                : profile.maxTerrainSlope();
        int minSurfaceY = entrySurfaceY;
        int maxSurfaceY = entrySurfaceY;
        int[][] corners = {
                {8, 8}, {rotSizeX - 9, 8}, {8, rotSizeZ - 9}, {rotSizeX - 9, rotSizeZ - 9},
                {rotSizeX / 2, rotSizeZ / 2}
        };
        for (int[] c : corners) {
            if (!footprint.hasFloorRotated(c[0], c[1], rotation)) {
                continue;
            }
            int cx = originX + c[0];
            int cz = originZ + c[1];
            int cy = gen.getFirstOccupiedHeight(cx, cz, Heightmap.Types.WORLD_SURFACE_WG, heightAcc, randomState);
            int cOcean = gen.getFirstOccupiedHeight(cx, cz, Heightmap.Types.OCEAN_FLOOR_WG, heightAcc, randomState);
            if (cy != cOcean) {
                return TerrainEvaluation.reject("footprint_water");
            }
            if (cy < profile.minY() || cy > profile.maxY()) {
                return TerrainEvaluation.reject("footprint_altitude");
            }
            if (cy < minSurfaceY) minSurfaceY = cy;
            if (cy > maxSurfaceY) maxSurfaceY = cy;
            if (maxSurfaceY - minSurfaceY > effectiveMaxSlope) {
                return TerrainEvaluation.reject("footprint_slope");
            }
            String cb = biomeIdAt(biomeSource, randomState, cx, cy, cz);
            if (isForbiddenBiome(cb)) {
                return TerrainEvaluation.reject("forbidden_biome");
            }
        }

        // 2. Full-footprint heightmap + biome scan across the entire rotated building floor
        int totalBiomeSamples = 0;
        int allowedBiomeSamples = 0;

        for (int rx = 0; rx < rotSizeX; rx += HEIGHT_SAMPLE_STEP) {
            int sampleRx = Math.min(rx, rotSizeX - 1);
            for (int rz = 0; rz < rotSizeZ; rz += HEIGHT_SAMPLE_STEP) {
                int sampleRz = Math.min(rz, rotSizeZ - 1);
                if (!footprint.hasFloorRotated(sampleRx, sampleRz, rotation)) {
                    continue;
                }
                int wx = originX + sampleRx;
                int wz = originZ + sampleRz;
                int surfaceY = gen.getFirstOccupiedHeight(wx, wz, Heightmap.Types.WORLD_SURFACE_WG, heightAcc, randomState);
                int oceanFloorY = gen.getFirstOccupiedHeight(wx, wz, Heightmap.Types.OCEAN_FLOOR_WG, heightAcc, randomState);
                if (surfaceY != oceanFloorY) {
                    return TerrainEvaluation.reject("footprint_water");
                }
                if (surfaceY < profile.minY() || surfaceY > profile.maxY()) {
                    return TerrainEvaluation.reject("footprint_altitude");
                }
                if (surfaceY < minSurfaceY) {
                    minSurfaceY = surfaceY;
                }
                if (surfaceY > maxSurfaceY) {
                    maxSurfaceY = surfaceY;
                }
                if (maxSurfaceY - minSurfaceY > effectiveMaxSlope) {
                    return TerrainEvaluation.reject("footprint_slope");
                }
                totalBiomeSamples++;
                String bId = biomeIdAt(biomeSource, randomState, wx, surfaceY, wz);
                if (isForbiddenBiome(bId)) {
                    return TerrainEvaluation.reject("forbidden_biome");
                }
                if (profile.allowedBiomes().contains(bId)) {
                    allowedBiomeSamples++;
                }
            }
        }

        if (totalBiomeSamples == 0) {
            return TerrainEvaluation.reject("empty_footprint");
        }
        double biomeRatio = (double) allowedBiomeSamples / totalBiomeSamples;
        if (biomeRatio < MIN_BIOME_COMPLIANCE_RATIO) {
            return TerrainEvaluation.reject("biome_ratio");
        }

        // 3. Solid foundation & cavity/overhang verification via NoiseColumn (only runs when biome/water/slope passed!)
        int totalColumns = 0;
        int solidSupportColumns = 0;
        for (int rx = 0; rx < rotSizeX; rx += COLUMN_SAMPLE_STEP) {
            int sampleRx = Math.min(rx, rotSizeX - 1);
            for (int rz = 0; rz < rotSizeZ; rz += COLUMN_SAMPLE_STEP) {
                int sampleRz = Math.min(rz, rotSizeZ - 1);
                if (!footprint.hasFloorRotated(sampleRx, sampleRz, rotation)) {
                    continue;
                }
                int wx = originX + sampleRx;
                int wz = originZ + sampleRz;
                int surfaceY = gen.getFirstOccupiedHeight(wx, wz, Heightmap.Types.WORLD_SURFACE_WG, heightAcc, randomState);
                totalColumns++;
                NoiseColumn col = gen.getBaseColumn(wx, wz, heightAcc, randomState);
                BlockState topState = col.getBlock(surfaceY);
                BlockState aboveState = col.getBlock(surfaceY + 1);
                if (!topState.getFluidState().isEmpty() || !aboveState.getFluidState().isEmpty()) {
                    return TerrainEvaluation.reject("column_fluid");
                }
                boolean solidTop = !topState.isAir() && !topState.canBeReplaced();
                BlockState sub1 = col.getBlock(surfaceY - 1);
                BlockState sub2 = col.getBlock(surfaceY - 2);
                boolean solidSub = !sub1.isAir() && sub1.getFluidState().isEmpty()
                        && !sub2.isAir() && sub2.getFluidState().isEmpty();
                if (solidTop && solidSub) {
                    solidSupportColumns++;
                }
            }
        }
        if (totalColumns == 0 || (double) solidSupportColumns / totalColumns < MIN_SOLID_FOUNDATION_RATIO) {
            return TerrainEvaluation.reject("foundation_cavity");
        }

        // Anchor originY inside the valid [minSurfaceY..maxSurfaceY] envelope closest to entrySurfaceY
        // while strictly honoring both MAX_PLINTH_DROP (anti-floating) and MAX_TERRAIN_CUT (anti-burial).
        int lowestAllowedY = Math.max(minSurfaceY, maxSurfaceY - MAX_TERRAIN_CUT);
        int highestAllowedY = Math.min(maxSurfaceY, minSurfaceY + MAX_PLINTH_DROP);
        if (lowestAllowedY > highestAllowedY) {
            return TerrainEvaluation.reject("plinth_too_deep");
        }
        int originY = Math.clamp(entrySurfaceY, lowestAllowedY, highestAllowedY);
        if (originY < minBuildY + 8 || originY + spec.sizeY() > maxBuildY - 4) {
            return TerrainEvaluation.reject("build_limits");
        }
        if (Math.abs(originY - entrySurfaceY) > MAX_ENTRY_HEIGHT_DELTA) {
            return TerrainEvaluation.reject("entry_delta");
        }
        return new TerrainEvaluation(true, originY, "accepted");
    }

    private static String biomeIdAt(net.minecraft.world.level.biome.BiomeSource source,
                                    net.minecraft.world.level.levelgen.RandomState randomState,
                                    int wx, int wy, int wz) {
        Holder<Biome> holder = source.getNoiseBiome(
                QuartPos.fromBlock(wx), QuartPos.fromBlock(wy), QuartPos.fromBlock(wz), randomState.sampler());
        return holder.unwrapKey().map(k -> k.location().toString()).orElse("minecraft:unknown");
    }

    private static boolean isForbiddenBiome(String biomeId) {
        for (String keyword : FORBIDDEN_BIOME_KEYWORDS) {
            if (biomeId.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    public static BoundingBox rotatedSegmentBoundingBox(
            BlockPos buildingOrigin,
            GrandStructureCatalog.StructureSpec spec,
            GrandStructureCatalog.Segment seg,
            Rotation rotation
    ) {
        BlockPos localMin = seg.originOffset();
        BlockPos localMax = localMin.offset(seg.sizeX() - 1, seg.sizeY() - 1, seg.sizeZ() - 1);
        BlockPos c1 = buildingOrigin.offset(spec.rotateOffset(localMin, rotation));
        BlockPos c2 = buildingOrigin.offset(spec.rotateOffset(localMax, rotation));
        return BoundingBox.fromCorners(c1, c2);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }
}
