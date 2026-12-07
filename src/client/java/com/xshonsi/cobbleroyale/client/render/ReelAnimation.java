package com.xshonsi.cobbleroyale.client.render;

import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotPayline;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public final class ReelAnimation {
    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "textures/gui/slot_symbols.png");
    public static final int SYMBOL_SIZE = 24;
    public static final int ATLAS_WIDTH = 128;
    public static final int ATLAS_HEIGHT = 32;
    public static final int REELS = 3;
    private static final int SYMBOLS = SlotSymbol.values().length;
    private static final int JACKPOT = SlotSymbol.STAR.ordinal();

    public record Frame(int index, float offset, boolean rolling, int top, int middle, int bottom) {
        public Frame(int index, float offset, boolean rolling) {
            this(index, offset, rolling, -1, -1, -1);
        }

        public int symbol(int row) {
            if (!rolling && top >= 0 && middle >= 0 && bottom >= 0) {
                return switch (row) {
                    case -1 -> top;
                    case 0 -> middle;
                    case 1 -> bottom;
                    default -> Math.floorMod(index + row, SYMBOLS);
                };
            }
            return Math.floorMod(index + row, SYMBOLS);
        }
    }

    private ReelAnimation() {}

    public static Frame frame(int reel, int phase, int result, float progress) {
        boolean gridPacked = SlotGame.isPackedGrid(result);
        int top = gridPacked ? SlotGame.unpackCell(result, reel, 0) : -1;
        int target = result < 0 ? reel
                : gridPacked ? SlotGame.unpackCell(result, reel, 1)
                : Math.floorMod((result >>> (reel * Byte.SIZE)) & 0xff, SYMBOLS);
        int bottom = gridPacked ? SlotGame.unpackCell(result, reel, 2) : -1;

        float staggered = progress / (.76F + reel * .12F);
        if (phase != 1 || staggered >= 1) {
            return new Frame(target, 0, false, top, target, bottom);
        }
        int distance = (2 + reel) * SYMBOLS + Math.floorMod(target - reel, SYMBOLS);
        float position = reel + distance * easeOut(staggered);
        int step = (int) Math.floor(position);
        return new Frame(step, position - step, true, -1, -1, -1);
    }

    public static List<SlotPayline> winningLines(GrandVisualState visual) {
        if (!hasRevealedResult(visual)) {
            return List.of();
        }
        int mask = visual.intField(GrandVisualState.SLOTS_WINNING_LINE_MASK, -1);
        if (mask < 0) {
            return SlotGame.winningTriplePaylines(visual.visualResult());
        }
        List<SlotPayline> lines = new ArrayList<>();
        for (SlotPayline line : SlotPayline.values()) {
            if ((mask & line.mask()) != 0) {
                lines.add(line);
            }
        }
        return lines;
    }

    public static boolean jackpot(GrandVisualState visual) {
        if (!hasRevealedResult(visual)) {
            return false;
        }
        if (visual.ints().containsKey(GrandVisualState.SLOTS_WINNING_LINE_MASK)) {
            return visual.intField("jackpot", 0) == 1;
        }
        return jackpot(visual.visualResult());
    }

    private static boolean hasRevealedResult(GrandVisualState visual) {
        return visual != null && visual.visualPhase() == 2 && visual.visualResult() >= 0;
    }

    public static boolean jackpot(int result) {
        if (result < 0) {
            return false;
        }
        if (SlotGame.isPackedGrid(result)) {
            for (SlotPayline line : SlotGame.winningTriplePaylines(result)) {
                if (SlotGame.unpackCell(result, 0, line.rowForReel(0)) == JACKPOT) {
                    return true;
                }
            }
            return false;
        }
        return result == (JACKPOT | JACKPOT << 8 | JACKPOT << 16);
    }

    public static float easeOut(float progress) {
        float remaining = 1 - Math.clamp(progress, 0, 1);
        return 1 - remaining * remaining * remaining;
    }
}
