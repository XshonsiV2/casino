package com.xshonsi.cobbleroyale.qa;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.NativeImage;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.client.screen.CasinoTableScreen;
import com.xshonsi.cobbleroyale.client.screen.RouletteScreenLayout;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandTableScreen;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteBoardGeometry;
import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlock;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * Dev-only live Minecraft 1.21.1 Full 17-Game Real Playthrough QA Harness.
 * Exercises genuine client block right-click (useItemOn), real GUI buttons/board clicks,
 * real C2S/S2C network packets, real server RNG/economy/visual sync, and real screenshots.
 * NEVER mutates round results, phases, revisions, balances, or poses to fake a playthrough.
 */
public final class GrandFullPlaythroughQa {
    private static final Logger LOGGER = LoggerFactory.getLogger("CobbleRoyaleFullQA");
    private static final int FLOOR_Y = -60;
    private static final BigInteger INITIAL_QA_BALANCE = BigInteger.valueOf(10_000);

    private final Path outRoot;

    GrandFullPlaythroughQa() {
        this(Path.of(System.getProperty("cobbleroyale.qa.playthrough", "build/qa/full_playthrough")));
    }

    private GrandFullPlaythroughQa(Path outRoot) {
        this.outRoot = outRoot;
    }

    public static void startProfileQa() {
        var output = Path.of("screenshots", "royale-playthrough-" + System.currentTimeMillis());
        new GrandFullPlaythroughQa(output).initialize();
    }

    private final Map<String, BlockPos> placedRoots = new LinkedHashMap<>();
    private final Map<String, BlockPos> interactTargets = new LinkedHashMap<>();
    private final Map<String, Vec3> approachPoints = new LinkedHashMap<>();
    private final Map<String, Vec3> modelCenters = new LinkedHashMap<>();
    private final Map<String, Object> fullReport = new LinkedHashMap<>();
    private final Map<String, Map<String, Object>> gameRecords = new LinkedHashMap<>();
    private final boolean compact = Boolean.getBoolean("cobbleroyale.qa.compact");
    private final int width = Integer.getInteger("cobbleroyale.qa.width", 1280);
    private final int height = Integer.getInteger("cobbleroyale.qa.height", 720);
    private final int scale = Integer.getInteger("cobbleroyale.qa.scale", 2);
    private final long[] frameTimes = new long[16_384];
    private int frameSamples;
    private long lastFrameTime;
    private final Map<String, Object> transversalRecords = new LinkedHashMap<>();

    private final List<TaskRunner> tasks = new ArrayList<>();
    private int currentTaskIndex = -1;
    private boolean worldLaunchStarted;
    private boolean initializedTasks;
    private boolean done;
    private String worldName = "";
    private int globalTick;
    private long renderedFrames;
    private long terminalFrame = -1;

    // Shared per-task scratch state
    private int subStep;
    private int subWait;
    private int subGuard;
    private int subCounter;
    private long refLong;
    private int refInt;
    private BigInteger balanceBefore = BigInteger.ZERO;
    private int pointsBefore;
    private boolean flagA;
    private boolean flagB;
    private boolean reopeningWallet;
    private int restartDeadline;
    private BigInteger expectedRestartBalance;
    private PlayerWitness.Witness expectedRestartWitness;
    private CompletableFuture<Void> languageReload;
    private long languageReloadStarted;
    private final List<Map<String, Object>> scratchSamples = new ArrayList<>();

    @FunctionalInterface
    private interface TaskRunner {
        boolean tick(Minecraft mc, IntegratedServer server);
    }

    void initialize() {
        LOGGER.info("GrandFullPlaythroughQa initialized (outRoot={})", outRoot);
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        WorldRenderEvents.END.register(context -> {
            renderedFrames++;
            long now = System.nanoTime();
            if (lastFrameTime != 0L) {
                frameTimes[frameSamples++ % frameTimes.length] = now - lastFrameTime;
            }
            lastFrameTime = now;
        });
    }

