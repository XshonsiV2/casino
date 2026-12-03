package com.xshonsi.cobbleroyale.game.v3.mines;

import com.xshonsi.cobbleroyale.game.v3.core.MinigameHandler;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameSessionContext;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameControl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3ActionLabel;
import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3Text;

/**
 * Authoritative handler for Mines · Emerald Vault.
 * Strictly suppresses all hazard positions from snapshots until round completion.
 */
public final class MinesHandler implements MinigameHandler {
    private static final int RESULT_DISPLAY_TICKS = 100;

    private String phase = MinigamePhase.LOBBY;
    private UUID activePlayer;
    private MinesRound round;
    private long showingUntilTick;

    @Override
    public MinigameId id() {
        return MinigameId.MINES;
    }

    @Override
    public String phase() {
        return phase;
    }

    @Override
    public boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option) {
        return switch (actionId) {
            case "start_round", "new_round" -> startRound(ctx, actorId, option);
            case "reveal" -> revealCell(ctx, actorId, option);
            case "finish_round" -> finishRound(ctx, actorId);
            default -> throw new IllegalArgumentException("Unsupported mines action: " + actionId);
        };
    }

    private boolean startRound(MinigameSessionContext ctx, UUID actorId, String option) {
        if (MinigamePhase.PLAYING.equals(phase)) {
            throw new IllegalArgumentException("Mines round already active");
        }
        int hazards = MinesRound.parseHazardCount(option);
        ctx.beginNewRound();
        activePlayer = actorId;
        round = new MinesRound(hazards, ctx.rng());
        phase = MinigamePhase.PLAYING;
        showingUntilTick = 0L;
        ctx.updateVisual(1, 0, hazards, 0);
        return true;
    }

    private boolean revealCell(MinigameSessionContext ctx, UUID actorId, String option) {
        if (!MinigamePhase.PLAYING.equals(phase) || round == null || !actorId.equals(activePlayer)) {
            throw new IllegalArgumentException("Mines reveal unavailable");
        }
        int idx = MinesRound.parseCellIndex(option);
        round.reveal(idx);
        if (round.finished()) {
            conclude(ctx);
        } else {
            ctx.updateVisual(1, round.safeRevealed(), round.hazardCount(), 0);
        }
        return true;
    }

    private boolean finishRound(MinigameSessionContext ctx, UUID actorId) {
        if (!MinigamePhase.PLAYING.equals(phase) || round == null || !actorId.equals(activePlayer)) {
            throw new IllegalArgumentException("Mines finish unavailable");
        }
        round.finishVoluntarily();
        conclude(ctx);
        return true;
    }

    private void conclude(MinigameSessionContext ctx) {
        if (round.currentPoints() > 0 && activePlayer != null) {
            ctx.addSessionPoints(activePlayer, round.currentPoints());
        }
        phase = MinigamePhase.SHOWING;
        showingUntilTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
        int code = round.lastOutcome() == MinesRound.Outcome.HAZARD ? 0 : 1;
        ctx.updateVisual(3, code, round.safeRevealed(), RESULT_DISPLAY_TICKS);
    }

    @Override
    public boolean onTick(MinigameSessionContext ctx) {
        if (MinigamePhase.SHOWING.equals(phase) && ctx.currentTick() >= showingUntilTick) {
            reset(ctx);
            return true;
        }
        return false;
    }

    @Override
    public boolean onPlayerLeave(MinigameSessionContext ctx, UUID playerId) {
        if (playerId != null && playerId.equals(activePlayer)) {
            reset(ctx);
            return true;
        }
        return false;
    }

    @Override
    public boolean cancel(MinigameSessionContext ctx) {
        if (MinigamePhase.LOBBY.equals(phase) && round == null) {
            return false;
        }
        reset(ctx);
        return true;
    }

    private void reset(MinigameSessionContext ctx) {
        phase = MinigamePhase.LOBBY;
        activePlayer = null;
        round = null;
        showingUntilTick = 0L;
        ctx.clearRound();
        ctx.updateVisual(0, -1, 0, 0);
    }

    @Override
    public MinigameProjection project(MinigameSessionContext ctx, UUID viewerId) {
        Map<String, String> pub = new LinkedHashMap<>();
        Map<String, String> priv = new LinkedHashMap<>();
        List<TableText> lines = new ArrayList<>();
        List<MinigameControl> controls = new ArrayList<>();

        priv.put("own_points", Integer.toString(ctx.sessionPoints(viewerId)));
        pub.put("grid_size", Integer.toString(MinesRound.GRID_SIZE));
        lines.add(v3Text("phase." + phase));

        if (round != null) {
            pub.put("hazard_count", Integer.toString(round.hazardCount()));
            pub.put("board_mask", round.publicBoardMask());
            pub.put("safe_revealed", Integer.toString(round.safeRevealed()));
            pub.put("round_points", Integer.toString(round.currentPoints()));
            if (round.lastOutcome() != null) {
                pub.put("outcome", round.lastOutcome().id());
            }
            lines.add(v3Text("mines.status", Integer.toString(round.safeRevealed()),
                    Integer.toString(round.hazardCount())));
            if (MinigamePhase.SHOWING.equals(phase)) {
                lines.add(v3Text("mines.result",
                        round.lastOutcome() == null ? "finished" : round.lastOutcome().id(),
                        Integer.toString(round.currentPoints())));
            }
        }

        if (MinigamePhase.LOBBY.equals(phase)) {
            controls.add(MinigameControl.optionButton("start_round", v3ActionLabel("start_round"), "3"));
            controls.add(MinigameControl.optionButton("start_round", v3ActionLabel("start_round"), "5"));
            controls.add(MinigameControl.optionButton("start_round", v3ActionLabel("start_round"), "7"));
        } else if (MinigamePhase.PLAYING.equals(phase) && viewerId != null && viewerId.equals(activePlayer)) {
            controls.add(MinigameControl.integerInput("reveal", v3ActionLabel("reveal"), "0-24"));
            if (round != null && round.safeRevealed() >= 1) {
                controls.add(MinigameControl.button("finish_round", v3ActionLabel("finish_round")));
            }
            controls.add(MinigameControl.button("cancel", v3ActionLabel("cancel")));
        } else if (MinigamePhase.SHOWING.equals(phase)) {
            controls.add(MinigameControl.optionButton("new_round", v3ActionLabel("new_round"), "5"));
        }

        return new MinigameProjection(phase, pub, priv, List.of(), List.of(), lines, controls);
    }
}
