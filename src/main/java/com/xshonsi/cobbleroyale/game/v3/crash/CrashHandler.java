package com.xshonsi.cobbleroyale.game.v3.crash;

import com.xshonsi.cobbleroyale.game.v3.core.MinigameHandler;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameSessionContext;
import com.xshonsi.cobbleroyale.game.v3.limbo.LimboRound;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameControl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3ActionLabel;
import static com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection.v3Text;

/**
 * Authoritative handler for Crash · Royale Launch (1–6 riders).
 * Structural state transitions bump session revision only on launch, manual stop, and crash/completion.
 * During active flight, {@link #onTelemetryTick} publishes cadenced server-confirmed altitude checkpoints
 * (every {@value #TELEMETRY_INTERVAL_TICKS} ticks = 10 Hz) without bumping revision, guaranteeing live
 * ascending visuals with zero client-side future speculation and zero stale-revision stop rejections.
 */
public final class CrashHandler implements MinigameHandler {
    private static final int STAGING_TICKS = 160;
    private static final int RESULT_DISPLAY_TICKS = 100;
    public static final int TELEMETRY_INTERVAL_TICKS = 2;

    private String phase = MinigamePhase.LOBBY;
    private final Set<UUID> boarded = new LinkedHashSet<>();
    private CrashRound round;
    private long deadlineTick;
    private long lastTelemetryTick = Long.MIN_VALUE;

    @Override
    public MinigameId id() {
        return MinigameId.CRASH;
    }

    @Override
    public String phase() {
        return phase;
    }

    @Override
    public boolean onAction(MinigameSessionContext ctx, UUID actorId, String actionId, String option) {
        return switch (actionId) {
            case "board" -> board(ctx, actorId);
            case "launch_now" -> launchNow(ctx, actorId);
            case "stop" -> stop(ctx, actorId);
            case "new_round" -> {
                if (!MinigamePhase.SHOWING.equals(phase)) {
                    yield false;
                }
                reset(ctx);
                yield true;
            }
            default -> throw new IllegalArgumentException("Unsupported crash action: " + actionId);
        };
    }

