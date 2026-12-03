package com.xshonsi.cobbleroyale.game.slots;

import com.xshonsi.cobbleroyale.game.common.RngService;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class SlotGame {
    /** Bit 27 indicates packed 3x3 grid encoding (9 cells x 3 bits each in bits 0..26). */
    public static final int GRID_PACK_FLAG = 1 << 27;
    private static final SlotSymbol[] SYMBOLS = SlotSymbol.values();

    private final RngService rng;
    private final SlotRules rules;
    private final int totalWeight;

    public SlotGame(RngService rng, SlotRules rules) {
        this.rng = Objects.requireNonNull(rng);
        this.rules = Objects.requireNonNull(rules);
        totalWeight = rules.weights().values().stream().mapToInt(Integer::intValue).sum();
    }

    public SlotResult spin(BigInteger wager) {
        if (wager == null || wager.signum() <= 0) {
            throw new IllegalArgumentException("Wager must be positive");
        }
        List<List<SlotSymbol>> grid = new ArrayList<>(3);
        for (int reel = 0; reel < 3; reel++) {
            grid.add(List.of(draw(), draw(), draw()));
        }

        List<SlotPayline> activeLines = rules.paylines() == 1
                ? List.of(SlotPayline.MIDDLE)
                : List.of(SlotPayline.values());
        List<SlotPayline> winners = new ArrayList<>();
        int totalMultiplier = 0;
        for (SlotPayline line : activeLines) {
            SlotSymbol a = grid.get(0).get(line.rowForReel(0));
            SlotSymbol b = grid.get(1).get(line.rowForReel(1));
            SlotSymbol c = grid.get(2).get(line.rowForReel(2));
            int lineMult = 0;
            if (a == b && b == c) {
                lineMult = rules.tripleMultipliers().get(a);
            } else if (rules.pairMultiplier() > 0 && (a == b || a == c || b == c)) {
                lineMult = rules.pairMultiplier();
            }
            if (lineMult > 0) {
                winners.add(line);
                totalMultiplier = Math.addExact(totalMultiplier, lineMult);
            }
        }
        BigInteger payout = wager.multiply(BigInteger.valueOf(totalMultiplier));
        return new SlotResult(grid, winners, payout, totalMultiplier);
    }

    private SlotSymbol draw() {
        int ticket = rng.nextInt(totalWeight);
        for (SlotSymbol symbol : SYMBOLS) {
            ticket -= rules.weights().get(symbol);
            if (ticket < 0) {
                return symbol;
            }
        }
        throw new IllegalStateException("Random draw exceeded the total reel weight");
    }

    public static int packGrid(List<List<SlotSymbol>> grid) {
        int packed = GRID_PACK_FLAG;
        for (int reel = 0; reel < 3; reel++) {
            for (int row = 0; row < 3; row++) {
                int shift = (reel * 3 + row) * 3;
                packed |= (grid.get(reel).get(row).ordinal() & 0x7) << shift;
            }
        }
        return packed;
    }

    public static boolean isPackedGrid(int encoded) {
        return encoded >= 0 && (encoded & GRID_PACK_FLAG) != 0;
    }

    public static int unpackCell(int encoded, int reel, int row) {
        int shift = (reel * 3 + row) * 3;
        return Math.floorMod((encoded >>> shift) & 0x7, SYMBOLS.length);
    }

    /** Returns all winning 3-of-a-kind paylines decoded from a packed 3x3 visual result. */
    public static List<SlotPayline> winningTriplePaylines(int encoded) {
        if (!isPackedGrid(encoded)) {
            if (encoded < 0) {
                return List.of();
            }
            int a = Math.floorMod(encoded & 0xff, SYMBOLS.length);
            int b = Math.floorMod((encoded >>> 8) & 0xff, SYMBOLS.length);
            int c = Math.floorMod((encoded >>> 16) & 0xff, SYMBOLS.length);
            return (a == b && b == c) ? List.of(SlotPayline.MIDDLE) : List.of();
        }
        List<SlotPayline> winners = new ArrayList<>();
        for (SlotPayline line : SlotPayline.values()) {
            int a = unpackCell(encoded, 0, line.rowForReel(0));
            int b = unpackCell(encoded, 1, line.rowForReel(1));
            int c = unpackCell(encoded, 2, line.rowForReel(2));
            if (a == b && b == c) {
                winners.add(line);
            }
        }
        return winners;
    }
}
