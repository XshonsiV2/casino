package com.xshonsi.cobbleroyale.game.v3.crash;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import com.xshonsi.cobbleroyale.game.v3.limbo.LimboRound;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CrashTest {
    @Test
    void fundedCashoutUsesTheActualDistributionAndNeverOverpaysItsSurvivalOdds() {
        for (int elapsed = 0; elapsed <= CrashRound.MAX_CRASH_TICKS; elapsed++) {
            int survivors = 0;
            for (int roll = 1; roll <= 1_000; roll++) {
                if (CrashRound.crashTickForRoll(roll) > elapsed) {
                    survivors++;
                }
            }
            int gross = CrashRound.grossPermilleAtElapsed(elapsed);
            assertEquals(survivors == 0 ? 0 : Math.min(100_000, 970_000 / survivors), gross);
        }
    }

    @Test
    void injectableTickClockSameTickCrashPrecedenceAndPrivacy() {
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        // Start at tick 1000, crash at offset 50 => absolute crash tick = 1050
        CrashRound round = new CrashRound(List.of(p1, p2), 1000L, 50);

        // Privacy while flying: crashTick & crashAltitude MUST be null!
        assertNull(round.revealedCrashTick());
        assertNull(round.revealedCrashAltitudeBasis());

        // Tick 1020: p1 manually stops before crash -> succeeds
        assertFalse(round.tick(1020L));
        assertTrue(round.manualStop(p1, 1020L));
        assertTrue(round.riderState(p1).stopped());
        assertTrue(round.riderState(p1).roundPoints() > 0);
        assertFalse(round.finished());

        // Exact same-tick 1050: p2 attempts stop on crash tick -> crash takes precedence, stop FAILS!
        assertFalse(round.manualStop(p2, 1050L));
        assertTrue(round.finished());
        assertEquals("crashed", round.finishReason());
        assertFalse(round.riderState(p2).stopped());
        assertEquals(0, round.riderState(p2).roundPoints());
        assertEquals(1050L, round.revealedCrashTick());
        assertNotNull(round.revealedCrashAltitudeBasis());
        assertEquals(50, round.elapsedTicks(1065L));
        assertEquals(round.revealedCrashAltitudeBasis(), round.currentAltitudeBasis(1065L));
    }

    @Test
    void allRidersEjectingConcludesEarlyAndDisconnectDoesNotAutoCashout() {
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        CrashRound early = new CrashRound(List.of(p1, p2), 500L, 100);
        assertTrue(early.manualStop(p1, 510L));
        assertTrue(early.manualStop(p2, 520L));
        assertTrue(early.finished());
        assertEquals("all_ejected", early.finishReason());
        assertEquals(600L, early.revealedCrashTick());

        // Handler test: disconnect mid-flight does NOT auto-cashout; no future crash_tick leaked
        TestSessionContext ctx = new TestSessionContext(bound -> 10); // deterministic long flight
        ctx.setTick(100L);
        ctx.seat(p1, "Alice");
        ctx.seat(p2, "Bob");
        CrashHandler handler = new CrashHandler();

        assertTrue(handler.onAction(ctx, p1, "board", ""));
        assertEquals(MinigamePhase.STAGING, handler.phase());
        assertTrue(handler.onAction(ctx, p2, "board", ""));
        assertEquals(MinigamePhase.PLAYING, handler.phase());

        MinigameProjection flyingProj = handler.project(ctx, p1);
        assertFalse(flyingProj.publicFields().containsKey("crash_tick"));
        assertFalse(flyingProj.publicFields().containsKey("crash_altitude_basis"));

        // Mid-flight tick produces ZERO spurious packets while still flying
        ctx.advanceTicks(5);
        assertFalse(handler.onTick(ctx));

        // p2 leaves mid-flight -> NO auto-cashout (0 points)
        handler.onPlayerLeave(ctx, p2);
        assertEquals(0, ctx.sessionPoints(p2));

        // Advance until crash
        ctx.advanceTicks(CrashRound.MAX_CRASH_TICKS + 10);
        assertTrue(handler.onTick(ctx));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertTrue(handler.project(ctx, p1).publicFields().containsKey("crash_tick"));
        assertEquals(0, ctx.sessionPoints(p1));
        assertEquals(0, ctx.sessionPoints(p2));
    }

    @Test
    void lastEjectionFreezesTheActualFlightAcrossSnapshotsAndWorldVisuals() {
        UUID rider = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(bound -> 10);
        CrashHandler handler = new CrashHandler();
        ctx.setTick(100L);
        ctx.seat(rider, "Alice");

        assertTrue(handler.onAction(ctx, rider, "board", ""));
        ctx.advanceTicks(8);
        assertTrue(handler.onAction(ctx, rider, "stop", ""));
        ctx.advanceTicks(20);

        int altitude = CrashRound.altitudeBasisAtElapsed(8);
        var projection = handler.project(ctx, rider);
        var visual = ctx.lastVisualState();
        assertEquals(MinigamePhase.SHOWING, projection.phase());
        assertEquals("all_ejected", projection.publicFields().get("outcome"));
        assertEquals("8", projection.publicFields().get("elapsed_ticks"));
        assertEquals(Integer.toString(altitude), projection.publicFields().get("current_altitude_basis"));
        assertEquals(altitude, visual.intField("current_altitude_basis", -1));
        assertEquals(8, visual.intField("elapsed_ticks", -1));
        assertTrue(projection.lines().stream().anyMatch(line -> line.key().endsWith(".crash.result")
                && line.args().equals(List.of(LimboRound.formatBasis(altitude)))));
    }

    @Test
    void telemetryTicksPublishConfirmedAscendingAltitudeWithoutLeakingCrashPoint() {
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(bound -> 10); // long deterministic flight
        ctx.setTick(500L);
        ctx.seat(p1, "Alice");
        ctx.seat(p2, "Bob");
        ctx.seat(p3, "Carol");
        CrashHandler handler = new CrashHandler();

        assertTrue(handler.onAction(ctx, p1, "board", ""));
        assertTrue(handler.onAction(ctx, p2, "board", ""));
        assertTrue(handler.onAction(ctx, p3, "board", ""));
        assertEquals(MinigamePhase.PLAYING, handler.phase());

        // Immediate tick (delta 1 < TELEMETRY_INTERVAL_TICKS=2) emits nothing
        ctx.advanceTicks(1);
        assertFalse(handler.onTick(ctx));
        assertFalse(handler.onTelemetryTick(ctx));

        // Cadenced telemetry ticks advance strictly monotonically with server-confirmed altitude
        int previousAlt = 100;
        for (int step = 1; step <= 10; step++) {
            ctx.advanceTicks(CrashHandler.TELEMETRY_INTERVAL_TICKS);
            assertFalse(handler.onTick(ctx), "Structural onTick must not bump revision during flight");
            assertTrue(handler.onTelemetryTick(ctx), "Telemetry tick must publish confirmed altitude");

            var vis = ctx.lastVisualState();
            assertNotNull(vis);
            assertEquals("playing", vis.state());
            assertEquals("flight_tick", vis.event());
            int confirmedAlt = vis.intField("current_altitude_basis", -1);
            int elapsed = vis.intField("elapsed_ticks", -1);
            assertTrue(confirmedAlt > previousAlt, "Altitude must ascend monotonically");
            assertEquals(CrashRound.altitudeBasisAtElapsed(elapsed), confirmedAlt);
            assertEquals(elapsed, vis.visualTicks(), "Visual ticks must match elapsed flight ticks");
            assertEquals(3, vis.intField("active_riders", -1), "Multi-rider count preserved");
            assertFalse(vis.ints().containsKey("crash_tick"), "Hidden crash tick forbidden while flying");
            assertFalse(vis.ints().containsKey("crash_altitude_basis"), "Hidden crash altitude forbidden while flying");
            previousAlt = confirmedAlt;
        }

        // Rider p1 stops mid-flight -> points awarded, remaining riders keep flying
        assertTrue(handler.onAction(ctx, p1, "stop", ""));
        assertEquals(MinigamePhase.PLAYING, handler.phase());
        MinigameProjection afterStop = handler.project(ctx, p1);
        assertTrue(afterStop.privateFields().containsKey("own_stopped_altitude"));
        assertTrue(ctx.sessionPoints(p1) > 0);
    }
}
