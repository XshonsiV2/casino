package com.xshonsi.cobbleroyale.game.slots;

/**
 * The 5 standard paylines across the 3x3 slot grid (3 reels x 3 visible rows: 0=top, 1=middle, 2=bottom).
 * Rail markers match the symmetrical 3-2-1-2-3 layout:
 * - Marker 1: center horizontal
 * - Marker 2: top and bottom horizontals
 * - Marker 3: both diagonals
 */
public enum SlotPayline {
    MIDDLE("middle", 1, new int[]{1, 1, 1}),
    TOP("top", 2, new int[]{0, 0, 0}),
    BOTTOM("bottom", 2, new int[]{2, 2, 2}),
    DIAGONAL_DOWN("diagonal_down", 3, new int[]{0, 1, 2}),
    DIAGONAL_UP("diagonal_up", 3, new int[]{2, 1, 0});

    private final String id;
    private final int marker;
    private final int[] rows;

    SlotPayline(String id, int marker, int[] rows) {
        this.id = id;
        this.marker = marker;
        this.rows = rows;
    }

    public String id() {
        return id;
    }

    /** Symmetrical rail marker number (1 = center, 2 = top/bottom, 3 = diagonal). */
    public int marker() {
        return marker;
    }

    public int rowForReel(int reel) {
        return rows[reel];
    }

    public int mask() {
        return 1 << ordinal();
    }
}
