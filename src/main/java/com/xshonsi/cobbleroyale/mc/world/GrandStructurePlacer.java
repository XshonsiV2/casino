package com.xshonsi.cobbleroyale.mc.world;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandMultiblockCleanupLedger;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandPart;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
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
 * Hardened transactional multi-segment building placer and remover for Grand Royale Palace
 * (96x28x96, 9 segments) and Salon Royale (48x23x56, 4 segments).
 *
 * <p>Lifecycle:
 * {@code INSPECT -> VALIDATE -> PREPARE -> SNAPSHOT -> PLACE/REMOVE -> VERIFY -> COMMIT / ROLLBACK}.
 *
 * <p>Guarantees:
 * <ul>
 *   <li>Zero world mutation before preflight, confirmation, and full lossless snapshot capture succeed.</li>
 *   <li>Paletted chunk-grouped {@link CompactVolumeSnapshot} with {@code LevelChunkSection.hasOnlyAir()} fast-path
 *       and sparse BlockEntity NBT storage.</li>
 *   <li>Every failure after the first mutation (including {@code verifyAnchor} exceptions, commit/cleanup exceptions,
 *       and segment failures) routes through deterministic reverse-order rollback.</li>
 *   <li>Explicit outcome classification distinguishing {@link PlacementOutcome#FAILED_NO_MUTATION},
 *       {@link PlacementOutcome#ROLLED_BACK_COMPLETE}, {@link PlacementOutcome#ROLLED_BACK_INCOMPLETE},
 *       and {@link PlacementOutcome#AMBIGUOUS_REQUIRES_ADMIN}.</li>
 *   <li>Evidence preservation: incomplete or ambiguous rollbacks preserve {@link PlacementIncident} diagnostics
 *       and bounded snapshots without deleting on-disk crash markers.</li>
 *   <li>Conservative crash policy: an advisory in-flight marker flags interrupted placements across hard JVM
 *       crashes without ever auto-overwriting legitimate post-restart player edits.</li>
 *   <li>Active/funded casino tables with seated occupants or pending settlements hard-block destructive
 *       placement and removal.</li>
 *   <li>Per-source {@link ConfirmationActor} isolation prevents shared confirmation tokens across
 *       non-player command sources (console, RCON, command blocks) even at permission level 2.</li>
 * </ul>
 */
public final class GrandStructurePlacer {
    public static final long DEFAULT_MAX_VOLUME = 300_000L;
    public static final long CONFIRMATION_TTL_TICKS = 600L; // 30 seconds
    private static final int MAX_PENDING_CONFIRMATIONS = 128;
    private static final int MAX_INCIDENTS = 32;
    private static final int MAX_RETAINED_FAILED_SNAPSHOTS = 4;
    private static final int MAX_FAILED_POS_SAMPLES = 16;
    private static final String INFLIGHT_MARKER_FILE = "cobbleroyale_structure_inflight.json";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final SecureRandom TOKEN_RNG = new SecureRandom();
    private static final Object LOCK = new Object();
    private static final List<ActiveRegion> ACTIVE_PLACEMENTS = new ArrayList<>();
    private static final Deque<PlacementIncident> INCIDENTS = new ArrayDeque<>(MAX_INCIDENTS);
    private static final Map<UUID, CompactVolumeSnapshot> RETAINED_SNAPSHOTS = new LinkedHashMap<>(8, 0.75F, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, CompactVolumeSnapshot> eldest) {
            return size() > MAX_RETAINED_FAILED_SNAPSHOTS;
        }
    };
    private static final Map<String, PendingConfirmation> PENDING_CONFIRMATIONS = new LinkedHashMap<>(32, 0.75F, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, PendingConfirmation> eldest) {
            return size() > MAX_PENDING_CONFIRMATIONS;
        }
    };

    public enum OperationKind {
        PLACE,
        REMOVE
    }

    public enum PlacementOutcome {
        SUCCESS,
        CONFIRMATION_REQUIRED,
        FAILED_NO_MUTATION,
        ROLLED_BACK_COMPLETE,
        ROLLED_BACK_INCOMPLETE,
        AMBIGUOUS_REQUIRES_ADMIN
    }

    /**
     * Authorized command-source binding for confirmation tokens.
     * Isolates every player, console, RCON session, entity, and individual command block position.
     */
    public record ConfirmationActor(String scopeKey, UUID playerId) {
        public ConfirmationActor {
            if (scopeKey == null || scopeKey.isBlank()) {
                throw new IllegalArgumentException("scopeKey must not be blank");
            }
        }

        public static ConfirmationActor forPlayer(UUID playerId) {
            if (playerId == null) {
                return new ConfirmationActor("legacy:null_actor", null);
            }
            return new ConfirmationActor("player:" + playerId, playerId);
        }

        public static ConfirmationActor forNonPlayer(String sourceType, String name, String dimensionId,
                                                     BlockPos position, int permissionBucket) {
            String safeType = sourceType == null ? "unknown" : sourceType.trim().toLowerCase(Locale.ROOT);
            String safeName = name == null ? "" : name.trim();
            String safeDim = dimensionId == null ? "" : dimensionId;
            long posKey = position == null ? 0L : position.asLong();
            return new ConfirmationActor(
                    "nonplayer:" + safeType + ":" + safeName + ":" + safeDim + ":" + posKey + ":p" + permissionBucket,
                    null
            );
        }

        public static ConfirmationActor from(CommandSourceStack source) {
            Objects.requireNonNull(source, "source");
            Entity entity = source.getEntity();
            if (entity instanceof ServerPlayer player) {
                return forPlayer(player.getUUID());
            }
            String dim = source.getLevel() == null ? "unknown" : source.getLevel().dimension().location().toString();
            int permBucket = source.hasPermission(4) ? 4 : (source.hasPermission(3) ? 3 : (source.hasPermission(2) ? 2 : 0));
            if (entity != null) {
                return new ConfirmationActor(
                        "entity:" + entity.getUUID() + ":" + source.getTextName() + ":" + dim + ":p" + permBucket,
                        null
                );
            }
            String textName = source.getTextName();
            String kind = "Server".equals(textName) && permBucket == 4
                    ? "console"
                    : ("Rcon".equals(textName) && permBucket == 4 ? "rcon" : "command_source");
            BlockPos pos = BlockPos.containing(source.getPosition());
            return forNonPlayer(kind, textName, dim, pos, permBucket);
        }
    }

    public record ActiveTableSummary(
            int casinoTables,
            int activeSessions,
            int seatedPlayers,
            int pendingEconomicSettlements
    ) {
        public static final ActiveTableSummary EMPTY = new ActiveTableSummary(0, 0, 0, 0);

        public boolean hasBlockingActivity() {
            return activeSessions > 0 || seatedPlayers > 0 || pendingEconomicSettlements > 0;
        }
    }

    public record PlacementTiming(
            long inspectNanos,
            long snapshotNanos,
            long entityCaptureNanos,
            long placeNanos,
            long verifyNanos,
            long rollbackNanos,
            long totalNanos,
            int snapshotPaletteSize,
            int snapshotBlockEntities,
            long snapshotHeapBytes
    ) {
        public static final PlacementTiming ZERO = new PlacementTiming(0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    public record PlacementIncident(
            UUID incidentId,
            OperationKind operation,
            PlacementOutcome outcome,
            String dimensionId,
            String structureId,
            BlockPos origin,
            BlockPos maxCorner,
            String reason,
            int segmentsPlaced,
            int segmentsTotal,
            int blocksExpected,
            int blocksRestored,
            List<BlockPos> failedBlockSamples,
            EntityRollbackSummary entitySummary,
            long recordedAtTick,
            boolean snapshotRetained
    ) {
        public PlacementIncident {
            failedBlockSamples = List.copyOf(failedBlockSamples);
        }
    }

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
            OperationKind operation,
            ConfirmationActor actor,
            String dimensionId,
            String structureId,
            BlockPos origin,
            long expiresAtTick
    ) {
        public UUID actorId() {
            return actor.playerId();
        }
    }

    public record BlockSnapshot(BlockPos pos, Object stateToken, CompoundTag blockEntityTag) {}

    public record EntitySnapshot(UUID uuid, Set<UUID> treeUuids, CompoundTag entityTag,
                                 double x, double y, double z, float yRot, float xRot) {
        public EntitySnapshot(UUID uuid, CompoundTag entityTag, double x, double y, double z) {
            this(uuid, Set.of(uuid), entityTag, x, y, z, 0.0F, 0.0F);
        }
    }

    public record EntityRollbackSummary(int purgedSpawned, int restoredPrior, boolean complete) {
        public static final EntityRollbackSummary EMPTY = new EntityRollbackSummary(0, 0, true);
    }

    public record VolumeScanCounts(
            int nonAirBlocks,
            int containerBlocks,
            int existingBuildingBlocks,
            int indestructibleBlocks,
            ActiveTableSummary activeTables
    ) {}

    public record VolumeRestoreResult(
            int blocksRestored,
            boolean complete,
            List<BlockPos> failedSamples,
            boolean threwUnexpected
    ) {}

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
            ActiveTableSummary activeTables,
            List<String> blockers,
            List<String> warnings,
            String confirmationToken
    ) {
        public InspectionReport {
            activeTables = activeTables == null ? ActiveTableSummary.EMPTY : activeTables;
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
                    .append(", tables=").append(activeTables.casinoTables())
                    .append(", activeSessions=").append(activeTables.activeSessions())
                    .append(", pendingSettlements=").append(activeTables.pendingEconomicSettlements())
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
            PlacementOutcome outcome,
            String message,
            int segmentsPlaced,
            int segmentsTotal,
            int blocksRestored,
            int anchorsVerified,
            long elapsedMillis,
            InspectionReport inspection,
            PlacementTiming timing,
            UUID incidentId
    ) {
        public PlacementResult {
            timing = timing == null ? PlacementTiming.ZERO : timing;
        }

        public static PlacementResult blocked(String message, InspectionReport inspection) {
            return new PlacementResult(false, false, false, false, PlacementOutcome.FAILED_NO_MUTATION,
                    message, 0, 0, 0, 0, 0L, inspection, PlacementTiming.ZERO, null);
        }

        public static PlacementResult failedNoMutation(String message, int totalSegments,
                                                       long elapsedMs, InspectionReport inspection,
                                                       PlacementTiming timing) {
            return new PlacementResult(false, false, false, false, PlacementOutcome.FAILED_NO_MUTATION,
                    message, 0, totalSegments, 0, 0, elapsedMs, inspection, timing, null);
        }

        public static PlacementResult needsConfirmation(InspectionReport inspection) {
            return new PlacementResult(false, true, false, false, PlacementOutcome.CONFIRMATION_REQUIRED,
                    inspection.summaryText(), 0, 0, 0, 0, 0L, inspection, PlacementTiming.ZERO, null);
        }
    }

    /**
     * Pure world abstraction enabling both production {@link ServerLevel} placement and
     * deterministic pure-JUnit fault-injection testing of every phase without starting Minecraft.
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

        /** Inspects active casino tables, seated players, and pending economic settlements in bounds. */
        default ActiveTableSummary inspectActiveTables(BlockPos min, BlockPos max) {
            return ActiveTableSummary.EMPTY;
        }

        /**
         * Bulk volume scan for Phase A preflight.
         * Production {@link ServerLevelPlacementWorld} overrides this with chunk-grouped section scanning.
         */
        default VolumeScanCounts scanVolume(BlockPos origin, GrandStructureCatalog.StructureSpec spec) {
            int nonAir = 0;
            int containers = 0;
            int existingBuilds = 0;
            int indestructible = 0;
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int dy = 0; dy < spec.sizeY(); dy++) {
                for (int dz = 0; dz < spec.sizeZ(); dz++) {
                    for (int dx = 0; dx < spec.sizeX(); dx++) {
                        cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                        BlockClassification cls = classifyBlock(cursor);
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
            BlockPos maxCorner = origin.offset(spec.sizeX() - 1, spec.sizeY() - 1, spec.sizeZ() - 1);
            return new VolumeScanCounts(nonAir, containers, existingBuilds, indestructible,
                    inspectActiveTables(origin, maxCorner));
        }

        /**
         * Bulk snapshot capture into {@link CompactVolumeSnapshot}.
         * Production {@link ServerLevelPlacementWorld} overrides this with chunk-grouped section scanning.
         */
        default CompactVolumeSnapshot captureVolume(BlockPos origin, GrandStructureCatalog.StructureSpec spec) {
            long start = System.nanoTime();
            CompactVolumeSnapshot snapshot = new CompactVolumeSnapshot(
                    origin, spec.sizeX(), spec.sizeY(), spec.sizeZ(), null, false);
            for (int dy = 0; dy < spec.sizeY(); dy++) {
                for (int dz = 0; dz < spec.sizeZ(); dz++) {
                    for (int dx = 0; dx < spec.sizeX(); dx++) {
                        BlockPos pos = new BlockPos(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                        BlockSnapshot single = captureSnapshot(pos);
                        if (single == null || single.stateToken() == null) {
                            throw new IllegalStateException("Null snapshot state captured at " + pos.toShortString());
                        }
                        snapshot.set(dx, dy, dz, single.stateToken(), single.blockEntityTag());
                    }
                }
            }
            snapshot.setCaptureNanos(System.nanoTime() - start);
            return snapshot;
        }

        /**
         * Bulk reverse-order restoration from {@link CompactVolumeSnapshot}.
         * Production {@link ServerLevelPlacementWorld} overrides this with chunk-grouped unchanged-skipping restore.
         */
        default VolumeRestoreResult restoreVolume(CompactVolumeSnapshot snapshot) {
            int restored = 0;
            boolean complete = true;
            boolean threw = false;
            List<BlockPos> failed = new ArrayList<>();
            for (int idx = snapshot.volume() - 1; idx >= 0; idx--) {
                BlockPos pos = snapshot.worldPos(idx);
                try {
                    BlockSnapshot single = new BlockSnapshot(pos, snapshot.stateAt(idx), snapshot.blockEntityTagAt(idx));
                    if (restoreSnapshot(single)) {
                        restored++;
                    } else {
                        complete = false;
                        if (failed.size() < MAX_FAILED_POS_SAMPLES) {
                            failed.add(pos);
                        }
                    }
                } catch (RuntimeException error) {
                    complete = false;
                    threw = true;
                    if (failed.size() < MAX_FAILED_POS_SAMPLES) {
                        failed.add(pos);
                    }
                    CobbleRoyale.LOGGER.error("Rollback error restoring block at {}", pos.toShortString(), error);
                }
            }
            return new VolumeRestoreResult(restored, complete, failed, threw);
        }

        /** Clears a structure segment footprint during administrative removal. */
        default boolean clearSegmentFootprint(GrandStructureCatalog.StructureSpec spec,
                                              GrandStructureCatalog.Segment segment,
                                              BlockPos structureOrigin,
                                              BlockPos segOrigin) {
            return true;
        }

        /** Captures non-player root entities inside bounds before Phase C mutation (Phase B). */
        default List<EntitySnapshot> captureEntities(BlockPos min, BlockPos max) {
            return List.of();
        }

        /**
         * Reconciles entities in bounds after a failed mutation (Phase E): discards any non-player
         * entities newly spawned during the aborted mutation and restores captured prior entities
         * that were removed or displaced. Never deletes players.
         */
        default EntityRollbackSummary rollbackEntities(BlockPos min, BlockPos max, List<EntitySnapshot> priorEntities) {
            return EntityRollbackSummary.EMPTY;
        }

        /** Optional advisory crash-boundary marker hook (no-op for pure unit-test worlds). */
        default void writeInFlightMarker(OperationKind operation, String structureId, BlockPos origin, BlockPos maxCorner) {}

        /** Optional advisory crash-boundary cleanup hook; called only on SUCCESS or ROLLED_BACK_COMPLETE. */
        default void clearInFlightMarker() {}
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

    /** Creates the production {@link ServerLevel} adapter (also usable for wrapped fault-injection tests). */
    public static PlacementWorld serverLevelWorld(ServerLevel level) {
        return new ServerLevelPlacementWorld(Objects.requireNonNull(level, "level"));
    }

    public static List<PlacementIncident> recentIncidents() {
        synchronized (LOCK) {
            return List.copyOf(INCIDENTS);
        }
    }

    public static Optional<CompactVolumeSnapshot> retainedSnapshot(UUID incidentId) {
        synchronized (LOCK) {
            return Optional.ofNullable(RETAINED_SNAPSHOTS.get(incidentId));
        }
    }

    /**
     * Checks at server startup for an advisory in-flight marker left behind by a hard JVM crash
     * mid-placement. Applies a conservative policy: logs an error and records an administrative
     * incident without auto-overwriting any chunks that players may have edited since restart.
     */
    public static Optional<PlacementIncident> inspectStartupInFlightMarker(MinecraftServer server) {
        if (server == null) {
            return Optional.empty();
        }
        Path markerPath = inFlightMarkerPath(server);
        if (!Files.exists(markerPath)) {
            return Optional.empty();
        }
        try {
            JsonObject doc = JsonParser.parseString(Files.readString(markerPath)).getAsJsonObject();
            String opName = doc.has("operation") ? doc.get("operation").getAsString() : "PLACE";
            OperationKind op = "REMOVE".equalsIgnoreCase(opName) ? OperationKind.REMOVE : OperationKind.PLACE;
            String dim = doc.has("dimension") ? doc.get("dimension").getAsString() : "unknown";
            String structId = doc.has("structureId") ? doc.get("structureId").getAsString() : "unknown";
            BlockPos origin = new BlockPos(
                    doc.get("minX").getAsInt(), doc.get("minY").getAsInt(), doc.get("minZ").getAsInt());
            BlockPos maxCorner = new BlockPos(
                    doc.get("maxX").getAsInt(), doc.get("maxY").getAsInt(), doc.get("maxZ").getAsInt());
            PlacementIncident incident = recordIncident(
                    op, PlacementOutcome.AMBIGUOUS_REQUIRES_ADMIN, dim, structId, origin, maxCorner,
                    "Previous server process terminated mid-structure operation; inspect region manually before retrying (no automatic overwrite performed).",
                    0, 0, 0, 0, List.of(), EntityRollbackSummary.EMPTY, 0L, null
            );
            CobbleRoyale.LOGGER.error(
                    "Detected interrupted Grand structure {} marker for '{}' at {}..{} in {} (incident {}). "
                            + "Conservative policy active: world blocks were NOT automatically overwritten; inspect manually and delete {} once resolved.",
                    op, structId, origin.toShortString(), maxCorner.toShortString(), dim,
                    incident.incidentId(), markerPath.getFileName());
            return Optional.of(incident);
        } catch (IOException | RuntimeException error) {
            CobbleRoyale.LOGGER.error("Failed to read interrupted structure marker at {}", markerPath.getFileName(), error);
            return Optional.empty();
        }
    }

    private static Path inFlightMarkerPath(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(INFLIGHT_MARKER_FILE);
    }

    /** Non-destructive inspection (Phase A) for Minecraft {@link ServerLevel}. */
    public static InspectionReport inspect(ServerLevel level, BlockPos origin, String structureId,
                                           UUID actorId, long maxVolume) {
        return inspect(level, origin, structureId, ConfirmationActor.forPlayer(actorId), maxVolume, false, OperationKind.PLACE);
    }

    public static InspectionReport inspect(ServerLevel level, BlockPos origin, String structureId,
                                           ConfirmationActor actor, long maxVolume) {
        return inspect(level, origin, structureId, actor, maxVolume, false, OperationKind.PLACE);
    }

    public static InspectionReport inspect(ServerLevel level, BlockPos origin, String structureId,
                                           ConfirmationActor actor, long maxVolume, boolean issueToken,
                                           OperationKind operation) {
        return inspect(new ServerLevelPlacementWorld(level), origin, structureId, actor, maxVolume, issueToken, operation);
    }

    /** Safe placement entry point for Minecraft {@link ServerLevel}. */
    public static PlacementResult place(ServerLevel level, BlockPos origin, String structureId) {
        return place(new ServerLevelPlacementWorld(level), origin, structureId,
                ConfirmationActor.forPlayer(null), DEFAULT_MAX_VOLUME, false);
    }

    public static PlacementResult place(ServerLevel level, BlockPos origin, String structureId,
                                        UUID actorId, long maxVolume, boolean confirmed) {
        return place(new ServerLevelPlacementWorld(level), origin, structureId,
                ConfirmationActor.forPlayer(actorId), maxVolume, confirmed);
    }

    public static PlacementResult place(ServerLevel level, BlockPos origin, String structureId,
                                        ConfirmationActor actor, long maxVolume, boolean confirmed) {
        return place(new ServerLevelPlacementWorld(level), origin, structureId, actor, maxVolume, confirmed);
    }

    /** Safe transactional removal entry point for Minecraft {@link ServerLevel}. */
    public static PlacementResult remove(ServerLevel level, BlockPos origin, String structureId,
                                         ConfirmationActor actor, long maxVolume, boolean confirmed) {
        return remove(new ServerLevelPlacementWorld(level), origin, structureId, actor, maxVolume, confirmed);
    }

    /** Executes a previously issued confirmation token if it matches actor, dimension, and TTL. */
    public static PlacementResult confirmAndPlace(ServerLevel level, UUID actorId, String token, long maxVolume) {
        return confirmAndExecute(new ServerLevelPlacementWorld(level), ConfirmationActor.forPlayer(actorId), token, maxVolume);
    }

    public static PlacementResult confirmAndPlace(PlacementWorld world, UUID actorId, String token, long maxVolume) {
        return confirmAndExecute(world, ConfirmationActor.forPlayer(actorId), token, maxVolume);
    }

    public static PlacementResult confirmAndExecute(ServerLevel level, ConfirmationActor actor,
                                                    String token, long maxVolume) {
        return confirmAndExecute(new ServerLevelPlacementWorld(level), actor, token, maxVolume);
    }

    public static PlacementResult confirmAndExecute(PlacementWorld world, ConfirmationActor actor,
                                                    String token, long maxVolume) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(actor, "actor");
        if (token == null || token.isBlank()) {
            return PlacementResult.blocked("Missing confirmation token.", null);
        }
        String normalized = token.trim().toLowerCase(Locale.ROOT);
        PendingConfirmation pending;
        synchronized (LOCK) {
            pruneExpiredConfirmations(world.currentTick());
            pending = PENDING_CONFIRMATIONS.get(normalized);
            if (pending == null) {
                return PlacementResult.blocked("Confirmation token is invalid or expired. Run inspect/place/remove again.", null);
            }
            if (!Objects.equals(pending.actor().scopeKey(), actor.scopeKey())
                    || !pending.dimensionId().equals(world.dimensionId())) {
                return PlacementResult.blocked("Confirmation token does not match current authorized actor or dimension.", null);
            }
            PENDING_CONFIRMATIONS.remove(normalized);
        }
        CobbleRoyale.LOGGER.info("Confirmed Grand structure {} '{}' at {} in {} (actor={}, token={})",
                pending.operation(), pending.structureId(), pending.origin().toShortString(),
                world.dimensionId(), actor.scopeKey(), normalized);
        if (pending.operation() == OperationKind.REMOVE) {
            return remove(world, pending.origin(), pending.structureId(), actor, maxVolume, true);
        }
        return place(world, pending.origin(), pending.structureId(), actor, maxVolume, true);
    }

    /** Backwards-compatible Phase A inspection accepting UUID actorId. */
    public static InspectionReport inspect(PlacementWorld world, BlockPos origin, String structureId,
                                           UUID actorId, long maxVolume, boolean issueToken) {
        return inspect(world, origin, structureId, ConfirmationActor.forPlayer(actorId),
                maxVolume, issueToken, OperationKind.PLACE);
    }

    /**
     * Phase A — Preflight & Non-Destructive World Inspection.
     */
    public static InspectionReport inspect(PlacementWorld world, BlockPos origin, String structureId,
                                           ConfirmationActor actor, long maxVolume, boolean issueToken,
                                           OperationKind operation) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(actor, "actor");
        List<String> blockers = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(structureId);
        if (spec == null) {
            blockers.add("Unknown Grand V3 structure: " + structureId);
            return new InspectionReport(false, false, String.valueOf(structureId), origin,
                    0L, 0, 0, 0, 0, 0, 0, 0, ActiveTableSummary.EMPTY, blockers, warnings, "");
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

        if (operation == OperationKind.PLACE) {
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
                    blockers.add("Another structure operation is already active in an overlapping region");
                    break;
                }
            }
        }

        int nonAir = 0;
        int containers = 0;
        int existingBuilds = 0;
        int indestructible = 0;
        int protectedEntities = 0;
        ActiveTableSummary activeTables = ActiveTableSummary.EMPTY;

        if (unloadedChunks == 0 && blockers.isEmpty()) {
            VolumeScanCounts counts = world.scanVolume(origin, spec);
            nonAir = counts.nonAirBlocks();
            containers = counts.containerBlocks();
            existingBuilds = counts.existingBuildingBlocks();
            indestructible = counts.indestructibleBlocks();
            activeTables = counts.activeTables() == null ? ActiveTableSummary.EMPTY : counts.activeTables();
            protectedEntities = world.countProtectedEntities(origin, maxCorner);
        }

        if (indestructible > 0) {
            blockers.add("Footprint intersects " + indestructible + " indestructible/protected world block(s)");
        }
        if (activeTables.pendingEconomicSettlements() > 0) {
            blockers.add("Footprint contains " + activeTables.pendingEconomicSettlements()
                    + " casino table(s) with pending funded economic settlements; finish or recover settlements first");
        }
        if (activeTables.activeSessions() > 0 || activeTables.seatedPlayers() > 0) {
            blockers.add("Footprint contains " + activeTables.activeSessions() + " active casino session(s) and "
                    + activeTables.seatedPlayers() + " seated player(s); vacate tables first");
        }
        if (containers > 0) {
            warnings.add("Footprint contains " + containers + " container/BlockEntity block(s) that would be affected");
        }
        if (existingBuilds > 0) {
            warnings.add("Footprint contains " + existingBuilds + " existing player/structure block(s)");
        }
        if (activeTables.casinoTables() > 0 && !activeTables.hasBlockingActivity()) {
            warnings.add("Footprint contains " + activeTables.casinoTables() + " idle casino table(s)");
        }
        if (protectedEntities > 0) {
            warnings.add("Footprint contains " + protectedEntities
                    + " protected entity/entities (players, villagers, named mobs, frames)");
        }

        boolean valid = blockers.isEmpty();
        boolean requiresConfirmation = valid && (operation == OperationKind.REMOVE
                || containers > 0 || existingBuilds > 0 || protectedEntities > 0 || activeTables.casinoTables() > 0);
        String token = "";
        if (requiresConfirmation && issueToken) {
            token = registerConfirmation(operation, actor, world.dimensionId(), spec.id(), origin, world.currentTick());
        }

        return new InspectionReport(
                valid, requiresConfirmation, spec.id(), origin.immutable(),
                volume, totalChunks, unloadedChunks,
                nonAir, containers, existingBuilds, indestructible, protectedEntities,
                activeTables, blockers, warnings, token
        );
    }

    /** Backwards-compatible placement overload accepting UUID actorId. */
    public static PlacementResult place(PlacementWorld world, BlockPos origin, String structureId,
                                        UUID actorId, long maxVolume, boolean confirmed) {
        return place(world, origin, structureId, ConfirmationActor.forPlayer(actorId), maxVolume, confirmed);
    }

    /**
     * Full transactional placement pipeline:
     * {@code INSPECT -> VALIDATE -> PREPARE -> SNAPSHOT -> PLACE -> VERIFY -> COMMIT / ROLLBACK}.
     */
    public static PlacementResult place(PlacementWorld world, BlockPos origin, String structureId,
                                        ConfirmationActor actor, long maxVolume, boolean confirmed) {
        long startNanos = System.nanoTime();

        // PHASE A — Inspect & Validate (strictly read-only)
        long inspectStart = System.nanoTime();
        InspectionReport report;
        try {
            report = inspect(world, origin, structureId, actor, maxVolume, !confirmed, OperationKind.PLACE);
        } catch (RuntimeException error) {
            CobbleRoyale.LOGGER.error("Unexpected exception during preflight inspection of '{}' at {}",
                    structureId, origin.toShortString(), error);
            return PlacementResult.failedNoMutation(
                    "Preflight inspection failed without mutating the world: " + error.getMessage(),
                    0, elapsedMillisSince(startNanos), null, PlacementTiming.ZERO);
        }
        long inspectNanos = System.nanoTime() - inspectStart;

        if (!report.valid()) {
            CobbleRoyale.LOGGER.warn("Structure placement preflight rejected '{}' at {} ({}): {}",
                    structureId, origin.toShortString(), world.dimensionId(), String.join("; ", report.blockers()));
            return PlacementResult.blocked(report.summaryText(), report);
        }
        if (report.requiresConfirmation() && !confirmed) {
            CobbleRoyale.LOGGER.info("Structure placement '{}' at {} requires confirmation (actor={}, token={})",
                    structureId, origin.toShortString(), actor.scopeKey(), report.confirmationToken());
            return PlacementResult.needsConfirmation(report);
        }

        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(structureId);
        BlockPos maxCorner = origin.offset(spec.sizeX() - 1, spec.sizeY() - 1, spec.sizeZ() - 1);
        ActiveRegion region = new ActiveRegion(world.dimensionId(), origin.immutable(), maxCorner.immutable());

        synchronized (LOCK) {
            for (ActiveRegion active : ACTIVE_PLACEMENTS) {
                if (active.intersects(world.dimensionId(), origin, maxCorner)) {
                    return PlacementResult.blocked("Concurrent overlapping structure operation already in progress.", report);
                }
            }
            ACTIVE_PLACEMENTS.add(region);
        }

        CompactVolumeSnapshot snapshot = null;
        List<EntitySnapshot> priorEntities = List.of();
        int segmentsPlaced = 0;
        int totalSegments = spec.segments().size();
        boolean mutated = false;
        long snapshotNanos = 0L;
        long entityCaptureNanos = 0L;
        long placeNanos = 0L;
        long verifyNanos = 0L;

        try {
            // PHASE B — Prepare & Snapshot (strictly before first world mutation)
            try {
                long snapStart = System.nanoTime();
                snapshot = world.captureVolume(origin, spec);
                snapshotNanos = System.nanoTime() - snapStart;
                if (snapshot == null || snapshot.volume() != spec.boundingVolume()) {
                    throw new IllegalStateException("Snapshot capture returned incomplete volume");
                }
            } catch (RuntimeException error) {
                CobbleRoyale.LOGGER.error("Snapshot capture failed for '{}' at {} (no world mutation performed)",
                        spec.id(), origin.toShortString(), error);
                long totalNanos = System.nanoTime() - startNanos;
                return PlacementResult.failedNoMutation(
                        "Snapshot capture failed before any world mutation: " + error.getMessage(),
                        totalSegments, totalNanos / 1_000_000L, report,
                        new PlacementTiming(inspectNanos, snapshotNanos, 0, 0, 0, 0, totalNanos, 0, 0, 0));
            }

            try {
                long entStart = System.nanoTime();
                priorEntities = world.captureEntities(origin, maxCorner);
                entityCaptureNanos = System.nanoTime() - entStart;
                if (priorEntities == null) {
                    priorEntities = List.of();
                }
            } catch (RuntimeException error) {
                CobbleRoyale.LOGGER.error("Entity capture failed for '{}' at {} (no world mutation performed)",
                        spec.id(), origin.toShortString(), error);
                long totalNanos = System.nanoTime() - startNanos;
                return PlacementResult.failedNoMutation(
                        "Entity capture failed before any world mutation: " + error.getMessage(),
                        totalSegments, totalNanos / 1_000_000L, report,
                        new PlacementTiming(inspectNanos, snapshotNanos, entityCaptureNanos, 0, 0, 0, totalNanos,
                                snapshot.paletteSize(), snapshot.blockEntityCount(), snapshot.estimatedHeapBytes()));
            }

            try {
                world.writeInFlightMarker(OperationKind.PLACE, spec.id(), origin, maxCorner);
            } catch (RuntimeException error) {
                CobbleRoyale.LOGGER.error("Preparation failed writing in-flight marker for '{}' at {} (no world mutation)",
                        spec.id(), origin.toShortString(), error);
                long totalNanos = System.nanoTime() - startNanos;
                return PlacementResult.failedNoMutation(
                        "Preparation failed before any world mutation: " + error.getMessage(),
                        totalSegments, totalNanos / 1_000_000L, report,
                        new PlacementTiming(inspectNanos, snapshotNanos, entityCaptureNanos, 0, 0, 0, totalNanos,
                                snapshot.paletteSize(), snapshot.blockEntityCount(), snapshot.estimatedHeapBytes()));
            }

            // PHASE C — Execution: first mutation begins here
            long placeStart = System.nanoTime();
            mutated = true;
            for (GrandStructureCatalog.Segment seg : spec.segments()) {
                BlockPos segOrigin = origin.offset(seg.originOffset());
                boolean placedOk;
                try {
                    placedOk = world.placeSegment(seg, segOrigin);
                } catch (RuntimeException error) {
                    placeNanos = System.nanoTime() - placeStart;
                    CobbleRoyale.LOGGER.error("Exception while placing segment {} of '{}' at {}",
                            seg.template(), spec.id(), segOrigin.toShortString(), error);
                    return rollbackAndFail(OperationKind.PLACE, world, snapshot, priorEntities, spec, origin, maxCorner,
                            segmentsPlaced, totalSegments,
                            "Exception placing segment " + seg.template() + ": " + error.getMessage(),
                            startNanos, inspectNanos, snapshotNanos, entityCaptureNanos, placeNanos, 0L, report);
                }
                if (!placedOk) {
                    placeNanos = System.nanoTime() - placeStart;
                    CobbleRoyale.LOGGER.error("Segment {} of '{}' returned false from placeInWorld() at {}",
                            seg.template(), spec.id(), segOrigin.toShortString());
                    return rollbackAndFail(OperationKind.PLACE, world, snapshot, priorEntities, spec, origin, maxCorner,
                            segmentsPlaced, totalSegments,
                            "Segment " + seg.template() + " failed placeInWorld() — placement aborted and rolled back.",
                            startNanos, inspectNanos, snapshotNanos, entityCaptureNanos, placeNanos, 0L, report);
                }
                segmentsPlaced++;
            }
            placeNanos = System.nanoTime() - placeStart;

            // PHASE D — Verification: check every manifest anchor root, facing, and part (exceptions trigger rollback!)
            long verifyStart = System.nanoTime();
            int verifiedAnchors = 0;
            for (GrandStructureCatalog.AnchorPlacement anchor : spec.placements()) {
                boolean anchorOk;
                try {
                    anchorOk = world.verifyAnchor(origin, anchor);
                } catch (RuntimeException error) {
                    verifyNanos = System.nanoTime() - verifyStart;
                    CobbleRoyale.LOGGER.error("Exception during post-verification of anchor '{}' ({}) of '{}' at {}",
                            anchor.label(), anchor.assemblyKey(), spec.id(),
                            origin.offset(anchor.rootOffset()).toShortString(), error);
                    return rollbackAndFail(OperationKind.PLACE, world, snapshot, priorEntities, spec, origin, maxCorner,
                            segmentsPlaced, totalSegments,
                            "Exception verifying anchor '" + anchor.label() + "' (" + anchor.assemblyKey()
                                    + "): " + error.getMessage(),
                            startNanos, inspectNanos, snapshotNanos, entityCaptureNanos, placeNanos, verifyNanos, report);
                }
                if (!anchorOk) {
                    verifyNanos = System.nanoTime() - verifyStart;
                    CobbleRoyale.LOGGER.error("Post-verification failed for anchor '{}' ({}) of '{}' at {}",
                            anchor.label(), anchor.assemblyKey(), spec.id(),
                            origin.offset(anchor.rootOffset()).toShortString());
                    return rollbackAndFail(OperationKind.PLACE, world, snapshot, priorEntities, spec, origin, maxCorner,
                            segmentsPlaced, totalSegments,
                            "Post-verification failed for anchor '" + anchor.label() + "' (" + anchor.assemblyKey()
                                    + ") — rolled back.",
                            startNanos, inspectNanos, snapshotNanos, entityCaptureNanos, placeNanos, verifyNanos, report);
                }
                verifiedAnchors++;
            }
            verifyNanos = System.nanoTime() - verifyStart;

            // PHASE F — Commit & Post-Placement Cleanup
            try {
                world.cancelStaleCleanups(origin, maxCorner);
                if (world instanceof ServerLevelPlacementWorld serverWorld) {
                    var stations = GrandMerchantStations.placeNew(serverWorld.level, spec, origin);
                    if (stations.size() != 8 || stations.values().stream().anyMatch(result ->
                            result != GrandMerchantStations.Result.PLACED && result != GrandMerchantStations.Result.PRESENT)) {
                        throw new IllegalStateException("Could not place the eight merchant stations: " + stations);
                    }
                }
            } catch (RuntimeException error) {
                CobbleRoyale.LOGGER.error("Post-placement cleanup failed for '{}' at {}; rolling back",
                        spec.id(), origin.toShortString(), error);
                return rollbackAndFail(OperationKind.PLACE, world, snapshot, priorEntities, spec, origin, maxCorner,
                        segmentsPlaced, totalSegments,
                        "Post-placement cleanup failed: " + error.getMessage(),
                        startNanos, inspectNanos, snapshotNanos, entityCaptureNanos, placeNanos, verifyNanos, report);
            }

            try {
                world.clearInFlightMarker();
            } catch (RuntimeException error) {
                // Structure is fully placed and verified; log warning for admin marker hygiene without falsely failing blocks
                CobbleRoyale.LOGGER.warn("Structure '{}' committed cleanly at {} but failed clearing advisory marker",
                        spec.id(), origin.toShortString(), error);
            }

            long totalNanos = System.nanoTime() - startNanos;
            long elapsedMs = totalNanos / 1_000_000L;
            PlacementTiming timing = new PlacementTiming(
                    inspectNanos, snapshotNanos, entityCaptureNanos, placeNanos, verifyNanos, 0L, totalNanos,
                    snapshot.paletteSize(), snapshot.blockEntityCount(), snapshot.estimatedHeapBytes()
            );
            CobbleRoyale.LOGGER.info(
                    "Placed Grand V3.1 structure '{}' ({}x{}x{}, {} segments, {} anchors verified, palette={}, snap={} KB) at {} in {} ({} ms)",
                    spec.id(), spec.sizeX(), spec.sizeZ(), spec.sizeY(), segmentsPlaced, verifiedAnchors,
                    snapshot.paletteSize(), snapshot.estimatedHeapBytes() / 1024L,
                    origin.toShortString(), world.dimensionId(), elapsedMs);
            return new PlacementResult(
                    true, false, false, false, PlacementOutcome.SUCCESS,
                    "Placed " + spec.id() + " (" + spec.sizeX() + "x" + spec.sizeZ() + "x" + spec.sizeY()
                            + ", " + segmentsPlaced + "/" + totalSegments + " segments, "
                            + verifiedAnchors + " anchors verified) at " + origin.toShortString()
                            + " in " + elapsedMs + " ms",
                    segmentsPlaced, totalSegments, 0, verifiedAnchors, elapsedMs, report, timing, null
            );
        } catch (RuntimeException unexpected) {
            if (!mutated || snapshot == null) {
                long totalNanos = System.nanoTime() - startNanos;
                return PlacementResult.failedNoMutation(
                        "Unexpected pre-mutation failure: " + unexpected.getMessage(),
                        totalSegments, totalNanos / 1_000_000L, report,
                        new PlacementTiming(inspectNanos, snapshotNanos, entityCaptureNanos, placeNanos, verifyNanos,
                                0L, totalNanos, 0, 0, 0));
            }
            return rollbackAndFail(OperationKind.PLACE, world, snapshot, priorEntities, spec, origin, maxCorner,
                    segmentsPlaced, totalSegments,
                    "Unexpected post-mutation exception: " + unexpected.getMessage(),
                    startNanos, inspectNanos, snapshotNanos, entityCaptureNanos, placeNanos, verifyNanos, report);
        } finally {
            synchronized (LOCK) {
                ACTIVE_PLACEMENTS.remove(region);
            }
        }
    }

    /**
     * Transactional structure removal with full preflight, active/funded table protection,
     * confirmation token enforcement, compact snapshot capture, and rollback on failure.
     */
    public static PlacementResult remove(PlacementWorld world, BlockPos origin, String structureId,
                                         ConfirmationActor actor, long maxVolume, boolean confirmed) {
        long startNanos = System.nanoTime();
        long inspectStart = System.nanoTime();
        InspectionReport report;
        try {
            report = inspect(world, origin, structureId, actor, maxVolume, !confirmed, OperationKind.REMOVE);
        } catch (RuntimeException error) {
            return PlacementResult.failedNoMutation(
                    "Removal preflight inspection failed without mutating the world: " + error.getMessage(),
                    0, elapsedMillisSince(startNanos), null, PlacementTiming.ZERO);
        }
        long inspectNanos = System.nanoTime() - inspectStart;

        if (!report.valid()) {
            return PlacementResult.blocked(report.summaryText(), report);
        }
        if (report.requiresConfirmation() && !confirmed) {
            return PlacementResult.needsConfirmation(report);
        }

        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(structureId);
        BlockPos maxCorner = origin.offset(spec.sizeX() - 1, spec.sizeY() - 1, spec.sizeZ() - 1);
        ActiveRegion region = new ActiveRegion(world.dimensionId(), origin.immutable(), maxCorner.immutable());

        synchronized (LOCK) {
            for (ActiveRegion active : ACTIVE_PLACEMENTS) {
                if (active.intersects(world.dimensionId(), origin, maxCorner)) {
                    return PlacementResult.blocked("Concurrent overlapping structure operation already in progress.", report);
                }
            }
            ACTIVE_PLACEMENTS.add(region);
        }

        CompactVolumeSnapshot snapshot = null;
        List<EntitySnapshot> priorEntities = List.of();
        int segmentsCleared = 0;
        int totalSegments = spec.segments().size();
        long snapshotNanos = 0L;
        long entityCaptureNanos = 0L;
        long clearNanos = 0L;

        try {
            try {
                long snapStart = System.nanoTime();
                snapshot = world.captureVolume(origin, spec);
                snapshotNanos = System.nanoTime() - snapStart;
                long entStart = System.nanoTime();
                priorEntities = world.captureEntities(origin, maxCorner);
                entityCaptureNanos = System.nanoTime() - entStart;
                world.writeInFlightMarker(OperationKind.REMOVE, spec.id(), origin, maxCorner);
            } catch (RuntimeException error) {
                long totalNanos = System.nanoTime() - startNanos;
                return PlacementResult.failedNoMutation(
                        "Removal snapshot/prepare failed before any world mutation: " + error.getMessage(),
                        totalSegments, totalNanos / 1_000_000L, report,
                        new PlacementTiming(inspectNanos, snapshotNanos, entityCaptureNanos, 0, 0, 0, totalNanos,
                                snapshot == null ? 0 : snapshot.paletteSize(),
                                snapshot == null ? 0 : snapshot.blockEntityCount(),
                                snapshot == null ? 0 : snapshot.estimatedHeapBytes()));
            }

            long clearStart = System.nanoTime();
            for (GrandStructureCatalog.Segment seg : spec.segments()) {
                BlockPos segOrigin = origin.offset(seg.originOffset());
                boolean ok;
                try {
                    ok = world.clearSegmentFootprint(spec, seg, origin, segOrigin);
                } catch (RuntimeException error) {
                    clearNanos = System.nanoTime() - clearStart;
                    return rollbackAndFail(OperationKind.REMOVE, world, snapshot, priorEntities, spec, origin, maxCorner,
                            segmentsCleared, totalSegments,
                            "Exception clearing segment " + seg.template() + ": " + error.getMessage(),
                            startNanos, inspectNanos, snapshotNanos, entityCaptureNanos, clearNanos, 0L, report);
                }
                if (!ok) {
                    clearNanos = System.nanoTime() - clearStart;
                    return rollbackAndFail(OperationKind.REMOVE, world, snapshot, priorEntities, spec, origin, maxCorner,
                            segmentsCleared, totalSegments,
                            "Segment " + seg.template() + " failed removal — rolled back.",
                            startNanos, inspectNanos, snapshotNanos, entityCaptureNanos, clearNanos, 0L, report);
                }
                segmentsCleared++;
            }
            clearNanos = System.nanoTime() - clearStart;

            try {
                world.cancelStaleCleanups(origin, maxCorner);
                if (world instanceof ServerLevelPlacementWorld serverWorld) {
                    GrandMerchantStations.removePlaced(serverWorld.level, spec, origin);
                }
            } catch (RuntimeException error) {
                return rollbackAndFail(OperationKind.REMOVE, world, snapshot, priorEntities, spec, origin, maxCorner,
                        segmentsCleared, totalSegments,
                        "Removal post-cleanup failed: " + error.getMessage(),
                        startNanos, inspectNanos, snapshotNanos, entityCaptureNanos, clearNanos, 0L, report);
            }

            try {
                world.clearInFlightMarker();
            } catch (RuntimeException error) {
                CobbleRoyale.LOGGER.warn("Structure '{}' removed cleanly at {} but failed clearing advisory marker",
                        spec.id(), origin.toShortString(), error);
            }

            long totalNanos = System.nanoTime() - startNanos;
            long elapsedMs = totalNanos / 1_000_000L;
            PlacementTiming timing = new PlacementTiming(
                    inspectNanos, snapshotNanos, entityCaptureNanos, clearNanos, 0L, 0L, totalNanos,
                    snapshot.paletteSize(), snapshot.blockEntityCount(), snapshot.estimatedHeapBytes());
            return new PlacementResult(
                    true, false, false, false, PlacementOutcome.SUCCESS,
                    "Removed " + spec.id() + " (" + segmentsCleared + "/" + totalSegments + " segments cleared) at "
                            + origin.toShortString() + " in " + elapsedMs + " ms",
                    segmentsCleared, totalSegments, 0, 0, elapsedMs, report, timing, null
            );
        } finally {
            synchronized (LOCK) {
                ACTIVE_PLACEMENTS.remove(region);
            }
        }
    }

    /**
     * PHASE E — Recovery / Rollback: deterministically restores every captured block, BlockEntity NBT,
     * and non-player entity. Preserves full diagnostic evidence if restoration is incomplete or ambiguous.
     */
    private static PlacementResult rollbackAndFail(
            OperationKind operation,
            PlacementWorld world,
            CompactVolumeSnapshot snapshot,
            List<EntitySnapshot> priorEntities,
            GrandStructureCatalog.StructureSpec spec,
            BlockPos origin,
            BlockPos maxCorner,
            int segmentsPlaced,
            int totalSegments,
            String reason,
            long startNanos,
            long inspectNanos,
            long snapshotNanos,
            long entityCaptureNanos,
            long placeNanos,
            long verifyNanos,
            InspectionReport report
    ) {
        long rollbackStart = System.nanoTime();
        VolumeRestoreResult blockRestore;
        boolean catastrophicRollbackError = false;
        try {
            blockRestore = world.restoreVolume(snapshot);
        } catch (RuntimeException error) {
            catastrophicRollbackError = true;
            CobbleRoyale.LOGGER.error("Catastrophic rollback exception restoring volume for '{}' at {}",
                    spec.id(), origin.toShortString(), error);
            blockRestore = new VolumeRestoreResult(0, false, List.of(origin), true);
        }

        EntityRollbackSummary entitySummary = EntityRollbackSummary.EMPTY;
        boolean entityThrew = false;
        try {
            entitySummary = world.rollbackEntities(origin, maxCorner, priorEntities);
            if (entitySummary == null) {
                entitySummary = new EntityRollbackSummary(0, 0, false);
            }
        } catch (RuntimeException error) {
            entityThrew = true;
            entitySummary = new EntityRollbackSummary(0, 0, false);
            CobbleRoyale.LOGGER.error("Rollback error reconciling entities for '{}' at {}",
                    spec.id(), origin.toShortString(), error);
        }

        boolean complete = !catastrophicRollbackError && blockRestore.complete()
                && !entityThrew && entitySummary.complete();
        PlacementOutcome outcome;
        UUID incidentId = null;

        if (complete) {
            outcome = PlacementOutcome.ROLLED_BACK_COMPLETE;
            try {
                world.clearInFlightMarker();
            } catch (RuntimeException error) {
                CobbleRoyale.LOGGER.warn("Rollback completed cleanly for '{}' at {} but advisory marker cleanup failed",
                        spec.id(), origin.toShortString(), error);
            }
        } else {
            outcome = (catastrophicRollbackError || blockRestore.threwUnexpected() || entityThrew)
                    ? PlacementOutcome.AMBIGUOUS_REQUIRES_ADMIN
                    : PlacementOutcome.ROLLED_BACK_INCOMPLETE;
            // NEVER delete evidence or crash marker when rollback fails!
            PlacementIncident incident = recordIncident(
                    operation, outcome, world.dimensionId(), spec.id(), origin, maxCorner,
                    reason, segmentsPlaced, totalSegments, snapshot.volume(), blockRestore.blocksRestored(),
                    blockRestore.failedSamples(), entitySummary, world.currentTick(), snapshot
            );
            incidentId = incident.incidentId();
        }

        long rollbackNanos = System.nanoTime() - rollbackStart;
        long totalNanos = System.nanoTime() - startNanos;
        long elapsedMs = totalNanos / 1_000_000L;
        PlacementTiming timing = new PlacementTiming(
                inspectNanos, snapshotNanos, entityCaptureNanos, placeNanos, verifyNanos, rollbackNanos, totalNanos,
                snapshot.paletteSize(), snapshot.blockEntityCount(), snapshot.estimatedHeapBytes()
        );
        String statusMsg = reason + " Rollback " + outcome.name()
                + " (" + blockRestore.blocksRestored() + "/" + snapshot.volume() + " blocks restored, "
                + entitySummary.restoredPrior() + " prior entities restored, "
                + entitySummary.purgedSpawned() + " spawned entities purged in " + elapsedMs + " ms"
                + (incidentId != null ? ", incident=" + incidentId : "") + ").";
        CobbleRoyale.LOGGER.warn("Structure '{}' {} failed at {}: {}",
                spec.id(), operation, origin.toShortString(), statusMsg);
        return new PlacementResult(
                false, false, true, complete, outcome, statusMsg,
                segmentsPlaced, totalSegments, blockRestore.blocksRestored(), 0, elapsedMs, report, timing, incidentId
        );
    }

    private static PlacementIncident recordIncident(
            OperationKind operation,
            PlacementOutcome outcome,
            String dimensionId,
            String structureId,
            BlockPos origin,
            BlockPos maxCorner,
            String reason,
            int segmentsPlaced,
            int segmentsTotal,
            int blocksExpected,
            int blocksRestored,
            List<BlockPos> failedBlockSamples,
            EntityRollbackSummary entitySummary,
            long recordedAtTick,
            CompactVolumeSnapshot snapshotToRetain
    ) {
        UUID id = UUID.randomUUID();
        boolean retain = snapshotToRetain != null;
        PlacementIncident incident = new PlacementIncident(
                id, operation, outcome, dimensionId, structureId,
                origin.immutable(), maxCorner.immutable(), reason,
                segmentsPlaced, segmentsTotal, blocksExpected, blocksRestored,
                failedBlockSamples, entitySummary, recordedAtTick, retain
        );
        synchronized (LOCK) {
            while (INCIDENTS.size() >= MAX_INCIDENTS) {
                PlacementIncident evicted = INCIDENTS.pollFirst();
                if (evicted != null) {
                    RETAINED_SNAPSHOTS.remove(evicted.incidentId());
                }
            }
            INCIDENTS.addLast(incident);
            if (retain) {
                RETAINED_SNAPSHOTS.put(id, snapshotToRetain);
            }
        }
        return incident;
    }

    private static String registerConfirmation(OperationKind operation, ConfirmationActor actor,
                                               String dimensionId, String structureId,
                                               BlockPos origin, long currentTick) {
        byte[] bytes = new byte[4];
        TOKEN_RNG.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(8);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        String token = sb.toString();
        PendingConfirmation entry = new PendingConfirmation(
                token, operation, actor, dimensionId, structureId, origin.immutable(), currentTick + CONFIRMATION_TTL_TICKS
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

    private static long elapsedMillisSince(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    /** Clears active regions, confirmations, and recorded incidents (for isolated unit test cleanup). */
    public static void clearTransientStateForTests() {
        synchronized (LOCK) {
            ACTIVE_PLACEMENTS.clear();
            PENDING_CONFIRMATIONS.clear();
            INCIDENTS.clear();
            RETAINED_SNAPSHOTS.clear();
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

        @Override public String dimensionId() { return level.dimension().location().toString(); }
        @Override public long currentTick() { return level.getGameTime(); }
        @Override public int minBuildHeight() { return level.getMinBuildHeight(); }
        @Override public int maxBuildHeight() { return level.getMaxBuildHeight(); }
        @Override public boolean isWithinWorldBorder(BlockPos pos) { return level.getWorldBorder().isWithinBounds(pos); }
        @Override public boolean isChunkLoaded(int chunkX, int chunkZ) { return level.getChunkSource().hasChunk(chunkX, chunkZ); }
        @Override public boolean isTemplateAvailable(ResourceLocation templateId) { return resolveTemplate(templateId).isPresent(); }
        @Override public Vec3i templateSize(ResourceLocation templateId) {
            return resolveTemplate(templateId).map(StructureTemplate::getSize).orElse(null);
        }

        private BlockClassification classifyState(BlockState state, BlockPos pos, LevelChunk chunk) {
            if (state.isAir() || state.canBeReplaced()) {
                return BlockClassification.AIR_OR_REPLACEABLE;
            }
            Block block = state.getBlock();
            if (INDESTRUCTIBLE_BLOCKS.contains(block)) {
                return BlockClassification.INDESTRUCTIBLE;
            }
            if (state.hasBlockEntity()) {
                BlockEntity be = chunk != null ? chunk.getBlockEntity(pos) : level.getBlockEntity(pos);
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
        public BlockClassification classifyBlock(BlockPos pos) {
            return classifyState(level.getBlockState(pos), pos, null);
        }

        @Override
        public VolumeScanCounts scanVolume(BlockPos origin, GrandStructureCatalog.StructureSpec spec) {
            int minX = origin.getX();
            int minY = origin.getY();
            int minZ = origin.getZ();
            int maxX = minX + spec.sizeX() - 1;
            int maxY = minY + spec.sizeY() - 1;
            int maxZ = minZ + spec.sizeZ() - 1;

            int minChunkX = minX >> 4;
            int maxChunkX = maxX >> 4;
            int minChunkZ = minZ >> 4;
            int maxChunkZ = maxZ >> 4;
            int minSectionY = level.getSectionIndex(minY);
            int maxSectionY = level.getSectionIndex(maxY);

            int nonAir = 0;
            int containers = 0;
            int existingBuilds = 0;
            int indestructible = 0;
            int casinoTables = 0;
            int activeSessions = 0;
            int seatedPlayers = 0;
            int pendingSettlements = 0;

            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int cx = minChunkX; cx <= maxChunkX; cx++) {
                int xStart = Math.max(minX, cx << 4);
                int xEnd = Math.min(maxX, (cx << 4) + 15);
                for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                    int zStart = Math.max(minZ, cz << 4);
                    int zEnd = Math.min(maxZ, (cz << 4) + 15);
                    LevelChunk chunk = level.getChunk(cx, cz);
                    LevelChunkSection[] sections = chunk.getSections();

                    for (int secIdx = minSectionY; secIdx <= maxSectionY; secIdx++) {
                        if (secIdx < 0 || secIdx >= sections.length) {
                            continue;
                        }
                        LevelChunkSection section = sections[secIdx];
                        if (section == null || section.hasOnlyAir()) {
                            continue;
                        }
                        int secBaseY = level.getSectionYFromSectionIndex(secIdx) << 4;
                        int yStart = Math.max(minY, secBaseY);
                        int yEnd = Math.min(maxY, secBaseY + 15);
                        for (int y = yStart; y <= yEnd; y++) {
                            int ly = y & 15;
                            for (int z = zStart; z <= zEnd; z++) {
                                int lz = z & 15;
                                for (int x = xStart; x <= xEnd; x++) {
                                    BlockState state = section.getBlockState(x & 15, ly, lz);
                                    if (state.isAir()) {
                                        continue;
                                    }
                                    cursor.set(x, y, z);
                                    BlockClassification cls = classifyState(state, cursor, chunk);
                                    if (cls != BlockClassification.AIR_OR_REPLACEABLE) {
                                        nonAir++;
                                    }
                                    switch (cls) {
                                        case CONTAINER -> containers++;
                                        case EXISTING_BUILD -> existingBuilds++;
                                        case INDESTRUCTIBLE -> indestructible++;
                                        default -> { }
                                    }
                                    if (state.hasBlockEntity()) {
                                        BlockEntity be = chunk.getBlockEntity(cursor);
                                        if (be instanceof CasinoBlockEntity classic) {
                                            casinoTables++;
                                            if (classic.hasActiveSession()) {
                                                activeSessions++;
                                            }
                                            seatedPlayers += classic.seatedOccupantCount();
                                            if (classic.hasPendingEconomicSettlement()) {
                                                pendingSettlements++;
                                            }
                                        } else if (be instanceof MinigameBlockEntity mini) {
                                            casinoTables++;
                                            if (mini.hasActiveSession()) {
                                                activeSessions++;
                                            }
                                            seatedPlayers += mini.seatedOccupantCount();
                                            if (mini.hasPendingEconomicSettlement()) {
                                                pendingSettlements++;
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return new VolumeScanCounts(nonAir, containers, existingBuilds, indestructible,
                    new ActiveTableSummary(casinoTables, activeSessions, seatedPlayers, pendingSettlements));
        }

        @Override
        public CompactVolumeSnapshot captureVolume(BlockPos origin, GrandStructureCatalog.StructureSpec spec) {
            long start = System.nanoTime();
            BlockState air = Blocks.AIR.defaultBlockState();
            CompactVolumeSnapshot snapshot = new CompactVolumeSnapshot(
                    origin, spec.sizeX(), spec.sizeY(), spec.sizeZ(), air, true);

            int minX = origin.getX();
            int minY = origin.getY();
            int minZ = origin.getZ();
            int maxX = minX + spec.sizeX() - 1;
            int maxY = minY + spec.sizeY() - 1;
            int maxZ = minZ + spec.sizeZ() - 1;

            int minChunkX = minX >> 4;
            int maxChunkX = maxX >> 4;
            int minChunkZ = minZ >> 4;
            int maxChunkZ = maxZ >> 4;
            int minSectionY = level.getSectionIndex(minY);
            int maxSectionY = level.getSectionIndex(maxY);

            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int cx = minChunkX; cx <= maxChunkX; cx++) {
                int xStart = Math.max(minX, cx << 4);
                int xEnd = Math.min(maxX, (cx << 4) + 15);
                for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                    int zStart = Math.max(minZ, cz << 4);
                    int zEnd = Math.min(maxZ, (cz << 4) + 15);
                    LevelChunk chunk = level.getChunk(cx, cz);
                    LevelChunkSection[] sections = chunk.getSections();

                    for (int secIdx = minSectionY; secIdx <= maxSectionY; secIdx++) {
                        if (secIdx < 0 || secIdx >= sections.length) {
                            continue;
                        }
                        LevelChunkSection section = sections[secIdx];
                        if (section == null || section.hasOnlyAir()) {
                            // Backing array is already zero-initialized to palette index 0 (Blocks.AIR)
                            continue;
                        }
                        int secBaseY = level.getSectionYFromSectionIndex(secIdx) << 4;
                        int yStart = Math.max(minY, secBaseY);
                        int yEnd = Math.min(maxY, secBaseY + 15);
                        for (int y = yStart; y <= yEnd; y++) {
                            int dy = y - minY;
                            int ly = y & 15;
                            for (int z = zStart; z <= zEnd; z++) {
                                int dz = z - minZ;
                                int lz = z & 15;
                                for (int x = xStart; x <= xEnd; x++) {
                                    BlockState state = section.getBlockState(x & 15, ly, lz);
                                    if (state == air) {
                                        continue;
                                    }
                                    CompoundTag nbt = null;
                                    if (state.hasBlockEntity()) {
                                        cursor.set(x, y, z);
                                        BlockEntity be = chunk.getBlockEntity(cursor);
                                        if (be != null) {
                                            nbt = be.saveWithFullMetadata(level.registryAccess());
                                        }
                                    }
                                    snapshot.set(x - minX, dy, dz, state, nbt);
                                }
                            }
                        }
                    }
                }
            }
            snapshot.setCaptureNanos(System.nanoTime() - start);
            return snapshot;
        }

        @Override
        public VolumeRestoreResult restoreVolume(CompactVolumeSnapshot snapshot) {
            BlockPos origin = snapshot.origin();
            int minX = origin.getX();
            int minY = origin.getY();
            int minZ = origin.getZ();
            int maxX = minX + snapshot.sizeX() - 1;
            int maxY = minY + snapshot.sizeY() - 1;
            int maxZ = minZ + snapshot.sizeZ() - 1;

            int minChunkX = minX >> 4;
            int maxChunkX = maxX >> 4;
            int minChunkZ = minZ >> 4;
            int maxChunkZ = maxZ >> 4;

            final int[] restored = {0};
            final boolean[] complete = {true};
            final boolean[] threw = {false};
            List<BlockPos> failed = new ArrayList<>();
            int restoreFlags = Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE;

            AbstractGrandMultiblock.runWhileClearing(() -> {
                BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
                for (int cx = maxChunkX; cx >= minChunkX; cx--) {
                    int xStart = Math.max(minX, cx << 4);
                    int xEnd = Math.min(maxX, (cx << 4) + 15);
                    for (int cz = maxChunkZ; cz >= minChunkZ; cz--) {
                        int zStart = Math.max(minZ, cz << 4);
                        int zEnd = Math.min(maxZ, (cz << 4) + 15);
                        if (!level.getChunkSource().hasChunk(cx, cz)) {
                            complete[0] = false;
                            if (failed.size() < MAX_FAILED_POS_SAMPLES) {
                                failed.add(new BlockPos(xStart, minY, zStart));
                            }
                            continue;
                        }
                        LevelChunk chunk = level.getChunk(cx, cz);
                        for (int y = maxY; y >= minY; y--) {
                            int dy = y - minY;
                            for (int z = zEnd; z >= zStart; z--) {
                                int dz = z - minZ;
                                for (int x = xEnd; x >= xStart; x--) {
                                    int dx = x - minX;
                                    int idx = snapshot.index(dx, dy, dz);
                                    BlockState expected = (BlockState) snapshot.stateAt(idx);
                                    CompoundTag expectedNbt = snapshot.blockEntityTagAt(idx);
                                    cursor.set(x, y, z);
                                    try {
                                        BlockState current = chunk.getBlockState(cursor);
                                        boolean stateMatches = current.equals(expected);
                                        if (stateMatches && expectedNbt == null && !current.hasBlockEntity()) {
                                            restored[0]++;
                                            continue;
                                        }
                                        if (current.hasBlockEntity()) {
                                            Clearable.tryClear(chunk.getBlockEntity(cursor));
                                        }
                                        if (!stateMatches) {
                                            level.setBlock(cursor, expected, restoreFlags);
                                            if (!level.getBlockState(cursor).equals(expected)) {
                                                complete[0] = false;
                                                if (failed.size() < MAX_FAILED_POS_SAMPLES) {
                                                    failed.add(cursor.immutable());
                                                }
                                                continue;
                                            }
                                        }
                                        if (expectedNbt != null) {
                                            BlockEntity be = level.getBlockEntity(cursor);
                                            if (be == null) {
                                                complete[0] = false;
                                                if (failed.size() < MAX_FAILED_POS_SAMPLES) {
                                                    failed.add(cursor.immutable());
                                                }
                                                continue;
                                            }
                                            Clearable.tryClear(be);
                                            be.loadWithComponents(expectedNbt.copy(), level.registryAccess());
                                            be.setChanged();
                                            level.sendBlockUpdated(cursor, expected, expected, Block.UPDATE_CLIENTS);
                                        }
                                        restored[0]++;
                                    } catch (RuntimeException error) {
                                        complete[0] = false;
                                        threw[0] = true;
                                        if (failed.size() < MAX_FAILED_POS_SAMPLES) {
                                            failed.add(cursor.immutable());
                                        }
                                        CobbleRoyale.LOGGER.error("Rollback error restoring block at {}",
                                                cursor.toShortString(), error);
                                    }
                                }
                            }
                        }
                    }
                }
            });

            return new VolumeRestoreResult(restored[0], complete[0], failed, threw[0]);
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
            CompoundTag nbt = null;
            if (state.hasBlockEntity()) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be != null) {
                    nbt = be.saveWithFullMetadata(level.registryAccess());
                }
            }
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
            // Clear existing blocks inside segment volume without dropping container contents or triggering
            // multiblock cascading deletions, because Grand NBT templates omit interior air blocks.
            BlockState air = Blocks.AIR.defaultBlockState();
            int clearFlags = Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE;
            final boolean[] placed = {false};
            AbstractGrandMultiblock.runWhileClearing(() -> {
                clearBox(segOrigin, segment.sizeX(), segment.sizeY(), segment.sizeZ(), air, clearFlags);
                placed[0] = template.get().placeInWorld(level, segOrigin, segOrigin, settings, random,
                        Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
            });
            return placed[0];
        }

        @Override
        public boolean clearSegmentFootprint(GrandStructureCatalog.StructureSpec spec,
                                             GrandStructureCatalog.Segment segment,
                                             BlockPos structureOrigin,
                                             BlockPos segOrigin) {
            BlockState air = Blocks.AIR.defaultBlockState();
            int clearFlags = Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE;
            GrandStructureCatalog.FloorFootprint footprint = spec.floorFootprint();
            AbstractGrandMultiblock.runWhileClearing(() -> {
                BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
                for (int dx = 0; dx < segment.sizeX(); dx++) {
                    int bdx = segment.originOffset().getX() + dx;
                    for (int dz = 0; dz < segment.sizeZ(); dz++) {
                        int bdz = segment.originOffset().getZ() + dz;
                        if (!footprint.hasFloorUnrotated(bdx, bdz)) {
                            continue;
                        }
                        for (int dy = segment.sizeY() - 1; dy >= 0; dy--) {
                            cursor.set(segOrigin.getX() + dx, segOrigin.getY() + dy, segOrigin.getZ() + dz);
                            BlockState current = level.getBlockState(cursor);
                            if (current.isAir()) {
                                continue;
                            }
                            if (current.hasBlockEntity()) {
                                Clearable.tryClear(level.getBlockEntity(cursor));
                            }
                            level.setBlock(cursor, air, clearFlags);
                        }
                    }
                }
            });
            return true;
        }

        private void clearBox(BlockPos segOrigin, int sizeX, int sizeY, int sizeZ, BlockState air, int flags) {
            int minX = segOrigin.getX();
            int minY = segOrigin.getY();
            int minZ = segOrigin.getZ();
            int maxX = minX + sizeX - 1;
            int maxY = minY + sizeY - 1;
            int maxZ = minZ + sizeZ - 1;

            int minChunkX = minX >> 4;
            int maxChunkX = maxX >> 4;
            int minChunkZ = minZ >> 4;
            int maxChunkZ = maxZ >> 4;
            int minSectionY = level.getSectionIndex(minY);
            int maxSectionY = level.getSectionIndex(maxY);

            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int cx = minChunkX; cx <= maxChunkX; cx++) {
                int xStart = Math.max(minX, cx << 4);
                int xEnd = Math.min(maxX, (cx << 4) + 15);
                for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                    int zStart = Math.max(minZ, cz << 4);
                    int zEnd = Math.min(maxZ, (cz << 4) + 15);
                    LevelChunk chunk = level.getChunk(cx, cz);
                    LevelChunkSection[] sections = chunk.getSections();
                    for (int secIdx = maxSectionY; secIdx >= minSectionY; secIdx--) {
                        if (secIdx < 0 || secIdx >= sections.length) {
                            continue;
                        }
                        LevelChunkSection section = sections[secIdx];
                        if (section == null || section.hasOnlyAir()) {
                            continue;
                        }
                        int secBaseY = level.getSectionYFromSectionIndex(secIdx) << 4;
                        int yStart = Math.max(minY, secBaseY);
                        int yEnd = Math.min(maxY, secBaseY + 15);
                        for (int y = yEnd; y >= yStart; y--) {
                            int ly = y & 15;
                            for (int z = zStart; z <= zEnd; z++) {
                                int lz = z & 15;
                                for (int x = xStart; x <= xEnd; x++) {
                                    BlockState state = section.getBlockState(x & 15, ly, lz);
                                    if (state.isAir()) {
                                        continue;
                                    }
                                    cursor.set(x, y, z);
                                    if (state.hasBlockEntity()) {
                                        Clearable.tryClear(chunk.getBlockEntity(cursor));
                                    }
                                    level.setBlock(cursor, air, flags);
                                }
                            }
                        }
                    }
                }
            }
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
                BlockState current = level.getBlockState(snapshot.pos());
                if (current.equals(previous) && snapshot.blockEntityTag() == null && !current.hasBlockEntity()) {
                    ok[0] = true;
                    return;
                }
                if (current.hasBlockEntity()) {
                    Clearable.tryClear(level.getBlockEntity(snapshot.pos()));
                }
                if (!current.equals(previous)) {
                    level.setBlock(snapshot.pos(), previous,
                            Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);
                    if (!level.getBlockState(snapshot.pos()).equals(previous)) {
                        ok[0] = false;
                        return;
                    }
                }
                if (snapshot.blockEntityTag() != null) {
                    BlockEntity be = level.getBlockEntity(snapshot.pos());
                    if (be == null) {
                        ok[0] = false;
                        return;
                    }
                    Clearable.tryClear(be);
                    be.loadWithComponents(snapshot.blockEntityTag().copy(), level.registryAccess());
                    be.setChanged();
                    level.sendBlockUpdated(snapshot.pos(), previous, previous, Block.UPDATE_CLIENTS);
                }
                ok[0] = true;
            });
            return ok[0];
        }

        @Override
        public List<EntitySnapshot> captureEntities(BlockPos min, BlockPos max) {
            AABB box = new AABB(min.getX(), min.getY(), min.getZ(),
                    max.getX() + 1.0, max.getY() + 1.0, max.getZ() + 1.0);
            // Capture only root non-player entities; saveAsPassenger recursively includes passengers without duplication.
            List<Entity> existing = level.getEntities((Entity) null, box,
                    e -> !(e instanceof Player) && !e.isPassenger());
            if (existing.isEmpty()) {
                return List.of();
            }
            List<EntitySnapshot> out = new ArrayList<>(existing.size());
            for (Entity entity : existing) {
                if (hasPlayerPassenger(entity)) {
                    continue;
                }
                CompoundTag tag = new CompoundTag();
                if (entity.saveAsPassenger(tag)) {
                    Set<UUID> treeIds = new HashSet<>();
                    collectEntityTreeUuids(entity, treeIds);
                    out.add(new EntitySnapshot(entity.getUUID(), Set.copyOf(treeIds), tag,
                            entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot()));
                }
            }
            return List.copyOf(out);
        }

        private static boolean hasPlayerPassenger(Entity entity) {
            for (Entity p : entity.getIndirectPassengers()) {
                if (p instanceof Player) {
                    return true;
                }
            }
            return false;
        }

        private static void collectEntityTreeUuids(Entity root, Set<UUID> out) {
            out.add(root.getUUID());
            for (Entity passenger : root.getPassengers()) {
                collectEntityTreeUuids(passenger, out);
            }
        }

        @Override
        public EntityRollbackSummary rollbackEntities(BlockPos min, BlockPos max, List<EntitySnapshot> priorEntities) {
            AABB box = new AABB(min.getX(), min.getY(), min.getZ(),
                    max.getX() + 1.0, max.getY() + 1.0, max.getZ() + 1.0);
            Set<UUID> priorIds = new HashSet<>(priorEntities.size() * 2);
            for (EntitySnapshot snap : priorEntities) {
                priorIds.add(snap.uuid());
                priorIds.addAll(snap.treeUuids());
            }
            int purged = 0;
            for (Entity current : level.getEntities((Entity) null, box, e -> !(e instanceof Player))) {
                if (!priorIds.contains(current.getUUID()) && !hasPlayerPassenger(current)) {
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
                        live.moveTo(snap.x(), snap.y(), snap.z(), snap.yRot(), snap.xRot());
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

        @Override
        public void writeInFlightMarker(OperationKind operation, String structureId, BlockPos origin, BlockPos maxCorner) {
            Path path = inFlightMarkerPath(level.getServer());
            try {
                Files.createDirectories(path.getParent());
                JsonObject doc = new JsonObject();
                doc.addProperty("operation", operation.name());
                doc.addProperty("dimension", dimensionId());
                doc.addProperty("structureId", structureId);
                doc.addProperty("minX", origin.getX());
                doc.addProperty("minY", origin.getY());
                doc.addProperty("minZ", origin.getZ());
                doc.addProperty("maxX", maxCorner.getX());
                doc.addProperty("maxY", maxCorner.getY());
                doc.addProperty("maxZ", maxCorner.getZ());
                doc.addProperty("tick", currentTick());
                Files.writeString(path, GSON.toJson(doc) + "\n");
            } catch (IOException error) {
                throw new IllegalStateException("Unable to write advisory in-flight marker", error);
            }
        }

        @Override
        public void clearInFlightMarker() {
            Path path = inFlightMarkerPath(level.getServer());
            try {
                Files.deleteIfExists(path);
            } catch (IOException error) {
                throw new IllegalStateException("Unable to delete advisory in-flight marker", error);
            }
        }
    }
}
