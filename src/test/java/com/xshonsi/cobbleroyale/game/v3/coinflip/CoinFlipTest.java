package com.xshonsi.cobbleroyale.game.v3.coinflip;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CoinFlipTest {
    @ParameterizedTest
    @CsvSource({
            "crown, 0, crown, win, 10, 2000",
            "crown, 1, crest, miss, 0, 0",
            "crest, 0, crown, miss, 0, 0",
            "crest, 1, crest, win, 10, 2000"
    })
    void projectsAndAwardsOneFundedToss(String choice, int draw, String landed, String outcome, int points, int gross) {
        UUID player = UUID.randomUUID();
        AtomicInteger draws = new AtomicInteger();
        AtomicReference<Runnable> funded = new AtomicReference<>();
        List<Integer> awards = new ArrayList<>();
        TestSessionContext ctx = new TestSessionContext(bound -> {
            assertEquals(2, bound);
            draws.incrementAndGet();
            return draw;
        }) {
            @Override
            public void afterFunding(List<UUID> participants, Runnable start) {
                assertEquals(List.of(player), participants);
                funded.set(start);
            }

            @Override
            public void award(UUID participant, int practicePoints, int grossPermille) {
                assertEquals(player, participant);
                awards.add(practicePoints);
                awards.add(grossPermille);
            }
        };
        ctx.seat(player, "Alice");
        CoinFlipHandler handler = new CoinFlipHandler();

        assertTrue(handler.onAction(ctx, player, "flip", choice));
        assertEquals(0, draws.get());
        assertTrue(awards.isEmpty());
        assertNull(ctx.lastVisualState());
        assertTrue(handler.project(ctx, null).publicFields().isEmpty());

        funded.get().run();

        assertEquals(1, draws.get());
        assertEquals(List.of(points, gross), awards);
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        GrandVisualState visual = ctx.lastVisualState();
        assertEquals(GrandVisualState.EVENT_FLIP_RESULT, visual.event());
        assertEquals(draw, visual.visualResult());
        assertEquals(landed, visual.stringField("result_side", ""));
        assertEquals(outcome, visual.stringField("outcome", ""));
        var projection = handler.project(ctx, null);
        assertEquals(landed, projection.publicFields().get("result_side"));
        assertEquals(outcome, projection.publicFields().get("outcome"));
        assertEquals("0", projection.privateFields().get("own_points"));
    }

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
