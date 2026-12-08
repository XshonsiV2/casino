package com.xshonsi.cobbleroyale.gametest;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameNetworking;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.impl.networking.RegistrationPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.List;

public final class GrandEnginePracticeGameTest {
    private static final int ROUND_TIMEOUT_TICKS = 240;
    private static final int ACTION_INTERVAL_TICKS = 4;

    @GameTestGenerator
    public List<TestFunction> grandPracticeRounds() {
        return Arrays.stream(MinigameId.values())
                .map(id -> new TestFunction("grand_engine_practice_" + id.id(), "grandenginepractice." + id.id(),
                        FabricGameTest.EMPTY_STRUCTURE, ROUND_TIMEOUT_TICKS + 20, 4L, true,
                        test -> new RoundSmoke(test, id).start()))
                .toList();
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
        return snapshot.controls().stream().anyMatch(control -> action.equals(control.actionId()));
    }

    private static final class RoundSmoke {
        private final GameTestHelper test;
        private final MinigameId id;
        private final BlockPos root;
        private BlockState placedRoot;
        private MinigameBlockEntity table;
        private ServerPlayer player;
        private String sessionId;
        private String roundId;
        private long openingRevision;
        private long nextActionTick;
        private java.nio.file.Path configPath;
        private String originalConfig;
        private boolean configPatched;
        private boolean restoring;
        private boolean startedRound;

        private RoundSmoke(GameTestHelper test, MinigameId id) {
            this.test = test;
            this.id = id;
            // The empty template is eight blocks wide. The root offsets span -3 through +4.
            this.root = test.absolutePos(new BlockPos(3, 2, 4));
        }

        @SuppressWarnings("removal")
        private void start() {
            try {
                var server = test.getLevel().getServer();
                var runtime = CobbleRoyale.runtime(server);
                configPath = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                        .resolve(CobbleRoyale.ID + ".json");
                originalConfig = java.nio.file.Files.readString(configPath);
                var obj = com.google.gson.JsonParser.parseString(originalConfig).getAsJsonObject();
                obj.addProperty("demoOnlyMode", true);
                java.nio.file.Files.writeString(configPath, obj.toString());
                configPatched = true;
                runtime.reload(server.createCommandSourceStack());

                var level = test.getLevel();
                var block = MinigameBlocks.rootBlock(id);
                Direction facing = test.getTestRotation().rotate(Direction.NORTH);
                test.assertTrue(block.canPlaceAssembly(level, root, facing, null), "Grand footprint is clear");
                BlockState rootState = block.stateFor(facing, block.spec().rootPart());
                test.assertTrue(level.setBlockAndUpdate(root, rootState), "Place the Grand root");
                placedRoot = rootState;
                test.assertTrue(block.placeSecondaryParts(level, root, facing), "Place the Grand assembly");
                table = (MinigameBlockEntity) level.getBlockEntity(root);
                test.assertTrue(table != null, "Grand root has a block entity");

                player = test.makeMockServerPlayerInLevel();
                player.teleportTo(root.getX() + 0.5, root.getY(), root.getZ() - 2.0);
                // Advertise the snapshot on the embedded connection using Fabric's play registration packet.
                new ServerboundCustomPayloadPacket(new RegistrationPayload(RegistrationPayload.REGISTER,
                        List.of(MinigameSnapshotPayload.TYPE.id()))).handle(player.connection);
                test.assertTrue(MinigameNetworking.supportsV3(player), "Mock connection advertises the V3 snapshot");
                test.onEachTick(this::tick);
            } catch (java.io.IOException error) {
                cleanup();
                throw new java.io.UncheckedIOException(error);
            } catch (RuntimeException error) {
                cleanup();
                throw error;
            }
        }

