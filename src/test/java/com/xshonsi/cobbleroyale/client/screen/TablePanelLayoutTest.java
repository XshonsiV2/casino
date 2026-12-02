package com.xshonsi.cobbleroyale.client.screen;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TablePanelLayoutTest {
    @ParameterizedTest(name = "{0}×{1}, {2} controls, input={3}")
    @MethodSource("viewports")
    void fitsStatusAndControls(int width, int height, int controls, boolean hasInput) {
        TablePanelLayout layout = TablePanelLayout.fit(width, height, controls, hasInput);
        int occupiedRows = Math.min(layout.actionRows(), (controls + layout.columns() - 1) / layout.columns());
        int actionsBottom = layout.actionsTop() + occupiedRows * (layout.buttonHeight() + layout.gap());

        assertAll(
                () -> assertTrue(layout.left() >= 0 && layout.left() + layout.width() <= width),
                () -> assertTrue(layout.top() >= 0 && layout.top() + layout.height() <= height),
                () -> assertTrue(layout.footerTop() + layout.buttonHeight() <= layout.top() + layout.height()),
                () -> assertTrue(actionsBottom <= layout.footerTop()),
                () -> assertTrue(!hasInput || layout.inputTop() + 12 + layout.inputFieldHeight() <= layout.actionsTop()),
                () -> assertTrue(layout.statusTop() + 20 <= layout.statusBottom()),
                () -> assertTrue(layout.statusBottom() < layout.inputTop())
        );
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
