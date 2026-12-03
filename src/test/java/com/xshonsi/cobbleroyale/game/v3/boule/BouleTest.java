package com.xshonsi.cobbleroyale.game.v3.boule;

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

final class BouleTest {
    @Test
    void nineSectorWheelOrderAndGoldFiveNeutralizesAllOutsideZones() {
        assertEquals(9, BouleSector.WHEEL_ORDER.size());
        for (int idx = 0; idx < 9; idx++) {
            BouleSector sector = BouleSector.atWheelIndex(idx);
            assertEquals(idx, sector.wheelIndex());
            assertEquals(sector, BouleSector.ofNumber(sector.number()));
        }

        // Gold 5 loses all 6 outside zones and wins only straight number:5
        BouleSector five = BouleSector.ofNumber(5);
        assertTrue(five.isGoldFive());
        for (String outside : new String[]{"red", "black", "odd", "even", "low", "high"}) {
            BouleRound.Zone zone = BouleRound.Zone.parse("outside:" + outside);
            assertFalse(zone.matches(five), "Sector 5 must neutralize outside:" + outside);
            assertEquals(0, zone.pointsIfMatched(five));
        }
        assertEquals(40, BouleRound.Zone.parse("number:5").pointsIfMatched(five));

        // Verify authentic color/parity/range mapping for all 9 sectors
        assertTrue(BouleSector.ofNumber(1).isRed() && BouleSector.ofNumber(1).isOdd() && BouleSector.ofNumber(1).isLow());
        assertTrue(BouleSector.ofNumber(2).isBlack() && BouleSector.ofNumber(2).isEven() && BouleSector.ofNumber(2).isLow());
        assertTrue(BouleSector.ofNumber(6).isRed() && BouleSector.ofNumber(6).isEven() && BouleSector.ofNumber(6).isHigh());
        assertTrue(BouleSector.ofNumber(9).isBlack() && BouleSector.ofNumber(9).isOdd() && BouleSector.ofNumber(9).isHigh());

        // Roulette numbers 0, 10, 36, 37 MUST be rejected
        assertThrows(IllegalArgumentException.class, () -> BouleSector.ofNumber(0));
        assertThrows(IllegalArgumentException.class, () -> BouleSector.ofNumber(10));
        assertThrows(IllegalArgumentException.class, () -> BouleRound.Zone.parse("number:0"));
        assertThrows(IllegalArgumentException.class, () -> BouleRound.Zone.parse("number:37"));
        assertThrows(IllegalArgumentException.class, () -> BouleRound.Zone.parse("outside:dozen1"));
    }

    @Test
    void handlerMapsWheelIndexToSnapshotSectorConsistently() {
        UUID p = UUID.randomUUID();
        // Wheel index 6 => sector 3 (RED)
        TestSessionContext ctx = new TestSessionContext(bound -> 6);
        ctx.seat(p, "Alice");
        BouleHandler handler = new BouleHandler();

        assertTrue(handler.onAction(ctx, p, "select_zone", "outside:red"));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(15, ctx.sessionPoints(p));

        MinigameProjection proj = handler.project(ctx, p);
        assertEquals("3", proj.publicFields().get("winning_sector"));
        assertEquals("6", proj.publicFields().get("winning_index"));
        assertEquals("red", proj.publicFields().get("winning_color"));
        assertEquals(3, ctx.visualResult());
        assertEquals(6, ctx.visualAux());
    }
}
