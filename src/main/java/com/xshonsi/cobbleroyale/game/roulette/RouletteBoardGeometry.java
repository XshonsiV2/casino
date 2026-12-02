package com.xshonsi.cobbleroyale.game.roulette;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure 2D geometry for a complete roulette betting board (zeros + 1..36 + 2:1 columns + dozens + even-money outside).
 * Grid dimensions: 14 columns wide (col 0 = zero(s), cols 1..12 = 1..36, col 13 = 2:1 columns)
 * by 5 rows tall (rows 0..3 = inside numbers, row 3 = dozens, row 4 = even-money outside).
 * Normalized coordinates (nx, ny) in [0, 1] x [0, 1] are shared identically by the 2D screen and 3D world renderer.
 */
public final class RouletteBoardGeometry {
    public static final double GRID_COLS = 14.0;
    public static final double GRID_ROWS = 5.0;

    public record OutsideBox(OutsideBet outside, double x0, double y0, double x1, double y1) {
        public double centerX() {
            return (x0 + x1) * 0.5;
        }

        public double centerY() {
            return (y0 + y1) * 0.5;
        }

        public boolean contains(double gx, double gy) {
            return gx >= x0 && gx < x1 && gy >= y0 && gy < y1;
        }
    }

    public record Anchor(
            Bet bet,
            double gx,
            double gy,
            double nx,
            double ny,
            int priority,
            double px,
            double py
    ) {}

    private static final double EPS = 1e-9;
    private static final double VERTEX_HIT_RADIUS = 0.24;
    private static final double EDGE_HIT_RADIUS = 0.28;

    private final boolean doubleZero;
    private final RouletteLayout layout;
    private final double boardX;
    private final double boardY;
    private final double boardWidth;
    private final double boardHeight;
    private final double cellWidth;
    private final double cellHeight;
    private final List<OutsideBox> outsideBoxes;
    private final List<Anchor> anchors;
    private final Map<String, Anchor> anchorByBetId;

    public RouletteBoardGeometry(boolean doubleZero, double boardX, double boardY, double boardWidth, double boardHeight) {
        if (boardWidth <= 0 || boardHeight <= 0) {
            throw new IllegalArgumentException("Board dimensions must be positive");
        }
        this.doubleZero = doubleZero;
        this.layout = RouletteLayout.forWheel(doubleZero);
        this.boardX = boardX;
        this.boardY = boardY;
        this.boardWidth = boardWidth;
        this.boardHeight = boardHeight;
        this.cellWidth = boardWidth / GRID_COLS;
        this.cellHeight = boardHeight / GRID_ROWS;
        this.outsideBoxes = buildOutsideBoxes();

        List<Anchor> built = new ArrayList<>(layout.validBets().size());
        Map<String, Anchor> byId = new LinkedHashMap<>(layout.validBets().size());
        for (Bet bet : layout.validBets().values()) {
            double[] gridPos = anchorGridPosition(bet, layout, outsideBoxes);
            double gx = gridPos[0];
            double gy = gridPos[1];
            double nx = gx / GRID_COLS;
            double ny = gy / GRID_ROWS;
            int priority = priorityOf(bet.type());
            double px = boardX + nx * boardWidth;
            double py = boardY + ny * boardHeight;
            Anchor anchor = new Anchor(bet, gx, gy, nx, ny, priority, px, py);
            built.add(anchor);
            byId.put(bet.id(), anchor);
        }
        this.anchors = List.copyOf(built);
        this.anchorByBetId = Collections.unmodifiableMap(byId);
    }

    /** Normalized [0,1]x[0,1] geometry useful for 3D felt chip positioning. */
    public static RouletteBoardGeometry normalized(boolean doubleZero) {
        return new RouletteBoardGeometry(doubleZero, 0.0, 0.0, 1.0, 1.0);
    }

    public boolean doubleZero() {
        return doubleZero;
    }

    public RouletteLayout layout() {
        return layout;
    }

    public double boardX() {
        return boardX;
    }

    public double boardY() {
        return boardY;
    }

    public double boardWidth() {
        return boardWidth;
    }

    public double boardHeight() {
        return boardHeight;
    }

    public double cellWidth() {
        return cellWidth;
    }

    public double cellHeight() {
        return cellHeight;
    }

    public List<OutsideBox> outsideBoxes() {
        return outsideBoxes;
    }

    public List<Anchor> anchors() {
        return anchors;
    }

