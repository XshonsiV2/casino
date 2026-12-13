package com.xshonsi.cobbleroyale.client.screen.grand;

import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameNoticePayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.math.BigInteger;
import java.util.List;

/**
 * Client-side session coordinator connecting V3.1 network payloads ({@link MinigameSnapshotPayload},
 * {@link MinigameNoticePayload}, {@link MinigameActionPayload}) to Codex's {@link GrandTableScreen}.
 * Enforces strict {@code sessionId}/position/revision monotonicity, single in-flight pending-action
 * lock until server confirmation, and complete state wipe on disconnect.
 */
public final class GrandClientBridge {
    private static final long PENDING_TIMEOUT_MS = 4_000L;
    private static final long CRASH_INTERP_MS = 100L;

    private static BlockPos activePos;
    private static String activeSessionId = "";
    private static long lastRevision = -1L;
    private static long pendingRevision = -1L;
    private static long pendingSinceMs = 0L;
    private static MinigameSnapshotPayload lastSnapshot;
    private static int limboPresetIndex = 2; // default 2.00

    // Crash confirmed-only sub-checkpoint smoothing state (strictly <= server-confirmed altitude)
    private static String crashRoundId = "";
    private static int crashPrevAlt = 100;
    private static int crashConfirmedAlt = 100;
    private static int crashElapsedTicks = 0;
    private static long crashUpdatedMs = 0L;

    private GrandClientBridge() {}

    public static void onSnapshot(Minecraft client, MinigameSnapshotPayload snapshot) {
        GrandLayout.Game layoutGame = GrandPresentationAdapter.layoutGame(snapshot.gameId());
        if (layoutGame == null) {
            return;
        }
        boolean matchesOpen = client.screen instanceof GrandTableScreen screen
                && screen.game() == layoutGame
                && snapshot.pos().equals(activePos)
                && !activeSessionId.isEmpty()
                && activeSessionId.equals(snapshot.sessionId());

        if (matchesOpen) {
            if (snapshot.revision() < lastRevision) {
                return; // Reject stale/out-of-order snapshot
            }
            boolean telemetryOnly = isTelemetryOnlyUpdate(snapshot);
            if (pendingRevision >= 0L && (snapshot.revision() > pendingRevision
                    || (!telemetryOnly && snapshot.revision() >= pendingRevision))) {
                pendingRevision = -1L;
                pendingSinceMs = 0L;
            }
            lastRevision = snapshot.revision();
            lastSnapshot = snapshot;
            observeCrashSnapshot(layoutGame, snapshot, System.currentTimeMillis());
            if (telemetryOnly) {
                presentTelemetry((GrandTableScreen) client.screen, layoutGame, snapshot);
            } else {
                present((GrandTableScreen) client.screen, layoutGame, snapshot, null);
            }
        } else if (snapshot.open()) {
            activePos = snapshot.pos();
            activeSessionId = snapshot.sessionId();
            lastRevision = snapshot.revision();
            pendingRevision = -1L;
            pendingSinceMs = 0L;
            lastSnapshot = snapshot;
            resetCrashTelemetry();
            observeCrashSnapshot(layoutGame, snapshot, System.currentTimeMillis());
            GrandTableScreen screen = new GrandTableScreen(layoutGame, GrandClientBridge::onScreenClosed);
            present(screen, layoutGame, snapshot, null);
            client.setScreen(screen);
        }
    }

    public static void onNotice(Minecraft client, MinigameNoticePayload notice) {
        boolean matchesSession = notice.sessionId().isEmpty() || notice.sessionId().equals(activeSessionId);
        if (client.screen instanceof GrandTableScreen screen && notice.pos().equals(activePos)
                && matchesSession && lastSnapshot != null) {
            pendingRevision = -1L;
            pendingSinceMs = 0L;
            present(screen, screen.game(), lastSnapshot, notice.message().component());
        } else if (matchesSession) {
            client.gui.setOverlayMessage(notice.message().component(), false);
        }
    }

    public static void onDisconnect(Minecraft client) {
        if (client.screen instanceof GrandTableScreen screen) {
            screen.present(new GrandPresentation(
                    GrandPresentation.Connection.DISCONNECTED, true, false,
                    Component.empty(), Component.empty(), List.of(), List.of(), null
            ));
        }
        clearSession();
    }

