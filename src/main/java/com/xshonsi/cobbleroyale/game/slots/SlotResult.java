package com.xshonsi.cobbleroyale.game.slots;

import java.math.BigInteger;
import java.util.List;

/**
 * Outcome of a 3x3 slot spin.
 * {@code grid} is indexed as {@code grid.get(reel).get(row)} with 3 reels and 3 rows (0=top, 1=middle, 2=bottom).
 */
public record SlotResult(
        List<List<SlotSymbol>> grid,
        List<SlotPayline> winningLines,
        BigInteger payout,
        int multiplier
) {
    public SlotResult {
        if (grid == null || grid.size() != 3 || payout == null || payout.signum() < 0 || multiplier < 0) {
            throw new IllegalArgumentException("Invalid slot result");
        }
        grid = List.of(
                List.copyOf(grid.get(0)),
                List.copyOf(grid.get(1)),
                List.copyOf(grid.get(2))
        );
        for (List<SlotSymbol> column : grid) {
            if (column.size() != 3) {
                throw new IllegalArgumentException("Each slot reel must expose 3 visible rows");
            }
        }
        winningLines = List.copyOf(winningLines);
    }

    /** Returns the 3 middle-row symbols (left to right). */
    public List<SlotSymbol> reels() {
        return List.of(grid.get(0).get(1), grid.get(1).get(1), grid.get(2).get(1));
    }

    public int winningLineMask() {
        int mask = 0;
        for (SlotPayline line : winningLines) {
            mask |= line.mask();
        }
        return mask;
    }

    /** Whether a paid line contains three golden nines. */
    public boolean jackpot() {
        return winningLines.stream().anyMatch(line ->
                grid.get(0).get(line.rowForReel(0)) == SlotSymbol.STAR
                        && grid.get(1).get(line.rowForReel(1)) == SlotSymbol.STAR
                        && grid.get(2).get(line.rowForReel(2)) == SlotSymbol.STAR);
    }

    /** Packs all 9 grid symbols into a single positive int for compact visual sync. */
    public int packGrid() {
        return SlotGame.packGrid(grid);
    }
}
