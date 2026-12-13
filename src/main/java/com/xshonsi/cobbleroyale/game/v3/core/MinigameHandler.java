package com.xshonsi.cobbleroyale.game.v3.core;

import java.util.UUID;

/**
 * Pluggable server-side handler for a Grand minigame.
 * Composed into {@link com.xshonsi.cobbleroyale.service.table.MinigameSession} via {@link MinigameRegistry}
 * so no monolithic switch statement is ever required.
 */
public interface MinigameHandler {
    MinigameId id();

    String phase();

    /** Modes with synthetic opponents never participate in the CobbleDollars ledger. */
    default boolean practiceOnly() {
        return false;
    }

    /**
     * Validates and applies a player action.
     *
     * @return {@code true} if state changed and a revision bump + snapshot broadcast is needed.
     * @throws IllegalArgumentException if the action or option is malformed or illegal in current phase.
     */
    boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option);

    /**
     * Advances time-based transitions (countdowns, stepped reveals, rocket flight, AI turn delay, showing timeout).
     * Must be zero-work in {@link MinigamePhase#LOBBY}.
     *
     * @return {@code true} if state changed and a revision bump + snapshot broadcast is needed.
     */
    boolean onTick(MinigameSessionContext ctx);

    /**
     * Optional cadenced server-confirmed telemetry refresh (e.g. live Crash flight altitude) that
     * publishes updated public state to active viewers WITHOUT incrementing session revision,
     * preserving click responsiveness for interactive controls under network latency.
     *
     * @return {@code true} if viewers should receive a non-revision-bumping telemetry snapshot.
     */
    default boolean onTelemetryTick(MinigameSessionContext ctx) {
        return false;
    }

    /**
     * Handles a seated player leaving, disconnecting, or moving out of range.
     *
     * @return {@code true} if state changed.
     */
    boolean onPlayerLeave(MinigameSessionContext ctx, UUID playerId);

    /**
     * Cancels any active round cleanly without awarding points and returns to {@link MinigamePhase#LOBBY}.
     */
    boolean cancel(MinigameSessionContext ctx);

    /**
     * Projects authorized public and recipient-private state for {@code viewerId}.
     * Must NEVER expose hidden cards, hazards, raw bead counts, or future crash ticks.
     */
    MinigameProjection project(MinigameSessionContext ctx, UUID viewerId);
}
