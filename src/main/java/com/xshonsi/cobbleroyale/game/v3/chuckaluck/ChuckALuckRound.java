package com.xshonsi.cobbleroyale.game.v3.chuckaluck;

import com.xshonsi.cobbleroyale.game.common.RngService;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain engine for Chuck-a-Luck · Golden Cage.
 * Rolls three independent fair 6-sided dice and scores each player's chosen face (1..6) by match count (0..3).
 */
public final class ChuckALuckRound {
    public record PlayerOutcome(int selectedFace, int matches, int roundPoints) {}

    public record Result(int die1, int die2, int die3, Map<UUID, PlayerOutcome> outcomes) {
        public Result {
            outcomes = Collections.unmodifiableMap(new LinkedHashMap<>(outcomes));
        }

        public int packedDice() {
            return (die1 << 8) | (die2 << 4) | die3;
        }
    }

    public static int parseFace(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Dice face (1-6) is required");
        }
        int face;
        try {
            face = Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid dice face: " + raw);
        }
        if (face < 1 || face > 6) {
            throw new IllegalArgumentException("Dice face must be between 1 and 6: " + face);
        }
        return face;
    }

    public static int pointsForMatches(int matches) {
        return switch (matches) {
            case 0 -> 0;
            case 1 -> 10;
            case 2 -> 25;
            case 3 -> 50;
            default -> throw new IllegalArgumentException("Invalid match count: " + matches);
        };
    }

    public Result roll(Map<UUID, Integer> selections, RngService rng) {
        Objects.requireNonNull(selections, "selections");
        Objects.requireNonNull(rng, "rng");
        if (selections.isEmpty()) {
            throw new IllegalArgumentException("At least one selection is required");
        }
        int d1 = rng.nextInt(6) + 1;
        int d2 = rng.nextInt(6) + 1;
        int d3 = rng.nextInt(6) + 1;
        Map<UUID, PlayerOutcome> outcomes = new LinkedHashMap<>(selections.size());
        for (Map.Entry<UUID, Integer> entry : selections.entrySet()) {
            int face = entry.getValue();
            if (face < 1 || face > 6) {
                throw new IllegalArgumentException("Invalid selected dice face: " + face);
            }
            int matches = (d1 == face ? 1 : 0) + (d2 == face ? 1 : 0) + (d3 == face ? 1 : 0);
            outcomes.put(entry.getKey(), new PlayerOutcome(face, matches, pointsForMatches(matches)));
        }
        return new Result(d1, d2, d3, outcomes);
    }
}
