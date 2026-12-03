package com.xshonsi.cobbleroyale.game.v3.chuckaluck;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ChuckALuckTest {
    @Test
    void scoresZeroToThreeMatchesDeterministicallyAndRejectsInvalidFaces() {
        UUID p0 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();

        ChuckALuckRound engine = new ChuckALuckRound();
        // rng returns 3, 3, 3 -> dice 4, 4, 4
        ChuckALuckRound.Result allFour = engine.roll(Map.of(p0, 1, p3, 4), TestSessionContext.sequenceRng(3, 3, 3));
        assertEquals(4, allFour.die1());
        assertEquals(4, allFour.die2());
        assertEquals(4, allFour.die3());
        assertEquals(0, allFour.outcomes().get(p0).matches());
        assertEquals(0, allFour.outcomes().get(p0).roundPoints());
        assertEquals(3, allFour.outcomes().get(p3).matches());
        assertEquals(50, allFour.outcomes().get(p3).roundPoints());

        // rng returns 1, 5, 1 -> dice 2, 6, 2
        ChuckALuckRound.Result mixed = engine.roll(Map.of(p1, 6, p2, 2), TestSessionContext.sequenceRng(1, 5, 1));
        assertEquals(1, mixed.outcomes().get(p1).matches());
        assertEquals(10, mixed.outcomes().get(p1).roundPoints());
        assertEquals(2, mixed.outcomes().get(p2).matches());
        assertEquals(25, mixed.outcomes().get(p2).roundPoints());

        assertThrows(IllegalArgumentException.class, () -> ChuckALuckRound.parseFace("0"));
        assertThrows(IllegalArgumentException.class, () -> ChuckALuckRound.parseFace("7"));
        assertThrows(IllegalArgumentException.class, () -> ChuckALuckRound.parseFace("-2"));
        assertThrows(IllegalArgumentException.class, () -> ChuckALuckRound.parseFace("six"));
    }

    @Test
    void handlerMultiSeatStagingAndCancellation() {
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(4, 4, 0)); // dice 5,5,1
        ctx.seat(p1, "Alice");
        ctx.seat(p2, "Bob");
        ChuckALuckHandler handler = new ChuckALuckHandler();

        assertTrue(handler.onAction(ctx, p1, "select_number", "5"));
        assertEquals(MinigamePhase.STAGING, handler.phase());
        assertEquals("5", handler.project(ctx, p1).privateFields().get("own_selection"));
        assertEquals(null, handler.project(ctx, p2).privateFields().get("own_selection"));

        assertTrue(handler.onAction(ctx, p2, "select_number", "1"));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(25, ctx.sessionPoints(p1));
        assertEquals(10, ctx.sessionPoints(p2));
        assertEquals("5,5,1", handler.project(ctx, p1).publicFields().get("dice"));

        assertTrue(handler.cancel(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
    }
}
