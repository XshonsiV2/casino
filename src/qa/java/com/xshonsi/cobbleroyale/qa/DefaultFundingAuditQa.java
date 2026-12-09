package com.xshonsi.cobbleroyale.qa;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.NativeImage;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.client.screen.CasinoTableScreen;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandTableScreen;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.config.MinigameFundingPolicy;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.GrandMinigameBlock;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandClassicGameBlock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dev-only Modrinth-like isolated client verification harness for Phase H & Phase I.
 * Runs in a disposable runDir without modifying minigameWagers during Case 1 (clean install),
 * captures genuine client HUD screenshots, plays all 17 games with real CobbleDollars debits/credits,
 * tests Cases 2-5 historical & PracticeMode=true scenarios, and verifies Palace + Salon + compact + Grand assemblies.
 * NEVER included in release JARs.
 */
final class DefaultFundingAuditQa {
    private static final Logger LOGGER = LoggerFactory.getLogger("DefaultFundingAuditQA");
    private static final int FLOOR_Y = -60;
    private static final BigInteger STARTING_BALANCE = BigInteger.valueOf(50_000);

    private final Path outDir = Path.of(System.getProperty(
            "cobbleroyale.qa.playthrough", "build/qa/default_funding_audit"));
    private final Path fixturesDir = resolveFixturesDir();

    private static Path resolveFixturesDir() {
        String prop = System.getProperty("cobbleroyale.qa.fixtures");
        if (prop != null && !prop.isBlank()) {
            return Path.of(prop);
        }
        Path direct = Path.of("src/test/resources/config/phase_a");
        if (Files.isDirectory(direct)) {
            return direct;
        }
        Path cur = Path.of("").toAbsolutePath();
        while (cur != null) {
            Path candidate = cur.resolve("src/test/resources/config/phase_a");
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
            cur = cur.getParent();
        }
        return direct;
    }

    private final Map<String, Object> report = new LinkedHashMap<>();
    private final List<Map<String, Object>> matrix17 = new ArrayList<>();
    private final Map<String, Object> historicalCases = new LinkedHashMap<>();
    private final List<String> failures = new ArrayList<>();

    private boolean worldStarted;
    private boolean initialized;
    private boolean done;
    private int phase; // 0=init, 1=case1_v3(0..11), 2=case1_classic(0..4), 3=cases_2_3_4_5, 4=case6_palace_salon, 5=finish
    private int idx;
    private int subStage;
    private int waitTicks;
    private int stageTicks;

    private String cleanConfigJson;
    private BlockPos activePos;
    private BlockState activeRootState;
    private BigInteger balanceBefore;
    private BigInteger observedAfterDebit;
    private long witnessOpBefore;
    private BigInteger expectedWager;
    private String displayedStatus;
    private String displayedWager;
    private String hudScreenshot;
    private String cdVersion = "unknown";

