package com.xshonsi.cobbleroyale.client.ui.layout;

/**
 * Immutable integer rectangle for responsive UI layout and hit testing.
 */
public record UiRect(int x, int y, int width, int height) {
    public static final UiRect EMPTY = new UiRect(0, 0, 0, 0);

    public int right() {
        return x + width;
    }

    public int bottom() {
        return y + height;
    }

    public int centerX() {
        return x + width / 2;
    }

    public int centerY() {
        return y + height / 2;
    }

    public boolean isEmpty() {
        return width <= 0 || height <= 0;
    }

    public boolean contains(double px, double py) {
        return px >= x && px < right() && py >= y && py < bottom();
    }

    public boolean overlaps(UiRect other) {
        if (isEmpty() || other.isEmpty()) {
            return false;
        }
        return x < other.right() && right() > other.x && y < other.bottom() && bottom() > other.y;
    }

    public boolean containsRect(UiRect inner) {
        if (inner.isEmpty()) {
            return true;
        }
        return inner.x >= x && inner.y >= y && inner.right() <= right() && inner.bottom() <= bottom();
    }

    public UiRect inset(int pad) {
        return new UiRect(x + pad, y + pad, Math.max(0, width - 2 * pad), Math.max(0, height - 2 * pad));
    }
}
