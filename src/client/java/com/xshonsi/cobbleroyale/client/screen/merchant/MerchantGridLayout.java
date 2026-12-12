package com.xshonsi.cobbleroyale.client.screen.merchant;

import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;

record MerchantGridLayout(UiRect frame, UiRect showcase, int gridWidth) {
    static final int COLUMNS = 3;
    static final int CAPACITY = 6;
    private static final int GAP = 5;

    static MerchantGridLayout fit(int width, int height) {
        int panelWidth = Math.min(510, width - 12);
        int panelHeight = Math.min(306, height - 12);
        UiRect frame = new UiRect((width - panelWidth) / 2, (height - panelHeight) / 2, panelWidth, panelHeight);
        int detailWidth = Math.clamp((panelWidth - 22) / 3, 100, 161);
        int cardAreaTop = frame.y() + 49;
        UiRect showcase = new UiRect(frame.right() - 11 - detailWidth, cardAreaTop,
                detailWidth, frame.bottom() - 24 - cardAreaTop);
        return new MerchantGridLayout(frame, showcase, panelWidth - 22 - detailWidth - 7);
    }

    UiRect card(int index) {
        if (index < 0 || index >= CAPACITY) {
            throw new IndexOutOfBoundsException(index);
        }
        int column = index % COLUMNS;
        int row = index / COLUMNS;
        int width = (gridWidth - 2 * GAP) / COLUMNS;
        int extra = (gridWidth - 2 * GAP) % COLUMNS;
        int x = frame.x() + 11 + column * (width + GAP) + Math.min(column, extra);
        int rowHeight = (showcase.height() - GAP) / 2;
        int y = showcase.y() + row * (rowHeight + GAP);
        int end = row == 0 ? y + rowHeight : showcase.bottom();
        return new UiRect(x, y, width + (column < extra ? 1 : 0), end - y);
    }
}
