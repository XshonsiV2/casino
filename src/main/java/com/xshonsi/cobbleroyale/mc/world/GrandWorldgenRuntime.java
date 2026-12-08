package com.xshonsi.cobbleroyale.mc.world;

import com.xshonsi.cobbleroyale.config.CasinoConfig;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe runtime bridge supplying the active {@link CasinoConfig} to Minecraft's
 * off-thread chunk-generation workers ({@link GrandCasinoStructurePlacement} and
 * {@link GrandCasinoStructure}) and recording lightweight diagnostics counters.
 */
public final class GrandWorldgenRuntime {
    private static volatile CasinoConfig activeConfig = CasinoConfig.defaults();
    private static final AtomicLong CANDIDATES_EVALUATED = new AtomicLong();
    private static final AtomicLong SITES_ACCEPTED = new AtomicLong();
    private static final AtomicLong SITES_REJECTED = new AtomicLong();
    private static final AtomicLong PIECES_POST_PROCESSED = new AtomicLong();
    private static final AtomicLong TOTAL_EVAL_NANOS = new AtomicLong();
    private static final ConcurrentHashMap<String, AtomicLong> REJECTION_REASONS = new ConcurrentHashMap<>();

    private GrandWorldgenRuntime() {}

    public static CasinoConfig activeConfig() {
        return activeConfig;
    }

    public static void setActiveConfig(CasinoConfig config) {
        activeConfig = config == null ? CasinoConfig.defaults() : config;
    }

    public static boolean isStructureEnabled(String structureId) {
        CasinoConfig cfg = activeConfig;
        if (cfg == null || !cfg.v3NaturalGenerationEnabled()) {
            return false;
        }
        CasinoConfig.WorldgenSettings wg = cfg.worldgen();
        if ("grand_royale_palace".equals(structureId)) {
            return wg.palaceEnabled();
        }
        if ("salon_royale".equals(structureId)) {
            return wg.salonEnabled();
        }
        return false;
    }

    public static GrandWorldgenPlanner.WorldgenProfile profileFor(String structureId) {
        return GrandWorldgenPlanner.WorldgenProfile.fromConfig(activeConfig, structureId);
    }

    public static int minInterCasinoChunks() {
        CasinoConfig cfg = activeConfig;
        return cfg == null || cfg.worldgen() == null
                ? GrandWorldgenPlanner.DEFAULT_MIN_INTER_CASINO_CHUNKS
                : cfg.worldgen().minInterCasinoChunks();
    }

    public static void recordSiteEvaluation(boolean accepted, long elapsedNanos) {
        recordSiteEvaluation(accepted, accepted ? "accepted" : "rejected", elapsedNanos);
    }

    public static void recordSiteEvaluation(boolean accepted, String reason, long elapsedNanos) {
        CANDIDATES_EVALUATED.incrementAndGet();
        TOTAL_EVAL_NANOS.addAndGet(Math.max(0L, elapsedNanos));
        if (accepted) {
            SITES_ACCEPTED.incrementAndGet();
        } else {
            SITES_REJECTED.incrementAndGet();
            if (reason != null && !reason.isEmpty()) {
                REJECTION_REASONS.computeIfAbsent(reason, ignored -> new AtomicLong()).incrementAndGet();
            }
        }
    }

    public static Map<String, Long> rejectionBreakdown() {
        Map<String, Long> out = new java.util.TreeMap<>();
        REJECTION_REASONS.forEach((k, v) -> out.put(k, v.get()));
        return out;
    }

    public static void recordPiecePostProcessed() {
        PIECES_POST_PROCESSED.incrementAndGet();
    }

    public record Metrics(
            long candidatesEvaluated,
            long sitesAccepted,
            long sitesRejected,
            long piecesPostProcessed,
            long totalEvalNanos
    ) {}

    public static Metrics metrics() {
        return new Metrics(
                CANDIDATES_EVALUATED.get(),
                SITES_ACCEPTED.get(),
                SITES_REJECTED.get(),
                PIECES_POST_PROCESSED.get(),
                TOTAL_EVAL_NANOS.get()
        );
    }

    public static void resetMetrics() {
        CANDIDATES_EVALUATED.set(0L);
        SITES_ACCEPTED.set(0L);
        SITES_REJECTED.set(0L);
        PIECES_POST_PROCESSED.set(0L);
        TOTAL_EVAL_NANOS.set(0L);
        REJECTION_REASONS.clear();
    }

    /** Executes a task with an isolated temporary config snapshot (useful for tests & QA lab). */
    public static <T> T withConfig(CasinoConfig override, java.util.function.Supplier<T> action) {
        Objects.requireNonNull(action, "action");
        CasinoConfig previous = activeConfig;
        activeConfig = override == null ? CasinoConfig.defaults() : override;
        try {
            return action.get();
        } finally {
            activeConfig = previous;
        }
    }
}
