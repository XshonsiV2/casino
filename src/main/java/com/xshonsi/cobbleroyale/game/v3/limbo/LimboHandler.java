package com.xshonsi.cobbleroyale.game.v3.limbo;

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
 * Authoritative handler for Limbo · Astral Observatory.
 */
public final class LimboHandler implements MinigameHandler {
    private static final int RESULT_DISPLAY_TICKS = 100;

    private String phase = MinigamePhase.LOBBY;
    private UUID activePlayer;
    private LimboRound.Result lastResult;
    private long showingUntilTick;

    @Override
    public MinigameId id() {
        return MinigameId.LIMBO;
    }

    @Override
    public String phase() {
        return phase;
    }

    @Override
    public boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option) {
        if ("new_round".equals(actionId)) {
            if (!MinigamePhase.SHOWING.equals(phase)) {
                return false;
            }
            reset(ctx);
            return true;
        }
        if (!"launch".equals(actionId)) {
            throw new IllegalArgumentException("Unsupported limbo action: " + actionId);
        }
        if (!MinigamePhase.LOBBY.equals(phase) && !MinigamePhase.SHOWING.equals(phase)) {
            throw new IllegalArgumentException("Cannot launch Limbo in phase: " + phase);
        }
        int targetBasis = LimboRound.parseTargetBasis(option);
        ctx.beginNewRound();
        ctx.afterFunding(List.of(actorId), () -> {
            activePlayer = actorId;
            lastResult = new LimboRound().launch(targetBasis, ctx.rng());
            ctx.award(actorId, lastResult.roundPoints(), lastResult.hit() ? LimboRound.grossPermille(targetBasis) : 0);
            phase = MinigamePhase.SHOWING;
            showingUntilTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
            int clampedResult = Math.clamp(lastResult.resultBasis(), 100, 10_000);
            int normPermille = (int) Math.round(1000.0 * Math.log(clampedResult / 100.0) / Math.log(100.0));
            ctx.updateVisual(GrandVisualState.builder(MinigameId.LIMBO.id())
                    .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                            ctx.revision(), 0L)
                    .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_LIMBO_RESULT)
                    .legacy(3, lastResult.resultBasis(), lastResult.hit() ? 1 : 0, RESULT_DISPLAY_TICKS)
                    .putInt("target_basis", lastResult.targetBasis())
                    .putInt("result_basis", lastResult.resultBasis())
                    .putInt("hit", lastResult.hit() ? 1 : 0)
                    .putInt("normalized_permille", Math.clamp(normPermille, 0, 1000))
                    .putString("outcome", lastResult.hit() ? "hit" : "miss")
                    .build());
        });
        return true;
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
        if (MinigamePhase.LOBBY.equals(phase) && lastResult == null) {
            return false;
        }
        reset(ctx);
        return true;
    }

    private void reset(MinigameSessionContext ctx) {
        phase = MinigamePhase.LOBBY;
        activePlayer = null;
        lastResult = null;
        showingUntilTick = 0L;
        ctx.clearRound();
        ctx.updateVisual(GrandVisualState.idle(
                MinigameId.LIMBO.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
    }

    @Override
    public MinigameProjection project(MinigameSessionContext ctx, UUID viewerId) {
        Map<String, String> pub = new LinkedHashMap<>();
        Map<String, String> priv = new LinkedHashMap<>();
        List<TableText> lines = new ArrayList<>();
        List<MinigameControl> controls = new ArrayList<>();

        priv.put("own_points", Integer.toString(ctx.sessionPoints(viewerId)));
        lines.add(v3Text("phase." + phase));

        if (MinigamePhase.SHOWING.equals(phase) && lastResult != null) {
            pub.put("target_basis", Integer.toString(lastResult.targetBasis()));
            pub.put("result_basis", Integer.toString(lastResult.resultBasis()));
            pub.put("outcome", lastResult.hit() ? "hit" : "miss");
            pub.put("round_points", Integer.toString(lastResult.roundPoints()));
            lines.add(v3Text("limbo.result",
                    LimboRound.formatBasis(lastResult.targetBasis()),
                    LimboRound.formatBasis(lastResult.resultBasis()),
                    lastResult.hit() ? "hit" : "miss"));
            if (lastResult.roundPoints() > 0) {
                lines.add(v3Text("points.round", Integer.toString(lastResult.roundPoints())));
            }
        }

        if (MinigamePhase.LOBBY.equals(phase) || MinigamePhase.SHOWING.equals(phase)) {
            controls.add(MinigameControl.integerInput("launch", v3ActionLabel("launch"), "105-10000"));
            if (MinigamePhase.SHOWING.equals(phase)) {
                controls.add(MinigameControl.button("new_round", v3ActionLabel("new_round")));
            }
        }

        return new MinigameProjection(phase, pub, priv, List.of(), List.of(), lines, controls);
    }
}
