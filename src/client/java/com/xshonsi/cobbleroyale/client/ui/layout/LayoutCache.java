package com.xshonsi.cobbleroyale.client.ui.layout;

import com.xshonsi.cobbleroyale.game.common.GameKind;

import java.util.function.Supplier;

/**
 * Event-invalidated layout cache preventing per-frame geometry recalculation.
 * Recomputes only when viewport dimensions, game kind, or secondary structural keys change.
 */
public final class LayoutCache<T> {
    private int lastWidth = -1;
    private int lastHeight = -1;
    private GameKind lastGame;
    private int lastVariant = Integer.MIN_VALUE;
    private T cached;
    private long hits;
    private long misses;

    public T get(int width, int height, GameKind game, int variant, Supplier<T> solver) {
        if (cached != null
                && width == lastWidth
                && height == lastHeight
                && game == lastGame
                && variant == lastVariant) {
            hits++;
            return cached;
        }
        misses++;
        lastWidth = width;
        lastHeight = height;
        lastGame = game;
        lastVariant = variant;
        cached = solver.get();
        return cached;
    }

    public void invalidate() {
        cached = null;
        lastWidth = -1;
        lastHeight = -1;
        lastVariant = Integer.MIN_VALUE;
    }

    public long hits() {
        return hits;
    }

    public long misses() {
        return misses;
    }
}
