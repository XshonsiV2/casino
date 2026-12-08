package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.ai.AiProfile;
import com.xshonsi.cobbleroyale.ai.PokerAgent;
import com.xshonsi.cobbleroyale.ai.ProfilePokerAgent;
import com.xshonsi.cobbleroyale.config.SettlementMode;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/**
 * Measures completed server ticks across paired idle windows, 1/10/50/100/250 table scaling,
 * and active multi-game tables (Slots, Blackjack, Roulette, Poker vs AI, and real economy).
 */
@SuppressWarnings("removal")
public final class CasinoIdleBenchmark {
    private static final Logger LOGGER = LoggerFactory.getLogger("cobbleroyale-benchmark");
    private static final int WIDTH = 8;
    private static final int PAIRED_BLOCK_COUNT = WIDTH * WIDTH * 2;
    private static final int MAX_SCALING_BLOCKS = 250;
    private static final int WARMUP_TICKS = 150;
    private static final int SAMPLE_TICKS = 200;
    private static final List<Boolean> IDLE_WINDOWS = List.of(false, true, true, false, false, true);
    private static final int TIMEOUT = (WARMUP_TICKS + SAMPLE_TICKS) * IDLE_WINDOWS.size() + 40;
    private static final long MEBIBYTE = 1024L * 1024L;

    private static final int[] SCALING_COUNTS = {1, 10, 25, 50, 100, 250};
    private static final int SCALING_PRE_WARMUP = 100;
    private static final int SCALING_WARMUP = 60;
    private static final int SCALING_SAMPLES = 100;
    private static final int SCALING_TIMEOUT = SCALING_PRE_WARMUP + (SCALING_WARMUP + SCALING_SAMPLES) * SCALING_COUNTS.length + 60;

    private static final int ACTIVE_WARMUP = 40;
    private static final int ACTIVE_SAMPLES = 160;
    private static final int ACTIVE_TIMEOUT = ACTIVE_WARMUP + ACTIVE_SAMPLES + 120;

    @GameTestGenerator
    public List<TestFunction> benchmarkTests() {
        if (!Boolean.getBoolean("cobbleroyale.benchmark")) {
            return List.of();
        }
        String idleCounts = System.getProperty("cobbleroyale.benchmark.idle", "");
        if (!idleCounts.isBlank()) {
            int[] counts = Arrays.stream(idleCounts.split(",")).mapToInt(Integer::parseInt).distinct().toArray();
            if (Arrays.stream(counts).anyMatch(count -> count < 0 || count > MAX_SCALING_BLOCKS)) {
                throw new IllegalArgumentException("Idle table count outside the benchmark fixture");
            }
            int timeout = SCALING_PRE_WARMUP + (SCALING_WARMUP + SCALING_SAMPLES) * counts.length + 60;
            return List.of(new TestFunction("casino_benchmark_scaling", "casinoidlebenchmark.idle_scale",
                    FabricGameTest.EMPTY_STRUCTURE, timeout, 4, true,
                    test -> new ScalingMeasurement(test, counts).begin()));
        }
        String counts = System.getProperty("cobbleroyale.benchmark.counts", "");
        if (!counts.isBlank()) {
            SettlementMode mode = SettlementMode.valueOf(System.getProperty("cobbleroyale.benchmark.mode", "INSTANT"));
            return Arrays.stream(counts.split(",")).mapToInt(Integer::parseInt).distinct().mapToObj(count ->
                    new TestFunction("casino_measure_" + count, "casinoidlebenchmark.active_" + count,
                            FabricGameTest.EMPTY_STRUCTURE, ACTIVE_TIMEOUT, 4, true,
                            test -> new ActiveMeasurement(test, count, mode).start())).toList();
        }
        return List.of(
                new TestFunction("casino_benchmark", "casinoidlebenchmark.paired_ticks",
                        FabricGameTest.EMPTY_STRUCTURE, TIMEOUT, 4, true,
                        test -> new Measurement(test).beginWindow()),
                new TestFunction("casino_benchmark_scaling", "casinoidlebenchmark.scaling_1_10_25_50_100_250",
                        FabricGameTest.EMPTY_STRUCTURE, SCALING_TIMEOUT, 4, true,
                        test -> new ScalingMeasurement(test, SCALING_COUNTS).begin()),
                new TestFunction("casino_benchmark_active", "casinoidlebenchmark.active_multi_game",
                        FabricGameTest.EMPTY_STRUCTURE, ACTIVE_TIMEOUT, 4, true,
                        test -> new ActiveMeasurement(test, Integer.getInteger("cobbleroyale.benchmark.activeTables", ActiveMeasurement.MIX.length),
                                SettlementMode.INSTANT).start())
        );
    }

