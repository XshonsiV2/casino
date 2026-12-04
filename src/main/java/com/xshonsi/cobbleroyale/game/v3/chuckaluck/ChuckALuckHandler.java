package com.xshonsi.cobbleroyale.game.v3.chuckaluck;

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
 * Authoritative handler for Chuck-a-Luck · Golden Cage (1–4 seats).
 */
public final class ChuckALuckHandler implements MinigameHandler {
    private static final int STAGING_TICKS = 200;
    private static final int RESULT_DISPLAY_TICKS = 100;

    private String phase = MinigamePhase.LOBBY;
    private final Map<UUID, Integer> selections = new LinkedHashMap<>();
    private ChuckALuckRound.Result lastResult;
    private long deadlineTick;

    @Override
    public MinigameId id() {
        return MinigameId.CHUCK_A_LUCK;
    }

    @Override
    public String phase() {
        return phase;
    }

    @Override
    public boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option) {
        return switch (actionId) {
            case "select_number" -> selectNumber(ctx, actorId, option);
            case "roll_now" -> rollNow(ctx, actorId);
            case "new_round" -> {
                if (!MinigamePhase.SHOWING.equals(phase)) {
                    yield false;
                }
                reset(ctx);
                yield true;
            }
            default -> throw new IllegalArgumentException("Unsupported chuck_a_luck action: " + actionId);
        };
    }

    private boolean selectNumber(MinigameSessionContext ctx, UUID actorId, String option) {
        if (!MinigamePhase.LOBBY.equals(phase) && !MinigamePhase.STAGING.equals(phase)) {
            throw new IllegalArgumentException("Selections are closed");
        }
        int face = ChuckALuckRound.parseFace(option);
        if (MinigamePhase.LOBBY.equals(phase)) {
            ctx.beginNewRound();
            lastResult = null;
        }
        selections.put(actorId, face);
        if (ctx.seatedPlayers().size() <= 1 || selections.size() >= ctx.seatedPlayers().size()) {
            resolveRoll(ctx);
        } else {
            phase = MinigamePhase.STAGING;
            if (deadlineTick == 0L) {
                deadlineTick = ctx.currentTick() + STAGING_TICKS;
            }
            ctx.updateVisual(GrandVisualState.builder(MinigameId.CHUCK_A_LUCK.id())
                    .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                            ctx.revision(), 0L)
                    .state(GrandVisualState.STATE_STAGING, GrandVisualState.EVENT_STAGING_UPDATE)
                    .legacy(1, -1, selections.size(), STAGING_TICKS)
                    .putInt("selection_count", selections.size())
                    .build());
        }
        return true;
    }

    private boolean rollNow(MinigameSessionContext ctx, UUID actorId) {
        if (!MinigamePhase.STAGING.equals(phase) || !selections.containsKey(actorId)) {
            throw new IllegalArgumentException("Cannot roll now");
        }
        resolveRoll(ctx);
        return true;
    }

    private void resolveRoll(MinigameSessionContext ctx) {
        selections.keySet().retainAll(ctx.seatedPlayers());
        if (selections.isEmpty()) {
            reset(ctx);
            return;
        }
        ctx.afterFunding(List.copyOf(selections.keySet()), () -> rollFunded(ctx));
    }

    private void rollFunded(MinigameSessionContext ctx) {
        ChuckALuckRound round = new ChuckALuckRound();
        lastResult = round.roll(selections, ctx.rng());
        lastResult.outcomes().forEach((pid, out) -> {
            ctx.award(pid, out.roundPoints(), out.matches() == 0 ? 0 : (out.matches() + 1) * 1_000);
        });
        selections.clear();
        phase = MinigamePhase.SHOWING;
        deadlineTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
        ctx.updateVisual(GrandVisualState.builder(MinigameId.CHUCK_A_LUCK.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_DICE_ROLL)
                .legacy(3, lastResult.packedDice(), 0, RESULT_DISPLAY_TICKS)
                .putInt("die_1", lastResult.die1())
                .putInt("die_2", lastResult.die2())
                .putInt("die_3", lastResult.die3())
                .putInt("packed_dice", lastResult.packedDice())
                .putString("dice", lastResult.die1() + "," + lastResult.die2() + "," + lastResult.die3())
                .build());
    }

    @Override
    public boolean onTick(MinigameSessionContext ctx) {
        if (MinigamePhase.STAGING.equals(phase) && ctx.currentTick() >= deadlineTick) {
            resolveRoll(ctx);
            return true;
        }
        if (MinigamePhase.SHOWING.equals(phase) && ctx.currentTick() >= deadlineTick) {
            reset(ctx);
            return true;
        }
        return false;
    }

    @Override
    public boolean onPlayerLeave(MinigameSessionContext ctx, UUID playerId) {
        boolean removed = selections.remove(playerId) != null;
        if (MinigamePhase.STAGING.equals(phase)) {
            if (selections.isEmpty()) {
                reset(ctx);
                return true;
            }
            if (!ctx.seatedPlayers().isEmpty() && selections.size() >= ctx.seatedPlayers().size()) {
                resolveRoll(ctx);
                return true;
            }
        }
        return removed;
    }

    @Override
    public boolean cancel(MinigameSessionContext ctx) {
        if (MinigamePhase.LOBBY.equals(phase) && selections.isEmpty() && lastResult == null) {
            return false;
        }
        reset(ctx);
        return true;
    }

    private void reset(MinigameSessionContext ctx) {
        phase = MinigamePhase.LOBBY;
        selections.clear();
        lastResult = null;
        deadlineTick = 0L;
        ctx.clearRound();
        ctx.updateVisual(GrandVisualState.idle(
                MinigameId.CHUCK_A_LUCK.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
    }

    @Override
    public MinigameProjection project(MinigameSessionContext ctx, UUID viewerId) {
        Map<String, String> pub = new LinkedHashMap<>();
        Map<String, String> priv = new LinkedHashMap<>();
        List<TableText> lines = new ArrayList<>();
        List<MinigameControl> controls = new ArrayList<>();

        priv.put("own_points", Integer.toString(ctx.sessionPoints(viewerId)));
        lines.add(v3Text("phase." + phase));

        if (MinigamePhase.STAGING.equals(phase)) {
            pub.put("selection_count", Integer.toString(selections.size()));
            Integer ownFace = selections.get(viewerId);
            if (ownFace != null) {
                priv.put("own_selection", Integer.toString(ownFace));
            }
        } else if (MinigamePhase.SHOWING.equals(phase) && lastResult != null) {
            pub.put("dice", lastResult.die1() + "," + lastResult.die2() + "," + lastResult.die3());
            ChuckALuckRound.PlayerOutcome own = viewerId == null ? null : lastResult.outcomes().get(viewerId);
            int matches = own == null ? 0 : own.matches();
            int pts = own == null ? 0 : own.roundPoints();
            pub.put("outcome", "matches_" + matches);
            pub.put("round_points", Integer.toString(pts));
            if (own != null) {
                priv.put("own_selection", Integer.toString(own.selectedFace()));
                priv.put("own_matches", Integer.toString(own.matches()));
            }
            lines.add(v3Text("chuck_a_luck.result",
                    Integer.toString(lastResult.die1()),
                    Integer.toString(lastResult.die2()),
                    Integer.toString(lastResult.die3()),
                    Integer.toString(matches)));
            if (pts > 0) {
                lines.add(v3Text("points.round", Integer.toString(pts)));
            }
        }

        if (MinigamePhase.LOBBY.equals(phase) || MinigamePhase.STAGING.equals(phase)) {
            for (int face = 1; face <= 6; face++) {
                controls.add(MinigameControl.optionButton("select_number", v3ActionLabel("select_number"),
                        Integer.toString(face)));
            }
            if (MinigamePhase.STAGING.equals(phase) && selections.containsKey(viewerId)) {
                controls.add(MinigameControl.button("roll_now", v3ActionLabel("roll_now")));
            }
        } else if (MinigamePhase.SHOWING.equals(phase)) {
            controls.add(MinigameControl.button("new_round", v3ActionLabel("new_round")));
        }

        return new MinigameProjection(phase, pub, priv, List.of(), List.of(), lines, controls);
    }
}
