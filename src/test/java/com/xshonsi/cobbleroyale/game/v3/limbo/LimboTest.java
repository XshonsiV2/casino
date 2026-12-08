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
                "NaN", "Infinity", "-Infinity", "1e3", "1.234", "2147483648", "99999999.9",
                "99999999999999999999", "", "abc"}) {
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
    void everyRollAndTargetMatchesTheIntegerDistribution() {
        LimboRound engine = new LimboRound();
        int[] resultsByBasis = new int[10_001];
        int previousResult = 10_000;
        for (int roll = 0; roll < 10_000; roll++) {
            int draw = roll;
            LimboRound.Result result = engine.launch(105, bound -> {
                assertEquals(10_000, bound);
                return draw;
            });
            int expected = Math.min(10_000, 1_000_000 / (roll + 1));
            assertEquals(expected, result.resultBasis());
            assertTrue(result.resultBasis() <= previousResult);
            assertEquals(roll < 9_523, result.hit());
            assertEquals(result.hit() ? 5 : 0, result.roundPoints());
            resultsByBasis[result.resultBasis()]++;
            previousResult = result.resultBasis();
        }

        int hits = 0;
        for (int target = 10_000; target >= 105; target--) {
            hits += resultsByBasis[target];
            assertEquals(1_000_000 / target, hits);
            assertEquals(target, LimboRound.parseTargetBasis(LimboRound.formatBasis(target)));
        }
        assertEquals(100, resultsByBasis[10_000]);
        assertEquals(100, resultsByBasis[100]);
    }

    @Test
    void visualMeterSpansTheLogarithmicScaleAndExpiresOnTheServerTick() {
        UUID player = new UUID(0, 1);
        TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(9999, 999, 99));
        ctx.setTick(100L);
        ctx.seat(player, "Alice");
        LimboHandler handler = new LimboHandler();

        int[] bases = {100, 1_000, 10_000};
        String[] outcomes = {"miss", "hit", "hit"};
        for (int index = 0; index < bases.length; index++) {
            assertTrue(handler.onAction(ctx, player, "launch", "10.00"));
            var visual = ctx.lastVisualState();
            var projection = handler.project(ctx, player);
            assertEquals("limbo_result", visual.event());
            assertEquals(100, visual.visualDuration());
            assertEquals(1_000, visual.intField("target_basis", -1));
            assertEquals(bases[index], visual.intField("result_basis", -1));
            assertEquals(Integer.toString(bases[index]), projection.publicFields().get("result_basis"));
            assertEquals(outcomes[index], projection.publicFields().get("outcome"));
            assertEquals(index * 500, visual.intField("normalized_permille", -1));
        }

        ctx.advanceTicks(99L);
        assertFalse(handler.onTick(ctx));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        ctx.advanceTicks(1L);
        assertTrue(handler.onTick(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
        assertFalse(handler.project(ctx, player).publicFields().containsKey("result_basis"));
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
