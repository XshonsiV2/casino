package com.xshonsi.cobbleroyale.mc.world;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandMultiblockCleanupLedger;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.AABB;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Hardened 5-phase recoverable multi-segment building placer for Grand Royale Palace (96x96x28, 9 segments)
 * and Salon Royale (48x56x23, 4 segments).
 *
 * <p>Implements:
 * <ul>
 *   <li><b>Phase A — Preflight:</b> validates structure ID, dimension, build height, world border,
 *       configurable volume limit, loaded chunks, template availability/dimensions/non-overlapping offsets,
 *       concurrency lock, existing blocks/containers/protected blocks, and protected entities.</li>
 *   <li><b>Phase B — Preparation:</b> captures reversible {@link BlockSnapshot} state (BlockState + BlockEntity NBT)
 *       within explicit volume limits and cancels stale multiblock cleanup entries in target bounds.</li>
 *   <li><b>Phase C — Execution:</b> checks EVERY boolean result from {@code StructureTemplate.placeInWorld()}
 *       and catches exceptions; aborts immediately on any segment failure (never reports partial placement as success).</li>
 *   <li><b>Phase D — Confirmation:</b> post-verifies placed multiblock roots, parts, orientations, and furniture anchors
 *       against the structure manifest before declaring success.</li>
 *   <li><b>Phase E — Recovery (Rollback):</b> deterministically restores captured blocks & BlockEntity NBT in reverse
 *       order with {@code UPDATE_SUPPRESS_DROPS} when Phase C or Phase D fails, explicitly documenting rollback outcome.</li>
 * </ul>
 *
 * <p>Natural worldgen remains disabled by default via {@link CasinoConfig#v3NaturalGenerationEnabled()}.
 */
public final class GrandStructurePlacer {
    public static final long DEFAULT_MAX_VOLUME = 300_000L;
    public static final long CONFIRMATION_TTL_TICKS = 600L; // 30 seconds
    private static final int MAX_PENDING_CONFIRMATIONS = 128;

    private static final SecureRandom TOKEN_RNG = new SecureRandom();
    private static final Object LOCK = new Object();
    private static final List<ActiveRegion> ACTIVE_PLACEMENTS = new ArrayList<>();
    private static final Map<String, PendingConfirmation> PENDING_CONFIRMATIONS = new LinkedHashMap<>(32, 0.75F, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, PendingConfirmation> eldest) {
            return size() > MAX_PENDING_CONFIRMATIONS;
        }
    };

    private record ActiveRegion(String dimensionId, BlockPos min, BlockPos max) {
        boolean intersects(String dim, BlockPos otherMin, BlockPos otherMax) {
            if (!dimensionId.equals(dim)) {
                return false;
            }
            return min.getX() <= otherMax.getX() && max.getX() >= otherMin.getX()
                    && min.getY() <= otherMax.getY() && max.getY() >= otherMin.getY()
                    && min.getZ() <= otherMax.getZ() && max.getZ() >= otherMin.getZ();
        }
    }

    public record PendingConfirmation(
            String token,
            UUID actorId,
            String dimensionId,
            String structureId,
            BlockPos origin,
            long expiresAtTick
    ) {}

    public record BlockSnapshot(BlockPos pos, Object stateToken, CompoundTag blockEntityTag) {}

    public record EntitySnapshot(UUID uuid, CompoundTag entityTag, double x, double y, double z) {}

    public record EntityRollbackSummary(int purgedSpawned, int restoredPrior, boolean complete) {
        public static final EntityRollbackSummary EMPTY = new EntityRollbackSummary(0, 0, true);
    }

    public record InspectionReport(
            boolean valid,
            boolean requiresConfirmation,
            String structureId,
            BlockPos origin,
            long affectedVolume,
            int affectedChunks,
            int unloadedChunks,
            int nonAirBlocks,
            int containerBlocks,
            int existingBuildingBlocks,
            int indestructibleBlocks,
            int protectedEntities,
            List<String> blockers,
            List<String> warnings,
            String confirmationToken
    ) {
        public InspectionReport {
            blockers = List.copyOf(blockers);
            warnings = List.copyOf(warnings);
        }

        public String summaryText() {
            StringBuilder sb = new StringBuilder();
            sb.append("Inspect ").append(structureId).append(" @ ").append(origin.toShortString())
                    .append(" [vol=").append(affectedVolume)
                    .append(", chunks=").append(affectedChunks)
                    .append(", nonAir=").append(nonAirBlocks)
                    .append(", containers=").append(containerBlocks)
                    .append(", existingBuild=").append(existingBuildingBlocks)
                    .append(", protectedEntities=").append(protectedEntities).append("]");
            if (!blockers.isEmpty()) {
                sb.append(" BLOCKERS: ").append(String.join("; ", blockers));
            }
            if (!warnings.isEmpty()) {
                sb.append(" WARNINGS: ").append(String.join("; ", warnings));
            }
            if (confirmationToken != null && !confirmationToken.isEmpty()) {
                sb.append(" | Run '/casino admin structure confirm ").append(confirmationToken).append("' to proceed.");
            }
            return sb.toString();
        }
    }

    public record PlacementResult(
            boolean success,
            boolean confirmationRequired,
            boolean rolledBack,
            boolean rollbackComplete,
            String message,
            int segmentsPlaced,
            int segmentsTotal,
            int blocksRestored,
            int anchorsVerified,
            long elapsedMillis,
            InspectionReport inspection
    ) {
        public static PlacementResult blocked(String message, InspectionReport inspection) {
            return new PlacementResult(false, false, false, false, message,
                    0, 0, 0, 0, 0L, inspection);
        }

        public static PlacementResult needsConfirmation(InspectionReport inspection) {
            return new PlacementResult(false, true, false, false, inspection.summaryText(),
                    0, 0, 0, 0, 0L, inspection);
        }
    }

    /**
     * Pure world abstraction enabling both production {@link ServerLevel} placement and
     * deterministic pure-JUnit testing of partial failures, exceptions, verification errors,
     * and full block/NBT rollback without starting Minecraft.
     */
    public interface PlacementWorld {
        String dimensionId();
        long currentTick();
        int minBuildHeight();
        int maxBuildHeight();
        boolean isWithinWorldBorder(BlockPos pos);
        boolean isChunkLoaded(int chunkX, int chunkZ);
        boolean isTemplateAvailable(ResourceLocation templateId);
        Vec3i templateSize(ResourceLocation templateId);

        BlockClassification classifyBlock(BlockPos pos);
        int countProtectedEntities(BlockPos min, BlockPos max);
        BlockSnapshot captureSnapshot(BlockPos pos);
        void cancelStaleCleanups(BlockPos min, BlockPos max);

        /** Places a single segment template and returns the real boolean result of StructureTemplate.placeInWorld(). */
        boolean placeSegment(GrandStructureCatalog.Segment segment, BlockPos segOrigin);

        /** Verifies that an expected anchor root and all its parts are present and properly oriented. */
        boolean verifyAnchor(BlockPos structureOrigin, GrandStructureCatalog.AnchorPlacement anchor);

        /** Restores a previously captured BlockSnapshot (block state + optional BlockEntity NBT). */
        boolean restoreSnapshot(BlockSnapshot snapshot);

        /** Captures non-player entities inside bounds before Phase C mutation (Phase B). */
        default List<EntitySnapshot> captureEntities(BlockPos min, BlockPos max) {
            return List.of();
        }

        /**
         * Reconciles entities in bounds after a failed placement (Phase E): discards any non-player
         * entities newly spawned during the aborted placement and restores captured prior entities
         * that were removed or displaced.
         */
        default EntityRollbackSummary rollbackEntities(BlockPos min, BlockPos max, List<EntitySnapshot> priorEntities) {
            return EntityRollbackSummary.EMPTY;
        }
    }

    public enum BlockClassification {
        AIR_OR_REPLACEABLE,
        NATURAL_TERRAIN,
        EXISTING_BUILD,
        CONTAINER,
        INDESTRUCTIBLE
    }

    private GrandStructurePlacer() {}

    public static boolean isNaturalGenerationEnabled(CasinoConfig config) {
        return config != null && config.v3NaturalGenerationEnabled();
    }

    /**
     * Non-destructive inspection (Phase A) for Minecraft {@link ServerLevel}.
     */
    public static InspectionReport inspect(ServerLevel level, BlockPos origin, String structureId,
                                           UUID actorId, long maxVolume) {
        return inspect(new ServerLevelPlacementWorld(level), origin, structureId, actorId, maxVolume, false);
    }

    /**
     * Safe placement entry point for Minecraft {@link ServerLevel}.
     * Refuses destructive overwrites without an explicit confirmed token.
     */
    public static PlacementResult place(ServerLevel level, BlockPos origin, String structureId) {
        return place(new ServerLevelPlacementWorld(level), origin, structureId, null, DEFAULT_MAX_VOLUME, false);
    }

    public static PlacementResult place(ServerLevel level, BlockPos origin, String structureId,
                                        UUID actorId, long maxVolume, boolean confirmed) {
        return place(new ServerLevelPlacementWorld(level), origin, structureId, actorId, maxVolume, confirmed);
    }

    /**
     * Executes a previously issued confirmation token if it matches actor, dimension, and TTL.
     */
    public static PlacementResult confirmAndPlace(ServerLevel level, UUID actorId, String token, long maxVolume) {
        return confirmAndPlace(new ServerLevelPlacementWorld(level), actorId, token, maxVolume);
    }

    public static PlacementResult confirmAndPlace(PlacementWorld world, UUID actorId, String token, long maxVolume) {
        Objects.requireNonNull(world, "world");
        if (token == null || token.isBlank()) {
            return PlacementResult.blocked("Missing confirmation token.", null);
        }
        String normalized = token.trim().toLowerCase(Locale.ROOT);
        PendingConfirmation pending;
        synchronized (LOCK) {
            pruneExpiredConfirmations(world.currentTick());
            pending = PENDING_CONFIRMATIONS.get(normalized);
            if (pending == null) {
                return PlacementResult.blocked("Confirmation token is invalid or expired. Run inspect/place again.", null);
            }
            if (!Objects.equals(pending.actorId(), actorId)
                    || !pending.dimensionId().equals(world.dimensionId())) {
                return PlacementResult.blocked("Confirmation token does not match current actor or dimension.", null);
            }
            PENDING_CONFIRMATIONS.remove(normalized);
        }
        CobbleRoyale.LOGGER.info("Confirmed Grand V3.1 structure placement '{}' at {} in {} (actor={}, token={})",
                pending.structureId(), pending.origin().toShortString(), world.dimensionId(), actorId, normalized);
        return place(world, pending.origin(), pending.structureId(), actorId, maxVolume, true);
    }

    /**
     * Phase A — Preflight & Non-Destructive World Inspection.
     */
    public static InspectionReport inspect(PlacementWorld world, BlockPos origin, String structureId,
                                           UUID actorId, long maxVolume, boolean issueToken) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(origin, "origin");
        List<String> blockers = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(structureId);
        if (spec == null) {
            blockers.add("Unknown Grand V3 structure: " + structureId);
            return new InspectionReport(false, false, String.valueOf(structureId), origin,
                    0L, 0, 0, 0, 0, 0, 0, 0, blockers, warnings, "");
        }
        if (spec.segments().isEmpty()) {
            blockers.add("Structure manifest has zero segments");
        }
        long volume = spec.boundingVolume();
        long limit = maxVolume > 0 ? maxVolume : DEFAULT_MAX_VOLUME;
        if (volume <= 0 || volume > limit) {
            blockers.add("Structure volume " + volume + " exceeds configured safety limit " + limit);
        }
        if (origin.getY() < world.minBuildHeight() || origin.getY() + spec.sizeY() > world.maxBuildHeight()) {
            blockers.add("Structure '" + spec.id() + "' (height " + spec.sizeY()
                    + ") exceeds build height [" + world.minBuildHeight() + ", " + world.maxBuildHeight()
                    + "] at Y=" + origin.getY());
        }

        BlockPos maxCorner = origin.offset(spec.sizeX() - 1, spec.sizeY() - 1, spec.sizeZ() - 1);
        if (!world.isWithinWorldBorder(origin) || !world.isWithinWorldBorder(maxCorner)) {
            blockers.add("Structure footprint extends outside the world border");
        }

        // Validate segment non-overlap, bounds, template presence, and exact dimensions
        List<int[]> boxes = new ArrayList<>(spec.segments().size());
        Set<ResourceLocation> seenTemplates = new HashSet<>();
        for (GrandStructureCatalog.Segment seg : spec.segments()) {
            if (!seenTemplates.add(seg.template())) {
                blockers.add("Duplicate segment template reference: " + seg.template());
            }
            if (!world.isTemplateAvailable(seg.template())) {
                blockers.add("Missing structure template: " + seg.template());
            } else {
                Vec3i actualSize = world.templateSize(seg.template());
                if (actualSize != null && (actualSize.getX() != seg.sizeX()
                        || actualSize.getY() != seg.sizeY() || actualSize.getZ() != seg.sizeZ())) {
                    blockers.add("Segment size mismatch for " + seg.template() + ": expected "
                            + seg.sizeX() + "x" + seg.sizeY() + "x" + seg.sizeZ() + ", got " + actualSize);
                }
            }
            BlockPos sOff = seg.originOffset();
            int[] box = new int[]{
                    sOff.getX(), sOff.getY(), sOff.getZ(),
                    sOff.getX() + seg.sizeX() - 1, sOff.getY() + seg.sizeY() - 1, sOff.getZ() + seg.sizeZ() - 1
            };
            if (box[0] < 0 || box[1] < 0 || box[2] < 0
                    || box[3] >= spec.sizeX() || box[4] >= spec.sizeY() || box[5] >= spec.sizeZ()) {
                blockers.add("Segment " + seg.template() + " falls outside declared building bounds");
            }
            for (int[] prev : boxes) {
                boolean overlap = box[0] <= prev[3] && box[3] >= prev[0]
                        && box[1] <= prev[4] && box[4] >= prev[1]
                        && box[2] <= prev[5] && box[5] >= prev[2];
                if (overlap) {
                    blockers.add("Overlapping segment bounding boxes detected involving " + seg.template());
                    break;
                }
            }
            boxes.add(box);
        }

        // Check chunk loadedness across footprint (NEVER force-load chunks!)
        int minChunkX = origin.getX() >> 4;
        int maxChunkX = maxCorner.getX() >> 4;
        int minChunkZ = origin.getZ() >> 4;
        int maxChunkZ = maxCorner.getZ() >> 4;
        int totalChunks = 0;
        int unloadedChunks = 0;
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                totalChunks++;
                if (!world.isChunkLoaded(cx, cz)) {
                    unloadedChunks++;
                }
            }
        }
        if (unloadedChunks > 0) {
            blockers.add(unloadedChunks + " of " + totalChunks + " target chunks are unloaded");
        }

        synchronized (LOCK) {
            for (ActiveRegion active : ACTIVE_PLACEMENTS) {
                if (active.intersects(world.dimensionId(), origin, maxCorner)) {
                    blockers.add("Another placement operation is already active in an overlapping region");
                    break;
                }
            }
        }

        int nonAir = 0;
        int containers = 0;
        int existingBuilds = 0;
        int indestructible = 0;
        int protectedEntities = 0;

        if (unloadedChunks == 0 && blockers.isEmpty()) {
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int dx = 0; dx < spec.sizeX(); dx++) {
                for (int dy = 0; dy < spec.sizeY(); dy++) {
                    for (int dz = 0; dz < spec.sizeZ(); dz++) {
                        cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                        BlockClassification cls = world.classifyBlock(cursor);
                        if (cls != BlockClassification.AIR_OR_REPLACEABLE) {
                            nonAir++;
                        }
                        switch (cls) {
                            case CONTAINER -> containers++;
                            case EXISTING_BUILD -> existingBuilds++;
                            case INDESTRUCTIBLE -> indestructible++;
                            default -> { }
                        }
                    }
                }
            }
            protectedEntities = world.countProtectedEntities(origin, maxCorner);
        }

        if (indestructible > 0) {
            blockers.add("Footprint intersects " + indestructible + " indestructible/protected world block(s)");
        }
        if (containers > 0) {
            warnings.add("Footprint contains " + containers + " container/BlockEntity block(s) that would be overwritten");
        }
        if (existingBuilds > 0) {
            warnings.add("Footprint contains " + existingBuilds + " existing player/structure block(s)");
        }
        if (protectedEntities > 0) {
            warnings.add("Footprint contains " + protectedEntities + " protected entity/entities (players, villagers, named mobs, frames)");
        }

        boolean valid = blockers.isEmpty();
        boolean requiresConfirmation = valid && (containers > 0 || existingBuilds > 0 || protectedEntities > 0);
        String token = "";
        if (requiresConfirmation && issueToken) {
            token = registerConfirmation(actorId, world.dimensionId(), spec.id(), origin, world.currentTick());
        }

        return new InspectionReport(
                valid, requiresConfirmation, spec.id(), origin.immutable(),
                volume, totalChunks, unloadedChunks,
                nonAir, containers, existingBuilds, indestructible, protectedEntities,
                blockers, warnings, token
        );
    }

    /**
     * Full 5-phase recoverable placement pipeline (Phase A -> B -> C -> D -> E on failure).
     */
    public static PlacementResult place(PlacementWorld world, BlockPos origin, String structureId,
                                        UUID actorId, long maxVolume, boolean confirmed) {
        long startNanos = System.nanoTime();

        // PHASE A — Preflight & Existing-Build Protection
        InspectionReport report = inspect(world, origin, structureId, actorId, maxVolume, !confirmed);
        if (!report.valid()) {
            CobbleRoyale.LOGGER.warn("Structure placement preflight rejected '{}' at {} ({}): {}",
                    structureId, origin.toShortString(), world.dimensionId(), String.join("; ", report.blockers()));
            return PlacementResult.blocked(report.summaryText(), report);
        }
        if (report.requiresConfirmation() && !confirmed) {
            CobbleRoyale.LOGGER.info("Structure placement '{}' at {} requires confirmation (token={})",
                    structureId, origin.toShortString(), report.confirmationToken());
            return PlacementResult.needsConfirmation(report);
        }

        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(structureId);
        BlockPos maxCorner = origin.offset(spec.sizeX() - 1, spec.sizeY() - 1, spec.sizeZ() - 1);
        ActiveRegion region = new ActiveRegion(world.dimensionId(), origin.immutable(), maxCorner.immutable());

        synchronized (LOCK) {
            for (ActiveRegion active : ACTIVE_PLACEMENTS) {
                if (active.intersects(world.dimensionId(), origin, maxCorner)) {
                    return PlacementResult.blocked("Concurrent overlapping placement already in progress.", report);
                }
            }
            ACTIVE_PLACEMENTS.add(region);
        }

        List<BlockSnapshot> snapshots = new ArrayList<>();
        List<EntitySnapshot> priorEntities = List.of();
        int segmentsPlaced = 0;
        int totalSegments = spec.segments().size();
        try {
            // PHASE B — Preparation: snapshot every affected block + BlockEntity NBT + non-player entities before any mutation
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int dx = 0; dx < spec.sizeX(); dx++) {
                for (int dy = 0; dy < spec.sizeY(); dy++) {
                    for (int dz = 0; dz < spec.sizeZ(); dz++) {
                        cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                        snapshots.add(world.captureSnapshot(cursor.immutable()));
                    }
                }
            }
            priorEntities = world.captureEntities(origin, maxCorner);
            world.cancelStaleCleanups(origin, maxCorner);

            // PHASE C — Execution: check EVERY placeInWorld() return value and handle exceptions
            for (GrandStructureCatalog.Segment seg : spec.segments()) {
                BlockPos segOrigin = origin.offset(seg.originOffset());
                boolean placedOk;
                try {
                    placedOk = world.placeSegment(seg, segOrigin);
                } catch (RuntimeException error) {
                    CobbleRoyale.LOGGER.error("Exception while placing segment {} of '{}' at {}",
                            seg.template(), spec.id(), segOrigin.toShortString(), error);
                    return rollbackAndFail(world, snapshots, priorEntities, spec, origin, maxCorner,
                            segmentsPlaced, totalSegments,
                            "Exception placing segment " + seg.template() + ": " + error.getMessage(),
                            startNanos, report);
                }
                if (!placedOk) {
                    CobbleRoyale.LOGGER.error("Segment {} of '{}' returned false from placeInWorld() at {}",
                            seg.template(), spec.id(), segOrigin.toShortString());
                    return rollbackAndFail(world, snapshots, priorEntities, spec, origin, maxCorner,
                            segmentsPlaced, totalSegments,
                            "Segment " + seg.template() + " failed placeInWorld() — placement aborted and rolled back.",
                            startNanos, report);
                }
                segmentsPlaced++;
            }

            // PHASE D — Confirmation: verify every manifest anchor root, facing, and part
            int verifiedAnchors = 0;
            for (GrandStructureCatalog.AnchorPlacement anchor : spec.placements()) {
                if (!world.verifyAnchor(origin, anchor)) {
                    CobbleRoyale.LOGGER.error("Post-verification failed for anchor '{}' ({}) of '{}' at {}",
                            anchor.label(), anchor.assemblyKey(), spec.id(), origin.offset(anchor.rootOffset()).toShortString());
                    return rollbackAndFail(world, snapshots, priorEntities, spec, origin, maxCorner,
                            segmentsPlaced, totalSegments,
                            "Post-verification failed for anchor '" + anchor.label() + "' (" + anchor.assemblyKey()
                                    + ") — rolled back.",
                            startNanos, report);
                }
                verifiedAnchors++;
            }

            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
            CobbleRoyale.LOGGER.info("Placed Grand V3.1 structure '{}' ({}x{}x{}, {} segments, {} anchors verified) at {} in {} ({} ms)",
                    spec.id(), spec.sizeX(), spec.sizeZ(), spec.sizeY(), segmentsPlaced, verifiedAnchors,
                    origin.toShortString(), world.dimensionId(), elapsedMs);
            return new PlacementResult(
                    true, false, false, false,
                    "Placed " + spec.id() + " (" + spec.sizeX() + "x" + spec.sizeZ() + "x" + spec.sizeY()
                            + ", " + segmentsPlaced + "/" + totalSegments + " segments, "
                            + verifiedAnchors + " anchors verified) at " + origin.toShortString()
                            + " in " + elapsedMs + " ms",
                    segmentsPlaced, totalSegments, 0, verifiedAnchors, elapsedMs, report
            );
        } finally {
            synchronized (LOCK) {
                ACTIVE_PLACEMENTS.remove(region);
            }
        }
    }

    /**
     * PHASE E — Recovery / Rollback: restores every captured block, BlockEntity NBT, and non-player entity
     * in reverse order, and purges non-player entities newly spawned during the failed placement.
     */
    private static PlacementResult rollbackAndFail(
            PlacementWorld world,
            List<BlockSnapshot> snapshots,
            List<EntitySnapshot> priorEntities,
            GrandStructureCatalog.StructureSpec spec,
            BlockPos origin,
            BlockPos maxCorner,
            int segmentsPlaced,
            int totalSegments,
            String reason,
            long startNanos,
            InspectionReport report
    ) {
        int restored = 0;
        boolean complete = true;
        for (int i = snapshots.size() - 1; i >= 0; i--) {
            try {
                if (world.restoreSnapshot(snapshots.get(i))) {
                    restored++;
                } else {
                    complete = false;
                }
            } catch (RuntimeException error) {
                complete = false;
                CobbleRoyale.LOGGER.error("Rollback error restoring block at {}",
                        snapshots.get(i).pos().toShortString(), error);
            }
        }
        EntityRollbackSummary entitySummary = EntityRollbackSummary.EMPTY;
        try {
            entitySummary = world.rollbackEntities(origin, maxCorner, priorEntities);
            if (!entitySummary.complete()) {
                complete = false;
            }
        } catch (RuntimeException error) {
            complete = false;
            CobbleRoyale.LOGGER.error("Rollback error reconciling entities for '{}' at {}",
                    spec.id(), origin.toShortString(), error);
        }
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
        String statusMsg = reason + " Rollback " + (complete ? "complete" : "PARTIAL")
                + " (" + restored + "/" + snapshots.size() + " blocks restored, "
                + entitySummary.restoredPrior() + " prior entities restored, "
                + entitySummary.purgedSpawned() + " spawned entities purged in " + elapsedMs + " ms).";
        CobbleRoyale.LOGGER.warn("Structure '{}' placement failed at {}: {}",
                spec.id(), origin.toShortString(), statusMsg);
        return new PlacementResult(
                false, false, true, complete, statusMsg,
                segmentsPlaced, totalSegments, restored, 0, elapsedMs, report
        );
    }

    private static String registerConfirmation(UUID actorId, String dimensionId, String structureId,
                                               BlockPos origin, long currentTick) {
        byte[] bytes = new byte[4];
        TOKEN_RNG.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(8);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        String token = sb.toString();
        PendingConfirmation entry = new PendingConfirmation(
                token, actorId, dimensionId, structureId, origin.immutable(), currentTick + CONFIRMATION_TTL_TICKS
        );
        synchronized (LOCK) {
            pruneExpiredConfirmations(currentTick);
            PENDING_CONFIRMATIONS.put(token, entry);
        }
        return token;
    }

    private static void pruneExpiredConfirmations(long currentTick) {
        PENDING_CONFIRMATIONS.values().removeIf(c -> currentTick > c.expiresAtTick());
    }

    /** Clears active regions & confirmations (for isolated unit test cleanup). */
    public static void clearTransientStateForTests() {
        synchronized (LOCK) {
            ACTIVE_PLACEMENTS.clear();
            PENDING_CONFIRMATIONS.clear();
        }
    }

    /**
     * Production Minecraft 1.21.1 {@link ServerLevel} adapter for {@link PlacementWorld}.
     */
    private static final class ServerLevelPlacementWorld implements PlacementWorld {
        private static final Set<Block> NATURAL_BLOCKS = Set.of(
                Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.ROOTED_DIRT,
                Blocks.STONE, Blocks.DEEPSLATE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.TUFF,
                Blocks.SAND, Blocks.RED_SAND, Blocks.SANDSTONE, Blocks.GRAVEL, Blocks.CLAY, Blocks.MUD,
                Blocks.SNOW_BLOCK, Blocks.SNOW, Blocks.ICE, Blocks.PACKED_ICE, Blocks.WATER, Blocks.LAVA,
                Blocks.OAK_LOG, Blocks.OAK_LEAVES, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES,
                Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES,
                Blocks.ACACIA_LOG, Blocks.ACACIA_LEAVES, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES,
                Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, Blocks.SHORT_GRASS, Blocks.TALL_GRASS,
                Blocks.FERN, Blocks.DANDELION, Blocks.POPPY, Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.COPPER_ORE
        );
        private static final Set<Block> INDESTRUCTIBLE_BLOCKS = Set.of(
                Blocks.BEDROCK, Blocks.BARRIER, Blocks.COMMAND_BLOCK, Blocks.CHAIN_COMMAND_BLOCK,
                Blocks.REPEATING_COMMAND_BLOCK, Blocks.END_PORTAL, Blocks.END_PORTAL_FRAME,
                Blocks.END_GATEWAY, Blocks.NETHER_PORTAL, Blocks.JIGSAW, Blocks.STRUCTURE_BLOCK
        );

        private final ServerLevel level;
        private final StructureTemplateManager manager;
        private final StructurePlaceSettings settings;
        private final RandomSource random;
        private final Map<ResourceLocation, StructureTemplate> templateCache = new LinkedHashMap<>();

        private ServerLevelPlacementWorld(ServerLevel level) {
            this.level = level;
            this.manager = level.getStructureManager();
            this.settings = new StructurePlaceSettings()
                    .setRotation(Rotation.NONE)
                    .setMirror(Mirror.NONE)
                    .setIgnoreEntities(false);
            this.random = level.getRandom();
        }

        private Optional<StructureTemplate> resolveTemplate(ResourceLocation id) {
            StructureTemplate cached = templateCache.get(id);
            if (cached != null) {
                return Optional.of(cached);
            }
            Optional<StructureTemplate> loaded = manager.get(id);
            loaded.ifPresent(t -> templateCache.put(id, t));
            return loaded;
        }

        @Override
        public String dimensionId() {
            return level.dimension().location().toString();
        }

        @Override
        public long currentTick() {
            return level.getGameTime();
        }

        @Override
        public int minBuildHeight() {
            return level.getMinBuildHeight();
        }

        @Override
        public int maxBuildHeight() {
            return level.getMaxBuildHeight();
        }

        @Override
        public boolean isWithinWorldBorder(BlockPos pos) {
            return level.getWorldBorder().isWithinBounds(pos);
        }

        @Override
        public boolean isChunkLoaded(int chunkX, int chunkZ) {
            return level.getChunkSource().hasChunk(chunkX, chunkZ);
        }

        @Override
        public boolean isTemplateAvailable(ResourceLocation templateId) {
            return resolveTemplate(templateId).isPresent();
        }

        @Override
        public Vec3i templateSize(ResourceLocation templateId) {
            return resolveTemplate(templateId).map(StructureTemplate::getSize).orElse(null);
        }

        @Override
        public BlockClassification classifyBlock(BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.canBeReplaced()) {
                return BlockClassification.AIR_OR_REPLACEABLE;
            }
            Block block = state.getBlock();
            if (INDESTRUCTIBLE_BLOCKS.contains(block)) {
                return BlockClassification.INDESTRUCTIBLE;
            }
            BlockEntity be = level.getBlockEntity(pos);
            if (be != null) {
                if (be instanceof Container) {
                    return BlockClassification.CONTAINER;
                }
                return BlockClassification.EXISTING_BUILD;
            }
            if (NATURAL_BLOCKS.contains(block)) {
                return BlockClassification.NATURAL_TERRAIN;
            }
            return BlockClassification.EXISTING_BUILD;
        }

        @Override
        public int countProtectedEntities(BlockPos min, BlockPos max) {
            AABB box = new AABB(min.getX(), min.getY(), min.getZ(),
                    max.getX() + 1.0, max.getY() + 1.0, max.getZ() + 1.0);
            List<Entity> entities = level.getEntities((Entity) null, box, e ->
                    e instanceof Player || e instanceof AbstractVillager || e instanceof ArmorStand
                            || e instanceof HangingEntity || e.hasCustomName());
            return entities.size();
        }

        @Override
        public BlockSnapshot captureSnapshot(BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            BlockEntity be = level.getBlockEntity(pos);
            CompoundTag nbt = be == null ? null : be.saveWithFullMetadata(level.registryAccess());
            return new BlockSnapshot(pos, state, nbt);
        }

        @Override
        public void cancelStaleCleanups(BlockPos min, BlockPos max) {
            GrandMultiblockCleanupLedger.cancelInBounds(level, min, max);
        }

        @Override
        public boolean placeSegment(GrandStructureCatalog.Segment segment, BlockPos segOrigin) {
            Optional<StructureTemplate> template = resolveTemplate(segment.template());
            if (template.isEmpty()) {
                return false;
            }
            return template.get().placeInWorld(level, segOrigin, segOrigin, settings, random, Block.UPDATE_CLIENTS);
        }

        @Override
        public boolean verifyAnchor(BlockPos structureOrigin, GrandStructureCatalog.AnchorPlacement anchor) {
            GrandAssemblySpec spec;
            try {
                spec = GrandAssemblyCatalog.byKey(anchor.assemblyKey());
            } catch (IllegalArgumentException ignored) {
                return false;
            }
            ResourceLocation blockRes = CobbleRoyale.id(spec.blockId());
            if (!BuiltInRegistries.BLOCK.containsKey(blockRes)) {
                return false;
            }
            Block expectedBlock = BuiltInRegistries.BLOCK.get(blockRes);
            if (!(expectedBlock instanceof AbstractGrandMultiblock grand)) {
                return false;
            }
            BlockPos rootPos = structureOrigin.offset(anchor.rootOffset());
            BlockState rootState = level.getBlockState(rootPos);
            if (!rootState.is(grand) || !grand.isRoot(rootState)
                    || rootState.getValue(AbstractGrandMultiblock.FACING) != anchor.facing()) {
                return false;
            }
            for (Map.Entry<String, BlockPos> entry : anchor.partOffsets().entrySet()) {
                GrandPart expectedPart = grand.spec().partByName(entry.getKey());
                if (expectedPart == null) {
                    return false;
                }
                BlockPos partPos = structureOrigin.offset(entry.getValue());
                BlockState partState = level.getBlockState(partPos);
                if (!partState.is(grand)
                        || partState.getValue(AbstractGrandMultiblock.FACING) != anchor.facing()
                        || !partState.getValue(grand.partProperty()).equals(expectedPart)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public boolean restoreSnapshot(BlockSnapshot snapshot) {
            if (!level.isLoaded(snapshot.pos())) {
                return false;
            }
            BlockState previous = (BlockState) snapshot.stateToken();
            final boolean[] ok = {false};
            AbstractGrandMultiblock.runWhileClearing(() -> {
                // Prevent newly placed containers from dropping phantom items when reverted
                Clearable.tryClear(level.getBlockEntity(snapshot.pos()));
                ok[0] = level.setBlock(snapshot.pos(), previous, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
                if (snapshot.blockEntityTag() != null) {
                    BlockEntity be = level.getBlockEntity(snapshot.pos());
                    if (be != null) {
                        be.loadWithComponents(snapshot.blockEntityTag(), level.registryAccess());
                        be.setChanged();
                    }
                }
            });
            return ok[0];
        }

        @Override
        public List<EntitySnapshot> captureEntities(BlockPos min, BlockPos max) {
            AABB box = new AABB(min.getX(), min.getY(), min.getZ(),
                    max.getX() + 1.0, max.getY() + 1.0, max.getZ() + 1.0);
            List<Entity> existing = level.getEntities((Entity) null, box, e -> !(e instanceof Player));
            if (existing.isEmpty()) {
                return List.of();
            }
            List<EntitySnapshot> out = new ArrayList<>(existing.size());
            for (Entity entity : existing) {
                CompoundTag tag = new CompoundTag();
                if (entity.saveAsPassenger(tag)) {
                    out.add(new EntitySnapshot(entity.getUUID(), tag, entity.getX(), entity.getY(), entity.getZ()));
                }
            }
            return List.copyOf(out);
        }

        @Override
        public EntityRollbackSummary rollbackEntities(BlockPos min, BlockPos max, List<EntitySnapshot> priorEntities) {
            AABB box = new AABB(min.getX(), min.getY(), min.getZ(),
                    max.getX() + 1.0, max.getY() + 1.0, max.getZ() + 1.0);
            Set<UUID> priorIds = new HashSet<>(priorEntities.size());
            for (EntitySnapshot snap : priorEntities) {
                priorIds.add(snap.uuid());
            }
            int purged = 0;
            for (Entity current : level.getEntities((Entity) null, box, e -> !(e instanceof Player))) {
                if (!priorIds.contains(current.getUUID())) {
                    current.discard();
                    purged++;
                }
            }
            int restored = 0;
            boolean complete = true;
            for (EntitySnapshot snap : priorEntities) {
                Entity live = level.getEntity(snap.uuid());
                if (live != null && live.isAlive()) {
                    if (live.distanceToSqr(snap.x(), snap.y(), snap.z()) > 0.01) {
                        live.setPos(snap.x(), snap.y(), snap.z());
                    }
                    restored++;
                } else {
                    Entity recreated = EntityType.loadEntityRecursive(snap.entityTag().copy(), level, e -> e);
                    if (recreated != null && level.addFreshEntity(recreated)) {
                        restored++;
                    } else {
                        complete = false;
                    }
                }
            }
            return new EntityRollbackSummary(purged, restored, complete);
        }
    }
}
