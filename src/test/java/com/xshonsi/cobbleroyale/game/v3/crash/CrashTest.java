package com.xshonsi.cobbleroyale.game.v3.crash;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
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
}
