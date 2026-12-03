package com.xshonsi.cobbleroyale.mc.block.grand;

import java.util.Objects;

/**
 * Immutable multiblock part coordinate identifier matching Codex's {@code p_x_y_z} blockstate convention.
 */
public record GrandPart(String name, int x, int y, int z) implements Comparable<GrandPart> {
    public GrandPart {
        Objects.requireNonNull(name, "name");
        if (x < 0 || y < 0 || z < 0) {
            throw new IllegalArgumentException("Negative GrandPart coordinate: " + name);
        }
    }

    public static GrandPart of(int x, int y, int z) {
        return new GrandPart("p_" + x + "_" + y + "_" + z, x, y, z);
    }

    @Override
    public int compareTo(GrandPart other) {
        int c = Integer.compare(x, other.x);
        if (c != 0) return c;
        c = Integer.compare(y, other.y);
        if (c != 0) return c;
        return Integer.compare(z, other.z);
    }

    @Override
    public String toString() {
        return name;
    }
}
