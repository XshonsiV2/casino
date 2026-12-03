package com.xshonsi.cobbleroyale.game.v3.coinflip;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CoinFlipTest {
    @Test
    void supportsBothSidesWithDeterministicOutcomeAndRejectsInvalidInput() {
        CoinFlipRound r1 = new CoinFlipRound();
        CoinFlipRound.Result winCrown = r1.flip(CoinFlipRound.Side.CROWN, bound -> 0);
        assertTrue(winCrown.matched());
        assertEquals(CoinFlipRound.Side.CROWN, winCrown.landed());
        assertEquals(CoinFlipRound.WIN_POINTS, winCrown.roundPoints());
        assertThrows(IllegalStateException.class, () -> r1.flip(CoinFlipRound.Side.CREST, bound -> 1));

        CoinFlipRound r2 = new CoinFlipRound();
        CoinFlipRound.Result winCrest = r2.flip(CoinFlipRound.Side.CREST, bound -> 1);
        assertTrue(winCrest.matched());
        assertEquals(CoinFlipRound.Side.CREST, winCrest.landed());

        CoinFlipRound r3 = new CoinFlipRound();
        CoinFlipRound.Result miss = r3.flip(CoinFlipRound.Side.CROWN, bound -> 1);
        assertFalse(miss.matched());
        assertEquals(0, miss.roundPoints());

        assertThrows(IllegalArgumentException.class, () -> CoinFlipRound.Side.parse("heads"));
        assertThrows(IllegalArgumentException.class, () -> CoinFlipRound.Side.parse(""));
        assertThrows(IllegalArgumentException.class, () -> CoinFlipRound.Side.parse(null));
    }

    @Test
    void handlerLifecycleNoAutoChainingAndCancellation() {
        UUID player = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(0, 1));
        ctx.seat(player, "Alice");
        CoinFlipHandler handler = new CoinFlipHandler();

        assertEquals(MinigamePhase.LOBBY, handler.phase());
        assertFalse(handler.onTick(ctx));

        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, player, "flip", "invalid"));
        assertEquals(MinigamePhase.LOBBY, handler.phase());

        assertTrue(handler.onAction(ctx, player, "flip", "crown"));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(10, ctx.sessionPoints(player));

        MinigameProjection proj = handler.project(ctx, player);
        assertEquals("crown", proj.publicFields().get("result_side"));
        assertEquals("win", proj.publicFields().get("outcome"));

        // No auto-chaining on tick: after display timeout it returns cleanly to LOBBY without flipping again
        ctx.advanceTicks(100);
        assertTrue(handler.onTick(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
        assertEquals(10, ctx.sessionPoints(player));

        // Explicit cancel from SHOWING resets cleanly
        assertTrue(handler.onAction(ctx, player, "flip", "crown"));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertTrue(handler.cancel(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
        assertFalse(handler.cancel(ctx));
    }
}