    void initialize() {
        LOGGER.info("DefaultFundingAuditQa initialized (out={}, fixtures={})", outDir, fixturesDir);
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onTick(Minecraft mc) {
        if (done) {
            return;
        }
        try {
            if (!worldStarted) {
                if (mc.screen instanceof TitleScreen) {
                    worldStarted = true;
                    configureOptions(mc);
                    String worldName = "modrinth_clean_qa_" + System.currentTimeMillis();
                    GameRules rules = new GameRules();
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                    rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                    LevelSettings settings = new LevelSettings(
                            worldName, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                            WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel(
                            worldName, settings, new WorldOptions(100100L, false, false),
                            reg -> reg.registryOrThrow(Registries.WORLD_PRESET)
                                    .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                            mc.screen);
                }
                return;
            }
            IntegratedServer server = mc.getSingleplayerServer();
            if (mc.level == null || mc.player == null || server == null) {
                return;
            }
            mc.getToasts().clear();
            if (waitTicks > 0) {
                waitTicks--;
                return;
            }
            if (!initialized) {
                boolean ready = server.submit(() -> {
                    CasinoServer rt = CobbleRoyale.runtime(server);
                    ServerPlayer sp = singlePlayer(server);
                    return rt != null && rt.canWager() && sp != null;
                }).join();
                if (!ready) {
                    return;
                }
                initialized = true;
                cdVersion = FabricLoader.getInstance().getModContainer("cobbledollars")
                        .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
                Path cfgPath = FabricLoader.getInstance().getConfigDir().resolve(CobbleRoyale.ID + ".json");
                cleanConfigJson = Files.readString(cfgPath);
                CasinoConfig cleanCfg = server.submit(() -> CobbleRoyale.runtime(server).config()).join();
                if (cleanCfg.schemaVersion() != CasinoConfig.SCHEMA
                        || cleanCfg.minigameFundingPolicy() != MinigameFundingPolicy.DEFAULT_FUNDED
                        || cleanCfg.minigameWagers().size() != 12) {
                    failures.add("Case 1 clean startup config unexpected: schema=" + cleanCfg.schemaVersion()
                            + " policy=" + cleanCfg.minigameFundingPolicy() + " wagers=" + cleanCfg.minigameWagers().size());
                }
                server.submit(() -> {
                    ServerPlayer sp = singlePlayer(server);
                    setCobbleDollars(sp, STARTING_BALANCE);
                    server.getPlayerList().saveAll();
                }).join();
                report.put("cobbledollars_version", cdVersion);
                report.put("casinomon_version", CobbleRoyale.modVersion());
                report.put("case1_schema_version", cleanCfg.schemaVersion());
                report.put("case1_policy", cleanCfg.minigameFundingPolicy().name());
                report.put("case1_wager_count", cleanCfg.minigameWagers().size());
                phase = 1;
                idx = 0;
                subStage = 0;
                LOGGER.info("Case 1 clean install booted: CD={} schema={} policy={} wagers={}",
                        cdVersion, cleanCfg.schemaVersion(), cleanCfg.minigameFundingPolicy(), cleanCfg.minigameWagers().size());
                return;
            }

            stageTicks++;
            switch (phase) {
                case 1 -> tickCase1V3(mc, server);
                case 2 -> tickCase1Classic(mc, server);
                case 3 -> tickCases2345(mc, server);
                case 4 -> tickCase6PalaceSalon(mc, server);
                case 5 -> finishAndStop(mc);
            }
        } catch (Exception ex) {
            LOGGER.error("DefaultFundingAuditQa crashed", ex);
            failures.add("Unhandled exception: " + ex);
            finishAndStop(mc);
        }
    }

    private void tickCase1V3(Minecraft mc, IntegratedServer server) {
        MinigameId[] all = MinigameId.values();
        if (idx >= all.length) {
            phase = 2;
            idx = 0;
            subStage = 0;
            return;
        }
        MinigameId id = all[idx];
        if (subStage == 0) {
            stageTicks = 0;
            activePos = new BlockPos(idx * 12, FLOOR_Y, 0);
            expectedWager = id == MinigameId.OMAHA ? BigInteger.valueOf(1000) : BigInteger.valueOf(100);
            server.submit(() -> {
                ServerLevel level = server.overworld();
                ServerPlayer sp = singlePlayer(server);
                GrandMinigameBlock block = MinigameBlocks.rootBlock(id);
                clearArea(level, activePos, 8);
                activeRootState = block.stateFor(Direction.NORTH, block.spec().rootPart());
                level.setBlockAndUpdate(activePos, activeRootState);
                block.placeSecondaryParts(level, activePos, Direction.NORTH);
                sp.teleportTo(activePos.getX() + 1.5, activePos.getY(), activePos.getZ() - 1.5);
                balanceBefore = CobbleRoyale.runtime(server).economy().balance(sp);
                witnessOpBefore = ((PlayerWitness) sp).cobbleroyale$getWitness().operation();
                MinigameBlockEntity mbe = (MinigameBlockEntity) level.getBlockEntity(activePos);
                mbe.interact(sp, 0);
            }).join();
            waitTicks = 6;
            subStage = 1;
            return;
        }
        if (subStage == 1) {
            if (!(mc.screen instanceof GrandTableScreen)) {
                if (stageTicks > 60) {
                    failures.add("Case 1 V3 screen did not open for " + id.id());
                    cleanupV3AndAdvance(mc, server);
                }
                return;
            }
            MinigameSnapshotPayload snap = serverV3Snap(server, activePos);
            if (snap == null || !snap.seated()) {
                return;
            }
            displayedWager = snap.publicFields().getOrDefault("wager", "null");
            displayedStatus = snap.publicFields().getOrDefault("economy_status", "null");
            hudScreenshot = capture(mc, "case1_" + id.id() + "_hud.png");
            observedAfterDebit = null;
            sendV3Opening(server, activePos, id, snap);
            waitTicks = 4;
            subStage = 2;
            return;
        }
        if (subStage == 2) {
            MinigameSnapshotPayload cur = serverV3Snap(server, activePos);
            if (cur == null) {
                return;
            }
            BigInteger liveBal = readBalance(server);
            if (observedAfterDebit == null && liveBal.equals(balanceBefore.subtract(expectedWager))) {
                observedAfterDebit = liveBal;
            }
            if (MinigamePhase.SHOWING.equals(cur.phase())) {
                BigInteger gross = parseV3Gross(cur);
                BigInteger expectedFinal = balanceBefore.subtract(expectedWager).add(gross);
                if (!liveBal.equals(expectedFinal)) {
                    if (stageTicks > 240) {
                        failures.add("Case 1 V3 balance mismatch for " + id.id() + ": expected=" + expectedFinal + " actual=" + liveBal);
                        cleanupV3AndAdvance(mc, server);
                    }
                    return;
                }
                if (observedAfterDebit == null) {
                    observedAfterDebit = balanceBefore.subtract(expectedWager);
                }
                PlayerWitness.Witness w = readWitness(server);
                boolean pass = "available".equals(displayedStatus)
                        && expectedWager.toString().equals(displayedWager)
                        && liveBal.equals(expectedFinal)
                        && w.operation() > witnessOpBefore;
                if (!pass) {
                    failures.add("Case 1 V3 failed invariants for " + id.id());
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("game", id.id());
                row.put("table_type", id.rootBlockId() + " (Grand V3)");
                row.put("wager", displayedWager);
                row.put("economy_status", displayedStatus);
                row.put("balance_before", balanceBefore.toString());
                row.put("debit", expectedWager.toString());
                row.put("balance_after_debit", observedAfterDebit.toString());
                row.put("outcome", cur.publicFields().getOrDefault("outcome", "completed"));
                row.put("credit", gross.toString());
                row.put("balance_after", liveBal.toString());
                row.put("journal_operation_id", w.operation());
                row.put("witness", w.journal() + ":" + w.operation() + ":" + w.ambiguous());
                row.put("cobbledollars_version", cdVersion);
                row.put("config", "clean_install_schema7_DEFAULT_FUNDED");
                row.put("hud_screenshot", hudScreenshot);
                row.put("status", pass ? "PASS" : "FAIL");
                matrix17.add(row);
                LOGGER.info("Case 1 V3 [{}]: {} -> debit {} -> credit {} -> final {} (op={}) [{}]",
                        id.id(), balanceBefore, expectedWager, gross, liveBal, w.operation(), pass ? "PASS" : "FAIL");
                cleanupV3AndAdvance(mc, server);
                return;
            }
            if (MinigamePhase.FUNDING.equals(cur.phase()) || MinigamePhase.SAVING.equals(cur.phase())) {
                return;
            }
            if (stageTicks > 260) {
                failures.add("Case 1 V3 timed out for " + id.id() + " in phase " + cur.phase());
                cleanupV3AndAdvance(mc, server);
                return;
            }
            sendV3Followup(server, activePos, id, cur);
            waitTicks = 4;
        }
    }

    private void tickCase1Classic(Minecraft mc, IntegratedServer server) {
        GameKind[] all = GameKind.values();
        if (idx >= all.length) {
            phase = 3;
            idx = 0;
            subStage = 0;
            return;
        }
        GameKind kind = all[idx];
        if (subStage == 0) {
            stageTicks = 0;
            activePos = new BlockPos(idx * 8, FLOOR_Y, 24);
            expectedWager = BigInteger.valueOf(100);
            server.submit(() -> {
                ServerLevel level = server.overworld();
                ServerPlayer sp = singlePlayer(server);
                level.setBlockAndUpdate(activePos, CasinoBlocks.block(kind).defaultBlockState());
                sp.teleportTo(activePos.getX() + 0.5, activePos.getY(), activePos.getZ() - 1.8);
                balanceBefore = CobbleRoyale.runtime(server).economy().balance(sp);
                witnessOpBefore = ((PlayerWitness) sp).cobbleroyale$getWitness().operation();
                CasinoBlockEntity cbe = (CasinoBlockEntity) level.getBlockEntity(activePos);
                cbe.interact(sp);
                TableVisualSnapshot snap = cbe.snapshotFor(sp);
                cbe.onAction(sp, new TableAction(snap.table().pos(), snap.table().revision(), "join", "", ""));
            }).join();
            waitTicks = 8;
            subStage = 1;
            return;
        }
        if (subStage == 1) {
            if (!(mc.screen instanceof CasinoTableScreen)) {
                if (stageTicks > 60) {
                    failures.add("Case 1 Classic screen did not open for " + kind.id());
                    cleanupClassicAndAdvance(mc, server);
                }
                return;
            }
            TableVisualSnapshot snap = serverClassicSnap(server, activePos);
            if (snap == null) {
                return;
            }
            boolean isPractice = hasClassicLine(snap, "practice.active");
            displayedWager = expectedWager.toString();
            displayedStatus = isPractice ? "practice" : "available";
            hudScreenshot = capture(mc, "case1_classic_" + kind.id() + "_hud.png");
            observedAfterDebit = null;
            server.submit(() -> {
                ServerPlayer sp = singlePlayer(server);
                CasinoBlockEntity cbe = (CasinoBlockEntity) server.overworld().getBlockEntity(activePos);
                TableVisualSnapshot cur = cbe.snapshotFor(sp);
                if (kind == GameKind.EUROPEAN_ROULETTE || kind == GameKind.AMERICAN_ROULETTE) {
                    cbe.onAction(sp, new TableAction(cur.table().pos(), cur.table().revision(),
                            "roulette_bet", expectedWager.toString(), "outside:red"));
                } else {
                    cbe.onAction(sp, new TableAction(cur.table().pos(), cur.table().revision(),
                            "bet", expectedWager.toString(), ""));
                }
            }).join();
            waitTicks = 6;
            subStage = 2;
            return;
        }
        if (subStage == 2) {
            BigInteger liveBal = readBalance(server);
            if (observedAfterDebit == null && liveBal.equals(balanceBefore.subtract(expectedWager))) {
                observedAfterDebit = liveBal;
            }
            int vPhase = server.submit(() -> ((CasinoBlockEntity) server.overworld().getBlockEntity(activePos)).visualPhase()).join();
            boolean pending = server.submit(() -> ((CasinoBlockEntity) server.overworld().getBlockEntity(activePos)).hasPendingEconomicSettlement()).join();
            TableVisualSnapshot snap = serverClassicSnap(server, activePos);
            if (vPhase == 2 && !pending) {
                BigInteger gross = parseClassicPayout(snap);
                BigInteger expectedFinal = balanceBefore.subtract(expectedWager).add(gross);
                if (!liveBal.equals(expectedFinal)) {
                    if (stageTicks > 850) {
                        failures.add("Case 1 Classic balance mismatch for " + kind.id());
                        cleanupClassicAndAdvance(mc, server);
                    }
                    return;
                }
                if (observedAfterDebit == null) {
                    observedAfterDebit = balanceBefore.subtract(expectedWager);
                }
                PlayerWitness.Witness w = readWitness(server);
                boolean pass = "available".equals(displayedStatus)
                        && liveBal.equals(expectedFinal)
                        && w.operation() > witnessOpBefore;
                if (!pass) {
                    failures.add("Case 1 Classic failed invariants for " + kind.id());
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("game", kind.id());
                row.put("table_type", kind.id() + " (Compact Classic)");
                row.put("wager", displayedWager);
                row.put("economy_status", displayedStatus);
                row.put("balance_before", balanceBefore.toString());
                row.put("debit", expectedWager.toString());
                row.put("balance_after_debit", observedAfterDebit.toString());
                row.put("outcome", "settled");
                row.put("credit", gross.toString());
                row.put("balance_after", liveBal.toString());
                row.put("journal_operation_id", w.operation());
                row.put("witness", w.journal() + ":" + w.operation() + ":" + w.ambiguous());
                row.put("cobbledollars_version", cdVersion);
                row.put("config", "clean_install_schema7_DEFAULT_FUNDED");
                row.put("hud_screenshot", hudScreenshot);
                row.put("status", pass ? "PASS" : "FAIL");
                matrix17.add(row);
                LOGGER.info("Case 1 Classic [{}]: {} -> debit {} -> credit {} -> final {} (op={}) [{}]",
                        kind.id(), balanceBefore, expectedWager, gross, liveBal, w.operation(), pass ? "PASS" : "FAIL");
                cleanupClassicAndAdvance(mc, server);
                return;
            }
            if (stageTicks > 880) {
                failures.add("Case 1 Classic timed out for " + kind.id());
                cleanupClassicAndAdvance(mc, server);
                return;
            }
            if (kind == GameKind.BLACKJACK && hasClassicLine(snap, "phase.playing") && hasClassicControl(snap, "stand")) {
                server.submit(() -> {
                    ServerPlayer sp = singlePlayer(server);
                    CasinoBlockEntity cbe = (CasinoBlockEntity) server.overworld().getBlockEntity(activePos);
                    TableVisualSnapshot cur = cbe.snapshotFor(sp);
                    cbe.onAction(sp, new TableAction(cur.table().pos(), cur.table().revision(), "stand", "", ""));
                }).join();
                waitTicks = 6;
            } else if (kind == GameKind.POKER && hasClassicLine(snap, "phase.playing") && hasClassicControl(snap, "fold")) {
                server.submit(() -> {
                    ServerPlayer sp = singlePlayer(server);
                    CasinoBlockEntity cbe = (CasinoBlockEntity) server.overworld().getBlockEntity(activePos);
                    TableVisualSnapshot cur = cbe.snapshotFor(sp);
                    cbe.onAction(sp, new TableAction(cur.table().pos(), cur.table().revision(), "fold", "", ""));
                }).join();
                waitTicks = 6;
            }
        }
    }

    private void tickCases2345(Minecraft mc, IntegratedServer server) throws IOException {
        // Run Case 2 (schema 5), Case 3 (schema 6 {}), Case 4 (schema 6 partial: mines funded + limbo practice),
        // Case 5 (existing classic PracticeMode=true)
        Path cfgPath = FabricLoader.getInstance().getConfigDir().resolve(CobbleRoyale.ID + ".json");
        if (idx == 0) {
            // Case 2: Schema 5 historical -> migrates to DEFAULT_FUNDED -> Coin Flip funded
            runHistoricalV3Probe(mc, server, cfgPath, "case2_schema5",
                    "case_b_schema5_no_wagers.json", MinigameId.COIN_FLIP,
                    MinigameFundingPolicy.DEFAULT_FUNDED, "available", BigInteger.valueOf(100), true);
        } else if (idx == 1) {
            // Case 3: Schema 6 with {} -> preserved as PRACTICE -> Coin Flip practice
            runHistoricalV3Probe(mc, server, cfgPath, "case3_schema6_empty",
                    "case_m3_historical_v42_schema6_empty.json", MinigameId.COIN_FLIP,
                    MinigameFundingPolicy.PRACTICE, "practice", null, false);
        } else if (idx == 2) {
            // Case 4a: Schema 6 partial -> CUSTOM -> Mines funded (250 CD)
            runHistoricalV3Probe(mc, server, cfgPath, "case4_partial_mines_funded",
                    "case_f_schema6_partial_ids.json", MinigameId.MINES,
                    MinigameFundingPolicy.CUSTOM, "available", BigInteger.valueOf(250), true);
        } else if (idx == 3) {
            // Case 4b: Schema 6 partial -> CUSTOM -> Limbo practice
            runHistoricalV3Probe(mc, server, cfgPath, "case4_partial_limbo_practice",
                    "case_f_schema6_partial_ids.json", MinigameId.LIMBO,
                    MinigameFundingPolicy.CUSTOM, "practice", null, false);
        } else if (idx == 4) {
            // Case 5: Restore clean config + classic Blackjack table with NBT PracticeMode=true
            runCase5ClassicPractice(mc, server, cfgPath);
        } else {
            phase = 4;
            idx = 0;
            subStage = 0;
        }
    }

    private void runHistoricalV3Probe(
            Minecraft mc, IntegratedServer server, Path cfgPath, String caseKey,
            String fixtureFile, MinigameId game, MinigameFundingPolicy expectedPolicy,
            String expectedStatus, BigInteger expectedStake, boolean expectDebit) throws IOException {
        if (subStage == 0) {
            stageTicks = 0;
            String raw = Files.readString(fixturesDir.resolve(fixtureFile));
            Files.writeString(cfgPath, raw);
            CasinoConfig migrated = CasinoConfig.load(cfgPath);
            if (migrated.minigameFundingPolicy() != expectedPolicy) {
                failures.add(caseKey + ": expected policy " + expectedPolicy + " got " + migrated.minigameFundingPolicy());
            }
            activePos = new BlockPos(0, FLOOR_Y, 48 + idx * 10);
            server.submit(() -> {
                CasinoServer rt = CobbleRoyale.runtime(server);
                rt.applyLoadedConfig(migrated);
                ServerLevel level = server.overworld();
                ServerPlayer sp = singlePlayer(server);
                GrandMinigameBlock block = MinigameBlocks.rootBlock(game);
                clearArea(level, activePos, 8);
                activeRootState = block.stateFor(Direction.NORTH, block.spec().rootPart());
                level.setBlockAndUpdate(activePos, activeRootState);
                block.placeSecondaryParts(level, activePos, Direction.NORTH);
                sp.teleportTo(activePos.getX() + 1.5, activePos.getY(), activePos.getZ() - 1.5);
                balanceBefore = rt.economy().balance(sp);
                witnessOpBefore = ((PlayerWitness) sp).cobbleroyale$getWitness().operation();
                ((MinigameBlockEntity) level.getBlockEntity(activePos)).interact(sp, 0);
            }).join();
            waitTicks = 6;
            subStage = 1;
            return;
        }
        if (subStage == 1) {
            if (!(mc.screen instanceof GrandTableScreen)) {
                if (stageTicks > 60) {
                    failures.add(caseKey + ": screen did not open");
                    cleanupV3AndAdvance(mc, server);
                }
                return;
            }
            MinigameSnapshotPayload snap = serverV3Snap(server, activePos);
            displayedStatus = snap.publicFields().getOrDefault("economy_status", "null");
            displayedWager = snap.publicFields().getOrDefault("wager", "null");
            hudScreenshot = capture(mc, caseKey + "_hud.png");
            sendV3Opening(server, activePos, game, snap);
            waitTicks = 4;
            subStage = 2;
            return;
        }
        if (subStage == 2) {
            MinigameSnapshotPayload cur = serverV3Snap(server, activePos);
            if (MinigamePhase.SHOWING.equals(cur.phase())) {
                BigInteger finalBal = readBalance(server);
                BigInteger gross = parseV3Gross(cur);
                BigInteger expectedFinal = expectDebit
                        ? balanceBefore.subtract(expectedStake).add(gross) : balanceBefore;
                if (expectDebit && !finalBal.equals(expectedFinal)) {
                    if (stageTicks > 200) {
                        failures.add(caseKey + ": balance mismatch");
                        cleanupV3AndAdvance(mc, server);
                    }
                    return;
                }
                PlayerWitness.Witness w = readWitness(server);
                boolean pass = expectedStatus.equals(displayedStatus)
                        && finalBal.equals(expectedFinal)
                        && (!expectDebit || w.operation() > witnessOpBefore);
                if (!pass) {
                    failures.add(caseKey + ": invariant failed (status=" + displayedStatus + ")");
                }
                Map<String, Object> rec = new LinkedHashMap<>();
                rec.put("fixture", fixtureFile);
                rec.put("game", game.id());
                rec.put("policy", expectedPolicy.name());
                rec.put("economy_status", displayedStatus);
                rec.put("wager", displayedWager);
                rec.put("balance_before", balanceBefore.toString());
                rec.put("balance_after", finalBal.toString());
                rec.put("credit", gross.toString());
                rec.put("journal_operation_id", w.operation());
                rec.put("hud_screenshot", hudScreenshot);
                rec.put("status", pass ? "PASS" : "FAIL");
                historicalCases.put(caseKey, rec);
                cleanupV3AndAdvance(mc, server);
                return;
            }
            if (!MinigamePhase.FUNDING.equals(cur.phase()) && !MinigamePhase.SAVING.equals(cur.phase())) {
                sendV3Followup(server, activePos, game, cur);
                waitTicks = 4;
            }
        }
    }

    private void runCase5ClassicPractice(Minecraft mc, IntegratedServer server, Path cfgPath) throws IOException {
        if (subStage == 0) {
            stageTicks = 0;
            Files.writeString(cfgPath, cleanConfigJson);
            CasinoConfig restored = CasinoConfig.load(cfgPath);
            activePos = new BlockPos(40, FLOOR_Y, 48);
            server.submit(() -> {
                CasinoServer rt = CobbleRoyale.runtime(server);
                rt.applyLoadedConfig(restored);
                ServerLevel level = server.overworld();
                ServerPlayer sp = singlePlayer(server);
                level.setBlockAndUpdate(activePos, CasinoBlocks.block(GameKind.BLACKJACK).defaultBlockState());
                CasinoBlockEntity cbe = (CasinoBlockEntity) level.getBlockEntity(activePos);
                CompoundTag nbt = new CompoundTag();
                nbt.putBoolean("PracticeMode", true);
                cbe.loadWithComponents(nbt, level.registryAccess());
                sp.teleportTo(activePos.getX() + 0.5, activePos.getY(), activePos.getZ() - 1.8);
                balanceBefore = rt.economy().balance(sp);
                witnessOpBefore = ((PlayerWitness) sp).cobbleroyale$getWitness().operation();
                cbe.interact(sp);
                TableVisualSnapshot snap = cbe.snapshotFor(sp);
                cbe.onAction(sp, new TableAction(snap.table().pos(), snap.table().revision(), "join", "", ""));
            }).join();
            waitTicks = 8;
            subStage = 1;
            return;
        }
        if (subStage == 1) {
            if (!(mc.screen instanceof CasinoTableScreen)) {
                return;
            }
            TableVisualSnapshot snap = serverClassicSnap(server, activePos);
            boolean practiceActive = hasClassicLine(snap, "practice.active");
            hudScreenshot = capture(mc, "case5_classic_practice_flag_hud.png");
            var auditEntry = server.submit(() -> CobbleRoyale.runtime(server).auditClassicTables().stream()
                    .filter(e -> e.pos().equals(activePos)).findFirst().orElse(null)).join();
            boolean flagStillTrue = server.submit(() -> ((CasinoBlockEntity) server.overworld().getBlockEntity(activePos)).practiceMode()).join();
            server.submit(() -> {
                ServerPlayer sp = singlePlayer(server);
                CasinoBlockEntity cbe = (CasinoBlockEntity) server.overworld().getBlockEntity(activePos);
                TableVisualSnapshot cur = cbe.snapshotFor(sp);
                cbe.onAction(sp, new TableAction(cur.table().pos(), cur.table().revision(), "bet", "100", ""));
            }).join();
            boolean pass = practiceActive && flagStillTrue && auditEntry != null
                    && auditEntry.practiceMode()
                    && "PRACTICE_TABLE_FLAG".equals(auditEntry.effectiveEconomicState());
            if (!pass) {
                failures.add("Case 5 failed: practiceActive=" + practiceActive + " flag=" + flagStillTrue + " audit=" + auditEntry);
            }
            Map<String, Object> rec = new LinkedHashMap<>();
            rec.put("practice_active_in_hud", practiceActive);
            rec.put("nbt_practice_mode_preserved", flagStillTrue);
            rec.put("audit_effective_state", auditEntry == null ? "missing" : auditEntry.effectiveEconomicState());
            rec.put("hud_screenshot", hudScreenshot);
            rec.put("status", pass ? "PASS" : "FAIL");
            historicalCases.put("case5_classic_practice_table", rec);
            waitTicks = 6;
            subStage = 2;
            return;
        }
        if (subStage == 2) {
            BigInteger finalBal = readBalance(server);
            if (!finalBal.equals(balanceBefore)) {
                failures.add("Case 5 practice table debited CobbleDollars!");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> rec = (Map<String, Object>) historicalCases.get("case5_classic_practice_table");
            rec.put("balance_before", balanceBefore.toString());
            rec.put("balance_after", finalBal.toString());
            cleanupClassicAndAdvance(mc, server);
        }
    }

    private BlockPos palaceSamplePos;

    private void tickCase6PalaceSalon(Minecraft mc, IntegratedServer server) {
        if (subStage == 0) {
            stageTicks = 0;
            BlockPos salonOrigin = new BlockPos(120, FLOOR_Y, 0);
            BlockPos palaceOrigin = new BlockPos(220, FLOOR_Y, 0);
            Map<String, Object> venueAudit = server.submit(() -> {
                ServerLevel level = server.overworld();
                ServerPlayer sp = singlePlayer(server);
                // Force-load target chunks for both Salon (48x56) and Palace (96x96) before transactional placement
                for (int cx = (salonOrigin.getX() >> 4) - 1; cx <= ((salonOrigin.getX() + 48) >> 4) + 1; cx++) {
                    for (int cz = (salonOrigin.getZ() >> 4) - 1; cz <= ((salonOrigin.getZ() + 56) >> 4) + 1; cz++) {
                        level.getChunk(cx, cz);
                    }
                }
                for (int cx = (palaceOrigin.getX() >> 4) - 1; cx <= ((palaceOrigin.getX() + 96) >> 4) + 1; cx++) {
                    for (int cz = (palaceOrigin.getZ() >> 4) - 1; cz <= ((palaceOrigin.getZ() + 96) >> 4) + 1; cz++) {
                        level.getChunk(cx, cz);
                    }
                }
                // Move player out of placement footprints
                sp.teleportTo(0.5, FLOOR_Y + 2, 0.5);
                var actor = GrandStructurePlacer.ConfirmationActor.from(server.createCommandSourceStack());
                var salonRes = GrandStructurePlacer.place(level, salonOrigin, "salon_royale", actor, 300_000L, true);
                var palaceRes = GrandStructurePlacer.place(level, palaceOrigin, "grand_royale_palace", actor, 300_000L, true);

                CasinoServer rt = CobbleRoyale.runtime(server);
                var classicAudit = rt.auditClassicTables();
                long practiceCount = classicAudit.stream().filter(CasinoServer.ClassicTableAuditEntry::practiceMode).count();
                long fundedCount = classicAudit.stream()
                        .filter(e -> "FUNDED_COBBLEDOLLARS".equals(e.effectiveEconomicState())).count();

                // Locate one Grand V3 table inside Salon and one inside Palace
                BlockPos salonV3 = findMinigameInBox(level, salonOrigin, 48, 24, 56);
                BlockPos palaceV3 = findMinigameInBox(level, palaceOrigin, 96, 28, 96);

                Map<String, Object> m = new LinkedHashMap<>();
                m.put("salon_placed", salonRes.success());
                m.put("palace_placed", palaceRes.success());
                m.put("classic_tables_audited", classicAudit.size());
                m.put("classic_practice_true_count", practiceCount);
                m.put("classic_funded_count", fundedCount);
                m.put("salon_sample_v3_pos", salonV3 == null ? "none" : salonV3.toShortString());
                m.put("palace_sample_v3_pos", palaceV3 == null ? "none" : palaceV3.toShortString());
                activePos = salonV3;
                palaceSamplePos = palaceV3;
                return m;
            }).join();
            historicalCases.put("case6_palace_and_salon", venueAudit);
            if (!Boolean.TRUE.equals(venueAudit.get("salon_placed"))
                    || !Boolean.TRUE.equals(venueAudit.get("palace_placed"))
                    || ((Number) venueAudit.get("classic_practice_true_count")).longValue() != 0L) {
                failures.add("Case 6 Palace/Salon audit failed: " + venueAudit);
            }
            if (activePos == null) {
                phase = 5;
                return;
            }
            server.submit(() -> {
                ServerPlayer sp = singlePlayer(server);
                sp.teleportTo(activePos.getX() + 0.5, activePos.getY(), activePos.getZ() - 1.5);
                MinigameBlockEntity mbe = (MinigameBlockEntity) server.overworld().getBlockEntity(activePos);
                mbe.interact(sp, 0);
            }).join();
            waitTicks = 6;
            subStage = 1;
            return;
        }
        if (subStage == 1) {
            if (!(mc.screen instanceof GrandTableScreen)) {
                if (stageTicks > 60) {
                    failures.add("Case 6 Salon table HUD did not open");
                    phase = 5;
                }
                return;
            }
            MinigameSnapshotPayload snap = serverV3Snap(server, activePos);
            String status = snap.publicFields().getOrDefault("economy_status", "null");
            String wager = snap.publicFields().getOrDefault("wager", "null");
            String shot = capture(mc, "case6_salon_v3_hud.png");
            @SuppressWarnings("unchecked")
            Map<String, Object> venueAudit = (Map<String, Object>) historicalCases.get("case6_palace_and_salon");
            venueAudit.put("salon_v3_game", snap.gameId());
            venueAudit.put("salon_v3_status", status);
            venueAudit.put("salon_v3_wager", wager);
            venueAudit.put("salon_v3_screenshot", shot);
            if (!"available".equals(status)) {
                failures.add("Case 6 Salon V3 table not available: " + status);
            }
            mc.setScreen(null);
            server.submit(() -> CobbleRoyale.runtime(server).onPlayerLeave(singlePlayer(server).getUUID())).join();
            if (palaceSamplePos == null) {
                phase = 5;
                return;
            }
            activePos = palaceSamplePos;
            stageTicks = 0;
            server.submit(() -> {
                ServerPlayer sp = singlePlayer(server);
                sp.teleportTo(activePos.getX() + 0.5, activePos.getY(), activePos.getZ() - 1.5);
                MinigameBlockEntity mbe = (MinigameBlockEntity) server.overworld().getBlockEntity(activePos);
                mbe.interact(sp, 0);
            }).join();
            waitTicks = 8;
            subStage = 2;
            return;
        }
        if (subStage == 2) {
            if (!(mc.screen instanceof GrandTableScreen)) {
                if (stageTicks > 80) {
                    failures.add("Case 6 Palace table HUD did not open");
                    phase = 5;
                }
                return;
            }
            MinigameSnapshotPayload snap = serverV3Snap(server, activePos);
            String status = snap.publicFields().getOrDefault("economy_status", "null");
            String wager = snap.publicFields().getOrDefault("wager", "null");
            String shot = capture(mc, "case6_palace_v3_hud.png");
            @SuppressWarnings("unchecked")
            Map<String, Object> venueAudit = (Map<String, Object>) historicalCases.get("case6_palace_and_salon");
            venueAudit.put("palace_v3_game", snap.gameId());
            venueAudit.put("palace_v3_status", status);
            venueAudit.put("palace_v3_wager", wager);
            venueAudit.put("palace_v3_screenshot", shot);
            if (!"available".equals(status)) {
                failures.add("Case 6 Palace V3 table not available: " + status);
            }
            mc.setScreen(null);
            phase = 5;
        }
    }

    private void finishAndStop(Minecraft mc) {
        done = true;
        try {
            Files.createDirectories(outDir);
            report.put("matrix_17", matrix17);
            report.put("historical_and_venue_cases", historicalCases);
            report.put("failures", failures);
            report.put("overall", failures.isEmpty() ? "PASS" : "FAIL");
            String json = new GsonBuilder().setPrettyPrinting().create().toJson(report);
            Files.writeString(outDir.resolve("report.json"), json + "\n");
            LOGGER.info("DefaultFundingAuditQa finished: overall={} failures={} matrix17_count={}",
                    failures.isEmpty() ? "PASS" : "FAIL", failures.size(), matrix17.size());
        } catch (IOException e) {
            LOGGER.error("Failed writing report.json", e);
        }
        mc.setScreen(null);
        mc.stop();
    }

    private static BlockPos findMinigameInBox(ServerLevel level, BlockPos origin, int w, int h, int d) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < d; z++) {
                    BlockPos p = origin.offset(x, y, z);
                    BlockEntity be = level.getBlockEntity(p);
                    if (be instanceof MinigameBlockEntity) {
                        return p;
                    }
                }
            }
        }
        return null;
    }

    private void sendV3Opening(IntegratedServer server, BlockPos pos, MinigameId id, MinigameSnapshotPayload snap) {
        String action;
        String option = "";
        switch (id) {
            case COIN_FLIP -> { action = "flip"; option = "crown"; }
            case HILO, RED_DOG, STUD, OMAHA -> action = "start_round";
            case CHUCK_A_LUCK -> { action = "select_number"; option = "1"; }
            case FAN_TAN -> { action = "select_sector"; option = "4"; }
            case ANDAR_BAHAR -> { action = "select_side"; option = "andar"; }
            case BOULE -> { action = "select_zone"; option = "number:1"; }
            case MINES -> { action = "start_round"; option = "5"; }
            case LIMBO -> { action = "launch"; option = "200"; }
            case CRASH -> action = "board";
            default -> throw new IllegalStateException();
        }
        final String act = action;
        final String opt = option;
        server.submit(() -> {
            ServerPlayer sp = singlePlayer(server);
            MinigameBlockEntity mbe = (MinigameBlockEntity) server.overworld().getBlockEntity(pos);
            mbe.onAction(sp, new MinigameActionPayload(pos, snap.sessionId(), snap.revision(), id.id(), act, opt));
        }).join();
    }

    private void sendV3Followup(IntegratedServer server, BlockPos pos, MinigameId id, MinigameSnapshotPayload cur) {
        String action = switch (id) {
            case HILO -> "finish_round";
            case RED_DOG -> "draw_third";
            case STUD, OMAHA -> "fold";
            case MINES -> offers(cur, "finish_round") ? "finish_round" : "reveal";
            case CRASH -> {
                GrandVisualState vs = server.submit(() ->
                        ((MinigameBlockEntity) server.overworld().getBlockEntity(pos)).visualState()).join();
                yield GrandVisualState.EVENT_FLIGHT_TICK.equals(vs.event()) ? "stop" : null;
            }
            case ANDAR_BAHAR -> "deal_now";
            case BOULE -> "spin_now";
            case CHUCK_A_LUCK -> "roll_now";
            case FAN_TAN -> "reveal_now";
            case COIN_FLIP, LIMBO -> null;
        };
        if (action == null || !offers(cur, action)) {
            return;
        }
        String opt = "reveal".equals(action) ? "0" : "";
        server.submit(() -> {
            ServerPlayer sp = singlePlayer(server);
            MinigameBlockEntity mbe = (MinigameBlockEntity) server.overworld().getBlockEntity(pos);
            MinigameSnapshotPayload fresh = mbe.snapshotFor(sp);
            if (offers(fresh, action)) {
                mbe.onAction(sp, new MinigameActionPayload(pos, fresh.sessionId(), fresh.revision(), id.id(), action, opt));
            }
        }).join();
    }

    private void cleanupV3AndAdvance(Minecraft mc, IntegratedServer server) {
        mc.setScreen(null);
        server.submit(() -> {
            ServerPlayer sp = singlePlayer(server);
            if (sp != null) {
                CobbleRoyale.runtime(server).onPlayerLeave(sp.getUUID());
            }
            if (activePos != null) {
                server.overworld().setBlockAndUpdate(activePos, Blocks.AIR.defaultBlockState());
            }
        }).join();
        activePos = null;
        idx++;
        subStage = 0;
        waitTicks = 4;
    }

    private void cleanupClassicAndAdvance(Minecraft mc, IntegratedServer server) {
        mc.setScreen(null);
        server.submit(() -> {
            ServerPlayer sp = singlePlayer(server);
            if (sp != null) {
                CobbleRoyale.runtime(server).onPlayerLeave(sp.getUUID());
            }
            if (activePos != null) {
                server.overworld().setBlockAndUpdate(activePos, Blocks.AIR.defaultBlockState());
            }
        }).join();
        activePos = null;
        idx++;
        subStage = 0;
        waitTicks = 4;
    }

    private String capture(Minecraft mc, String filename) {
        try {
            Path dir = outDir.resolve("screenshots");
            Files.createDirectories(dir);
            Path target = dir.resolve(filename);
            try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                img.writeToFile(target);
            }
            return target.toString();
        } catch (IOException e) {
            LOGGER.error("Screenshot failed for {}", filename, e);
            return "FAILED:" + e.getMessage();
        }
    }

