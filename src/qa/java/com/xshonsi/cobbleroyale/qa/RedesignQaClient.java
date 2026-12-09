package com.xshonsi.cobbleroyale.qa;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.NativeImage;
import com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Dev-only RTX 5060 Architectural Redesign QA Client (`-PqaMode=redesign`).
 * Places both redesigned casinos via GrandStructurePlacer in a disposable superflat world,
 * verifies 100% of anchors, captures exterior, interior walkthrough, top-down cutaway,
 * and isometric cutaway screenshots directly comparable to the V4.3 architectural sketches.
 * NEVER included in release JARs.
 */
final class RedesignQaClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("CobbleRoyaleRedesignQA");
    private static final int FLOOR_Y = -60;
    private static final BlockPos PALACE_ORIGIN = new BlockPos(0, FLOOR_Y, 0);
    private static final BlockPos SALON_ORIGIN = new BlockPos(128, FLOOR_Y, 0);

    private record Shot(String filename, double x, double y, double z,
                        double tx, double ty, double tz, long dayTime, int fov) {}

    private final Path outDir = Path.of(System.getProperty("cobbleroyale.qa.out", "docs/evidence/v43-redesign"));
    private final Map<String, Object> report = new LinkedHashMap<>();
    private final List<String> screenshots = new ArrayList<>();

    private boolean worldStarted;
    private boolean done;
    private int phase;
    private int waitTicks;
    private int shotIndex;
    private boolean cutawayApplied;
    private List<Shot> roofIntactShots = List.of();
    private List<Shot> cutawayShots = List.of();

    void initialize() {
        LOGGER.info("Casinomon Royale Architectural Redesign QA Client initialized -> {}", outDir.toAbsolutePath());
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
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
                        LOGGER.info("TitleScreen ready — launching disposable flat world for architectural capture");
                        mc.options.fullscreen().set(false);
                        mc.options.enableVsync().set(false);
                        mc.options.framerateLimit().set(240);
                        mc.options.onboardAccessibility = false;
                        mc.smartCull = false;
                        mc.getWindow().setWindowed(1920, 1080);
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
                    mc.options.renderDistance().set(16);
                    mc.options.simulationDistance().set(12);
                    mc.options.fov().set(75);
                    mc.options.gamma().set(1.0);
                    mc.mouseHandler.releaseMouse();

                    report.put("minecraft_version", "1.21.1");
                    report.put("renderer", com.mojang.blaze3d.systems.RenderSystem.getBackendDescription());
                    report.put("framebuffer", mc.getMainRenderTarget().width + "x" + mc.getMainRenderTarget().height);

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

                        GrandStructurePlacer.clearTransientStateForTests();
                        var palaceRes = GrandStructurePlacer.place(level, PALACE_ORIGIN, "grand_royale_palace",
                                GrandStructurePlacer.ConfirmationActor.forPlayer(UUID.randomUUID()),
                                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
                        var salonRes = GrandStructurePlacer.place(level, SALON_ORIGIN, "salon_royale",
                                GrandStructurePlacer.ConfirmationActor.forPlayer(UUID.randomUUID()),
                                GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);

                        report.put("palace_place_success", palaceRes.success());
                        report.put("palace_anchors_verified", palaceRes.anchorsVerified());
                        report.put("palace_expected_anchors", GrandStructureCatalog.byId("grand_royale_palace").placements().size());
                        report.put("salon_place_success", salonRes.success());
                        report.put("salon_anchors_verified", salonRes.anchorsVerified());
                        report.put("salon_expected_anchors", GrandStructureCatalog.byId("salon_royale").placements().size());
                        LOGGER.info("Placed Palace ({}/{}) and Salon ({}/{})",
                                palaceRes.anchorsVerified(), GrandStructureCatalog.byId("grand_royale_palace").placements().size(),
                                salonRes.anchorsVerified(), GrandStructureCatalog.byId("salon_royale").placements().size());
                    });

                    buildShotLists();
                    shotIndex = 0;
                    waitTicks = 60;
                    phase = 2;
                }
                case 2 -> {
                    // Position camera for current roof-intact shot
                    if (shotIndex >= roofIntactShots.size()) {
                        phase = 4;
                        return;
                    }
                    Shot s = roofIntactShots.get(shotIndex);
                    mc.options.fov().set(s.fov());
                    teleportCamera(mc, s);
                    waitTicks = 28;
                    phase = 3;
                }
                case 3 -> {
                    Shot s = roofIntactShots.get(shotIndex);
                    capture(mc, s.filename());
                    shotIndex++;
                    waitTicks = 6;
                    phase = 2;
                }
                case 4 -> {
                    // Strip roofs in disposable world for true top-down & isometric architectural cutaway views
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
                                LOGGER.info("Applied architectural roof cutaway in disposable world for plan/isometric captures");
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
                    teleportCamera(mc, s);
                    waitTicks = 32;
                    phase = 6;
                }
                case 6 -> {
                    Shot s = cutawayShots.get(shotIndex);
                    capture(mc, s.filename());
                    shotIndex++;
                    waitTicks = 6;
                    phase = 5;
                }
                default -> finish(mc);
            }
        } catch (Exception e) {
            LOGGER.error("Redesign QA failure in phase {}", phase, e);
            report.put("error", e.toString());
            finish(mc);
        }
    }

    private void buildShotLists() {
        double py = FLOOR_Y;
        double sx = SALON_ORIGIN.getX();
        roofIntactShots = List.of(
                // --- GRAND ROYALE PALACE (Roof Intact) ---
                new Shot("palace_exterior_front.png", 48.5, py + 15.0, -34.0, 48.5, py + 10.0, 12.0, 6000L, 65),
                new Shot("palace_exterior_isometric.png", -20.0, py + 42.0, -24.0, 48.5, py + 8.0, 46.0, 6000L, 62),
                new Shot("palace_interior_lobby_plaza.png", 48.5, py + 4.0, 11.5, 48.5, py + 4.5, 44.0, 6000L, 82),
                new Shot("palace_interior_plaza_fountain.png", 37.5, py + 5.5, 29.5, 48.5, py + 5.0, 42.0, 6000L, 80),
                new Shot("palace_interior_bar_lounge.png", 48.5, py + 4.2, 57.5, 48.5, py + 2.8, 72.0, 16000L, 80),
                new Shot("palace_zone_poker_cards.png", 29.0, py + 6.0, 62.5, 16.0, py + 1.8, 70.0, 16000L, 82),
                new Shot("palace_zone_slots_roulette.png", 66.5, py + 5.5, 27.5, 80.0, py + 2.0, 35.5, 16000L, 82),
                new Shot("palace_zone_roulette_hall.png", 66.5, py + 5.5, 63.0, 80.0, py + 1.8, 71.0, 16000L, 82),
                new Shot("palace_zone_fast_games.png", 29.0, py + 5.5, 27.5, 16.0, py + 2.0, 35.5, 6000L, 82),

                // --- SALON ROYALE (Roof Intact) ---
                new Shot("salon_exterior_front.png", sx + 24.5, py + 11.0, -24.0, sx + 24.5, py + 8.0, 10.0, 6000L, 65),
                new Shot("salon_exterior_isometric.png", sx - 16.0, py + 28.0, -18.0, sx + 24.5, py + 7.0, 28.0, 6000L, 62),
                new Shot("salon_interior_entrance_plaza.png", sx + 24.5, py + 3.5, 9.5, sx + 24.5, py + 3.8, 30.0, 6000L, 82),
                new Shot("salon_interior_bar_vip.png", sx + 17.5, py + 4.5, 36.5, sx + 30.0, py + 2.2, 48.0, 16000L, 82)
        );
        cutawayShots = List.of(
                new Shot("palace_topdown_cutaway.png", 48.0, py + 94.0, 47.5, 48.0, py + 1.0, 48.0, 6000L, 65),
                new Shot("palace_isometric_cutaway.png", -16.0, py + 58.0, -16.0, 48.0, py + 2.0, 50.0, 6000L, 60),
                new Shot("salon_topdown_cutaway.png", sx + 24.0, py + 58.0, 27.5, sx + 24.0, py + 1.0, 28.0, 6000L, 65),
                new Shot("salon_isometric_cutaway.png", sx - 14.0, py + 38.0, -14.0, sx + 24.0, py + 2.0, 29.0, 6000L, 60)
        );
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

    private void teleportCamera(Minecraft mc, Shot s) {
        double dx = s.tx() - s.x();
        double dy = s.ty() - s.y();
        double dz = s.tz() - s.z();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
        float pitch = (float) Math.max(-89.5, Math.min(89.5, Math.toDegrees(-Math.atan2(dy, Math.max(1e-4, horiz)))));

        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                ServerLevel level = server.getLevel(Level.OVERWORLD);
                if (level != null) {
                    level.setDayTime(s.dayTime());
                    for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                        sp.setGameMode(GameType.SPECTATOR);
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

    private void capture(Minecraft mc, String filename) {
        try {
            Files.createDirectories(outDir);
            Path dest = outDir.resolve(filename);
            try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                img.writeToFile(dest);
            }
            screenshots.add(filename);
            LOGGER.info("Captured redesign screenshot: {}", dest.toAbsolutePath());
        } catch (Exception e) {
            LOGGER.error("Failed capturing {}", filename, e);
        }
    }

    private void launchDisposableFlatWorld(Minecraft mc) {
        String worldName = "cobbleroyale_redesign_qa_" + System.currentTimeMillis();
        LevelSettings settings = new LevelSettings(
                worldName, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        WorldOptions worldOptions = new WorldOptions(20260403L, false, false);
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
            report.put("screenshots", screenshots);
            Files.writeString(outDir.resolve("redesign_client_qa_v43.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(report) + "\n");
            LOGGER.info("Redesign QA finished with {} screenshots -> {}", screenshots.size(), outDir.toAbsolutePath());
        } catch (Exception e) {
            LOGGER.error("Failed writing redesign report", e);
        }
        mc.stop();
    }
}
