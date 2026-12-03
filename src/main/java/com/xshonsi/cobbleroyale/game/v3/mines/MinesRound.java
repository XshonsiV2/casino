package com.xshonsi.cobbleroyale.game.v3.mines;

import com.xshonsi.cobbleroyale.game.common.RngService;

import java.util.BitSet;
import java.util.Objects;

/**
 * Pure domain engine for Mines · Emerald Vault (5x5 board, indices 0..24).
 * Server places hidden hazards via Fisher-Yates; snapshots expose ONLY public unrevealed/safe tiles while playing.
 * Bounded flat symbolic points per safe tile (no wagers, no monetary payout multipliers).
 */
public final class MinesRound {
    public static final int GRID_SIZE = 5;
    public static final int CELL_COUNT = GRID_SIZE * GRID_SIZE;
    public static final int MIN_HAZARDS = 1;
    public static final int MAX_HAZARDS = 10;
    public static final int DEFAULT_HAZARDS = 5;
    public static final int POINTS_PER_SAFE = 10;
    public static final int CLEAR_BONUS = 50;
    public static final int MAX_ROUND_POINTS = 250;

    public enum Outcome {
        SAFE("safe"),
        HAZARD("hazard"),
        FINISHED("finished"),
        VAULT_CLEARED("vault_cleared");

        private final String id;

        Outcome(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    private final int hazardCount;
    private final BitSet hazards = new BitSet(CELL_COUNT);
    private final BitSet revealed = new BitSet(CELL_COUNT);
    private int safeRevealed;
    private int accumulatedPoints;
    private int finalizedPoints;
    private Outcome lastOutcome;
    private boolean finished;

    public MinesRound(int hazardCount, RngService rng) {
        Objects.requireNonNull(rng, "rng");
        validateHazardCount(hazardCount);
        this.hazardCount = hazardCount;
        int[] indices = new int[CELL_COUNT];
        for (int i = 0; i < CELL_COUNT; i++) {
            indices[i] = i;
        }
        for (int i = CELL_COUNT - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int tmp = indices[i];
            indices[i] = indices[j];
            indices[j] = tmp;
        }
        for (int i = 0; i < hazardCount; i++) {
            hazards.set(indices[i]);
        }
    }

    /** Package-private deterministic constructor for unit tests. */
    MinesRound(int... hazardIndices) {
        Objects.requireNonNull(hazardIndices, "hazardIndices");
        validateHazardCount(hazardIndices.length);
        for (int idx : hazardIndices) {
            validateCellIndex(idx);
            if (hazards.get(idx)) {
                throw new IllegalArgumentException("Duplicate hazard index: " + idx);
            }
            hazards.set(idx);
        }
        this.hazardCount = hazardIndices.length;
    }

    public static int parseHazardCount(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_HAZARDS;
        }
        int count;
        try {
            count = Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid hazard count: " + raw);
        }
        validateHazardCount(count);
        return count;
    }

    public static int parseCellIndex(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Cell index (0-24) is required");
        }
        int idx;
        try {
            idx = Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid cell index: " + raw);
        }
        validateCellIndex(idx);
        return idx;
    }

    private static void validateHazardCount(int count) {
        if (count < MIN_HAZARDS || count > MAX_HAZARDS) {
            throw new IllegalArgumentException("Hazard count must be in " + MIN_HAZARDS + ".." + MAX_HAZARDS);
        }
    }

    private static void validateCellIndex(int idx) {
        if (idx < 0 || idx >= CELL_COUNT) {
            throw new IllegalArgumentException("Cell index out of bounds (0..24): " + idx);
        }
    }

    public Outcome reveal(int cellIndex) {
        if (finished) {
            throw new IllegalStateException("Mines round is already finished");
        }
        validateCellIndex(cellIndex);
        if (revealed.get(cellIndex)) {
            throw new IllegalArgumentException("Cell already revealed: " + cellIndex);
        }
        revealed.set(cellIndex);
        if (hazards.get(cellIndex)) {
            finished = true;
            lastOutcome = Outcome.HAZARD;
            finalizedPoints = 0;
            return lastOutcome;
        }
        safeRevealed++;
        accumulatedPoints = Math.min(MAX_ROUND_POINTS, safeRevealed * POINTS_PER_SAFE);
        if (safeRevealed >= CELL_COUNT - hazardCount) {
            finished = true;
            lastOutcome = Outcome.VAULT_CLEARED;
            finalizedPoints = Math.min(MAX_ROUND_POINTS, accumulatedPoints + CLEAR_BONUS);
            return lastOutcome;
        }
        lastOutcome = Outcome.SAFE;
        return lastOutcome;
    }

    public int finishVoluntarily() {
        if (finished) {
            throw new IllegalStateException("Mines round is already finished");
        }
        if (safeRevealed < 1) {
            throw new IllegalArgumentException("Reveal at least one safe cell before finishing");
        }
        finished = true;
        lastOutcome = Outcome.FINISHED;
        finalizedPoints = accumulatedPoints;
        return finalizedPoints;
    }

    /**
     * Strictly privacy-safe 25-char mask:
     * - While playing: '.' = hidden, 'S' = revealed safe (NEVER reveals 'H' hazards!).
     * - Once finished: '.' = unrevealed safe, 'S' = revealed safe, 'H' = hazard.
     */
    public String publicBoardMask() {
        char[] mask = new char[CELL_COUNT];
        for (int i = 0; i < CELL_COUNT; i++) {
            if (finished && hazards.get(i)) {
                mask[i] = 'H';
            } else if (revealed.get(i)) {
                mask[i] = 'S';
            } else {
                mask[i] = '.';
            }
        }
        return new String(mask);
    }

    public int hazardCount() {
        return hazardCount;
    }

    public int safeRevealed() {
        return safeRevealed;
    }

    public int currentPoints() {
        return finished ? finalizedPoints : accumulatedPoints;
    }

    public Outcome lastOutcome() {
        return lastOutcome;
    }

    public boolean finished() {
        return finished;
    }
}
