package com.xshonsi.cobbleroyale.game.v3.boule;

import com.xshonsi.cobbleroyale.game.v3.core.MinigameHandler;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameSessionContext;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameControl;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3ActionLabel;
import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3Text;

/**
 * Authoritative handler for Boule · Nine Crowns (1–6 seats).
 */
public final class BouleHandler implements MinigameHandler {
    private static final int STAGING_TICKS = 200;
    private static final int RESULT_DISPLAY_TICKS = 100;
    private static final int MAX_HISTORY = 12;

    private String phase = MinigamePhase.LOBBY;
    private final Map<UUID, BouleRound.Zone> selections = new LinkedHashMap<>();
    private final ArrayDeque<Integer> history = new ArrayDeque<>(MAX_HISTORY);
    private BouleRound.Result lastResult;
    private long deadlineTick;

    @Override
    public MinigameId id() {
        return MinigameId.BOULE;
    }

    @Override
    public String phase() {
        return phase;
    }

    @Override
    public boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option) {
        return switch (actionId) {
            case "select_zone" -> selectZone(ctx, actorId, option);
            case "spin_now" -> spinNow(ctx, actorId);
            case "new_round" -> {
                if (!MinigamePhase.SHOWING.equals(phase)) {
                    yield false;
                }
                reset(ctx);
                yield true;
            }
            default -> throw new IllegalArgumentException("Unsupported boule action: " + actionId);
        };
    }

    private boolean selectZone(MinigameSessionContext ctx, UUID actorId, String option) {
        if (!MinigamePhase.LOBBY.equals(phase) && !MinigamePhase.STAGING.equals(phase)) {
            throw new IllegalArgumentException("Boule selections are closed");
        }
        BouleRound.Zone zone = BouleRound.Zone.parse(option);
        if (MinigamePhase.LOBBY.equals(phase)) {
            ctx.beginNewRound();
            lastResult = null;
        }
        selections.put(actorId, zone);
        if (ctx.seatedPlayers().size() <= 1 || selections.size() >= ctx.seatedPlayers().size()) {
            resolveSpin(ctx);
        } else {
            phase = MinigamePhase.STAGING;
            if (deadlineTick == 0L) {
                deadlineTick = ctx.currentTick() + STAGING_TICKS;
            }
            ctx.updateVisual(GrandVisualState.builder(MinigameId.BOULE.id())
                    .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                            ctx.revision(), 0L)
                    .state(GrandVisualState.STATE_STAGING, GrandVisualState.EVENT_STAGING_UPDATE)
                    .legacy(1, -1, selections.size(), STAGING_TICKS)
                    .putInt("selection_count", selections.size())
                    .build());
        }
        return true;
    }

    private boolean spinNow(MinigameSessionContext ctx, UUID actorId) {
        if (!MinigamePhase.STAGING.equals(phase) || !selections.containsKey(actorId)) {
            throw new IllegalArgumentException("Cannot spin Boule now");
        }
        resolveSpin(ctx);
        return true;
    }

    private void resolveSpin(MinigameSessionContext ctx) {
        selections.keySet().retainAll(ctx.seatedPlayers());
        if (selections.isEmpty()) {
            reset(ctx);
            return;
        }
        ctx.afterFunding(List.copyOf(selections.keySet()), () -> spinFunded(ctx));
    }

    private void spinFunded(MinigameSessionContext ctx) {
        lastResult = new BouleRound().spin(selections, ctx.rng());
        while (history.size() >= MAX_HISTORY) {
            history.removeLast();
        }
        history.addFirst(lastResult.landed().number());
        lastResult.outcomes().forEach((pid, out) -> {
            ctx.award(pid, out.roundPoints(), out.matched() ? (out.zone().straight() ? 9_000 : 2_000) : 0);
        });
        selections.clear();
        phase = MinigamePhase.SHOWING;
        deadlineTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
        BouleSector landed = lastResult.landed();
        ctx.updateVisual(GrandVisualState.builder(MinigameId.BOULE.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_WHEEL_SPIN)
                .legacy(3, landed.number(), landed.wheelIndex(), RESULT_DISPLAY_TICKS)
                .putInt("winning_sector", landed.number())
                .putInt("winning_index", landed.wheelIndex())
                .putInt("wheel_size", BouleSector.WHEEL_ORDER.size())
                .putString("wheel_order", BouleSector.WHEEL_ORDER_CSV)
                .putString("winning_color", landed.color().id())
                .build());
    }

    @Override
    public boolean onTick(MinigameSessionContext ctx) {
        if (MinigamePhase.STAGING.equals(phase) && ctx.currentTick() >= deadlineTick) {
            resolveSpin(ctx);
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
                resolveSpin(ctx);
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
                MinigameId.BOULE.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
    }

    @Override
    public MinigameProjection project(MinigameSessionContext ctx, UUID viewerId) {
        Map<String, String> pub = new LinkedHashMap<>();
        Map<String, String> priv = new LinkedHashMap<>();
        List<TableText> lines = new ArrayList<>();
        List<MinigameControl> controls = new ArrayList<>();

        priv.put("own_points", Integer.toString(ctx.sessionPoints(viewerId)));
        pub.put("wheel_order", BouleSector.WHEEL_ORDER_CSV);
        if (!history.isEmpty()) {
            pub.put("history", history.stream().map(Object::toString).collect(Collectors.joining(",")));
        }
        lines.add(v3Text("phase." + phase));

        if (MinigamePhase.STAGING.equals(phase)) {
            pub.put("selection_count", Integer.toString(selections.size()));
            BouleRound.Zone own = selections.get(viewerId);
            if (own != null) {
                priv.put("own_zone", own.id());
            }
        } else if (MinigamePhase.SHOWING.equals(phase) && lastResult != null) {
            BouleSector landed = lastResult.landed();
            pub.put("winning_sector", Integer.toString(landed.number()));
            pub.put("winning_index", Integer.toString(landed.wheelIndex()));
            pub.put("winning_color", landed.color().id());
            BouleRound.PlayerOutcome own = viewerId == null ? null : lastResult.outcomes().get(viewerId);
            int pts = own == null ? 0 : own.roundPoints();
            pub.put("round_points", Integer.toString(pts));
            if (own != null) {
                priv.put("own_zone", own.zone().id());
            }
            lines.add(v3Text("boule.result", Integer.toString(landed.number()), landed.color().id()));
            if (pts > 0) {
                lines.add(v3Text("points.round", Integer.toString(pts)));
            }
        }

        if (MinigamePhase.LOBBY.equals(phase) || MinigamePhase.STAGING.equals(phase)) {
            for (int n = 1; n <= 9; n++) {
                controls.add(MinigameControl.optionButton("select_zone", v3ActionLabel("select_zone"), "number:" + n));
            }
            for (String outside : List.of("red", "black", "odd", "even", "low", "high")) {
                controls.add(MinigameControl.optionButton("select_zone", v3ActionLabel("select_zone"),
                        "outside:" + outside));
            }
            if (MinigamePhase.STAGING.equals(phase) && selections.containsKey(viewerId)) {
                controls.add(MinigameControl.button("spin_now", v3ActionLabel("spin_now")));
            }
        } else if (MinigamePhase.SHOWING.equals(phase)) {
            controls.add(MinigameControl.button("new_round", v3ActionLabel("new_round")));
        }

        return new MinigameProjection(phase, pub, priv, List.of(), List.of(), lines, controls);
    }
}
