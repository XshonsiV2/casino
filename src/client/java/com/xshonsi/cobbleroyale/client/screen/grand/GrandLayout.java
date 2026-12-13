package com.xshonsi.cobbleroyale.client.screen.grand;

import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;

import java.util.ArrayList;
import java.util.List;

public record GrandLayout(UiRect shell, UiRect stage, UiRect header, UiRect readout, UiRect wagerBar,
                          UiRect meter, List<UiRect> tiles, List<UiRect> controls,
                          List<Caption> captions, UiRect previous, UiRect next) {
    public enum Game {
        COIN_FLIP("coin_flip", 2, 0x221936, 0xF5D06A),
        HILO("hilo", 3, 0x2C152B, 0xF2C85B),
        CHUCK_A_LUCK("chuck_a_luck", 9, 0x15223D, 0x5AD8FF),
        RED_DOG("red_dog", 3, 0x3A161F, 0xF59348),
        FAN_TAN("fan_tan", 4, 0x301A24, 0xF5D06A),
        ANDAR_BAHAR("andar_bahar", 15, 0x27173D, 0xD68CFF),
        BOULE("boule", 9, 0x162636, 0x64E6D6),
        STUD("stud", 10, 0x12382E, 0xF5CC56),
        MINES("mines", 25, 0x1B1436, 0x72CCFF),
        LIMBO("limbo", 2, 0x24123C, 0xCF78FF),
        CRASH("crash", 1, 0x141430, 0xFF6BBF),
        OMAHA("omaha", 10, 0x23163B, 0xF5D06A);

        private final String id;
        private final int tiles;
        private final int tint;
        private final int accent;

        Game(String id, int tiles, int tint, int accent) {
            this.id = id;
            this.tiles = tiles;
            this.tint = tint;
            this.accent = accent;
        }

        public String id() { return id; }
        public int tint() { return 0xff000000 | tint; }
        public int accent() { return 0xff000000 | accent; }
        public int tiles() { return tiles; }
    }

    public record Caption(String key, UiRect bounds) {}

    public static final int CONTROLS = 4;

    public static GrandLayout calculate(int width, int height, Game game) {
        int frameWidth = Math.min(456, width - 8);
        int frameHeight = Math.min(260, height - 8);
        UiRect shell = new UiRect((width - frameWidth) / 2, (height - frameHeight) / 2, frameWidth, frameHeight);
        UiRect header = new UiRect(shell.x()+8, shell.y()+4, shell.width()-16, 13);
        UiRect stage = new UiRect(shell.x()+5, header.bottom()+1, shell.width()-10, shell.height()-70);
        UiRect readout = new UiRect(stage.x()+3, stage.bottom()+3, stage.width()-6, 11);
        UiRect wagerBar = new UiRect(readout.x(), readout.bottom()+2, readout.width(), 14);
        UiRect board = stage.inset(4);
        List<UiRect> tiles = new ArrayList<>(game.tiles());
        List<Caption> captions = new ArrayList<>(3);
        UiRect meter = UiRect.EMPTY;

        switch (game) {
            case COIN_FLIP -> tiles.addAll(row(board, 2, 54, 54, Math.min(22, board.width()/9)));
            case HILO -> lecterns(tiles, board, true);
            case RED_DOG -> lecterns(tiles, board, false);
            case CHUCK_A_LUCK -> {
                List<UiRect> bands = bands(board, 2);
                tiles.addAll(row(bands.get(0), 3, 43, 38, 5));
                tiles.addAll(row(bands.get(1), 6, 36, 28, 3));
            }
            case FAN_TAN -> tiles.addAll(row(board, 4, 51, 44, 4));
            case ANDAR_BAHAR -> {
                List<UiRect> bands = bands(board, 3);
                tiles.addAll(row(bands.get(0), 5, 63, 36, 4));
                strip(tiles, bands.get(1), 68, 43);
                strip(tiles, bands.get(2), 68, 43);
            }
            case BOULE -> wheel(tiles, board);
            case STUD, OMAHA -> {
                List<UiRect> bands = bands(board, 2);
                captionRow(tiles, captions, bands.get(0), game == Game.STUD ? "dealer" : "community", false);
                captionRow(tiles, captions, bands.get(1), "hand", game == Game.OMAHA);
            }
            case MINES -> {
                int size = Math.min(30, Math.min(board.width()-4, board.height()-4) / 5);
                int top = board.centerY()-(size*5+4)/2;
                for (int y = 0; y < 5; y++) {
                    tiles.addAll(row(new UiRect(board.x(), top+y*(size+1), board.width(), size), 5, size, size, 1));
                }
            }
            case LIMBO -> {
                int meterHeight = Math.min(24, board.height() / 3);
                int meterWidth = Math.min(274, board.width() - 8);
                meter = new UiRect(board.centerX() - meterWidth / 2, board.bottom() - meterHeight, meterWidth, meterHeight);
                UiRect reading = new UiRect(board.x(), board.y(), board.width(), meter.y() - board.y() - 3);
                int cardH = Math.min(reading.height(), 92);
                int capH = Math.min(12, Math.max(8, cardH / 4));
                List<UiRect> values = row(reading, 2, 118, cardH, 8);
                for (int i = 0; i < values.size(); i++) {
                    UiRect rect = values.get(i);
                    captions.add(new Caption(i == 0 ? "target" : "result",
                            new UiRect(rect.x(), rect.y(), rect.width(), capH)));
                    tiles.add(new UiRect(rect.x(), rect.y() + capH, rect.width(), rect.height() - capH));
                }
            }
            case CRASH -> {
                int gap = 3;
                int readingHeight = Math.clamp(board.height() / 4, 14, 40);
                int meterHeight = Math.max(14, board.height() - readingHeight - gap);
                if (readingHeight + gap + meterHeight > board.height()) {
                    readingHeight = Math.max(8, board.height() - gap - meterHeight);
                }
                int meterWidth = board.width() - 4;
                UiRect reading = new UiRect(board.x(), board.y(), board.width(), readingHeight);
                meter = new UiRect(board.centerX() - meterWidth / 2, reading.bottom() + gap, meterWidth, meterHeight);
                tiles.addAll(row(reading, 1, meterWidth, readingHeight, 0));
            }
        }

        int barY = wagerBar.bottom()+3;
        UiRect previous = new UiRect(readout.x(), barY, 13, 14);
        UiRect next = new UiRect(readout.right()-13, barY, 13, 14);
        List<UiRect> controls = row(new UiRect(previous.right()+3, barY, next.x()-previous.right()-6, 14),
                CONTROLS, 100, 14, 3);
        return new GrandLayout(shell, stage, header, readout, wagerBar, meter, List.copyOf(tiles), controls,
                List.copyOf(captions), previous, next);
    }

    private static List<UiRect> row(UiRect area, int count, int maxWidth, int maxHeight, int gap) {
        int width = Math.min(maxWidth, (area.width() - (count-1)*gap)/count);
        int height = Math.min(maxHeight, area.height());
        int left = area.centerX() - (width*count + gap*(count-1))/2;
        int top = area.centerY()-height/2;
        List<UiRect> cells = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            cells.add(new UiRect(left+i*(width+gap), top, width, height));
        }
        return List.copyOf(cells);
    }

    private static List<UiRect> bands(UiRect area, int count) {
        List<UiRect> result = new ArrayList<>(count);
        int height = (area.height()-(count-1)*3)/count;
        for (int i = 0; i < count; i++) {
            result.add(new UiRect(area.x(), area.y()+i*(height+3), area.width(), height));
        }
        return result;
    }

    private static void lecterns(List<UiRect> tiles, UiRect area, boolean compactSides) {
        List<UiRect> blocks = row(area, 3, 77, compactSides ? 76 : 62, 5);
        for (int i = 0; i < 3; i++) {
            UiRect rect = blocks.get(i);
            tiles.add(compactSides == (i == 1) ? rect : rect.inset(Math.min(6, rect.height()/8)));
        }
    }

    private static void strip(List<UiRect> tiles, UiRect row, int labelMax, int cardMax) {
        int gap = 3;
        int labelWidth = Math.min(labelMax, row.width()/3);
        int cardWidth = Math.min(cardMax, (row.width()-labelWidth-4*gap)/4);
        int cellHeight = Math.min(row.height(), 46);
        int top = row.centerY() - cellHeight / 2;
        int left = row.centerX()-(labelWidth+4*(cardWidth+gap))/2;
        tiles.add(new UiRect(left, top, labelWidth, cellHeight));
        for (int i = 0; i < 4; i++) {
            tiles.add(new UiRect(left+labelWidth+gap+i*(cardWidth+gap), top, cardWidth, cellHeight));
        }
    }

    private static void captionRow(List<UiRect> tiles, List<Caption> captions, UiRect row,
                                   String key, boolean pot) {
        int labelWidth = Math.min(75, row.width()/3);
        captions.add(new Caption(key, new UiRect(row.x(), row.y(), labelWidth-4, row.height())));
        UiRect cards = new UiRect(row.x()+labelWidth, row.y(), row.width()-labelWidth, row.height());
        if (!pot) {
            tiles.addAll(row(cards, 5, 55, 51, 3));
            return;
        }
        int potWidth = Math.min(72, cards.width()/3);
        UiRect hand = new UiRect(cards.x(), cards.y(), cards.width()-potWidth-4, cards.height());
        tiles.addAll(row(hand, 4, 48, 51, 3));
        tiles.add(new UiRect(hand.right()+4, cards.y(), potWidth, cards.height()));
    }

    private static void wheel(List<UiRect> tiles, UiRect area) {
        int rx = Math.min(86, area.width()/3);
        int ry = Math.min(58, area.height()/3);
        int w = Math.min(45, rx/2);
        int h = Math.min(29, area.height()/4);
        int[] x = {-rx*3/4, 0, rx*3/4, -rx, 0, rx, -rx*3/4, 0, rx*3/4};
        int[] y = {-ry, -ry, -ry, 0, 0, 0, ry, ry, ry};
        for (int i = 0; i < x.length; i++) {
            tiles.add(new UiRect(area.centerX()+x[i]-w/2, area.centerY()+y[i]-h/2, w, h));
        }
    }
}