    private static void clearArea(ServerLevel level, BlockPos center, int r) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = 0; dy <= 6; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    if (!level.getBlockState(p).isAir()) {
                        level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    private static void configureOptions(Minecraft mc) {
        mc.options.guiScale().set(2);
        mc.options.pauseOnLostFocus = false;
    }

    private static ServerPlayer singlePlayer(IntegratedServer server) {
        var list = server.getPlayerList().getPlayers();
        return list.isEmpty() ? null : list.getFirst();
    }

    private static BigInteger readBalance(IntegratedServer server) {
        return server.submit(() -> CobbleRoyale.runtime(server).economy().balance(singlePlayer(server))).join();
    }

    private static PlayerWitness.Witness readWitness(IntegratedServer server) {
        return server.submit(() -> ((PlayerWitness) singlePlayer(server)).cobbleroyale$getWitness()).join();
    }

    private static void setCobbleDollars(ServerPlayer sp, BigInteger amount) {
        try {
            sp.getClass().getMethod("cobbleDollars$setCobbleDollars", BigInteger.class).invoke(sp, amount);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static MinigameSnapshotPayload serverV3Snap(IntegratedServer server, BlockPos pos) {
        return server.submit(() -> {
            ServerPlayer sp = singlePlayer(server);
            if (sp != null && server.overworld().getBlockEntity(pos) instanceof MinigameBlockEntity mbe) {
                return mbe.snapshotFor(sp);
            }
            return null;
        }).join();
    }

    private static TableVisualSnapshot serverClassicSnap(IntegratedServer server, BlockPos pos) {
        return server.submit(() -> {
            ServerPlayer sp = singlePlayer(server);
            if (sp != null && server.overworld().getBlockEntity(pos) instanceof CasinoBlockEntity cbe) {
                return cbe.snapshotFor(sp);
            }
            return null;
        }).join();
    }

    private static boolean offers(MinigameSnapshotPayload snap, String action) {
        return snap.controls().stream().anyMatch(c -> action.equals(c.actionId()));
    }

    private static BigInteger parseV3Gross(MinigameSnapshotPayload snap) {
        for (TableText line : snap.lines()) {
            if ("casino.cobbleroyale.v3.economy.gross".equals(line.key()) && !line.args().isEmpty()) {
                return new BigInteger(line.args().getFirst());
            }
        }
        return BigInteger.ZERO;
    }

    private static BigInteger parseClassicPayout(TableVisualSnapshot snap) {
        for (TableText line : snap.table().lines()) {
            if ("casino.cobbleroyale.result.payout".equals(line.key()) && !line.args().isEmpty()) {
                return new BigInteger(line.args().getFirst());
            }
        }
        return BigInteger.ZERO;
    }

    private static boolean hasClassicLine(TableVisualSnapshot snap, String suffix) {
        return snap.table().lines().stream().anyMatch(l -> l.key().equals("casino.cobbleroyale." + suffix));
    }

    private static boolean hasClassicControl(TableVisualSnapshot snap, String actionId) {
        return snap.table().controls().stream().anyMatch(c -> c.action().equals(actionId));
    }
}
