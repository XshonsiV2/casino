package com.xshonsi.cobbleroyale.game.v3.fantan;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        UUID p = UUID.randomUUID();
        FanTanRound engine = new FanTanRound();
        for (int draw = 0; draw < 28; draw++) {
            final int d = draw;
            FanTanRound.Result r = engine.resolve(Map.of(p, 4), bound -> d);
            counts[r.winningSector()]++;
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
