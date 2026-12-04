package com.xshonsi.cobbleroyale.game.v3.crash;

import com.xshonsi.cobbleroyale.game.common.RngService;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain engine for Crash · Royale Launch.
 * - Server-authoritative tick clock (NO client FPS or client clock trust).
 * - Manual stop ONLY (NO auto-cashout, NO wagers, NO monetary multipliers).
 * - Exact same-tick rule: if nowTick >= startTick + crashTick, crash takes precedence and stop is rejected.
 * - Hidden crashTick/crashAltitude is NEVER exposed while flight is active.
 */
public final class CrashRound {
    public static final int MIN_CRASH_TICKS = 10;
    public static final int MAX_CRASH_TICKS = 400;
    public static final int MAX_ALTITUDE_BASIS = 10_000;
    public static final int MIN_STOP_POINTS = 5;
    public static final int MAX_STOP_POINTS = 150;

    public record RiderState(boolean stopped, long stoppedTick, int stoppedAltitudeBasis, int roundPoints) {}

    private final long startTick;
    private final int crashTickOffset;
    private final Map<UUID, RiderState> riders = new LinkedHashMap<>();
    private long endedAt = -1L;
    private boolean finished;
    private String finishReason;

    public CrashRound(List<UUID> participants, long startTick, RngService rng) {
        this(participants, startTick, drawCrashTickOffset(Objects.requireNonNull(rng, "rng")));
    }

    /** Package-private deterministic constructor for unit tests with exact crashTickOffset. */
    CrashRound(List<UUID> participants, long startTick, int crashTickOffset) {
        Objects.requireNonNull(participants, "participants");
        if (participants.isEmpty()) {
            throw new IllegalArgumentException("Crash requires at least one boarded rider");
        }
        if (crashTickOffset < MIN_CRASH_TICKS || crashTickOffset > MAX_CRASH_TICKS) {
            throw new IllegalArgumentException("crashTickOffset out of range: " + crashTickOffset);
        }
        this.startTick = startTick;
        this.crashTickOffset = crashTickOffset;
        for (UUID pid : participants) {
            riders.put(pid, new RiderState(false, -1L, 0, 0));
        }
    }

    private static int drawCrashTickOffset(RngService rng) {
        // Bounded fair inverse-tail distribution mapped cleanly into [MIN_CRASH_TICKS, MAX_CRASH_TICKS]
        int u = rng.nextInt(1000) + 1; // 1..1000
        int raw = (int) Math.min(MAX_CRASH_TICKS, 10L + (12_000L / (u + 25L)));
        return Math.clamp(raw, MIN_CRASH_TICKS, MAX_CRASH_TICKS);
    }

    /** Strictly monotonic, deterministic integer altitude curve (hundredths, 100 = 1.00m .. 10000 = 100.00m). */
    public static int altitudeBasisAtElapsed(long elapsedTicks) {
        if (elapsedTicks <= 0) {
            return 100;
        }
        long clamped = Math.min(elapsedTicks, MAX_CRASH_TICKS);
        long value = 100L + clamped * 5L + (clamped * clamped) / 40L;
        return (int) Math.min(MAX_ALTITUDE_BASIS, value);
    }

    public static int pointsForAltitude(int altitudeBasis) {
        return Math.clamp((altitudeBasis - 100) / 10 + MIN_STOP_POINTS, MIN_STOP_POINTS, MAX_STOP_POINTS);
    }

    /** Advances flight state to nowTick. Returns true if the flight crashed on this tick. */
    public boolean tick(long nowTick) {
        if (finished) {
            return false;
        }
        if (nowTick >= crashTickAbsolute()) {
            finished = true;
            finishReason = "crashed";
            endedAt = crashTickAbsolute();
            return true;
        }
        return false;
    }

    /**
     * Attempts manual stop for actor at nowTick.
     * Enforces strict same-tick ordering: if nowTick >= crashTickAbsolute(), flight crashes first and stop fails!
     */
    public boolean manualStop(UUID playerId, long nowTick) {
        if (finished) {
            return false;
        }
        if (nowTick >= crashTickAbsolute()) {
            tick(nowTick);
            return false;
        }
        RiderState current = riders.get(playerId);
        if (current == null || current.stopped()) {
            throw new IllegalArgumentException("Rider cannot stop now");
        }
        long elapsed = Math.max(0L, nowTick - startTick);
        int alt = altitudeBasisAtElapsed(elapsed);
        int pts = pointsForAltitude(alt);
        riders.put(playerId, new RiderState(true, nowTick, alt, pts));
        if (riders.values().stream().allMatch(RiderState::stopped)) {
            finished = true;
            finishReason = "all_ejected";
            endedAt = nowTick;
        }
        return true;
    }

    public long startTick() {
        return startTick;
    }

    private long crashTickAbsolute() {
        return startTick + crashTickOffset;
    }

    public int elapsedTicks(long nowTick) {
        long flightTick = finished ? endedAt : Math.min(nowTick, crashTickAbsolute());
        return (int) Math.clamp(flightTick - startTick, 0L, MAX_CRASH_TICKS);
    }

    public int currentAltitudeBasis(long nowTick) {
        return altitudeBasisAtElapsed(elapsedTicks(nowTick));
    }

    /** Privacy-guarded: returns null while flight is still active! */
    public Long revealedCrashTick() {
        return finished ? crashTickAbsolute() : null;
    }

    /** Privacy-guarded: returns null while flight is still active! */
    public Integer revealedCrashAltitudeBasis() {
        return finished ? altitudeBasisAtElapsed(crashTickOffset) : null;
    }

    public Map<UUID, RiderState> riders() {
        return Collections.unmodifiableMap(riders);
    }

    public RiderState riderState(UUID playerId) {
        return riders.get(playerId);
    }

    public boolean finished() {
        return finished;
    }

    public String finishReason() {
        return finishReason;
    }
}
