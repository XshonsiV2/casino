package com.xshonsi.cobbleroyale.game.v3.mines;

import com.xshonsi.cobbleroyale.game.v3.core.MinigameHandler;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameSessionContext;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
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
 * Enforces strict five-boundary privacy:
 * - Server internal hazards BitSet is NEVER transmitted while playing.
 * - World {@link GrandVisualState} exposes ONLY 25-bit {@code revealed_safe_mask} while playing
 *   ({@code revealed_hazard_mask = 0}, {@code triggered_hazard_index = -1}).
 * - Cancellation or player departure resets all masks to 0 without leaking unrevealed hazards.
 * - Active participant private channel carries {@code own_active=true} and {@code own_last_revealed};
 *   spectators receive {@code own_active=false} and zero gameplay controls.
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
        ctx.afterFunding(List.of(actorId), () -> {
            activePlayer = actorId;
            round = new MinesRound(hazards, ctx.rng());
            phase = MinigamePhase.PLAYING;
            showingUntilTick = 0L;
            emitPlayingVisual(ctx, GrandVisualState.EVENT_ROUND_START);
        });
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
            emitPlayingVisual(ctx, GrandVisualState.EVENT_CELL_REVEAL);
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

    private void emitPlayingVisual(MinigameSessionContext ctx, String event) {
        ctx.updateVisual(GrandVisualState.builder(MinigameId.MINES.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(GrandVisualState.STATE_PLAYING, event)
                .legacy(1, round.safeRevealed(), round.hazardCount(), 0)
                .putInt("hazard_count", round.hazardCount())
                .putInt("safe_revealed", round.safeRevealed())
                .putInt("revealed_safe_mask", round.revealedSafeBitmask())
                .putInt("revealed_hazard_mask", 0)
                .putInt("last_revealed_index", round.lastRevealedIndex())
                .putInt("triggered_hazard_index", -1)
                .build());
    }

    private void conclude(MinigameSessionContext ctx) {
        int gross = round.lastOutcome() == MinesRound.Outcome.HAZARD ? 0
                : MinesRound.grossPermille(round.hazardCount(), round.safeRevealed());
        ctx.award(activePlayer, round.currentPoints(), gross);
        phase = MinigamePhase.SHOWING;
        showingUntilTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
        int code = round.lastOutcome() == MinesRound.Outcome.HAZARD ? 0 : 1;
        String outcomeId = round.lastOutcome() == null ? "finished" : round.lastOutcome().id();
        ctx.updateVisual(GrandVisualState.builder(MinigameId.MINES.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_SHOWDOWN)
                .legacy(3, code, round.safeRevealed(), RESULT_DISPLAY_TICKS)
                .putInt("hazard_count", round.hazardCount())
                .putInt("safe_revealed", round.safeRevealed())
                .putInt("revealed_safe_mask", round.revealedSafeBitmask())
                .putInt("revealed_hazard_mask", round.revealedHazardBitmask())
                .putInt("last_revealed_index", round.lastRevealedIndex())
                .putInt("triggered_hazard_index", round.triggeredHazardIndex())
                .putString("outcome", outcomeId)
                .build());
    }

    @Override
    public boolean onTick(MinigameSessionContext ctx) {
        if (MinigamePhase.SHOWING.equals(phase) && ctx.currentTick() >= showingUntilTick) {
            reset(ctx, false);
            return true;
        }
        return false;
    }

    @Override
    public boolean onPlayerLeave(MinigameSessionContext ctx, UUID playerId) {
        if (playerId != null && playerId.equals(activePlayer)) {
            boolean wasActive = MinigamePhase.PLAYING.equals(phase);
            reset(ctx, wasActive);
            return true;
        }
        return false;
    }

    @Override
    public boolean cancel(MinigameSessionContext ctx) {
        if (MinigamePhase.LOBBY.equals(phase) && round == null) {
            return false;
        }
        reset(ctx, true);
        return true;
    }

    private void reset(MinigameSessionContext ctx, boolean cancelled) {
        phase = MinigamePhase.LOBBY;
        activePlayer = null;
        round = null;
        showingUntilTick = 0L;
        ctx.clearRound();
        if (cancelled) {
            ctx.updateVisual(GrandVisualState.cancelled(
                    MinigameId.MINES.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
        } else {
            ctx.updateVisual(GrandVisualState.idle(
                    MinigameId.MINES.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
        }
    }

    @Override
    public MinigameProjection project(MinigameSessionContext ctx, UUID viewerId) {
        Map<String, String> pub = new LinkedHashMap<>();
        Map<String, String> priv = new LinkedHashMap<>();
        List<TableText> lines = new ArrayList<>();
        List<MinigameControl> controls = new ArrayList<>();

        boolean isActiveParticipant = viewerId != null && viewerId.equals(activePlayer);
        priv.put("own_points", Integer.toString(ctx.sessionPoints(viewerId)));
        priv.put("own_active", Boolean.toString(isActiveParticipant));
        pub.put("grid_size", Integer.toString(MinesRound.GRID_SIZE));
        lines.add(v3Text("phase." + phase));

        if (round != null) {
            pub.put("hazard_count", Integer.toString(round.hazardCount()));
            pub.put("board_mask", round.publicBoardMask());
            pub.put("safe_revealed", Integer.toString(round.safeRevealed()));
            pub.put("round_points", Integer.toString(round.currentPoints()));
            if (isActiveParticipant && round.lastRevealedIndex() >= 0) {
                priv.put("own_last_revealed", Integer.toString(round.lastRevealedIndex()));
            }
            if (round.lastOutcome() != null) {
                pub.put("outcome", round.lastOutcome().id());
            }
            if (round.finished() && round.triggeredHazardIndex() >= 0) {
                pub.put("triggered_hazard", Integer.toString(round.triggeredHazardIndex()));
            }
            lines.add(v3Text("mines.status", Integer.toString(round.safeRevealed()),
                    Integer.toString(round.hazardCount())));
            if (MinigamePhase.PLAYING.equals(phase)) {
                int remaining = MinesRound.CELL_COUNT - round.safeRevealed();
                lines.add(new TableText("casino.cobbleroyale.rules.mines_live",
                        Integer.toString(remaining - round.hazardCount()), Integer.toString(remaining),
                        Integer.toString(MinesRound.grossPermille(round.hazardCount(), round.safeRevealed() + 1))));
            }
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
        } else if (MinigamePhase.PLAYING.equals(phase) && isActiveParticipant) {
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
