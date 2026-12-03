package com.xshonsi.cobbleroyale.game.v3.mines;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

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
}
