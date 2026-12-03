package com.xshonsi.cobbleroyale.client.screen;

import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.roulette.RouletteBoardGeometry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TablePanelLayoutTest {
    @ParameterizedTest(name = "Roulette GUI {0}×{1} ({2})")
    @MethodSource("rouletteGuiScales")
    void rouletteLayoutMeetsWheelAndBoardInvariantsAcrossAllGuiScales(int width, int height, String label) {
        RouletteScreenLayout layout = RouletteScreenLayout.fit(width, height);
        int usableStageH = layout.stage().height();
        double wheelRatio = (double) layout.wheelDiameter() / usableStageH;
        RouletteBoardGeometry euro = layout.boardGeometry(false);
        RouletteBoardGeometry amer = layout.boardGeometry(true);

        assertAll(
                () -> assertTrue(layout.panel().x() >= 0 && layout.panel().right() <= width, "Panel within width: " + label),
                () -> assertTrue(layout.panel().y() >= 0 && layout.panel().bottom() <= height, "Panel within height: " + label),
                () -> assertTrue(layout.header().bottom() <= layout.historyBar().y(), "Header above history: " + label),
                () -> assertTrue(layout.historyBar().bottom() <= layout.stage().y(), "History above stage: " + label),
                () -> assertTrue(layout.stage().bottom() <= layout.controlBar().y(), "Stage above controls: " + label),
                () -> assertTrue(layout.controlBar().bottom() <= layout.footer().y(), "Controls above footer: " + label),
                () -> assertTrue(layout.footer().bottom() <= layout.panel().bottom(), "Footer inside panel: " + label),
                () -> assertTrue(layout.wheelBox().x() >= layout.stage().x()
                        && layout.wheelBox().right() <= layout.stage().right(), "Wheel inside stage X: " + label),
                () -> assertTrue(layout.wheelBox().y() >= layout.stage().y()
                        && layout.wheelBox().bottom() <= layout.stage().bottom(), "Wheel inside stage Y: " + label),
                () -> assertTrue(layout.boardBox().x() >= layout.stage().x()
                        && layout.boardBox().right() <= layout.stage().right(), "Board inside stage X: " + label),
                () -> assertTrue(layout.boardBox().y() >= layout.stage().y()
                        && layout.boardBox().bottom() <= layout.stage().bottom(), "Board inside stage Y: " + label),
                () -> assertTrue(wheelRatio >= 0.45,
                        "Wheel must be >= 45% of usable stage height (" + wheelRatio + ") at " + label),
                () -> {
                    if (!layout.tabbed()) {
                        assertTrue(layout.wheelDiameter() >= RouletteScreenLayout.MIN_STACKED_WHEEL,
                                "Stacked wheel >= 150px at " + label);
                        assertTrue(layout.wheelBox().bottom() <= layout.boardBox().y(),
                                "Stacked wheel must not overlap board at " + label);
                        assertTrue(euro.cellWidth() >= RouletteScreenLayout.MIN_CELL_PX,
                                "Stacked cellWidth >= 16px at " + label);
                        assertTrue(euro.cellHeight() >= RouletteScreenLayout.MIN_CELL_PX,
                                "Stacked cellHeight >= 16px at " + label);
                    }
                },
                () -> assertEquals(157, euro.anchors().size()),
                () -> assertEquals(158, amer.anchors().size())
        );
    }

    @Test
    void standardDesktopScalesStackWheelAndBoardWithoutTabs() {
        RouletteScreenLayout fhdScale2 = RouletteScreenLayout.fit(960, 540);
        assertFalse(fhdScale2.tabbed());
        assertTrue(fhdScale2.wheelDiameter() >= 150);

        RouletteScreenLayout fhdScale3 = RouletteScreenLayout.fit(640, 360);
        assertFalse(fhdScale3.tabbed());
        assertTrue(fhdScale3.wheelDiameter() >= 150);
    }

    @ParameterizedTest(name = "Reference GUI {0}×{1} ({2})")
    @MethodSource("rouletteGuiScales")
    void referenceLayoutFitsSlotsBlackjackAndPokerWithoutOverlap(int width, int height, String label) {
        for (GameKind kind : new GameKind[]{GameKind.SLOTS, GameKind.BLACKJACK, GameKind.POKER}) {
            ReferenceScreenLayout layout = ReferenceScreenLayout.fit(width, height, kind);
            assertAll(
                    () -> assertTrue(layout.panel().x() >= 0 && layout.panel().right() <= width,
                            kind + " panel within width at " + label),
                    () -> assertTrue(layout.panel().y() >= 0 && layout.panel().bottom() <= height,
                            kind + " panel within height at " + label),
                    () -> assertTrue(layout.header().bottom() <= layout.topBar().y(),
                            kind + " header above topBar at " + label),
                    () -> assertTrue(layout.topBar().bottom() <= layout.stage().y(),
                            kind + " topBar above stage at " + label),
                    () -> assertTrue(layout.stage().bottom() <= layout.footer().y(),
                            kind + " stage above footer at " + label),
                    () -> assertTrue(layout.footer().bottom() <= layout.panel().bottom(),
                            kind + " footer inside panel at " + label)
            );
            if (kind == GameKind.POKER) {
                assertTrue(layout.stage().bottom() <= layout.actionBox().y(),
                        "Poker stage above action row at " + label);
                assertTrue(layout.actionBox().bottom() <= layout.footer().y(),
                        "Poker action row above footer at " + label);
            } else if (kind == GameKind.BLACKJACK) {
                assertTrue(layout.actionBox().x() >= layout.stage().x()
                                && layout.actionBox().right() <= layout.stage().right(),
                        "Blackjack actions inside stage X at " + label);
                assertTrue(layout.actionBox().y() >= layout.stage().y()
                                && layout.actionBox().bottom() <= layout.stage().bottom(),
                        "Blackjack actions inside stage Y at " + label);
            }
        }
    }

    private static Stream<Arguments> rouletteGuiScales() {
        return Stream.of(
                Arguments.of(1920, 1080, "1920x1080 scale 1"),
                Arguments.of(960, 540, "1920x1080 scale 2"),
                Arguments.of(640, 360, "1920x1080 scale 3"),
                Arguments.of(480, 270, "1920x1080 scale 4 / auto"),
                Arguments.of(854, 480, "854x480 scale 1"),
                Arguments.of(427, 240, "854x480 scale 2 / auto"),
                Arguments.of(284, 160, "854x480 scale 3"),
                Arguments.of(213, 120, "854x480 scale 4"),
                Arguments.of(1280, 720, "1280x720 scale 1"),
                Arguments.of(3440, 1440, "3440x1440 scale 1")
        );
    }
}
