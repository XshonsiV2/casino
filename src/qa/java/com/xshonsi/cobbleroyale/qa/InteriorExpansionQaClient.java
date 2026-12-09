package com.xshonsi.cobbleroyale.qa;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.NativeImage;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandFurnitureBlock;
import com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Dev-only RTX 5060 Interior Expansion QA & Benchmark Client (`-PqaMode=interior_expansion` or `interior_gallery`).
 * Captures matched BEFORE/AFTER screenshots across Grand Royale Palace and Salon Royale
 * (player eye-level, corners, lounges, bar, gaming halls, corridors, day & night, cutaways)
 * and records real frametime / FPS / 1% low / p95 / p99 / heap / entity / BE / MSPT / placement metrics.
 * NEVER included in release JARs.
 */
final class InteriorExpansionQaClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("CobbleRoyaleInteriorQA");
    private static final int FLOOR_Y = -60;
    private static final BlockPos PALACE_ORIGIN = new BlockPos(0, FLOOR_Y, 0);
    private static final BlockPos SALON_ORIGIN = new BlockPos(128, FLOOR_Y, 0);

    private record Shot(String filename, double x, double y, double z,
                        double tx, double ty, double tz, long dayTime, int fov) {}

    private record BenchScene(String name, double x, double y, double z,
                              double tx, double ty, double tz, long dayTime, int fov, int measureTicks) {}

    private final boolean galleryOnly;
    private final Path outDir = Path.of(System.getProperty("cobbleroyale.qa.out",
            "docs/evidence/v1.0.0-interior-expansion/before"));
    private final Path perfDir = Path.of(System.getProperty("cobbleroyale.qa.perf",
            "docs/evidence/v1.0.0-interior-expansion/perf"));
    private final int width = Integer.getInteger("cobbleroyale.qa.width", 1920);
    private final int height = Integer.getInteger("cobbleroyale.qa.height", 1080);

    private final Map<String, Object> report = new LinkedHashMap<>();
    private final List<String> screenshots = new ArrayList<>();
    private final List<Map<String, Object>> benchRows = new ArrayList<>();
    private final List<Double> frameTimesMs = new ArrayList<>();

    private boolean worldStarted;
    private boolean done;
    private int phase;
    private int waitTicks;
    private int shotIndex;
    private int benchIndex;
    private boolean recordingFrames;
    private long lastFrameNs;
    private boolean cutawayApplied;

    private List<Shot> roofIntactShots = List.of();
    private List<Shot> cutawayShots = List.of();
    private List<BenchScene> benchScenes = List.of();

    InteriorExpansionQaClient(boolean galleryOnly) {
        this.galleryOnly = galleryOnly;
    }

    void initialize() {
        LOGGER.info("InteriorExpansionQaClient initialized (galleryOnly={}, out={}, perf={})",
                galleryOnly, outDir.toAbsolutePath(), perfDir.toAbsolutePath());
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        WorldRenderEvents.END.register(ctx -> {
            long now = System.nanoTime();
            if (recordingFrames && lastFrameNs != 0L) {
                double dtMs = (now - lastFrameNs) / 1_000_000.0;
                if (dtMs > 0.05 && dtMs < 5000.0) {
                    frameTimesMs.add(dtMs);
                }
            }
            lastFrameNs = now;
        });
    }

    private void onClientTick(Minecraft mc) {
        if (done) {
            return;
        }
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }
        try {
            switch (phase) {
                case 0 -> {
                    if (!worldStarted && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
                        worldStarted = true;
                        mc.options.fullscreen().set(false);
                        mc.options.enableVsync().set(false);
                        mc.options.framerateLimit().set(260);
                        mc.options.onboardAccessibility = false;
                        mc.smartCull = false;
                        mc.getWindow().setWindowed(width, height);
                        launchDisposableFlatWorld(mc);
                        waitTicks = 60;
                        phase = 1;
                    }
                }
                case 1 -> {
                    IntegratedServer server = mc.getSingleplayerServer();
                    if (mc.level == null || mc.player == null || server == null) {
                        waitTicks = 10;
                        return;
                    }
                    mc.options.hideGui = true;
                    mc.options.renderDistance().set(12);
                    mc.options.simulationDistance().set(12);
                    mc.options.fov().set(75);
                    mc.options.gamma().set(1.0);
                    mc.mouseHandler.releaseMouse();
                    mc.getToasts().clear();

                    report.put("minecraft_version", "1.21.1");
                    report.put("renderer", com.mojang.blaze3d.systems.RenderSystem.getBackendDescription());
                    report.put("framebuffer", mc.getMainRenderTarget().width + "x" + mc.getMainRenderTarget().height);
                    report.put("render_distance", 12);
                    report.put("simulation_distance", 12);

                    if (galleryOnly) {
                        server.execute(() -> buildFurnitureGalleryWorld(server));
                        buildGalleryShots();
                        shotIndex = 0;
                        waitTicks = 50;
                        phase = 2;
                        return;
                    }

                    server.execute(() -> {
                        ServerLevel level = server.getLevel(Level.OVERWORLD);
                        if (level == null) {
                            return;
                        }
                        configureLevel(server, level);
                        GrandStructurePlacer.clearTransientStateForTests();

                        long t0 = System.nanoTime();
                        var palaceRes = GrandStructurePlacer.place(level, PALACE_ORIGIN, "grand_royale_palace",
                                GrandStructurePlacer.ConfirmationActor.forPlayer(UUID.randomUUID()),
                                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
                        long t1 = System.nanoTime();
                        var salonRes = GrandStructurePlacer.place(level, SALON_ORIGIN, "salon_royale",
                                GrandStructurePlacer.ConfirmationActor.forPlayer(UUID.randomUUID()),
                                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
                        long t2 = System.nanoTime();

                        report.put("palace_place_success", palaceRes.success());
                        report.put("palace_place_ms", round2((t1 - t0) / 1_000_000.0));
                        report.put("palace_anchors_verified", palaceRes.anchorsVerified());
                        report.put("palace_expected_anchors",
                                GrandStructureCatalog.byId("grand_royale_palace").placements().size());
                        report.put("salon_place_success", salonRes.success());
                        report.put("salon_place_ms", round2((t2 - t1) / 1_000_000.0));
                        report.put("salon_anchors_verified", salonRes.anchorsVerified());
                        report.put("salon_expected_anchors",
                                GrandStructureCatalog.byId("salon_royale").placements().size());
                        LOGGER.info("Placed Palace ({}/{} in {} ms) and Salon ({}/{} in {} ms)",
                                palaceRes.anchorsVerified(),
                                GrandStructureCatalog.byId("grand_royale_palace").placements().size(),
                                round2((t1 - t0) / 1_000_000.0),
                                salonRes.anchorsVerified(),
                                GrandStructureCatalog.byId("salon_royale").placements().size(),
                                round2((t2 - t1) / 1_000_000.0));
                    });

                    buildVenueShotsAndBenchmarks();
                    shotIndex = 0;
                    benchIndex = 0;
                    waitTicks = 65;
                    phase = 2;
                }
                case 2 -> {
                    mc.getToasts().clear();
                    if (shotIndex >= roofIntactShots.size()) {
                        if (galleryOnly) {
                            finish(mc);
                            return;
                        }
                        benchIndex = 0;
                        phase = 7; // Run performance benchmarks BEFORE roof cutaway!
                        return;
                    }
                    Shot s = roofIntactShots.get(shotIndex);
                    mc.options.fov().set(s.fov());
                    teleportCamera(mc, s.x(), s.y(), s.z(), s.tx(), s.ty(), s.tz(), s.dayTime());
                    waitTicks = 26;
                    phase = 3;
                }
                case 3 -> {
                    Shot s = roofIntactShots.get(shotIndex);
                    capture(mc, s.filename());
                    shotIndex++;
                    waitTicks = 4;
                    phase = 2;
                }
                case 7 -> {
                    // Position camera for performance benchmark scene and warm up chunk meshes
                    if (benchIndex >= benchScenes.size()) {
                        phase = 4; // Move to roof cutaway shots
                        return;
                    }
                    BenchScene b = benchScenes.get(benchIndex);
                    mc.options.fov().set(b.fov());
                    teleportCamera(mc, b.x(), b.y(), b.z(), b.tx(), b.ty(), b.tz(), b.dayTime());
                    waitTicks = 45; // warmup
                    phase = 8;
                }
                case 8 -> {
                    BenchScene b = benchScenes.get(benchIndex);
                    frameTimesMs.clear();
                    lastFrameNs = System.nanoTime();
                    recordingFrames = true;
                    waitTicks = b.measureTicks();
                    phase = 9;
                }
                case 9 -> {
                    recordingFrames = false;
                    BenchScene b = benchScenes.get(benchIndex);
                    recordBenchRow(mc, b);
                    benchIndex++;
                    waitTicks = 5;
                    phase = 7;
                }
                case 4 -> {
                    if (!cutawayApplied) {
                        cutawayApplied = true;
                        IntegratedServer server = mc.getSingleplayerServer();
                        if (server != null) {
                            server.execute(() -> {
                                ServerLevel level = server.getLevel(Level.OVERWORLD);
                                if (level == null) {
                                    return;
                                }
                                stripRoof(level, PALACE_ORIGIN, 96, 28, 96, 11);
                                stripRoof(level, SALON_ORIGIN, 48, 23, 56, 10);
                            });
                        }
                        shotIndex = 0;
                        waitTicks = 55;
                        phase = 5;
                    }
                }
                case 5 -> {
                    if (shotIndex >= cutawayShots.size()) {
                        finish(mc);
                        return;
                    }
                    Shot s = cutawayShots.get(shotIndex);
                    mc.options.fov().set(s.fov());
                    teleportCamera(mc, s.x(), s.y(), s.z(), s.tx(), s.ty(), s.tz(), s.dayTime());
                    waitTicks = 30;
                    phase = 6;
                }
                case 6 -> {
                    Shot s = cutawayShots.get(shotIndex);
                    capture(mc, s.filename());
                    shotIndex++;
                    waitTicks = 4;
                    phase = 5;
                }
                default -> finish(mc);
            }
        } catch (Exception e) {
            LOGGER.error("InteriorExpansionQaClient failure in phase {}", phase, e);
            report.put("error", e.toString());
            finish(mc);
        }
    }

    private void configureLevel(IntegratedServer server, ServerLevel level) {
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.setWeatherParameters(1_000_000, 0, false, false);
        level.setDayTime(6000L);
    }

    private void buildFurnitureGalleryWorld(IntegratedServer server) {
        ServerLevel level = server.getLevel(Level.OVERWORLD);
        if (level == null) {
            return;
        }
        configureLevel(server, level);
        // Build a clean luxury marble showcase floor & backdrop wall for all furniture items
        for (int x = -4; x <= 76; x++) {
            for (int z = -4; z <= 48; z++) {
                boolean border = (x == -4 || x == 76 || z == -4 || z == 48);
                level.setBlock(new BlockPos(x, FLOOR_Y, z),
                        border ? Blocks.POLISHED_DEEPSLATE.defaultBlockState()
                                : ((x + z) % 2 == 0 ? Blocks.CALCITE.defaultBlockState()
                                : Blocks.SMOOTH_QUARTZ.defaultBlockState()),
                        Block.UPDATE_ALL);
            }
        }
        // Back display wall at z = 44
        for (int x = -4; x <= 76; x++) {
            for (int y = 1; y <= 7; y++) {
                level.setBlock(new BlockPos(x, FLOOR_Y + y, 44),
                        y == 1 ? Blocks.POLISHED_DEEPSLATE.defaultBlockState()
                                : y == 7 ? Blocks.GOLD_BLOCK.defaultBlockState()
                                : Blocks.SMOOTH_QUARTZ.defaultBlockState(),
                        Block.UPDATE_ALL);
            }
        }
        int col = 0;
        int row = 0;
        for (String key : GrandAssemblyCatalog.FURNITURE_KEYS) {
            GrandFurnitureBlock block = MinigameBlocks.furnitureBlock(key);
            if (block == null) {
                continue;
            }
            int bx = 2 + col * 7;
            int bz = 4 + row * 8;
            BlockPos root = new BlockPos(bx, FLOOR_Y + 1, bz);
            level.setBlock(root, block.stateFor(Direction.NORTH, block.spec().rootPart()), Block.UPDATE_ALL);
            block.placeSecondaryParts(level, root, Direction.NORTH);
            col++;
            if (col >= 10) {
                col = 0;
                row++;
            }
        }
        LOGGER.info("Placed {} Grand furniture assemblies in live Minecraft gallery",
                GrandAssemblyCatalog.FURNITURE_KEYS.size());
    }

    private void buildGalleryShots() {
        double py = FLOOR_Y;
        roofIntactShots = List.of(
                new Shot("gallery_overview_day.png", 36.0, py + 18.0, -10.0, 36.0, py + 2.0, 22.0, 6000L, 65),
                new Shot("gallery_overview_night.png", 36.0, py + 18.0, -10.0, 36.0, py + 2.0, 22.0, 18000L, 65),
                new Shot("gallery_row1_closeup.png", 34.0, py + 5.5, -3.5, 34.0, py + 2.0, 5.0, 6000L, 70),
                new Shot("gallery_row2_closeup.png", 34.0, py + 5.5, 4.5, 34.0, py + 2.0, 13.0, 6000L, 70),
                new Shot("gallery_row3_closeup.png", 34.0, py + 5.5, 12.5, 34.0, py + 2.0, 21.0, 18000L, 70),
                new Shot("gallery_row4_closeup.png", 34.0, py + 5.5, 20.5, 34.0, py + 2.0, 29.0, 18000L, 70)
        );
    }

    private void buildVenueShotsAndBenchmarks() {
        double py = FLOOR_Y;
        double sx = SALON_ORIGIN.getX();
        roofIntactShots = List.of(
                // --- GRAND ROYALE PALACE (Player eye-level, corners, zones, day & night) ---
                new Shot("palace_entry_player.png", 48.5, py + 2.65, 10.5, 48.5, py + 3.2, 41.0, 6000L, 80),
                new Shot("palace_lobby_reception.png", 33.5, py + 4.2, 12.0, 50.0, py + 2.2, 20.0, 6000L, 80),
                new Shot("palace_waiting_west.png", 28.5, py + 4.2, 22.5, 13.0, py + 2.0, 14.0, 6000L, 82),
                new Shot("palace_waiting_east.png", 66.5, py + 4.2, 22.5, 82.0, py + 2.0, 14.0, 6000L, 82),
                new Shot("palace_plaza_fountain.png", 35.5, py + 5.0, 28.5, 48.5, py + 4.8, 41.5, 6000L, 80),
                new Shot("palace_plaza_night.png", 35.5, py + 5.0, 28.5, 48.5, py + 4.8, 41.5, 18000L, 80),
                new Shot("palace_fast_games.png", 29.0, py + 5.0, 27.5, 15.0, py + 1.8, 35.5, 6000L, 82),
                new Shot("palace_card_games.png", 29.0, py + 5.0, 45.5, 15.0, py + 1.8, 53.0, 6000L, 82),
                new Shot("palace_poker_vip.png", 29.0, py + 5.0, 63.5, 15.0, py + 1.8, 71.0, 18000L, 82),
                new Shot("palace_slots_gallery.png", 66.5, py + 5.0, 27.5, 80.0, py + 2.0, 35.0, 18000L, 82),
                new Shot("palace_specials_hall.png", 66.5, py + 5.0, 45.5, 80.0, py + 2.0, 53.0, 18000L, 82),
                new Shot("palace_roulette_vip.png", 66.5, py + 5.0, 63.5, 80.0, py + 1.8, 71.0, 18000L, 82),
                new Shot("palace_bar_lounge.png", 48.5, py + 4.0, 57.5, 48.5, py + 2.6, 73.0, 6000L, 80),
                new Shot("palace_bar_lounge_night.png", 48.5, py + 4.0, 57.5, 48.5, py + 2.6, 73.0, 18000L, 80),
                new Shot("palace_corridor_west.png", 33.0, py + 2.8, 26.0, 33.0, py + 2.8, 72.0, 6000L, 80),
                new Shot("palace_vip_vault.png", 80.5, py + 3.2, 81.5, 86.5, py + 2.0, 88.0, 18000L, 80),

                // --- SALON ROYALE (Player eye-level, corners, zones, day & night) ---
                new Shot("salon_entry_player.png", sx + 24.5, py + 2.65, 8.5, sx + 24.5, py + 3.2, 28.0, 6000L, 80),
                new Shot("salon_lobby_reception.png", sx + 23.0, py + 3.8, 15.0, sx + 10.0, py + 2.0, 11.5, 6000L, 80),
                new Shot("salon_waiting_east.png", sx + 29.5, py + 3.8, 15.5, sx + 40.0, py + 2.0, 11.0, 6000L, 80),
                new Shot("salon_cards_west.png", sx + 14.5, py + 4.2, 18.5, sx + 7.5, py + 1.8, 34.0, 6000L, 82),
                new Shot("salon_slots_specials.png", sx + 33.0, py + 4.2, 18.5, sx + 40.0, py + 1.8, 35.0, 18000L, 82),
                new Shot("salon_bar_lounge.png", sx + 24.5, py + 3.8, 37.5, sx + 24.5, py + 2.2, 49.0, 6000L, 80),
                new Shot("salon_bar_vip_night.png", sx + 18.0, py + 4.2, 37.5, sx + 33.0, py + 2.0, 48.5, 18000L, 82)
        );
        cutawayShots = List.of(
                new Shot("palace_topdown_cutaway.png", 48.0, py + 94.0, 47.5, 48.0, py + 1.0, 48.0, 6000L, 65),
                new Shot("palace_isometric_cutaway.png", -16.0, py + 58.0, -16.0, 48.0, py + 2.0, 50.0, 6000L, 60),
                new Shot("salon_topdown_cutaway.png", sx + 24.0, py + 58.0, 27.5, sx + 24.0, py + 1.0, 28.0, 6000L, 65),
                new Shot("salon_isometric_cutaway.png", sx - 14.0, py + 38.0, -14.0, sx + 24.0, py + 2.0, 29.0, 6000L, 60)
        );
        benchScenes = List.of(
                new BenchScene("palace_plaza_center", 48.5, py + 4.0, 15.0, 48.5, py + 4.0, 55.0, 6000L, 80, 70),
                new BenchScene("palace_bar_wings", 48.5, py + 4.2, 57.5, 48.5, py + 2.6, 73.0, 18000L, 80, 70),
                new BenchScene("salon_plaza_center", sx + 24.5, py + 3.5, 9.5, sx + 24.5, py + 3.5, 36.0, 6000L, 80, 70)
        );
    }

    private void recordBenchRow(Minecraft mc, BenchScene b) {
        List<Double> sorted = new ArrayList<>(frameTimesMs);
        Collections.sort(sorted);
        int n = sorted.size();
        double avgMs = n > 0 ? sorted.stream().mapToDouble(Double::doubleValue).average().orElse(0.0) : 0.0;
        double p50 = percentile(sorted, 0.50);
        double p95 = percentile(sorted, 0.95);
        double p99 = percentile(sorted, 0.99);
        double avgFps = avgMs > 0.0 ? 1000.0 / avgMs : 0.0;
        // 1% low FPS = 1000 / average of worst 1% frametimes
        int worstCount = Math.max(1, (int) Math.ceil(n * 0.01));
        double worstAvgMs = n > 0
                ? sorted.subList(Math.max(0, n - worstCount), n).stream().mapToDouble(Double::doubleValue).average().orElse(avgMs)
                : 0.0;
        double onePctLowFps = worstAvgMs > 0.0 ? 1000.0 / worstAvgMs : 0.0;

        Runtime rt = Runtime.getRuntime();
        double heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0);

        int entityCount = 0;
        int beCount = 0;
        double mspt = 0.0;
        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            mspt = server.getCurrentSmoothedTickTime();
            ServerLevel level = server.getLevel(Level.OVERWORLD);
            if (level != null) {
                for (var ignored : level.getAllEntities()) {
                    entityCount++;
                }
                int centerCx = ((int) b.x()) >> 4;
                int centerCz = ((int) b.z()) >> 4;
                for (int cx = centerCx - 6; cx <= centerCx + 6; cx++) {
                    for (int cz = centerCz - 6; cz <= centerCz + 6; cz++) {
                        if (level.hasChunk(cx, cz)) {
                            beCount += level.getChunk(cx, cz).getBlockEntities().size();
                        }
                    }
                }
            }
        }

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("scene", b.name());
        row.put("framebuffer", mc.getMainRenderTarget().width + "x" + mc.getMainRenderTarget().height);
        row.put("frames_sampled", n);
        row.put("avg_fps", round2(avgFps));
        row.put("one_percent_low_fps", round2(onePctLowFps));
        row.put("avg_frame_ms", round2(avgMs));
        row.put("p50_ms", round2(p50));
        row.put("p95_ms", round2(p95));
        row.put("p99_ms", round2(p99));
        row.put("jvm_heap_used_mb", round2(heapUsedMb));
        row.put("loaded_entities", entityCount);
        row.put("loaded_block_entities", beCount);
        row.put("server_mspt", round2(mspt));
        benchRows.add(row);
        LOGGER.info("Bench {}: {} frames | avg {} FPS | 1% low {} FPS | p95 {} ms | p99 {} ms | BE={} | Ent={} | MSPT={}",
                b.name(), n, round2(avgFps), round2(onePctLowFps), round2(p95), round2(p99),
                beCount, entityCount, round2(mspt));
    }

    private static double percentile(List<Double> sorted, double q) {
        if (sorted.isEmpty()) {
            return 0.0;
        }
        int idx = Math.min(sorted.size() - 1, Math.max(0, (int) Math.floor(q * (sorted.size() - 1))));
        return sorted.get(idx);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static void stripRoof(ServerLevel level, BlockPos origin, int sizeX, int sizeY, int sizeZ, int minY) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE;
        for (int y = sizeY - 1; y >= minY; y--) {
            for (int z = 0; z < sizeZ; z++) {
                for (int x = 0; x < sizeX; x++) {
                    m.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (!level.getBlockState(m).isAir()) {
                        level.setBlock(m, Blocks.AIR.defaultBlockState(), flags);
                    }
                }
            }
        }
    }

    private void teleportCamera(Minecraft mc, double x, double y, double z,
                                double tx, double ty, double tz, long dayTime) {
        double dx = tx - x;
        double dy = ty - y;
        double dz = tz - z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
        float pitch = (float) Math.max(-89.5, Math.min(89.5, Math.toDegrees(-Math.atan2(dy, Math.max(1e-4, horiz)))));

        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                ServerLevel level = server.getLevel(Level.OVERWORLD);
                if (level != null) {
                    level.setDayTime(dayTime);
                    for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                        sp.setGameMode(GameType.SPECTATOR);
                        sp.teleportTo(level, x, y, z, yaw, pitch);
                    }
                }
            });
        }
        if (mc.player != null) {
            mc.player.setPos(x, y, z);
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.setYHeadRot(yaw);
        }
    }

    private void capture(Minecraft mc, String filename) {
        try {
            Files.createDirectories(outDir);
            Path dest = outDir.resolve(filename);
            try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                img.writeToFile(dest);
            }
            screenshots.add(filename);
            LOGGER.info("Captured screenshot: {}", dest.toAbsolutePath());
        } catch (Exception e) {
            LOGGER.error("Failed capturing {}", filename, e);
        }
    }

    private void launchDisposableFlatWorld(Minecraft mc) {
        String worldName = "cobbleroyale_interior_qa_" + System.currentTimeMillis();
        LevelSettings settings = new LevelSettings(
                worldName, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        WorldOptions worldOptions = new WorldOptions(20261209L, false, false);
        mc.createWorldOpenFlows().createFreshLevel(
                worldName, settings, worldOptions,
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                mc.screen);
    }

    private void finish(Minecraft mc) {
        if (done) {
            return;
        }
        done = true;
        try {
            Files.createDirectories(outDir);
            Files.createDirectories(perfDir);
            report.put("screenshots", screenshots);
            report.put("benchmarks", benchRows);
            String json = new GsonBuilder().setPrettyPrinting().create().toJson(report) + "\n";
            Files.writeString(outDir.resolve("interior_qa_report.json"), json);
            if (!benchRows.isEmpty()) {
                Files.writeString(perfDir.resolve("client_perf.json"), json);
            }
            LOGGER.info("InteriorExpansionQaClient finished: {} screenshots, {} bench scenes",
                    screenshots.size(), benchRows.size());
        } catch (Exception e) {
            LOGGER.error("Failed writing report", e);
        }
        mc.stop();
        Thread exitWatch = new Thread(() -> {
            try {
                Thread.sleep(2500L);
            } catch (InterruptedException ignored) {}
            Runtime.getRuntime().halt(0);
        }, "InteriorQA-Exit");
        exitWatch.setDaemon(true);
        exitWatch.start();
    }
}
