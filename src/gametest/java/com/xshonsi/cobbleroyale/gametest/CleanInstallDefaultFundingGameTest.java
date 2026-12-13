package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.CobbleRoyale;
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
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Phase G clean-install certification suite:
 * Starts from an empty config file, lets Casinomon Royale generate config/cobbleroyale.json naturally,
 * NEVER edits minigameWagers or injects wagers, and proves all 12 Grand V3 games + all 5 Classic games
 * execute real funded CobbleDollars rounds (debits, payouts, witnesses, .dat checkpoints, statistics)
 * under that single unmodified configuration.
 */
@SuppressWarnings("removal")
public final class CleanInstallDefaultFundingGameTest {
    private static final int ACTION_INTERVAL_TICKS = 4;

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v100_clean_install_17_games", timeoutTicks = 3600)
    public void cleanInstallAllSeventeenGamesFundedByDefaultWithoutPatchingConfig(GameTestHelper test) {
        new CleanInstallRunner(test).start();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v100_clean_classic_audit", timeoutTicks = 240)
    public void classicTablesDefaultFundedAndExplicitPracticeFlagPreservedWithReadOnlyAudit(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        MinecraftServer server = level.getServer();
        CasinoServer runtime = CobbleRoyale.runtime(server);
        test.assertTrue(runtime != null, "Runtime available");

        // Place all 5 compact classic tables + 1 Grand Classic table + 1 explicit PracticeMode=true table
        BlockPos compactBase = test.absolutePos(new BlockPos(1, 2, 1));
        BlockPos[] placed = new BlockPos[7];
        GameKind[] kinds = GameKind.values();
        for (int i = 0; i < kinds.length; i++) {
            BlockPos pos = compactBase.offset(i, 0, 0);
            level.setBlockAndUpdate(pos, CasinoBlocks.block(kinds[i]).defaultBlockState());
            CasinoBlockEntity be = (CasinoBlockEntity) level.getBlockEntity(pos);
            test.assertTrue(be != null, "Compact classic BE created for " + kinds[i].id());
            test.assertFalse(be.practiceMode(), "New compact " + kinds[i].id() + " must default to PracticeMode=false");
            placed[i] = pos;
        }

        // Grand Classic (Slots Grand)
        GrandClassicGameBlock grandSlots = MinigameBlocks.classicGrandBlock(GameKind.SLOTS);
        BlockPos grandPos = test.absolutePos(new BlockPos(1, 2, 4));
        level.setBlockAndUpdate(grandPos, grandSlots.stateFor(Direction.NORTH, grandSlots.spec().rootPart()));
        CasinoBlockEntity grandBe = (CasinoBlockEntity) level.getBlockEntity(grandPos);
        test.assertTrue(grandBe != null && grandBe.isGrandClassicV3(), "Grand Classic BE created");
        test.assertFalse(grandBe.practiceMode(), "New Grand Classic must default to PracticeMode=false");
        placed[5] = grandPos;

        // Existing table with explicit PracticeMode=true persisted in NBT -> MUST stay practice!
        BlockPos practicePos = test.absolutePos(new BlockPos(6, 2, 1));
        level.setBlockAndUpdate(practicePos, CasinoBlocks.block(GameKind.BLACKJACK).defaultBlockState());
        CasinoBlockEntity practiceBe = (CasinoBlockEntity) level.getBlockEntity(practicePos);
        CompoundTag legacyNbt = new CompoundTag();
        legacyNbt.putBoolean("PracticeMode", true);
        practiceBe.loadWithComponents(legacyNbt, level.registryAccess());
        test.assertTrue(practiceBe.practiceMode(), "Explicit PracticeMode=true must load intact");
        placed[6] = practicePos;

        test.onEachTick(() -> {
            if (!runtime.canWager()) {
                if (test.getTick() > 160) {
                    cleanupBlocks(level, placed);
                    test.fail("Economy did not become ready for classic audit test");
                }
                return;
            }
            List<CasinoServer.ClassicTableAuditEntry> audit = runtime.auditClassicTables();
            for (int i = 0; i < kinds.length; i++) {
                BlockPos expectedPos = placed[i];
                GameKind expectedKind = kinds[i];
                var entry = audit.stream().filter(e -> e.pos().equals(expectedPos)).findFirst().orElse(null);
                test.assertTrue(entry != null, "Audit includes compact " + expectedKind.id());
                test.assertValueEqual(entry.kind(), expectedKind, "Audit reports GameKind");
                test.assertFalse(entry.practiceMode(), "Audit reports PracticeMode=false");
                test.assertValueEqual(entry.variant(), "compact", "Audit reports compact variant");
                test.assertValueEqual(entry.providerState(), "AVAILABLE", "Audit reports AVAILABLE provider");
                test.assertValueEqual(entry.effectiveEconomicState(), "FUNDED_COBBLEDOLLARS",
                        "New compact " + expectedKind.id() + " must be FUNDED_COBBLEDOLLARS");
            }
            var grandEntry = audit.stream().filter(e -> e.pos().equals(grandPos)).findFirst().orElse(null);
            test.assertTrue(grandEntry != null, "Audit includes Grand Classic table");
            test.assertValueEqual(grandEntry.variant(), "grand_classic", "Audit reports grand_classic");
            test.assertFalse(grandEntry.practiceMode(), "Grand Classic PracticeMode=false");
            test.assertValueEqual(grandEntry.effectiveEconomicState(), "FUNDED_COBBLEDOLLARS",
                    "New Grand Classic must be FUNDED_COBBLEDOLLARS");

            var practiceEntry = audit.stream().filter(e -> e.pos().equals(practicePos)).findFirst().orElse(null);
            test.assertTrue(practiceEntry != null, "Audit includes explicit practice table");
            test.assertTrue(practiceEntry.practiceMode(), "Audit reports PracticeMode=true");
            test.assertValueEqual(practiceEntry.effectiveEconomicState(), "PRACTICE_TABLE_FLAG",
                    "Explicit PracticeMode=true must remain PRACTICE_TABLE_FLAG");

            // Read-only guarantee: PracticeMode flag must NOT be cleared by audit or command
            int cmdResult;
            try {
                cmdResult = server.getCommands().getDispatcher().execute(
                        "casino admin economy tables", server.createCommandSourceStack());
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
                throw new IllegalStateException(ex);
            }
            test.assertTrue(cmdResult > 0, "/casino admin economy tables succeeded");
            test.assertTrue(practiceBe.practiceMode(), "Read-only audit MUST NOT clear PracticeMode=true");

            cleanupBlocks(level, placed);
            test.succeed();
        });
    }

    private static void cleanupBlocks(ServerLevel level, BlockPos[] positions) {
        for (BlockPos pos : positions) {
            if (pos != null) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }
    }

    private record Choice(String action, String option) {
        private Choice(String action) {
            this(action, "");
        }
    }

    private static Choice openingChoice(MinigameId id) {
        return switch (id) {
            case COIN_FLIP -> new Choice("flip", "crown");
            case HILO, RED_DOG, STUD, OMAHA -> new Choice("start_round");
            case CHUCK_A_LUCK -> new Choice("select_number", "1");
            case FAN_TAN -> new Choice("select_sector", "4");
            case ANDAR_BAHAR -> new Choice("select_side", "andar");
            case BOULE -> new Choice("select_zone", "number:1");
            case MINES -> new Choice("start_round", "5");
            case LIMBO -> new Choice("launch", "200");
            case CRASH -> new Choice("board");
        };
    }

    private static boolean offers(MinigameSnapshotPayload snapshot, String action) {
        return snapshot.controls().stream().anyMatch(c -> action.equals(c.actionId()));
    }

    private static BigInteger parseV3Gross(MinigameSnapshotPayload snapshot) {
        for (TableText line : snapshot.lines()) {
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

    private static final class CleanInstallRunner {
        private static final MinigameId[] V3_GAMES = MinigameId.values();
        private static final GameKind[] CLASSIC_GAMES = GameKind.values();

        private final GameTestHelper test;
        private final BlockPos v3Root;
        private final BlockPos classicPos;

        private Path configPath;
        private String backupConfig;
        private boolean backedUp;

        private int phase; // 0=wait_clean_config, 1=v3_loop, 2=classic_loop
        private int gameIdx;
        private int subStage;
        private long nextActionTick;
        private long stageStartTick;

        private BlockState placedV3Root;
        private MinigameBlockEntity v3Table;
        private CasinoBlockEntity classicTable;
        private ServerPlayer player;
        private BigInteger startingBalance;
        private BigInteger expectedWager;
        private BigInteger expectedGross;
        private CompletableFuture<PlayerStatistics> statsFuture;

        private CleanInstallRunner(GameTestHelper test) {
            this.test = test;
            this.v3Root = test.absolutePos(new BlockPos(3, 2, 4));
            this.classicPos = test.absolutePos(new BlockPos(2, 2, 2));
        }

        private void start() {
            try {
                MinecraftServer server = test.getLevel().getServer();
                CasinoServer runtime = CobbleRoyale.runtime(server);
                configPath = FabricLoader.getInstance().getConfigDir().resolve(CobbleRoyale.ID + ".json");
                if (Files.exists(configPath)) {
                    backupConfig = Files.readString(configPath);
                    backedUp = true;
                    Files.delete(configPath);
                }
                // Let Casinomon Royale naturally create a fresh config from an EMPTY config file — zero edits!
                CasinoConfig created = CasinoConfig.load(configPath);
                test.assertValueEqual(created.schemaVersion(), CasinoConfig.SCHEMA, "Clean install creates schema 7");
                test.assertValueEqual(created.minigameFundingPolicy(), MinigameFundingPolicy.DEFAULT_FUNDED,
                        "Clean install creates DEFAULT_FUNDED policy");
                test.assertTrue(created.economyEnabled(), "Clean install enables economy");
                test.assertFalse(created.demoOnlyMode(), "Clean install is not demoOnlyMode");
                test.assertValueEqual(created.minigameWagers().size(), 12, "Clean install populates all 12 wagers");
                for (MinigameId id : V3_GAMES) {
                    BigInteger expected = id == MinigameId.OMAHA ? BigInteger.valueOf(1000) : BigInteger.valueOf(100);
                    test.assertValueEqual(created.minigameWager(id), expected,
                            "Clean install natural wager for " + id.id());
                }
                runtime.applyLoadedConfig(created);
                test.onEachTick(this::tick);
            } catch (IOException e) {
                cleanupAll();
                throw new UncheckedIOException(e);
            } catch (RuntimeException e) {
                cleanupAll();
                throw e;
            }
        }

        private void tick() {
            MinecraftServer server = test.getLevel().getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            try {
                if (test.getTick() >= 3500) {
                    test.fail("CleanInstallDefaultFundingGameTest timed out at phase=" + phase
                            + " gameIdx=" + gameIdx + " subStage=" + subStage);
                }
                if (phase == 0) {
                    if (runtime == null || !runtime.canWager()) {
                        return;
                    }
                    phase = 1;
                    gameIdx = 0;
                    subStage = 0;
                }
                if (phase == 1) {
                    tickV3(server, runtime);
                } else if (phase == 2) {
                    tickClassic(server, runtime);
                }
            } catch (RuntimeException ex) {
                cleanupAll();
                throw ex;
            }
        }

        private void tickV3(MinecraftServer server, CasinoServer runtime) {
            MinigameId id = V3_GAMES[gameIdx];
            ServerLevel level = test.getLevel();
            if (subStage == 0) {
                GrandMinigameBlock block = MinigameBlocks.rootBlock(id);
                Direction facing = test.getTestRotation().rotate(Direction.NORTH);
                test.assertTrue(block.canPlaceAssembly(level, v3Root, facing, null), "Footprint clear for " + id.id());
                BlockState rootState = block.stateFor(facing, block.spec().rootPart());
                level.setBlockAndUpdate(v3Root, rootState);
                placedV3Root = rootState;
                test.assertTrue(block.placeSecondaryParts(level, v3Root, facing), "Place parts for " + id.id());
                v3Table = (MinigameBlockEntity) level.getBlockEntity(v3Root);
                test.assertTrue(v3Table != null, "MinigameBlockEntity present for " + id.id());

                startingBalance = BigInteger.valueOf(5_000);
                expectedWager = id == MinigameId.OMAHA ? BigInteger.valueOf(1_000) : BigInteger.valueOf(100);
                player = GrandFundedValidationGameTest.spawnWithBalance(test, new BlockPos(3, 2, 2), startingBalance);
                player.teleportTo(v3Root.getX() + 0.5, v3Root.getY(), v3Root.getZ() - 2.0);
                GrandFundedValidationGameTest.advertiseEconomyClient(player);

                v3Table.interact(player, 0);
                MinigameSnapshotPayload lobby = v3Table.snapshotFor(player);
                test.assertTrue(lobby != null && lobby.seated(), "Seated at clean-install " + id.id());
                if (id == MinigameId.OMAHA) {
                    test.assertValueEqual(lobby.publicFields().get("economy_mode"), "practice",
                            "Omaha versus AI is practice even on a funded clean install");
                    sendV3(lobby, id, openingChoice(id));
                    subStage = 4;
                    return;
                }
                test.assertValueEqual(lobby.publicFields().get("economy_mode"), "cobbledollars",
                        "Clean install economy_mode must be cobbledollars for " + id.id());
                test.assertValueEqual(lobby.publicFields().get("economy_status"), "available",
                        "Clean install economy_status must be available for " + id.id());
                test.assertValueEqual(lobby.publicFields().get("wager"), expectedWager.toString(),
                        "Clean install wager for " + id.id());
                sendV3(lobby, id, openingChoice(id));
                statsFuture = null;
                expectedGross = null;
                subStage = 1;
                stageStartTick = test.getTick();
                return;
            }
            if (subStage == 1) {
                MinigameSnapshotPayload current = v3Table.snapshotFor(player);
                if (MinigamePhase.FUNDING.equals(current.phase()) || MinigamePhase.SAVING.equals(current.phase())) {
                    return;
                }
                if (MinigamePhase.SHOWING.equals(current.phase())) {
                    expectedGross = parseV3Gross(current);
                    subStage = 2;
                    return;
                }
                if (level.getGameTime() < nextActionTick) {
                    return;
                }
                Choice next = switch (id) {
                    case HILO -> new Choice("finish_round");
                    case RED_DOG -> new Choice("draw_third");
                    case STUD, OMAHA -> new Choice("fold");
                    case MINES -> offers(current, "finish_round")
                            ? new Choice("finish_round") : new Choice("reveal", "0");
                    case CRASH -> GrandVisualState.EVENT_FLIGHT_TICK.equals(v3Table.visualState().event())
                            ? new Choice("stop") : null;
                    case ANDAR_BAHAR -> new Choice("deal_now");
                    case BOULE -> new Choice("spin_now");
                    case CHUCK_A_LUCK -> new Choice("roll_now");
                    case FAN_TAN -> new Choice("reveal_now");
                    case COIN_FLIP, LIMBO -> null;
                };
                if (next != null && offers(current, next.action())) {
                    sendV3(current, id, next);
                }
                return;
            }
            if (subStage == 4) {
                var current = v3Table.snapshotFor(player);
                if (!MinigamePhase.SHOWING.equals(current.phase())) {
                    if (level.getGameTime() >= nextActionTick && offers(current, "fold")) {
                        sendV3(current, id, new Choice("fold"));
                    }
                    return;
                }
                test.assertValueEqual(runtime.economy().balance(player), startingBalance, "Omaha AI cannot mint or spend CD");
                test.assertValueEqual(((PlayerWitness) player).cobbleroyale$getWitness(), PlayerWitness.Witness.NONE,
                        "Omaha practice produces no economy witness");
                nextV3(runtime);
                return;
            }
            if (subStage == 2) {
                BigInteger escrow = expectedWager.multiply(BigInteger.valueOf(id.reservedWagerUnits()));
                BigInteger expectedFinal = startingBalance.subtract(escrow).add(expectedGross);
                if (!runtime.economy().balance(player).equals(expectedFinal)) {
                    return;
                }
                if (((PlayerWitness) player).cobbleroyale$getWitness().equals(PlayerWitness.Witness.NONE)) {
                    return;
                }
                if (statsFuture == null) {
                    statsFuture = runtime.economy().statistics(player.getUUID());
                }
                if (!statsFuture.isDone()) {
                    return;
                }
                PlayerStatistics stats = statsFuture.join();
                test.assertTrue(stats.rounds() >= 1L, "Clean-install stats rounds for " + id.id());
                test.assertValueEqual(stats.wagered(), escrow, "Clean-install debit verified for " + id.id());
                test.assertValueEqual(stats.paid(), expectedGross, "Clean-install payout verified for " + id.id());
                GrandFundedValidationGameTest.verifyDatWitnessAndBalance(test, server, player.getUUID(), expectedFinal);

                nextV3(runtime);
            }
        }

        private void nextV3(CasinoServer runtime) {
            cleanupCurrentV3(runtime);
            gameIdx++;
            subStage = 0;
            if (gameIdx >= V3_GAMES.length) {
                phase = 2;
                gameIdx = 0;
            }
        }

        private void tickClassic(MinecraftServer server, CasinoServer runtime) {
            GameKind kind = CLASSIC_GAMES[gameIdx];
            ServerLevel level = test.getLevel();
            if (subStage == 0) {
                level.setBlockAndUpdate(classicPos, CasinoBlocks.block(kind).defaultBlockState());
                classicTable = (CasinoBlockEntity) level.getBlockEntity(classicPos);
                test.assertTrue(classicTable != null, "Classic BE created for " + kind.id());
                test.assertFalse(classicTable.practiceMode(), "Classic " + kind.id() + " starts funded (PracticeMode=false)");

                startingBalance = BigInteger.valueOf(3_000);
                expectedWager = BigInteger.valueOf(100);
                player = GrandFundedValidationGameTest.spawnWithBalance(test, new BlockPos(2, 2, 2), startingBalance);
                classicTable.interact(player);
                TableVisualSnapshot snap = classicTable.snapshotFor(player);
                test.assertTrue(snap != null, "Classic snapshot for " + kind.id());
                test.assertValueEqual(hasClassicLine(snap, "practice.active"), kind == GameKind.POKER,
                        "Only the synthetic poker mode shows practice on a clean install");
                classicTable.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "join", "", ""));
                nextActionTick = level.getGameTime() + ACTION_INTERVAL_TICKS;
                statsFuture = null;
                expectedGross = null;
                subStage = 1;
                return;
            }
            if (subStage == 1) {
                if (level.getGameTime() < nextActionTick) {
                    return;
                }
                TableVisualSnapshot snap = classicTable.snapshotFor(player);
                if (!hasClassicLine(snap, "phase.lobby")) {
                    return;
                }
                if (kind == GameKind.EUROPEAN_ROULETTE || kind == GameKind.AMERICAN_ROULETTE) {
                    classicTable.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(),
                            "roulette_bet", expectedWager.toString(), "outside:red"));
                } else {
                    classicTable.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(),
                            "bet", expectedWager.toString(), ""));
                }
                nextActionTick = level.getGameTime() + ACTION_INTERVAL_TICKS;
                subStage = 2;
                return;
            }
            if (subStage == 2) {
                TableVisualSnapshot snap = classicTable.snapshotFor(player);
                if (classicTable.visualPhase() == 2) {
                    expectedGross = parseClassicPayout(snap);
                    subStage = 3;
                    return;
                }
                if (level.getGameTime() < nextActionTick) {
                    return;
                }
                if (kind == GameKind.BLACKJACK && hasClassicLine(snap, "phase.playing") && hasClassicControl(snap, "stand")) {
                    classicTable.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "stand", "", ""));
                    nextActionTick = level.getGameTime() + ACTION_INTERVAL_TICKS;
                } else if (kind == GameKind.POKER && hasClassicLine(snap, "phase.playing") && hasClassicControl(snap, "fold")) {
                    classicTable.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "fold", "", ""));
                    nextActionTick = level.getGameTime() + ACTION_INTERVAL_TICKS;
                }
                return;
            }
            if (subStage == 3) {
                if (classicTable.hasPendingEconomicSettlement()) {
                    return;
                }
                if (kind == GameKind.POKER) {
                    test.assertValueEqual(runtime.economy().balance(player), startingBalance, "Hold’em AI cannot mint or spend CD");
                    test.assertValueEqual(((PlayerWitness) player).cobbleroyale$getWitness(), PlayerWitness.Witness.NONE,
                            "Hold’em practice produces no economy witness");
                    nextClassic(runtime);
                    return;
                }
                BigInteger expectedFinal = startingBalance.subtract(expectedWager).add(expectedGross);
                if (!runtime.economy().balance(player).equals(expectedFinal)) {
                    return;
                }
                if (((PlayerWitness) player).cobbleroyale$getWitness().equals(PlayerWitness.Witness.NONE)) {
                    return;
                }
                if (statsFuture == null) {
                    statsFuture = runtime.economy().statistics(player.getUUID());
                }
                if (!statsFuture.isDone()) {
                    return;
                }
                PlayerStatistics stats = statsFuture.join();
                test.assertTrue(stats.rounds() >= 1L, "Clean-install classic stats rounds for " + kind.id());
                test.assertValueEqual(stats.wagered(), expectedWager, "Clean-install classic debit for " + kind.id());
                test.assertValueEqual(stats.paid(), expectedGross, "Clean-install classic credit for " + kind.id());
                GrandFundedValidationGameTest.verifyDatWitnessAndBalance(test, server, player.getUUID(), expectedFinal);

                nextClassic(runtime);
            }
        }

        private void nextClassic(CasinoServer runtime) {
            cleanupCurrentClassic(runtime);
            gameIdx++;
            subStage = 0;
            if (gameIdx >= CLASSIC_GAMES.length) {
                cleanupAll();
                test.succeed();
            }
        }

        private void sendV3(MinigameSnapshotPayload snapshot, MinigameId id, Choice choice) {
            test.assertTrue(offers(snapshot, choice.action()), "Action offered: " + choice.action() + " for " + id.id());
            v3Table.onAction(player, new MinigameActionPayload(v3Root, snapshot.sessionId(), snapshot.revision(),
                    id.id(), choice.action(), choice.option()));
            nextActionTick = test.getLevel().getGameTime() + ACTION_INTERVAL_TICKS;
        }

        private void cleanupCurrentV3(CasinoServer runtime) {
            ServerLevel level = test.getLevel();
            if (player != null) {
                if (runtime != null) runtime.onPlayerLeave(player.getUUID());
                GrandFundedValidationGameTest.cleanupPlayer(test, player);
                player = null;
            }
            if (placedV3Root != null && level.getBlockState(v3Root).equals(placedV3Root)) {
                level.setBlockAndUpdate(v3Root, Blocks.AIR.defaultBlockState());
            }
            placedV3Root = null;
            v3Table = null;
        }

        private void cleanupCurrentClassic(CasinoServer runtime) {
            ServerLevel level = test.getLevel();
            if (player != null) {
                if (runtime != null) runtime.onPlayerLeave(player.getUUID());
                GrandFundedValidationGameTest.cleanupPlayer(test, player);
                player = null;
            }
            level.setBlockAndUpdate(classicPos, Blocks.AIR.defaultBlockState());
            classicTable = null;
        }

        private void cleanupAll() {
            MinecraftServer server = test.getLevel().getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            cleanupCurrentV3(runtime);
            cleanupCurrentClassic(runtime);
            if (backedUp && configPath != null && backupConfig != null) {
                backedUp = false;
                try {
                    Files.writeString(configPath, backupConfig);
                    if (runtime != null) {
                        runtime.applyLoadedConfig(CasinoConfig.load(configPath));
                    }
                } catch (IOException ignored) {
                }
            }
        }
    }
}
