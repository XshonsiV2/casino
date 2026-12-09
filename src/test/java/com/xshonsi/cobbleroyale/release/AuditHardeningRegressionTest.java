package com.xshonsi.cobbleroyale.release;

import com.xshonsi.cobbleroyale.client.screen.grand.GrandLayout;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentationAdapter;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.crash.CrashRound;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression tests for P2/P3 defects discovered during Section 5/7/8 independent audits:
 * - P2-1: Funded Crash HUD displays exact server-authoritative payout multiplier from payout_permille.
 * - P3-3: GrandVisualState enforces defense-in-depth Blackjack 1-upcard privacy invariant during PLAYING.
 */
final class AuditHardeningRegressionTest {

    @Test
    void fundedCrashPresentationDisplaysExactServerPayoutMultiplierNotDecoupledAltitude() {
        int elapsed = 20;
        int alt = CrashRound.altitudeBasisAtElapsed(elapsed); // 210 (legacy altitude 2.10)
        int permille = CrashRound.grossPermilleAtElapsed(elapsed); // 970 (0.97x real payout)
        assertEquals(210, alt);
        assertEquals(970, permille);

        MinigameSnapshotPayload fundedFlying = new MinigameSnapshotPayload(
                BlockPos.ZERO, 12L, "crash", UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                MinigamePhase.PLAYING, false, 0, 1, 6, true,
                Map.of(
                        "economy_mode", "cobbledollars",
                        "economy_status", "available",
                        "wager", "100",
                        "start_tick", "100",
                        "server_tick", "120",
                        "elapsed_ticks", "20",
                        "current_altitude_basis", Integer.toString(alt),
                        "payout_permille", Integer.toString(permille),
                        "telemetry_event", "flight_tick"
                ),
                Map.of("balance", "900", "own_boarded", "true"),
                List.of(), List.of(), List.of(), List.of()
        );
        GrandPresentation pres = GrandPresentationAdapter.adapt(
                GrandLayout.Game.CRASH, fundedFlying, 2, () -> {}, () -> {}, (a, o) -> {}, null);
        assertEquals("x0.97", pres.tiles().getFirst().label().getString(),
                "Funded Crash must display exact real CobbleDollars payout multiplier (x0.97), never misleading x2.10");

        // When rider ejects at tick 100 (payout_permille = 9065 -> x9.06)
        int p100 = CrashRound.grossPermilleAtElapsed(100);
        MinigameSnapshotPayload ejected = new MinigameSnapshotPayload(
                BlockPos.ZERO, 13L, "crash", fundedFlying.sessionId(), fundedFlying.roundId(),
                MinigamePhase.PLAYING, false, 0, 1, 6, true,
                Map.of(
                        "economy_mode", "cobbledollars",
                        "economy_status", "available",
                        "wager", "100",
                        "elapsed_ticks", "100",
                        "current_altitude_basis", Integer.toString(CrashRound.altitudeBasisAtElapsed(100)),
                        "payout_permille", Integer.toString(p100)
                ),
                Map.of(
                        "balance", "900",
                        "own_boarded", "true",
                        "own_stopped_altitude", Integer.toString(CrashRound.altitudeBasisAtElapsed(100)),
                        "own_payout_permille", Integer.toString(p100)
                ),
                List.of(), List.of(), List.of(), List.of()
        );
        GrandPresentation ejectedPres = GrandPresentationAdapter.adapt(
                GrandLayout.Game.CRASH, ejected, 2, () -> {}, () -> {}, (a, o) -> {}, null);
        String expectedMult = String.format(java.util.Locale.US, "x%d.%02d", p100 / 1000, (p100 % 1000) / 10);
        assertTrue(ejectedPres.tiles().getFirst().label().getString().contains("✓ " + expectedMult),
                "Ejected Crash badge must show exact settled multiplier: " + ejectedPres.tiles().getFirst().label().getString());
    }

    @Test
    void grandVisualStateRejectsSecondDealerCardDuringPlayingBlackjack() {
        String sid = UUID.randomUUID().toString();
        String rid = UUID.randomUUID().toString();
        // Playing with 1 upcard -> allowed
        GrandVisualState valid = GrandVisualState.builder("blackjack")
                .session(sid, rid, 1L, 1L)
                .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CARD_DEAL)
                .publicCards(List.of("AS"))
                .build();
        assertEquals(1, valid.publicCards().size());

        // Playing with 2 dealer cards (leaking hole card) -> rejected fail-closed!
        assertThrows(IllegalArgumentException.class, () -> GrandVisualState.builder("blackjack")
                .session(sid, rid, 2L, 2L)
                .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CARD_DEAL)
                .publicCards(List.of("AS", "KH"))
                .build());

        // Showing with 2+ dealer cards -> allowed
        GrandVisualState showdown = GrandVisualState.builder("blackjack")
                .session(sid, rid, 3L, 3L)
                .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_SHOWDOWN)
                .publicCards(List.of("AS", "KH"))
                .build();
        assertEquals(2, showdown.publicCards().size());
    }
}
