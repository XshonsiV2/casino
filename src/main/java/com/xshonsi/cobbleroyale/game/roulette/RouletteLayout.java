package com.xshonsi.cobbleroyale.game.roulette;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure geometric definition of European and American roulette table layouts.
 * All inside adjacencies (splits, corners, streets, six-lines, zero trios, first four)
 * are derived directly from pocket rectangles on the 13x3 felt grid.
 */
public final class RouletteLayout {
    public record CellRect(Pocket pocket, double x0, double y0, double x1, double y1) {
        public double centerX() {
            return (x0 + x1) * 0.5;
        }

        public double centerY() {
            return (y0 + y1) * 0.5;
        }
    }

    private static final double EPS = 1e-9;

    public static final RouletteLayout EUROPEAN = new RouletteLayout(false);
    public static final RouletteLayout AMERICAN = new RouletteLayout(true);

    private final boolean doubleZero;
    private final List<CellRect> cells;
    private final Map<Pocket, CellRect> cellByPocket;
    private final Map<String, Bet> betsById;

    private RouletteLayout(boolean doubleZero) {
        this.doubleZero = doubleZero;
        List<CellRect> builtCells = buildCells(doubleZero);
        this.cells = List.copyOf(builtCells);
        Map<Pocket, CellRect> pocketMap = new LinkedHashMap<>();
        for (CellRect cell : builtCells) {
            pocketMap.put(cell.pocket(), cell);
        }
        this.cellByPocket = Collections.unmodifiableMap(pocketMap);
        this.betsById = Collections.unmodifiableMap(generateValidBets(doubleZero, builtCells));
    }

    public static RouletteLayout forWheel(boolean doubleZero) {
        return doubleZero ? AMERICAN : EUROPEAN;
    }

    public boolean doubleZero() {
        return doubleZero;
    }

    /** All numbered and zero cells on the 13x3 grid (x in [0,13], y in [0,3]). */
    public List<CellRect> cells() {
        return cells;
    }

    public CellRect cell(Pocket pocket) {
        return cellByPocket.get(pocket);
    }

    public Map<String, Bet> validBets() {
        return betsById;
    }

    public boolean isValid(Bet bet) {
        return bet != null && bet.equals(betsById.get(bet.id()));
    }

    public Bet lookup(String canonicalId) {
        return betsById.get(canonicalId);
    }

    /**
     * Standard horizontal felt geometry:
     * - Top row (y: 0..1): 3, 6, 9, ..., 36
     * - Mid row (y: 1..2): 2, 5, 8, ..., 35
     * - Bot row (y: 2..3): 1, 4, 7, ..., 34
     * - European zero (col 0): 0 covers y: 0..3 (touches 1, 2, 3)
     * - American zeros (col 0): 00 covers top half y: 0..1.5 (touches 3, 2 and 0);
     *   0 covers bottom half y: 1.5..3 (touches 2, 1 and 00).
     */
    private static List<CellRect> buildCells(boolean doubleZero) {
        List<CellRect> result = new ArrayList<>(doubleZero ? 38 : 37);
        if (doubleZero) {
            result.add(new CellRect(new Pocket(0), 0.0, 1.5, 1.0, 3.0));
            result.add(new CellRect(Pocket.DOUBLE_ZERO, 0.0, 0.0, 1.0, 1.5));
        } else {
            result.add(new CellRect(new Pocket(0), 0.0, 0.0, 1.0, 3.0));
        }
        for (int n = 1; n <= 36; n++) {
            int col = (n - 1) / 3 + 1;
            int row = 2 - ((n - 1) % 3);
            result.add(new CellRect(new Pocket(n), col, row, col + 1.0, row + 1.0));
        }
        return result;
    }

