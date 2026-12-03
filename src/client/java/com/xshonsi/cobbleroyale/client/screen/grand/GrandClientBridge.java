package com.xshonsi.cobbleroyale.client.screen.grand;

import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameNoticePayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Client-side session coordinator connecting V3.1 network payloads ({@link MinigameSnapshotPayload},
 * {@link MinigameNoticePayload}, {@link MinigameActionPayload}) to Codex's {@link GrandTableScreen}.
 * Enforces strict {@code sessionId}/position/revision monotonicity, single in-flight pending-action
 * lock until server confirmation, and complete state wipe on disconnect.
 */
public final class GrandClientBridge {
    private static final long PENDING_TIMEOUT_MS = 4_000L;

    private static BlockPos activePos;
    private static String activeSessionId = "";
    private static long lastRevision = -1L;
    private static long pendingRevision = -1L;
    private static long pendingSinceMs = 0L;
    private static MinigameSnapshotPayload lastSnapshot;
    private static int limboPresetIndex = 2; // default 2.00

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
            if (pendingRevision >= 0L && snapshot.revision() >= pendingRevision) {
                pendingRevision = -1L;
                pendingSinceMs = 0L;
            }
            lastRevision = snapshot.revision();
            lastSnapshot = snapshot;
            present((GrandTableScreen) client.screen, layoutGame, snapshot, null);
        } else if (snapshot.open()) {
            activePos = snapshot.pos();
            activeSessionId = snapshot.sessionId();
            lastRevision = snapshot.revision();
            pendingRevision = -1L;
            pendingSinceMs = 0L;
            lastSnapshot = snapshot;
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

    /** Prevents indefinite client waiting state if a server reply is rate-limited or dropped. */
    public static void onClientTick(Minecraft client) {
        if (pendingRevision < 0L) {
            return;
        }
        if (System.currentTimeMillis() - pendingSinceMs < PENDING_TIMEOUT_MS) {
            return;
        }
        pendingRevision = -1L;
        pendingSinceMs = 0L;
        if (client.screen instanceof GrandTableScreen screen && lastSnapshot != null) {
            present(screen, screen.game(), lastSnapshot, null);
        }
    }

    private static void present(GrandTableScreen screen, GrandLayout.Game game,
                                MinigameSnapshotPayload snapshot, Component error) {
        boolean awaiting = pendingRevision >= 0L && pendingRevision == snapshot.revision();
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
                error
        );
        GrandPresentation finalPresentation = awaiting
                ? new GrandPresentation(base.connection(), base.practice(), true, base.status(),
                        base.points(), base.tiles(), base.authorizedControls(), base.meter())
                : base;
        screen.present(finalPresentation);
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
    }
}