    private static final class ScalingMeasurement {
        private final GameTestHelper test;
        private final MinecraftServer server;
        private final int[] counts;
        private final List<GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();
        private final long[] samples = new long[SCALING_SAMPLES];
        private int step;
        private int sampleIndex;
        private long gcCount;
        private long gcTime;

        private ScalingMeasurement(GameTestHelper test, int[] counts) {
            this.test = test;
            this.server = test.getLevel().getServer();
            this.counts = counts;
        }

        private void begin() {
            // Warm up server tick loop before measuring step 0 to avoid cold-JIT bias on tables=1.
            test.runAfterDelay(SCALING_PRE_WARMUP, this::beginStep);
        }

        private void beginStep() {
            int count = counts[step];
            GameKind[] games = GameKind.values();
            for (int index = 0; index < MAX_SCALING_BLOCKS; index++) {
                Block block = index < count ? CasinoBlocks.block(games[index % games.length]) : Blocks.AIR;
                BlockPos rel = position(index);
                test.setBlock(rel, block);
                if (index < count && test.getBlockEntity(rel) instanceof CasinoBlockEntity be) {
                    be.visual(index % 3, index % 5, 80);
                }
            }
            sampleIndex = 0;
            test.runAfterDelay(SCALING_WARMUP, () -> {
                gcCount = totalGcCount(collectors);
                gcTime = totalGcTime(collectors);
                test.runAfterDelay(1, this::record);
            });
        }

        private void record() {
            long[] ring = server.getTickTimesNanos();
            samples[sampleIndex++] = ring[Math.floorMod(server.getTickCount() - 1, ring.length)];
            if (sampleIndex < samples.length) {
                test.runAfterDelay(1, this::record);
            } else {
                double avgMs = averageMs(samples);
                Arrays.sort(samples);
                long deltaGc = totalGcCount(collectors) - gcCount;
                long deltaGcMs = totalGcTime(collectors) - gcTime;
                long heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() / MEBIBYTE;
                double tps = effectiveTps(avgMs);
                LOGGER.info(String.format(Locale.ROOT,
                        "Casino scaling tables=%d n=%d p50_ms=%.4f p95_ms=%.4f p99_ms=%.4f max_ms=%.4f tps=%.2f heap_used_mib=%d gc=%d gc_ms=%d",
                        counts[step], samples.length,
                        percentile(samples, 50), percentile(samples, 95), percentile(samples, 99),
                        percentile(samples, 100), tps, heap, deltaGc, deltaGcMs));
                step++;
                if (step < counts.length) {
                    beginStep();
                } else {
                    for (int i = 0; i < MAX_SCALING_BLOCKS; i++) {
                        test.setBlock(position(i), Blocks.AIR);
                    }
                    test.succeed();
                }
            }
        }
    }

    private static final class ActiveMeasurement {
        private static final GameKind[] MIX = {
                GameKind.SLOTS, GameKind.BLACKJACK, GameKind.EUROPEAN_ROULETTE, GameKind.POKER,
                GameKind.SLOTS, GameKind.BLACKJACK, GameKind.AMERICAN_ROULETTE, GameKind.POKER,
                GameKind.SLOTS, GameKind.BLACKJACK, GameKind.EUROPEAN_ROULETTE, GameKind.POKER
        };

