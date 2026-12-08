package com.xshonsi.cobbleroyale.game.v3.mines;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MinesTest {
    @Test
    void enforcesBoundsDoubleRevealLastSafeClearHazardLossAndStrictPrivacy() {
        MinesRound round = new MinesRound(0, 12, 24);
        assertEquals(25, round.publicBoardMask().length());
        assertFalse(round.publicBoardMask().contains("H"), "Hazards must NEVER appear while playing");

        // Out of bounds & double reveal rejected
        assertThrows(IllegalArgumentException.class, () -> round.reveal(-1));
        assertThrows(IllegalArgumentException.class, () -> round.reveal(25));
        assertThrows(IllegalArgumentException.class, () -> round.finishVoluntarily()); // 0 safe revealed

        assertEquals(MinesRound.Outcome.SAFE, round.reveal(1));
        assertThrows(IllegalArgumentException.class, () -> round.reveal(1)); // Double reveal rejected
        assertFalse(round.publicBoardMask().contains("H"));
        assertEquals('S', round.publicBoardMask().charAt(1));
        assertEquals(10, round.currentPoints());

        // Reveal all remaining 21 safe cells -> automatic VAULT_CLEARED
        for (int i = 2; i < 24; i++) {
            if (i == 12) continue;
            round.reveal(i);
        }
        assertTrue(round.finished());
        assertEquals(MinesRound.Outcome.VAULT_CLEARED, round.lastOutcome());
        assertEquals(MinesRound.MAX_ROUND_POINTS, round.currentPoints());
        assertEquals('H', round.publicBoardMask().charAt(0));
        assertEquals('H', round.publicBoardMask().charAt(12));
        assertEquals('H', round.publicBoardMask().charAt(24));

        // Hazard hit ends immediately with 0 points and reveals hazards
        MinesRound hazardRound = new MinesRound(5, 10);
        assertEquals(MinesRound.Outcome.SAFE, hazardRound.reveal(0));
        assertEquals(MinesRound.Outcome.HAZARD, hazardRound.reveal(5));
        assertTrue(hazardRound.finished());
        assertEquals(0, hazardRound.currentPoints());
        assertEquals('H', hazardRound.publicBoardMask().charAt(5));
        assertEquals('H', hazardRound.publicBoardMask().charAt(10));
    }

    @Test
    void handlerLifecyclePrivacyAndCancellation() {
        UUID p = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(1, 2, 3, 4, 5));
        ctx.seat(p, "Alice");
        MinesHandler handler = new MinesHandler();

        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, p, "start_round", "0"));
        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, p, "start_round", "11"));

        assertTrue(handler.onAction(ctx, p, "start_round", "5"));
        assertEquals(MinigamePhase.PLAYING, handler.phase());
        MinigameProjection proj = handler.project(ctx, p);
        assertEquals(".".repeat(25), proj.publicFields().get("board_mask"));
        assertFalse(proj.publicFields().get("board_mask").contains("H"));

        assertTrue(handler.cancel(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
    }
    @Test
    void cashoutMatchesExactSurvivalRatioAtEverySupportedDepth() {
        for (int hazards = 1; hazards <= 10; hazards++) {
            BigInteger trials = BigInteger.valueOf(970);
            BigInteger safe = BigInteger.ONE;
            for (int depth = 1; depth <= 25 - hazards; depth++) {
                trials = trials.multiply(BigInteger.valueOf(26 - depth));
                safe = safe.multiply(BigInteger.valueOf(26 - hazards - depth));
                int expected = trials.divide(safe).min(BigInteger.valueOf(100_000)).intValueExact();
                assertEquals(expected, MinesRound.grossPermille(hazards, depth),
                        "hazards=" + hazards + ", depth=" + depth);
            }
        }
    }

    @Test
    void everyOneAndTwoHazardFixtureHidesLocationsUntilSettlement() {
        for (int first = 0; first < 25; first++) {
            assertBoard(new MinesRound(first), first, 1 << first);
            for (int second = first + 1; second < 25; second++) {
                assertBoard(new MinesRound(first, second), first, (1 << first) | (1 << second));
            }
        }
    }

    @Test
    void seededDefaultShuffleHasFiveUniqueHazardsAndUniformMarginals() {
        var rng = new Random(0x43A11CEL);
        int boards = 20_000;
        int[] seen = new int[25];
        for (int board = 0; board < boards; board++) {
            var round = new MinesRound(MinesRound.DEFAULT_HAZARDS, rng::nextInt);
            for (int cell = 0; cell < 25 && !round.finished(); cell++) {
                round.reveal(cell);
            }
            int hazards = round.revealedHazardBitmask();
            assertEquals(5, Integer.bitCount(hazards));
            for (int cell = 0; cell < 25; cell++) {
                seen[cell] += (hazards >>> cell) & 1;
            }
        }
        assertEquals(boards * 5, Arrays.stream(seen).sum());
        double sigma = Math.sqrt(boards * 0.2 * 0.8);
        for (int cell = 0; cell < 25; cell++) {
            assertTrue(Math.abs(seen[cell] - boards * 0.2) < 6 * sigma,
                    "cell " + cell + ": " + Arrays.toString(seen));
        }
    }

    @Test
    void anotherViewerCannotRevealAndRefreshingAViewDoesNotAdvanceTheBoard() {
        UUID player = new UUID(1, 1);
        UUID observer = new UUID(1, 2);
        var ctx = new TestSessionContext(bound -> bound - 1);
        ctx.seat(player, "Alice");
        var handler = new MinesHandler();
        assertTrue(handler.onAction(ctx, player, "start_round", "3"));
        assertTrue(handler.onAction(ctx, player, "reveal", "4"));
        String visible = "....S" + ".".repeat(20);
        assertEquals(visible, handler.project(ctx, player).publicFields().get("board_mask"));
        assertEquals(visible, handler.project(ctx, observer).publicFields().get("board_mask"));
        assertEquals(visible, handler.project(ctx, player).publicFields().get("board_mask"));
        assertEquals(0, ctx.lastVisualState().intField("revealed_hazard_mask", -1));
        assertEquals(-1, ctx.lastVisualState().intField("triggered_hazard_index", -2));
        assertEquals(List.of(), handler.project(ctx, observer).controls());
        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, observer, "reveal", "5"));
        assertTrue(handler.onAction(ctx, player, "finish_round", ""));
        assertEquals("HHH.S" + ".".repeat(20), handler.project(ctx, observer).publicFields().get("board_mask"));
        assertEquals(7, ctx.lastVisualState().intField("revealed_hazard_mask", -1));
    }

    private static void assertBoard(MinesRound round, int first, int expectedMask) {
        assertEquals(".".repeat(25), round.publicBoardMask());
        assertEquals(0, round.revealedHazardBitmask());
        round.reveal(first);
        assertEquals(expectedMask, round.revealedHazardBitmask());
        assertEquals(first, round.triggeredHazardIndex());
    }

}