    public Anchor anchor(String canonicalBetId) {
        return anchorByBetId.get(canonicalBetId);
    }

    public double pixelX(double gx) {
        return boardX + (gx / GRID_COLS) * boardWidth;
    }

    public double pixelY(double gy) {
        return boardY + (gy / GRID_ROWS) * boardHeight;
    }

    /**
     * Picks the best bet anchor under (mouseX, mouseY) with priority:
     * 1. Corner / First Four / Six Line / Trio (within 0.24 cell)
     * 2. Split / Street (within 0.28 cell)
     * 3. Straight pocket cell or Outside bet box containing the cursor.
     */
    public Anchor hitTest(double mouseX, double mouseY) {
        double gx = (mouseX - boardX) / cellWidth;
        double gy = (mouseY - boardY) / cellHeight;

        if (gx < -0.25 || gx > GRID_COLS + 0.1 || gy < -EDGE_HIT_RADIUS || gy > GRID_ROWS + 0.1) {
            return null;
        }

        // Inside region (including top outer edge y = 0 for streets, six-lines, and first-four)
        if (gx >= -0.05 && gx <= 13.0 && gy >= -EDGE_HIT_RADIUS && gy <= 3.0) {
            Anchor vertexHit = closestAnchor(gx, gy, 3, VERTEX_HIT_RADIUS);
            if (vertexHit != null) {
                return vertexHit;
            }
            Anchor edgeHit = closestAnchor(gx, gy, 2, EDGE_HIT_RADIUS);
            if (edgeHit != null) {
                return edgeHit;
            }
            // Containing straight pocket cell
            for (RouletteLayout.CellRect cell : layout.cells()) {
                if (gx >= cell.x0() - EPS && gx <= cell.x1() + EPS
                        && gy >= cell.y0() - EPS && gy <= cell.y1() + EPS) {
                    return anchorByBetId.get(Bet.straight(cell.pocket()).id());
                }
            }
        }

        // Outside boxes (2:1 columns, dozens, even-money)
        for (OutsideBox box : outsideBoxes) {
            if (box.contains(gx, gy)) {
                return anchorByBetId.get(Bet.outside(box.outside()).id());
            }
        }
        return null;
    }

