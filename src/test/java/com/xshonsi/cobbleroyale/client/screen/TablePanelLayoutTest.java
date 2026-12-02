package com.xshonsi.cobbleroyale.client.screen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TablePanelLayoutTest {
    @ParameterizedTest(name = "{0}×{1}, {2} controls, input={3}")
    @MethodSource("viewports")
    void fitsStatusAndControls(int width, int height, int controls, boolean hasInput) {
        TablePanelLayout layout = TablePanelLayout.fit(width, height, controls, hasInput);
        int occupiedRows = Math.min(layout.actionRows(), (controls + layout.columns() - 1) / layout.columns());
        int actionsBottom = layout.actionsTop() + occupiedRows * (layout.buttonHeight() + layout.gap());

        TableStage.Layout content = TableStage.Layout.fit(layout);

        assertAll(
                () -> assertTrue(content.info().height() >= 20 && content.info().bottom() <= layout.statusBottom()),
                () -> assertTrue(content.play().right() <= content.info().x()
                        || content.play().bottom() <= content.info().y()),
                () -> assertTrue(layout.left() >= 0 && layout.left() + layout.width() <= width),
                () -> assertTrue(layout.top() >= 0 && layout.top() + layout.height() <= height),
                () -> assertTrue(layout.footerTop() + layout.footerHeight() <= layout.top() + layout.height()),
                () -> assertTrue(actionsBottom <= layout.footerTop()),
                () -> assertTrue(!hasInput || layout.headerBottom() + (layout.inlineInput() ? 0 : 13)
                        + layout.inputFieldHeight() <= layout.statusTop()),
                () -> assertTrue(layout.statusTop() + 20 <= layout.statusBottom()),
                () -> assertTrue(layout.statusBottom() < layout.actionsTop())
        );
    }

    @Test
    void clickableRouletteBoardKeepsDoubleZeroExclusiveToTheAmericanWheel() {
        var area = new TableStage.Area(0, 0, 260, 64);
        var european = TableStage.Board.fit(area, false);
        var american = TableStage.Board.fit(area, true);
        assertEquals("0", european.at(european.x() + 1, european.y() + 30));
        assertEquals("0", american.at(american.x() + 1, american.y() + 4));
        assertEquals("00", american.at(american.x() + 1, american.y() + 30));
        assertEquals("36", american.at(american.x() + american.cell() * 12, american.y()));
        assertEquals("34", american.at(american.x() + american.cell() * 12, american.y() + 38));
        assertNull(american.at(american.x() + american.cell() * 13, american.y()));

        var stacked = TableStage.Board.fit(new TableStage.Area(12, 4, 300, 140), true);
        assertTrue(stacked.stacked());
        assertEquals("00", stacked.at(stacked.x() + 1, stacked.y() + 30));
        assertEquals("17", stacked.at(stacked.x() + stacked.cell() * 6, stacked.y() + 18));
    }

    private static Stream<Arguments> viewports() {
        int[][] sizes = {
                {180, 120}, {240, 160}, {256, 189}, {320, 240}, {426, 240}, {480, 270},
                {640, 360}, {860, 360}, {960, 540}, {1920, 1080}, {3440, 1440}, {5120, 2160}
        };
        Stream.Builder<Arguments> arguments = Stream.builder();
        for (int[] size : sizes) {
            for (int controls : new int[] {0, 1, 2, 6, 14, 64}) {
                arguments.add(Arguments.of(size[0], size[1], controls, false));
                if (controls > 0) {
                    arguments.add(Arguments.of(size[0], size[1], controls, true));
                }
            }
        }
        return arguments.build();
    }
}
