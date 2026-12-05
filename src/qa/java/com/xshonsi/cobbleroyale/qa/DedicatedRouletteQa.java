package com.xshonsi.cobbleroyale.qa;

import com.google.gson.Gson;
import com.xshonsi.cobbleroyale.client.screen.CasinoTableScreen;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Connects a real Fabric client to a disposable dedicated server and plays practice roulette. */
final class DedicatedRouletteQa {
    private static final BlockPos TABLE = new BlockPos(0, -60, 0);
    private static final String ADDRESS = "127.0.0.1:25566";
    private final Path output = Path.of(System.getProperty("cobbleroyale.qa.playthrough"));
    private final Map<String, Object> result = new LinkedHashMap<>();
    private Field snapshotField;
    private boolean connecting;
    private boolean settled;
    private boolean done;
    private int ticks;

    void initialize() {
        try {
            snapshotField = CasinoTableScreen.class.getDeclaredField("snapshot");
            snapshotField.setAccessible(true);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not inspect the received QA snapshot", error);
        }
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        if (done) return;
        try {
            if (!connecting) {
                if (client.screen instanceof TitleScreen) {
                    connecting = true;
                    client.options.renderDistance().set(4);
                    client.options.framerateLimit().set(30);
                    client.options.guiScale().set(2);
                    client.getWindow().setWindowed(854, 480);
                    ConnectScreen.startConnecting(client.screen, client, ServerAddress.parseString(ADDRESS),
                            new ServerData("Royale QA", ADDRESS, ServerData.Type.OTHER), false, null);
                }
                return;
            }
            if (++ticks > 3400) {
                finish(client, "FAIL", "Timed out before receiving a common dedicated-server roulette result");
                return;
            }
            if (client.player == null || client.level == null || client.gameMode == null || ticks % 10 != 0) return;
            result.putIfAbsent("player", client.player.getGameProfile().getName());
            result.put("dedicated", !client.hasSingleplayerServer());
            if (!(client.screen instanceof CasinoTableScreen screen)) {
                if (TABLE.distToCenterSqr(client.player.position()) < 25) {
                    client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(TABLE), Direction.SOUTH, TABLE, false));
                }
                return;
            }
            TableSnapshot snap = (TableSnapshot) snapshotField.get(screen);
            if (line(snap, "practice.active") == null) {
                finish(client, "FAIL", "Dedicated QA must use practice mode");
                return;
            }
            if (settled) {
                boolean freshSeat = line(snap, "table.watching") != null && !client.player.isPassenger();
                result.put("reconnected_as_viewer", freshSeat);
                finish(client, freshSeat ? "PASS" : "FAIL",
                        freshSeat ? "Settled with two seats and reopened after reconnecting" : "Rejoined with a stale seat");
                return;
            }
            if (line(snap, "table.seated") == null) {
                send(snap, "join", "", "");
                return;
            }
            result.put("seated", true);
            TableText seats = line(snap, "table.seats");
            if (seats != null && Integer.parseInt(seats.args().getFirst()) >= 2) {
                result.put("simultaneous_seats", Integer.parseInt(seats.args().getFirst()));
            }
            if (!result.containsKey("simultaneous_seats")) return;
            if (line(snap, "phase.showing") != null && line(snap, "wager.total") != null) {
                result.put("pocket", line(snap, "result.roulette").args().getFirst());
                result.put("wager", line(snap, "wager.total").args().getFirst());
                settled = true;
                client.level.disconnect();
                client.disconnect(new TitleScreen());
                connecting = false;
                return;
            }
            if (line(snap, "wager.proposed") == null
                    && (line(snap, "phase.lobby") != null || line(snap, "phase.betting") != null)) {
                send(snap, "roulette_bet", "25", "outside:red");
            }
        } catch (Exception error) {
            finish(client, "FAIL", error.toString());
        }
    }

    private static TableText line(TableSnapshot snap, String key) {
        return snap.lines().stream().filter(line -> line.key().equals("casino.cobbleroyale." + key)).findFirst().orElse(null);
    }

    private static void send(TableSnapshot snap, String action, String amount, String option) {
        ClientPlayNetworking.send(new TableAction(snap.pos(), snap.revision(), action, amount, option));
    }

    private void finish(Minecraft client, String status, String reason) {
        done = true;
        result.put("status", status);
        result.put("detail", reason);
        try {
            Files.createDirectories(output);
            Files.writeString(output.resolve("network-result.json"), new Gson().toJson(result) + "\n");
        } catch (IOException error) {
            throw new IllegalStateException("Could not write dedicated QA evidence", error);
        } finally {
            client.stop();
        }
    }
}