    /** Keyboard arrow navigation between anchors. */
    public Anchor navigate(Anchor current, int dx, int dy) {
        if (anchors.isEmpty()) {
            return null;
        }
        if (current == null) {
            return anchorByBetId.get("straight:0");
        }
        Anchor best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (Anchor candidate : anchors) {
            if (candidate.equals(current)) {
                continue;
            }
            double deltaX = candidate.gx() - current.gx();
            double deltaY = candidate.gy() - current.gy();
            double primary = dx != 0 ? deltaX * dx : deltaY * dy;
            double cross = dx != 0 ? Math.abs(deltaY) : Math.abs(deltaX);
            if (primary <= 0.05) {
                continue;
            }
            // Strongly prefer staying on the same row/column while stepping to the nearest neighbor
            double score = primary + cross * 2.75;
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best != null ? best : current;
    }

    private Anchor closestAnchor(double gx, double gy, int priority, double maxRadius) {
        Anchor best = null;
        double bestDistSq = maxRadius * maxRadius;
        for (Anchor anchor : anchors) {
            if (anchor.priority() != priority) {
                continue;
            }
            double dx = gx - anchor.gx();
            double dy = gy - anchor.gy();
            double distSq = dx * dx + dy * dy;
            if (distSq <= bestDistSq) {
                bestDistSq = distSq;
                best = anchor;
            }
        }
        return best;
    }

    private static int priorityOf(BetType type) {
        return switch (type) {
            case CORNER, FIRST_FOUR, SIX_LINE, TRIO -> 3;
            case SPLIT, STREET -> 2;
            case STRAIGHT, OUTSIDE -> 1;
        };
    }

    private static List<OutsideBox> buildOutsideBoxes() {
        return List.of(
                // 2:1 Columns on the right (col 13)
                new OutsideBox(OutsideBet.THIRD_COLUMN, 13.0, 0.0, 14.0, 1.0),
                new OutsideBox(OutsideBet.SECOND_COLUMN, 13.0, 1.0, 14.0, 2.0),
                new OutsideBox(OutsideBet.FIRST_COLUMN, 13.0, 2.0, 14.0, 3.0),
                // Dozens (row 3, cols 1..13)
                new OutsideBox(OutsideBet.FIRST_DOZEN, 1.0, 3.0, 5.0, 4.0),
                new OutsideBox(OutsideBet.SECOND_DOZEN, 5.0, 3.0, 9.0, 4.0),
                new OutsideBox(OutsideBet.THIRD_DOZEN, 9.0, 3.0, 13.0, 4.0),
                // Even-money outside bets (row 4, cols 1..13)
                new OutsideBox(OutsideBet.LOW, 1.0, 4.0, 3.0, 5.0),
                new OutsideBox(OutsideBet.EVEN, 3.0, 4.0, 5.0, 5.0),
                new OutsideBox(OutsideBet.RED, 5.0, 4.0, 7.0, 5.0),
                new OutsideBox(OutsideBet.BLACK, 7.0, 4.0, 9.0, 5.0),
                new OutsideBox(OutsideBet.ODD, 9.0, 4.0, 11.0, 5.0),
                new OutsideBox(OutsideBet.HIGH, 11.0, 4.0, 13.0, 5.0)
        );
    }

    private static double[] anchorGridPosition(Bet bet, RouletteLayout layout, List<OutsideBox> outsideBoxes) {
        return switch (bet.type()) {
            case STRAIGHT -> {
                RouletteLayout.CellRect cell = Objects.requireNonNull(layout.cell(bet.pockets().getFirst()));
                yield new double[] {cell.centerX(), cell.centerY()};
            }
            case SPLIT -> {
                RouletteLayout.CellRect a = Objects.requireNonNull(layout.cell(bet.pockets().get(0)));
                RouletteLayout.CellRect b = Objects.requireNonNull(layout.cell(bet.pockets().get(1)));
                if (Math.abs(a.x1() - b.x0()) < EPS || Math.abs(b.x1() - a.x0()) < EPS) {
                    double x = Math.abs(a.x1() - b.x0()) < EPS ? a.x1() : b.x1();
                    double y = (Math.max(a.y0(), b.y0()) + Math.min(a.y1(), b.y1())) * 0.5;
                    yield new double[] {x, y};
                }
                double y = Math.abs(a.y1() - b.y0()) < EPS ? a.y1() : b.y1();
                double x = (Math.max(a.x0(), b.x0()) + Math.min(a.x1(), b.x1())) * 0.5;
                yield new double[] {x, y};
            }
            case STREET -> {
                RouletteLayout.CellRect top = Objects.requireNonNull(layout.cell(bet.pockets().getLast()));
                yield new double[] {top.centerX(), 0.0};
            }
            case SIX_LINE -> {
                RouletteLayout.CellRect firstColTop = Objects.requireNonNull(layout.cell(bet.pockets().get(2)));
                yield new double[] {firstColTop.x1(), 0.0};
            }
            case CORNER -> {
                // Shared vertex of the 4 cells
                double minX1 = Double.POSITIVE_INFINITY;
                double maxX0 = Double.NEGATIVE_INFINITY;
                double minY1 = Double.POSITIVE_INFINITY;
                double maxY0 = Double.NEGATIVE_INFINITY;
                for (Pocket pocket : bet.pockets()) {
                    RouletteLayout.CellRect c = Objects.requireNonNull(layout.cell(pocket));
                    minX1 = Math.min(minX1, c.x1());
                    maxX0 = Math.max(maxX0, c.x0());
                    minY1 = Math.min(minY1, c.y1());
                    maxY0 = Math.max(maxY0, c.y0());
                }
                yield new double[] {(minX1 + maxX0) * 0.5, (minY1 + maxY0) * 0.5};
            }
            case TRIO -> {
                if (layout.doubleZero()) {
                    // American 0-00-2 vertex at (1.0, 1.5)
                    yield new double[] {1.0, 1.5};
                }
                // European 0-1-2 at (1.0, 2.0), 0-2-3 at (1.0, 1.0)
                boolean containsOne = bet.covers(new Pocket(1));
                yield new double[] {1.0, containsOne ? 2.0 : 1.0};
            }
            case FIRST_FOUR -> new double[] {1.0, 0.0};
            case OUTSIDE -> {
                for (OutsideBox box : outsideBoxes) {
                    if (box.outside() == bet.outside()) {
                        yield new double[] {box.centerX(), box.centerY()};
                    }
                }
                throw new IllegalStateException("Missing outside box for " + bet.outside());
            }
        };
    }
}
