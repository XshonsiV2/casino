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
 * Client-side session coordinator connecting V3 network payloads ({@link MinigameSnapshotPayload},
 * {@link MinigameNoticePayload}, {@link MinigameActionPayload}) to Codex's {@link GrandTableScreen}.
 * Enforces session/position/revision monotonicity and clears state cleanly on disconnect.
 */
public final class GrandClientBridge {
    private static BlockPos activePos;
    private static String activeSessionId = "";
    private static long lastRevision = -1L;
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
                && (activeSessionId.isEmpty() || activeSessionId.equals(snapshot.sessionId()));

        if (matchesOpen) {
            if (snapshot.revision() < lastRevision) {
                return; // Reject stale/out-of-order snapshot
            }
            activeSessionId = snapshot.sessionId();
            lastRevision = snapshot.revision();
            lastSnapshot = snapshot;
            present((GrandTableScreen) client.screen, layoutGame, snapshot, null);
        } else if (snapshot.open()) {
            activePos = snapshot.pos();
            activeSessionId = snapshot.sessionId();
            lastRevision = snapshot.revision();
            lastSnapshot = snapshot;
            GrandTableScreen screen = new GrandTableScreen(layoutGame, GrandClientBridge::onScreenClosed);
            present(screen, layoutGame, snapshot, null);
            client.setScreen(screen);
        }
    }

    public static void onNotice(Minecraft client, MinigameNoticePayload notice) {
        if (client.screen instanceof GrandTableScreen screen && notice.pos().equals(activePos)
                && lastSnapshot != null) {
            present(screen, screen.game(), lastSnapshot, notice.message().component());
        } else {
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

    private static void present(GrandTableScreen screen, GrandLayout.Game game,
                                MinigameSnapshotPayload snapshot, Component error) {
        GrandPresentation presentation = GrandPresentationAdapter.adapt(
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
                (actionId, option) -> sendAction(snapshot.pos(), snapshot.revision(), snapshot.gameId(), actionId, option),
                error
        );
        screen.present(presentation);
    }

    private static void sendAction(BlockPos pos, long revision, String gameId, String actionId, String option) {
        if (!ClientPlayNetworking.canSend(MinigameActionPayload.TYPE)) {
            return;
        }
        ClientPlayNetworking.send(new MinigameActionPayload(pos, revision, gameId, actionId, option));
    }

    private static void onScreenClosed() {
        if (activePos != null && lastSnapshot != null && lastRevision >= 0) {
            sendAction(activePos, lastRevision, lastSnapshot.gameId(), "close", "");
        }
        clearSession();
    }

    private static void clearSession() {
        activePos = null;
        activeSessionId = "";
        lastRevision = -1L;
        lastSnapshot = null;
    }
}
