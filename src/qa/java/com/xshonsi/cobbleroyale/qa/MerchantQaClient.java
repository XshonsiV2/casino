package com.xshonsi.cobbleroyale.qa;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.NativeImage;
import com.xshonsi.cobbleroyale.client.screen.merchant.RoyaleMerchantScreen;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer;
import com.xshonsi.cobbleroyale.merchant.MerchantModule;
import com.xshonsi.cobbleroyale.merchant.MerchantRegistry;
import com.xshonsi.cobbleroyale.merchant.MerchantRole;
import com.xshonsi.cobbleroyale.merchant.MerchantService;
import com.xshonsi.cobbleroyale.merchant.RoyaleTradeAtelierBlock;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dev-only live Minecraft 1.21.1 Visual & Performance QA Harness for Merchant Expansion V3.
 * Captures real in-game screenshots (NEVER included in release JARs):
 * - 8 merchants x 5 views (front, left, right, back, iso) = 40 PNGs (merchant_<role>_<view>.png)
 * - 8 Royale Trade Ateliers x 4 rotations (day + night)
 * - Biome overlay showcase (plains, desert, jungle, snow)
 * - Live RoyaleMerchantScreen UI captures (active barter, missing optional dep, locked Pokemon preview)
 * - Real FPS, 1% low, p95, p99, and server MSPT benchmark
 */