    private boolean board(MinigameSessionContext ctx, UUID actorId) {
        if (!MinigamePhase.LOBBY.equals(phase) && !MinigamePhase.STAGING.equals(phase)) {
            throw new IllegalArgumentException("Boarding is closed during flight");
        }
        if (MinigamePhase.LOBBY.equals(phase)) {
            ctx.beginNewRound();
            round = null;
        }
        boarded.add(actorId);
        if (ctx.seatedPlayers().size() <= 1 || boarded.size() >= ctx.seatedPlayers().size()) {
            beginFlight(ctx);
        } else {
            phase = MinigamePhase.STAGING;
            if (deadlineTick == 0L) {
                deadlineTick = ctx.currentTick() + STAGING_TICKS;
            }
            ctx.updateVisual(GrandVisualState.builder(MinigameId.CRASH.id())
                    .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                            ctx.revision(), 0L)
                    .state(GrandVisualState.STATE_STAGING, GrandVisualState.EVENT_STAGING_UPDATE)
                    .legacy(1, -1, boarded.size(), STAGING_TICKS)
                    .putInt("boarded_count", boarded.size())
                    .build());
        }
        return true;
    }

    private boolean launchNow(MinigameSessionContext ctx, UUID actorId) {
        if (!MinigamePhase.STAGING.equals(phase) || !boarded.contains(actorId)) {
            throw new IllegalArgumentException("Cannot launch now");
        }
        beginFlight(ctx);
        return true;
    }

    private void beginFlight(MinigameSessionContext ctx) {
        boarded.retainAll(ctx.seatedPlayers());
        if (boarded.isEmpty()) {
            reset(ctx);
            return;
        }
        ctx.afterFunding(List.copyOf(boarded), () -> launchFunded(ctx));
    }

    private void launchFunded(MinigameSessionContext ctx) {
        round = new CrashRound(List.copyOf(boarded), ctx.currentTick(), ctx.rng());
        boarded.clear();
        phase = MinigamePhase.PLAYING;
        deadlineTick = 0L;
        lastTelemetryTick = ctx.currentTick();
        // Visual phase 2 = flying; NEVER send hidden crash point!
        ctx.updateVisual(GrandVisualState.builder(MinigameId.CRASH.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_FLIGHT_START)
                .legacy(2, 100, round.riders().size(), CrashRound.MAX_CRASH_TICKS)
                .ticks(0)
                .putInt("max_ticks", CrashRound.MAX_CRASH_TICKS)
                .putInt("elapsed_ticks", 0)
                .putInt("current_altitude_basis", 100)
                .putInt("active_riders", round.riders().size())
                .putInt("ejected_riders", 0)
                .build());
    }

    private boolean stop(MinigameSessionContext ctx, UUID actorId) {
        if (!MinigamePhase.PLAYING.equals(phase) || round == null) {
            throw new IllegalArgumentException("No active flight to stop");
        }
        boolean stopped = round.manualStop(actorId, ctx.currentTick());
        if (stopped) {
            CrashRound.RiderState st = round.riderState(actorId);
            ctx.award(actorId, st.roundPoints(), CrashRound.grossPermilleAtElapsed(
                    round.elapsedTicks(st.stoppedTick())));
        }
        if (round.finished()) {
            conclude(ctx);
        } else if (stopped) {
            int ejected = (int) round.riders().values().stream().filter(CrashRound.RiderState::stopped).count();
            int active = round.riders().size() - ejected;
            int elapsed = round.elapsedTicks(ctx.currentTick());
            int curAlt = round.currentAltitudeBasis(ctx.currentTick());
            lastTelemetryTick = ctx.currentTick();
            ctx.updateVisual(GrandVisualState.builder(MinigameId.CRASH.id())
                    .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                            ctx.revision(), 0L)
                    .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_RIDER_STOP)
                    .legacy(2, curAlt, active, CrashRound.MAX_CRASH_TICKS)
                    .ticks(elapsed)
                    .putInt("max_ticks", CrashRound.MAX_CRASH_TICKS)
                    .putInt("elapsed_ticks", elapsed)
                    .putInt("current_altitude_basis", curAlt)
                    .putInt("active_riders", active)
                    .putInt("ejected_riders", ejected)
                    .build());
        }
        return true;
    }

    private void conclude(MinigameSessionContext ctx) {
        phase = MinigamePhase.SHOWING;
        deadlineTick = ctx.currentTick() + RESULT_DISPLAY_TICKS;
        lastTelemetryTick = Long.MIN_VALUE;
        int crashAlt = round.revealedCrashAltitudeBasis() == null ? 100 : round.revealedCrashAltitudeBasis();
        int crashElapsed = round.revealedCrashTick() == null ? 0
                : (int) Math.clamp(round.revealedCrashTick() - round.startTick(), 0L, CrashRound.MAX_CRASH_TICKS);
        int ejected = (int) round.riders().values().stream().filter(CrashRound.RiderState::stopped).count();
        int active = round.riders().size() - ejected;
        String reason = round.finishReason() == null ? "crashed" : round.finishReason();
        int finalAlt = round.currentAltitudeBasis(ctx.currentTick());
        ctx.updateVisual(GrandVisualState.builder(MinigameId.CRASH.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_FLIGHT_END)
                .legacy(3, finalAlt, "all_ejected".equals(reason) ? 1 : 0, RESULT_DISPLAY_TICKS)
                .putInt("crash_altitude_basis", crashAlt)
                .putInt("current_altitude_basis", finalAlt)
                .putInt("elapsed_ticks", round.elapsedTicks(ctx.currentTick()))
                .putInt("crash_tick", crashElapsed)
                .putInt("active_riders", active)
                .putInt("ejected_riders", ejected)
                .putString("finish_reason", reason)
                .build());
    }

    @Override
    public boolean onTick(MinigameSessionContext ctx) {
        if (MinigamePhase.STAGING.equals(phase) && ctx.currentTick() >= deadlineTick) {
            beginFlight(ctx);
            return true;
        }
        if (MinigamePhase.PLAYING.equals(phase) && round != null) {
            if (round.tick(ctx.currentTick())) {
                conclude(ctx);
                return true;
            }
            return false; // Structural revision remains stable during flight; telemetry refreshes via onTelemetryTick
        }
        if (MinigamePhase.SHOWING.equals(phase) && ctx.currentTick() >= deadlineTick) {
            reset(ctx);
            return true;
        }
        return false;
    }

    @Override
    public boolean onTelemetryTick(MinigameSessionContext ctx) {
        if (!MinigamePhase.PLAYING.equals(phase) || round == null || round.finished()) {
            return false;
        }
        long now = ctx.currentTick();
        if (lastTelemetryTick != Long.MIN_VALUE && now - lastTelemetryTick < TELEMETRY_INTERVAL_TICKS) {
            return false;
        }
        lastTelemetryTick = now;
        int elapsed = round.elapsedTicks(now);
        int curAlt = round.currentAltitudeBasis(now);
        int ejected = (int) round.riders().values().stream().filter(CrashRound.RiderState::stopped).count();
        int active = round.riders().size() - ejected;
        ctx.updateVisual(GrandVisualState.builder(MinigameId.CRASH.id())
                .session(ctx.sessionId().toString(), ctx.roundId() == null ? "" : ctx.roundId().toString(),
                        ctx.revision(), 0L)
                .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_FLIGHT_TICK)
                .legacy(2, curAlt, active, CrashRound.MAX_CRASH_TICKS)
                .ticks(elapsed)
                .putInt("max_ticks", CrashRound.MAX_CRASH_TICKS)
                .putInt("elapsed_ticks", elapsed)
                .putInt("current_altitude_basis", curAlt)
                .putInt("active_riders", active)
                .putInt("ejected_riders", ejected)
                .build());
        return true;
    }

    @Override
    public boolean onPlayerLeave(MinigameSessionContext ctx, UUID playerId) {
        if (MinigamePhase.STAGING.equals(phase)) {
            boolean removed = boarded.remove(playerId);
            if (boarded.isEmpty()) {
                reset(ctx);
                return true;
            }
            if (!ctx.seatedPlayers().isEmpty() && boarded.size() >= ctx.seatedPlayers().size()) {
                beginFlight(ctx);
                return true;
            }
            return removed;
        }
        // During flight: disconnected rider does NOT auto-cashout; remains un-stopped (scores 0 on crash).
        return false;
    }

    @Override
    public boolean cancel(MinigameSessionContext ctx) {
        if (MinigamePhase.LOBBY.equals(phase) && boarded.isEmpty() && round == null) {
            return false;
        }
        reset(ctx);
        return true;
    }

    private void reset(MinigameSessionContext ctx) {
        phase = MinigamePhase.LOBBY;
        boarded.clear();
        round = null;
        deadlineTick = 0L;
        lastTelemetryTick = Long.MIN_VALUE;
        ctx.clearRound();
        ctx.updateVisual(GrandVisualState.idle(
                MinigameId.CRASH.id(), ctx.sessionId().toString(), ctx.revision(), 0L));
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
            pub.put("boarded_count", Integer.toString(boarded.size()));
            priv.put("own_boarded", Boolean.toString(boarded.contains(viewerId)));
        } else if (round != null) {
            long now = ctx.currentTick();
            int elapsed = round.elapsedTicks(now);
            int curAlt = round.currentAltitudeBasis(now);
            int ejected = (int) round.riders().values().stream().filter(CrashRound.RiderState::stopped).count();
            int active = round.riders().size() - ejected;
            pub.put("start_tick", Long.toString(round.startTick()));
            pub.put("server_tick", Long.toString(now));
            pub.put("elapsed_ticks", Integer.toString(elapsed));
            pub.put("current_altitude_basis", Integer.toString(curAlt));
            pub.put("payout_permille", Integer.toString(CrashRound.grossPermilleAtElapsed(elapsed)));
            lines.add(new TableText("casino.cobbleroyale.rules.crash_live", Integer.toString(elapsed),
                    Integer.toString(CrashRound.survivingRolls(elapsed)),
                    Integer.toString(CrashRound.grossPermilleAtElapsed(elapsed))));
            pub.put("max_ticks", Integer.toString(CrashRound.MAX_CRASH_TICKS));
            pub.put("active_riders", Integer.toString(active));
            pub.put("ejected_riders", Integer.toString(ejected));
            pub.put("telemetry_event", round.finished() ? GrandVisualState.EVENT_FLIGHT_END
                    : (elapsed > 0L ? GrandVisualState.EVENT_FLIGHT_TICK : GrandVisualState.EVENT_FLIGHT_START));

            CrashRound.RiderState own = round.riderState(viewerId);
            priv.put("own_boarded", Boolean.toString(own != null));
            if (own != null && own.stopped()) {
                priv.put("own_stopped_altitude", Integer.toString(own.stoppedAltitudeBasis()));
                int stoppedElapsed = (int) Math.clamp(own.stoppedTick() - round.startTick(), 0L, CrashRound.MAX_CRASH_TICKS);
                priv.put("own_payout_permille", Integer.toString(CrashRound.grossPermilleAtElapsed(stoppedElapsed)));
                priv.put("own_round_points", Integer.toString(own.roundPoints()));
            }
            lines.add(v3Text("crash.status", LimboRound.formatBasis(curAlt),
                    Integer.toString(elapsed)));

            if (round.finished()) {
                pub.put("crash_tick", Long.toString(round.revealedCrashTick()));
                pub.put("crash_altitude_basis", Integer.toString(round.revealedCrashAltitudeBasis()));
                pub.put("outcome", round.finishReason());
                lines.add(v3Text("crash.result", LimboRound.formatBasis(curAlt)));
                if (own != null && own.roundPoints() > 0) {
                    lines.add(v3Text("points.round", Integer.toString(own.roundPoints())));
                }
            }
        }

        if (MinigamePhase.LOBBY.equals(phase) || MinigamePhase.STAGING.equals(phase)) {
            if (!boarded.contains(viewerId)) {
                controls.add(MinigameControl.button("board", v3ActionLabel("board")));
            }
            if (MinigamePhase.STAGING.equals(phase) && boarded.contains(viewerId)) {
                controls.add(MinigameControl.button("launch_now", v3ActionLabel("launch_now")));
            }
        } else if (MinigamePhase.PLAYING.equals(phase) && round != null) {
            CrashRound.RiderState own = round.riderState(viewerId);
            if (own != null && !own.stopped()) {
                controls.add(MinigameControl.button("stop", v3ActionLabel("stop")));
            }
        } else if (MinigamePhase.SHOWING.equals(phase)) {
            controls.add(MinigameControl.button("new_round", v3ActionLabel("new_round")));
        }

        return new MinigameProjection(phase, pub, priv, List.of(), List.of(), lines, controls);
    }
}
