package com.xshonsi.cobbleroyale.game.v3.limbo;

import com.xshonsi.cobbleroyale.game.common.RngService;

import java.util.Locale;
import java.util.Objects;

/**
 * Pure domain engine for Limbo · Astral Observatory.
 * Uses pure fixed-point integer hundredths (scale = 100) for targets in [105, 10000] (1.05..100.00):
 * immune to NaN, Infinity, floating-point drift, and integer overflow.
 * Symbolic bounded round points only (no monetary payout curves).
 */
public final class LimboRound {
    public static final int SCALE = 100;
    public static final int MIN_TARGET_BASIS = 105;     // 1.05
    public static final int MAX_TARGET_BASIS = 10_000;  // 100.00
    public static final int MIN_RESULT_BASIS = 100;     // 1.00
    public static final int MAX_ROUND_POINTS = 100;
    public static final int MIN_WIN_POINTS = 5;

    public record Result(int targetBasis, int resultBasis, boolean hit, int roundPoints) {}

    /**
     * Strictly parses target hundredths (either integer basis "105".."10000" or decimal "1.05".."100.00").
     * Rejects NaN, Infinity, negatives, overflow strings, >2 decimal digits, and out-of-range values.
     */
    public static int parseTargetBasis(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Limbo target is required");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 10) {
            throw new IllegalArgumentException("Limbo target string too long");
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.contains("nan") || lower.contains("inf") || lower.contains("e")) {
            throw new IllegalArgumentException("Non-finite or scientific Limbo target rejected: " + raw);
        }
        long basis;
        if (trimmed.indexOf('.') >= 0) {
            int dot = trimmed.indexOf('.');
            if (trimmed.indexOf('.', dot + 1) >= 0) {
                throw new IllegalArgumentException("Invalid decimal Limbo target: " + raw);
            }
            String wholePart = trimmed.substring(0, dot);
            String fracPart = trimmed.substring(dot + 1);
            if (wholePart.isEmpty() || fracPart.isEmpty() || fracPart.length() > 2
                    || !isDigits(wholePart) || !isDigits(fracPart)) {
                throw new IllegalArgumentException("Invalid decimal Limbo target: " + raw);
            }
            int whole = Integer.parseInt(wholePart);
            int frac = fracPart.length() == 1 ? Integer.parseInt(fracPart) * 10 : Integer.parseInt(fracPart);
            basis = (long) whole * SCALE + frac;
        } else {
            if (!isDigits(trimmed)) {
                throw new IllegalArgumentException("Invalid integer Limbo target: " + raw);
            }
            basis = Long.parseLong(trimmed);
        }
        if (basis < MIN_TARGET_BASIS || basis > MAX_TARGET_BASIS) {
            throw new IllegalArgumentException("Limbo target out of range [105..10000]: " + basis);
        }
        return (int) basis;
    }

    private static boolean isDigits(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return !s.isEmpty();
    }

    public static String formatBasis(int basis) {
        int whole = basis / SCALE;
        int frac = Math.abs(basis % SCALE);
        return whole + "." + (frac < 10 ? "0" + frac : Integer.toString(frac));
    }

    public static int winningDraws(int targetBasis) {
        return 1_000_000 / targetBasis;
    }

    public static int grossPermille(int targetBasis) {
        return targetBasis * 97 / 10;
    }

    public static int pointsForTarget(int targetBasis) {
        return Math.clamp(targetBasis / 20, MIN_WIN_POINTS, MAX_ROUND_POINTS);
    }

    public Result launch(int targetBasis, RngService rng) {
        Objects.requireNonNull(rng, "rng");
        if (targetBasis < MIN_TARGET_BASIS || targetBasis > MAX_TARGET_BASIS) {
            throw new IllegalArgumentException("Limbo target out of range [105..10000]: " + targetBasis);
        }
        int u = rng.nextInt(10_000) + 1; // uniform in [1, 10000]
        int resultBasis = (int) Math.min(MAX_TARGET_BASIS, 1_000_000L / u);
        if (resultBasis < MIN_RESULT_BASIS) {
            resultBasis = MIN_RESULT_BASIS;
        }
        boolean hit = resultBasis >= targetBasis;
        return new Result(targetBasis, resultBasis, hit, hit ? pointsForTarget(targetBasis) : 0);
    }
}
