package com.xshonsi.cobbleroyale.client.screen;

import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;

/**
 * Encapsulates client-to-server action dispatch and acknowledgment timeout tracking
 * for {@link CasinoTableScreen}.
 */
final class TableClientBridge {
    private static final int ACK_TIMEOUT_TICKS = 100;

    private int pendingTicks;
    private long pendingRevision;

    boolean isPending() {
        return pendingTicks > 0;
    }

    boolean send(BlockPos pos, long revision, String actionId, String wagerValue, String option) {
        if (!ClientPlayNetworking.canSend(TableAction.TYPE)) {
            return false;
        }
        ClientPlayNetworking.send(new TableAction(pos, revision, actionId, wagerValue, option));
        pendingTicks = ACK_TIMEOUT_TICKS;
        pendingRevision = revision;
        return true;
    }

    void sendClose(BlockPos pos, long revision) {
        if (ClientPlayNetworking.canSend(TableAction.TYPE)) {
            ClientPlayNetworking.send(new TableAction(pos, revision, "close", "", ""));
        }
    }

    boolean acknowledge(TableSnapshot incoming) {
        if (pendingTicks > 0 && (incoming.open() || incoming.revision() > pendingRevision)) {
            pendingTicks = 0;
            return true;
        }
        return false;
    }

    void clearPending() {
        pendingTicks = 0;
    }

    /** Returns true when a pending request has timed out. */
    boolean tick() {
        return pendingTicks > 0 && --pendingTicks == 0;
    }
}
