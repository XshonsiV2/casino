package com.xshonsi.cobbleroyale.game.v3.core;

import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;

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

    default long revision() {
        return 0L;
    }

    List<UUID> seatedPlayers();

    boolean isSeated(UUID playerId);

    String displayName(UUID playerId);

    int sessionPoints(UUID playerId);

    void addSessionPoints(UUID playerId, int delta);

    /** Confirms the actor's own entry in a game that deals to all occupied seats. */
    default boolean confirmGroupWager(UUID actor, List<UUID> participants, String mode) {
        return true;
    }

    /** Runs the game start after every participant has funded the current round. */
    default void afterFunding(List<UUID> participants, Runnable start) {
        start.run();
    }

    default boolean isFunded() {
        return false;
    }

    /** Gross return is in thousandths of the base stake, including any unused reserve. */
    default void award(UUID playerId, int practicePoints, int grossPermille) {
        if (practicePoints > 0) {
            addSessionPoints(playerId, practicePoints);
        }
    }

    void updateVisual(int visualPhase, int visualResult, int visualAux, int visualDuration);

    default void updateVisual(GrandVisualState state) {
        if (state != null) {
            updateVisual(state.visualPhase(), state.visualResult(), state.visualAux(), state.visualDuration());
        }
    }

    void sendNotice(UUID playerId, String key, String... args);

    void broadcastNotice(String key, String... args);
}
