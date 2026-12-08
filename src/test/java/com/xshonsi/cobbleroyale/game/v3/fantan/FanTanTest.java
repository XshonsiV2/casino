package com.xshonsi.cobbleroyale.game.v3.fantan;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class FanTanTest {
    @Test
    void remainderZeroMapsToFourAndUniformDistributionAcrossAll28BeadCounts() {
        assertEquals(4, FanTanRound.remainderSector(20));
        assertEquals(1, FanTanRound.remainderSector(21));
        assertEquals(2, FanTanRound.remainderSector(22));
        assertEquals(3, FanTanRound.remainderSector(23));
        assertEquals(4, FanTanRound.remainderSector(24));

        int[] counts = new int[5];
        List<Integer> expectedCycle = List.of(4, 1, 2, 3);
        Map<UUID, Integer> selections = new LinkedHashMap<>();
        for (int sector = 1; sector <= 4; sector++) {
            selections.put(new UUID(0, sector), sector);
        }
        FanTanRound engine = new FanTanRound();
        for (int draw = 0; draw < 28; draw++) {
            final int d = draw;
            FanTanRound.Result r = engine.resolve(selections, bound -> {
                assertEquals(28, bound);
                return d;
            });
            int expectedSector = expectedCycle.get(draw % expectedCycle.size());
            assertEquals(expectedSector, r.winningSector());
            counts[r.winningSector()]++;
            assertEquals(selections.keySet(), r.outcomes().keySet());
            selections.forEach((seat, chosen) -> assertEquals(
                    new FanTanRound.PlayerOutcome(chosen, chosen == expectedSector, chosen == expectedSector ? 25 : 0),
                    r.outcomes().get(seat)));
        }
        assertEquals(7, counts[1]);
        assertEquals(7, counts[2]);
        assertEquals(7, counts[3]);
        assertEquals(7, counts[4]);

        assertThrows(IllegalArgumentException.class, () -> FanTanRound.parseSector("0"));
        assertThrows(IllegalArgumentException.class, () -> FanTanRound.parseSector("5"));
        assertThrows(IllegalArgumentException.class, () -> FanTanRound.parseSector("four"));
    }

    @Test
    void fourSeatsReceiveOnlyTheirOwnSelectionAndEachWinnerGetsOneAward() {
        List<UUID> players = List.of(new UUID(0, 1), new UUID(0, 2), new UUID(0, 3), new UUID(0, 4));
        Map<UUID, Integer> grossAwards = new LinkedHashMap<>();
        AtomicInteger draws = new AtomicInteger();
        TestSessionContext ctx = new TestSessionContext(bound -> {
            assertEquals(28, bound);
            draws.incrementAndGet();
            return 3;
        }) {
            @Override
            public void award(UUID player, int points, int grossPermille) {
                assertNull(grossAwards.put(player, grossPermille), "Duplicate award");
                super.award(player, points, grossPermille);
            }
        };
        players.forEach(player -> ctx.seat(player, player.toString()));
        FanTanHandler handler = new FanTanHandler();
        List<String> choices = List.of("3", "1", "3", "4");

        for (int index = 0; index < players.size(); index++) {
            UUID player = players.get(index);
            handler.onAction(ctx, player, "select_sector", choices.get(index));
            if (index < 3) {
                assertEquals(0, draws.get());
                assertTrue(grossAwards.isEmpty());
                MinigameProjection observer = handler.project(ctx, null);
                assertEquals(MinigamePhase.STAGING, observer.phase());
                assertEquals(Map.of("selection_count", Integer.toString(index + 1)), observer.publicFields());
                assertEquals(Set.of("own_points"), observer.privateFields().keySet());
                assertEquals(Map.of("own_points", "0", "own_sector", choices.get(index)),
                        handler.project(ctx, player).privateFields());
                assertEquals(Map.of("selection_count", index + 1), ctx.lastVisualState().ints());
                assertTrue(ctx.lastVisualState().strings().isEmpty());
            }
        }

        assertEquals(1, draws.get());
        assertEquals(Map.of(players.get(0), 4_000, players.get(1), 0, players.get(2), 4_000, players.get(3), 0),
                grossAwards);
        for (int index = 0; index < players.size(); index++) {
            UUID player = players.get(index);
            MinigameProjection result = handler.project(ctx, player);
            String selection = choices.get(index);
            int points = "3".equals(selection) ? 25 : 0;
            assertEquals(MinigamePhase.SHOWING, result.phase());
            assertEquals(Set.of("winning_sector", "outcome", "round_points"), result.publicFields().keySet());
            assertEquals(Map.of("own_points", Integer.toString(points), "own_sector", selection), result.privateFields());
            assertEquals(points, ctx.sessionPoints(player));
        }
        GrandVisualState visual = ctx.lastVisualState();
        assertEquals(GrandVisualState.EVENT_BOWL_REVEAL, visual.event());
        assertEquals(Map.of("winning_sector", 3), visual.ints());
        assertTrue(visual.strings().isEmpty());
        assertTrue(visual.publicCards().isEmpty());
        assertEquals(Set.of("own_points"), handler.project(ctx, null).privateFields().keySet());
        assertThrows(IllegalArgumentException.class,
                () -> handler.onAction(ctx, players.getFirst(), "select_sector", "4"));
        assertEquals(1, draws.get());
        assertEquals(4, grossAwards.size());
    }

    @Test
    void handlerNeverLeaksRawBeadCountAndHandlesCancellation() {
        UUID p = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(bound -> 0); // 20 beads => sector 4
        ctx.seat(p, "Alice");
        FanTanHandler handler = new FanTanHandler();

        assertTrue(handler.onAction(ctx, p, "select_sector", "4"));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(25, ctx.sessionPoints(p));

        MinigameProjection proj = handler.project(ctx, p);
        assertEquals("4", proj.publicFields().get("winning_sector"));
        assertFalse(proj.publicFields().containsKey("bead_count"));
        assertFalse(proj.privateFields().containsKey("bead_count"));

        assertTrue(handler.cancel(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
    }
}
