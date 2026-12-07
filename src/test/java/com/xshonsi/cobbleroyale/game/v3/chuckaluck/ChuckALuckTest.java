package com.xshonsi.cobbleroyale.game.v3.chuckaluck;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ChuckALuckTest {
    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6})
    void all216OrderedTriplesFollowTheExactPayoutDistributionForEachFace(int target) {
        UUID player = UUID.randomUUID();
        int[] expectedPoints = {0, 10, 25, 50};
        int[] expectedGross = {0, 2_000, 3_000, 4_000};
        int[] frequencies = new int[4];
        int grossSum = 0;
        int pointsSum = 0;
        for (int first = 1; first <= 6; first++) {
            for (int second = 1; second <= 6; second++) {
                for (int third = 1; third <= 6; third++) {
                    int[] dice = {first, second, third};
                    AtomicInteger draw = new AtomicInteger();
                    AtomicInteger gross = new AtomicInteger(-1);
                    TestSessionContext ctx = new TestSessionContext(bound -> {
                        assertEquals(6, bound);
                        return dice[draw.getAndIncrement()] - 1;
                    }) {
                        @Override
                        public void award(UUID participant, int practicePoints, int grossPermille) {
                            assertEquals(player, participant);
                            assertEquals(-1, gross.getAndSet(grossPermille), "award once per toss");
                            super.award(participant, practicePoints, grossPermille);
                        }
                    };
                    ctx.seat(player, "player");
                    ChuckALuckHandler handler = new ChuckALuckHandler();
                    assertTrue(handler.onAction(ctx, player, "select_number", Integer.toString(target)));
                    assertEquals(3, draw.get());

                    int matches = (int) List.of(first, second, third).stream().filter(die -> die == target).count();
                    assertEquals(expectedPoints[matches], ctx.sessionPoints(player));
                    assertEquals(expectedGross[matches], gross.get());
                    frequencies[matches]++;
                    pointsSum += ctx.sessionPoints(player);
                    grossSum += gross.get();
                }
            }
        }
        assertArrayEquals(new int[]{125, 75, 15, 1}, frequencies);
        assertEquals(1_175, pointsSum);
        assertEquals(199_000, grossSum);
    }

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
        assertEquals(Map.of("selection_count", "1"), handler.project(ctx, null).publicFields());
        assertEquals(Map.of("selection_count", 1), ctx.lastVisualState().ints());

        assertTrue(handler.onAction(ctx, p2, "select_number", "1"));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(25, ctx.sessionPoints(p1));
        assertEquals(10, ctx.sessionPoints(p2));
        assertEquals("5,5,1", handler.project(ctx, p1).publicFields().get("dice"));
        assertEquals("2", handler.project(ctx, p1).privateFields().get("own_matches"));
        assertEquals("1", handler.project(ctx, p2).privateFields().get("own_matches"));

        assertTrue(handler.cancel(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
    }

    @Test
    void rollsForSelectedPlayersWithoutGivingNonparticipantsAFalseMiss() {
        UUID selected = UUID.randomUUID();
        UUID unselected = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(4, 4, 0));
        ctx.seat(selected, "Alice");
        ctx.seat(unselected, "Bob");
        ChuckALuckHandler handler = new ChuckALuckHandler();

        assertTrue(handler.onAction(ctx, selected, "select_number", "5"));
        assertThrows(IllegalArgumentException.class, () -> handler.onAction(ctx, unselected, "roll_now", ""));
        assertTrue(handler.onAction(ctx, selected, "roll_now", ""));

        var player = handler.project(ctx, selected);
        assertEquals("matches_2", player.publicFields().get("outcome"));
        assertEquals("25", player.publicFields().get("round_points"));
        var spectator = handler.project(ctx, null);
        assertEquals(Map.of("dice", "5,5,1"), spectator.publicFields());
        assertEquals(spectator.publicFields(), handler.project(ctx, unselected).publicFields());
        assertFalse(spectator.lines().stream().anyMatch(line -> line.key().endsWith("chuck_a_luck.result")));
        assertEquals(0, ctx.sessionPoints(unselected));
    }
}
