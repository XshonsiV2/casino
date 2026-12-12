package com.xshonsi.cobbleroyale.qa;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.NativeImage;
import com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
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
public final class RedesignQaClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("CobbleRoyaleRedesignQA");
    private static final int FLOOR_Y = -60;
    private static final double STANDING_EYE_HEIGHT = 1.62;
    private static final BlockPos PALACE_ORIGIN = new BlockPos(0, FLOOR_Y, 0);
    private static final BlockPos SALON_ORIGIN = new BlockPos(128, FLOOR_Y, 0);

    private record Shot(String filename, double x, double y, double z,
                        double tx, double ty, double tz, long dayTime, int fov) {}

    private final Path outDir;
    private final boolean ironTail;

    RedesignQaClient() {
        this(Path.of(System.getProperty("cobbleroyale.qa.out", "docs/evidence/v43-redesign")),
                "iron_tail".equals(System.getProperty("cobbleroyale.qa.mode")));
    }

    private RedesignQaClient(Path outDir, boolean ironTail) {
        this.outDir = outDir;
        this.ironTail = ironTail;
    }

    public static void startProfileQa() {
        Path output = Path.of("screenshots", "royale-venues-" + System.currentTimeMillis());
        new RedesignQaClient(output, false).initialize();
    }
    public static void startIronTailQa() {
        Path output = Path.of("screenshots", "royale-iron-tail-" + System.currentTimeMillis());
        new RedesignQaClient(output, true).initialize();
    }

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
                    for (String mod : List.of("fabricloader", "cobbleroyale", "cobblemon", "cobbledollars")) {
                        FabricLoader.getInstance().getModContainer(mod).ifPresent(info ->
                                report.put(mod, info.getMetadata().getVersion().getFriendlyString()));
                    }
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
                        report.put("palace_villagers", merchantCount(level, PALACE_ORIGIN, "grand_royale_palace"));
                        report.put("salon_villagers", merchantCount(level, SALON_ORIGIN, "salon_royale"));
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
                        if (ironTail) {
                            finish(mc);
                            return;
                        }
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
        if (ironTail) {
            roofIntactShots = List.of(
                    new Shot("01-entrada.png", 48.5, FLOOR_Y + 2.0, 10.8, 48.5, FLOOR_Y + 8.1, 41.5, 6000L, 58),
                    new Shot("02-lateral-oeste.png", 40.8, FLOOR_Y + 9.4, 36.5, 48.5, FLOOR_Y + 8.9, 41.5, 6000L, 65),
                    new Shot("03-lateral-este.png", 56.7, FLOOR_Y + 9.4, 37.2, 48.5, FLOOR_Y + 8.9, 41.5, 6000L, 65),
                    new Shot("04-elevada.png", 43.2, FLOOR_Y + 15.6, 31.7, 48.5, FLOOR_Y + 8.6, 41.5, 6000L, 57),
                    new Shot("05-apoyo.png", 47.7, FLOOR_Y + 10.25, 37.2, 48.5, FLOOR_Y + 10.8, 41.5, 6000L, 59),
                    new Shot("06-nocturna.png", 46.8, FLOOR_Y + 9.0, 29.5, 48.5, FLOOR_Y + 7.7, 41.5, 16000L, 57),
                    new Shot("07-desde-abajo.png", 49.5, FLOOR_Y + 4.2, 31.5, 48.5, FLOOR_Y + 11.8, 41.5, 6000L, 48),
                    new Shot("08-cenital.png", 49.0, FLOOR_Y + 22.6, 40.0, 48.5, FLOOR_Y + 9.0, 41.5, 6000L, 61)
            );
            return;
        }
        double py = FLOOR_Y;
        double sx = SALON_ORIGIN.getX();
        List<Shot> venueShots = new ArrayList<>(List.of(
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
                new Shot("salon_interior_bar_vip.png", sx + 17.5, py + 4.5, 36.5, sx + 30.0, py + 2.2, 48.0, 16000L, 82),
                room("palace_front_night", 0, 48.5, -24.0, 9, 48.5, 8, 16000L),
                room("palace_reception", 0, 48.5, 10.5, 3.5, 42, 18, 6000L),
                room("palace_banking", 0, 29.5, 18.5, 3.6, 22.0, 13, 6000L),
                room("palace_gallery", 0, 25.5, 23, 3.8, 11.5, 16, 6000L),
                room("palace_market", 0, 65.5, 20.0, 4.4, 78.5, 13.5, 6000L),
                room("palace_market_night", 0, 88.5, 20.5, 4.4, 78.5, 13.5, 16000L),
                room("palace_cards", 0, 28.5, 52.5, 5.3, 17.5, 53.5, 6000L),
                room("palace_machines", 0, 78.5, 26.7, 4.0, 77.5, 37.5, 6000L),
                room("palace_specials", 0, 89.5, 57.5, 6.5, 78.5, 50, 6000L),
                room("palace_vault", 0, 80.1, 86.5, 3.7, 85.0, 84.5, 16000L),
                room("palace_storage", 0, 28.5, 84.5, 3.1, 28, 89, 6000L),
                room("palace_staff", 0, 48.5, 84.5, 3.4, 48, 88, 6000L),
                room("palace_office", 0, 65.0, 84.5, 3.4, 67, 88, 6000L),
                room("palace_service_west", 0, 16.5, 81.2, 3.2, 8.0, 81.6, 6000L),
                room("palace_service_south", 0, 16.2, 87.0, 3.2, 8.0, 88.5, 6000L),
                room("palace_service_corridor", 0, 38.5, 81.6, 3.2, 62.0, 81.6, 6000L),
                room("salon_front_night", sx, 24.5, -19.5, 8.5, 24.5, 6.5, 16000L),
                room("salon_reception", sx, 19.5, 9.2, 3.4, 12.0, 12.5, 6000L),
                room("salon_lounge", sx, 30.5, 16.5, 3.6, 37.0, 11.8, 6000L),
                room("salon_cards", sx, 15.5, 37.5, 4.8, 8.5, 27.5, 6000L),
                room("salon_machines", sx, 38.5, 17.2, 3.4, 38.5, 25.5, 6000L),
                room("salon_specials", sx, 33.5, 30.5, 4.5, 38.5, 36.5, 6000L),
                room("salon_market", sx, 14.5, 45.4, 3.6, 10.4, 49.7, 6000L),
                room("salon_market_night", sx, 11.6, 44.0, 3.5, 11.8, 49.6, 16000L),
                room("salon_service", sx, 6.45, 46.0, 3.2, 4.4, 50.2, 6000L),
                room("salon_bar", sx, 24.5, 39.0, 3.7, 24.5, 47.5, 16000L),
                room("salon_vip", sx, 42.8, 44.5, 4.2, 37.2, 48.7, 16000L)
        ));
        addMerchantShots(venueShots, "palace", "grand_royale_palace", 0);
        addMerchantShots(venueShots, "salon", "salon_royale", sx);
        addExhibitShots(venueShots, "palace", "grand_royale_palace", 0);
        addExhibitShots(venueShots, "salon", "salon_royale", sx);
        roofIntactShots = List.copyOf(venueShots);
        cutawayShots = List.of(
                new Shot("palace_topdown_cutaway.png", 48.0, py + 94.0, 47.5, 48.0, py + 1.0, 48.0, 6000L, 65),
                new Shot("palace_isometric_cutaway.png", -16.0, py + 58.0, -16.0, 48.0, py + 2.0, 50.0, 6000L, 60),
                new Shot("salon_topdown_cutaway.png", sx + 24.0, py + 58.0, 27.5, sx + 24.0, py + 1.0, 28.0, 6000L, 65),
                new Shot("salon_isometric_cutaway.png", sx - 14.0, py + 38.0, -14.0, sx + 24.0, py + 2.0, 29.0, 6000L, 60)
        );
    }

    private static Shot room(String name, double offset, double x, double z, double y,
                             double targetX, double targetZ, long time) {
        return new Shot(name + ".png", offset + x, FLOOR_Y + y, z,
                offset + targetX, FLOOR_Y + 2.4, targetZ, time, 77);
    }

    private static void addMerchantShots(List<Shot> shots, String prefix, String structure, double offset) {
        for (var station : GrandStructureCatalog.byId(structure).merchants()) {
            double x = station.localPos().getX() + 0.5;
            double z = station.localPos().getZ() + 0.5;
            var facing = station.facing();
            shots.add(new Shot(prefix + "_merchant_" + station.role().key() + ".png",
                    offset + x + facing.getStepX() * 2.2, FLOOR_Y + 3.20 - STANDING_EYE_HEIGHT,
                    z + facing.getStepZ() * 2.2, offset + x, FLOOR_Y + 3.05 - STANDING_EYE_HEIGHT, z, 6000L, 60));
        }
    }

    private static void addExhibitShots(List<Shot> shots, String prefix, String structure, double offset) {
        for (var exhibit : GrandStructureCatalog.byId(structure).exhibits()) {
            var pos = exhibit.localPos();
            var facing = exhibit.facing();
            double x = offset + pos.getX() + 0.5;
            double y = FLOOR_Y + pos.getY() + 0.45;
            double z = pos.getZ() + 0.5;
            shots.add(new Shot(prefix + "_exhibit_" + exhibit.species().getPath() + ".png",
                    x + facing.getStepX() * 1.7, y + 0.65 - STANDING_EYE_HEIGHT,
                    z + facing.getStepZ() * 1.7, x, y - STANDING_EYE_HEIGHT, z, 6000L, 49));
        }
    }

    private static int merchantCount(ServerLevel level, BlockPos origin, String structure) {
        var spec = GrandStructureCatalog.byId(structure);
        var end = origin.offset(spec.sizeX(), spec.sizeY(), spec.sizeZ());
        return level.getEntitiesOfClass(Villager.class,
                new AABB(origin.getX(), origin.getY(), origin.getZ(), end.getX(), end.getY(), end.getZ()),
                villager -> villager.getTags().contains("cobbleroyale.grand_merchant")).size();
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
