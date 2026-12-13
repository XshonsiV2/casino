package com.xshonsi.cobbleroyale.qa;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.NativeImage;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.CasinoDecorBlock;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
import java.util.Map;

/**
 * Dev-only RTX 5060 Phase 7 Art Showcase QA Client (`-PqaMode=art_showcase`).
 * Captures identical-camera BEFORE and AFTER galleries of:
 * - All 17 Grand game models (grouped into 3 clean studio rows)
 * - All 14 Grand furniture families + 6 Art Deco decor blocks
 * - All 5 Compact classic variants
 * - All 17 live interactive game UI screens (5 Classic + 12 Grand)
 * - Real GPU frametime (avg / p95 / p99 / 1% low FPS) and memory metrics.
 * NEVER included in release JARs.
 */
final class ArtShowcaseQaClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("CobbleRoyaleArtQA");
    private static final int FLOOR_Y = -60;

    private record CameraShot(String file, double x, double y, double z,
                              double tx, double ty, double tz, long dayTime, int fov) {}

    private static final List<String> ROW_CLASSICS = List.of(
            "slots", "blackjack", "european_roulette", "american_roulette", "poker"
    );
    private static final List<String> ROW_FAST = List.of(
            "coin_flip", "hilo", "chuck_a_luck", "red_dog", "fan_tan", "andar_bahar"
    );
    private static final List<String> ROW_ARCADE_VIP = List.of(
            "boule", "stud", "mines", "limbo", "crash", "omaha"
    );
    private static final List<String> ROW_FURNITURE = List.of(
            "royale_reception", "royale_settee", "royale_vitrine", "royale_column",
            "royale_chandelier", "royale_floor_lamp", "royale_carpet", "royale_screen",
            "royale_table_perch", "royale_automaton_grand", "royale_sign_royale",
            "royale_sign_classic", "royale_sign_cards", "royale_sign_mechanisms"
    );


    private final boolean captureRules = "casino_rules".equals(System.getProperty("cobbleroyale.qa.mode"));
    private boolean rulesOpened;

    private final Path outDir = Path.of(System.getProperty("cobbleroyale.qa.out", "docs/evidence/v43-phase7/before"));
    private final int winWidth = Integer.getInteger("cobbleroyale.qa.width", 1920);
    private final int winHeight = Integer.getInteger("cobbleroyale.qa.height", 1080);
    private final int guiScale = Integer.getInteger("cobbleroyale.qa.scale", 2);
    private final Map<String, BlockPos> gameRoots = new LinkedHashMap<>();
    private final Map<String, Object> summary = new LinkedHashMap<>();
    private final List<String> screenshots = new ArrayList<>();
    private final List<Double> frameTimesMs = new ArrayList<>();

    private List<CameraShot> worldShots = List.of();
    private List<String> uiOrder = List.of();
    private boolean launched;
    private boolean done;
    private boolean recordingFrames;
    private long lastFrameNs;
    private int phase;
    private int waitTicks;
    private int shotIdx;
    private int uiIdx;

    void initialize() {
        LOGGER.info("Phase 7 Art Showcase QA Client initialized -> {} ({}x{}, scale={})",
                outDir.toAbsolutePath(), winWidth, winHeight, guiScale);
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        WorldRenderEvents.END.register(ctx -> {
            long now = System.nanoTime();
            if (recordingFrames && lastFrameNs != 0L) {
                double dt = (now - lastFrameNs) / 1_000_000.0;
                if (dt > 0.05 && dt < 2000.0) {
                    frameTimesMs.add(dt);
                }
            }
            lastFrameNs = now;
        });
    }

    private void onTick(Minecraft mc) {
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
                    if (!launched && mc.getOverlay() == null && mc.level == null && mc.screen != null) {
                        launched = true;
                        mc.options.fullscreen().set(false);
                        mc.options.enableVsync().set(false);
                        mc.options.framerateLimit().set(240);
                        mc.options.onboardAccessibility = false;
                        mc.options.renderDistance().set(12);
                        mc.options.guiScale().set(guiScale);
                        mc.smartCull = false;
                        mc.getWindow().setWindowed(winWidth, winHeight);
                        launchFlatWorld(mc);
                        waitTicks = 55;
                        phase = 1;
                    }
                }
                case 1 -> {
                    IntegratedServer server = mc.getSingleplayerServer();
                    if (mc.level == null || mc.player == null || server == null) {
                        waitTicks = 10;
                        return;
                    }
                    mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    mc.getToasts().clear();
                    mc.options.hideGui = true;
                    mc.options.gamma().set(1.0);
                    mc.mouseHandler.releaseMouse();

                    summary.put("minecraft_version", "1.21.1");
                    summary.put("renderer", com.mojang.blaze3d.systems.RenderSystem.getBackendDescription());
                    summary.put("framebuffer", mc.getMainRenderTarget().width + "x" + mc.getMainRenderTarget().height);
                    summary.put("gui_scale", guiScale);

                    server.execute(() -> {
                        ServerLevel level = server.getLevel(Level.OVERWORLD);
                        if (level == null) {
                            return;
                        }
                        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
                        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
                        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
                        level.setWeatherParameters(1_000_000, 0, false, false);
                        level.setDayTime(6000L);
                        buildStudioStage(level);
                    });

                    buildCameraShots();
                    uiOrder = new ArrayList<>();
                    uiOrder.addAll(ROW_CLASSICS);
                    uiOrder.addAll(ROW_FAST);
                    uiOrder.addAll(ROW_ARCADE_VIP);
                    shotIdx = 0;
                    waitTicks = 55;
                    if (captureRules) {
                        mc.options.hideGui = false;
                        phase = 4;
                    } else {
                        phase = 2;
                    }
                }
                case 2 -> {
                    if (shotIdx >= worldShots.size()) {
                        recordingFrames = false;
                        uiIdx = 0;
                        mc.options.hideGui = false;
                        phase = 4;
                        return;
                    }
                    recordingFrames = true;
                    CameraShot s = worldShots.get(shotIdx);
                    mc.options.fov().set(s.fov());
                    teleportCamera(mc, s, GameType.SPECTATOR);
                    waitTicks = 24;
                    phase = 3;
                }
                case 3 -> {
                    CameraShot s = worldShots.get(shotIdx);
                    capture(mc, s.file());
                    shotIdx++;
                    waitTicks = 4;
                    phase = 2;
                }
                case 4 -> {
                    // Open each of the 17 game UIs in live Survival/Creative interaction
                    if (uiIdx >= uiOrder.size()) {
                        mc.setScreen(null);
                        finish(mc);
                        return;
                    }
                    String key = uiOrder.get(uiIdx);
                    BlockPos root = gameRoots.get(key);
                    mc.setScreen(null);
                    IntegratedServer server = mc.getSingleplayerServer();
                    if (server != null && root != null) {
                        server.execute(() -> {
                            ServerLevel level = server.getLevel(Level.OVERWORLD);
                            if (level == null) {
                                return;
                            }
                            level.setDayTime(15000L);
                            for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                                if (uiIdx == 0) {
                                    net.minecraft.nbt.CompoundTag tag = sp.saveWithoutId(new net.minecraft.nbt.CompoundTag());
                                    tag.putString("CobbleDollars", "10000");
                                    sp.load(tag);
                                }
                                sp.setGameMode(GameType.CREATIVE);
                                sp.teleportTo(level, root.getX() + 0.5, FLOOR_Y + 1.0, root.getZ() - 3.0, 0.0F, 12.0F);
                                var be = level.getBlockEntity(root);
                                if (be instanceof CasinoBlockEntity classic) {
                                    classic.interact(sp);
                                } else if (be instanceof MinigameBlockEntity mini) {
                                    mini.interact(sp, 0);
                                }
                            }
                        });
                    }
                    waitTicks = 18;
                    phase = 5;
                }
                case 5 -> {
                    String key = uiOrder.get(uiIdx);
                    mc.getToasts().clear();
                    if (captureRules && !rulesOpened) {
                        if (mc.screen == null || !mc.screen.keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_F1, 0, 0)) {
                            throw new IllegalStateException("Could not open rules for " + key);
                        }
                        rulesOpened = true;
                        waitTicks = 5;
                        return;
                    }
                    capture(mc, (captureRules ? "rules_" : "ui_") + key + ".png");
                    rulesOpened = false;
                    mc.setScreen(null);
                    uiIdx++;
                    waitTicks = 6;
                    phase = 4;
                }
                default -> finish(mc);
            }
        } catch (Throwable t) {
            LOGGER.error("Art Showcase QA error in phase {}", phase, t);
            summary.put("error", t.toString());
            finish(mc);
        }
    }

    private void buildStudioStage(ServerLevel level) {
        // Clean dark-slate & quartz museum studio floor with warm recessed lighting
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        for (int x = -8; x <= 78; x++) {
            for (int z = -12; z <= 68; z++) {
                m.set(x, FLOOR_Y, z);
                boolean border = (x % 10 == 0 || z % 14 == 0);
                BlockState floor = border
                        ? Blocks.POLISHED_DEEPSLATE.defaultBlockState()
                        : ((x + z) % 2 == 0 ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : Blocks.CALCITE.defaultBlockState());
                level.setBlock(m, floor, flags);
                if (x % 8 == 4 && z % 14 == 7) {
                    level.setBlock(m, Blocks.OCHRE_FROGLIGHT.defaultBlockState(), flags);
                }
            }
        }
        // Subtle museum backdrop wall at z=66 so models read cleanly against luxury architecture
        for (int x = -8; x <= 78; x++) {
            for (int y = 1; y <= 8; y++) {
                m.set(x, FLOOR_Y + y, 66);
                level.setBlock(m, y == 1 ? Blocks.POLISHED_DEEPSLATE.defaultBlockState()
                        : (y == 8 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()), flags);
            }
        }

        // Row 1 (z = 4): 5 Classics Grand (slots, blackjack, euro roulette, us roulette, poker)
        placeGrandRow(level, ROW_CLASSICS, 4, 11, flags);
        // Row 2 (z = 18): 6 Fast & Card Games
        placeGrandRow(level, ROW_FAST, 18, 10, flags);
        // Row 3 (z = 32): 6 Arcade & VIP Games
        placeGrandRow(level, ROW_ARCADE_VIP, 32, 11, flags);
        // Row 4 (z = 48): All 14 Grand Furniture Families + 6 Art Deco Decor blocks
        placeGrandRow(level, ROW_FURNITURE, 48, 5, flags);
        int dx = 4;
        for (CasinoDecorBlock.DecorKind kind : CasinoDecorBlock.DecorKind.values()) {
            BlockPos pos = new BlockPos(dx, FLOOR_Y + 1, 56);
            level.setBlock(pos, CasinoBlocks.decor(kind).defaultBlockState().setValue(CasinoDecorBlock.FACING, Direction.NORTH), flags);
            dx += 3;
        }
        // Row 5 (z = -6): 5 Compact Classic Variants
        int cx = 14;
        for (GameKind kind : GameKind.values()) {
            BlockPos pos = new BlockPos(cx, FLOOR_Y + 1, -6);
            level.setBlock(pos, CasinoBlocks.block(kind).defaultBlockState(), flags);
            cx += 4;
        }
        summary.put("grand_games_placed", gameRoots.size());
    }

    private void placeGrandRow(ServerLevel level, List<String> keys, int z, int stride, int flags) {
        int x = 4;
        for (String key : keys) {
            GrandAssemblySpec spec = GrandAssemblyCatalog.byKey(key);
            int yOff = "royale_chandelier".equals(key) ? 5 : 1;
            BlockPos root = new BlockPos(x, FLOOR_Y + yOff, z);
            if ("royale_chandelier".equals(key)) {
                // Support beam for hanging chandelier
                level.setBlock(root.above(1), Blocks.CHAIN.defaultBlockState(), flags);
                level.setBlock(root.above(2), Blocks.SMOOTH_QUARTZ.defaultBlockState(), flags);
            }
            Block block = resolveGrandBlock(key);
            if (block instanceof AbstractGrandMultiblock grand) {
                for (var part : spec.parts()) {
                    BlockPos p = root.offset(spec.offset(Direction.NORTH, part));
                    level.setBlock(p, grand.defaultBlockState()
                            .setValue(AbstractGrandMultiblock.FACING, Direction.NORTH)
                            .setValue(grand.partProperty(), part), flags);
                }
                if (!key.startsWith("royale_")) {
                    gameRoots.put(key, root);
                }
            }
            x += stride;
        }
    }

    private static Block resolveGrandBlock(String key) {
        GrandAssemblySpec spec = GrandAssemblyCatalog.byKey(key);
        return BuiltInRegistries.BLOCK.get(CobbleRoyale.id(spec.blockId()));
    }

    private void buildCameraShots() {
        double y = FLOOR_Y;
        worldShots = List.of(
                new CameraShot("01_games_classics_1_5.png", 26.0, y + 7.5, -10.0, 26.0, y + 1.8, 4.0, 6000L, 62),
                new CameraShot("02_games_fast_6_11.png", 29.0, y + 8.0, 4.0, 29.0, y + 1.8, 18.0, 6000L, 64),
                new CameraShot("03_games_arcade_vip_12_17.png", 31.0, y + 9.0, 17.5, 31.0, y + 2.2, 32.0, 6000L, 66),
                new CameraShot("04_furniture_14_families.png", 36.0, y + 8.5, 33.0, 36.0, y + 2.2, 50.0, 6000L, 68),
                new CameraShot("05_compact_5_variants.png", 22.0, y + 4.2, -13.5, 22.0, y + 1.4, -6.0, 6000L, 55),
                new CameraShot("06_studio_night_overview.png", -6.0, y + 24.0, -14.0, 34.0, y + 1.5, 28.0, 18000L, 62)
        );
    }

    private void teleportCamera(Minecraft mc, CameraShot s, GameType mode) {
        double dx = s.tx() - s.x();
        double dy = s.ty() - s.y();
        double dz = s.tz() - s.z();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.max(-89.5, Math.min(89.5, Math.toDegrees(-Math.atan2(dy, Math.max(1e-4, horiz)))));
        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                ServerLevel level = server.getLevel(Level.OVERWORLD);
                if (level != null) {
                    level.setDayTime(s.dayTime());
                    for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                        sp.setGameMode(mode);
                        sp.teleportTo(level, s.x(), s.y(), s.z(), yaw, pitch);
                    }
                }
            });
        }
        if (mc.player != null) {
            mc.player.setPos(s.x(), s.y(), s.z());
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.setYHeadRot(yaw);
        }
    }

    private void capture(Minecraft mc, String file) {
        try {
            Files.createDirectories(outDir);
            Path dest = outDir.resolve(file);
            try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                img.writeToFile(dest);
            }
            screenshots.add(file);
            LOGGER.info("Captured art showcase screenshot: {}", dest.toAbsolutePath());
        } catch (Exception e) {
            LOGGER.error("Failed capturing {}", file, e);
        }
    }

    private void launchFlatWorld(Minecraft mc) {
        String name = "cobbleroyale_art_qa_" + System.currentTimeMillis();
        LevelSettings settings = new LevelSettings(
                name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        WorldOptions opts = new WorldOptions(20260707L, false, false);
        mc.createWorldOpenFlows().createFreshLevel(
                name, settings, opts,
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
            if (!frameTimesMs.isEmpty()) {
                List<Double> sorted = new ArrayList<>(frameTimesMs);
                Collections.sort(sorted);
                double avg = sorted.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
                double p95 = sorted.get((int) Math.min(sorted.size() - 1, Math.floor(sorted.size() * 0.95)));
                double p99 = sorted.get((int) Math.min(sorted.size() - 1, Math.floor(sorted.size() * 0.99)));
                summary.put("frame_samples", sorted.size());
                summary.put("avg_frametime_ms", Math.round(avg * 100.0) / 100.0);
                summary.put("avg_fps", avg > 0 ? Math.round((1000.0 / avg) * 10.0) / 10.0 : 0.0);
                summary.put("p95_frametime_ms", Math.round(p95 * 100.0) / 100.0);
                summary.put("p99_frametime_ms", Math.round(p99 * 100.0) / 100.0);
                summary.put("fps_1pct_low", p99 > 0 ? Math.round((1000.0 / p99) * 10.0) / 10.0 : 0.0);
            }
            Runtime rt = Runtime.getRuntime();
            summary.put("heap_used_mb", (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L));
            summary.put("screenshots", screenshots);
            Files.writeString(outDir.resolve("art_showcase_metrics.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(summary) + "\n");
            LOGGER.info("Art Showcase QA finished: {} screenshots -> {}", screenshots.size(), outDir.toAbsolutePath());
        } catch (Exception e) {
            LOGGER.error("Failed writing art showcase metrics", e);
        }
        mc.stop();
    }
}
