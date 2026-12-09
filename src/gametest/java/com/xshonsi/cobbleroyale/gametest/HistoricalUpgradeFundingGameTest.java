package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.config.MinigameFundingPolicy;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.mc.block.GrandMinigameBlock;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Phase G historical upgrade certification suite:
 * Loads authentic historical config fixtures (Cases B–M) directly inside a live Fabric server
 * with real CobbleDollars, verifying exact migration policy, real MinigameSession economy_status,
 * real reservation/debit/credit vs explicit practice vs fail-closed config_error/disabled,
 * and end-to-end admin confirmable migration from V4.2 {} -> DEFAULT_FUNDED.
 */
@SuppressWarnings("removal")
public final class HistoricalUpgradeFundingGameTest {

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v100_hist_upgrade_matrix", timeoutTicks = 900)
    public void historicalFixturesEnforceMigrationPolicyAndRealSessionBehavior(GameTestHelper test) {
        new HistoricalMatrixRunner(test).start();
    }

    private static String loadFixture(String filename) {
        String resource = "/config/phase_a/" + filename;
        try (InputStream in = HistoricalUpgradeFundingGameTest.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing historical fixture: " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static BigInteger parseV3Gross(MinigameSnapshotPayload snapshot) {
        for (TableText line : snapshot.lines()) {
            if ("casino.cobbleroyale.v3.economy.gross".equals(line.key()) && !line.args().isEmpty()) {
                return new BigInteger(line.args().getFirst());
            }
        }
        return BigInteger.ZERO;
    }

    private record Scenario(
            String name,
            String fixtureFile,
            MinigameId probeGame,
            String action,
            String option,
            MinigameFundingPolicy expectedPolicy,
            String expectedMode,
            String expectedStatus,
            BigInteger expectedWager, // null if practice/blocked
            boolean expectRealDebit,
            boolean expectBlocked
    ) {}

    private static final List<Scenario> SCENARIOS = List.of(
            // Case B: Schema 5 without minigameWagers -> migrates to DEFAULT_FUNDED, real CobbleDollars debit+credit
            new Scenario("B_schema5_no_wagers", "case_b_schema5_no_wagers.json",
                    MinigameId.COIN_FLIP, "flip", "crown",
                    MinigameFundingPolicy.DEFAULT_FUNDED, "cobbledollars", "available", BigInteger.valueOf(100), true, false),
            // Case C: Schema 6 without minigameWagers -> migrates to DEFAULT_FUNDED
            new Scenario("C_schema6_no_wagers", "case_c_schema6_no_wagers.json",
                    MinigameId.LIMBO, "launch", "200",
                    MinigameFundingPolicy.DEFAULT_FUNDED, "cobbledollars", "available", BigInteger.valueOf(100), true, false),
            // Case D: Schema 6 with {} -> PRESERVED as PRACTICE, zero debit/credit
            new Scenario("D_schema6_empty", "case_d_schema6_empty_wagers.json",
                    MinigameId.COIN_FLIP, "flip", "crown",
                    MinigameFundingPolicy.PRACTICE, "practice", "practice", null, false, false),
            // Case E: Schema 6 with single ID (coin_flip=100) -> CUSTOM; coin_flip funded, crash practice
            new Scenario("E_single_id_funded", "case_e_schema6_single_id.json",
                    MinigameId.COIN_FLIP, "flip", "crown",
                    MinigameFundingPolicy.CUSTOM, "cobbledollars", "available", BigInteger.valueOf(100), true, false),
            new Scenario("E_single_id_unlisted", "case_e_schema6_single_id.json",
                    MinigameId.LIMBO, "launch", "200",
                    MinigameFundingPolicy.CUSTOM, "practice", "practice", null, false, false),
            // Case F: Schema 6 partial IDs -> CUSTOM; mines funded (250), limbo practice
            new Scenario("F_partial_unlisted", "case_f_schema6_partial_ids.json",
                    MinigameId.LIMBO, "launch", "200",
                    MinigameFundingPolicy.CUSTOM, "practice", "practice", null, false, false),
            // Case G: Schema 6 with all 12 defaults -> migrates to DEFAULT_FUNDED
            new Scenario("G_schema6_all12", "case_g_schema6_all_12.json",
                    MinigameId.COIN_FLIP, "flip", "crown",
                    MinigameFundingPolicy.DEFAULT_FUNDED, "cobbledollars", "available", BigInteger.valueOf(100), true, false),
            // Case H: demoOnlyMode=true -> explicit practice, zero debit/credit
            new Scenario("H_demo_only", "case_h_demo_only.json",
                    MinigameId.COIN_FLIP, "flip", "crown",
                    MinigameFundingPolicy.DEFAULT_FUNDED, "practice", "practice", null, false, false),
            // Case I: economyEnabled=false -> fail-closed "disabled" (NEVER practice!), blocked start, zero debit
            new Scenario("I_economy_disabled", "case_i_economy_disabled.json",
                    MinigameId.COIN_FLIP, "flip", "crown",
                    MinigameFundingPolicy.DEFAULT_FUNDED, "cobbledollars", "disabled", BigInteger.valueOf(100), false, true),
            // Case J: Custom bounds 250..5000 -> adapted default 250 CD real debit+credit
            new Scenario("J_custom_bounds", "case_j_custom_bounds.json",
                    MinigameId.COIN_FLIP, "flip", "crown",
                    MinigameFundingPolicy.DEFAULT_FUNDED, "cobbledollars", "available", BigInteger.valueOf(250), true, false),
            // Case K: maximumRoundTotal=500 < 1000 -> Omaha MUST report "config_error" (NEVER silent practice!), blocked!
            new Scenario("K_omaha_cap_below_1000", "case_k_omaha_low_round_cap.json",
                    MinigameId.OMAHA, "start_round", "",
                    MinigameFundingPolicy.DEFAULT_FUNDED, "cobbledollars", "config_error", null, false, true),
            // Case M1: Historical main (schema 4) -> migrates to DEFAULT_FUNDED
            new Scenario("M1_main_schema4", "case_m1_historical_main_schema4.json",
                    MinigameId.COIN_FLIP, "flip", "crown",
                    MinigameFundingPolicy.DEFAULT_FUNDED, "cobbledollars", "available", BigInteger.valueOf(100), true, false),
            // Case M2: Historical v3.0 (schema 5) -> migrates to DEFAULT_FUNDED
            new Scenario("M2_v30_schema5", "case_m2_historical_v30_schema5.json",
                    MinigameId.LIMBO, "launch", "200",
                    MinigameFundingPolicy.DEFAULT_FUNDED, "cobbledollars", "available", BigInteger.valueOf(100), true, false),
            // Case M3: Historical v4.2 (schema 6 with {}) -> PRESERVED as PRACTICE
            new Scenario("M3_v42_schema6_empty", "case_m3_historical_v42_schema6_empty.json",
                    MinigameId.COIN_FLIP, "flip", "crown",
                    MinigameFundingPolicy.PRACTICE, "practice", "practice", null, false, false)
    );

    private static final class HistoricalMatrixRunner {
        private final GameTestHelper test;
        private final BlockPos root;

        private Path configPath;
        private String originalConfig;
        private Path createdBackupToClean;

        private int index;
        private int subStage; // 0=setup, 1=wait_round, 2=verify_admin_migration
        private BlockState placedRoot;
        private MinigameBlockEntity table;
        private ServerPlayer player;
        private BigInteger startingBalance;
        private BigInteger expectedGross;

        private HistoricalMatrixRunner(GameTestHelper test) {
            this.test = test;
            this.root = test.absolutePos(new BlockPos(3, 2, 4));
        }

        private void start() {
            try {
                configPath = FabricLoader.getInstance().getConfigDir().resolve(CobbleRoyale.ID + ".json");
                originalConfig = Files.exists(configPath) ? Files.readString(configPath) : null;
                test.onEachTick(this::tick);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private void tick() {
            MinecraftServer server = test.getLevel().getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            if (runtime == null || runtime.economy() == null) {
                return;
            }
            if (test.getTick() >= 860) {
                cleanupAll();
                test.fail("HistoricalUpgradeFundingGameTest timed out at scenario " + index + " stage " + subStage);
                return;
            }
            try {
                if (index < SCENARIOS.size()) {
                    tickScenario(server, runtime, SCENARIOS.get(index));
                } else {
                    tickAdminMigrationEndToEnd(server, runtime);
                }
            } catch (RuntimeException ex) {
                cleanupAll();
                throw ex;
            }
        }

        private void tickScenario(MinecraftServer server, CasinoServer runtime, Scenario sc) {
            ServerLevel level = test.getLevel();
            if (subStage == 0) {
                try {
                    Files.writeString(configPath, loadFixture(sc.fixtureFile()));
                    CasinoConfig loaded = CasinoConfig.load(configPath);
                    test.assertValueEqual(loaded.schemaVersion(), CasinoConfig.SCHEMA, sc.name() + " schema 7");
                    test.assertValueEqual(loaded.minigameFundingPolicy(), sc.expectedPolicy(), sc.name() + " policy");
                    runtime.applyLoadedConfig(loaded);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }

                // Wait for economy to reopen if coming back from economyEnabled=false
                if (sc.expectRealDebit() && !runtime.canWager()) {
                    return;
                }

                placeTableAndSeat(sc.probeGame());
                MinigameSnapshotPayload lobby = table.snapshotFor(player);
                test.assertTrue(lobby != null && lobby.seated(), sc.name() + " seated");
                test.assertValueEqual(lobby.publicFields().get("economy_mode"), sc.expectedMode(), sc.name() + " economy_mode");
                test.assertValueEqual(lobby.publicFields().get("economy_status"), sc.expectedStatus(), sc.name() + " economy_status");
                String actualWager = lobby.publicFields().get("wager");
                String expectedWagerStr = sc.expectedWager() == null ? null : sc.expectedWager().toString();
                test.assertTrue(java.util.Objects.equals(actualWager, expectedWagerStr),
                        sc.name() + " wager expected=" + expectedWagerStr + " actual=" + actualWager);

                if (sc.expectBlocked()) {
                    // Attempting action while blocked (disabled / config_error) must NOT start round or change balance
                    table.onAction(player, new MinigameActionPayload(root, lobby.sessionId(), lobby.revision(),
                            sc.probeGame().id(), sc.action(), sc.option()));
                    MinigameSnapshotPayload after = table.snapshotFor(player);
                    test.assertValueEqual(after.phase(), MinigamePhase.LOBBY, sc.name() + " remains in LOBBY");
                    test.assertTrue(after.roundId().isEmpty(), sc.name() + " creates no roundId");
                    if (runtime.economy() != null && runtime.economy().isAvailable()) {
                        test.assertValueEqual(runtime.economy().balance(player), startingBalance, sc.name() + " zero debit");
                    }
                    cleanupCurrent(runtime);
                    index++;
                    subStage = 0;
                    return;
                }

                table.onAction(player, new MinigameActionPayload(root, lobby.sessionId(), lobby.revision(),
                        sc.probeGame().id(), sc.action(), sc.option()));
                expectedGross = null;
                subStage = 1;
                return;
            }
            if (subStage == 1) {
                MinigameSnapshotPayload current = table.snapshotFor(player);
                if (!MinigamePhase.SHOWING.equals(current.phase())) {
                    return;
                }
                if (sc.expectRealDebit()) {
                    expectedGross = parseV3Gross(current);
                    BigInteger expectedFinal = startingBalance.subtract(sc.expectedWager()).add(expectedGross);
                    if (!runtime.economy().balance(player).equals(expectedFinal)) {
                        return;
                    }
                    GrandFundedValidationGameTest.verifyDatWitnessAndBalance(test, server, player.getUUID(), expectedFinal);
                } else {
                    // Practice round: balance must stay completely untouched!
                    if (runtime.economy() != null && runtime.economy().isAvailable()) {
                        test.assertValueEqual(runtime.economy().balance(player), startingBalance,
                                sc.name() + " practice round must not alter CobbleDollars balance");
                    }
                }
                cleanupCurrent(runtime);
                index++;
                subStage = 0;
            }
        }

        private void tickAdminMigrationEndToEnd(MinecraftServer server, CasinoServer runtime) {
            // Verify Case L (_grand suffix keys -> CasinoConfig.load throws -> disabledDefaults() is fail-closed "disabled", NEVER practice!)
            // and upgrade Case M3 (V4.2 {}) via explicit admin inspect -> confirm <token>
            if (subStage == 0) {
                try {
                    Files.writeString(configPath, loadFixture("case_l_grand_suffix_keys.json"));
                    boolean threw = false;
                    try {
                        CasinoConfig.load(configPath);
                    } catch (RuntimeException expected) {
                        threw = true;
                    }
                    test.assertTrue(threw, "Case L (_grand suffix keys) must throw on load");
                    runtime.applyLoadedConfig(CasinoConfig.disabledDefaults());
                    placeTableAndSeat(MinigameId.COIN_FLIP);
                    MinigameSnapshotPayload caseLSnap = table.snapshotFor(player);
                    test.assertValueEqual(caseLSnap.publicFields().get("economy_mode"), "cobbledollars",
                            "Case L fallback must stay cobbledollars mode, never practice");
                    test.assertValueEqual(caseLSnap.publicFields().get("economy_status"), "disabled",
                            "Case L fallback must report disabled, never silent practice");
                    cleanupCurrent(runtime);

                    Files.writeString(configPath, loadFixture("case_m3_historical_v42_schema6_empty.json"));
                    CasinoConfig legacy = CasinoConfig.load(configPath);
                    test.assertValueEqual(legacy.minigameFundingPolicy(), MinigameFundingPolicy.PRACTICE,
                            "Pre-migration V4.2 config stays PRACTICE");
                    runtime.applyLoadedConfig(legacy);

                    var source = server.createCommandSourceStack();
                    var actor = GrandStructurePlacer.ConfirmationActor.from(source);
                    var inspection = runtime.economyConfigMigrator().inspect(configPath, actor, System.currentTimeMillis());
                    test.assertTrue(inspection.migrationNeeded() && inspection.token() != null,
                            "Admin inspect issues confirmation token for V4.2 PRACTICE config");

                    int cmdOk = server.getCommands().getDispatcher().execute(
                            "casino admin economy migrate-default-wagers confirm " + inspection.token(), source);
                    test.assertTrue(cmdOk > 0, "Admin confirm command succeeds");
                    test.assertValueEqual(runtime.config().minigameFundingPolicy(), MinigameFundingPolicy.DEFAULT_FUNDED,
                            "Runtime switched to DEFAULT_FUNDED after explicit confirm");
                    test.assertValueEqual(runtime.config().minigameWager(MinigameId.COIN_FLIP), BigInteger.valueOf(100),
                            "Coin flip now 100 CD");
                    test.assertValueEqual(runtime.config().minigameWager(MinigameId.OMAHA), BigInteger.valueOf(1000),
                            "Omaha now 1000 CD");

                    // Locate the created atomic backup file so we verify it exists and clean it up afterwards
                    try (var stream = Files.list(configPath.getParent())) {
                        createdBackupToClean = stream
                                .filter(p -> p.getFileName().toString().startsWith("cobbleroyale.json.bak-"))
                                .findFirst().orElse(null);
                    }
                    test.assertTrue(createdBackupToClean != null && Files.isRegularFile(createdBackupToClean),
                            "Atomic backup file created on disk");
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                    throw new IllegalStateException(e);
                }

                if (!runtime.canWager()) {
                    return;
                }
                placeTableAndSeat(MinigameId.COIN_FLIP);
                MinigameSnapshotPayload lobby = table.snapshotFor(player);
                test.assertValueEqual(lobby.publicFields().get("economy_mode"), "cobbledollars",
                        "Post-migration Coin Flip is funded");
                test.assertValueEqual(lobby.publicFields().get("economy_status"), "available",
                        "Post-migration Coin Flip is available");
                table.onAction(player, new MinigameActionPayload(root, lobby.sessionId(), lobby.revision(),
                        MinigameId.COIN_FLIP.id(), "flip", "crown"));
                subStage = 1;
                return;
            }
            if (subStage == 1) {
                MinigameSnapshotPayload current = table.snapshotFor(player);
                if (!MinigamePhase.SHOWING.equals(current.phase())) {
                    return;
                }
                BigInteger gross = parseV3Gross(current);
                BigInteger expectedFinal = startingBalance.subtract(BigInteger.valueOf(100)).add(gross);
                if (!runtime.economy().balance(player).equals(expectedFinal)) {
                    return;
                }
                GrandFundedValidationGameTest.verifyDatWitnessAndBalance(test, server, player.getUUID(), expectedFinal);
                cleanupAll();
                test.succeed();
            }
        }

        private void placeTableAndSeat(MinigameId id) {
            ServerLevel level = test.getLevel();
            GrandMinigameBlock block = MinigameBlocks.rootBlock(id);
            Direction facing = test.getTestRotation().rotate(Direction.NORTH);
            BlockState rootState = block.stateFor(facing, block.spec().rootPart());
            level.setBlockAndUpdate(root, rootState);
            placedRoot = rootState;
            test.assertTrue(block.placeSecondaryParts(level, root, facing), "Place parts for " + id.id());
            table = (MinigameBlockEntity) level.getBlockEntity(root);
            startingBalance = BigInteger.valueOf(5_000);
            player = GrandFundedValidationGameTest.spawnWithBalance(test, new BlockPos(3, 2, 2), startingBalance);
            player.teleportTo(root.getX() + 0.5, root.getY(), root.getZ() - 2.0);
            GrandFundedValidationGameTest.advertiseEconomyClient(player);
            table.interact(player, 0);
        }

        private void cleanupCurrent(CasinoServer runtime) {
            ServerLevel level = test.getLevel();
            if (player != null) {
                if (runtime != null) runtime.onPlayerLeave(player.getUUID());
                GrandFundedValidationGameTest.cleanupPlayer(test, player);
                player = null;
            }
            if (placedRoot != null && level.getBlockState(root).equals(placedRoot)) {
                level.setBlockAndUpdate(root, Blocks.AIR.defaultBlockState());
            }
            placedRoot = null;
            table = null;
        }

        private void cleanupAll() {
            MinecraftServer server = test.getLevel().getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            cleanupCurrent(runtime);
            try {
                if (createdBackupToClean != null) {
                    Files.deleteIfExists(createdBackupToClean);
                    createdBackupToClean = null;
                }
                if (configPath != null) {
                    if (originalConfig != null) {
                        Files.writeString(configPath, originalConfig);
                    } else {
                        Files.deleteIfExists(configPath);
                    }
                    if (runtime != null) {
                        runtime.applyLoadedConfig(CasinoConfig.load(configPath));
                    }
                }
            } catch (IOException ignored) {
            }
        }
    }
}
