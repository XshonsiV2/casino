package com.xshonsi.cobbleroyale.client.screen;

import com.xshonsi.cobbleroyale.game.roulette.RouletteBoardGeometry;

/**
 * Pure layout solver for the roulette screen across all GUI scales (1..4 and auto)
 * and window sizes (854x480 up to 5120x2160). Guarantees:
 * - Wheel diameter >= 45% of usable stage height (and >= 150px when stacked).
 * - Complete 14x5 board with cell size >= 16px in both dimensions (when space permits).
 * - Automatic fallback to two tabs (Board / Wheel) on small viewports instead of shrinking the wheel.
 */
public record RouletteScreenLayout(
        TableStage.Area panel,
        TableStage.Area header,
        TableStage.Area historyBar,
        TableStage.Area stage,
        TableStage.Area wheelBox,
        int wheelDiameter,
        TableStage.Area boardBox,
        TableStage.Area controlBar,
        TableStage.Area footer,
        boolean tabbed,
        int gap,
        int buttonHeight
) {
    public static final int MIN_STACKED_WHEEL = 150;
    public static final int MIN_CELL_PX = 16;
    private static final int MIN_BOARD_WIDTH = (int) RouletteBoardGeometry.GRID_COLS * MIN_CELL_PX;   // 224
    private static final int MIN_BOARD_HEIGHT = (int) RouletteBoardGeometry.GRID_ROWS * MIN_CELL_PX;  // 80
    private static final int TOP_EDGE_PAD = 6; // Room for street/six-line anchors on y=0

    public static RouletteScreenLayout fit(int viewportWidth, int viewportHeight) {
        boolean micro = viewportHeight < 150;
        boolean ultraTight = viewportHeight < 170 || viewportWidth < 290;
        boolean tight = viewportHeight < 250 || viewportWidth < 430;
        int margin = ultraTight ? 2 : tight ? 3 : 4;
        int panelWidth = Math.min(640, Math.max(176, viewportWidth - 2 * margin));
        int panelHeight = Math.min(460, Math.max(116, viewportHeight - 2 * margin));
        int left = Math.max(0, (viewportWidth - panelWidth) / 2);
        int top = Math.max(0, (viewportHeight - panelHeight) / 2);
        int pad = ultraTight ? 4 : 6;
        int gap = micro ? 1 : ultraTight ? 2 : tight ? 3 : 4;
        int innerLeft = left + pad;
        int innerWidth = panelWidth - 2 * pad;

        int headerH = micro ? 13 : ultraTight ? 16 : tight ? 18 : 22;
        int historyH = micro ? 10 : ultraTight ? 12 : 14;
        int footerH = micro ? 15 : ultraTight ? 18 : tight ? 20 : 24;
        int buttonH = micro ? 13 : ultraTight ? 14 : tight ? 16 : 18;
        boolean twoRowControls = innerWidth < 470 && !micro;
        int controlH = twoRowControls ? buttonH * 2 + 2 : buttonH + 2;

        TableStage.Area panel = new TableStage.Area(left, top, panelWidth, panelHeight);
        TableStage.Area header = new TableStage.Area(innerLeft, top + 3, innerWidth, headerH);
        TableStage.Area historyBar = new TableStage.Area(innerLeft, header.bottom() + 2, innerWidth, historyH);
        TableStage.Area footer = new TableStage.Area(innerLeft, top + panelHeight - footerH - 3, innerWidth, footerH);
        TableStage.Area controlBar = new TableStage.Area(innerLeft, footer.y() - gap - controlH, innerWidth, controlH);

        int stageTop = historyBar.bottom() + gap;
        int stageHeight = Math.max(20, controlBar.y() - gap - stageTop);
        TableStage.Area stage = new TableStage.Area(innerLeft, stageTop, innerWidth, stageHeight);

        int requiredWheel = Math.max(MIN_STACKED_WHEEL, (int) Math.ceil(stageHeight * 0.45));
        int minStackedHeight = requiredWheel + gap + TOP_EDGE_PAD + MIN_BOARD_HEIGHT + 4;
        boolean canStack = stageHeight >= minStackedHeight && innerWidth >= MIN_BOARD_WIDTH + 8;

        if (canStack) {
            // Allocate wheel >= 46% of stageHeight (and >= 150px) while giving board generous space
            int maxWheelForBoard = stageHeight - gap - TOP_EDGE_PAD - MIN_BOARD_HEIGHT - 4;
            int targetWheel = Math.max(requiredWheel, (int) Math.ceil(stageHeight * 0.48));
            int wheelDiam = Math.min(Math.min(targetWheel, maxWheelForBoard), innerWidth - 16);
            wheelDiam = Math.max(requiredWheel, wheelDiam);
            int wheelAreaH = wheelDiam + 4;
            TableStage.Area wheelBox = new TableStage.Area(
                    stage.x() + (stage.width() - wheelDiam) / 2,
                    stage.y() + 2,
                    wheelDiam,
                    wheelDiam
            );

            int boardAvailTop = stage.y() + wheelAreaH + gap + TOP_EDGE_PAD;
            int boardAvailH = Math.max(MIN_BOARD_HEIGHT, stage.bottom() - boardAvailTop - 2);
            int boardAvailW = stage.width() - 8;
            int cellW = Math.max(MIN_CELL_PX, Math.min(38, boardAvailW / (int) RouletteBoardGeometry.GRID_COLS));
            int cellH = Math.max(MIN_CELL_PX, Math.min(28, boardAvailH / (int) RouletteBoardGeometry.GRID_ROWS));
            int boardW = cellW * (int) RouletteBoardGeometry.GRID_COLS;
            int boardH = cellH * (int) RouletteBoardGeometry.GRID_ROWS;
            int boardX = stage.x() + (stage.width() - boardW) / 2;
            int boardY = boardAvailTop + Math.max(0, (boardAvailH - boardH) / 2);
            TableStage.Area boardBox = new TableStage.Area(boardX, boardY, boardW, boardH);

            return new RouletteScreenLayout(panel, header, historyBar, stage, wheelBox, wheelDiam,
                    boardBox, controlBar, footer, false, gap, buttonH);
        }

        // Tabbed mode (Board / Wheel tabs): wheel fills the full stage height so it is NEVER shrunk below 45%!
        int tabBarH = micro ? 12 : ultraTight ? 14 : 16;
        int tabContentTop = stage.y() + tabBarH + 2;
        int tabContentH = Math.max(10, stage.bottom() - tabContentTop);
        int wheelDiam = Math.max(10, Math.min(stage.width() - 6, tabContentH - 2));
        TableStage.Area wheelBox = new TableStage.Area(
                stage.x() + (stage.width() - wheelDiam) / 2,
                tabContentTop + (tabContentH - wheelDiam) / 2,
                wheelDiam,
                wheelDiam
        );

        int topPad = micro ? 2 : TOP_EDGE_PAD;
        int boardAvailH = Math.max(5, tabContentH - topPad - 2);
        int boardAvailW = Math.max(14, stage.width() - 6);
        int cellW = Math.max(1, Math.min(34, boardAvailW / (int) RouletteBoardGeometry.GRID_COLS));
        int cellH = Math.max(1, Math.min(28, boardAvailH / (int) RouletteBoardGeometry.GRID_ROWS));
        int boardW = cellW * (int) RouletteBoardGeometry.GRID_COLS;
        int boardH = cellH * (int) RouletteBoardGeometry.GRID_ROWS;
        int boardX = stage.x() + (stage.width() - boardW) / 2;
        int boardY = tabContentTop + topPad + Math.max(0, (boardAvailH - boardH) / 2);
        TableStage.Area boardBox = new TableStage.Area(boardX, boardY, boardW, boardH);

        return new RouletteScreenLayout(panel, header, historyBar, stage, wheelBox, wheelDiam,
                boardBox, controlBar, footer, true, gap, buttonH);
    }

    public RouletteBoardGeometry boardGeometry(boolean american) {
        return new RouletteBoardGeometry(american, boardBox.x(), boardBox.y(), boardBox.width(), boardBox.height());
    }

    public boolean twoRowControls() {
        return controlBar.height() >= buttonHeight * 2 + 2;
    }
}