        private final GameTestHelper test;
        private final MinecraftServer server;
        private final List<GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();
        private final List<CasinoBlockEntity> tables = new ArrayList<>(MIX.length);
        private final List<ServerPlayer> players = new ArrayList<>(MIX.length);
        private final long[] samples = new long[ACTIVE_SAMPLES];
        private int sampleIndex;
        private long gcCount;
        private long gcTime;
        private long startSnapshots;
        private long startOpsApplied;
        private long startCheckpoints;
        private long startInstantSaves;
        private long startInstantSaveNanos;
        private long actionsSubmitted;
        private int peakAdmitted;
        private int peakPending;
        private long vanillaSaveNanos;
        private long vanillaSaves;
        private final int activeTables;
        private final SettlementMode mode;
        private SettlementMode previousMode;

        private ActiveMeasurement(GameTestHelper test, int activeTables, SettlementMode mode) {
            this.test = test;
            this.server = test.getLevel().getServer();
            this.activeTables = activeTables;
            this.mode = mode;
        }

        private void start() {
            test.assertTrue(activeTables > 0 && activeTables <= 100, "Active table count is outside the benchmark fixture");
            var economy = CobbleRoyale.runtime(server).economy();
            previousMode = economy.diagnostics().join().settlementMode();
            economy.setSettlementMode(mode);
            int width = activeTables <= 20 ? 4 : 10;
            for (int i = 0; i < activeTables; i++) {
                BlockPos rel = new BlockPos(1 + (i % width) * 3, 1, 1 + (i / width) * 3);
                test.setBlock(rel, CasinoBlocks.block(MIX[i % MIX.length]));
                CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(rel);
                tables.add(table);

                ServerPlayer player = test.makeMockServerPlayerInLevel();
                BlockPos abs = test.absolutePos(rel);
                player.teleportTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 1.5);
                CompoundTag tag = player.saveWithoutId(new CompoundTag());
                tag.putString("CobbleDollars", BigInteger.valueOf(100_000).toString());
                player.load(tag);
                players.add(player);
            }
            server.getPlayerList().saveAll();

            // Seat all players during warmup
            test.runAfterDelay(5, () -> {
                for (int i = 0; i < tables.size(); i++) {
                    tables.get(i).interact(players.get(i));
                    TableVisualSnapshot snap = tables.get(i).snapshotFor(players.get(i));
                    if (snap != null) {
                        tables.get(i).onAction(players.get(i),
                                new TableAction(snap.table().pos(), snap.table().revision(), "join", "", ""));
                    }
                }
            });

            test.runAfterDelay(ACTIVE_WARMUP, () -> {
                gcCount = totalGcCount(collectors);
                gcTime = totalGcTime(collectors);
                CasinoServer runtime = CobbleRoyale.runtime(server);
                startSnapshots = runtime == null ? 0L : runtime.totalSnapshotsSent();
                if (runtime != null && runtime.economy() != null) {
                    var diag = runtime.economy().diagnostics().join();
                    startOpsApplied = diag.operationsApplied();
                    startCheckpoints = diag.checkpointsConfirmed();
                    startInstantSaves = diag.instantSaves().count();
                    startInstantSaveNanos = diag.instantSaves().totalNanos();
                }
                test.runAfterDelay(1, this::tickSample);
            });
        }

