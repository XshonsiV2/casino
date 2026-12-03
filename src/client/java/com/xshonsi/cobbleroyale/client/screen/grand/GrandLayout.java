package com.xshonsi.cobbleroyale.client.screen.grand;

import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;

import java.util.ArrayList;
import java.util.List;

public record GrandLayout(UiRect shell, UiRect stage, UiRect header, UiRect readout,
                          UiRect meter, List<UiRect> tiles, List<UiRect> controls) {
    public enum Game {
        COIN_FLIP("coin_flip", 2, 1, 0x402b23, false),
        HILO("hilo", 3, 1, 0x233f46, false),
        CHUCK_A_LUCK("chuck_a_luck", 3, 3, 0x462a32, false),
        RED_DOG("red_dog", 3, 1, 0x502b37, false),
        FAN_TAN("fan_tan", 4, 1, 0x22483d, false),
        ANDAR_BAHAR("andar_bahar", 5, 3, 0x233f36, false),
        BOULE("boule", 3, 3, 0x4b3037, false),
        STUD("stud", 5, 2, 0x213e45, false),
        MINES("mines", 5, 5, 0x214639, false),
        LIMBO("limbo", 2, 1, 0x26364d, true),
        CRASH("crash", 1, 1, 0x203746, true),
        OMAHA("omaha", 5, 2, 0x253b47, false);

        private final String id;
        private final int columns;
        private final int rows;
        private final int tint;
        private final boolean hasMeter;

        Game(String id, int columns, int rows, int tint, boolean hasMeter) {
            this.id = id;
            this.columns = columns;
            this.rows = rows;
            this.tint = tint;
            this.hasMeter = hasMeter;
        }

        public String id() { return id; }
        public int tint() { return 0xff000000 | tint; }
        public int tiles() { return columns * rows; }
    }

    public static final int CONTROLS = 4;

    public static GrandLayout calculate(int width, int height, Game game) {
        int frameWidth = Math.min(444, width - 10);
        int frameHeight = Math.min(246, height - 10);
        UiRect shell = new UiRect((width - frameWidth) / 2, (height - frameHeight) / 2, frameWidth, frameHeight);
        UiRect header = new UiRect(shell.x() + 8, shell.y() + 4, shell.width() - 16, 13);
        UiRect stage = new UiRect(shell.x() + 6, header.bottom() + 1, shell.width() - 12, shell.height() - 55);
        UiRect readout = new UiRect(stage.x() + 3, stage.bottom() + 3, stage.width() - 6, 12);

        int meterHeight = game.hasMeter ? Math.min(stage.height() / 3, 24) : 0;
        UiRect meter = game.hasMeter
                ? new UiRect(stage.x() + 6, stage.bottom() - meterHeight - 4, stage.width() - 12, meterHeight)
                : UiRect.EMPTY;
        UiRect board = new UiRect(stage.x() + 4, stage.y() + 4, stage.width() - 8,
                stage.height() - 8 - meterHeight);
        int cellGap = game.rows >= 4 ? 1 : 4;
        int cellWidth = Math.min(86, (board.width() - (game.columns - 1) * cellGap) / game.columns);
        int cellHeight = Math.min(66, (board.height() - (game.rows - 1) * cellGap) / game.rows);
        int tileLeft = board.centerX() - (game.columns * cellWidth + (game.columns - 1) * cellGap) / 2;
        int tileTop = board.centerY() - (game.rows * cellHeight + (game.rows - 1) * cellGap) / 2;
        List<UiRect> tiles = new ArrayList<>(game.tiles());
        for (int row = 0; row < game.rows; row++) {
            for (int column = 0; column < game.columns; column++) {
                tiles.add(new UiRect(tileLeft + column * (cellWidth + cellGap),
                        tileTop + row * (cellHeight + cellGap), cellWidth, cellHeight));
            }
        }

        List<UiRect> controls = new ArrayList<>(CONTROLS);
        int controlWidth = (readout.width() - (CONTROLS - 1) * 4) / CONTROLS;
        for (int i = 0; i < CONTROLS; i++) {
            controls.add(new UiRect(readout.x() + i * (controlWidth + 4), readout.bottom() + 2, controlWidth, 14));
        }
        return new GrandLayout(shell, stage, header, readout, meter, List.copyOf(tiles), List.copyOf(controls));
    }
}