    private void onClientTick(Minecraft mc) {
        if (done) {
            return;
        }
        globalTick++;
        try {
            if (reopeningWallet) {
                verifyReopenedWallet(mc);
                return;
            }
            if (!worldLaunchStarted) {
                if (mc.screen instanceof TitleScreen) {
                    worldLaunchStarted = true;
                    configureClient(mc);
                    worldName = "v32_full_playthrough_" + System.currentTimeMillis();
                    GameRules rules = new GameRules();
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                    rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                    LevelSettings settings = new LevelSettings(
                            worldName, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                            WorldDataConfiguration.DEFAULT
                    );
                    WorldOptions opts = new WorldOptions(320017L, false, false);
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
            mc.getToasts().clear();

            if (!initializedTasks) {
                initializedTasks = true;
                registerAllTasks();
                advanceToNextTask();
            }

            if (subWait > 0) {
                subWait--;
                return;
            }

            if (currentTaskIndex >= 0 && currentTaskIndex < tasks.size()) {
                boolean finished = tasks.get(currentTaskIndex).tick(mc, mc.getSingleplayerServer());
                if (finished) {
                    writeReport();
                    advanceToNextTask();
                }
            } else if (gameRecords.values().stream().anyMatch(game -> game.containsKey("economy_game_id"))) {
                reopenWallet(mc, mc.getSingleplayerServer());
            } else {
                finishAndStop(mc);
            }
        } catch (Throwable t) {
            LOGGER.error("Unhandled QA harness error at task {} subStep {}", currentTaskIndex, subStep, t);
            fullReport.put("fatal_error", t.toString());
            finishAndStop(mc);
        }
    }

    private void reopenWallet(Minecraft mc, IntegratedServer server) {
        expectedRestartBalance = readBalanceSafe(server);
        expectedRestartWitness = server.submit(() -> ((PlayerWitness) singlePlayer(server)).cobbleroyale$getWitness()).join();
        reopeningWallet = true;
        restartDeadline = globalTick + 1600;
        LOGGER.info("Stopping and reopening the funded QA world with wallet witness {}", expectedRestartWitness.operation());
        mc.level.disconnect();
        mc.disconnect(new TitleScreen());
        mc.createWorldOpenFlows().openWorld(worldName, () -> {
            fullReport.put("fatal_error", "The saved funded QA world failed to reopen");
            finishAndStop(mc);
        });
    }

    private void verifyReopenedWallet(Minecraft mc) {
        if (globalTick >= restartDeadline) {
            fullReport.put("fatal_error", "The funded QA world's economy did not become ready after restart");
            finishAndStop(mc);
            return;
        }
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || mc.level == null || mc.player == null) {
            return;
        }
        CasinoServer runtime = CobbleRoyale.runtime(server);
        if (runtime == null || !runtime.canWager()) {
            return;
        }
        var stats = server.submit(() -> runtime.economy().diagnostics()).thenCompose(future -> future).join();
        if (stats.journal() == null || stats.journal().openRounds() != 0 || stats.journal().pendingOperations() != 0) {
            fullReport.put("fatal_error", "The reopened journal still has unresolved rounds or operations");
            finishAndStop(mc);
            return;
        }
        var witness = server.submit(() -> ((PlayerWitness) singlePlayer(server)).cobbleroyale$getWitness()).join();
        BigInteger balance = readBalanceSafe(server);
        boolean matches = balance.equals(expectedRestartBalance) && witness.equals(expectedRestartWitness)
                && stats.journal().identity().equals(witness.journal());
        fullReport.put("wallet_restart", Map.of("matches", matches, "balance", balance.toString(),
                "witness_operation", witness.operation(), "journal_identity", stats.journal().identity().toString()));
        if (!matches) {
            fullReport.put("fatal_error", "The reloaded wallet or witness differs from the pre-restart value");
        }
        finishAndStop(mc);
    }

    private void advanceToNextTask() {
        currentTaskIndex++;
        subStep = 0;
        subWait = 0;
        subGuard = 0;
        subCounter = 0;
        refLong = 0L;
        refInt = 0;
        balanceBefore = BigInteger.ZERO;
        pointsBefore = 0;
        flagA = false;
        flagB = false;
        terminalFrame = -1;
        scratchSamples.clear();
    }

    private void configureClient(Minecraft mc) {
        mc.options.fullscreen().set(false);
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(120);
        mc.options.renderDistance().set(10);
        mc.options.guiScale().set(scale);
        mc.options.fov().set(70);
        mc.options.hideGui = false;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.getWindow().setWindowed(width, height);
    }

    private void registerAllTasks() {
        // 0. Build plaza, fund test player, snapshot initial world backup
        tasks.add(this::taskSetupWorld);
        Map<String, TaskRunner> games = new LinkedHashMap<>();
        games.put("16", this::taskPlayCrash);
        games.put("01", this::taskPlaySlots);
        games.put("02", this::taskPlayBlackjack);
        games.put("03", this::taskPlayPoker);
        games.put("04", (mc, srv) -> taskPlayRoulette(mc, srv, false));
        games.put("05", (mc, srv) -> taskPlayRoulette(mc, srv, true));
        games.put("06", this::taskPlayCoinFlip);
        games.put("07", this::taskPlayHiLo);
        games.put("08", this::taskPlayChuckALuck);
        games.put("09", this::taskPlayRedDog);
        games.put("10", this::taskPlayFanTan);
        games.put("11", this::taskPlayAndarBahar);
        games.put("12", this::taskPlayBoule);
        games.put("13", this::taskPlayStud);
        games.put("14", this::taskPlayMines);
        games.put("15", this::taskPlayLimbo);
        games.put("17", this::taskPlayOmaha);
        String selection = System.getProperty("cobbleroyale.qa.games", "").trim();
        List<String> selected = selection.isEmpty()
                ? (compact ? List.of("01", "02", "03", "04", "05") : List.copyOf(games.keySet()))
                : Stream.of(selection.split(",", -1)).map(String::trim).distinct().toList();
        if (!games.keySet().containsAll(selected)) {
            throw new IllegalArgumentException("Unknown QA game in " + selected + "; use IDs 01 through 17");
        }
        if (compact && selected.stream().anyMatch(id -> Integer.parseInt(id) > 5)) {
            throw new IllegalArgumentException("Choose games 01–05 for compact playthrough");
        }
        fullReport.put("selected_games", selected);
        fullReport.put("compact", compact);
        selected.forEach(id -> tasks.add(games.get(id)));
        if (!compact && Boolean.getBoolean("cobbleroyale.qa.transversal")) {
            tasks.add(this::taskTransversalQa);
        }
    }

    // =========================================================================
    // TASK 0: WORLD SETUP & INITIAL WORLD BACKUP
    // =========================================================================
    private boolean taskSetupWorld(Minecraft mc, IntegratedServer server) {
        switch (subStep) {
            case 0 -> {
                // Record environment metadata
                Map<String, Object> env = new LinkedHashMap<>();
                env.put("timestamp_utc", Instant.now().toString());
                env.put("minecraft_version", "1.21.1");
                env.put("java_version", System.getProperty("java.version"));
                env.put("os", System.getProperty("os.name") + " " + System.getProperty("os.arch"));
                env.put("window_size", mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
                if (scale > 0) {
                    mc.getWindow().setGuiScale(scale);
                }
                env.put("gui_scale", scale);
                env.put("logical_size", mc.getWindow().getGuiScaledWidth() + "x" + mc.getWindow().getGuiScaledHeight());
                env.put("language", mc.getLanguageManager().getSelected());
                env.put("world_name", worldName);
                Map<String, String> mods = new LinkedHashMap<>();
                for (String modId : List.of("cobbleroyale", "fabricloader", "fabric-api", "cobblemon", "cobbledollars")) {
                    FabricLoader.getInstance().getModContainer(modId)
                            .ifPresent(c -> mods.put(modId, c.getMetadata().getVersion().getFriendlyString()));
                }
                env.put("mod_versions", mods);
                fullReport.put("environment", env);

                server.submit(() -> buildPlaythroughPlaza(server)).join();
                subWait = 40;
                subStep = 1;
            }
            case 1 -> {
                // Wait for CasinoEconomy availability
                CasinoServer runtime = CobbleRoyale.runtime(server);
                if (runtime == null || !runtime.canWager()) {
                    if (++subGuard > 200) {
                        LOGGER.error("CasinoEconomy did not become available within 200 ticks!");
                        fullReport.put("economy_ready", false);
                        return true;
                    }
                    subWait = 5;
                    return false;
                }
                fullReport.put("economy_ready", true);
                server.execute(() -> {
                    ServerPlayer sp = singlePlayer(server);
                    if (sp != null) {
                        setCobbleDollars(sp, INITIAL_QA_BALANCE);
                        sp.getInventory().clearContent();
                        server.getPlayerList().saveAll();
                        server.saveEverything(false, true, true);
                    }
                });
                subWait = 25;
                subStep = 2;
            }
            case 2 -> {
                // Copy initial clean QA world backup
                server.execute(() -> {
                    try {
                        Path worldRoot = server.getWorldPath(LevelResource.ROOT);
                        Path backupDir = mc.gameDirectory.toPath().resolve("qa_world_initial_backup_" + worldName);
                        copyDirectoryClean(worldRoot, backupDir);
                        fullReport.put("initial_world_backup", backupDir.toString());
                        LOGGER.info("Saved initial clean QA world backup to {}", backupDir);
                    } catch (IOException ex) {
                        LOGGER.warn("Failed copying initial world backup: {}", ex.toString());
                    }
                });
                // Overview screenshot
                mc.options.hideGui = true;
                teleport(mc, server, 24.0, FLOOR_Y + 22.0, -28.0, 0f, 36f);
                subWait = 25;
                subStep = 3;
            }
            case 3 -> {
                capture(mc, "00_setup", "00_qa_plaza_overview.png");
                mc.options.hideGui = false;
                // Log starting balance and diagnostics
                CasinoServer runtime = CobbleRoyale.runtime(server);
                ServerPlayer sp = singlePlayer(server);
                if (runtime != null && sp != null) {
                    BigInteger bal = readBalanceSafe(server);
                    fullReport.put("initial_cobbledollars", bal.toString());
                    LOGGER.info("QA Plaza ready! Test player CobbleDollars = {}", bal);
                }
                return true;
            }
        }
        return false;
    }

    private void buildPlaythroughPlaza(IntegratedServer server) {
        ServerLevel level = server.overworld();
        level.setDayTime(6000L);
        // Clean spacious plaza (-20..88, -16..76)
        for (int x = -20; x <= 88; x++) {
            for (int z = -16; z <= 76; z++) {
                boolean border = (x == -20 || x == 88 || z == -16 || z == 76 || x % 14 == 0 || z % 14 == 0);
                level.setBlock(new BlockPos(x, FLOOR_Y - 1, z),
                        (border ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_DEEPSLATE).defaultBlockState(), 2);
                // Clear air above
                for (int y = 0; y <= 6; y++) {
                    BlockPos p = new BlockPos(x, FLOOR_Y + y, z);
                    if (!level.getBlockState(p).isAir()) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
        // Row 1 (z=0): 5 Grand Classics with generous 14-block spacing
        placeGrand(level, "slots", MinigameBlocks.classicGrandBlock(GameKind.SLOTS), new BlockPos(-6, FLOOR_Y, 2), Direction.NORTH);
        placeGrand(level, "blackjack", MinigameBlocks.classicGrandBlock(GameKind.BLACKJACK), new BlockPos(8, FLOOR_Y, 2), Direction.NORTH);
        placeGrand(level, "poker", MinigameBlocks.classicGrandBlock(GameKind.POKER), new BlockPos(24, FLOOR_Y, 2), Direction.NORTH);
        placeGrand(level, "european_roulette", MinigameBlocks.classicGrandBlock(GameKind.EUROPEAN_ROULETTE), new BlockPos(40, FLOOR_Y, 2), Direction.NORTH);
        placeGrand(level, "american_roulette", MinigameBlocks.classicGrandBlock(GameKind.AMERICAN_ROULETTE), new BlockPos(56, FLOOR_Y, 2), Direction.NORTH);

        // Row 2 (z=18): 6 Grand V3 Minigames
        placeGrand(level, "coin_flip", MinigameBlocks.rootBlock(MinigameId.COIN_FLIP), new BlockPos(-6, FLOOR_Y, 18), Direction.NORTH);
        placeGrand(level, "hilo", MinigameBlocks.rootBlock(MinigameId.HILO), new BlockPos(8, FLOOR_Y, 18), Direction.NORTH);
        placeGrand(level, "chuck_a_luck", MinigameBlocks.rootBlock(MinigameId.CHUCK_A_LUCK), new BlockPos(22, FLOOR_Y, 18), Direction.NORTH);
        placeGrand(level, "red_dog", MinigameBlocks.rootBlock(MinigameId.RED_DOG), new BlockPos(36, FLOOR_Y, 18), Direction.NORTH);
        placeGrand(level, "fan_tan", MinigameBlocks.rootBlock(MinigameId.FAN_TAN), new BlockPos(50, FLOOR_Y, 18), Direction.NORTH);
        placeGrand(level, "andar_bahar", MinigameBlocks.rootBlock(MinigameId.ANDAR_BAHAR), new BlockPos(64, FLOOR_Y, 18), Direction.NORTH);

        // Row 3 (z=36): 6 Grand V3 Minigames (including Crash & Omaha!)
        placeGrand(level, "boule", MinigameBlocks.rootBlock(MinigameId.BOULE), new BlockPos(-6, FLOOR_Y, 36), Direction.NORTH);
        placeGrand(level, "stud", MinigameBlocks.rootBlock(MinigameId.STUD), new BlockPos(8, FLOOR_Y, 36), Direction.NORTH);
        placeGrand(level, "mines", MinigameBlocks.rootBlock(MinigameId.MINES), new BlockPos(22, FLOOR_Y, 36), Direction.NORTH);
        placeGrand(level, "limbo", MinigameBlocks.rootBlock(MinigameId.LIMBO), new BlockPos(36, FLOOR_Y, 36), Direction.NORTH);
        placeGrand(level, "crash", MinigameBlocks.rootBlock(MinigameId.CRASH), new BlockPos(50, FLOOR_Y, 36), Direction.NORTH);
        placeGrand(level, "omaha", MinigameBlocks.rootBlock(MinigameId.OMAHA), new BlockPos(66, FLOOR_Y, 36), Direction.NORTH);

        // Row 4 (z=52): 5 Compact Classic Blocks for smoke testing
        GameKind[] compactKinds = {
                GameKind.SLOTS, GameKind.BLACKJACK, GameKind.POKER,
                GameKind.EUROPEAN_ROULETTE, GameKind.AMERICAN_ROULETTE
        };
        for (int i = 0; i < compactKinds.length; i++) {
            GameKind k = compactKinds[i];
            BlockPos pos = new BlockPos(-6 + i * 8, FLOOR_Y, 52);
            level.setBlock(pos, CasinoBlocks.block(k).defaultBlockState().setValue(CasinoBlock.FACING, Direction.NORTH), 3);
            placedRoots.put("compact_" + k.id(), pos);
            interactTargets.put("compact_" + k.id(), pos);
            approachPoints.put("compact_" + k.id(), new Vec3(pos.getX() + 0.5, FLOOR_Y, pos.getZ() - 2.0));
            modelCenters.put("compact_" + k.id(), Vec3.atCenterOf(pos));
        }

        // Row 5 (z=64): 4-Facing orientation verification for Crash, European Roulette, Coin Flip, Chuck-a-Luck
        Direction[] dirs = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        for (int i = 0; i < dirs.length; i++) {
            placeGrand(level, "ori_crash_" + dirs[i].getName(), MinigameBlocks.rootBlock(MinigameId.CRASH),
                    new BlockPos(-8 + i * 9, FLOOR_Y, 64), dirs[i]);
            placeGrand(level, "ori_coin_" + dirs[i].getName(), MinigameBlocks.rootBlock(MinigameId.COIN_FLIP),
                    new BlockPos(30 + i * 6, FLOOR_Y, 64), dirs[i]);
            placeGrand(level, "ori_chuck_" + dirs[i].getName(), MinigameBlocks.rootBlock(MinigameId.CHUCK_A_LUCK),
                    new BlockPos(56 + i * 6, FLOOR_Y, 64), dirs[i]);
        }
        for (int i = 0; i < dirs.length; i++) {
            placeGrand(level, "ori_euro_" + dirs[i].getName(), MinigameBlocks.classicGrandBlock(GameKind.EUROPEAN_ROULETTE),
                    new BlockPos(-4 + i * 12, FLOOR_Y, 72), dirs[i]);
        }
        LOGGER.info("Placed all 17 Grand games + 5 Compact classics + 4-facing mechanism test rows ({} roots).", placedRoots.size());
    }

    private void placeGrand(ServerLevel level, String key, AbstractGrandMultiblock block, BlockPos root, Direction facing) {
        level.setBlock(root, block.stateFor(facing, block.spec().rootPart()), 3);
        boolean placed = block.placeSecondaryParts(level, root, facing);
        if (!placed) {
            LOGGER.error("FAILED placing secondary parts for {} at {}", key, root);
        }
        placedRoots.put(key, root);

        GrandAssemblySpec spec = block.spec();
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        BlockPos frontPart = root;
        for (BlockPos off : spec.offsets(facing).values()) {
            minX = Math.min(minX, off.getX());
            maxX = Math.max(maxX, off.getX());
            minY = Math.min(minY, off.getY());
            maxY = Math.max(maxY, off.getY());
            if (off.getZ() < minZ || (off.getZ() == minZ && off.getY() == 0 && Math.abs(off.getX()) < Math.abs(frontPart.getX() - root.getX()))) {
                minZ = off.getZ();
                frontPart = root.offset(off);
            }
            maxZ = Math.max(maxZ, off.getZ());
        }
        // Pick an exact y=0 part on the front face (z == minZ) closest to center X so player reach is always < 3 blocks
        int midX = (minX + maxX) / 2;
        int bestDist = Integer.MAX_VALUE;
        for (BlockPos off : spec.offsets(facing).values()) {
            if (off.getZ() == minZ && off.getY() <= 1) {
                int d = Math.abs(off.getX() - midX) * 10 + off.getY();
                if (d < bestDist) {
                    bestDist = d;
                    frontPart = root.offset(off);
                }
            }
        }
        interactTargets.put(key, frontPart);
        double cx = root.getX() + (minX + maxX + 1.0) / 2.0;
        double cy = root.getY() + (minY + maxY + 1.0) / 2.0;
        double cz = root.getZ() + (minZ + maxZ + 1.0) / 2.0;
        modelCenters.put(key, new Vec3(cx, cy, cz));
        approachPoints.put(key, new Vec3(frontPart.getX() + 0.5, FLOOR_Y, frontPart.getZ() - 1.8));
    }

    // =========================================================================
    // TASK 1 (PRIORITY #1): 16 — CRASH (crash_grand)
    // =========================================================================
    private boolean taskPlayCrash(Minecraft mc, IntegratedServer server) {
        final String key = "crash";
        final String dir = "16_crash";
        Map<String, Object> rec = recordOf(dir, "16", "Crash", "crash_grand", "Puntos gratuitos");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                rec.put("cobbledollars_before", balanceBefore.toString());
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!(mc.screen instanceof GrandTableScreen)) {
                    if (++subGuard > 30) {
                        failGame(rec, "Crash GUI did not open after real right-click");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 2;
                    return false;
                }
                if (!applyManualGrandWager(mc, server, root, rec, key.equals("omaha") ? "2000" : "125")) {
                    if (++subGuard > 80) {
                        failGame(rec, "Manual amount was not accepted by the Grand table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 2;
                    return false;
                }
                rec.put("gui_opened", true);
                rec.put("initial_buttons", visibleButtons(mc));
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                pointsBefore = snap == null ? 0 : snap.sessionPoints();
                rec.put("points_initial", pointsBefore);
                capture(mc, dir, "01_initial_lobby.png");
                // ROUTE A: Natural crash flight (board and let rocket fly to natural crash!)
                boolean clicked = clickButton(mc, "board", "embarcar");
                rec.put("route_a_board_clicked", clicked);
                scratchSamples.clear();
                subGuard = 0;
                subCounter = 0;
                refLong = -1L; // flight launch revision
                flagA = false;
                flagB = false;
                subWait = 2;
                subStep = 3;
            }
            case 3 -> {
                // Monitor real live Crash flight until natural crash
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                GrandVisualState clientVis = clientMinigameVisual(mc, root);
                if (snap == null) {
                    failGame(rec, "Null snapshot during Crash Route A");
                    return cleanupAndFinish(mc, server, key);
                }
                if ("playing".equals(snap.phase())) {
                    if (refLong < 0L) {
                        refLong = snap.revision();
                    }
                    boolean revisionStable = (snap.revision() == refLong);
                    boolean noSecretInSnap = !snap.publicFields().containsKey("crash_tick")
                            && !snap.publicFields().containsKey("crash_altitude_basis");
                    boolean noSecretInClientNbt = clientVis == null
                            || (!clientVis.ints().containsKey("crash_tick")
                            && !clientVis.ints().containsKey("crash_altitude_basis"));
                    if (!noSecretInSnap || !noSecretInClientNbt) {
                        rec.put("privacy_leak_detected", true);
                    }
                    int alt = parseInt(snap.publicFields().get("current_altitude_basis"), 100);
                    int elapsed = parseInt(snap.publicFields().get("elapsed_ticks"), 0);
                    int clientAlt = clientVis == null ? -1 : clientVis.intField("current_altitude_basis", -1);
                    if (elapsed > refInt || scratchSamples.isEmpty()) {
                        refInt = elapsed;
                        Map<String, Object> sample = new LinkedHashMap<>();
                        sample.put("elapsed_ticks", elapsed);
                        sample.put("server_altitude_basis", alt);
                        sample.put("client_be_altitude_basis", clientAlt);
                        sample.put("revision", snap.revision());
                        sample.put("revision_stable", revisionStable);
                        sample.put("privacy_ok", noSecretInSnap && noSecretInClientNbt);
                        scratchSamples.add(sample);
                    }
                    // Capture 3 distinct ascending in-flight GUI frames
                    if (subCounter == 0 && clientAlt >= 110 && hasButton(mc, "eject", "detener", "stop")) {
                        capture(mc, dir, "02_routeA_ascent_sample1.png");
                        subCounter = 1;
                    } else if (subCounter == 1 && clientAlt >= 145) {
                        capture(mc, dir, "03_routeA_ascent_sample2.png");
                        subCounter = 2;
                    } else if (subCounter == 2 && clientAlt >= 185) {
                        capture(mc, dir, "04_routeA_ascent_sample3.png");
                        subCounter = 3;
                    }
                    if (++subGuard > 500) {
                        failGame(rec, "Crash Route A timed out waiting for natural crash");
                        return cleanupAndFinish(mc, server, key);
                    }
                    return false;
                }
                if ("showing".equals(snap.phase())) {
                    if (clientVis == null || !clientVis.isShowing() || !hasButton(mc, "new round", "nueva ronda")) {
                        if (++subCounter > 30) {
                            failGame(rec, "Crash Route A result did not reach the client");
                            return cleanupAndFinish(mc, server, key);
                        }
                        return false;
                    }
                    if (!terminalFrameReady(1)) return false;
                    capture(mc, dir, "05_routeA_terminal_crashed.png");
                    rec.put("route_a_samples", new ArrayList<>(scratchSamples));
                    rec.put("route_a_sample_count", scratchSamples.size());
                    rec.put("route_a_outcome", snap.publicFields().getOrDefault("outcome", ""));
                    rec.put("route_a_crash_altitude_basis", snap.publicFields().getOrDefault("crash_altitude_basis", ""));
                    rec.put("route_a_points_after", snap.sessionPoints());
                    rec.put("route_a_status_lines", snapshotLineStrings(snap));
                    rec.put("completed_rounds", 1);
                    // Reset via New round button
                    clickButton(mc, "new round", "nueva ronda");
                    subGuard = 0;
                    subWait = 4;
                    subStep = 4;
                    return false;
                }
                if (++subGuard > 60) {
                    failGame(rec, "Crash Route A unexpected phase: " + snap.phase());
                    return cleanupAndFinish(mc, server, key);
                }
                return false;
            }
            case 4 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap == null || !"lobby".equals(snap.phase()) || !hasButton(mc, "board", "embarcar")) {
                    if (++subGuard <= 80) return false;
                    failGame(rec, "Crash Route A did not reset to a playable lobby");
                    return cleanupAndFinish(mc, server, key);
                }
                rec.put("route_a_reset_phase", snap.phase());
                capture(mc, dir, "06_routeA_reset_lobby.png");
                // ROUTE B: Manual Eject (Board -> climb >= 1.30x -> click Eject before min crash tick 21!)
                boolean clicked = clickButton(mc, "board", "embarcar");
                rec.put("route_b_board_clicked", clicked);
                refLong = -1L;
                subGuard = 0;
                subWait = 2;
                subStep = 5;
            }
            case 5 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap != null && "playing".equals(snap.phase())) {
                    if (refLong < 0L) {
                        refLong = snap.revision();
                    }
                    int alt = parseInt(snap.publicFields().get("current_altitude_basis"), 100);
                    int elapsed = parseInt(snap.publicFields().get("elapsed_ticks"), 0);
                    if ((alt >= 125 || elapsed >= 5) && hasButton(mc, "eject", "detener", "stop")) {
                        capture(mc, dir, "07_routeB_preflight_before_eject.png");
                        rec.put("route_b_eject_attempted_alt", alt);
                        rec.put("route_b_eject_attempted_revision", snap.revision());
                        rec.put("route_b_revision_unchanged_before_eject", snap.revision() == refLong);
                        boolean clickedEject = clickButton(mc, "eject", "detener", "stop");
                        rec.put("route_b_eject_clicked", clickedEject);
                        subWait = 8;
                        subStep = 6;
                        return false;
                    }
                    if (++subGuard > 80) {
                        failGame(rec, "Crash Route B timed out before eject threshold");
                        return cleanupAndFinish(mc, server, key);
                    }
                    return false;
                }
                if (++subGuard > 40) {
                    failGame(rec, "Crash Route B did not enter playing phase");
                    return cleanupAndFinish(mc, server, key);
                }
                return false;
            }
            case 6 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                GrandVisualState clientVis = clientMinigameVisual(mc, root);
                if (snap == null || !"showing".equals(snap.phase()) || clientVis == null || !clientVis.isShowing()
                        || !hasButton(mc, "new round", "nueva ronda")) {
                    if (++subGuard > 100) {
                        failGame(rec, "Crash Route B result did not reach the client");
                        return cleanupAndFinish(mc, server, key);
                    }
                    return false;
                }
                if (!terminalFrameReady(1)) return false;
                capture(mc, dir, "08_routeB_terminal_ejected.png");
                String outcome = snap.publicFields().getOrDefault("outcome", "");
                rec.put("route_b_phase", snap.phase());
                rec.put("route_b_outcome", outcome);
                rec.put("route_b_stopped_altitude", snap.privateFields().getOrDefault("own_stopped_altitude", ""));
                rec.put("route_b_actual_flight_altitude", snap.publicFields().getOrDefault("current_altitude_basis", ""));
                rec.put("route_b_round_points", snap.privateFields().getOrDefault("own_round_points", ""));
                rec.put("route_b_points_after", snap.sessionPoints());
                rec.put("route_b_status_lines", snapshotLineStrings(snap));
                rec.put("completed_rounds", 2);
                if (!"all_ejected".equals(outcome)) {
                    failGame(rec, "Crash Route B did not accept the ejection");
                }
                clickButton(mc, "new round", "nueva ronda");
                subGuard = 0;
                subWait = 4;
                subStep = 7;
            }
            case 7 -> {
                // The camera is local to the QA client. Keep the player seated and the round untouched.
                if (!clickButton(mc, "board", "embarcar")) {
                    if (++subGuard <= 80) return false;
                    failGame(rec, "Crash Route C could not board");
                    return cleanupAndFinish(mc, server, key);
                }
                if (mc.screen != null) mc.screen.onClose();
                mc.options.hideGui = true;
                setCrashCamera(mc, key);
                subCounter = 0;
                subGuard = 0;
                refInt = 100;
                flagB = false;
                subStep = 9;
            }
            case 9 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                GrandVisualState clientVis = clientMinigameVisual(mc, root);
                if (snap != null && "showing".equals(snap.phase()) && clientVis != null && clientVis.isShowing()) {
                    if (!flagB) {
                        flagB = true;
                        subWait = 3;
                        return false;
                    }
                    capture(mc, dir, "10_routeC_3d_flight_ended.png");
                    rec.put("route_c_outcome", snap.publicFields().getOrDefault("outcome", ""));
                    rec.put("route_c_3d_frames_captured", subCounter);
                    rec.put("completed_rounds", 3);
                    if (subCounter < 2) failGame(rec, "Crash Route C lacked distinct ascent frames");
                    mc.setCameraEntity(mc.player);
                    mc.options.hideGui = false;
                    rightClickBlock(mc, key);
                    subGuard = 0;
                    subWait = 4;
                    subStep = 10;
                    return false;
                }
                if (clientVis != null && GrandVisualState.STATE_PLAYING.equals(clientVis.state())) {
                    int alt = clientVis.intField("current_altitude_basis", -1);
                    if (alt > refInt && subCounter < 20) {
                        capture(mc, dir + "/3d_flight_frames",
                                String.format(Locale.ROOT, "frame_%02d_alt%d.png", subCounter, alt));
                        subCounter++;
                        refInt = alt;
                    }
                }
                if (++subGuard > 500) {
                    failGame(rec, "Crash Route C did not observe a terminal round");
                    return cleanupAndFinish(mc, server, key);
                }
            }
            case 10 -> {
                // The round can reset naturally while the client is reopening the table.
                if (!clickButton(mc, "new round", "nueva ronda") && !hasButton(mc, "board", "embarcar")) {
                    if (++subGuard <= 100) return false;
                    failGame(rec, "Crash Route C did not return to a playable lobby");
                    return cleanupAndFinish(mc, server, key);
                }
                subGuard = 0;
                subWait = 4;
                subStep = 11;
            }
            case 11 -> {
                var lobby = serverMinigameSnap(server, root);
                if (lobby == null || !"lobby".equals(lobby.phase()) || !clickButton(mc, "board", "embarcar")) {
                    if (++subGuard <= 80) return false;
                    failGame(rec, "Crash Route D could not board");
                    return cleanupAndFinish(mc, server, key);
                }
                flagA = false;
                subGuard = 0;
                subStep = 12;
            }
            case 12 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap == null || !"playing".equals(snap.phase())) {
                    if (snap != null && "lobby".equals(snap.phase()) && subGuard > 2 && subGuard % 4 == 0) {
                        clickButton(mc, "board", "embarcar");
                    }
                    if (++subGuard <= 30) return false;
                    rec.put("route_d_last_phase", snap == null ? "missing" : snap.phase());
                    rec.put("route_d_last_controls", visibleButtons(mc));
                    failGame(rec, "Crash Route D did not start");
                    return cleanupAndFinish(mc, server, key);
                }
                mc.screen.onClose();
                subWait = 2;
                subStep = 13;
            }
            case 13 -> {
                rightClickBlock(mc, key);
                subGuard = 0;
                subStep = 14;
            }
            case 14 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (!(mc.screen instanceof GrandTableScreen) || snap == null
                        || !"playing".equals(snap.phase()) || !hasButton(mc, "eject", "detener", "stop")) {
                    if (++subGuard <= 30 && (snap == null || !"showing".equals(snap.phase()))) return false;
                    rec.put("midflight_gui_reopen_ok", false);
                    failGame(rec, "Crash Route D could not reopen during flight");
                    return cleanupAndFinish(mc, server, key);
                }
                // Wait for the reopened GUI to render before using its live control.
                if (!flagA) {
                    flagA = true;
                    subWait = 1;
                    return false;
                }
                rec.put("midflight_gui_reopen_ok", true);
                capture(mc, dir, "11_midflight_gui_reopened.png");
                clickButton(mc, "eject", "detener", "stop");
                subGuard = 0;
                subStep = 15;
            }
            case 15 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap == null || !"showing".equals(snap.phase()) || !hasButton(mc, "new round", "nueva ronda")) {
                    if (++subGuard <= 80) return false;
                    failGame(rec, "Crash Route D did not reach a result");
                    return cleanupAndFinish(mc, server, key);
                }
                String outcome = snap.publicFields().getOrDefault("outcome", "");
                rec.put("route_d_outcome", outcome);
                if (!"all_ejected".equals(outcome)) {
                    failGame(rec, "Crash Route D did not accept ejection after reopening");
                }
                rec.put("completed_rounds", 4);
                clickButton(mc, "new round", "nueva ronda");
                subWait = 8;
                subStep = 16;
            }
            case 16 -> {
                // Verify 3D rocket returned to idle pose
                if (mc.screen != null) {
                    mc.screen.onClose();
                }
                mc.options.hideGui = true;
                setCrashCamera(mc, key);
                subWait = 5;
                subStep = 17;
            }
            case 17 -> {
                capture(mc, dir, "12_3d_rocket_reset_idle.png");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
                BigInteger balAfter = readBalanceSafe(server);
                rec.put("cobbledollars_after", balAfter.toString());
                recordMinigameWallet(rec, server, key, balAfter);
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                rec.put("points_final", snap == null ? pointsBefore : snap.sessionPoints());
                rec.put("final_phase", snap == null ? "null" : snap.phase());
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASK 2: 01 — SLOTS (slots_grand, CobbleDollars)
    // =========================================================================
    private boolean taskPlaySlots(Minecraft mc, IntegratedServer server) {
        final String key = classicKey("slots");
        final String dir = "01_" + key;
        Map<String, Object> rec = recordOf(dir, "01", "Slots", compact ? "slots" : "slots_grand", "CobbleDollars");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                rec.put("balance_initial", balanceBefore.toString());
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!classicReady(mc, server, key)) {
                    if (++subGuard > 80) {
                        rec.put("gui_opened", mc.screen instanceof CasinoTableScreen);
                        recordClassicTimeout(mc, server, root, rec);
                        failGame(rec, "Could not open or sit at the table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 3;
                    return false;
                }
                rec.put("gui_opened", true);
                rec.put("initial_buttons", visibleButtons(mc));
                capture(mc, dir, "01_initial_lobby.png");
                // Open Paytable modal briefly to verify server paytable rendering
                clickButton(mc, "paytable", "pagos");
                subWait = 8;
                subStep = 3;
            }
            case 3 -> {
                capture(mc, dir, "01b_paytable_modal.png");
                clickButton(mc, "reels", "carretes");
                subWait = 6;
                subStep = 4;
            }
            case 4 -> {
                setWagerBox(mc, "25");
                boolean spun = clickButton(mc, "spin", "girar");
                rec.put("spin_clicked", spun);
                rec.put("wager", 25);
                subGuard = 0;
                subWait = 12;
                subStep = 5;
            }
            case 5 -> {
                GrandVisualState visual = serverCasinoVisual(server, root);
                if (visual != null && GrandVisualState.STATE_ANIMATING.equals(visual.state())) {
                    capture(mc, dir, "02_active_spinning.png");
                    subStep = 6;
                    subGuard = 0;
                    return false;
                }
                if (visual != null && visual.isShowing()) {
                    subStep = 6;
                    return false;
                }
                if (++subGuard > 120) {
                    recordClassicTimeout(mc, server, root, rec);
                    failGame(rec, "Slots did not enter ANIMATING/SHOWING phase");
                    return cleanupAndFinish(mc, server, key);
                }
                subWait = 2;
            }
            case 6 -> {
                GrandVisualState visual = serverCasinoVisual(server, root);
                if (visual != null && visual.isShowing()) {
                    // Wait 25 ticks so economy checkpoint + 20-tick live balance refresh completes in GUI
                    subWait = 25;
                    subStep = 7;
                    return false;
                }
                if (++subGuard > 200) {
                    failGame(rec, "Slots timed out waiting for SHOWING phase");
                    return cleanupAndFinish(mc, server, key);
                }
                subWait = 2;
            }
            case 7 -> {
                capture(mc, dir, "03_terminal_result.png");
                GrandVisualState visual = serverCasinoVisual(server, root);
                CasinoBlockEntity clientBe = clientCasinoBe(mc, root);
                TableVisualSnapshot snap = serverCasinoSnap(server, root);
                BigInteger balAfter = readBalanceSafe(server);
                rec.put("balance_final", balAfter.toString());
                if (visual != null) {
                    int packed = visual.visualResult();
                    int clientPacked = clientBe == null ? -1 : clientBe.visualResult();
                    boolean bit27Ok = SlotGame.isPackedGrid(packed) && (packed >>> 28) == 0;
                    rec.put("grid_packed_server", packed);
                    rec.put("grid_packed_client", clientPacked);
                    rec.put("bit27_valid", bit27Ok);
                    rec.put("grid_3x3_decoded", decodeSlotsGrid(packed));
                    rec.put("winning_triple_lines", SlotGame.winningTriplePaylines(packed).stream().map(Enum::name).toList());
                }
                if (snap != null) {
                    rec.put("server_lines", classicLineStrings(snap));
                }
                // Close GUI while STILL in SHOWING to capture 3D cabinet showing the 9 reel symbols!
                if (mc.screen != null) {
                    mc.screen.onClose();
                }
                mc.options.hideGui = true;
                aimAt(mc, modelCenters.get(key).add(0.0, 0.35, 0.0));
                subWait = 4;
                subStep = 8;
            }
            case 8 -> {
                capture(mc, dir, "03b_3d_cabinet_result.png");
                mc.options.hideGui = false;
                subGuard = 0;
                subStep = 9;
            }
            case 9 -> {
                // Wait for return to LOBBY (visualPhase == 0)
                GrandVisualState visual = serverCasinoVisual(server, root);
                if (visual != null && visual.isIdleOrCancelled()) {
                    rightClickBlock(mc, key);
                    subWait = 10;
                    subStep = 10;
                    return false;
                }
                if (++subGuard > 220) {
                    failGame(rec, "Slots did not reset to LOBBY");
                    return cleanupAndFinish(mc, server, key);
                }
                subWait = 3;
            }
            case 10 -> {
                capture(mc, dir, "04_reset_lobby.png");
                rec.put("reset_spin_ready", hasButton(mc, "spin", "girar"));
                rec.put("completed_rounds", 1);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASK 3: 02 — BLACKJACK (blackjack_grand, CobbleDollars)
    // =========================================================================
    private boolean taskPlayBlackjack(Minecraft mc, IntegratedServer server) {
        final String key = classicKey("blackjack");
        final String dir = "02_" + key;
        Map<String, Object> rec = recordOf(dir, "02", "Blackjack", compact ? "blackjack" : "blackjack_grand", "CobbleDollars");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                rec.put("balance_initial", balanceBefore.toString());
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!classicReady(mc, server, key)) {
                    if (++subGuard > 80) {
                        rec.put("gui_opened", mc.screen instanceof CasinoTableScreen);
                        recordClassicTimeout(mc, server, root, rec);
                        failGame(rec, "Could not open or sit at the table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 3;
                    return false;
                }
                rec.put("gui_opened", true);
                capture(mc, dir, "01_initial_lobby.png");
                setWagerBox(mc, "50");
                rec.put("wager", 50);
                rec.put("play_clicked", clickButton(mc, "play", "jugar"));
                subGuard = 0;
                subCounter = 0;
                subWait = 12;
                subStep = 3;
            }
            case 3 -> {
                GrandVisualState visual = serverCasinoVisual(server, root);
                TableVisualSnapshot snap = serverCasinoSnap(server, root);
                if (visual != null && visual.isShowing()) {
                    // Hand finished (either after decision or immediate natural 21)
                    subWait = 25;
                    subStep = 4;
                    return false;
                }
                if (snap != null && hasButton(mc, "stand", "plantarse", "quedarse")) {
                    if (!flagA) {
                        flagA = true;
                        capture(mc, dir, "02_active_hand.png");
                        GrandVisualState clientVis = clientCasinoVisual(mc, root);
                        rec.put("active_own_cards", snap.cards().own().stream().map(Object::toString).toList());
                        rec.put("active_dealer_hidden", snap.cards().hiddenDealerCard());
                        rec.put("active_client_be_public_cards", clientVis == null ? List.of() : clientVis.publicCards());
                        rec.put("active_privacy_ok", snap.cards().hiddenDealerCard()
                                && (clientVis == null || clientVis.publicCards().size() <= 1));
                    }
                    // Take a legal action: hit once if <= 11 else stand
                    String ownScore = snap.table().lines().stream()
                            .filter(l -> l.key().equals("casino.cobbleroyale.blackjack.own_score"))
                            .findFirst().map(l -> l.args().isEmpty() ? "15" : l.args().getFirst()).orElse("15");
                    int scoreNum = parseLeadingInt(ownScore, 15);
                    if (scoreNum <= 11 && subCounter == 0 && hasButton(mc, "hit", "pedir")) {
                        subCounter++;
                        clickButton(mc, "hit", "pedir");
                        rec.put("action_hit_clicked", true);
                    } else {
                        clickButton(mc, "stand", "plantarse", "quedarse");
                        rec.put("action_stand_clicked", true);
                    }
                    subWait = 10;
                    return false;
                }
                if (++subGuard > 160) {
                    recordClassicTimeout(mc, server, root, rec);
                    failGame(rec, "Blackjack timed out during play");
                    return cleanupAndFinish(mc, server, key);
                }
                subWait = 3;
            }
            case 4 -> {
                capture(mc, dir, "03_terminal_showdown.png");
                TableVisualSnapshot snap = serverCasinoSnap(server, root);
                BigInteger balAfter = readBalanceSafe(server);
                rec.put("balance_final", balAfter.toString());
                if (snap != null) {
                    rec.put("terminal_dealer_hidden", snap.cards().hiddenDealerCard());
                    rec.put("terminal_dealer_cards", snap.cards().shared().stream().map(Object::toString).toList());
                    rec.put("terminal_own_cards", snap.cards().own().stream().map(Object::toString).toList());
                    rec.put("server_lines", classicLineStrings(snap));
                }
                if (mc.screen != null) mc.screen.onClose();
                mc.options.hideGui = true;
                aimAt(mc, modelCenters.get(key));
                subWait = 4;
                subStep = 5;
            }
            case 5 -> {
                capture(mc, dir, "03b_3d_table.png");
                mc.options.hideGui = false;
                subGuard = 0;
                subStep = 6;
            }
            case 6 -> {
                GrandVisualState visual = serverCasinoVisual(server, root);
                if (visual != null && visual.isIdleOrCancelled()) {
                    rightClickBlock(mc, key);
                    subWait = 10;
                    subStep = 7;
                    return false;
                }
                if (++subGuard > 220) {
                    failGame(rec, "Blackjack did not reset to LOBBY");
                    return cleanupAndFinish(mc, server, key);
                }
                subWait = 3;
            }
            case 7 -> {
                capture(mc, dir, "04_reset_lobby.png");
                rec.put("reset_play_ready", hasButton(mc, "play", "jugar"));
                rec.put("completed_rounds", 1);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASK 4: 03 — TEXAS HOLD'EM (poker_grand, CobbleDollars vs CobbleBot AI)
    // =========================================================================
    private boolean taskPlayPoker(Minecraft mc, IntegratedServer server) {
        final String key = classicKey("poker");
        final String dir = "03_" + key;
        Map<String, Object> rec = recordOf(dir, "03", "Texas Hold'em", compact ? "poker" : "poker_grand", "CobbleDollars");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                rec.put("balance_initial", balanceBefore.toString());
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!classicReady(mc, server, key)) {
                    if (++subGuard > 80) {
                        rec.put("gui_opened", mc.screen instanceof CasinoTableScreen);
                        recordClassicTimeout(mc, server, root, rec);
                        failGame(rec, "Could not open or sit at the table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 3;
                    return false;
                }
                rec.put("gui_opened", true);
                capture(mc, dir, "01_initial_lobby.png");
                setWagerBox(mc, "100");
                rec.put("buy_in", 100);
                rec.put("play_ai_clicked", clickButton(mc, "play vs ai", "jugar vs ia", "place wager", "apostar"));
                subGuard = 0;
                subCounter = 0;
                subWait = 12;
                subStep = 3;
            }
            case 3 -> {
                GrandVisualState visual = serverCasinoVisual(server, root);
                TableVisualSnapshot snap = serverCasinoSnap(server, root);
                if (visual != null && visual.isShowing()) {
                    subWait = 25;
                    subStep = 4;
                    return false;
                }
                if (snap != null) {
                    if (!flagA && !snap.cards().own().isEmpty()) {
                        flagA = true;
                        capture(mc, dir, "02_active_preflop.png");
                        GrandVisualState clientVis = clientCasinoVisual(mc, root);
                        rec.put("active_own_hole_cards", snap.cards().own().stream().map(Object::toString).toList());
                        long cardLines = snap.table().lines().stream()
                                .filter(l -> l.key().equals("casino.cobbleroyale.poker.cards")).count();
                        rec.put("active_visible_hole_sets", cardLines);
                        rec.put("active_be_public_cards", clientVis == null ? List.of() : clientVis.publicCards());
                        rec.put("privacy_ok", cardLines <= 1);
                    }
                    GrandVisualState clientVis = clientCasinoVisual(mc, root);
                    if (!flagB && snap.cards().shared().size() >= 3
                            && clientVis != null && clientVis.publicCards().size() >= 3) {
                        flagB = true;
                        capture(mc, dir, "02b_active_community_board.png");
                        rec.put("community_board_seen", snap.cards().shared().stream().map(Object::toString).toList());
                    }
                    // Act legally whenever it is our turn: Check -> Call -> All-in (avoid folding so we reach showdown!)
                    if (clickButton(mc, "check", "pasar")
                            || clickButton(mc, "call", "igualar")
                            || clickButton(mc, "all-in", "ir con todo")) {
                        subCounter++;
                        subWait = 8;
                        return false;
                    }
                }
                if (++subGuard > 360) {
                    recordClassicTimeout(mc, server, root, rec);
                    failGame(rec, "Poker hand timed out");
                    return cleanupAndFinish(mc, server, key);
                }
                subWait = 4;
            }
            case 4 -> {
                capture(mc, dir, "03_terminal_showdown.png");
                TableVisualSnapshot snap = serverCasinoSnap(server, root);
                BigInteger balAfter = readBalanceSafe(server);
                rec.put("balance_final", balAfter.toString());
                rec.put("player_actions_taken", subCounter);
                if (snap != null) {
                    rec.put("terminal_board", snap.cards().shared().stream().map(Object::toString).toList());
                    rec.put("server_lines", classicLineStrings(snap));
                }
                if (mc.screen != null) mc.screen.onClose();
                mc.options.hideGui = true;
                aimAt(mc, modelCenters.get(key));
                subWait = 4;
                subStep = 5;
            }
            case 5 -> {
                capture(mc, dir, "03b_3d_table.png");
                mc.options.hideGui = false;
                subGuard = 0;
                subStep = 6;
            }
            case 6 -> {
                GrandVisualState visual = serverCasinoVisual(server, root);
                if (visual != null && visual.isIdleOrCancelled()) {
                    rightClickBlock(mc, key);
                    subWait = 10;
                    subStep = 7;
                    return false;
                }
                if (++subGuard > 220) {
                    failGame(rec, "Poker did not reset to LOBBY");
                    return cleanupAndFinish(mc, server, key);
                }
                subWait = 3;
            }
            case 7 -> {
                capture(mc, dir, "04_reset_lobby.png");
                rec.put("reset_play_ready", hasButton(mc, "play vs ai", "jugar vs ia"));
                rec.put("completed_rounds", 1);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASKS 5 & 6: 04/05 — EUROPEAN & AMERICAN ROULETTE (CobbleDollars)
    // =========================================================================
    private boolean taskPlayRoulette(Minecraft mc, IntegratedServer server, boolean american) {
        final String game = american ? "american_roulette" : "european_roulette";
        final String key = classicKey(game);
        final String id = american ? "05" : "04";
        final String name = american ? "Ruleta americana" : "Ruleta europea";
        final String dir = id + "_" + key;
        final String blockId = compact ? game : game + "_grand_v3";
        Map<String, Object> rec = recordOf(dir, id, name, blockId, "CobbleDollars");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                rec.put("balance_initial", balanceBefore.toString());
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!classicReady(mc, server, key)) {
                    if (++subGuard > 80) {
                        rec.put("gui_opened", mc.screen instanceof CasinoTableScreen);
                        recordClassicTimeout(mc, server, root, rec);
                        failGame(rec, "Could not open or sit at the table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 3;
                    return false;
                }
                rec.put("gui_opened", true);
                capture(mc, dir, "01_initial_lobby.png");
                String amount = american ? "42" : "35";
                setWagerBox(mc, amount);
                rec.put("manual_amount", amount);
                // Click real board anchor for outside bet + straight bet
                var screen = (CasinoTableScreen) mc.screen;
                RouletteBoardGeometry geom = RouletteScreenLayout.fit(screen.width, screen.height).boardGeometry(american);
                String firstBet = american ? "outside:black" : "outside:red";
                RouletteBoardGeometry.Anchor a1 = geom.anchor(firstBet);
                boolean clicked1 = a1 != null && screen.mouseClicked(a1.px(), a1.py(), 0);
                rec.put("bet1_" + firstBet, clicked1);
                subWait = 6;
                subStep = 3;
            }
            case 3 -> {
                if (mc.screen instanceof CasinoTableScreen screen) {
                    RouletteBoardGeometry geom = RouletteScreenLayout.fit(screen.width, screen.height).boardGeometry(american);
                    String secondBet = Bet.straight(american ? Pocket.DOUBLE_ZERO : new Pocket(17)).id();
                    RouletteBoardGeometry.Anchor a2 = geom.anchor(secondBet);
                    boolean clicked2 = a2 != null && screen.mouseClicked(a2.px(), a2.py(), 0);
                    rec.put("bet2_" + secondBet, clicked2);
                }
                subWait = 6;
                subStep = 4;
            }
            case 4 -> {
                capture(mc, dir, "02_active_betting.png");
                rec.put("undo_active", hasButton(mc, "undo", "deshacer"));
                rec.put("clear_active", hasButton(mc, "clear", "limpiar"));
                rec.put("double_active", hasButton(mc, "double", "doblar"));
                subGuard = 0;
                subStep = 5;
            }
            case 5 -> {
                // Wait for betting countdown (30s = 600 ticks) -> ANIMATING (phase == 1)
                GrandVisualState visual = serverCasinoVisual(server, root);
                if (visual != null && GrandVisualState.STATE_ANIMATING.equals(visual.state())) {
                    subWait = 15; // Mid-spin!
                    subStep = 6;
                    return false;
                }
                if (visual != null && visual.isShowing()) {
                    subWait = 25;
                    subStep = 7;
                    return false;
                }
                if (++subGuard > 800) {
                    recordClassicTimeout(mc, server, root, rec);
                    failGame(rec, name + " timed out waiting for spin");
                    return cleanupAndFinish(mc, server, key);
                }
                subWait = 2;
            }
            case 6 -> {
                capture(mc, dir, "02b_spinning_gui.png");
                subGuard = 0;
                subStep = 7;
            }
            case 7 -> {
                GrandVisualState visual = serverCasinoVisual(server, root);
                if (visual != null && visual.isShowing()) {
                    subWait = 25; // Allow live balance refresh in GUI
                    subStep = 8;
                    return false;
                }
                if (++subGuard > 200) {
                    recordClassicTimeout(mc, server, root, rec);
                    failGame(rec, name + " timed out waiting for SHOWING");
                    return cleanupAndFinish(mc, server, key);
                }
                subWait = 2;
            }
            case 8 -> {
                capture(mc, dir, "03_terminal_result.png");
                GrandVisualState visual = serverCasinoVisual(server, root);
                CasinoBlockEntity clientBe = clientCasinoBe(mc, root);
                TableVisualSnapshot snap = serverCasinoSnap(server, root);
                BigInteger balAfter = readBalanceSafe(server);
                rec.put("balance_final", balAfter.toString());
                if (visual != null) {
                    rec.put("winning_pocket_server", visual.visualResult());
                    rec.put("winning_pocket_label", visual.stringField("pocket_label", ""));
                    rec.put("winning_pocket_color", visual.stringField("pocket_color", ""));
                    rec.put("winning_pocket_client", clientBe == null ? -1 : clientBe.visualResult());
                    rec.put("history", snap == null ? List.of() : snap.roulette().history());
                }
                if (snap != null) {
                    rec.put("server_lines", classicLineStrings(snap));
                }
                // Close GUI while STILL in SHOWING to capture 3D wheel & landed ball!
                if (mc.screen != null) mc.screen.onClose();
                mc.options.hideGui = true;
                aimAt(mc, modelCenters.get(key));
                subWait = 5;
                subStep = 9;
            }
            case 9 -> {
                capture(mc, dir, "03b_3d_wheel_ball.png");
                mc.options.hideGui = false;
                subGuard = 0;
                subStep = 10;
            }
            case 10 -> {
                GrandVisualState visual = serverCasinoVisual(server, root);
                if (visual != null && visual.isIdleOrCancelled()) {
                    rightClickBlock(mc, key);
                    subWait = 10;
                    subStep = 11;
                    return false;
                }
                if (++subGuard > 240) {
                    failGame(rec, name + " did not reset to LOBBY");
                    return cleanupAndFinish(mc, server, key);
                }
                subWait = 3;
            }
            case 11 -> {
                capture(mc, dir, "04_reset_lobby.png");
                rec.put("repeat_active_after_round", hasButton(mc, "repeat", "repetir"));
                rec.put("completed_rounds", 1);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASK 7: 06 — COIN FLIP (coin_flip_grand, Free points)
    // =========================================================================
    private boolean taskPlayCoinFlip(Minecraft mc, IntegratedServer server) {
        return runInstantSelectV3Game(mc, server, "coin_flip", "06_coin_flip", "06", "Coin Flip",
                "coin_flip_grand", new String[]{"crown", "corona"}, "03_3d_coin.png", false);
    }

    // =========================================================================
    // TASK 8: 07 — HI-LO (hilo_grand, Free points)
    // =========================================================================
    private boolean taskPlayHiLo(Minecraft mc, IntegratedServer server) {
        final String key = "hilo";
        final String dir = "07_hilo";
        Map<String, Object> rec = recordOf(dir, "07", "Hi-Lo", "hilo_grand", "Puntos gratuitos");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!(mc.screen instanceof GrandTableScreen)) {
                    if (++subGuard > 30) { failGame(rec, "Hi-Lo GUI did not open"); return cleanupAndFinish(mc, server, key); }
                    subWait = 2; return false;
                }
                if (!applyManualGrandWager(mc, server, root, rec, key.equals("omaha") ? "2000" : "125")) {
                    if (++subGuard > 80) {
                        failGame(rec, "Manual amount was not accepted by the Grand table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 2;
                    return false;
                }
                rec.put("gui_opened", true);
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                pointsBefore = snap == null ? 0 : snap.sessionPoints();
                rec.put("points_initial", pointsBefore);
                capture(mc, dir, "01_initial_lobby.png");
                clickButton(mc, "start round", "iniciar ronda");
                subWait = 8;
                subStep = 3;
            }
            case 3 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                capture(mc, dir, "02_active_card.png");
                GrandVisualState clientVis = clientMinigameVisual(mc, root);
                rec.put("active_public_cards", snap == null ? List.of() : snap.publicCards());
                rec.put("privacy_deck_hidden", clientVis == null || clientVis.publicCards().size() <= 1);
                int rank = clientVis == null ? 7 : clientVis.intField("rank_value", 7);
                String choice = rank <= 7 ? "higher" : "lower";
                rec.put("guess_made", choice + " (on rank " + rank + ")");
                clickButton(mc, rank <= 7 ? "higher" : "lower", rank <= 7 ? "mayor" : "menor");
                subWait = 8;
                subStep = 4;
            }
            case 4 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                capture(mc, dir, "02b_after_guess.png");
                if (snap != null && "playing".equals(snap.phase())) {
                    // Finish voluntarily to complete round legally with points!
                    clickButton(mc, "finish round", "finalizar ronda");
                    subWait = 8;
                }
                subStep = 5;
            }
            case 5 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                capture(mc, dir, "03_terminal_result.png");
                if (snap != null) {
                    rec.put("terminal_phase", snap.phase());
                    rec.put("terminal_public", snap.publicFields());
                    rec.put("points_final", snap.sessionPoints());
                    rec.put("status_lines", snapshotLineStrings(snap));
                }
                if (mc.screen != null) mc.screen.onClose();
                mc.options.hideGui = true;
                aimAt(mc, modelCenters.get(key));
                subWait = 4;
                subStep = 6;
            }
            case 6 -> {
                capture(mc, dir, "03b_3d_table.png");
                mc.options.hideGui = false;
                subGuard = 0;
                subStep = 7;
            }
            case 7 -> {
                // Wait for SHOWING auto-reset to LOBBY
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap != null && "lobby".equals(snap.phase())) {
                    rightClickBlock(mc, key);
                    subWait = 10;
                    subStep = 8;
                    return false;
                }
                if (++subGuard > 160) {
                    failGame(rec, "Hi-Lo did not reset to LOBBY");
                    return cleanupAndFinish(mc, server, key);
                }
                subWait = 3;
            }
            case 8 -> {
                capture(mc, dir, "04_reset_lobby.png");
                rec.put("reset_start_ready", hasButton(mc, "start round", "iniciar ronda"));
                recordMinigameWallet(rec, server, key, readBalanceSafe(server));
                rec.put("completed_rounds", 1);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASK 9: 08 — CHUCK-A-LUCK (chuck_a_luck_grand, Free points)
    // =========================================================================
    private boolean taskPlayChuckALuck(Minecraft mc, IntegratedServer server) {
        return runInstantSelectV3Game(mc, server, "chuck_a_luck", "08_chuck_a_luck", "08", "Chuck-a-Luck",
                "chuck_a_luck_grand", new String[]{"#3"}, "03_3d_cage_dice.png", false);
    }

    // =========================================================================
    // TASK 10: 09 — RED DOG (red_dog_grand, Free points)
    // =========================================================================
    private boolean taskPlayRedDog(Minecraft mc, IntegratedServer server) {
        final String key = "red_dog";
        final String dir = "09_red_dog";
        Map<String, Object> rec = recordOf(dir, "09", "Red Dog", "red_dog_grand", "Puntos gratuitos");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!(mc.screen instanceof GrandTableScreen)) {
                    if (++subGuard > 30) { failGame(rec, "Red Dog GUI did not open"); return cleanupAndFinish(mc, server, key); }
                    subWait = 2; return false;
                }
                if (!applyManualGrandWager(mc, server, root, rec, key.equals("omaha") ? "2000" : "125")) {
                    if (++subGuard > 80) {
                        failGame(rec, "Manual amount was not accepted by the Grand table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 2;
                    return false;
                }
                rec.put("gui_opened", true);
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                pointsBefore = snap == null ? 0 : snap.sessionPoints();
                rec.put("points_initial", pointsBefore);
                capture(mc, dir, "01_initial_lobby.png");
                clickButton(mc, "start round", "iniciar ronda");
                subWait = 8;
                subStep = 3;
            }
            case 3 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap != null && "playing".equals(snap.phase())) {
                    capture(mc, dir, "02_active_bounds.png");
                    GrandVisualState clientVis = clientMinigameVisual(mc, root);
                    rec.put("active_cards", snap.publicCards());
                    rec.put("active_spread", snap.publicFields().getOrDefault("spread", ""));
                    rec.put("privacy_third_hidden", clientVis == null || clientVis.publicCards().size() <= 2);
                    clickButton(mc, "draw 3rd card", "robar 3");
                    subWait = 8;
                    subStep = 4;
                    return false;
                }
                // Consecutive push concluded immediately; capture & start 1 more round if subCounter == 0
                if (snap != null && "showing".equals(snap.phase()) && subCounter == 0) {
                    subCounter = 1;
                    capture(mc, dir, "02_immediate_consecutive_push.png");
                    clickButton(mc, "new round", "nueva ronda");
                    subWait = 8;
                    return false;
                }
                subStep = 4;
            }
            case 4 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                capture(mc, dir, "03_terminal_result.png");
                if (snap != null) {
                    rec.put("terminal_phase", snap.phase());
                    rec.put("terminal_cards", snap.publicCards());
                    rec.put("terminal_public", snap.publicFields());
                    rec.put("points_final", snap.sessionPoints());
                    rec.put("status_lines", snapshotLineStrings(snap));
                }
                if (mc.screen != null) mc.screen.onClose();
                mc.options.hideGui = true;
                aimAt(mc, modelCenters.get(key));
                subWait = 4;
                subStep = 5;
            }
            case 5 -> {
                capture(mc, dir, "03b_3d_cards.png");
                mc.options.hideGui = false;
                subGuard = 0;
                subStep = 6;
            }
            case 6 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap != null && "lobby".equals(snap.phase())) {
                    rightClickBlock(mc, key);
                    subWait = 10;
                    subStep = 7;
                    return false;
                }
                if (++subGuard > 160) { failGame(rec, "Red Dog did not reset to LOBBY"); return cleanupAndFinish(mc, server, key); }
                subWait = 3;
            }
            case 7 -> {
                capture(mc, dir, "04_reset_lobby.png");
                rec.put("reset_start_ready", hasButton(mc, "start round", "iniciar ronda"));
                recordMinigameWallet(rec, server, key, readBalanceSafe(server));
                rec.put("completed_rounds", 1 + subCounter);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASK 11: 10 — FAN-TAN (fan_tan_grand, Free points)
    // =========================================================================
    private boolean taskPlayFanTan(Minecraft mc, IntegratedServer server) {
        return runInstantSelectV3Game(mc, server, "fan_tan", "10_fan_tan", "10", "Fan-Tan",
                "fan_tan_grand", new String[]{"select 2", "elegir 2"}, "03_3d_bowl_counters.png", false);
    }

    // =========================================================================
    // TASK 12: 11 — ANDAR BAHAR (andar_bahar_grand, Free points)
    // =========================================================================
    private boolean taskPlayAndarBahar(Minecraft mc, IntegratedServer server) {
        final String key = "andar_bahar";
        final String dir = "11_andar_bahar";
        Map<String, Object> rec = recordOf(dir, "11", "Andar Bahar", "andar_bahar_grand", "Puntos gratuitos");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!(mc.screen instanceof GrandTableScreen)) {
                    if (++subGuard > 30) { failGame(rec, "Andar Bahar GUI did not open"); return cleanupAndFinish(mc, server, key); }
                    subWait = 2; return false;
                }
                if (!applyManualGrandWager(mc, server, root, rec, key.equals("omaha") ? "2000" : "125")) {
                    if (++subGuard > 80) {
                        failGame(rec, "Manual amount was not accepted by the Grand table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 2;
                    return false;
                }
                rec.put("gui_opened", true);
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                pointsBefore = snap == null ? 0 : snap.sessionPoints();
                rec.put("points_initial", pointsBefore);
                capture(mc, dir, "01_initial_lobby.png");
                clickButton(mc, "andar");
                subGuard = 0;
                subWait = 6;
                subStep = 3;
            }
            case 3 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap != null && "playing".equals(snap.phase())) {
                    if (!flagA) {
                        flagA = true;
                        capture(mc, dir, "02_active_dealing.png");
                    }
                    if (++subGuard > 320) { failGame(rec, "Andar Bahar dealing timed out"); return cleanupAndFinish(mc, server, key); }
                    subWait = 2;
                    return false;
                }
                if (snap != null && "showing".equals(snap.phase())) {
                    capture(mc, dir, "03_terminal_result.png");
                    rec.put("terminal_public", snap.publicFields());
                    rec.put("terminal_public_cards", snap.publicCards());
                    rec.put("points_final", snap.sessionPoints());
                    rec.put("status_lines", snapshotLineStrings(snap));
                    if (mc.screen != null) mc.screen.onClose();
                    mc.options.hideGui = true;
                    aimAt(mc, modelCenters.get(key));
                    subWait = 4;
                    subStep = 4;
                    return false;
                }
                if (++subGuard > 60) { failGame(rec, "Andar Bahar unexpected phase"); return cleanupAndFinish(mc, server, key); }
                subWait = 2;
            }
            case 4 -> {
                capture(mc, dir, "03b_3d_table.png");
                mc.options.hideGui = false;
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 5;
            }
            case 5 -> {
                if (mc.screen instanceof GrandTableScreen) {
                    clickButton(mc, "new round", "nueva ronda");
                }
                subWait = 8;
                subStep = 6;
            }
            case 6 -> {
                capture(mc, dir, "04_reset_lobby.png");
                rec.put("reset_ready", hasButton(mc, "andar"));
                recordMinigameWallet(rec, server, key, readBalanceSafe(server));
                rec.put("completed_rounds", 1);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASK 13: 12 — BOULE (boule_grand, Free points + pagination test)
    // =========================================================================
    private boolean taskPlayBoule(Minecraft mc, IntegratedServer server) {
        return runInstantSelectV3Game(mc, server, "boule", "12_boule", "12", "Boule",
                "boule_grand", new String[]{"red", "rojo"}, "03_3d_wheel_ball.png", true);
    }

    // =========================================================================
    // TASK 14: 13 — CARIBBEAN STUD (stud_grand, Free points)
    // =========================================================================
    private boolean taskPlayStud(Minecraft mc, IntegratedServer server) {
        final String key = "stud";
        final String dir = "13_stud";
        Map<String, Object> rec = recordOf(dir, "13", "Caribbean Stud", "stud_grand", "Puntos gratuitos");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!(mc.screen instanceof GrandTableScreen)) {
                    if (++subGuard > 30) { failGame(rec, "Stud GUI did not open"); return cleanupAndFinish(mc, server, key); }
                    subWait = 2; return false;
                }
                if (!applyManualGrandWager(mc, server, root, rec, key.equals("omaha") ? "2000" : "125")) {
                    if (++subGuard > 80) {
                        failGame(rec, "Manual amount was not accepted by the Grand table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 2;
                    return false;
                }
                rec.put("gui_opened", true);
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                pointsBefore = snap == null ? 0 : snap.sessionPoints();
                rec.put("points_initial", pointsBefore);
                capture(mc, dir, "01_initial_lobby.png");
                clickButton(mc, "start round", "iniciar ronda");
                subWait = 8;
                subStep = 3;
            }
            case 3 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                GrandVisualState clientVis = clientMinigameVisual(mc, root);
                capture(mc, dir, "02_active_hand.png");
                if (snap != null) {
                    rec.put("active_dealer_public_cards", snap.publicCards());
                    rec.put("active_own_cards", snap.privateCards());
                    rec.put("privacy_dealer_4_hidden", snap.publicCards().size() == 1
                            && (clientVis == null || clientVis.publicCards().size() == 1));
                }
                clickButton(mc, "play hand", "jugar mano");
                subWait = 8;
                subStep = 4;
            }
            case 4 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                capture(mc, dir, "03_terminal_showdown.png");
                if (snap != null) {
                    rec.put("terminal_dealer_cards", snap.publicCards());
                    rec.put("terminal_public", snap.publicFields());
                    rec.put("terminal_private", snap.privateFields());
                    rec.put("points_final", snap.sessionPoints());
                    rec.put("status_lines", snapshotLineStrings(snap));
                }
                if (mc.screen != null) mc.screen.onClose();
                mc.options.hideGui = true;
                aimAt(mc, modelCenters.get(key));
                subWait = 4;
                subStep = 5;
            }
            case 5 -> {
                capture(mc, dir, "03b_3d_table.png");
                mc.options.hideGui = false;
                subGuard = 0;
                subStep = 6;
            }
            case 6 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap != null && "lobby".equals(snap.phase())) {
                    rightClickBlock(mc, key);
                    subWait = 10;
                    subStep = 7;
                    return false;
                }
                if (++subGuard > 180) { failGame(rec, "Stud did not reset to LOBBY"); return cleanupAndFinish(mc, server, key); }
                subWait = 3;
            }
            case 7 -> {
                capture(mc, dir, "04_reset_lobby.png");
                rec.put("reset_start_ready", hasButton(mc, "start round", "iniciar ronda"));
                recordMinigameWallet(rec, server, key, readBalanceSafe(server));
                rec.put("completed_rounds", 1);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASK 15: 14 — MINES (mines_grand, Free points + strict privacy check)
    // =========================================================================
    private boolean taskPlayMines(Minecraft mc, IntegratedServer server) {
        final String key = "mines";
        final String dir = "14_mines";
        Map<String, Object> rec = recordOf(dir, "14", "Mines", "mines_grand", "Puntos gratuitos");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!(mc.screen instanceof GrandTableScreen)) {
                    if (++subGuard > 30) { failGame(rec, "Mines GUI did not open"); return cleanupAndFinish(mc, server, key); }
                    subWait = 2; return false;
                }
                if (!applyManualGrandWager(mc, server, root, rec, key.equals("omaha") ? "2000" : "125")) {
                    if (++subGuard > 80) {
                        failGame(rec, "Manual amount was not accepted by the Grand table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 2;
                    return false;
                }
                rec.put("gui_opened", true);
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                pointsBefore = snap == null ? 0 : snap.sessionPoints();
                rec.put("points_initial", pointsBefore);
                capture(mc, dir, "01_initial_lobby.png");
                clickButton(mc, "start round 3", "iniciar ronda 3");
                subWait = 8;
                subStep = 3;
            }
            case 3 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                GrandVisualState clientVis = clientMinigameVisual(mc, root);
                capture(mc, dir, "02_active_playing.png");
                String mask = snap == null ? "" : snap.publicFields().getOrDefault("board_mask", "");
                boolean noHazardsLeaked = !mask.contains("H")
                        && (clientVis == null || (clientVis.intField("revealed_hazard_mask", 0) == 0
                        && clientVis.intField("triggered_hazard_index", -1) == -1));
                rec.put("privacy_active_no_hazards_leaked", noHazardsLeaked);
                // Reveal cell 1 (index 0)
                clickButton(mc, "open cell 1", "abrir casilla 1");
                subWait = 8;
                subStep = 4;
            }
            case 4 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap != null && "playing".equals(snap.phase())) {
                    // Reveal cell 2 (index 1)
                    clickButton(mc, "open cell 2", "abrir casilla 2");
                    subWait = 8;
                    subStep = 5;
                    return false;
                }
                subStep = 7; // Hit hazard on cell 1 — already in SHOWING!
            }
            case 5 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                GrandVisualState clientVis = clientMinigameVisual(mc, root);
                capture(mc, dir, "02b_revealed_cells.png");
                if (snap != null && "playing".equals(snap.phase())) {
                    String mask = snap.publicFields().getOrDefault("board_mask", "");
                    rec.put("mid_round_mask", mask);
                    rec.put("mid_round_privacy_ok", !mask.contains("H")
                            && (clientVis == null || clientVis.intField("revealed_hazard_mask", 0) == 0));
                    // Close GUI while PLAYING to capture 3D vault showing ONLY opened safe lids + emerald gems!
                    if (mc.screen != null) mc.screen.onClose();
                    mc.options.hideGui = true;
                    aimAt(mc, modelCenters.get(key));
                    subWait = 6;
                    subStep = 6;
                    return false;
                }
                subStep = 7;
            }
            case 6 -> {
                capture(mc, dir, "02c_3d_active_vault_safe_only.png");
                mc.options.hideGui = false;
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 65;
            }
            case 65 -> {
                clickButton(mc, "finish round", "finalizar ronda");
                subWait = 8;
                subStep = 7;
            }
            case 7 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                capture(mc, dir, "03_terminal_result.png");
                if (snap != null) {
                    rec.put("terminal_phase", snap.phase());
                    rec.put("terminal_public", snap.publicFields());
                    rec.put("points_final", snap.sessionPoints());
                    rec.put("status_lines", snapshotLineStrings(snap));
                }
                if (mc.screen != null) mc.screen.onClose();
                mc.options.hideGui = true;
                aimAt(mc, modelCenters.get(key));
                subWait = 5;
                subStep = 8;
            }
            case 8 -> {
                capture(mc, dir, "03b_3d_terminal_vault.png");
                mc.options.hideGui = false;
                subGuard = 0;
                subStep = 9;
            }
            case 9 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap != null && "lobby".equals(snap.phase())) {
                    rightClickBlock(mc, key);
                    subWait = 10;
                    subStep = 10;
                    return false;
                }
                if (++subGuard > 160) { failGame(rec, "Mines did not reset to LOBBY"); return cleanupAndFinish(mc, server, key); }
                subWait = 3;
            }
            case 10 -> {
                capture(mc, dir, "04_reset_lobby.png");
                rec.put("reset_start_ready", hasButton(mc, "start round 3", "iniciar ronda 3"));
                recordMinigameWallet(rec, server, key, readBalanceSafe(server));
                rec.put("completed_rounds", 1);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASK 16: 15 — LIMBO (limbo_grand, Free points)
    // =========================================================================
    private boolean taskPlayLimbo(Minecraft mc, IntegratedServer server) {
        final String key = "limbo";
        final String dir = "15_limbo";
        Map<String, Object> rec = recordOf(dir, "15", "Limbo", "limbo_grand", "Puntos gratuitos");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!(mc.screen instanceof GrandTableScreen)) {
                    if (++subGuard > 30) { failGame(rec, "Limbo GUI did not open"); return cleanupAndFinish(mc, server, key); }
                    subWait = 2; return false;
                }
                if (!applyManualGrandWager(mc, server, root, rec, key.equals("omaha") ? "2000" : "125")) {
                    if (++subGuard > 80) {
                        failGame(rec, "Manual amount was not accepted by the Grand table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 2;
                    return false;
                }
                rec.put("gui_opened", true);
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                pointsBefore = snap == null ? 0 : snap.sessionPoints();
                rec.put("points_initial", pointsBefore);
                capture(mc, dir, "01_initial_lobby.png");
                // Test + Target button
                rec.put("target_up_clicked", clickButton(mc, "+ target", "+ objetivo"));
                subWait = 5;
                subStep = 3;
            }
            case 3 -> {
                capture(mc, dir, "01b_target_adjusted.png");
                rec.put("launch_clicked", clickButton(mc, "launch", "lanzar"));
                subWait = 10;
                subStep = 4;
            }
            case 4 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                capture(mc, dir, "02_terminal_result.png");
                if (snap != null) {
                    rec.put("terminal_phase", snap.phase());
                    rec.put("terminal_public", snap.publicFields());
                    rec.put("points_final", snap.sessionPoints());
                    rec.put("status_lines", snapshotLineStrings(snap));
                }
                if (mc.screen != null) mc.screen.onClose();
                mc.options.hideGui = true;
                aimAt(mc, modelCenters.get(key).add(0.0, 0.35, 0.0));
                subWait = 6;
                subStep = 5;
            }
            case 5 -> {
                capture(mc, dir, "03_3d_pointer.png");
                mc.options.hideGui = false;
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 6;
            }
            case 6 -> {
                if (mc.screen instanceof GrandTableScreen) {
                    // New round is on page 2 in Limbo SHOWING — use paginated click!
                    rec.put("new_round_clicked", clickButtonPaginated(mc, "new round", "nueva ronda"));
                }
                subWait = 8;
                subStep = 7;
            }
            case 7 -> {
                capture(mc, dir, "04_reset_lobby.png");
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                rec.put("reset_phase", snap == null ? "null" : snap.phase());
                recordMinigameWallet(rec, server, key, readBalanceSafe(server));
                rec.put("completed_rounds", 1);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASK 17: 17 — OMAHA (omaha_grand, Free points vs OmahaBot AI)
    // =========================================================================
    private boolean taskPlayOmaha(Minecraft mc, IntegratedServer server) {
        final String key = "omaha";
        final String dir = "17_omaha";
        Map<String, Object> rec = recordOf(dir, "17", "Omaha", "omaha_grand", "Puntos gratuitos");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!(mc.screen instanceof GrandTableScreen)) {
                    if (++subGuard > 30) { failGame(rec, "Omaha GUI did not open"); return cleanupAndFinish(mc, server, key); }
                    subWait = 2; return false;
                }
                if (!applyManualGrandWager(mc, server, root, rec, key.equals("omaha") ? "2000" : "125")) {
                    if (++subGuard > 80) {
                        failGame(rec, "Manual amount was not accepted by the Grand table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 2;
                    return false;
                }
                rec.put("gui_opened", true);
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                pointsBefore = snap == null ? 0 : snap.sessionPoints();
                rec.put("points_initial", pointsBefore);
                capture(mc, dir, "01_initial_lobby.png");
                clickButton(mc, "start round", "iniciar ronda");
                subGuard = 0;
                subCounter = 0;
                subWait = 10;
                subStep = 3;
            }
            case 3 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap != null && "showing".equals(snap.phase())) {
                    subStep = 4;
                    return false;
                }
                if (snap != null && "playing".equals(snap.phase())) {
                    if (!flagA && snap.privateCards().size() == 4) {
                        flagA = true;
                        capture(mc, dir, "02_active_preflop.png");
                        GrandVisualState clientVis = clientMinigameVisual(mc, root);
                        rec.put("active_own_4_cards", snap.privateCards());
                        rec.put("privacy_no_hole_in_world", clientVis == null
                                || clientVis.publicCards().stream().noneMatch(snap.privateCards()::contains));
                        rec.put("pagination_visible", hasButton(mc, "›"));
                    }
                    if (!flagB && snap.publicCards().size() >= 3) {
                        flagB = true;
                        capture(mc, dir, "02b_active_board.png");
                        rec.put("community_board_seen", snap.publicCards());
                    }
                    // Play legal actions: Check -> Call -> Raise -> All-in (with confirm!)
                    if (clickButtonPaginated(mc, "check", "pasar")
                            || clickButtonPaginated(mc, "call", "igualar")) {
                        subCounter++;
                        subWait = 8;
                        return false;
                    }
                    if (clickButtonPaginated(mc, "all-in", "todo")) {
                        // All-in requires Confirm click!
                        subWait = 3;
                        subStep = 35;
                        return false;
                    }
                }
                if (++subGuard > 360) { failGame(rec, "Omaha hand timed out"); return cleanupAndFinish(mc, server, key); }
                subWait = 4;
            }
            case 35 -> {
                clickButton(mc, "confirm", "confirmar");
                subCounter++;
                subWait = 8;
                subStep = 3;
            }
            case 4 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                capture(mc, dir, "03_terminal_showdown.png");
                if (snap != null) {
                    rec.put("terminal_board", snap.publicCards());
                    rec.put("terminal_own_cards", snap.privateCards());
                    rec.put("terminal_public", snap.publicFields());
                    rec.put("terminal_private", snap.privateFields());
                    rec.put("points_final", snap.sessionPoints());
                    rec.put("player_actions_taken", subCounter);
                    rec.put("status_lines", snapshotLineStrings(snap));
                }
                if (mc.screen != null) mc.screen.onClose();
                mc.options.hideGui = true;
                aimAt(mc, modelCenters.get(key));
                subWait = 4;
                subStep = 5;
            }
            case 5 -> {
                capture(mc, dir, "03b_3d_table.png");
                mc.options.hideGui = false;
                subGuard = 0;
                subStep = 6;
            }
            case 6 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                if (snap != null && "lobby".equals(snap.phase())) {
                    rightClickBlock(mc, key);
                    subWait = 10;
                    subStep = 7;
                    return false;
                }
                if (++subGuard > 180) { failGame(rec, "Omaha did not reset to LOBBY"); return cleanupAndFinish(mc, server, key); }
                subWait = 3;
            }
            case 7 -> {
                capture(mc, dir, "04_reset_lobby.png");
                rec.put("reset_start_ready", hasButton(mc, "start round", "iniciar ronda"));
                recordMinigameWallet(rec, server, key, readBalanceSafe(server));
                rec.put("completed_rounds", 1);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // SHARED HELPER FOR INSTANT-RESOLVE SOLO V3 GAMES (Coin Flip, Chuck-a-Luck, Fan-Tan, Boule)
    // =========================================================================
    private boolean runInstantSelectV3Game(Minecraft mc, IntegratedServer server, String key, String dir,
                                           String id, String name, String blockId,
                                           String[] selectNeedles, String worldShotName, boolean testPagination) {
        Map<String, Object> rec = recordOf(dir, id, name, blockId, "Puntos gratuitos");
        BlockPos root = placedRoots.get(key);

        switch (subStep) {
            case 0 -> {
                balanceBefore = readBalanceSafe(server);
                approachBlock(mc, server, key);
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                if (!(mc.screen instanceof GrandTableScreen)) {
                    if (++subGuard > 30) { failGame(rec, name + " GUI did not open"); return cleanupAndFinish(mc, server, key); }
                    subWait = 2; return false;
                }
                if (!applyManualGrandWager(mc, server, root, rec, key.equals("omaha") ? "2000" : "125")) {
                    if (++subGuard > 80) {
                        failGame(rec, "Manual amount was not accepted by the Grand table");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 2;
                    return false;
                }
                rec.put("gui_opened", true);
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                pointsBefore = snap == null ? 0 : snap.sessionPoints();
                rec.put("points_initial", pointsBefore);
                rec.put("initial_buttons", visibleButtons(mc));
                capture(mc, dir, "01_initial_lobby.png");
                if (testPagination && hasButton(mc, "›")) {
                    clickButton(mc, "›");
                    rec.put("pagination_next_clicked", true);
                    subWait = 5;
                    subStep = 25;
                    return false;
                }
                rec.put("select_clicked", clickButtonPaginated(mc, selectNeedles));
                subWait = 10;
                subStep = 3;
            }
            case 25 -> {
                capture(mc, dir, "01b_controls_page2.png");
                rec.put("page2_buttons", visibleButtons(mc));
                rec.put("select_clicked", clickButtonPaginated(mc, selectNeedles));
                subWait = 10;
                subStep = 3;
            }
            case 3 -> {
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                GrandVisualState clientVis = clientMinigameVisual(mc, root);
                if (snap == null || !"showing".equals(snap.phase()) || clientVis == null || !clientVis.isShowing()) {
                    if (++subGuard > 120) {
                        failGame(rec, "The authorized result did not reach both client and server");
                        return cleanupAndFinish(mc, server, key);
                    }
                    subWait = 2;
                    return false;
                }
                if (!terminalFrameReady(2)) return false;
                if ("cobbledollars".equals(snap.publicFields().get("economy_mode"))) {
                    rec.put("economy", "CobbleDollars");
                    rec.put("balance_before", balanceBefore.toString());
                    rec.put("stake", snap.publicFields().get("wager"));
                    if ("coin_flip".equals(key)) {
                        BigInteger stake = new BigInteger(snap.publicFields().get("wager"));
                        BigInteger gross = snap.publicFields().get("outcome").equals("win")
                                ? stake.multiply(BigInteger.TWO) : BigInteger.ZERO;
                        rec.put("balance_expected", balanceBefore.subtract(stake).add(gross).toString());
                    }
                }
                capture(mc, dir, "02_terminal_result.png");
                if (snap != null) {
                    rec.put("terminal_phase", snap.phase());
                    rec.put("terminal_public", snap.publicFields());
                    rec.put("terminal_private", snap.privateFields());
                    rec.put("points_final", snap.sessionPoints());
                    rec.put("status_lines", snapshotLineStrings(snap));
                }
                if (clientVis != null) {
                    rec.put("client_be_state", clientVis.state());
                    rec.put("client_be_event", clientVis.event());
                    rec.put("client_be_ints", clientVis.ints());
                    rec.put("client_be_strings", clientVis.strings());
                }
                if (mc.screen != null) mc.screen.onClose();
                mc.options.hideGui = true;
                aimAt(mc, modelCenters.get(key));
                subWait = 8; // Let 3D animation settle nicely
                subStep = 4;
            }
            case 4 -> {
                capture(mc, dir, worldShotName);
                mc.options.hideGui = false;
                rightClickBlock(mc, key);
                subWait = 10;
                subStep = 5;
            }
            case 5 -> {
                if (mc.screen instanceof GrandTableScreen) {
                    clickButtonPaginated(mc, "new round", "nueva ronda");
                }
                subWait = 8;
                subStep = 6;
            }
            case 6 -> {
                capture(mc, dir, "04_reset_lobby.png");
                MinigameSnapshotPayload snap = serverMinigameSnap(server, root);
                rec.put("reset_phase", snap == null ? "null" : snap.phase());
                BigInteger finalBalance = readBalanceSafe(server);
                if (rec.get("balance_expected") instanceof String expected) {
                    rec.put("balance_final", finalBalance.toString());
                    boolean correct = expected.equals(finalBalance.toString());
                    rec.put("balance_matches", correct);
                    if (!correct) {
                        failGame(rec, "Wallet differs from the authorized result");
                    }
                }
                recordMinigameWallet(rec, server, key, finalBalance);
                if (snap == null || !"lobby".equals(snap.phase())) {
                    failGame(rec, "The table did not reset to the lobby");
                }
                rec.put("completed_rounds", 1);
                return cleanupAndFinish(mc, server, key);
            }
        }
        return false;
    }

    // =========================================================================
    // TASK 19: TRANSVERSAL QA (Live CD Lobby Refresh, 4 Orientations, Scale 3, ES Locale)
    // =========================================================================
    private boolean taskTransversalQa(Minecraft mc, IntegratedServer server) {
        switch (subStep) {
            // 19A: Live CobbleDollars balance refresh in LOBBY without reopening GUI!
            case 0 -> {
                approachBlock(mc, server, "slots");
                subWait = 10;
                subStep = 1;
            }
            case 1 -> {
                rightClickBlock(mc, "slots");
                subWait = 10;
                subStep = 2;
            }
            case 2 -> {
                balanceBefore = readBalanceSafe(server);
                BigInteger nextBal = balanceBefore.add(BigInteger.valueOf(250));
                server.execute(() -> {
                    ServerPlayer sp = singlePlayer(server);
                    if (sp != null) {
                        setCobbleDollars(sp, nextBal);
                    }
                });
                subWait = 30; // Wait > 20 ticks without closing screen!
                subStep = 3;
            }
            case 3 -> {
                capture(mc, "19_transversal_qa", "01_live_cobbledollars_lobby_refresh.png");
                TableVisualSnapshot snap = serverCasinoSnap(server, placedRoots.get("slots"));
                BigInteger expected = balanceBefore.add(BigInteger.valueOf(250));
                boolean refreshed = snap != null && snap.table().lines().stream()
                        .anyMatch(l -> l.key().equals("casino.cobbleroyale.balance")
                                && !l.args().isEmpty() && l.args().getFirst().equals(expected.toString()));
                transversalRecords.put("live_cd_lobby_refresh_ok", refreshed);
                transversalRecords.put("live_cd_expected", expected.toString());
                if (mc.screen != null) mc.screen.onClose();
                unseatCleanly(server);
                // 19B: 4-Orientation world captures (Crash, Coin Flip, Chuck-a-Luck, European Roulette)
                mc.options.hideGui = true;
                teleport(mc, server, 6.0, FLOOR_Y + 6.0, 56.0, 0f, 24f);
                subWait = 18;
                subStep = 4;
            }
            case 4 -> {
                capture(mc, "19_transversal_qa", "02_four_orientations_crash.png");
                teleport(mc, server, 46.0, FLOOR_Y + 5.0, 56.0, 0f, 24f);
                subWait = 16;
                subStep = 5;
            }
            case 5 -> {
                capture(mc, "19_transversal_qa", "03_four_orientations_coin_and_chuck.png");
                teleport(mc, server, 14.0, FLOOR_Y + 7.5, 63.0, 0f, 32f);
                subWait = 16;
                subStep = 6;
            }
            case 6 -> {
                capture(mc, "19_transversal_qa", "04_four_orientations_euro_roulette.png");
                mc.options.hideGui = false;
                // 19C: Second GUI Scale (Scale 3 at 1280x720) on Boule, Omaha, Poker, Crash
                mc.options.guiScale().set(3);
                mc.resizeDisplay();
                subCounter = 0;
                subStep = 7;
            }
            case 7 -> {
                String[] scaleGames = {"boule", "omaha", "poker", "crash"};
                if (subCounter >= scaleGames.length) {
                    mc.options.guiScale().set(2);
                    mc.resizeDisplay();
                    subStep = 10;
                    return false;
                }
                approachBlock(mc, server, scaleGames[subCounter]);
                subWait = 8;
                subStep = 8;
            }
            case 8 -> {
                String[] scaleGames = {"boule", "omaha", "poker", "crash"};
                rightClickBlock(mc, scaleGames[subCounter]);
                subWait = 10;
                subStep = 9;
            }
            case 9 -> {
                String[] scaleGames = {"boule", "omaha", "poker", "crash"};
                capture(mc, "19_transversal_qa", "05_scale3_" + scaleGames[subCounter] + ".png");
                if (mc.screen != null) mc.screen.onClose();
                unseatCleanly(server);
                subCounter++;
                subWait = 4;
                subStep = 7;
            }
            // 19D: Spanish (es_es) locale verification
            case 10 -> {
                mc.getLanguageManager().setSelected("es_es");
                mc.options.languageCode = "es_es";
                languageReloadStarted = System.nanoTime();
                LOGGER.info("Starting instrumented es_es resource reload after {} captured frames", renderedFrames);
                languageReload = mc.reloadResourcePacks();
                subWait = 20;
                subStep = 11;
            }
            case 11 -> {
                if (!languageReload.isDone() || mc.getOverlay() != null) {
                    if (System.nanoTime() - languageReloadStarted > 120_000_000_000L) {
                        throw new IllegalStateException("Spanish resource reload did not complete within 120 seconds");
                    }
                    subWait = 4;
                    return false;
                }
                languageReload.join();
                long elapsedMs = (System.nanoTime() - languageReloadStarted) / 1_000_000L;
                transversalRecords.put("language_reload_ms", elapsedMs);
                LOGGER.info("Completed instrumented es_es resource reload in {} ms", elapsedMs);
                transversalRecords.put("spanish_locale_active", mc.getLanguageManager().getSelected());
                subCounter = 0;
                subStep = 12;
            }
            case 12 -> {
                String[] esGames = {"crash", "slots", "omaha", "boule", "red_dog", "stud", "mines", "andar_bahar"};
                if (subCounter >= esGames.length) {
                    fullReport.put("transversal_qa", transversalRecords);
                    return true;
                }
                approachBlock(mc, server, esGames[subCounter]);
                subWait = 8;
                subStep = 13;
            }
            case 13 -> {
                String[] esGames = {"crash", "slots", "omaha", "boule", "red_dog", "stud", "mines", "andar_bahar"};
                rightClickBlock(mc, esGames[subCounter]);
                subWait = 10;
                subStep = 14;
            }
            case 14 -> {
                String[] esGames = {"crash", "slots", "omaha", "boule", "red_dog", "stud", "mines", "andar_bahar"};
                capture(mc, "19_transversal_qa", "06_es_es_" + esGames[subCounter] + ".png");
                if (mc.screen != null) mc.screen.onClose();
                unseatCleanly(server);
                subCounter++;
                subWait = 4;
                subStep = 12;
            }
        }
        return false;
    }

    // =========================================================================
    // UTILITIES (REAL CLIENT INTERACTION, SCREENSHOTS, LOGGING)
    // =========================================================================
    private String classicKey(String game) {
        return compact ? "compact_" + game : game;
    }

    private boolean classicReady(Minecraft mc, IntegratedServer server, String key) {
        if (!(mc.screen instanceof CasinoTableScreen)) {
            if (subGuard % 8 == 0 && mc.level.isLoaded(interactTargets.get(key))
                    && mc.player.distanceToSqr(Vec3.atCenterOf(interactTargets.get(key))) < 16) {
                rightClickBlock(mc, key);
            }
            return false;
        }
        var snapshot = serverCasinoSnap(server, placedRoots.get(key));
        if (snapshot != null && snapshot.table().lines().stream()
                .anyMatch(line -> line.key().equals("casino.cobbleroyale.table.seated"))) {
            return true;
        }
        clickButton(mc, "take a seat", "sentarse", "tomar asiento");
        return false;
    }

    private void approachBlock(Minecraft mc, IntegratedServer server, String key) {
        if (mc.screen != null) {
            mc.screen.onClose();
        }
        mc.options.hideGui = false;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        unseatCleanly(server);
        Vec3 pos = approachPoints.get(key);
        Vec3 target = Vec3.atCenterOf(interactTargets.get(key));
        float[] rot = lookAngles(pos.add(0, 1.62, 0), target);
        teleport(mc, server, pos.x, pos.y, pos.z, rot[0], rot[1]);
        if (mc.player != null) {
            mc.player.getInventory().setItem(mc.player.getInventory().selected, ItemStack.EMPTY);
        }
    }

    private void rightClickBlock(Minecraft mc, String key) {
        if (mc.player == null || mc.gameMode == null) return;
        BlockPos hitPos = interactTargets.get(key);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(hitPos), Direction.NORTH, hitPos, false);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
    }

    private boolean cleanupAndFinish(Minecraft mc, IntegratedServer server, String key) {
        mc.setCameraEntity(mc.player);
        if (mc.screen != null) {
            // Try clicking Leave cleanly when in LOBBY, then close
            clickButton(mc, "leave seat", "dejar el asiento");
            mc.screen.onClose();
        }
        mc.options.hideGui = false;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        unseatCleanly(server);
        return true;
    }

    private void unseatCleanly(IntegratedServer server) {
        server.execute(() -> {
            ServerPlayer sp = singlePlayer(server);
            if (sp != null) {
                CasinoServer rt = CobbleRoyale.runtime(server);
                if (rt != null) {
                    rt.onPlayerLeave(sp.getUUID());
                }
                if (sp.isPassenger()) {
                    sp.stopRiding();
                }
            }
        });
    }

    private void teleport(Minecraft mc, IntegratedServer server, double x, double y, double z, float yaw, float pitch) {
        server.execute(() -> {
            ServerLevel level = server.overworld();
            level.setDayTime(6000L);
            ServerPlayer sp = singlePlayer(server);
            if (sp != null) {
                if (sp.isPassenger()) sp.stopRiding();
                sp.getAbilities().mayfly = true;
                sp.getAbilities().flying = (y > FLOOR_Y + 1.2);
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

    private void setCrashCamera(Minecraft mc, String key) {
        Vec3 center = modelCenters.get(key);
        Vec3 vantage = center.add(3.0, -1.85, -6.0);
        ArmorStand camera = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
        camera.setPos(vantage);
        float[] angles = lookAngles(camera.getEyePosition(), center);
        camera.setYRot(angles[0]);
        camera.setXRot(angles[1]);
        camera.setYHeadRot(angles[0]);
        camera.setOldPosAndRot();
        camera.yHeadRotO = angles[0];
        mc.setCameraEntity(camera);
    }

    private void aimAt(Minecraft mc, Vec3 target) {
        if (mc.player == null || target == null) return;
        float[] rot = lookAngles(mc.player.getEyePosition(), target);
        mc.player.setYRot(rot[0]);
        mc.player.setXRot(rot[1]);
        mc.player.setYHeadRot(rot[0]);
    }

    private static float[] lookAngles(Vec3 eye, Vec3 target) {
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float pitch = (float) -(Mth.atan2(dy, horiz) * Mth.RAD_TO_DEG);
        return new float[]{yaw, Mth.clamp(pitch, -89.0F, 89.0F)};
    }

    private boolean hasButton(Minecraft mc, String... needles) {
        if (mc.screen == null) return false;
        for (GuiEventListener child : mc.screen.children()) {
            if (child instanceof Button btn && btn.active && btn.visible) {
                String label = btn.getMessage().getString().toLowerCase(Locale.ROOT);
                for (String n : needles) {
                    if (label.contains(n.toLowerCase(Locale.ROOT))) return true;
                }
            }
        }
        return false;
    }

    private boolean clickButton(Minecraft mc, String... needles) {
        if (mc.screen == null) return false;
        for (GuiEventListener child : mc.screen.children()) {
            if (child instanceof Button btn && btn.active && btn.visible) {
                String label = btn.getMessage().getString().toLowerCase(Locale.ROOT);
                for (String n : needles) {
                    if (label.contains(n.toLowerCase(Locale.ROOT))) {
                        LOGGER.info("QA click '{}' on {}", label, mc.screen.getClass().getSimpleName());
                        btn.onPress();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean clickButtonPaginated(Minecraft mc, String... needles) {
        if (clickButton(mc, needles)) return true;
        // Try paging forward up to 3 pages
        for (int p = 0; p < 3; p++) {
            if (!clickButton(mc, "›")) break;
            if (clickButton(mc, needles)) return true;
        }
        // Try paging back up to 3 pages
        for (int p = 0; p < 3; p++) {
            if (!clickButton(mc, "‹")) break;
            if (clickButton(mc, needles)) return true;
        }
        return false;
    }

    private boolean applyManualGrandWager(Minecraft mc, IntegratedServer server, BlockPos root,
                                          Map<String, Object> record, String amount) {
        MinigameSnapshotPayload snapshot = serverMinigameSnap(server, root);
        if (snapshot != null && amount.equals(snapshot.publicFields().get("wager"))) {
            record.put("manual_amount_confirmed", amount);
            return true;
        }
        if (!record.containsKey("manual_amount_sent")) {
            setWagerBox(mc, amount);
            if (clickButton(mc, "apply amount", "aplicar importe")) {
                record.put("manual_amount_sent", amount);
            }
        }
        return false;
    }

    private void setWagerBox(Minecraft mc, String value) {
        if (mc.screen == null) return;
        for (GuiEventListener child : mc.screen.children()) {
            if (child instanceof EditBox box) {
                box.setValue(value);
                return;
            }
        }
    }

    private List<String> visibleButtons(Minecraft mc) {
        List<String> out = new ArrayList<>();
        if (mc.screen == null) return out;
        for (GuiEventListener child : mc.screen.children()) {
            if (child instanceof Button btn && btn.visible) {
                String label = btn.getMessage().getString();
                if (!label.isEmpty()) {
                    out.add(label + (btn.active ? "" : " [disabled]"));
                }
            }
        }
        return out;
    }

    private boolean terminalFrameReady(int requiredFrames) {
        // A tick may observe the new controls while the framebuffer still contains the previous frame.
        if (terminalFrame < 0) {
            terminalFrame = renderedFrames;
            return false;
        }
        if (renderedFrames - terminalFrame < requiredFrames) return false;
        terminalFrame = -1;
        return true;
    }

    private void capture(Minecraft mc, String subDir, String filename) {
        try {
            Path dir = outRoot.resolve(subDir);
            Files.createDirectories(dir);
            Path target = dir.resolve(filename);
            try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                img.writeToFile(target);
            }
            LOGGER.info("Captured screenshot: {}/{}", subDir, filename);
        } catch (IOException ex) {
            LOGGER.error("Failed screenshot {}/{}", subDir, filename, ex);
        }
    }

    private Map<String, Object> recordOf(String dir, String id, String game, String blockId, String economy) {
        return gameRecords.computeIfAbsent(dir, k -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("game", game);
            m.put("block_id", blockId);
            m.put("economy", economy);
            m.put("folder", dir);
            m.put("completed_rounds", 0);
            m.put("defects", new ArrayList<String>());
            return m;
        });
    }

    @SuppressWarnings("unchecked")
    private void failGame(Map<String, Object> rec, String reason) {
        LOGGER.error("QA FAIL [{}]: {}", rec.get("game"), reason);
        ((List<String>) rec.get("defects")).add(reason);
    }

    private static ServerPlayer singlePlayer(IntegratedServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        return players.isEmpty() ? null : players.getFirst();
    }

    private void recordMinigameWallet(Map<String, Object> record, IntegratedServer server, String key, BigInteger after) {
        BigInteger configured = server.submit(() -> CobbleRoyale.runtime(server).config().minigameWager(MinigameId.byId(key))).join();
        record.put("balance_before", balanceBefore.toString());
        record.put("balance_final", after.toString());
        if (configured == null) {
            record.put("cobbledollars_untouched", after.equals(balanceBefore));
        } else {
            record.put("economy", "CobbleDollars");
            record.put("economy_game_id", key);
            record.putIfAbsent("stake", record.getOrDefault("manual_amount_confirmed", configured.toString()));
        }
    }

    private static BigInteger readBalanceSafe(IntegratedServer server) {
        return server.submit(() -> {
            ServerPlayer sp = singlePlayer(server);
            CasinoServer rt = CobbleRoyale.runtime(server);
            if (sp == null || rt == null || !rt.canWager()) {
                throw new IllegalStateException("Cannot read the QA wallet on the server thread");
            }
            return rt.economy().balance(sp);
        }).join();
    }

    private static void setCobbleDollars(ServerPlayer sp, BigInteger amount) {
        try {
            sp.getClass().getMethod("cobbleDollars$setCobbleDollars", BigInteger.class).invoke(sp, amount);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot seed the QA wallet", error);
        }
    }

    private static MinigameSnapshotPayload serverMinigameSnap(IntegratedServer server, BlockPos root) {
        return server.submit(() -> {
            ServerPlayer sp = singlePlayer(server);
            if (sp != null && server.overworld().getBlockEntity(root) instanceof MinigameBlockEntity mbe) {
                return mbe.snapshotFor(sp);
            }
            return null;
        }).join();
    }

    private static TableVisualSnapshot serverCasinoSnap(IntegratedServer server, BlockPos root) {
        return server.submit(() -> {
            ServerPlayer sp = singlePlayer(server);
            if (sp != null && server.overworld().getBlockEntity(root) instanceof CasinoBlockEntity cbe) {
                return cbe.snapshotFor(sp);
            }
            return null;
        }).join();
    }

    private static GrandVisualState serverCasinoVisual(IntegratedServer server, BlockPos root) {
        // Level.getBlockEntity returns null on the client thread for a ServerLevel.
        return server.submit(() -> server.overworld().getBlockEntity(root) instanceof CasinoBlockEntity table
                ? table.visualState() : null).join();
    }

    private static void recordClassicTimeout(Minecraft mc, IntegratedServer server, BlockPos root,
                                             Map<String, Object> record) {
        GrandVisualState state = serverCasinoVisual(server, root);
        GrandVisualState client = clientCasinoVisual(mc, root);
        TableVisualSnapshot snapshot = serverCasinoSnap(server, root);
        record.put("timeout_server_visual_state", state == null ? "missing" : state.state());
        record.put("timeout_client_visual_state", client == null ? "missing" : client.state());
        record.put("timeout_server_lines", snapshot == null ? List.of() : classicLineStrings(snapshot));
        record.put("timeout_balance", readBalanceSafe(server).toString());
    }

    private static CasinoBlockEntity clientCasinoBe(Minecraft mc, BlockPos root) {
        if (mc.level != null && mc.level.getBlockEntity(root) instanceof CasinoBlockEntity cbe) {
            return cbe;
        }
        return null;
    }

    private static GrandVisualState clientCasinoVisual(Minecraft mc, BlockPos root) {
        CasinoBlockEntity cbe = clientCasinoBe(mc, root);
        return cbe == null ? null : cbe.visualState();
    }

    private static GrandVisualState clientMinigameVisual(Minecraft mc, BlockPos root) {
        if (mc.level != null && mc.level.getBlockEntity(root) instanceof MinigameBlockEntity mbe) {
            return mbe.visualState();
        }
        return null;
    }

    private static List<String> snapshotLineStrings(MinigameSnapshotPayload snap) {
        List<String> out = new ArrayList<>();
        for (TableText t : snap.lines()) {
            out.add(t.key() + " -> " + t.component().getString());
        }
        return out;
    }

    private static List<String> classicLineStrings(TableVisualSnapshot snap) {
        List<String> out = new ArrayList<>();
        for (TableText t : snap.table().lines()) {
            out.add(t.key() + " -> " + t.component().getString());
        }
        return out;
    }

    private static List<List<String>> decodeSlotsGrid(int packed) {
        SlotSymbol[] syms = SlotSymbol.values();
        List<List<String>> rows = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            List<String> r = new ArrayList<>();
            for (int reel = 0; reel < 3; reel++) {
                int idx = SlotGame.unpackCell(packed, reel, row);
                r.add(syms[idx].id());
            }
            rows.add(r);
        }
        return rows;
    }

    private static int parseInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try { return Integer.parseInt(raw.trim()); } catch (NumberFormatException e) { return fallback; }
    }

    private static int parseLeadingInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isDigit(c)) sb.append(c);
            else if (!sb.isEmpty()) break;
        }
        return sb.isEmpty() ? fallback : parseInt(sb.toString(), fallback);
    }

    private static void copyDirectoryClean(Path src, Path dst) throws IOException {
        if (Files.exists(dst)) {
            try (Stream<Path> walk = Files.walk(dst)) {
                walk.sorted((a, b) -> b.compareTo(a)).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                });
            }
        }
        try (Stream<Path> walk = Files.walk(src)) {
            for (Path p : walk.toList()) {
                if (p.getFileName() != null && "session.lock".equals(p.getFileName().toString())) {
                    continue;
                }
                Path target = dst.resolve(src.relativize(p));
                if (Files.isDirectory(p)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private Map<String, Object> frameReport() {
        long[] samples = Arrays.copyOf(frameTimes, Math.min(frameSamples, frameTimes.length));
        if (samples.length == 0) {
            return Map.of("samples", 0);
        }
        Arrays.sort(samples);
        int slowCount = Math.max(1, samples.length / 100);
        double worst = Arrays.stream(samples, samples.length - slowCount, samples.length).average().orElseThrow();
        return Map.of("samples", samples.length, "avg_fps", 1e9 / Arrays.stream(samples).average().orElseThrow(),
                "one_percent_low_fps", 1e9 / worst, "p50_ms", percentile(samples, 0.50),
                "p95_ms", percentile(samples, 0.95), "p99_ms", percentile(samples, 0.99));
    }

    private static double percentile(long[] samples, double fraction) {
        return samples[(int) Math.ceil(samples.length * fraction) - 1] / 1e6;
    }

    private void writeReport() throws IOException {
        Files.createDirectories(outRoot);
        fullReport.put("games", gameRecords);
        fullReport.put("total_ticks", globalTick);
        fullReport.put("frames", frameReport());
        var gson = new GsonBuilder().setPrettyPrinting().create();
        Path temporary = outRoot.resolve("playthrough_log.tmp");
        Files.writeString(temporary, gson.toJson(fullReport) + "\n");
        Files.move(temporary, outRoot.resolve("playthrough_log.json"),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    private void finishAndStop(Minecraft mc) {
        if (done) return;
        done = true;
        try {
            fullReport.put("finished", !fullReport.containsKey("fatal_error"));
            writeReport();
            LOGGER.info("Wrote full playthrough log to {}", outRoot.resolve("playthrough_log.json"));
        } catch (IOException ex) {
            LOGGER.error("Failed writing playthrough_log.json", ex);
        }
        mc.stop();
    }
}
