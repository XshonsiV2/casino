package com.xshonsi.cobbleroyale.client.screen;

record TablePanelLayout(
    int left, int top, int width, int height, int gap, int buttonHeight,
    int columns, int actionRows, int actionsTop, int footerTop, int footerHeight,
    int headerBottom, int inputFieldHeight, boolean inlineInput, int statusTop, int statusBottom
) {
    private static final int PREFERRED_STATUS_HEIGHT = 50;

    static TablePanelLayout fit(int viewportWidth, int viewportHeight, int controls, boolean hasInput) {
        boolean tight = viewportHeight < 145;
        boolean compact = viewportWidth < 256 || viewportHeight < 190;
        int margin = tight ? 2 : compact ? 3 : 5;
        int width = Math.min(452, viewportWidth - 2 * margin);
        int height = Math.min(364, viewportHeight - 2 * margin);
        int left = (viewportWidth - width) / 2;
        int top = (viewportHeight - height) / 2;
        int gap = tight ? 3 : compact ? 4 : 6;
        int buttonHeight = tight ? 17 : compact ? 18 : 20;
        int columns = width >= 406 ? 3 : 2;
        int footerHeight = tight ? 21 : 26;
        int footerTop = top + height - footerHeight - gap;
        int headerBottom = top + (tight ? 22 : 30);
        int inputFieldHeight = tight ? 16 : 19;
        int inputHeight = hasInput ? inputFieldHeight + gap + (tight ? 0 : 13) : 0;
        int statusTop = headerBottom + inputHeight;
        int availableRows = (footerTop - statusTop - 2 * gap - PREFERRED_STATUS_HEIGHT)
            / (buttonHeight + gap);
        int maxRows = Math.max(1, Math.min(2, availableRows));
        int occupiedRows = Math.min(maxRows, (controls + columns - 1) / columns);
        int actionsTop = footerTop - gap - occupiedRows * (buttonHeight + gap);
        return new TablePanelLayout(
            left, top, width, height, gap, buttonHeight, columns, maxRows, actionsTop, footerTop,
            footerHeight, headerBottom, inputFieldHeight, tight, statusTop, Math.max(statusTop, actionsTop - gap)
        );
    }
}
