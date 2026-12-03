package com.xshonsi.cobbleroyale.game.v3.core;

import com.xshonsi.cobbleroyale.game.common.RngService;

import java.util.List;
import java.util.UUID;

/**
 * Minecraft-independent server session facade passed to V3 minigame handlers.
 * Allows every game engine and handler to be unit-tested deterministically without Minecraft classes.
 */
public interface MinigameSessionContext {
    UUID sessionId();

    UUID roundId();

    UUID beginNewRound();

    void clearRound();

    RngService rng();

    long currentTick();

    List<UUID> seatedPlayers();

    boolean isSeated(UUID playerId);

    String displayName(UUID playerId);

    int sessionPoints(UUID playerId);

    void addSessionPoints(UUID playerId, int delta);

    void updateVisual(int visualPhase, int visualResult, int visualAux, int visualDuration);

    void sendNotice(UUID playerId, String key, String... args);

    void broadcastNotice(String key, String... args);
}
