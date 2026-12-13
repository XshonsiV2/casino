package com.xshonsi.cobbleroyale.client.screen.grand;

import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.crash.CrashRound;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * V3.2 runtime regression checks for Crash telemetry graph adaptation, strict server-confirmed
 * altitude clamping (zero future speculation), and full 8-resolution x 4-scale layout matrix.
 */
final class GrandV32RuntimeRegressionTest {

    @Test
    void crashPresentationBuildsMonotonicConfirmedCurveAndClampsClientInterpolation() {
        int elapsed = 40;
        int confirmedAlt = CrashRound.altitudeBasisAtElapsed(elapsed); // 340 = x3.40
        MinigameSnapshotPayload flying = new MinigameSnapshotPayload(
                BlockPos.ZERO, 7L, "crash", UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                MinigamePhase.PLAYING, false, 15, 2, 6, true,
                Map.of(
                        "start_tick", "100",
                        "server_tick", Integer.toString(100 + elapsed),
                        "elapsed_ticks", Integer.toString(elapsed),
                        "current_altitude_basis", Integer.toString(confirmedAlt),
                        "telemetry_event", "flight_tick"
                ),
                Map.of("own_boarded", "true"),
                List.of(), List.of(), List.of(), List.of()
        );

        GrandPresentation pres = GrandPresentationAdapter.adapt(
                GrandLayout.Game.CRASH, flying, 2, () -> {}, () -> {}, (a, o) -> {}, null);
        assertEquals(1, pres.tiles().size());
        assertEquals("x3.40", pres.tiles().getFirst().label().getString());
        assertNotNull(pres.meter(), "Active Crash must produce a telemetry meter");
        assertTrue(pres.meter().samples().size() >= 10, "Curve must have multi-point history");
        assertNull(pres.meter().target(), "No eject marker while rider is still aboard");
        for (int i = 1; i < pres.meter().samples().size(); i++) {
            assertTrue(pres.meter().samples().get(i) >= pres.meter().samples().get(i - 1),
                    "Confirmed trajectory must be monotonically non-decreasing");
        }

        // Client interpolation attempting to exceed server-confirmed altitude MUST be clamped!
        GrandPresentationAdapter.CrashTelemetry inflated = new GrandPresentationAdapter.CrashTelemetry(
                confirmedAlt + 500, List.of(0.0, 0.5));
        GrandPresentation clamped = GrandPresentationAdapter.adapt(
                GrandLayout.Game.CRASH, flying, 2, () -> {}, () -> {}, (a, o) -> {}, null, inflated);
        assertEquals("x3.40", clamped.tiles().getFirst().label().getString(),
                "Client display must NEVER invent altitudes above server-confirmed value");

        // Rider eject marker appears once own_stopped_altitude is confirmed
        MinigameSnapshotPayload ejected = new MinigameSnapshotPayload(
                BlockPos.ZERO, 8L, "crash", flying.sessionId(), flying.roundId(),
                MinigamePhase.PLAYING, false, 35, 2, 6, true,
                flying.publicFields(),
                Map.of("own_boarded", "true", "own_stopped_altitude", "210", "own_round_points", "20"),
                List.of(), List.of(), List.of(), List.of()
        );
        GrandPresentation afterEject = GrandPresentationAdapter.adapt(
                GrandLayout.Game.CRASH, ejected, 2, () -> {}, () -> {}, (a, o) -> {}, null);
        assertNotNull(afterEject.meter().target(), "Ejected rider must have horizontal marker on Crash graph");
        assertEquals(GrandPresentationAdapter.normalizeCrashAltitude(210), afterEject.meter().target(), 0.0001);
        assertEquals(GrandPresentation.Icon.CHECK, afterEject.tiles().getFirst().icon());
    }

    @Test
    void allTwelveGrandLayoutsPassFullEightResolutionByFourScaleMatrixWithoutOverlap() {
        int[][] screens = {
                {854, 480}, {1280, 720}, {1366, 768}, {1920, 1080},
                {2560, 1440}, {3440, 1440}, {3840, 2160}, {800, 480}
        };
        int checked = 0;
        for (int[] screen : screens) {
            for (int scale = 1; scale <= 4; scale++) {
                int width = Math.ceilDiv(screen[0], scale);
                int height = Math.ceilDiv(screen[1], scale);
                for (GrandLayout.Game game : GrandLayout.Game.values()) {
                    GrandLayout ui = GrandLayout.calculate(width, height, game);
                    assertTrue(new UiRect(0, 0, width, height).containsRect(ui.shell()),
                            "Shell within viewport for " + game.id() + " at " + width + "x" + height);
                    assertEquals(game.tiles(), ui.tiles().size());
                    assertEquals(GrandLayout.CONTROLS, ui.controls().size());
                    if (game == GrandLayout.Game.CRASH && height >= 240) {
                        assertTrue(ui.meter().height() >= 60,
                                "Crash telemetry graph must have generous height at normal scale: " + ui.meter().height());
                    }
                    var regions = new ArrayList<UiRect>(ui.tiles());
                    regions.addAll(ui.controls());
                    regions.add(ui.header());
                    regions.add(ui.readout());
                    regions.add(ui.wagerBar());
                    regions.add(ui.previous());
                    regions.add(ui.next());
                    ui.captions().forEach(c -> regions.add(c.bounds()));
                    if (!ui.meter().isEmpty()) {
                        regions.add(ui.meter());
                    }
                    for (int i = 0; i < regions.size(); i++) {
                        UiRect item = regions.get(i);
                        assertFalse(item.isEmpty(), "Non-empty rect for " + game.id());
                        assertTrue(ui.shell().containsRect(item), "Contained in shell for " + game.id());
                        for (int j = 0; j < i; j++) {
                            assertFalse(item.overlaps(regions.get(j)),
                                    "Zero overlaps for " + game.id() + " at " + width + "x" + height);
                        }
                    }
                    checked++;
                }
            }
        }
        assertEquals(384, checked);
    }
}