    /** Prevents indefinite client waiting state and drives smooth confirmed-only Crash curve interpolation. */
    public static void onClientTick(Minecraft client) {
        long nowMs = System.currentTimeMillis();
        if (pendingRevision >= 0L && nowMs - pendingSinceMs >= PENDING_TIMEOUT_MS) {
            pendingRevision = -1L;
            pendingSinceMs = 0L;
            if (client.screen instanceof GrandTableScreen screen && lastSnapshot != null) {
                present(screen, screen.game(), lastSnapshot, null);
            }
            return;
        }
        if (client.screen instanceof GrandTableScreen screen
                && screen.game() == GrandLayout.Game.CRASH
                && lastSnapshot != null
                && "playing".equals(lastSnapshot.phase())
                && crashPrevAlt < crashConfirmedAlt) {
            presentTelemetry(screen, GrandLayout.Game.CRASH, lastSnapshot);
        }
    }

    private static void present(GrandTableScreen screen, GrandLayout.Game game,
                                MinigameSnapshotPayload snapshot, Component error) {
        var fields = snapshot.privateFields();
        String offered = snapshot.publicFields().getOrDefault("wager", "");
        String minimum = fields.getOrDefault("wager_minimum", "");
        String maximum = fields.getOrDefault("wager_maximum", "");
        String step = fields.getOrDefault("wager_step", "");
        if (!TableAction.isPositiveAmount(offered) || !TableAction.isPositiveAmount(minimum)
                || !TableAction.isPositiveAmount(maximum) || !TableAction.isPositiveAmount(step)) {
            screen.presentWager(null);
        } else {
            screen.presentWager(new GrandTableScreen.WagerOffer(
                    new BigInteger(offered), new BigInteger(minimum), new BigInteger(maximum), new BigInteger(step),
                    amount -> submitAction(screen, game, snapshot, "set_wager", amount.toString())));
        }
        screen.presentRules(snapshot.lines());
        screen.present(buildPresentation(screen, game, snapshot, error));
    }

    private static void presentTelemetry(GrandTableScreen screen, GrandLayout.Game game,
                                         MinigameSnapshotPayload snapshot) {
        screen.presentRules(snapshot.lines());
        screen.presentTelemetry(buildPresentation(screen, game, snapshot, null));
    }

    private static GrandPresentation buildPresentation(GrandTableScreen screen, GrandLayout.Game game,
                                                       MinigameSnapshotPayload snapshot, Component error) {
        boolean awaiting = pendingRevision >= 0L && pendingRevision == snapshot.revision();
        GrandPresentationAdapter.CrashTelemetry telemetry = game == GrandLayout.Game.CRASH
                ? currentCrashTelemetry(snapshot, System.currentTimeMillis()) : null;
        GrandPresentation base = GrandPresentationAdapter.adapt(
                game,
                snapshot,
                limboPresetIndex,
                () -> {
                    limboPresetIndex = Math.max(0, limboPresetIndex - 1);
                    if (lastSnapshot != null) {
                        present(screen, game, lastSnapshot, null);
                    }
                },
                () -> {
                    limboPresetIndex = Math.min(GrandPresentationAdapter.limboPresetCount() - 1, limboPresetIndex + 1);
                    if (lastSnapshot != null) {
                        present(screen, game, lastSnapshot, null);
                    }
                },
                (actionId, option) -> submitAction(screen, game, snapshot, actionId, option),
                error,
                telemetry
        );
        return awaiting
                ? new GrandPresentation(base.connection(), base.practice(), true, base.status(),
                        base.points(), base.headerBadge(), base.economyTone(),
                        base.tiles(), base.authorizedControls(), base.meter())
                : base;
    }

    private static boolean isTelemetryOnlyUpdate(MinigameSnapshotPayload snapshot) {
        return lastSnapshot != null
                && snapshot.revision() == lastRevision
                && "crash".equals(snapshot.gameId())
                && "playing".equals(snapshot.phase())
                && "flight_tick".equals(snapshot.publicFields().get("telemetry_event"));
    }

