package com.xshonsi.cobbleroyale.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoTableProtection;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameEconomySnapshotPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameNetworking;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import com.xshonsi.cobbleroyale.service.table.TableSession;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.impl.networking.RegistrationPayload;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Phase 4D end-to-end funded Fabric GameTests running against real CobbleDollars,
 * real CasinoJournal, real PlayerCheckpoint/PlayerWitness, and real PlayerStatistics:
 * - All 12 Grand minigames funded end-to-end using a non-default wager.
 * - Blackjack funded end-to-end with additional SPLIT (+100) and DOUBLE (+100) escrow reservations.
 */
@SuppressWarnings("removal")
public final class GrandFundedValidationGameTest {
    private static final int ROUND_TIMEOUT_TICKS = 360;
    private static final int ACTION_INTERVAL_TICKS = 4;

    @GameTestGenerator
    public List<TestFunction> allTwelveGrandMinigamesFunded() {
        return Arrays.stream(MinigameId.values())
                .map(id -> new TestFunction(
                        "v43_grand_funded_" + id.id(),
                        "grandfunded." + id.id(),
                        FabricGameTest.EMPTY_STRUCTURE,
                        ROUND_TIMEOUT_TICKS + 40,
                        4L,
                        true,
                        test -> new FundedGrandRunner(test, id).start()))
                .toList();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_funded_bj_split_double", timeoutTicks = 360)
    public void fundedBlackjackSplitAndDoubleEndToEnd(GameTestHelper test) {
        BlockPos relPos = new BlockPos(2, 1, 2);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.BLACKJACK));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(2_000);
        ServerPlayer player = spawnWithBalance(test, relPos, starting);
        UUID playerId = player.getUUID();

        // Find a deterministic seed that deals player a splittable non-ace pair (and no dealer natural 21)
        long pairSeed = findSplittableBlackjackSeed(playerId);

        final int[] step = {0};
        final long[] lastActionTick = {-10L};
        final BigInteger[] expectedGross = {null};
        final BigInteger[] priorWagered = {BigInteger.ZERO};
        final BigInteger[] priorPaid = {BigInteger.ZERO};
        final CompletableFuture<PlayerStatistics>[] statsFuture = new CompletableFuture[1];

