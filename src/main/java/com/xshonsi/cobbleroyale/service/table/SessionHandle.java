package com.xshonsi.cobbleroyale.service.table;

import java.util.UUID;

/**
 * Shared server-side lifecycle handle implemented by both v2 {@link TableSession}
 * and v3 {@link MinigameSession} so {@link CasinoServer} enforces single-seat rules,
 * immediate disconnect cleanup, diagnostics, and recovery uniformly across all tables.
 */
interface SessionHandle {
    void stopWatching(UUID player);

    void onPlayerLeave(UUID playerId);

    boolean tryReleaseSeat(UUID playerId);

    boolean recoverIfStuck();

    void close();

    boolean isActiveForDiagnostics();

    boolean isStuckForDiagnostics();

    long snapshotsSent();
}
