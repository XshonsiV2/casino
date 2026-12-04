package com.xshonsi.cobbleroyale.client.screen;

import com.xshonsi.cobbleroyale.game.common.GameKind;

/**
 * Pure layout solver for the reference-structured Slots, Blackjack, and Poker screens
 * across all Minecraft GUI scales (854x480 scale 4 up to 5120x2160 scale 1).
 */
public record ReferenceScreenLayout(
        TableStage.Area panel,
        TableStage.Area header,
        TableStage.Area topBar,
        TableStage.Area stage,
        TableStage.Area actionBox,
        TableStage.Area footer,
        int gap,
        int buttonHeight,
        boolean compact
) {
    public static ReferenceScreenLayout fit(int viewportWidth, int viewportHeight, GameKind kind) {
        boolean micro = viewportHeight < 150;
        boolean tight = viewportHeight < 220 || viewportWidth < 360;
        int margin = micro ? 2 : tight ? 3 : 6;
        int maxW = kind == GameKind.SLOTS ? 520 : 560;
        int maxH = 380;
        int panelW = Math.min(maxW, Math.max(176, viewportWidth - 2 * margin));
        int panelH = Math.min(maxH, Math.max(116, viewportHeight - 2 * margin));
        int left = Math.max(0, (viewportWidth - panelW) / 2);
        int top = Math.max(0, (viewportHeight - panelH) / 2);
        int pad = micro ? 4 : tight ? 5 : 8;
        int gap = micro ? 2 : tight ? 3 : 5;
        int innerX = left + pad;
        int innerW = panelW - 2 * pad;

        int headerH = micro ? 14 : tight ? 18 : 22;
        int buttonH = micro ? 13 : tight ? 16 : 19;
        boolean stackedPoker = kind == GameKind.POKER && !micro && innerW < 365;
        int topBarH = stackedPoker ? buttonH * 2 + 3 : micro ? 15 : tight ? 18 : 22;
        int footerH = micro ? 16 : tight ? 20 : 26;

        TableStage.Area panel = new TableStage.Area(left, top, panelW, panelH);
        TableStage.Area header = new TableStage.Area(innerX, top + 3, innerW, headerH);
        TableStage.Area topBar = new TableStage.Area(innerX, header.bottom() + gap, innerW, topBarH);
        TableStage.Area footer = new TableStage.Area(innerX, top + panelH - footerH - 3, innerW, footerH);

        int stageTop = topBar.bottom() + gap;

        if (kind == GameKind.SLOTS) {
            // Slots puts the prominent orange SPIN button centered inside the footer between Balance and Last Win
            int stageH = Math.max(20, footer.y() - gap - stageTop);
            TableStage.Area stage = new TableStage.Area(innerX, stageTop, innerW, stageH);
            return new ReferenceScreenLayout(panel, header, topBar, stage, new TableStage.Area(0, 0, 0, 0),
                    footer, gap, buttonH, tight);
        }

        if (kind == GameKind.BLACKJACK) {
            // Blackjack puts the full green felt in stage, with grouped action buttons on the right column
            int stageH = Math.max(20, footer.y() - gap - stageTop);
            TableStage.Area stage = new TableStage.Area(innerX, stageTop, innerW, stageH);
            int actionColW = micro ? Math.min(62, innerW / 3) : tight ? Math.min(82, innerW / 4) : Math.min(104, innerW / 4);
            int deckReserve = stageH < 100 ? 2 : stageH < 148 ? 22 : 34;
            int actionX = stage.right() - actionColW - 6;
            int actionY = stage.y() + deckReserve;
            int actionH = stage.bottom() - actionY - (micro ? 2 : 5);
            TableStage.Area actionBox = new TableStage.Area(actionX, actionY, actionColW, actionH);
            return new ReferenceScreenLayout(panel, header, topBar, stage, actionBox, footer, gap, buttonH, tight);
        }

        // Poker: action bar sits cleanly below the felt stage, above the footer
        int actionRowH = buttonH + 2;
        TableStage.Area actionBox = new TableStage.Area(innerX, footer.y() - gap - actionRowH, innerW, actionRowH);
        int stageH = Math.max(20, actionBox.y() - gap - stageTop);
        TableStage.Area stage = new TableStage.Area(innerX, stageTop, innerW, stageH);
        return new ReferenceScreenLayout(panel, header, topBar, stage, actionBox, footer, gap, buttonH, tight);
    }
}
