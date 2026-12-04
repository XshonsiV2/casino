package com.xshonsi.cobbleroyale.game.roulette;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class RouletteBoardGeometryTest {
    @Test
    void everyValidBetHasUniqueNonOverlappingAnchorAndExactHitTest() {
        verifyGeometry(false, 157);
        verifyGeometry(true, 158);
    }

    private static void verifyGeometry(boolean american, int expectedCount) {
        RouletteBoardGeometry geom = new RouletteBoardGeometry(american, 40, 180, 14 * 24, 5 * 20);
        List<RouletteBoardGeometry.Anchor> anchors = geom.anchors();
        assertEquals(expectedCount, anchors.size());

        // Check no two anchors overlap and every anchor is within normalized [0, 1] bounds
        for (int i = 0; i < anchors.size(); i++) {
            RouletteBoardGeometry.Anchor a = anchors.get(i);
            assertTrue(a.nx() >= 0.0 && a.nx() <= 1.0, "nx out of bounds for " + a.bet().id());
            assertTrue(a.ny() >= 0.0 && a.ny() <= 1.0, "ny out of bounds for " + a.bet().id());
            assertTrue(a.px() >= geom.boardX() && a.px() <= geom.boardX() + geom.boardWidth());
            assertTrue(a.py() >= geom.boardY() && a.py() <= geom.boardY() + geom.boardHeight());

            // Clicking exact anchor center must select that exact bet!
            RouletteBoardGeometry.Anchor hit = geom.hitTest(a.px(), a.py());
            assertNotNull(hit, "Hit test missed anchor " + a.bet().id());
            assertEquals(a.bet(), hit.bet(), "Hit test returned wrong bet at anchor " + a.bet().id());

            for (int j = i + 1; j < anchors.size(); j++) {
                RouletteBoardGeometry.Anchor b = anchors.get(j);
                double dx = a.gx() - b.gx();
                double dy = a.gy() - b.gy();
                assertTrue(dx * dx + dy * dy >= 0.24 * 0.24,
                        "Anchors too close / overlapping: " + a.bet().id() + " vs " + b.bet().id());
            }
        }
        assertNull(geom.hitTest(0, 0));
        assertNull(geom.hitTest(geom.boardX() + geom.boardWidth() + 20, geom.boardY()));
    }

    @Test
    void enforcesCornerOverSplitOverStraightHitPriority() {
        RouletteBoardGeometry geom = new RouletteBoardGeometry(false, 0, 0, 14 * 20, 5 * 20);
        // Corner 17-18-20-21 sits at grid (7.0, 1.0) -> pixel (140, 20)
        RouletteBoardGeometry.Anchor nearCorner = geom.hitTest(142, 22);
        assertNotNull(nearCorner);
        assertEquals("corner:17-18-20-21", nearCorner.bet().id());

        // Split 17-20 sits at grid (7.0, 1.5) -> pixel (140, 30)
        RouletteBoardGeometry.Anchor nearSplit = geom.hitTest(142, 30);
        assertNotNull(nearSplit);
        assertEquals("split:17-20", nearSplit.bet().id());

        // Straight 17 sits at grid (6.5, 1.5) -> pixel (130, 30)
        RouletteBoardGeometry.Anchor straight = geom.hitTest(130, 30);
        assertNotNull(straight);
        assertEquals("straight:17", straight.bet().id());

        // Street 16 sits at grid (6.5, 0.0) -> pixel (130, 0)
        RouletteBoardGeometry.Anchor street = geom.hitTest(130, 1);
        assertNotNull(street);
        assertEquals("street:16", street.bet().id());

        // Six-line 16 sits at grid (7.0, 0.0) -> pixel (140, 0)
        RouletteBoardGeometry.Anchor sixLine = geom.hitTest(140, 1);
        assertNotNull(sixLine);
        assertEquals("sixline:16", sixLine.bet().id());

        // Outside dozen & red
        assertEquals("outside:first_dozen", geom.hitTest(60, 70).bet().id());
        assertEquals("outside:red", geom.hitTest(120, 90).bet().id());
    }

    @Test
    void doubleZeroHasAnAmericanOnlyAnchorDistinctFromSingleZero() {
        Bet doubleZero = Bet.straight(Pocket.DOUBLE_ZERO);
        assertEquals("straight:00", doubleZero.id());
        RouletteBoardGeometry american = new RouletteBoardGeometry(true, 40, 180, 14 * 24, 5 * 20);
        RouletteBoardGeometry european = new RouletteBoardGeometry(false, 40, 180, 14 * 24, 5 * 20);
        RouletteBoardGeometry.Anchor anchor = american.anchor(doubleZero.id());
        assertNotNull(anchor);
        assertEquals(doubleZero, american.hitTest(anchor.px(), anchor.py()).bet());
        assertNotEquals(american.anchor("straight:0"), anchor);
        assertNull(european.anchor(doubleZero.id()));
    }

    @Test
    void supportsFourWayKeyboardNavigationAcrossBoard() {
        RouletteBoardGeometry geom = new RouletteBoardGeometry(false, 0, 0, 14 * 20, 5 * 20);
        RouletteBoardGeometry.Anchor start = geom.anchor("straight:17");
        assertNotNull(start);
        RouletteBoardGeometry.Anchor right = geom.navigate(start, 1, 0);
        RouletteBoardGeometry.Anchor left = geom.navigate(start, -1, 0);
        RouletteBoardGeometry.Anchor up = geom.navigate(start, 0, -1);
        RouletteBoardGeometry.Anchor down = geom.navigate(start, 0, 1);
        assertNotEquals(start, right);
        assertNotEquals(start, left);
        assertNotEquals(start, up);
        assertNotEquals(start, down);
        assertTrue(right.gx() > start.gx());
        assertTrue(left.gx() < start.gx());
        assertTrue(up.gy() < start.gy());
        assertTrue(down.gy() > start.gy());
    }
}