        private void tickSample() {
            try {
                // Drive realistic player actions every 4 ticks across all active tables
                if ((sampleIndex & 3) == 0) {
                    driveActiveTables();
                }
                if (sampleIndex % 20 == 0) {
                    if (mode == SettlementMode.STRICT) {
                        // Accelerated GameTests do not reach the vanilla autosave interval in one sample.
                        long saveStarted = System.nanoTime();
                        server.getPlayerList().saveAll();
                        vanillaSaveNanos += System.nanoTime() - saveStarted;
                        vanillaSaves++;
                    }
                    var diagnostics = CobbleRoyale.runtime(server).economy().diagnostics().join();
                    peakAdmitted = Math.max(peakAdmitted, diagnostics.admittedJournalActions());
                    if (diagnostics.journal() != null) {
                        peakPending = Math.max(peakPending, diagnostics.journal().pendingOperations());
                    }
                }
                long[] ring = server.getTickTimesNanos();
                samples[sampleIndex++] = ring[Math.floorMod(server.getTickCount() - 1, ring.length)];
                if (sampleIndex < samples.length) {
                    test.runAfterDelay(1, this::tickSample);
                } else {
                    finish();
                }
            } catch (RuntimeException error) {
                cleanup();
                throw error;
            }
        }

        private void driveActiveTables() {
            for (int i = 0; i < tables.size(); i++) {
                CasinoBlockEntity table = tables.get(i);
                ServerPlayer player = players.get(i);
                TableVisualSnapshot snap = table.snapshotFor(player);
                if (snap == null) {
                    continue;
                }
                var controls = snap.table().controls();
                if (hasControl(controls, "join")) {
                    send(table, player, snap, "join", "", "");
                } else if (hasControl(controls, "bet")) {
                    send(table, player, snap, "bet", "25", "");
                } else if (snap.roulette().bettingOpen() && !hasControl(controls, "roulette_clear")) {
                    send(table, player, snap, "roulette_bet", "25", "outside:red");
                } else if (hasControl(controls, "stand")) {
                    send(table, player, snap, "stand", "", "");
                } else if (hasControl(controls, "check")) {
                    send(table, player, snap, "check", "", "");
                } else if (hasControl(controls, "call")) {
                    send(table, player, snap, "call", "", "");
                } else if (hasControl(controls, "fold")) {
                    send(table, player, snap, "fold", "", "");
                }
            }
        }

