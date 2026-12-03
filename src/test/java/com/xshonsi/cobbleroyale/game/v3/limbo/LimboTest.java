package com.xshonsi.cobbleroyale.game.v3.limbo;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LimboTest {
    @Test
    void validatesBoundsEqualityScaleOverflowAndNonFiniteInputs() {
        assertEquals(105, LimboRound.parseTargetBasis("105"));
        assertEquals(105, LimboRound.parseTargetBasis("1.05"));
        assertEquals(250, LimboRound.parseTargetBasis("2.5"));
        assertEquals(10_000, LimboRound.parseTargetBasis("100.00"));
        assertEquals(10_000, LimboRound.parseTargetBasis("10000"));
        assertEquals("2.05", LimboRound.formatBasis(205));

        // Invalid / non-finite / overflow / out-of-range rejected
        for (String bad : new String[]{"104", "1.04", "10001", "100.01", "-200", "0",
                "NaN", "Infinity", "-Infinity", "1e3", "1.234", "99999999999999999999", "", "abc"}) {
            assertThrows(IllegalArgumentException.class, () -> LimboRound.parseTargetBasis(bad),
                    "Should reject: " + bad);
        }

        LimboRound engine = new LimboRound();
        // rng returns 4999 -> u = 5000 -> resultBasis = 1_000_000 / 5000 = 200 (exact equality wins!)
        LimboRound.Result exactEq = engine.launch(200, bound -> 4999);
        assertEquals(200, exactEq.resultBasis());
        assertTrue(exactEq.hit());
        assertEquals(10, exactEq.roundPoints());

        // rng returns 9999 -> u = 10000 -> resultBasis = 100 -> misses minimum target 105
        LimboRound.Result minMiss = engine.launch(105, bound -> 9999);
        assertEquals(100, minMiss.resultBasis());
        assertFalse(minMiss.hit());
        assertEquals(0, minMiss.roundPoints());

        // rng returns 0 -> u = 1 -> resultBasis clamped safely to 10000 without overflow
        LimboRound.Result maxHit = engine.launch(10_000, bound -> 0);
        assertEquals(10_000, maxHit.resultBasis());
        assertTrue(maxHit.hit());
        assertEquals(LimboRound.MAX_ROUND_POINTS, maxHit.roundPoints());
    }

    @Test
    void handlerLifecycleAndCancellation() {
        UUID p = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(bound -> 0); // max result 10000
        ctx.seat(p, "Alice");
        LimboHandler handler = new LimboHandler();

        assertTrue(handler.onAction(ctx, p, "launch", "2.00"));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(10, ctx.sessionPoints(p));
        assertTrue(handler.cancel(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
    }
}