    private static void observeCrashSnapshot(GrandLayout.Game game, MinigameSnapshotPayload snap, long nowMs) {
        if (game != GrandLayout.Game.CRASH) {
            return;
        }
        String phase = snap.phase();
        if (!"playing".equals(phase) && !"showing".equals(phase)) {
            resetCrashTelemetry();
            return;
        }
        int confirmed = parseIntOr(snap.publicFields().get("current_altitude_basis"), 100);
        int elapsed = parseIntOr(snap.publicFields().get("elapsed_ticks"), 0);
        if (!snap.roundId().equals(crashRoundId)) {
            crashRoundId = snap.roundId();
            crashPrevAlt = 100;
            crashConfirmedAlt = Math.max(100, confirmed);
            crashElapsedTicks = Math.max(0, elapsed);
            crashUpdatedMs = nowMs;
            return;
        }
        int currentDisplay = interpolatedCrashAltitude(nowMs);
        crashPrevAlt = "showing".equals(phase) ? Math.max(100, confirmed) : Math.min(currentDisplay, Math.max(100, confirmed));
        crashConfirmedAlt = Math.max(100, confirmed);
        crashElapsedTicks = Math.max(crashElapsedTicks, elapsed);
        crashUpdatedMs = nowMs;
    }

    private static int interpolatedCrashAltitude(long nowMs) {
        if (crashConfirmedAlt <= crashPrevAlt) {
            return crashConfirmedAlt;
        }
        double frac = Math.clamp((nowMs - crashUpdatedMs) / (double) CRASH_INTERP_MS, 0.0, 1.0);
        int interp = (int) Math.round(crashPrevAlt + (crashConfirmedAlt - crashPrevAlt) * frac);
        return Math.min(crashConfirmedAlt, Math.max(crashPrevAlt, interp));
    }

    private static GrandPresentationAdapter.CrashTelemetry currentCrashTelemetry(MinigameSnapshotPayload snap, long nowMs) {
        if (!"playing".equals(snap.phase()) && !"showing".equals(snap.phase())) {
            return null;
        }
        int displayAlt = "showing".equals(snap.phase()) ? crashConfirmedAlt : interpolatedCrashAltitude(nowMs);
        List<Double> curve = GrandPresentationAdapter.buildConfirmedCrashCurve(crashElapsedTicks, displayAlt);
        return new GrandPresentationAdapter.CrashTelemetry(displayAlt, curve);
    }

    private static void resetCrashTelemetry() {
        crashRoundId = "";
        crashPrevAlt = 100;
        crashConfirmedAlt = 100;
        crashElapsedTicks = 0;
        crashUpdatedMs = 0L;
    }

    private static int parseIntOr(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static void submitAction(GrandTableScreen screen, GrandLayout.Game game,
                                     MinigameSnapshotPayload snapshot, String actionId, String option) {
        if (pendingRevision >= 0L && pendingRevision == snapshot.revision()) {
            present(screen, game, snapshot, null);
            return; // Block duplicate submission while awaiting server confirmation
        }
        if (activeSessionId.isEmpty() || !activeSessionId.equals(snapshot.sessionId())) {
            present(screen, game, snapshot, null);
            return;
        }
        if (!ClientPlayNetworking.canSend(MinigameActionPayload.TYPE)) {
            screen.present(new GrandPresentation(
                    GrandPresentation.Connection.DISCONNECTED, true, false,
                    Component.empty(), Component.empty(), List.of(), List.of(), null
            ));
            clearSession();
            return;
        }
        pendingRevision = snapshot.revision();
        pendingSinceMs = System.currentTimeMillis();
        present(screen, game, snapshot, null);
        sendAction(snapshot.pos(), snapshot.sessionId(), snapshot.revision(), snapshot.gameId(), actionId, option);
    }

    private static void sendAction(BlockPos pos, String sessionId, long revision, String gameId,
                                   String actionId, String option) {
        if (!ClientPlayNetworking.canSend(MinigameActionPayload.TYPE)) {
            return;
        }
        ClientPlayNetworking.send(new MinigameActionPayload(pos, sessionId, revision, gameId, actionId, option));
    }

    private static void onScreenClosed() {
        if (activePos != null && !activeSessionId.isEmpty() && lastSnapshot != null && lastRevision >= 0) {
            sendAction(activePos, activeSessionId, lastRevision, lastSnapshot.gameId(), "close", "");
        }
        clearSession();
    }

    private static void clearSession() {
        activePos = null;
        activeSessionId = "";
        lastRevision = -1L;
        pendingRevision = -1L;
        pendingSinceMs = 0L;
        lastSnapshot = null;
        resetCrashTelemetry();
    }
}