        private void send(CasinoBlockEntity table, ServerPlayer player, TableVisualSnapshot snap,
                          String action, String amount, String option) {
            table.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), action, amount, option));
            actionsSubmitted++;
        }

        private static boolean hasControl(List<com.xshonsi.cobbleroyale.mc.net.TableControl> controls, String id) {
            for (var c : controls) {
                if (c.action().equals(id)) {
                    return true;
                }
            }
            return false;
        }

        private void finish() {
            double avgMs = averageMs(samples);
            Arrays.sort(samples);
            long deltaGc = totalGcCount(collectors) - gcCount;
            long deltaGcMs = totalGcTime(collectors) - gcTime;
            long heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() / MEBIBYTE;
            CasinoServer runtime = CobbleRoyale.runtime(server);
            long snapshotsDelta = runtime == null ? 0L : runtime.totalSnapshotsSent() - startSnapshots;
            long opsDelta = 0L;
            long checkpointsDelta = 0L;
            long savesDelta = 0L;
            long saveNanosDelta = 0L;
            if (runtime != null && runtime.economy() != null) {
                var diag = runtime.economy().diagnostics().join();
                opsDelta = diag.operationsApplied() - startOpsApplied;
                checkpointsDelta = diag.checkpointsConfirmed() - startCheckpoints;
                savesDelta = diag.instantSaves().count() - startInstantSaves;
                saveNanosDelta = diag.instantSaves().totalNanos() - startInstantSaveNanos;
            }
            long[] aiNanos = measureAdvancedAiDecisions(40);
            Arrays.sort(aiNanos);
            LOGGER.info(String.format(Locale.ROOT,
                    "Casino active mode=%s tables=%d players=%d n=%d p50_ms=%.4f p95_ms=%.4f p99_ms=%.4f max_ms=%.4f tps=%.2f"
                            + " heap_used_mib=%d gc=%d gc_ms=%d snapshots=%d actions=%d eco_ops=%d checkpoints=%d"
                            + " saves=%d save_mean_ms=%.4f ai_adv_p50_us=%.1f ai_adv_p95_us=%.1f queue_peak_sample=%d"
                            + " pending_peak_sample=%d vanilla_save_batches=%d vanilla_save_total_ms=%.4f",
                    mode, tables.size(), players.size(), samples.length,
                    percentile(samples, 50), percentile(samples, 95), percentile(samples, 99),
                    percentile(samples, 100), effectiveTps(avgMs), heap, deltaGc, deltaGcMs,
                    snapshotsDelta, actionsSubmitted, opsDelta, checkpointsDelta,
                    savesDelta, savesDelta == 0 ? 0.0 : saveNanosDelta / (savesDelta * 1_000_000.0),
                    aiNanos[aiNanos.length / 2] / 1_000.0,
                    aiNanos[(aiNanos.length * 95 + 99) / 100 - 1] / 1_000.0,
                    peakAdmitted, peakPending, vanillaSaves, vanillaSaveNanos / 1_000_000.0));
            cleanup();
            test.succeed();
        }

        private static long[] measureAdvancedAiDecisions(int count) {
            PokerAgent agent = new ProfilePokerAgent(AiProfile.ADVANCED);
            Random rng = new Random(2026L);
            UUID p1 = new UUID(0, 1);
            UUID p2 = new UUID(0, 2);
            long[] durations = new long[count];
            int idx = 0;
            while (idx < count) {
                HoldemRound round = new HoldemRound(
                        HoldemRound.Rules.defaults(),
                        List.of(new HoldemRound.Seat(p1, BigInteger.valueOf(500)),
                                new HoldemRound.Seat(p2, BigInteger.valueOf(500))),
                        idx % 2, rng::nextInt);
                while (!round.finished() && idx < count) {
                    UUID turn = round.currentPlayer();
                    PokerAgent.PublicContext ctx = PokerAgent.PublicContext.fromView(round.view(turn), turn);
                    long t0 = System.nanoTime();
                    PokerAgent.Decision d = agent.decide(ctx, rng::nextInt);
                    durations[idx++] = System.nanoTime() - t0;
                    round.act(turn, d.action(), d.raiseTo());
                }
            }
            return durations;
        }

        private void cleanup() {
            var runtime = CobbleRoyale.runtime(server);
            if (runtime != null && runtime.economy() != null && previousMode != null) {
                runtime.economy().setSettlementMode(previousMode);
            }
            for (ServerPlayer player : players) {
                if (player.isPassenger()) {
                    player.stopRiding();
                }
                server.getPlayerList().remove(player);
            }
            for (int i = 0; i < MIX.length; i++) {
                BlockPos rel = new BlockPos(1 + (i % 4) * 3, 1, 1 + (i / 4) * 3);
                test.setBlock(rel, Blocks.AIR);
            }
        }
    }

    private static final class Measurement {
        private final GameTestHelper test;
        private final MinecraftServer server;
        private final List<GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();
        private final long[] samples = new long[SAMPLE_TICKS];
        private int window;
        private int sampleIndex;
        private long gcCount;
        private long gcTimeMillis;

        private Measurement(GameTestHelper test) {
            this.test = test;
            server = test.getLevel().getServer();
            Runtime runtime = Runtime.getRuntime();
            LOGGER.info("Casino benchmark Java {} processors={} max_heap_mib={} blocks={} warmup_ticks={} sample_ticks={}",
                    Runtime.version(), runtime.availableProcessors(), runtime.maxMemory() / MEBIBYTE,
                    PAIRED_BLOCK_COUNT, WARMUP_TICKS, SAMPLE_TICKS);
        }

        private void beginWindow() {
            boolean idleTables = IDLE_WINDOWS.get(window);
            GameKind[] games = GameKind.values();
            for (int index = 0; index < PAIRED_BLOCK_COUNT; index++) {
                Block block = idleTables ? CasinoBlocks.block(games[index % games.length]) : Blocks.QUARTZ_BLOCK;
                BlockPos relative = position(index);
                test.setBlock(relative, block);
                test.assertTrue(test.getLevel().shouldTickBlocksAt(test.absolutePos(relative)),
                        "Benchmark block must be in a ticking chunk");
                if (idleTables) {
                    test.assertTrue(test.getBlockEntity(relative) instanceof CasinoBlockEntity,
                            "Benchmark casino block must have a table block entity");
                }
            }

            sampleIndex = 0;
            test.runAfterDelay(WARMUP_TICKS, () -> {
                gcCount = totalGcCount(collectors);
                gcTimeMillis = totalGcTime(collectors);
                test.runAfterDelay(1, this::recordSample);
            });
        }

        private void recordSample() {
            long[] ring = server.getTickTimesNanos();
            long tickNanos = ring[Math.floorMod(server.getTickCount() - 1, ring.length)];
            test.assertTrue(tickNanos > 0, "Benchmark must sample a completed server tick");
            samples[sampleIndex++] = tickNanos;
            if (sampleIndex < samples.length) {
                test.runAfterDelay(1, this::recordSample);
            } else {
                endWindow();
            }
        }

        private void endWindow() {
            long windowGcCount = totalGcCount(collectors) - gcCount;
            long windowGcTimeMillis = totalGcTime(collectors) - gcTimeMillis;
            long heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() / MEBIBYTE;
            double avgMs = averageMs(samples);
            Arrays.sort(samples);
            LOGGER.info(String.format(Locale.ROOT,
                    "Casino benchmark pair=%d scenario=%s n=%d p50_ms=%.4f p95_ms=%.4f p99_ms=%.4f max_ms=%.4f tps=%.2f"
                            + " heap_used_mib=%d jvm_gc_count=%d jvm_gc_time_ms=%d",
                    window / 2 + 1, IDLE_WINDOWS.get(window) ? "idle_tables" : "baseline",
                    samples.length, percentile(samples, 50), percentile(samples, 95), percentile(samples, 99),
                    percentile(samples, 100), effectiveTps(avgMs), heap, windowGcCount, windowGcTimeMillis));
            window++;
            if (window < IDLE_WINDOWS.size()) {
                beginWindow();
            } else {
                for (int index = 0; index < PAIRED_BLOCK_COUNT; index++) {
                    test.setBlock(position(index), Blocks.AIR);
                }
                test.succeed();
            }
        }
    }

    private static double percentile(long[] sortedSamples, int percent) {
        int index = (sortedSamples.length * percent + 99) / 100 - 1;
        return sortedSamples[index] / 1_000_000.0;
    }

    private static double averageMs(long[] samples) {
        long sum = 0L;
        for (long sample : samples) {
            sum += sample;
        }
        return (sum / (double) samples.length) / 1_000_000.0;
    }

    private static double effectiveTps(double avgMspt) {
        return avgMspt <= 0.0 ? 20.0 : Math.min(20.0, 1000.0 / avgMspt);
    }

    private static long totalGcCount(List<GarbageCollectorMXBean> collectors) {
        return collectors.stream().mapToLong(GarbageCollectorMXBean::getCollectionCount).filter(n -> n >= 0).sum();
    }

    private static long totalGcTime(List<GarbageCollectorMXBean> collectors) {
        return collectors.stream().mapToLong(GarbageCollectorMXBean::getCollectionTime).filter(n -> n >= 0).sum();
    }

    private static BlockPos position(int index) {
        return new BlockPos(index % WIDTH, 1 + 2 * (index / (WIDTH * WIDTH)), index / WIDTH % WIDTH);
    }
}
