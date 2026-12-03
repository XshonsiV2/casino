package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Measures completed server ticks in a fixed arena without a timing assertion.
 */
public final class CasinoIdleBenchmark {
    private static final Logger LOGGER = LoggerFactory.getLogger("cobbleroyale-benchmark");
    private static final int WIDTH = 8;
    private static final int BLOCK_COUNT = WIDTH * WIDTH * 2;
    private static final int WARMUP_TICKS = 150;
    private static final int SAMPLE_TICKS = 200;
    private static final List<Boolean> IDLE_WINDOWS = List.of(false, true, true, false, false, true);
    private static final int TIMEOUT = (WARMUP_TICKS + SAMPLE_TICKS) * IDLE_WINDOWS.size() + 20;
    private static final long MEBIBYTE = 1024L * 1024L;

    private static final int[] SCALING_COUNTS = {1, 16, 64, 128};
    private static final int SCALING_WARMUP = 60;
    private static final int SCALING_SAMPLES = 100;
    private static final int SCALING_TIMEOUT = (SCALING_WARMUP + SCALING_SAMPLES) * SCALING_COUNTS.length + 40;

    @GameTestGenerator
    public List<TestFunction> benchmarkTests() {
        if (!Boolean.getBoolean("cobbleroyale.benchmark")) {
            return List.of();
        }
        return List.of(
                new TestFunction("casino_benchmark", "casinoidlebenchmark.paired_ticks",
                        FabricGameTest.EMPTY_STRUCTURE, TIMEOUT, 4, true,
                        test -> new Measurement(test).beginWindow()),
                new TestFunction("casino_benchmark_scaling", "casinoidlebenchmark.scaling_1_16_64_128",
                        FabricGameTest.EMPTY_STRUCTURE, SCALING_TIMEOUT, 4, true,
                        test -> new ScalingMeasurement(test).beginStep())
        );
    }

    private static final class ScalingMeasurement {
        private final GameTestHelper test;
        private final MinecraftServer server;
        private final List<GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();
        private final long[] samples = new long[SCALING_SAMPLES];
        private int step;
        private int sampleIndex;
        private long gcCount;

        private ScalingMeasurement(GameTestHelper test) {
            this.test = test;
            this.server = test.getLevel().getServer();
        }

        private void beginStep() {
            int count = SCALING_COUNTS[step];
            GameKind[] games = GameKind.values();
            for (int index = 0; index < BLOCK_COUNT; index++) {
                Block block = index < count ? CasinoBlocks.block(games[index % games.length]) : Blocks.AIR;
                BlockPos rel = position(index);
                test.setBlock(rel, block);
                if (index < count && test.getBlockEntity(rel) instanceof CasinoBlockEntity be) {
                    be.visual(index % 3, index % 5, 80);
                }
            }
            sampleIndex = 0;
            test.runAfterDelay(SCALING_WARMUP, () -> {
                gcCount = collectors.stream().mapToLong(GarbageCollectorMXBean::getCollectionCount).filter(n -> n >= 0).sum();
                test.runAfterDelay(1, this::record);
            });
        }

        private void record() {
            long[] ring = server.getTickTimesNanos();
            samples[sampleIndex++] = ring[Math.floorMod(server.getTickCount() - 1, ring.length)];
            if (sampleIndex < samples.length) {
                test.runAfterDelay(1, this::record);
            } else {
                Arrays.sort(samples);
                long deltaGc = collectors.stream().mapToLong(GarbageCollectorMXBean::getCollectionCount)
                        .filter(n -> n >= 0).sum() - gcCount;
                long heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() / MEBIBYTE;
                LOGGER.info(String.format(Locale.ROOT,
                        "Casino scaling tables=%d n=%d p50_ms=%.4f p95_ms=%.4f p99_ms=%.4f max_ms=%.4f heap_used_mib=%d gc=%d",
                        SCALING_COUNTS[step], samples.length,
                        pct(50), pct(95), pct(99), pct(100), heap, deltaGc));
                step++;
                if (step < SCALING_COUNTS.length) {
                    beginStep();
                } else {
                    for (int i = 0; i < BLOCK_COUNT; i++) {
                        test.setBlock(position(i), Blocks.AIR);
                    }
                    test.succeed();
                }
            }
        }

        private double pct(int p) {
            int idx = (samples.length * p + 99) / 100 - 1;
            return samples[idx] / 1_000_000.0;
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
                    BLOCK_COUNT, WARMUP_TICKS, SAMPLE_TICKS);
        }

        private void beginWindow() {
            boolean idleTables = IDLE_WINDOWS.get(window);
            GameKind[] games = GameKind.values();
            for (int index = 0; index < BLOCK_COUNT; index++) {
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
                gcCount = gcCount();
                gcTimeMillis = gcTimeMillis();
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
            long windowGcCount = gcCount() - gcCount;
            long windowGcTimeMillis = gcTimeMillis() - gcTimeMillis;
            long heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed() / MEBIBYTE;
            Arrays.sort(samples);
            LOGGER.info(String.format(Locale.ROOT,
                    "Casino benchmark pair=%d scenario=%s n=%d p50_ms=%.4f p95_ms=%.4f p99_ms=%.4f max_ms=%.4f"
                            + " heap_used_mib=%d jvm_gc_count=%d jvm_gc_time_ms=%d",
                    window / 2 + 1, IDLE_WINDOWS.get(window) ? "idle_tables" : "baseline",
                    samples.length, percentile(50), percentile(95), percentile(99), percentile(100),
                    heap, windowGcCount, windowGcTimeMillis));
            window++;
            if (window < IDLE_WINDOWS.size()) {
                beginWindow();
            } else {
                for (int index = 0; index < BLOCK_COUNT; index++) {
                    test.setBlock(position(index), Blocks.AIR);
                }
                test.succeed();
            }
        }

        private double percentile(int percent) {
            int index = (samples.length * percent + 99) / 100 - 1;
            return samples[index] / 1_000_000.0;
        }

        private long gcCount() {
            return collectors.stream().mapToLong(GarbageCollectorMXBean::getCollectionCount).filter(n -> n >= 0).sum();
        }

        private long gcTimeMillis() {
            return collectors.stream().mapToLong(GarbageCollectorMXBean::getCollectionTime).filter(n -> n >= 0).sum();
        }
    }

    private static BlockPos position(int index) {
        return new BlockPos(index % WIDTH, 1 + 2 * (index / (WIDTH * WIDTH)), index / WIDTH % WIDTH);
    }
}
