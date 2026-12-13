package com.xshonsi.cobbleroyale.qa;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.NativeImage;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.client.screen.CasinoTableScreen;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandTableScreen;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.GrandMinigameBlock;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandClassicGameBlock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandFurnitureBlock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Dev-only live Minecraft 1.21.1 Runtime QA, Screenshot & Benchmark Harness.
 * Loaded ONLY via `-PenableQaClient=true ./gradlew runQaClient`; NEVER included in release JARs.
 */
public final class CobbleRoyaleQaClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("CobbleRoyaleQA");
    private static final int FLOOR_Y = -60;

    private final Path outDir = Path.of(System.getProperty("cobbleroyale.qa.out", "art/runtime_qa/grand_v3.2/08_ingame"));
    private final Path perfDir = Path.of(System.getProperty("cobbleroyale.qa.perf", "art/runtime_qa/grand_v3.2/10_performance"));
    private final boolean performance = Boolean.getBoolean("cobbleroyale.qa.performance");
    private final boolean lifecycle = Boolean.getBoolean("cobbleroyale.qa.lifecycle");
    private final int width = Integer.getInteger("cobbleroyale.qa.width", 1280);
    private final int height = Integer.getInteger("cobbleroyale.qa.height", 720);
    private static final BlockPos BENCHMARK_ROOT = new BlockPos(0, FLOOR_Y, 0);

    private final List<Double> frameTimesMs = new ArrayList<>();
    private final List<Map<String, Object>> benchResults = new ArrayList<>();
    private final Map<String, Object> runtimeSummary = new LinkedHashMap<>();
    private final Map<String, Long> lifecycleHeap = new LinkedHashMap<>();
    private final List<String> screenshotsCaptured = new ArrayList<>();
    private final Map<String, BlockPos> placedRoots = new LinkedHashMap<>();

    private boolean worldLaunchStarted;
    private boolean recordingFrames;
    private long lastFrameNs;
    private int phase = 0;
    private int waitTicks = 0;
    private int crashAttempts = 0;
    private boolean done;

    // Live verification counters
    private int crashLiveMaxAltObserved = 100;
    private boolean crashUiOpened;
    private boolean crashLiveAscentConfirmed;
    private boolean crashManualEjectAccepted;
    private boolean slotsClassicUiOpened;
    private long observedCobbleDollars = -1;
    private volatile boolean salonPlaced;
    private volatile boolean palacePlaced;
    private List<StructureView> extraStructureViews = List.of();
    private int structureViewIndex;
    private int nextStructurePhase;
    private int sectionWaits;
    private VenueBounds captureVenue;
    private String venueImage;
    private boolean structureCapture;
    private final Map<String, Object> venueReadiness = new LinkedHashMap<>();
    private final Set<BlockPos> requestedVenueRebuilds = new HashSet<>();
    private long capturedRenderFrames;
    private long venueReadyFrame = -1;
    private boolean v4Supplement;
    private boolean v4CompactOnly;
    private int compactIndex;
    private int denseRouteStep;
    private int openCloseAttempts;
    private int openedScreens;
    private int resourceReloads;
    private CompletableFuture<Void> resourceReload;
    private static final List<String> COMPACT_GAMES =
            List.of("slots", "blackjack", "poker", "european_roulette", "american_roulette");

    private record StructureView(String file, double x, double y, double z,
                                 double targetX, double targetY, double targetZ, long time) {}

    private record VenueBounds(int x, int width, int depth, int height) {}

    @Override
    public void onInitializeClient() {
        String mode = System.getProperty("cobbleroyale.qa.mode", "gallery");
        if ("full_playthrough".equalsIgnoreCase(mode)) {
            LOGGER.info("Casinomon Royale V3.2 Live QA Client dispatching to GrandFullPlaythroughQa");
            new GrandFullPlaythroughQa().initialize();
            return;
        }
        if ("dedicated_roulette".equalsIgnoreCase(mode)) {
            new DedicatedRouletteQa().initialize();
            return;
        }
        if ("worldgen".equalsIgnoreCase(mode)) {
            new WorldgenQaClient().initialize();
            return;
        }
        if ("redesign".equalsIgnoreCase(mode) || "iron_tail".equalsIgnoreCase(mode)) {
            new RedesignQaClient().initialize();
            return;
        }
        if ("dedicated_merchants".equalsIgnoreCase(mode)) {
            new DedicatedMerchantQa().initialize();
            return;
        }
        if ("folio_art".equalsIgnoreCase(mode)) {
            new FolioArtQa().initialize();
            return;
        }
        if ("capsule_art".equalsIgnoreCase(mode)) {
            new CapsuleArtQa().initialize();
            return;
        }
        if ("market_gallery".equalsIgnoreCase(mode)) {
            new MerchantQaClient(true).initialize();
            return;
        }
        if ("merchants".equalsIgnoreCase(mode)) {
            new MerchantQaClient().initialize();
            return;
        }
        if ("art_showcase".equalsIgnoreCase(mode) || "casino_rules".equalsIgnoreCase(mode)) {
            new ArtShowcaseQaClient().initialize();
            return;
        }
        if ("default_funding_audit".equalsIgnoreCase(mode)) {
            new DefaultFundingAuditQa().initialize();
            return;
        }
        if ("interior_expansion".equalsIgnoreCase(mode)) {
            new InteriorExpansionQaClient(false).initialize();
            return;
        }
        if ("interior_gallery".equalsIgnoreCase(mode)) {
            new InteriorExpansionQaClient(true).initialize();
            return;
        }
        v4Supplement = "v4_supplement".equalsIgnoreCase(mode);
        if ("structures".equalsIgnoreCase(mode) || "structures_palace".equalsIgnoreCase(mode)) {
            structureCapture = true;
            phase = "structures_palace".equalsIgnoreCase(mode) ? 42 : 39;
        }
        v4CompactOnly = "v4_compact".equalsIgnoreCase(mode);
        if (v4CompactOnly) {
            phase = 53;
        }
        LOGGER.info("Casinomon Royale live QA client initialized (out={}, perf={})", outDir, perfDir);
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        WorldRenderEvents.END.register(ctx -> {
            capturedRenderFrames++;
            long now = System.nanoTime();
            if (recordingFrames && lastFrameNs != 0L) {
                double dtMs = (now - lastFrameNs) / 1_000_000.0;
                if (performance || (dtMs > 0.05 && dtMs < 5000.0)) {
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
        try {
            // Step 0: Configure deterministic graphics & launch disposable flat world from TitleScreen
            if (!worldLaunchStarted) {
                if (mc.screen instanceof TitleScreen) {
                    worldLaunchStarted = true;
                    configureOptions(mc);
                    String worldName = "v32_runtime_qa_" + System.currentTimeMillis();
                    GameRules rules = new GameRules();
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                    rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                    LevelSettings settings = new LevelSettings(
                            worldName, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                            WorldDataConfiguration.DEFAULT
                    );
                    WorldOptions opts = new WorldOptions(323232L, false, false);
                    LOGGER.info("Creating disposable Superflat QA world: {}", worldName);
                    mc.createWorldOpenFlows().createFreshLevel(
                            worldName, settings, opts,
                            registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                                    .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                            mc.screen
                    );
                }
                return;
            }

            if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) {
                return;
            }
            // Keep tutorial toasts cleared so UI screenshots are unobstructed
            mc.getToasts().clear();

            if (waitTicks > 0) {
                waitTicks--;
                // Track live Crash altitude during flight waits; capture mid-flight as soon as rocket crosses 1.35x!
                if (phase == 22) {
                    BlockPos crashPos = placedRoots.get("crash");
                    if (crashPos != null && mc.level.getBlockEntity(crashPos) instanceof MinigameBlockEntity mbe) {
                        int alt = mbe.visualResult();
                        if (alt > crashLiveMaxAltObserved) {
                            crashLiveMaxAltObserved = alt;
                        }
                        if (alt >= 135 && hasButtonMatching(mc, "stop", "detener", "eject")) {
                            crashLiveAscentConfirmed = true;
                            waitTicks = 0; // Advance immediately while still actively climbing!
                        }
                    }
                }
                return;
            }

            runStateMachine(mc);
        } catch (Throwable t) {
            LOGGER.error("QA Client error at phase {}", phase, t);
            runtimeSummary.put("error", t.toString());
            finishAndStop(mc);
        }
    }

    private void configureOptions(Minecraft mc) {
        mc.options.fullscreen().set(false);
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(260);
        mc.options.renderDistance().set(structureCapture ? 12 : 10);
        if (structureCapture) {
            mc.smartCull = false;
        }
        mc.options.guiScale().set(2);
        mc.options.fov().set(70);
        mc.options.hideGui = true;
        mc.getWindow().setWindowed(performance ? width : 1280, performance ? height : 720);
        if (performance && !mc.getWindow().isFullscreen()) {
            mc.getWindow().toggleFullScreen();
        }
    }

    private void runStateMachine(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        switch (phase) {
            case 0 -> {
                teleport(mc, server, 0.5, FLOOR_Y + 6.0, -18.5, 0f, 18f, 6000L);
                waitTicks = 40;
                phase = 1;
            }
            case 1 -> {
                startBenchmark();
                waitTicks = 50;
                phase = 2;
            }
            case 2 -> {
                stopBenchmark(mc, "01_empty_flat_world");
                if (performance) {
                    server.execute(() -> server.overworld().setBlockAndUpdate(
                            BENCHMARK_ROOT, CasinoBlocks.block(GameKind.SLOTS).defaultBlockState()));
                    teleport(mc, server, 0.5, FLOOR_Y + 2.5, -6.0, 0f, 12f, 6000L);
                    waitTicks = 60;
                    phase = 60;
                    return;
                }
                server.execute(() -> buildShowcaseGallery(server));
                waitTicks = 35;
                phase = 3;
            }
            case 3 -> {
                mc.options.hideGui = true;
                teleport(mc, server, 24.5, FLOOR_Y + 18.0, -26.0, 0f, 34f, 6000L);
                waitTicks = 28;
                phase = 4;
            }
            case 4 -> {
                captureScreenshot(mc, "01_gallery_day_overview.png");
                startBenchmark();
                waitTicks = 50;
                phase = 5;
            }
            case 5 -> {
                stopBenchmark(mc, "02_31_models_showcase_gallery");
                if (performance) {
                    server.execute(() -> setGalleryAnimation(server.overworld(), 1));
                    waitTicks = 12;
                    phase = 64;
                    return;
                }
                teleport(mc, server, 24.5, FLOOR_Y + 14.5, -22.0, 0f, 28f, 18000L);
                waitTicks = 24;
                phase = 6;
            }
            case 6 -> {
                captureScreenshot(mc, "02_gallery_night_lighting.png");
                BlockPos crash = placedRoots.get("crash");
                teleport(mc, server, crash.getX() - 4.0, FLOOR_Y + 3.4, crash.getZ() - 6.8, -32f, 14f, 6000L);
                waitTicks = 20;
                phase = 7;
            }
            case 7 -> {
                captureScreenshot(mc, "03_hero_crash_pad_day.png");
                BlockPos slots = placedRoots.get("slots");
                teleport(mc, server, slots.getX() + 6.5, FLOOR_Y + 3.2, slots.getZ() - 7.8, -12f, 16f, 6000L);
                waitTicks = 20;
                phase = 8;
            }
            case 8 -> {
                captureScreenshot(mc, "04_hero_classics_slots_doorman_vitrine.png");
                BlockPos poker = placedRoots.get("poker");
                teleport(mc, server, poker.getX() + 7.0, FLOOR_Y + 5.8, poker.getZ() - 8.5, -6f, 28f, 6000L);
                waitTicks = 20;
                phase = 9;
            }
            case 9 -> {
                captureScreenshot(mc, "05_hero_tables_holdem_omaha_roulettes.png");
                teleport(mc, server, 6.0, FLOOR_Y + 6.5, 41.0, 0f, 28f, 6000L);
                waitTicks = 20;
                phase = 10;
            }
            case 10 -> {
                captureScreenshot(mc, "06_four_facings_verification.png");
                mc.options.hideGui = false;
                server.execute(() -> populateHotbar(server));
                BlockPos crash = placedRoots.get("crash");
                teleport(mc, server, crash.getX() + 0.5, FLOOR_Y + 1.0, crash.getZ() - 6.5, 0f, 8f, 6000L);
                waitTicks = 20;
                phase = 11;
            }
            case 11 -> {
                captureScreenshot(mc, "07_inventory_hotbar_hand.png");
                BlockPos crash = placedRoots.get("crash");
                teleport(mc, server, crash.getX() + 0.5, FLOOR_Y + 1.0, crash.getZ() - 3.5, 0f, 10f, 6000L);
                server.execute(() -> {
                    ServerPlayer sp = singlePlayer(server);
                    if (sp != null && sp.serverLevel().getBlockEntity(crash) instanceof MinigameBlockEntity mbe) {
                        mbe.interact(sp, 0);
                    }
                });
                waitTicks = 15;
                phase = 20;
            }
            case 20 -> {
                if (mc.screen instanceof GrandTableScreen) {
                    crashUiOpened = true;
                    // If previous round showed, start a new round first
                    if (hasButtonMatching(mc, "new round", "nueva ronda")) {
                        clickButtonMatching(mc, "new round", "nueva ronda");
                        waitTicks = 8;
                        return;
                    }
                    clickButtonMatching(mc, "board", "embarcar");
                }
                waitTicks = 10;
                phase = 21;
            }
            case 21 -> {
                clickButtonMatching(mc, "launch", "despegar");
                waitTicks = 28; // Watch live telemetry; auto-advances once >= 1.35x while Stop is active!
                phase = 22;
            }
            case 22 -> {
                if (!hasButtonMatching(mc, "stop", "detener", "eject") && crashAttempts < 4) {
                    // Instant early crash before 1.35x — retry cleanly to verify live mid-flight & manual eject!
                    crashAttempts++;
                    LOGGER.info("Early crash on attempt {}, retrying fresh Crash launch...", crashAttempts);
                    waitTicks = 4;
                    phase = 20;
                    return;
                }
                captureScreenshot(mc, "08_crash_ui_live_ascent.png");
                if (clickButtonMatching(mc, "stop", "detener", "eject")) {
                    crashManualEjectAccepted = true;
                    crashLiveAscentConfirmed = true;
                }
                waitTicks = 10;
                phase = 23;
            }
            case 23 -> {
                captureScreenshot(mc, "09_crash_ui_live_ejected.png");
                mc.setScreen(null);
                mc.options.hideGui = true;
                BlockPos crash = placedRoots.get("crash");
                server.execute(() -> {
                    ServerPlayer sp = singlePlayer(server);
                    if (sp != null && sp.serverLevel().getBlockEntity(crash) instanceof MinigameBlockEntity mbe) {
                        int displayAlt = 1480; // 14.80x mid-upper tower flight
                        mbe.updateVisual(new GrandVisualState(
                                GrandVisualState.CONTRACT_VERSION,
                                "crash",
                                "",
                                "",
                                99L,
                                mbe.visualSequence() + 1L,
                                GrandVisualState.STATE_PLAYING,
                                GrandVisualState.EVENT_FLIGHT_TICK,
                                1,
                                145,
                                160,
                                displayAlt,
                                1,
                                List.of(),
                                Map.of("current_altitude_basis", displayAlt, "elapsed_ticks", 145, "active_riders", 1),
                                Map.of()
                        ));
                    }
                });
                teleport(mc, server, crash.getX() - 3.6, FLOOR_Y + 3.4, crash.getZ() - 6.8, -28f, 6f, 6000L);
                waitTicks = 18;
                phase = 25;
            }
            case 25 -> {
                captureScreenshot(mc, "10_crash_3d_rocket_live_flight.png");
                mc.options.hideGui = false;
                BlockPos slots = placedRoots.get("slots");
                teleport(mc, server, slots.getX() + 0.5, FLOOR_Y + 1.0, slots.getZ() - 2.5, 0f, 10f, 6000L);
                server.execute(() -> {
                    ServerPlayer sp = singlePlayer(server);
                    if (sp != null) {
                        try {
                            sp.getClass().getMethod("cobbleDollars$setCobbleDollars", BigInteger.class)
                                    .invoke(sp, BigInteger.valueOf(5000));
                            Object bal = sp.getClass().getMethod("cobbleDollars$getCobbleDollars").invoke(sp);
                            if (bal instanceof BigInteger bi) {
                                observedCobbleDollars = bi.longValue();
                            }
                        } catch (Throwable ex) {
                            LOGGER.warn("Unable to invoke CobbleDollars balance method: {}", ex.toString());
                        }
                        if (sp.serverLevel().getBlockEntity(slots) instanceof CasinoBlockEntity cbe) {
                            cbe.interact(sp, 0);
                        }
                    }
                });
                waitTicks = 20;
                phase = 30;
            }
            case 30 -> {
                if (mc.screen instanceof CasinoTableScreen) {
                    slotsClassicUiOpened = true;
                }
                captureScreenshot(mc, "11_classic_slots_cobbledollars_ui.png");
                if (mc.screen != null) mc.screen.onClose();
                if (performance) {
                    waitTicks = 16;
                    phase = 67;
                    return;
                }
                if (v4Supplement) {
                    mc.getWindow().setWindowed(854, 480);
                    if (!"es_mx".equals(mc.getLanguageManager().getSelected())) {
                        mc.getLanguageManager().setSelected("es_mx");
                        mc.options.languageCode = "es_mx";
                        mc.reloadResourcePacks();
                    }
                    waitTicks = 30;
                    phase = 50;
                } else {
                    mc.options.hideGui = true;
                    phase = 39;
                }
            }
            case 50 -> {
                if (mc.getOverlay() != null) {
                    waitTicks = 6;
                    return;
                }
                if (compactIndex == COMPACT_GAMES.size()) {
                    if (v4CompactOnly) {
                        finishAndStop(mc);
                        return;
                    }
                    mc.getWindow().setWindowed(1280, 720);
                    mc.resizeDisplay();
                    mc.options.hideGui = true;
                    phase = 39;
                    return;
                }
                // Force the smallest logical size so vanilla's auto-scale clamp cannot skip it.
                mc.getWindow().setGuiScale(4);
                runtimeSummary.put("compact_viewport", mc.getWindow().getGuiScaledWidth()
                        + "x" + mc.getWindow().getGuiScaledHeight());
                runtimeSummary.put("compact_locale", mc.getLanguageManager().getSelected());
                String gameId = COMPACT_GAMES.get(compactIndex);
                GameKind kind = java.util.Arrays.stream(GameKind.values())
                        .filter(game -> game.id().equals(gameId)).findFirst().orElseThrow();
                BlockPos root = new BlockPos(11 + 4 * compactIndex, FLOOR_Y, 42);
                teleport(mc, server, root.getX() + 0.5, FLOOR_Y + 1, root.getZ() - 2, 0, 10, 6000L);
                server.execute(() -> {
                    server.overworld().setBlock(root, CasinoBlocks.block(kind).defaultBlockState(), 3);
                    ServerPlayer sp = singlePlayer(server);
                    if (sp != null && sp.serverLevel().getBlockEntity(root) instanceof CasinoBlockEntity table) {
                        table.interact(sp, 0);
                    }
                });
                waitTicks = 16;
                phase = 51;
            }
            case 51 -> {
                String key = COMPACT_GAMES.get(compactIndex++);
                boolean opened = mc.screen instanceof CasinoTableScreen;
                runtimeSummary.put("compact_" + key + "_opened", opened);
                if (opened) {
                    captureScreenshot(mc, "compact_" + key + "_es_mx.png");
                    if (key.equals("slots") && clickButtonMatching(mc, "pagos", "premios", "paytable")) {
                        phase = 52;
                        waitTicks = 8;
                        return;
                    }
                    mc.screen.onClose();
                }
                waitTicks = 8;
                phase = 50;
            }
            case 52 -> {
                captureScreenshot(mc, "compact_slots_paytable_es_mx.png");
                if (mc.screen != null) mc.screen.onClose();
                waitTicks = 8;
                phase = 50;
            }
            case 53 -> {
                mc.options.hideGui = false;
                mc.getWindow().setWindowed(854, 480);
                teleport(mc, server, 16, FLOOR_Y + 1, 37, 0, 0, 6000L);
                waitTicks = 25;
                phase = 50;
            }
            case 39 -> {
                teleport(mc, server, 134, FLOOR_Y + 32, 28, 0f, 50f, 6000L);
                sectionWaits = 0;
                waitTicks = 60;
                phase = 38;
            }
            case 38 -> {
                if (waitingForVenueChunks(mc, 110, 48, 56)) return;
                captureVenue = new VenueBounds(110, 48, 56, 23);
                BlockPos origin = new BlockPos(110, FLOOR_Y, 0);
                server.execute(() -> {
                    var result = measureStructurePlacement(server.overworld(), origin, "salon_royale");
                    salonPlaced = result.success();
                    LOGGER.info("Salón Royale placement: success={}, msg={}", result.success(), result.message());
                });
                aim(mc, server, new StructureView("12_salon_royale_exterior_day.png",
                        128, FLOOR_Y + 25, -31, 134, FLOOR_Y + 8, 19, 6000L));
                phase = 40;
            }
            case 40 -> {
                if (waitingForRenderedSections(mc)) return;
                captureScreenshot(mc, "12_salon_royale_exterior_day.png");
                startBenchmark();
                waitTicks = 50;
                phase = 41;
            }
            case 41 -> {
                stopBenchmark(mc, "03_salon_royale_nbt_building");
                beginBuildingViews(mc, server, "salon_royale", 110, 48, 56, 23,
                        "13_salon_royale_interior_night.png", 42);
            }
            case 42 -> {
                mc.setCameraEntity(mc.player);
                teleport(mc, server, 258, FLOOR_Y + 38, 48, 0f, 50f, 6000L);
                sectionWaits = 0;
                waitTicks = 60;
                phase = 43;
            }
            case 43 -> {
                if (waitingForVenueChunks(mc, 210, 96, 96)) return;
                captureVenue = new VenueBounds(210, 96, 96, 28);
                BlockPos origin = new BlockPos(210, FLOOR_Y, 0);
                server.execute(() -> {
                    var result = measureStructurePlacement(server.overworld(), origin, "grand_royale_palace");
                    palacePlaced = result.success();
                    LOGGER.info("Grand Royale Palace placement: success={}, msg={}", result.success(), result.message());
                });
                aim(mc, server, new StructureView("14_grand_palace_exterior_day.png",
                        239, FLOOR_Y + 42, -52, 258, FLOOR_Y + 12, 28, 6000L));
                phase = 45;
            }
            case 45 -> {
                if (waitingForRenderedSections(mc)) return;
                captureScreenshot(mc, "14_grand_palace_exterior_day.png");
                startBenchmark();
                waitTicks = 50;
                phase = 46;
            }
            case 46 -> {
                stopBenchmark(mc, "04_grand_royale_palace_96x96");
                beginBuildingViews(mc, server, "grand_royale_palace", 210, 96, 96, 28,
                        "15_grand_palace_interior_hall.png", 47);
            }
            case 47 -> finishAndStop(mc);
            case 60 -> {
                startBenchmark();
                waitTicks = 100;
                phase = 61;
            }
            case 61 -> {
                stopBenchmark(mc, "05_one_compact_slots");
                server.execute(() -> place(server.overworld(), "benchmark_slots",
                        MinigameBlocks.classicGrandBlock(GameKind.SLOTS), BENCHMARK_ROOT, Direction.NORTH));
                waitTicks = 60;
                phase = 62;
            }
            case 62 -> {
                startBenchmark();
                waitTicks = 100;
                phase = 63;
            }
            case 63 -> {
                stopBenchmark(mc, "06_one_grand_slots");
                server.execute(() -> {
                    server.overworld().removeBlock(BENCHMARK_ROOT, false);
                    placedRoots.remove("benchmark_slots");
                    buildShowcaseGallery(server);
                });
                waitTicks = 60;
                phase = 3;
            }
            case 64 -> {
                startBenchmark();
                waitTicks = 80;
                phase = 65;
            }
            case 65 -> {
                stopBenchmark(mc, "07_gallery_synthetic_playing_visuals");
                server.execute(() -> setGalleryAnimation(server.overworld(), 0));
                startBenchmark();
                phase = 66;
            }
            case 66 -> {
                if (denseRouteStep < 8) {
                    teleport(mc, server, -9 + denseRouteStep++ * 8.5, FLOOR_Y + 5.5, -3.0, 0f, 18f, 6000L);
                    waitTicks = 12;
                } else {
                    stopBenchmark(mc, "08_gallery_dense_camera_route");
                    teleport(mc, server, 24.5, FLOOR_Y + 14.5, -22.0, 0f, 28f, 18000L);
                    waitTicks = 24;
                    phase = 6;
                }
            }
            case 67 -> {
                startBenchmark();
                phase = 68;
            }
            case 68 -> {
                if (openCloseAttempts == 12) {
                    stopBenchmark(mc, "09_slots_interface_open_close");
                    runtimeSummary.put("slots_interface_open_close_successes", openedScreens);
                    mc.options.hideGui = true;
                    phase = lifecycle ? 70 : 39;
                    return;
                }
                server.execute(() -> {
                    ServerPlayer player = singlePlayer(server);
                    if (player != null && player.serverLevel().getBlockEntity(placedRoots.get("slots"))
                            instanceof CasinoBlockEntity slots) {
                        slots.interact(player, 0);
                    }
                });
                openCloseAttempts++;
                waitTicks = 10;
                phase = 69;
            }
            case 69 -> {
                if (mc.screen instanceof CasinoTableScreen) {
                    openedScreens++;
                    mc.screen.onClose();
                }
                waitTicks = 10;
                phase = 68;
            }
            case 70 -> {
                sampleLifecycleHeap("gallery");
                resourceReload = mc.reloadResourcePacks();
                phase = 71;
            }
            case 71 -> {
                if (!resourceReload.isDone() || mc.getOverlay() != null) {
                    return;
                }
                resourceReload.join();
                sampleLifecycleHeap("resource_reload_" + ++resourceReloads);
                if (resourceReloads < 2) {
                    resourceReload = mc.reloadResourcePacks();
                    return;
                }
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
                sampleLifecycleHeap("world_closed");
                placedRoots.clear();
                worldLaunchStarted = false;
                phase = 72;
                waitTicks = 80;
            }
            case 72 -> {
                sampleLifecycleHeap("new_empty_world");
                runtimeSummary.put("lifecycle_heap_after_gc_bytes", lifecycleHeap);
                finishAndStop(mc);
            }
            case 48 -> {
                if (waitingForRenderedSections(mc)) return;
                captureScreenshot(mc, extraStructureViews.get(structureViewIndex).file());
                structureViewIndex++;
                if (structureViewIndex == extraStructureViews.size()) {
                    phase = nextStructurePhase;
                } else {
                    aim(mc, server, extraStructureViews.get(structureViewIndex));
                }
            }
            default -> finishAndStop(mc);
        }
    }

    private void sampleLifecycleHeap(String stage) {
        // Explicit GC is confined to the lifecycle lab, outside all frame-time samples.
        System.gc();
        var runtime = Runtime.getRuntime();
        lifecycleHeap.put(stage, runtime.totalMemory() - runtime.freeMemory());
    }

    private static GrandStructurePlacer.PlacementResult measureStructurePlacement(
            ServerLevel level, BlockPos origin, String structure) {
        var bean = ManagementFactory.getThreadMXBean();
        var allocation = bean instanceof com.sun.management.ThreadMXBean extended
                && extended.isThreadAllocatedMemoryEnabled() ? extended : null;
        long allocatedBefore = allocation == null ? 0 : allocation.getCurrentThreadAllocatedBytes();
        long started = System.nanoTime();
        var result = GrandStructurePlacer.place(level, origin, structure);
        long elapsed = System.nanoTime() - started;
        long allocated = allocation == null ? -1 : allocation.getCurrentThreadAllocatedBytes() - allocatedBefore;
        LOGGER.info("Structure placement duration {} ns={} thread_allocated_bytes={}", structure, elapsed, allocated);
        return result;
    }

    private void beginBuildingViews(Minecraft mc, IntegratedServer server, String building, int x,
                                    int width, int depth, int height, String nightFile, int nextPhase) {
        double centerX = x + width / 2.0;
        double centerZ = depth / 2.0;
        double exteriorY = FLOOR_Y + height + 14;
        double targetY = FLOOR_Y + 11;
        extraStructureViews = new ArrayList<>(List.of(
                new StructureView(building + "_east_day.png", x + width + 41, exteriorY, centerZ + 10,
                        centerX, targetY, centerZ, 6000L),
                new StructureView(building + "_south_day.png", centerX + 15, exteriorY, depth + 42,
                        centerX, targetY, centerZ, 6000L),
                new StructureView(building + "_west_day.png", x - 41, exteriorY, centerZ + 10,
                        centerX, targetY, centerZ, 6000L),
                new StructureView(building + "_interior_day.png", centerX, FLOOR_Y + 2, 13,
                        centerX, FLOOR_Y + 2.5, centerZ, 6000L),
                new StructureView(nightFile, centerX, FLOOR_Y + 2, 13,
                        centerX, FLOOR_Y + 2.5, centerZ, 18000L)));
        if (structureCapture) {
            extraStructureViews.add(new StructureView(building + "_roof_day.png", centerX, exteriorY + 65, centerZ + 6,
                    centerX, FLOOR_Y + height, centerZ, 6000L));
            extraStructureViews.add(new StructureView(building + "_aerial_day.png", x + width + 36, exteriorY + 36, -36,
                    centerX, targetY, centerZ, 6000L));
        }
        if ((v4Supplement || structureCapture) && building.equals("grand_royale_palace")) {
            extraStructureViews.add(interior(building, "classics", x, 18, 1, 33, 18, 35));
            extraStructureViews.add(interior(building, "mechanisms", x, 76, 1, 39, 76, 41));
            extraStructureViews.add(interior(building, "cards", x, 47, 1, 74, 27, 82));
            extraStructureViews.add(interior(building, "stairs", x, 48, 1, 46, 48, 57));
            extraStructureViews.add(interior(building, "gallery", x, 48, 10, 64, 67, 76));
            extraStructureViews.add(interior(building, "exit", x, 48, 1, 20, 48, 1));
            extraStructureViews.add(new StructureView(building + "_entrance_day.png", centerX, FLOOR_Y + 5, -17,
                    centerX, FLOOR_Y + 4, 8, 6000L));
        } else if (v4Supplement) {
            extraStructureViews.add(interior(building, "west_room", x, 13, 1, 26, 8, 38));
            extraStructureViews.add(interior(building, "east_room", x, 36, 1, 27, 34, 40));
            extraStructureViews.add(interior(building, "stairs", x, 24, 1, 34, 24, 42));
            extraStructureViews.add(interior(building, "gallery", x, 24, 9, 47, 34, 45));
            extraStructureViews.add(interior(building, "exit", x, 24, 1, 20, 24, 1));
        }
        structureViewIndex = 0;
        nextStructurePhase = nextPhase;
        aim(mc, server, extraStructureViews.getFirst());
        phase = 48;
    }

    private StructureView interior(String name, String area, int originX, int x, int y, int z, int targetX, int targetZ) {
        return new StructureView(name + "_" + area + ".png", originX + x + .5, FLOOR_Y + y,
                z + .5, originX + targetX + .5, FLOOR_Y + y + .6, targetZ + .5, 6000L);
    }

    private void aim(Minecraft mc, IntegratedServer server, StructureView view) {
        double dx = view.targetX() - view.x();
        double dz = view.targetZ() - view.z();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        if (structureCapture && captureVenue != null) {
            // Keep the server's chunk stream centred on the venue while the local camera changes angle.
            var venue = captureVenue;
            teleport(mc, server, venue.x() + venue.width() / 2.0, FLOOR_Y + venue.height() + 8,
                    venue.depth() / 2.0, 0, 0, view.time());
            ArmorStand camera = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
            camera.setPos(view.x(), view.y(), view.z());
            float pitch = (float) Math.toDegrees(Math.atan2(camera.getEyeY() - view.targetY(), Math.hypot(dx, dz)));
            camera.setYRot(yaw);
            camera.setXRot(pitch);
            camera.setYHeadRot(yaw);
            camera.setOldPosAndRot();
            mc.setCameraEntity(camera);
        } else {
            float pitch = (float) Math.toDegrees(Math.atan2(view.y() + 1.62 - view.targetY(), Math.hypot(dx, dz)));
            teleport(mc, server, view.x(), view.y(), view.z(), yaw, pitch, view.time());
        }
        venueImage = view.file();
        requestedVenueRebuilds.clear();
        venueReadyFrame = -1;
        sectionWaits = 0;
        waitTicks = 70;
    }

    private boolean waitingForVenueChunks(Minecraft mc, int x, int width, int depth) {
        for (int chunkX = x >> 4; chunkX <= (x + width - 1) >> 4; chunkX++) {
            for (int chunkZ = 0; chunkZ <= (depth - 1) >> 4; chunkZ++) {
                if (!mc.level.hasChunk(chunkX, chunkZ)) {
                    if (sectionWaits++ >= 30) {
                        throw new IllegalStateException("Venue chunks did not reach the client before placement");
                    }
                    waitTicks = 10;
                    return true;
                }
            }
        }
        return false;
    }

    private boolean waitingForRenderedSections(Minecraft mc) {
        if (structureCapture && captureVenue != null) {
            return waitForVisibleVenue(mc);
        }
        if (mc.levelRenderer.hasRenderedAllSections()) return false;
        if (sectionWaits++ == (v4Supplement ? 24 : 12)) {
            LOGGER.warn("Screenshot phase {} reached the section rendering timeout", phase);
            return false;
        }
        waitTicks = 10;
        return true;
    }

    private boolean waitForVisibleVenue(Minecraft mc) {
        VenueBounds venue = captureVenue;
        int visible = 0;
        int absentChunks = 0;
        List<BlockPos> missingMeshes = new ArrayList<>();
        var frustum = mc.levelRenderer.cullingFrustum;
        if (frustum != null) {
            for (int x = venue.x() >> 4; x <= (venue.x() + venue.width() - 1) >> 4; x++) {
                for (int z = 0; z <= (venue.depth() - 1) >> 4; z++) {
                    for (int y = FLOOR_Y >> 4; y <= (FLOOR_Y + venue.height() - 1) >> 4; y++) {
                        BlockPos start = new BlockPos(x * 16, y * 16, z * 16);
                        if (frustum.isVisible(new net.minecraft.world.phys.AABB(
                                start.getX(), start.getY(), start.getZ(),
                                start.getX() + 16, start.getY() + 16, start.getZ() + 16))) {
                            visible++;
                            if (!mc.level.hasChunk(x, z)) {
                                absentChunks++;
                            } else if (!mc.levelRenderer.isSectionCompiled(start)) {
                                missingMeshes.add(start);
                            }
                        }
                    }
                }
            }
        }
        int missing = absentChunks + missingMeshes.size();
        boolean placed = venue.x() == 110 ? salonPlaced : palacePlaced;
        boolean ready = visible > 0 && missing == 0 && placed;
        if (ready) {
            if (venueReadyFrame < 0) {
                venueReadyFrame = capturedRenderFrames;
            }
            // The screenshot reads the previous render target, so allow freshly uploaded meshes to be drawn first.
            if (capturedRenderFrames - venueReadyFrame < 3) {
                waitTicks = 2;
                return true;
            }
        } else {
            venueReadyFrame = -1;
        }
        if (!ready && sectionWaits++ < 90) {
            if (placed && sectionWaits >= 5 && !missingMeshes.isEmpty()) {
                rebuildVenueMeshes(mc.levelRenderer, missingMeshes);
            }
            waitTicks = 10;
            return true;
        }
        venueReadiness.put(venueImage, Map.of("status", ready ? "PASS" : "FAIL",
                "visible_sections", visible, "missing_sections", missing,
                "absent_chunk_sections", absentChunks, "missing_meshes", missingMeshes.size(),
                "explicit_rebuilds", requestedVenueRebuilds.size()));
        if (!ready) {
            LOGGER.warn("Venue image {} had {} unavailable sections out of {}", venueImage, missing, visible);
        }
        return false;
    }

    private void rebuildVenueMeshes(LevelRenderer renderer, List<BlockPos> missingMeshes) {
        try {
            // The development capture harness can request a mesh for a loaded section beyond the normal draw queue.
            var viewArea = LevelRenderer.class.getDeclaredField("viewArea");
            var getSection = ViewArea.class.getDeclaredMethod("getRenderSectionAt", BlockPos.class);
            viewArea.setAccessible(true);
            getSection.setAccessible(true);
            Object area = viewArea.get(renderer);
            var cache = new RenderRegionCache();
            int requested = 0;
            for (BlockPos position : missingMeshes) {
                var section = (SectionRenderDispatcher.RenderSection) getSection.invoke(area, position);
                if (section != null && requestedVenueRebuilds.add(position)) {
                    section.compileSync(cache);
                    if (++requested == 4) {
                        break;
                    }
                }
            }
            if (requested > 0) {
                renderer.getSectionRenderDispatcher().uploadAllPendingUploads();
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unable to request capture-only venue meshes", error);
        }
    }

    private void buildShowcaseGallery(IntegratedServer server) {
        ServerLevel level = server.overworld();
        // Polished deepslate & quartz showcase plaza
        for (int x = -22; x <= 68; x++) {
            for (int z = -12; z <= 58; z++) {
                boolean border = (x == -22 || x == 68 || z == -12 || z == 58 || (x % 12 == 0) || (z % 12 == 0));
                level.setBlock(new BlockPos(x, FLOOR_Y - 1, z),
                        (border ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_DEEPSLATE).defaultBlockState(), 2);
            }
        }

        // Row 1 (z=0): Hero Spotlight — Crash, Slots, Royale Doorman, Royale Vitrine, Royale Reception, Chandelier (high)
        place(level, "crash", MinigameBlocks.rootBlock(MinigameId.CRASH), new BlockPos(-10, FLOOR_Y, 2), Direction.NORTH);
        place(level, "slots", MinigameBlocks.classicGrandBlock(GameKind.SLOTS), new BlockPos(2, FLOOR_Y, 2), Direction.NORTH);
        place(level, "royale_automaton_grand", MinigameBlocks.furnitureBlock("royale_automaton_grand"), new BlockPos(7, FLOOR_Y, 2), Direction.NORTH);
        place(level, "royale_vitrine", MinigameBlocks.furnitureBlock("royale_vitrine"), new BlockPos(13, FLOOR_Y, 2), Direction.NORTH);
        place(level, "royale_reception", MinigameBlocks.furnitureBlock("royale_reception"), new BlockPos(21, FLOOR_Y, 2), Direction.NORTH);
        place(level, "royale_chandelier", MinigameBlocks.furnitureBlock("royale_chandelier"), new BlockPos(14, FLOOR_Y + 6, 2), Direction.NORTH);

        // Row 2 (z=12): Classics & Sibling Comparison — Blackjack, Poker, Omaha, Continental, Liberty
        place(level, "blackjack", MinigameBlocks.classicGrandBlock(GameKind.BLACKJACK), new BlockPos(-12, FLOOR_Y, 13), Direction.NORTH);
        place(level, "poker", MinigameBlocks.classicGrandBlock(GameKind.POKER), new BlockPos(0, FLOOR_Y, 13), Direction.NORTH);
        place(level, "omaha", MinigameBlocks.rootBlock(MinigameId.OMAHA), new BlockPos(11, FLOOR_Y, 13), Direction.NORTH);
        place(level, "european_roulette", MinigameBlocks.classicGrandBlock(GameKind.EUROPEAN_ROULETTE), new BlockPos(22, FLOOR_Y, 13), Direction.NORTH);
        place(level, "american_roulette", MinigameBlocks.classicGrandBlock(GameKind.AMERICAN_ROULETTE), new BlockPos(33, FLOOR_Y, 13), Direction.NORTH);

        // Row 3 (z=24): Mechanical, Astral & Vault — Coin Flip, Chuck-a-Luck, Boule, Limbo, Mines
        place(level, "coin_flip", MinigameBlocks.rootBlock(MinigameId.COIN_FLIP), new BlockPos(-12, FLOOR_Y, 24), Direction.NORTH);
        place(level, "chuck_a_luck", MinigameBlocks.rootBlock(MinigameId.CHUCK_A_LUCK), new BlockPos(-3, FLOOR_Y, 24), Direction.NORTH);
        place(level, "boule", MinigameBlocks.rootBlock(MinigameId.BOULE), new BlockPos(7, FLOOR_Y, 24), Direction.NORTH);
        place(level, "limbo", MinigameBlocks.rootBlock(MinigameId.LIMBO), new BlockPos(18, FLOOR_Y, 24), Direction.NORTH);
        place(level, "mines", MinigameBlocks.rootBlock(MinigameId.MINES), new BlockPos(29, FLOOR_Y, 24), Direction.NORTH);

        // Row 4 (z=35): Royal Card Chambers — Hi-Lo, Red Dog, Fan-Tan, Andar Bahar, Stud
        place(level, "hilo", MinigameBlocks.rootBlock(MinigameId.HILO), new BlockPos(-12, FLOOR_Y, 35), Direction.NORTH);
        place(level, "red_dog", MinigameBlocks.rootBlock(MinigameId.RED_DOG), new BlockPos(-3, FLOOR_Y, 35), Direction.NORTH);
        place(level, "fan_tan", MinigameBlocks.rootBlock(MinigameId.FAN_TAN), new BlockPos(6, FLOOR_Y, 35), Direction.NORTH);
        place(level, "andar_bahar", MinigameBlocks.rootBlock(MinigameId.ANDAR_BAHAR), new BlockPos(16, FLOOR_Y, 35), Direction.NORTH);
        place(level, "stud", MinigameBlocks.rootBlock(MinigameId.STUD), new BlockPos(27, FLOOR_Y, 35), Direction.NORTH);

        // Row 5 (z=3..40 east flank): Remaining 10 Palace Furnishings
        place(level, "royale_settee", MinigameBlocks.furnitureBlock("royale_settee"), new BlockPos(36, FLOOR_Y, 2), Direction.NORTH);
        place(level, "royale_screen", MinigameBlocks.furnitureBlock("royale_screen"), new BlockPos(43, FLOOR_Y, 2), Direction.NORTH);
        place(level, "royale_column", MinigameBlocks.furnitureBlock("royale_column"), new BlockPos(49, FLOOR_Y, 2), Direction.NORTH);
        place(level, "royale_floor_lamp", MinigameBlocks.furnitureBlock("royale_floor_lamp"), new BlockPos(54, FLOOR_Y, 2), Direction.NORTH);
        place(level, "royale_carpet", MinigameBlocks.furnitureBlock("royale_carpet"), new BlockPos(59, FLOOR_Y, 2), Direction.NORTH);
        place(level, "royale_table_perch", MinigameBlocks.furnitureBlock("royale_table_perch"), new BlockPos(54, FLOOR_Y, 7), Direction.NORTH);
        place(level, "royale_sign_royale", MinigameBlocks.furnitureBlock("royale_sign_royale"), new BlockPos(43, FLOOR_Y, 13), Direction.NORTH);
        place(level, "royale_sign_classic", MinigameBlocks.furnitureBlock("royale_sign_classic"), new BlockPos(48, FLOOR_Y, 13), Direction.NORTH);
        place(level, "royale_sign_cards", MinigameBlocks.furnitureBlock("royale_sign_cards"), new BlockPos(53, FLOOR_Y, 13), Direction.NORTH);
        place(level, "royale_sign_mechanisms", MinigameBlocks.furnitureBlock("royale_sign_mechanisms"), new BlockPos(58, FLOOR_Y, 13), Direction.NORTH);

        // Row 6 (z=48): 4-Facing rotation test (N, E, S, W) using Slots Grand & Doorman
        Direction[] dirs = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        for (int i = 0; i < dirs.length; i++) {
            place(level, "facing_slots_" + dirs[i].getName(), MinigameBlocks.classicGrandBlock(GameKind.SLOTS),
                    new BlockPos(-4 + i * 7, FLOOR_Y, 48), dirs[i]);
        }
        LOGGER.info("Placed {} assemblies in live Showcase Gallery!", placedRoots.size());
    }

    private void place(ServerLevel level, String key, AbstractGrandMultiblock block, BlockPos root, Direction facing) {
        level.setBlock(root, block.stateFor(facing, block.spec().rootPart()), 3);
        block.placeSecondaryParts(level, root, facing);
        placedRoots.put(key, root);
    }

    private void setGalleryAnimation(ServerLevel level, int phase) {
        placedRoots.forEach((key, pos) -> {
            if (key.startsWith("facing_")) {
                return;
            }
            switch (level.getBlockEntity(pos)) {
                case CasinoBlockEntity classic -> classic.visual(phase, 1, 100);
                case MinigameBlockEntity grand when grand.getBlockState().getBlock() instanceof AbstractGrandMultiblock block
                        && block.spec().isGame() -> grand.updateVisual(phase, 1, 0, 100);
                case null, default -> { }
            }
        });
    }

    private void populateHotbar(IntegratedServer server) {
        ServerPlayer sp = singlePlayer(server);
        if (sp == null) return;
        ItemStack[] items = {
                new ItemStack(MinigameBlocks.rootBlock(MinigameId.CRASH)),
                new ItemStack(MinigameBlocks.classicGrandBlock(GameKind.SLOTS)),
                new ItemStack(MinigameBlocks.classicGrandBlock(GameKind.BLACKJACK)),
                new ItemStack(MinigameBlocks.classicGrandBlock(GameKind.POKER)),
                new ItemStack(MinigameBlocks.rootBlock(MinigameId.OMAHA)),
                new ItemStack(MinigameBlocks.rootBlock(MinigameId.MINES)),
                new ItemStack(MinigameBlocks.rootBlock(MinigameId.LIMBO)),
                new ItemStack(MinigameBlocks.furnitureBlock("royale_automaton_grand")),
                new ItemStack(MinigameBlocks.furnitureBlock("royale_vitrine")),
        };
        for (int i = 0; i < items.length; i++) {
            sp.getInventory().setItem(i, items[i]);
        }
        sp.getInventory().selected = 0;
    }

    private boolean hasButtonMatching(Minecraft mc, String... needles) {
        if (mc.screen == null) return false;
        for (GuiEventListener child : mc.screen.children()) {
            if (child instanceof Button btn && btn.active && btn.visible) {
                String label = btn.getMessage().getString().toLowerCase(Locale.ROOT);
                for (String needle : needles) {
                    if (label.contains(needle)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean clickButtonMatching(Minecraft mc, String... needles) {
        if (mc.screen == null) return false;
        for (GuiEventListener child : mc.screen.children()) {
            if (child instanceof Button btn && btn.active && btn.visible) {
                String label = btn.getMessage().getString().toLowerCase(Locale.ROOT);
                for (String needle : needles) {
                    if (label.contains(needle)) {
                        LOGGER.info("QA clicking button '{}' on {}", label, mc.screen.getClass().getSimpleName());
                        btn.onPress();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void teleport(Minecraft mc, IntegratedServer server, double x, double y, double z, float yaw, float pitch, long dayTime) {
        server.execute(() -> {
            ServerLevel level = server.overworld();
            level.setDayTime(dayTime);
            ServerPlayer sp = singlePlayer(server);
            if (sp != null) {
                sp.getAbilities().mayfly = true;
                sp.getAbilities().flying = (y > FLOOR_Y + 1.5);
                sp.onUpdateAbilities();
                sp.teleportTo(level, x, y, z, yaw, pitch);
            }
        });
        if (mc.player != null) {
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.setYHeadRot(yaw);
        }
    }

    private static ServerPlayer singlePlayer(IntegratedServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        return players.isEmpty() ? null : players.get(0);
    }

    private void startBenchmark() {
        frameTimesMs.clear();
        lastFrameNs = 0L;
        recordingFrames = true;
    }

    private void stopBenchmark(Minecraft mc, String sceneName) {
        recordingFrames = false;
        if (performance && (mc.getWindow().getWidth() != width || mc.getWindow().getHeight() != height)) {
            throw new IllegalStateException("Unexpected performance framebuffer "
                    + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
        }
        double[] samples = frameTimesMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double avgMs = samples.length == 0 ? 0 : Arrays.stream(samples).average().orElse(0);
        double p50 = samples.length == 0 ? 0 : samples[samples.length / 2];
        double p95 = samples.length == 0 ? 0 : samples[Math.min(samples.length - 1, (int) (samples.length * 0.95))];
        double p99 = samples.length == 0 ? 0 : samples[Math.min(samples.length - 1, (int) (samples.length * 0.99))];
        double avgFps = avgMs > 0 ? 1000.0 / avgMs : mc.getFps();
        int slowFrames = Math.max(1, (int) Math.ceil(samples.length * 0.01));
        double slowFrameMs = samples.length == 0 ? 0 :
                Arrays.stream(samples, samples.length - slowFrames, samples.length).average().orElseThrow();
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long maxMb = rt.maxMemory() / (1024 * 1024);
        int loadedBlockEntities = countLoadedBlockEntities(mc);

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("scene", sceneName);
        row.put("frames_sampled", samples.length);
        row.put("avg_fps", Math.round(avgFps * 10.0) / 10.0);
        row.put("one_percent_low_fps", slowFrameMs == 0 ? null : 1000.0 / slowFrameMs);
        row.put("framebuffer_width", mc.getWindow().getWidth());
        row.put("framebuffer_height", mc.getWindow().getHeight());
        row.put("avg_frame_ms", Math.round(avgMs * 100.0) / 100.0);
        row.put("p50_frame_ms", Math.round(p50 * 100.0) / 100.0);
        row.put("p95_frame_ms", Math.round(p95 * 100.0) / 100.0);
        row.put("p99_frame_ms", Math.round(p99 * 100.0) / 100.0);
        row.put("jvm_heap_used_mb", usedMb);
        row.put("jvm_heap_max_mb", maxMb);
        row.put("loaded_casino_block_entities", loadedBlockEntities);
        benchResults.add(row);
        LOGGER.info("Benchmark [{}]: frames={}, avgFPS={}, p95={}ms, p99={}ms, heap={}MB, casinoBEs={}",
                sceneName, samples.length, row.get("avg_fps"), row.get("p95_frame_ms"), row.get("p99_frame_ms"), usedMb, loadedBlockEntities);
    }

    private int countLoadedBlockEntities(Minecraft mc) {
        if (mc.getSingleplayerServer() == null) return 0;
        ServerLevel level = mc.getSingleplayerServer().overworld();
        int count = 0;
        // Count loaded chunks in 16-chunk radius around player
        BlockPos center = mc.player != null ? mc.player.blockPosition() : BlockPos.ZERO;
        int cx0 = (center.getX() >> 4) - 10;
        int cz0 = (center.getZ() >> 4) - 10;
        for (int cx = cx0; cx <= cx0 + 20; cx++) {
            for (int cz = cz0; cz <= cz0 + 20; cz++) {
                if (level.hasChunk(cx, cz)) {
                    for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values()) {
                        if (be instanceof CasinoBlockEntity || be instanceof MinigameBlockEntity) {
                            count++;
                        }
                    }
                }
            }
        }
        return count;
    }

    private void captureScreenshot(Minecraft mc, String filename) {
        try {
            Files.createDirectories(outDir);
            Path target = outDir.resolve(filename);
            try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                img.writeToFile(target);
            }
            screenshotsCaptured.add(filename);
            LOGGER.info("Captured real in-game screenshot: {}", target);
        } catch (IOException ex) {
            LOGGER.error("Failed to save screenshot {}", filename, ex);
        }
    }

    private void finishAndStop(Minecraft mc) {
        if (done) return;
        done = true;
        try {
            Files.createDirectories(outDir);
            Files.createDirectories(perfDir);
            runtimeSummary.put("minecraft_version", "1.21.1");
            runtimeSummary.put("renderer", com.mojang.blaze3d.platform.GlUtil.getRenderer());
            runtimeSummary.put("assemblies_placed", placedRoots.size());
            runtimeSummary.put("crash_ui_opened", crashUiOpened);
            runtimeSummary.put("crash_live_ascent_confirmed", crashLiveAscentConfirmed);
            runtimeSummary.put("crash_live_max_altitude_basis", crashLiveMaxAltObserved);
            runtimeSummary.put("crash_manual_eject_clicked", crashManualEjectAccepted);
            runtimeSummary.put("classic_slots_cobbledollars_ui_opened", slotsClassicUiOpened);
            runtimeSummary.put("cobbledollars_live_balance_verified", observedCobbleDollars);
            runtimeSummary.put("salon_royale_placed", salonPlaced);
            runtimeSummary.put("grand_royale_palace_placed", palacePlaced);
            runtimeSummary.put("screenshots_captured", screenshotsCaptured);
            runtimeSummary.put("venue_capture_readiness", venueReadiness);

            var gson = new GsonBuilder().setPrettyPrinting().create();
            Files.writeString(outDir.resolve("qa_runtime_summary.json"), gson.toJson(runtimeSummary) + "\n");
            Files.writeString(perfDir.resolve("client_benchmark_v3.2.json"), gson.toJson(benchResults) + "\n");

            StringBuilder csv = new StringBuilder("scene,frames_sampled,avg_fps,avg_frame_ms,p50_frame_ms,p95_frame_ms,p99_frame_ms,jvm_heap_used_mb,jvm_heap_max_mb,loaded_casino_block_entities\n");
            for (Map<String, Object> r : benchResults) {
                csv.append(String.format(Locale.ROOT, "%s,%s,%s,%s,%s,%s,%s,%s,%s,%s%n",
                        r.get("scene"), r.get("frames_sampled"), r.get("avg_fps"), r.get("avg_frame_ms"),
                        r.get("p50_frame_ms"), r.get("p95_frame_ms"), r.get("p99_frame_ms"),
                        r.get("jvm_heap_used_mb"), r.get("jvm_heap_max_mb"), r.get("loaded_casino_block_entities")));
            }
            Files.writeString(perfDir.resolve("client_benchmark_v3.2.csv"), csv.toString());
            LOGGER.info("QA reports written cleanly. Stopping Minecraft client.");
        } catch (IOException ex) {
            LOGGER.error("Failed writing QA reports", ex);
        }
        mc.stop();
    }
}