    private static Map<String, Bet> generateValidBets(boolean doubleZero, List<CellRect> cells) {
        Map<String, Bet> valid = new LinkedHashMap<>();

        // 1. STRAIGHT: every pocket cell on the layout
        for (CellRect cell : cells) {
            register(valid, Bet.create(BetType.STRAIGHT, List.of(cell.pocket()), null));
        }

        // 2. SPLIT: every pair of cells sharing a positive-length edge segment
        for (int i = 0; i < cells.size(); i++) {
            for (int j = i + 1; j < cells.size(); j++) {
                if (shareEdge(cells.get(i), cells.get(j))) {
                    register(valid, Bet.create(BetType.SPLIT,
                            List.of(cells.get(i).pocket(), cells.get(j).pocket()), null));
                }
            }
        }

        // 3. STREET: each of the 12 number columns (col = 1..12)
        for (int col = 1; col <= 12; col++) {
            int first = (col - 1) * 3 + 1;
            register(valid, Bet.create(BetType.STREET,
                    List.of(new Pocket(first), new Pocket(first + 1), new Pocket(first + 2)), null));
        }

        // 4. CORNER: every interior 4-cell intersection among numbered cells (x = 2..12, y = 1..2)
        for (int x = 2; x <= 12; x++) {
            for (int y = 1; y <= 2; y++) {
                List<Pocket> touching = pocketsTouchingPoint(cells, x, y);
                if (touching.size() == 4) {
                    register(valid, Bet.create(BetType.CORNER, touching, null));
                }
            }
        }

        // 5. SIX_LINE: each adjacent pair of streets (col = 1..11)
        for (int col = 1; col <= 11; col++) {
            int first = (col - 1) * 3 + 1;
            List<Pocket> six = List.of(
                    new Pocket(first), new Pocket(first + 1), new Pocket(first + 2),
                    new Pocket(first + 3), new Pocket(first + 4), new Pocket(first + 5)
            );
            register(valid, Bet.create(BetType.SIX_LINE, six, null));
        }

        // 6. TRIO: geometric 3-way zero-zone vertices on the x = 1 boundary
        if (doubleZero) {
            // American: unique zero-split vertex at (1.0, 1.5) touching {0, 00, 2}
            List<Pocket> americanTrio = pocketsTouchingPoint(cells, 1.0, 1.5);
            if (americanTrio.size() == 3) {
                register(valid, Bet.create(BetType.TRIO, americanTrio, null));
            }
        } else {
            // European: 3-way vertices at (1.0, 2.0) -> {0, 1, 2} and (1.0, 1.0) -> {0, 2, 3}
            for (double y : new double[] {2.0, 1.0}) {
                List<Pocket> euroTrio = pocketsTouchingPoint(cells, 1.0, y);
                if (euroTrio.size() == 3) {
                    register(valid, Bet.create(BetType.TRIO, euroTrio, null));
                }
            }
        }

        // 7. FIRST_FOUR: European only (single 0 spanning full column 0 + street 1-2-3; basket disabled on American)
        if (!doubleZero) {
            Set<Pocket> firstFour = new LinkedHashSet<>();
            for (CellRect cell : cells) {
                if (cell.x1() <= 2.0 + EPS) {
                    firstFour.add(cell.pocket());
                }
            }
            if (firstFour.size() == 4) {
                register(valid, Bet.create(BetType.FIRST_FOUR, List.copyOf(firstFour), null));
            }
        }

        // 8. OUTSIDE: all 12 standard outside bets
        for (OutsideBet outside : OutsideBet.values()) {
            register(valid, Bet.create(BetType.OUTSIDE, outside.pockets(), outside));
        }

        return valid;
    }

    private static void register(Map<String, Bet> map, Bet bet) {
        map.put(bet.id(), bet);
    }

    static boolean shareEdge(CellRect a, CellRect b) {
        boolean touchVertical = (Math.abs(a.x1() - b.x0()) < EPS || Math.abs(b.x1() - a.x0()) < EPS)
                && Math.min(a.y1(), b.y1()) - Math.max(a.y0(), b.y0()) > EPS;
        boolean touchHorizontal = (Math.abs(a.y1() - b.y0()) < EPS || Math.abs(b.y1() - a.y0()) < EPS)
                && Math.min(a.x1(), b.x1()) - Math.max(a.x0(), b.x0()) > EPS;
        return touchVertical || touchHorizontal;
    }

    static List<Pocket> pocketsTouchingPoint(List<CellRect> cells, double x, double y) {
        List<Pocket> touching = new ArrayList<>();
        for (CellRect cell : cells) {
            if (x >= cell.x0() - EPS && x <= cell.x1() + EPS
                    && y >= cell.y0() - EPS && y <= cell.y1() + EPS) {
                touching.add(cell.pocket());
            }
        }
        touching.sort(Pocket.CANONICAL_ORDER);
        return touching;
    }
}