public final class MerchantQaClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("CobbleRoyaleMerchantQA");
    private static final int FLOOR_Y = -60;

    private record Shot(String file, double cx, double cy, double cz, double tx, double ty, double tz, long dayTime, MerchantRole uiRole) {}

    private final Path outDir;
    private final Path perfDir;
    private final boolean consolidation;

    private final List<Shot> shots = new ArrayList<>();
    private final Map<MerchantRole, Villager> spawnedMerchants = new EnumMap<>(MerchantRole.class);
    private final Map<String, Object> marketEvidence = new LinkedHashMap<>();
    private final List<String> capturedFiles = new ArrayList<>();
    private final List<Double> frameTimesMs = new ArrayList<>();
    private final boolean marketGallery;
    private volatile boolean galleryReady;
    private volatile RuntimeException galleryFailure;

    private boolean launched;
    private boolean sceneBuilt;
    private boolean done;
    private int phase; // 0=boot, 1=build, 2=capture shots, 3=bench, 4=finish
    private int shotIndex;
    private int waitTicks;
    private int screenWaitTicks;
    private boolean recordingFrames;
    private long lastFrameNs;

    public MerchantQaClient() {
        this(false);
    }

    MerchantQaClient(boolean marketGallery) {
        this(marketGallery,
                Path.of(System.getProperty("cobbleroyale.qa.out", "docs/evidence/v1.0.0-merchants/screenshots")),
                Path.of(System.getProperty("cobbleroyale.qa.perf", "docs/evidence/v1.0.0-merchants/performance")),
                false);
    }

    private MerchantQaClient(boolean marketGallery, Path outDir, Path perfDir, boolean consolidation) {
        this.marketGallery = marketGallery;
        this.outDir = outDir;
        this.perfDir = perfDir;
        this.consolidation = consolidation;
    }

    public static void startConsolidationQa() {
        Path output = Path.of("screenshots", "royale-consolidation-merchants-" + System.currentTimeMillis());
        new MerchantQaClient(true, output, output, true).initialize();
    }

    public void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        WorldRenderEvents.END.register(ctx -> {
            if (recordingFrames) {
                long now = System.nanoTime();
                if (lastFrameNs != 0L) {
                    frameTimesMs.add((now - lastFrameNs) / 1_000_000.0);
                }
                lastFrameNs = now;
            }
        });
    }

    private void onTick(Minecraft mc) {
        if (done) return;
        if (galleryFailure != null) throw galleryFailure;
        if (!launched && mc.screen instanceof TitleScreen) {
            launched = true;
            LOGGER.info("Merchant QA output: {}", outDir.toAbsolutePath());
            if (marketGallery) {
                mc.options.guiScale().set(Integer.getInteger("cobbleroyale.qa.scale", 2));
                mc.getWindow().setWindowed(Integer.getInteger("cobbleroyale.qa.width", consolidation ? 1600 : 1280),
                        Integer.getInteger("cobbleroyale.qa.height", consolidation ? 900 : 720));
            }
            launchSuperflatWorld(mc);
            return;
        }
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) {
            return;
        }
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }

        IntegratedServer server = mc.getSingleplayerServer();
        switch (phase) {
            case 0 -> {
                if (!sceneBuilt) {
                    sceneBuilt = true;
                    if (marketGallery) {
                        buildMarketGallery(server);
                    } else {
                        buildShowcaseScene(server);
                    }
                    phase = 1;
                    waitTicks = 30;
                }
            }
            case 1 -> {
                if (marketGallery && !galleryReady) return;
                if (!marketGallery) prepareShotPlan();
                phase = 2;
                shotIndex = 0;
                positionForShot(mc, server, shots.get(0));
                waitTicks = 14;
            }
            case 2 -> {
                Shot current = shots.get(shotIndex);
                if (marketGallery && (!(mc.screen instanceof RoyaleMerchantScreen screen)
                        || !screen.matches(spawnedMerchants.get(current.uiRole()).getId()))) {
                    if (++screenWaitTicks >= 200) throw new IllegalStateException("Missing market screen " + current.uiRole());
                    return;
                }
                screenWaitTicks = 0;
                capturePng(mc, outDir.resolve(current.file()));
                capturedFiles.add(current.file());
                if (current.uiRole() != null) {
                    mc.setScreen(null);
                }
                shotIndex++;
                if (shotIndex < shots.size()) {
                    positionForShot(mc, server, shots.get(shotIndex));
                    waitTicks = shots.get(shotIndex).uiRole() != null ? 16 : 8;
                } else if (marketGallery) {
                    finish(mc, server);
                } else {
                    // Start 6-second real performance benchmark facing all 8 merchants + 8 Ateliers
                    mc.setScreen(null);
                    positionCamera(mc, server, 14.0, FLOOR_Y + 4.0, 22.0, 14.0, FLOOR_Y + 2.0, 4.0, 6000L);
                    frameTimesMs.clear();
                    lastFrameNs = 0L;
                    recordingFrames = true;
                    phase = 3;
                    waitTicks = 120;
                }
            }
            case 3 -> {
                recordingFrames = false;
                finish(mc, server);
            }
            default -> {}
        }
    }

    private void finish(Minecraft mc, IntegratedServer server) {
        writeReport(mc, server);
        phase = 4;
        done = true;
        if (consolidation) {
            FolioArtQa.openGallery(mc, outDir, () -> {
                mc.setScreen(null);
                new CapsuleArtQa(outDir.resolve("capsules")).startInQaWorld();
            });
            return;
        }
        mc.stop();
        Thread halt = new Thread(() -> {
            try { Thread.sleep(2500L); } catch (InterruptedException ignored) {}
            Runtime.getRuntime().halt(0);
        }, "merchant-qa-halt");
        halt.setDaemon(true);
        halt.start();
    }

    private void launchSuperflatWorld(Minecraft mc) {
        String worldName = "cobbleroyale_merchant_qa_" + System.currentTimeMillis();
        LevelSettings settings = new LevelSettings(
                worldName, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(
                worldName, settings, new WorldOptions(12345L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                mc.screen);
    }

    private void buildMarketGallery(IntegratedServer server) {
        server.execute(() -> {
            try {
                ServerLevel level = server.overworld();
                BlockPos origin = new BlockPos(0, FLOOR_Y + 3, 0);
                level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
                level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
                level.setWeatherParameters(100_000, 0, false, false);
                level.setDayTime(6000L);
                for (int x = -1; x <= 3; x++) {
                    for (int z = -1; z <= 4; z++) {
                        level.getChunk(x, z);
                    }
                }
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    player.teleportTo(-5.5, origin.getY() + 2, -5.5);
                }
                var placement = GrandStructurePlacer.place(level, origin, "salon_royale",
                        GrandStructurePlacer.ConfirmationActor.from(server.createCommandSourceStack()),
                        GrandStructurePlacer.DEFAULT_MAX_VOLUME, true);
                if (!placement.success()) {
                    throw new IllegalStateException("Could not place the Salón Royale for market QA: " + placement);
                }
                MerchantService market = MerchantModule.service(server);
                if (market == null) {
                    throw new IllegalStateException("Missing merchant market in QA world");
                }
                long cycle = market.currentMarketCycleId();
                if (cycle <= 0L) {
                    throw new IllegalStateException("Missing active market cycle in QA world");
                }
                marketEvidence.put("cycle_id", cycle);
                marketEvidence.put("rotation_interval_seconds", market.config().rotationIntervalSeconds());
                marketEvidence.put("rotation_zone", market.config().rotationZone().getId());
                Map<String, Object> offersByRole = new LinkedHashMap<>();
                AABB salon = new AABB(origin).expandTowards(48, 24, 56);
                for (Villager merchant : level.getEntitiesOfClass(Villager.class, salon)) {
                    MerchantRegistry.roleOf(merchant.getVillagerData().getProfession())
                            .ifPresent(role -> spawnedMerchants.put(role, merchant));
                }
                for (MerchantRole role : MerchantRole.values()) {
                    Villager merchant = spawnedMerchants.get(role);
                    if (merchant == null) throw new IllegalStateException("Missing merchant " + role + " in the Salón Royale");
                    var offers = market.currentOffers(role);
                    if (offers.isEmpty() || offers.stream().anyMatch(offer -> offer.role() != role)) {
                        throw new IllegalStateException("Unexpected offer assignment for " + role);
                    }
                    offersByRole.put(role.key(), offers.stream()
                            .map(offer -> Map.of("offer", offer.offerId(), "stock", market.remainingStock(offer)))
                            .toList());
                    Direction front = level.getBlockState(merchant.blockPosition().below()).getValue(RoyaleTradeAtelierBlock.FACING);
                    double cameraX = merchant.getX() + front.getStepX() * 2.2;
                    double cameraY = merchant.getY() - 0.9;
                    double cameraZ = merchant.getZ() + front.getStepZ() * 2.2;
                    shots.add(new Shot("market_" + role.key() + ".png", cameraX, cameraY, cameraZ,
                            merchant.getX(), cameraY - 0.5, merchant.getZ(), 6000, role));
                }
                marketEvidence.put("offers_by_role", offersByRole);
                galleryReady = true;
            } catch (RuntimeException failure) {
                galleryFailure = failure;
            }
        });
    }

    private void buildShowcaseScene(IntegratedServer server) {
        server.execute(() -> {
            ServerLevel level = server.overworld();
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
            level.setWeatherParameters(100000, 0, false, false);

            // Clean luxury marble + dark walnut showcase platform
            for (int x = -8; x <= 42; x++) {
                for (int z = -10; z <= 32; z++) {
                    level.setBlock(new BlockPos(x, FLOOR_Y, z),
                            ((x + z) & 1) == 0 ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : Blocks.CALCITE.defaultBlockState(), 3);
                    for (int y = FLOOR_Y + 1; y <= FLOOR_Y + 8; y++) {
                        level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
            // Backdrop dark oak + gold frieze wall at z=-6
            for (int x = -6; x <= 40; x++) {
                for (int y = FLOOR_Y + 1; y <= FLOOR_Y + 5; y++) {
                    level.setBlock(new BlockPos(x, y, -6),
                            y == FLOOR_Y + 5 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.DARK_OAK_PLANKS.defaultBlockState(), 3);
                }
            }

            // Row 1 (z=0): All 8 merchants spaced 5 blocks apart (x = 0, 5, 10, 15, 20, 25, 30, 35) facing SOUTH (+Z)
            // with their matching Royale Trade Atelier placed cleanly beside them at (x+1, FLOOR_Y+1, -1)
            MerchantRole[] roles = MerchantRole.values();
            for (int i = 0; i < roles.length; i++) {
                MerchantRole role = roles[i];
                int bx = i * 5;
                BlockPos atelierPos = new BlockPos(bx + 1, FLOOR_Y + 1, -1);
                level.setBlock(atelierPos, MerchantRegistry.atelierBlock(role).defaultBlockState()
                        .setValue(RoyaleTradeAtelierBlock.FACING, Direction.SOUTH), 3);

                Villager v = EntityType.VILLAGER.create(level);
                if (v != null) {
                    v.moveTo(bx + 0.5, FLOOR_Y + 1.0, 0.5, 0.0F, 0.0F);
                    v.setYHeadRot(0.0F);
                    v.setYBodyRot(0.0F);
                    v.setNoAi(true);
                    v.setPersistenceRequired();
                    v.setVillagerData(v.getVillagerData()
                            .setType(VillagerType.PLAINS)
                            .setProfession(MerchantRegistry.profession(role))
                            .setLevel(3));
                    level.addFreshEntity(v);
                    spawnedMerchants.put(role, v);
                }
            }

            // Row 2 (z=10..18): All 8 Royale Trade Ateliers in ALL 4 horizontal rotations (N, E, S, W)
            Direction[] dirs = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
            for (int i = 0; i < roles.length; i++) {
                MerchantRole role = roles[i];
                int bx = i * 4;
                for (int d = 0; d < 4; d++) {
                    level.setBlock(new BlockPos(bx, FLOOR_Y + 1, 10 + d * 2),
                            MerchantRegistry.atelierBlock(role).defaultBlockState()
                                    .setValue(RoyaleTradeAtelierBlock.FACING, dirs[d]), 3);
                }
            }

            // Row 3 (z=24): Biome compatibility showcase (plains, desert, jungle, snow) for Banker, Prize Dealer, TM Instructor, Mr. Lucky
            VillagerType[] biomes = {VillagerType.PLAINS, VillagerType.DESERT, VillagerType.JUNGLE, VillagerType.SNOW};
            MerchantRole[] biomeRoles = {MerchantRole.BANKER, MerchantRole.PRIZE_DEALER, MerchantRole.TM_INSTRUCTOR, MerchantRole.MR_LUCKY};
            for (int b = 0; b < biomes.length; b++) {
                for (int r = 0; r < biomeRoles.length; r++) {
                    Villager bv = EntityType.VILLAGER.create(level);
                    if (bv != null) {
                        bv.moveTo(2.5 + (b * 9 + r * 2), FLOOR_Y + 1.0, 24.5, 0.0F, 0.0F);
                        bv.setYHeadRot(0.0F);
                        bv.setYBodyRot(0.0F);
                        bv.setNoAi(true);
                        bv.setPersistenceRequired();
                        bv.setVillagerData(bv.getVillagerData()
                                .setType(biomes[b])
                                .setProfession(MerchantRegistry.profession(biomeRoles[r]))
                                .setLevel(4));
                        level.addFreshEntity(bv);
                    }
                }
            }
            LOGGER.info("Built Merchant QA showcase: 8 merchants, 32 Atelier rotations, 16 biome variants");
        });
    }

    private void prepareShotPlan() {
        MerchantRole[] roles = MerchantRole.values();
        // 1. 8 merchants x 5 required views (front, left, right, back, iso) = 40 PNGs!
        for (int i = 0; i < roles.length; i++) {
            String key = roles[i].key();
            double vx = i * 5 + 0.5;
            double vy = FLOOR_Y + 2.05;
            double vz = 0.5;
            shots.add(new Shot("merchant_" + key + "_front.png", vx,        vy + 0.1, vz + 2.3, vx, vy, vz, 6000L, null));
            shots.add(new Shot("merchant_" + key + "_left.png",  vx + 2.3,  vy + 0.1, vz,       vx, vy, vz, 6000L, null));
            shots.add(new Shot("merchant_" + key + "_right.png", vx - 2.3,  vy + 0.1, vz,       vx, vy, vz, 6000L, null));
            shots.add(new Shot("merchant_" + key + "_back.png",  vx,        vy + 0.1, vz - 2.3, vx, vy, vz, 6000L, null));
            shots.add(new Shot("merchant_" + key + "_iso.png",   vx + 2.0,  vy + 1.1, vz + 2.2, vx + 0.4, vy - 0.1, vz - 0.2, 6000L, null));
        }

        // 2. Group panoramas (all 8 merchants together day & night — pulled back to frame all 8 cleanly!)
        shots.add(new Shot("merchants_lineup_day.png",   17.5, FLOOR_Y + 5.2, 16.5, 17.5, FLOOR_Y + 2.0, 0.0, 6000L, null));
        shots.add(new Shot("merchants_lineup_night.png", 17.5, FLOOR_Y + 5.2, 16.5, 17.5, FLOOR_Y + 2.0, 0.0, 18000L, null));

        // 3. 8 Royale Trade Atelier x 4 rotations (day & night overview + closeups)
        shots.add(new Shot("atelier_8x4_rotations_day.png",   14.0, FLOOR_Y + 8.5, 22.0, 14.0, FLOOR_Y + 1.5, 13.0, 6000L, null));
        shots.add(new Shot("atelier_8x4_rotations_night.png", 14.0, FLOOR_Y + 8.5, 22.0, 14.0, FLOOR_Y + 1.5, 13.0, 18000L, null));
        shots.add(new Shot("atelier_closeup_west_day.png",    6.0,  FLOOR_Y + 3.2, 16.5, 6.0,  FLOOR_Y + 1.5, 12.0, 6000L, null));
        shots.add(new Shot("atelier_closeup_east_day.png",    22.0, FLOOR_Y + 3.2, 16.5, 22.0, FLOOR_Y + 1.5, 12.0, 6000L, null));

        // 4. Biome matrix in-game (plains, desert, jungle, snow)
        shots.add(new Shot("merchants_biomes_plains_desert_jungle_snow.png", 18.0, FLOOR_Y + 3.5, 31.0, 18.0, FLOOR_Y + 2.0, 24.5, 6000L, null));

        // 5. Live RoyaleMerchantScreen UI screenshots (active barter, locked CD, missing optional dep, Pokemon preview)
        shots.add(new Shot("ui_battle_gear_active.png",      25.5, FLOOR_Y + 2.1, 2.8, 25.5, FLOOR_Y + 2.0, 0.5, 6000L, MerchantRole.BATTLE_GEAR));
        shots.add(new Shot("ui_prize_dealer_active.png",     15.5, FLOOR_Y + 2.1, 2.8, 15.5, FLOOR_Y + 2.0, 0.5, 6000L, MerchantRole.PRIZE_DEALER));
        shots.add(new Shot("ui_tm_instructor_missing_dep.png",20.5, FLOOR_Y + 2.1, 2.8, 20.5, FLOOR_Y + 2.0, 0.5, 6000L, MerchantRole.TM_INSTRUCTOR));
        shots.add(new Shot("ui_mr_lucky_pokemon_preview.png",35.5, FLOOR_Y + 2.1, 2.8, 35.5, FLOOR_Y + 2.0, 0.5, 6000L, MerchantRole.MR_LUCKY));
    }

    private void positionForShot(Minecraft mc, IntegratedServer server, Shot shot) {
        boolean isUi = shot.uiRole() != null;
        mc.options.hideGui = !isUi;
        positionCamera(mc, server, shot.cx(), shot.cy(), shot.cz(), shot.tx(), shot.ty(), shot.tz(), shot.dayTime(), isUi);
        if (isUi) {
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
                Villager v = spawnedMerchants.get(shot.uiRole());
                MerchantService svc = MerchantModule.service(server);
                if (sp != null && v != null && svc != null) {
                    sp.setGameMode(GameType.CREATIVE);
                    svc.openSession(sp, v, shot.uiRole());
                }
            });
        }
    }

    private void positionCamera(Minecraft mc, IntegratedServer server,
                                double cx, double cy, double cz,
                                double tx, double ty, double tz, long dayTime) {
        positionCamera(mc, server, cx, cy, cz, tx, ty, tz, dayTime, false);
    }

    private void positionCamera(Minecraft mc, IntegratedServer server,
                                double cx, double cy, double cz,
                                double tx, double ty, double tz, long dayTime, boolean creativeMode) {
        double dx = tx - cx;
        double dy = ty - cy;
        double dz = tz - cz;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, Math.max(0.001, horiz))));

        server.execute(() -> {
            server.overworld().setDayTime(dayTime);
            if (!server.getPlayerList().getPlayers().isEmpty()) {
                ServerPlayer sp = server.getPlayerList().getPlayers().get(0);
                sp.setGameMode(creativeMode ? GameType.CREATIVE : GameType.SPECTATOR);
                sp.teleportTo(server.overworld(), cx, cy, cz, yaw, pitch);
            }
        });
        if (mc.player != null) {
            mc.player.setPos(cx, cy, cz);
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.yRotO = yaw;
            mc.player.xRotO = pitch;
        }
    }

    private void capturePng(Minecraft mc, Path target) {
        try {
            Files.createDirectories(target.getParent());
            try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                img.writeToFile(target);
            }
            LOGGER.info("Captured merchant QA screenshot: {}", target.getFileName());
        } catch (IOException e) {
            LOGGER.error("Failed to save screenshot {}", target, e);
        }
    }

    private void writeReport(Minecraft mc, IntegratedServer server) {
        try {
            Files.createDirectories(perfDir);
            double[] arr = frameTimesMs.stream().mapToDouble(Double::doubleValue).toArray();
            Arrays.sort(arr);
            double avgMs = arr.length == 0 ? 0.0 : Arrays.stream(arr).average().orElse(0.0);
            double p50 = arr.length == 0 ? 0.0 : arr[(int) (arr.length * 0.50)];
            double p95 = arr.length == 0 ? 0.0 : arr[Math.min(arr.length - 1, (int) (arr.length * 0.95))];
            double p99 = arr.length == 0 ? 0.0 : arr[Math.min(arr.length - 1, (int) (arr.length * 0.99))];
            int lowStart = Math.max(0, (int) (arr.length * 0.99));
            double lowAvgMs = arr.length == 0 ? 0.0 : Arrays.stream(arr, lowStart, arr.length).average().orElse(0.0);

            Map<String, Object> report = new LinkedHashMap<>();
            report.put("minecraft_version", "1.21.1");
            report.put("framebuffer", mc.getMainRenderTarget().width + "x" + mc.getMainRenderTarget().height);
            report.put("screenshots_captured", capturedFiles.size());
            report.put("frames_sampled", arr.length);
            report.put("avg_fps", avgMs > 0 ? Math.round((1000.0 / avgMs) * 100.0) / 100.0 : 0.0);
            report.put("one_percent_low_fps", lowAvgMs > 0 ? Math.round((1000.0 / lowAvgMs) * 100.0) / 100.0 : 0.0);
            report.put("p50_ms", Math.round(p50 * 100.0) / 100.0);
            report.put("p95_ms", Math.round(p95 * 100.0) / 100.0);
            report.put("p99_ms", Math.round(p99 * 100.0) / 100.0);
            report.put("server_mspt", Math.round(server.getCurrentSmoothedTickTime() * 100.0) / 100.0);
            report.put("files", capturedFiles);
            if (marketGallery) {
                report.put("market", marketEvidence);
            }

            Files.writeString(perfDir.resolve("merchant_qa_perf.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(report) + "\n", StandardCharsets.UTF_8);
            LOGGER.info("MerchantQaClient finished: {} screenshots | avg {} FPS | p99 {} ms | MSPT {}",
                    capturedFiles.size(), report.get("avg_fps"), report.get("p99_ms"), report.get("server_mspt"));
        } catch (IOException e) {
            LOGGER.error("Failed writing merchant QA report", e);
        }
    }
}