        test.onEachTick(() -> {
            MinecraftServer server = test.getLevel().getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick >= 340) {
                cleanupPlayer(test, player);
                test.fail("Funded Blackjack Split+Double timed out at step " + step[0]);
                return;
            }
            if (tick - lastActionTick[0] < 3 && step[0] < 5) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(player);
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        test.assertTrue(snap != null, "Blackjack snapshot available");
                        table.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "join", "", ""));
                        step[0] = 1;
                        lastActionTick[0] = tick;
                    }
                    case 1 -> {
                        test.assertTrue(player.isPassenger(), "Player seated at Blackjack table");
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        if (!hasClassicLine(snap, "phase.lobby")) {
                            return;
                        }
                        table.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "bet", "100", ""));
                        step[0] = 2;
                        lastActionTick[0] = tick;
                    }
                    case 2 -> {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        if (hasClassicLine(snap, "phase.playing")) {
                            // Inject deterministic splittable pair round while preserving real funded roundId/stakes/escrow
                            injectSplittableBlackjackRound(table, playerId, pairSeed);
                            TableVisualSnapshot pairSnap = table.snapshotFor(player);
                            test.assertTrue(hasClassicControl(pairSnap, "split"), "Split control offered for pair");
                            table.onAction(player, new TableAction(pairSnap.table().pos(), pairSnap.table().revision(), "split", "", ""));
                            step[0] = 3;
                            lastActionTick[0] = tick;
                        } else if (table.visualPhase() == 2) {
                            // Random initial deal hit natural 21 before swap: record its totals and wait for next lobby
                            priorWagered[0] = priorWagered[0].add(BigInteger.valueOf(100));
                            priorPaid[0] = priorPaid[0].add(parseClassicPayout(snap));
                            step[0] = 1;
                            lastActionTick[0] = tick;
                        }
                    }
                    case 3 -> {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        if (hasClassicLine(snap, "phase.playing") && hasClassicControl(snap, "double")
                                && hasClassicLine(snap, "wager.reserved")) {
                            String reserved = classicLineArg(snap, "wager.reserved");
                            if ("200".equals(reserved)) {
                                table.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "double", "", ""));
                                step[0] = 4;
                                lastActionTick[0] = tick;
                            }
                        }
                    }
                    case 4 -> {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        if (table.visualPhase() == 2) {
                            expectedGross[0] = parseClassicPayout(snap);
                            step[0] = 5;
                        } else if (hasClassicLine(snap, "phase.playing") && hasClassicControl(snap, "stand")) {
                            String reserved = classicLineArg(snap, "wager.reserved");
                            if ("300".equals(reserved)) {
                                table.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "stand", "", ""));
                                lastActionTick[0] = tick;
                            }
                        }
                    }
                    case 5 -> {
                        BigInteger gross = expectedGross[0] == null ? BigInteger.ZERO : expectedGross[0];
                        BigInteger totalWagered = priorWagered[0].add(BigInteger.valueOf(300));
                        BigInteger totalPaid = priorPaid[0].add(gross);
                        BigInteger expectedFinal = starting.subtract(totalWagered).add(totalPaid);
                        if (!runtime.economy().balance(player).equals(expectedFinal)) {
                            return;
                        }
                        if (((PlayerWitness) player).cobbleroyale$getWitness().equals(PlayerWitness.Witness.NONE)) {
                            return;
                        }
                        if (statsFuture[0] == null) {
                            statsFuture[0] = runtime.economy().statistics(playerId);
                        }
                        if (!statsFuture[0].isDone()) {
                            return;
                        }
                        PlayerStatistics stats = statsFuture[0].join();
                        test.assertTrue(stats.rounds() >= 1, "Blackjack split+double recorded in PlayerStatistics");
                        test.assertValueEqual(stats.wagered(), totalWagered,
                                "Total wagered reflects base (100) + split (100) + double (100) = 300");
                        test.assertValueEqual(stats.paid(), totalPaid, "Total paid matches exact settlement payout");
                        verifyDatWitnessAndBalance(test, server, playerId, expectedFinal);
                        cleanupPlayer(test, player);
                        test.succeed();
                    }
                }
            } catch (RuntimeException ex) {
                cleanupPlayer(test, player);
                throw ex;
            }
        });
    }

    private static long findSplittableBlackjackSeed(UUID playerId) {
        Map<UUID, BigInteger> wager = Map.of(playerId, BigInteger.valueOf(100));
        BlackjackRound.Rules rules = BlackjackRound.Rules.defaults();
        for (long seed = 1L; seed < 50_000L; seed++) {
            BlackjackRound round = new BlackjackRound(rules, wager, new Random(seed)::nextInt);
            if (!round.finished() && round.actions(playerId).contains(BlackjackRound.Action.SPLIT)) {
                var hand = round.view(playerId).players().getFirst().hands().getFirst();
                if (hand.cards().getFirst().rank() != com.xshonsi.cobbleroyale.game.cards.Card.Rank.ACE) {
                    // Simulate SPLIT on a copy to guarantee Hand 0 after split does not auto-finish at 21 and offers DOUBLE
                    round.act(playerId, BlackjackRound.Action.SPLIT);
                    if (!round.finished() && round.actions(playerId).contains(BlackjackRound.Action.DOUBLE)) {
                        return seed;
                    }
                }
            }
        }
        throw new IllegalStateException("Could not find splittable Blackjack seed");
    }

    private static void injectSplittableBlackjackRound(CasinoBlockEntity table, UUID playerId, long seed) {
        try {
            Field sessionField = CasinoBlockEntity.class.getDeclaredField("session");
            sessionField.setAccessible(true);
            TableSession session = (TableSession) sessionField.get(table);
            Field bjField = TableSession.class.getDeclaredField("blackjack");
            bjField.setAccessible(true);
            BlackjackRound deterministic = new BlackjackRound(
                    BlackjackRound.Rules.defaults(),
                    Map.of(playerId, BigInteger.valueOf(100)),
                    new Random(seed)::nextInt);
            bjField.set(session, deterministic);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to inject deterministic pair for split+double test", e);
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

    private static BigInteger wagerFor(MinigameId id) {
        return id == MinigameId.OMAHA ? BigInteger.valueOf(1_000) : BigInteger.valueOf(100);
    }

    private static boolean offers(MinigameSnapshotPayload snapshot, String action) {
        return snapshot.controls().stream().anyMatch(control -> action.equals(control.actionId()));
    }

    private static final class FundedGrandRunner {
        private final GameTestHelper test;
        private final MinigameId id;
        private final BlockPos root;
        private final BigInteger wager;
        private final BigInteger selectedWager;
        private final BigInteger starting = BigInteger.valueOf(5_000);

        private Path configPath;
        private String originalConfig;
        private BigInteger originalWager;
        private boolean configPatched;
        private boolean restoring;
        private BlockState placedRoot;
        private MinigameBlockEntity table;
        private ServerPlayer player;
        private ServerPlayer opponent;
        private String sessionId;
        private String roundId;
        private long nextActionTick;
        private int stage; // 0=wait_config, 1=play, 2=verify_settlement, 3=wait_restore, 4=verify_selection, 5=submit_selection
        private BigInteger expectedGross;
        private CompletableFuture<PlayerStatistics> statsFuture;

        private FundedGrandRunner(GameTestHelper test, MinigameId id) {
            this.test = test;
            this.id = id;
            this.wager = wagerFor(id);
            this.selectedWager = id == MinigameId.OMAHA ? BigInteger.valueOf(2_000) : BigInteger.valueOf(125);
            this.root = test.absolutePos(new BlockPos(3, 2, 4));
        }

        private void start() {
            try {
                MinecraftServer server = test.getLevel().getServer();
                CasinoServer runtime = CobbleRoyale.runtime(server);
                originalWager = runtime.config().minigameWager(id);
                configPath = FabricLoader.getInstance().getConfigDir().resolve(CobbleRoyale.ID + ".json");
                originalConfig = Files.readString(configPath);
                JsonObject obj = JsonParser.parseString(originalConfig).getAsJsonObject();
                JsonObject wagers = new JsonObject();
                wagers.addProperty(id.id(), wager);
                obj.add("minigameWagers", wagers);
                Files.writeString(configPath, obj.toString());
                configPatched = true;
                runtime.reload(server.createCommandSourceStack());

                var level = test.getLevel();
                var block = MinigameBlocks.rootBlock(id);
                Direction facing = test.getTestRotation().rotate(Direction.NORTH);
                test.assertTrue(block.canPlaceAssembly(level, root, facing, null), "Grand footprint is clear for " + id.id());
                BlockState rootState = block.stateFor(facing, block.spec().rootPart());
                test.assertTrue(level.setBlockAndUpdate(root, rootState), "Place Grand root for " + id.id());
                placedRoot = rootState;
                test.assertTrue(block.placeSecondaryParts(level, root, facing), "Place Grand secondary parts for " + id.id());
                table = (MinigameBlockEntity) level.getBlockEntity(root);
                test.assertTrue(table != null, "Grand root has MinigameBlockEntity");

                player = spawnWithBalance(test, new BlockPos(3, 2, 2), starting);
                player.teleportTo(root.getX() + 0.5, root.getY(), root.getZ() - 2.0);
                advertiseEconomyClient(player);
                test.assertTrue(MinigameNetworking.supportsEconomy(player), "Mock player supports V3 economy channel");

                test.onEachTick(this::tick);
            } catch (IOException e) {
                cleanup();
                throw new UncheckedIOException(e);
            } catch (RuntimeException error) {
                cleanup();
                throw error;
            }
        }

        private void tick() {
            MinecraftServer server = test.getLevel().getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            try {
                if (test.getTick() >= ROUND_TIMEOUT_TICKS) {
                    test.fail("Funded Grand " + id.id() + " timed out at stage " + stage);
                }
                if (stage == 0) {
                    if (!runtime.canWager() || !wager.equals(runtime.config().minigameWager(id))) {
                        return;
                    }
                    table.interact(player, 0);
                    MinigameSnapshotPayload lobby = table.snapshotFor(player);
                    test.assertTrue(lobby != null && lobby.seated() && player.isPassenger(), "Seated at funded " + id.id());
                    if (id == MinigameId.OMAHA && opponent == null) {
                        test.assertValueEqual(lobby.publicFields().get("economy_mode"), "practice",
                                "Omaha versus AI uses points");
                        send(lobby, new Choice("omaha_mode_open"));
                        opponent = spawnWithBalance(test, new BlockPos(3, 2, 2), starting);
                        opponent.teleportTo(root.getX() + 1.5, root.getY(), root.getZ() - 2.0);
                        advertiseEconomyClient(opponent);
                        table.interact(opponent, 1);
                        return;
                    }
                    if (test.getLevel().getGameTime() < nextActionTick) {
                        return;
                    }
                    test.assertValueEqual(lobby.publicFields().get("economy_mode"), "cobbledollars",
                            "Funded mode active for " + id.id());
                    test.assertValueEqual(lobby.publicFields().get("wager"), wager.toString(),
                            "Configured wager displayed for " + id.id());
                    test.assertTrue(lobby.privateFields().containsKey("wager_minimum"),
                            "A seated funded player can select a different amount");
                    sessionId = lobby.sessionId();
                    String overLimit = new BigInteger(lobby.privateFields().get("wager_maximum"))
                            .add(BigInteger.ONE).toString();
                    table.onAction(player, new MinigameActionPayload(root, lobby.sessionId(), lobby.revision(),
                            id.id(), "set_wager", overLimit));
                    test.assertValueEqual(table.snapshotFor(player).publicFields().get("wager"), wager.toString(),
                            "Out-of-bounds change leaves the existing amount intact");
                    stage = 5;
                    nextActionTick = test.getLevel().getGameTime() + ACTION_INTERVAL_TICKS;
                    return;
                }
                if (stage == 5) {
                    if (test.getLevel().getGameTime() < nextActionTick) {
                        return;
                    }
                    MinigameSnapshotPayload lobby = table.snapshotFor(player);
                    table.onAction(player, new MinigameActionPayload(root, lobby.sessionId(), lobby.revision(),
                            id.id(), "set_wager", selectedWager.toString()));
                    stage = 4;
                    nextActionTick = test.getLevel().getGameTime() + ACTION_INTERVAL_TICKS;
                    return;
                }
                if (stage == 4) {
                    if (test.getLevel().getGameTime() < nextActionTick) {
                        return;
                    }
                    MinigameSnapshotPayload lobby = table.snapshotFor(player);
                    test.assertValueEqual(lobby.publicFields().get("wager"), selectedWager.toString(),
                            "The server confirms the chosen amount for " + id.id());
                    send(lobby, openingChoice(id));
                    if (opponent != null) {
                        var snapshot = table.snapshotFor(opponent);
                        table.onAction(opponent, new MinigameActionPayload(root, snapshot.sessionId(), snapshot.revision(),
                                id.id(), "start_round", ""));
                    }
                    MinigameSnapshotPayload opened = table.snapshotFor(player);
                    test.assertFalse(opened.roundId().isEmpty(), "Funded opening action created roundId for " + id.id());
                    test.assertValueEqual(opened.publicFields().get("wager"), selectedWager.toString(),
                            "The round locks the confirmed amount");
                    test.assertFalse(opened.privateFields().containsKey("wager_minimum"),
                            "The amount is frozen after the round starts");
                    roundId = opened.roundId();
                    stage = 1;
                    return;
                }
                if (stage == 1) {
                    MinigameSnapshotPayload current = table.snapshotFor(player);
                    test.assertTrue(current.seated(), "Seat persists through funded " + id.id());
                    test.assertValueEqual(current.sessionId(), sessionId, "Session bound for " + id.id());
                    if (MinigamePhase.FUNDING.equals(current.phase()) || MinigamePhase.SAVING.equals(current.phase())
                            || MinigamePhase.PLAYING.equals(current.phase())) {
                        test.assertFalse(CasinoTableProtection.canRemove(test.getLevel(), root, placedRoot),
                                "An active funded round protects its table from ordinary removal");
                    }
                    if (MinigamePhase.FUNDING.equals(current.phase()) || MinigamePhase.SAVING.equals(current.phase())) {
                        return;
                    }
                    if (MinigamePhase.SHOWING.equals(current.phase())) {
                        test.assertTrue(CasinoTableProtection.canRemove(test.getLevel(), root, placedRoot),
                                "The table is removable after settlement");
                        expectedGross = parseV3Gross(current);
                        var visual = GrandVisualState.readFromTag(table.getUpdateTag(test.getLevel().registryAccess()), id.id());
                        test.assertValueEqual(visual.state(), GrandVisualState.STATE_SHOWING,
                                "World visual reached SHOWING for funded " + id.id());
                        stage = 2;
                        return;
                    }
                    if (test.getLevel().getGameTime() < nextActionTick) {
                        return;
                    }
                    Choice next = switch (id) {
                        case HILO -> new Choice("finish_round");
                        case RED_DOG -> new Choice("draw_third");
                        case STUD, OMAHA -> new Choice("fold");
                        case MINES -> offers(current, "finish_round")
                                ? new Choice("finish_round") : new Choice("reveal", "0");
                        case CRASH -> {
                            test.assertFalse(current.publicFields().containsKey("crash_tick"),
                                    "Funded Crash hides crash_tick during flight");
                            yield GrandVisualState.EVENT_FLIGHT_TICK.equals(table.visualState().event())
                                    ? new Choice("stop") : null;
                        }
                        case ANDAR_BAHAR -> new Choice("deal_now");
                        case BOULE -> new Choice("spin_now");
                        case CHUCK_A_LUCK -> new Choice("roll_now");
                        case FAN_TAN -> new Choice("reveal_now");
                        case COIN_FLIP, LIMBO -> null;
                    };
                    if (next != null && offers(current, next.action())) {
                        send(current, next);
                    }
                    return;
                }
                if (stage == 2) {
                    BigInteger escrow = selectedWager.multiply(BigInteger.valueOf(id.reservedWagerUnits()));
                    BigInteger expectedFinal = starting.subtract(escrow).add(expectedGross);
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
                    test.assertTrue(stats.rounds() >= 1, "Statistics recorded funded round for " + id.id());
                    test.assertValueEqual(stats.wagered(), escrow, "Statistics wagered matches for " + id.id());
                    test.assertValueEqual(stats.paid(), expectedGross, "Statistics paid matches for " + id.id());
                    verifyDatWitnessAndBalance(test, server, player.getUUID(), expectedFinal);

                    // Restore original config before succeeding so subsequent tests see clean defaults
                    restoreConfig(runtime, server);
                    stage = 3;
                    return;
                }
                if (stage == 3) {
                    if (java.util.Objects.equals(runtime.config().minigameWager(id), originalWager)) {
                        cleanup();
                        test.succeed();
                    }
                }
            } catch (RuntimeException error) {
                cleanup();
                throw error;
            }
        }

        private void send(MinigameSnapshotPayload snapshot, Choice choice) {
            test.assertTrue(offers(snapshot, choice.action()), "Funded action offered: " + choice.action());
            table.onAction(player, new MinigameActionPayload(root, snapshot.sessionId(), snapshot.revision(),
                    id.id(), choice.action(), choice.option()));
            nextActionTick = test.getLevel().getGameTime() + ACTION_INTERVAL_TICKS;
        }

        private void restoreConfig(CasinoServer runtime, MinecraftServer server) {
            if (!configPatched || restoring) {
                return;
            }
            restoring = true;
            try {
                Files.writeString(configPath, originalConfig);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            runtime.reload(server.createCommandSourceStack());
        }

        private void cleanup() {
            var level = test.getLevel();
            MinecraftServer server = level.getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            if (configPatched && !restoring && runtime != null) {
                try {
                    restoreConfig(runtime, server);
                } catch (RuntimeException ignored) {
                }
            }
            if (player != null) {
                if (runtime != null) {
                    runtime.onPlayerLeave(player.getUUID());
                }
                cleanupPlayer(test, player);
                player = null;
            }
            if (opponent != null) {
                cleanupPlayer(test, opponent);
                opponent = null;
            }
            if (placedRoot != null && level.getBlockState(root).equals(placedRoot)) {
                level.setBlockAndUpdate(root, Blocks.AIR.defaultBlockState());
            }
        }
    }

    static void advertiseEconomyClient(ServerPlayer player) {
        new ServerboundCustomPayloadPacket(new RegistrationPayload(RegistrationPayload.REGISTER,
                List.of(MinigameSnapshotPayload.TYPE.id(), MinigameEconomySnapshotPayload.TYPE.id())))
                .handle(player.connection);
    }

    static ServerPlayer spawnWithBalance(GameTestHelper test, BlockPos nearRelPos, BigInteger balance) {
        MinecraftServer server = test.getLevel().getServer();
        ServerPlayer player = test.makeMockServerPlayerInLevel();
        BlockPos abs = test.absolutePos(nearRelPos);
        player.teleportTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 1.5);
        CompoundTag tag = player.saveWithoutId(new CompoundTag());
        tag.putString("CobbleDollars", balance.toString());
        player.load(tag);
        server.getPlayerList().saveAll();
        return player;
    }

    static void verifyDatWitnessAndBalance(GameTestHelper test, MinecraftServer server, UUID playerId, BigInteger expectedBalance) {
        Path dat = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(playerId + ".dat");
        test.assertTrue(Files.exists(dat), "Player .dat checkpoint exists on disk");
        try {
            CompoundTag tag = NbtIo.readCompressed(dat, NbtAccounter.unlimitedHeap());
            test.assertValueEqual(tag.getString("CobbleDollars"), expectedBalance.toString(),
                    "Persisted .dat CobbleDollars matches expected final balance");
            test.assertFalse(PlayerWitness.Witness.read(tag).equals(PlayerWitness.Witness.NONE),
                    "Persisted .dat contains non-empty PlayerWitness");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void cleanupPlayer(GameTestHelper test, ServerPlayer player) {
        if (player.isPassenger()) {
            player.stopRiding();
        }
        MinecraftServer server = test.getLevel().getServer();
        server.getPlayerList().remove(player);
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

    private static boolean hasClassicControl(TableVisualSnapshot snap, String actionId) {
        return snap.table().controls().stream().anyMatch(c -> c.action().equals(actionId));
    }

    private static boolean hasClassicLine(TableVisualSnapshot snap, String suffix) {
        return snap.table().lines().stream().anyMatch(l -> l.key().equals("casino.cobbleroyale." + suffix));
    }

    private static String classicLineArg(TableVisualSnapshot snap, String suffix) {
        return snap.table().lines().stream()
                .filter(l -> l.key().equals("casino.cobbleroyale." + suffix) && !l.args().isEmpty())
                .map(l -> l.args().getFirst())
                .findFirst().orElse("");
    }

    /**
     * P0-1 regression: Shift-dismounting during a funded solo minigame (Mines) must NOT throw NPE
     * in MinigameSession.tick() and must commit a forfeit RESULT (never refunding the wager).
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_p0_mines_dismount", timeoutTicks = 300)
    public void fundedMinesShiftDismountForfeitsWithoutCrash(GameTestHelper test) {
        BlockPos rel = new BlockPos(3, 2, 4);
        BlockPos root = test.absolutePos(rel);
        var level = test.getLevel();
        level.setBlockAndUpdate(root, MinigameBlocks.rootBlock(MinigameId.MINES).defaultBlockState());
        MinigameBlockEntity table = (MinigameBlockEntity) level.getBlockEntity(root);
        BigInteger starting = BigInteger.valueOf(2_000);
        ServerPlayer player = spawnWithBalance(test, rel, starting);
        advertiseEconomyClient(player);
        UUID playerId = player.getUUID();

        final int[] step = {0};
        final BigInteger[] stake = {null};
        final CompletableFuture<PlayerStatistics>[] statsFuture = new CompletableFuture[1];

        test.onEachTick(() -> {
            MinecraftServer server = level.getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            if (test.getTick() >= 280) {
                cleanupPlayer(test, player);
                level.setBlockAndUpdate(root, Blocks.AIR.defaultBlockState());
                test.fail("P0-1 Mines Shift-dismount test timed out at step " + step[0]);
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        stake[0] = runtime.config().minigameWager(MinigameId.MINES);
                        test.assertTrue(stake[0] != null && stake[0].signum() > 0, "Mines must be funded by default");
                        table.interact(player, 0);
                        MinigameSnapshotPayload snap = table.snapshotFor(player);
                        test.assertTrue(snap != null && snap.seated(), "Player seated at Mines table");
                        table.onAction(player, new MinigameActionPayload(root, snap.sessionId(), snap.revision(),
                                MinigameId.MINES.id(), "start_round", "5"));
                        step[0] = 1;
                    }
                    case 1 -> {
                        MinigameSnapshotPayload snap = table.snapshotFor(player);
                        if (snap != null && MinigamePhase.PLAYING.equals(snap.phase())) {
                            // Simulate Shift-dismount WITHOUT clicking UI leave
                            player.stopRiding();
                            step[0] = 2;
                        }
                    }
                    case 2 -> {
                        // Tick past pruneViewers() interval (20 ticks) and confirm forfeit RESULT commits cleanly with zero NPE
                        if (table.seatedOccupantCount() != 0 || table.hasPendingEconomicSettlement()) {
                            return;
                        }
                        if (statsFuture[0] == null) {
                            statsFuture[0] = runtime.economy().statistics(playerId);
                        }
                        if (!statsFuture[0].isDone()) {
                            return;
                        }
                        PlayerStatistics stats = statsFuture[0].join();
                        test.assertValueEqual(stats.rounds(), 1L, "Forfeited funded Mines round recorded as completed");
                        test.assertValueEqual(stats.wagered(), stake[0], "Forfeited Mines wager accounted");
                        test.assertValueEqual(stats.paid(), BigInteger.ZERO, "Forfeited Mines pays 0 (no refund)");
                        test.assertValueEqual(runtime.economy().balance(player), starting.subtract(stake[0]),
                                "Balance stays debited after Shift-dismount forfeit");
                        cleanupPlayer(test, player);
                        level.setBlockAndUpdate(root, Blocks.AIR.defaultBlockState());
                        test.succeed();
                    }
                }
            } catch (RuntimeException ex) {
                cleanupPlayer(test, player);
                level.setBlockAndUpdate(root, Blocks.AIR.defaultBlockState());
                throw ex;
            }
        });
    }

    /**
     * P0-2a regression: Clicking DOUBLE in funded Blackjack and immediately Shift-dismounting must NEVER
     * refund the dealt initial wager; DOUBLE must execute and settle normally.
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_p0_bj_double_dismount", timeoutTicks = 640)
    public void fundedBlackjackDoubleShiftDismountNeverRefundsDealtRound(GameTestHelper test) {
        BlockPos relPos = new BlockPos(2, 1, 2);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.BLACKJACK));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(2_000);
        ServerPlayer player = spawnWithBalance(test, relPos, starting);
        UUID playerId = player.getUUID();
        long pairSeed = findSplittableBlackjackSeed(playerId);

        final int[] step = {0};
        final long[] lastActionTick = {-10L};
        final BigInteger[] priorWagered = {BigInteger.ZERO};
        final CompletableFuture<PlayerStatistics>[] statsFuture = new CompletableFuture[1];

        test.onEachTick(() -> {
            MinecraftServer server = test.getLevel().getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick >= 600) {
                cleanupPlayer(test, player);
                test.fail("P0-2a Blackjack DOUBLE Shift-dismount timed out at step " + step[0]);
                return;
            }
            if (tick - lastActionTick[0] < 3 && step[0] < 3) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(player);
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        table.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "join", "", ""));
                        step[0] = 1;
                        lastActionTick[0] = tick;
                    }
                    case 1 -> {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        if (!hasClassicLine(snap, "phase.lobby")) {
                            return;
                        }
                        table.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "bet", "100", ""));
                        step[0] = 2;
                        lastActionTick[0] = tick;
                    }
                    case 2 -> {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        if (hasClassicLine(snap, "phase.playing")) {
                            injectSplittableBlackjackRound(table, playerId, pairSeed);
                            TableVisualSnapshot ready = table.snapshotFor(player);
                            test.assertTrue(hasClassicControl(ready, "double"), "DOUBLE offered");
                            table.onAction(player, new TableAction(ready.table().pos(), ready.table().revision(), "double", "", ""));
                            // Immediately Shift-dismount on the very same tick while DOUBLE reservation is pending!
                            player.stopRiding();
                            step[0] = 3;
                            lastActionTick[0] = tick;
                        } else if (table.visualPhase() == 2) {
                            priorWagered[0] = priorWagered[0].add(BigInteger.valueOf(100));
                            step[0] = 1;
                            lastActionTick[0] = tick;
                        }
                    }
                    case 3 -> {
                        if (table.visualPhase() == 2 || !table.hasActiveSession()) {
                            if (table.hasPendingEconomicSettlement()) {
                                return;
                            }
                            if (statsFuture[0] == null) {
                                statsFuture[0] = runtime.economy().statistics(playerId);
                            }
                            if (!statsFuture[0].isDone()) {
                                return;
                            }
                            PlayerStatistics stats = statsFuture[0].join();
                            test.assertTrue(stats.rounds() >= 1L, "Dealt Blackjack round MUST settle, never refund");
                            test.assertValueEqual(stats.wagered(), priorWagered[0].add(BigInteger.valueOf(200)),
                                    "Total wagered reflects committed 100 initial + 100 DOUBLE (zero free-roll refund)");
                            cleanupPlayer(test, player);
                            test.succeed();
                        }
                    }
                }
            } catch (RuntimeException ex) {
                cleanupPlayer(test, player);
                throw ex;
            }
        });
    }

    /**
     * P0-2b regression: Clicking DOUBLE in funded Blackjack and immediately disconnecting on the same tick
     * must NEVER refund the already-dealt initial 100 CD hand; it must settle cleanly and record stats.
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "v43_p0_bj_double_disconnect", timeoutTicks = 640)
    public void fundedBlackjackDoubleDisconnectNeverRefundsDealtRound(GameTestHelper test) {
        BlockPos relPos = new BlockPos(2, 1, 2);
        test.setBlock(relPos, CasinoBlocks.block(GameKind.BLACKJACK));
        CasinoBlockEntity table = (CasinoBlockEntity) test.getBlockEntity(relPos);
        BigInteger starting = BigInteger.valueOf(2_000);
        ServerPlayer player = spawnWithBalance(test, relPos, starting);
        UUID playerId = player.getUUID();
        long pairSeed = findSplittableBlackjackSeed(playerId);

        final int[] step = {0};
        final long[] lastActionTick = {-10L};
        final boolean[] disconnected = {false};
        final CompletableFuture<PlayerStatistics>[] statsFuture = new CompletableFuture[1];

        test.onEachTick(() -> {
            MinecraftServer server = test.getLevel().getServer();
            CasinoServer runtime = CobbleRoyale.runtime(server);
            if (runtime == null || !runtime.canWager()) {
                return;
            }
            long tick = test.getTick();
            if (tick >= 600) {
                if (!disconnected[0]) {
                    cleanupPlayer(test, player);
                }
                test.fail("P0-2b Blackjack DOUBLE disconnect timed out at step " + step[0]);
                return;
            }
            if (tick - lastActionTick[0] < 3 && step[0] < 3) {
                return;
            }
            try {
                switch (step[0]) {
                    case 0 -> {
                        table.interact(player);
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        table.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "join", "", ""));
                        step[0] = 1;
                        lastActionTick[0] = tick;
                    }
                    case 1 -> {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        if (!hasClassicLine(snap, "phase.lobby")) {
                            return;
                        }
                        table.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "bet", "100", ""));
                        step[0] = 2;
                        lastActionTick[0] = tick;
                    }
                    case 2 -> {
                        TableVisualSnapshot snap = table.snapshotFor(player);
                        if (hasClassicLine(snap, "phase.playing")) {
                            injectSplittableBlackjackRound(table, playerId, pairSeed);
                            TableVisualSnapshot ready = table.snapshotFor(player);
                            test.assertTrue(hasClassicControl(ready, "double"), "DOUBLE offered");
                            table.onAction(player, new TableAction(ready.table().pos(), ready.table().revision(), "double", "", ""));
                            // Immediately disconnect player on the exact same tick!
                            if (player.isPassenger()) {
                                player.stopRiding();
                            }
                            server.getPlayerList().remove(player);
                            runtime.onDisconnect(player);
                            disconnected[0] = true;
                            step[0] = 3;
                            lastActionTick[0] = tick;
                        } else if (table.visualPhase() == 2) {
                            step[0] = 1;
                            lastActionTick[0] = tick;
                        }
                    }
                    case 3 -> {
                        if (table.visualPhase() != 2 && (table.hasActiveSession() || table.hasPendingEconomicSettlement())) {
                            return;
                        }
                        if (table.hasPendingEconomicSettlement()) {
                            return;
                        }
                        if (statsFuture[0] == null) {
                            statsFuture[0] = runtime.economy().statistics(playerId);
                        }
                        if (!statsFuture[0].isDone()) {
                            return;
                        }
                        PlayerStatistics stats = statsFuture[0].join();
                        test.assertTrue(stats.rounds() >= 1L,
                                "Dealt Blackjack round MUST settle after disconnect on DOUBLE, never refund");
                        test.assertTrue(stats.wagered().compareTo(BigInteger.valueOf(100)) >= 0,
                                "Initial 100 CD stake must be settled (wagered=" + stats.wagered() + ")");
                        test.succeed();
                    }
                }
            } catch (RuntimeException ex) {
                if (!disconnected[0]) {
                    cleanupPlayer(test, player);
                }
                throw ex;
            }
        });
    }
}