        private void tick() {
            try {
                if (!startedRound) {
                    var runtime = CobbleRoyale.runtime(test.getLevel().getServer());
                    if (!runtime.config().demoOnlyMode()) {
                        return;
                    }
                    startedRound = true;
                    table.interact(player, 0);
                    var lobby = table.snapshotFor(player);
                    test.assertTrue(lobby != null && lobby.seated() && player.isPassenger(), "Seat through Grand interaction");
                    test.assertValueEqual(lobby.phase(), MinigamePhase.LOBBY, "Initial lobby");
                    test.assertValueEqual(lobby.publicFields().get("economy_mode"), "practice", "Practice configuration");
                    test.assertValueEqual(lobby.sessionPoints(), 0, "Initial practice points");
                    sessionId = lobby.sessionId();
                    send(lobby, openingChoice(id));
                    var opened = table.snapshotFor(player);
                    test.assertFalse(opened.roundId().isEmpty(), "Opening action creates a round");
                    test.assertTrue(opened.revision() > lobby.revision(), "Opening action changes the revision");
                    openingRevision = opened.revision();
                    roundId = opened.roundId();
                    return;
                }
                if (restoring) {
                    var runtime = CobbleRoyale.runtime(test.getLevel().getServer());
                    if (!runtime.config().demoOnlyMode()) {
                        cleanup();
                        test.succeed();
                    }
                    return;
                }
                var current = table.snapshotFor(player);
                test.assertTrue(current.seated(), "Seat persists through the round");
                test.assertValueEqual(current.sessionId(), sessionId, "Session remains bound to this Grand table");
                test.assertValueEqual(current.roundId(), roundId, "Every snapshot describes the same round");
                if (MinigamePhase.SHOWING.equals(current.phase())) {
                    verifyResult(current);
                    restoreConfig();
                    restoring = true;
                    return;
                }
                if (test.getTick() >= ROUND_TIMEOUT_TICKS) {
                    test.fail("Round did not reach its result. Last phase was " + current.phase()
                            + " and offered controls were " + current.controls());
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
                        test.assertFalse(current.publicFields().containsKey("crash_tick"), "Active flight hides the crash tick");
                        if (!GrandVisualState.EVENT_FLIGHT_TICK.equals(table.visualState().event())) {
                            yield null;
                        }
                        test.assertTrue(table.visualState().intField("current_altitude_basis", 0) > 100,
                                "Flight telemetry advances through real ticks");
                        test.assertValueEqual(current.revision(), openingRevision, "Telemetry preserves action revision");
                        yield new Choice("stop");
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
            } catch (RuntimeException error) {
                cleanup();
                throw error;
            }
        }

        private void send(MinigameSnapshotPayload snapshot, Choice choice) {
            test.assertTrue(offers(snapshot, choice.action()), "Action is offered: " + choice.action());
            table.onAction(player, new MinigameActionPayload(root, snapshot.sessionId(), snapshot.revision(),
                    id.id(), choice.action(), choice.option()));
            nextActionTick = test.getLevel().getGameTime() + ACTION_INTERVAL_TICKS;
        }

        private void verifyResult(MinigameSnapshotPayload result) {
            test.assertTrue(result.revision() >= openingRevision, "Result has a current revision");
            test.assertValueEqual(result.publicFields().get("economy_mode"), "practice", "Result uses practice mode");
            test.assertFalse(result.publicFields().containsKey("wager"), "Practice round has no funded amount");
            var visual = GrandVisualState.readFromTag(table.getUpdateTag(test.getLevel().registryAccess()), id.id());
            test.assertValueEqual(visual.state(), GrandVisualState.STATE_SHOWING, "Result reaches world visual state");
            test.assertValueEqual(visual.sessionId(), sessionId, "World visual session matches the snapshot");
            test.assertValueEqual(visual.roundId(), roundId, "World visual round matches the snapshot");
            if (id == MinigameId.CRASH) {
                test.assertValueEqual(result.publicFields().get("outcome"), "all_ejected", "Manual ejection finishes the flight");
                test.assertTrue(result.sessionPoints() > 0, "Manual ejection awards practice points");
            }
        }

        private void restoreConfig() {
            if (configPatched && configPath != null && originalConfig != null) {
                configPatched = false;
                try {
                    java.nio.file.Files.writeString(configPath, originalConfig);
                    var server = test.getLevel().getServer();
                    CobbleRoyale.runtime(server).reload(server.createCommandSourceStack());
                } catch (java.io.IOException ignored) {
                }
            }
        }

        private void cleanup() {
            var level = test.getLevel();
            if (player != null) {
                CobbleRoyale.runtime(level.getServer()).onPlayerLeave(player.getUUID());
                level.getServer().getPlayerList().remove(player);
                player = null;
            }
            if (placedRoot != null && level.getBlockState(root).equals(placedRoot)) {
                // The root's normal removal clears only parts belonging to this assembly.
                level.setBlockAndUpdate(root, Blocks.AIR.defaultBlockState());
            }
            restoreConfig();
        }
    }
}
