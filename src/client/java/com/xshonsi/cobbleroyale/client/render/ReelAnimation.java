package com.xshonsi.cobbleroyale.client.render;

import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import net.minecraft.resources.ResourceLocation;

public final class ReelAnimation {
    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "textures/gui/slot_symbols.png");
    public static final int SYMBOL_SIZE = 24;
    public static final int ATLAS_WIDTH = 128;
    public static final int ATLAS_HEIGHT = 32;
    public static final int REELS = 3;
    private static final int SYMBOLS = SlotSymbol.values().length;
    private static final int JACKPOT = SlotSymbol.STAR.ordinal();

    public record Frame(int index, float offset, boolean rolling) {
        public int symbol(int row) {
            return Math.floorMod(index + row, SYMBOLS);
        }
    }

    private ReelAnimation() {}

    public static Frame frame(int reel, int phase, int result, float progress) {
        int target = result < 0 ? reel : Math.floorMod((result >>> (reel * Byte.SIZE)) & 0xff, SYMBOLS);
        float staggered = progress / (.76F + reel * .12F);
        if (phase != 1 || staggered >= 1) {
            return new Frame(target, 0, false);
        }
        int distance = (2 + reel) * SYMBOLS + Math.floorMod(target - reel, SYMBOLS);
        float position = reel + distance * easeOut(staggered);
        int step = (int) Math.floor(position);
        return new Frame(step, position - step, true);
    }

    public static boolean jackpot(int result) {
        return result == (JACKPOT | JACKPOT << 8 | JACKPOT << 16);
    }

    public static float easeOut(float progress) {
        float remaining = 1 - Math.clamp(progress, 0, 1);
        return 1 - remaining * remaining * remaining;
    }
}
