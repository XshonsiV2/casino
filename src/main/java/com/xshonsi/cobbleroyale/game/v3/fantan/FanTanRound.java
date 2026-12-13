package com.xshonsi.cobbleroyale.game.v3.fantan;

import com.xshonsi.cobbleroyale.game.common.RngService;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain engine for Fan-Tan · Jade Chamber.
 * Groups beads by four; remainder 0 is represented as sector 4 (uniform across 1..4).
 * Raw bead count is kept strictly internal and NEVER exposed in Result or snapshots.
 */
public final class FanTanRound {
    public static final int WIN_GROSS_PERMILLE = 3_850;
    public static final int MATCH_POINTS = 25;
    private static final int MIN_BEADS = 20;
    private static final int BEAD_SPAN = 28; // 20..47 inclusive => 7 full multiples of 4 => exact uniform 1..4

    public record PlayerOutcome(int selectedSector, boolean matched, int roundPoints) {}

    public record Result(int winningSector, Map<UUID, PlayerOutcome> outcomes) {
        public Result {
            if (winningSector < 1 || winningSector > 4) {
                throw new IllegalArgumentException("Invalid winning Fan-Tan sector: " + winningSector);
            }
            outcomes = Collections.unmodifiableMap(new LinkedHashMap<>(outcomes));
        }
    }

    public static int parseSector(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Fan-Tan sector (1-4) is required");
        }
        int sector;
        try {
            sector = Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid Fan-Tan sector: " + raw);
        }
        if (sector < 1 || sector > 4) {
            throw new IllegalArgumentException("Fan-Tan sector must be between 1 and 4: " + sector);
        }
        return sector;
    }

    /** Maps any positive bead count to 1..4 where multiples of 4 map to 4. */
    public static int remainderSector(int beadCount) {
        if (beadCount <= 0) {
            throw new IllegalArgumentException("Bead count must be positive");
        }
        int rem = beadCount % 4;
        return rem == 0 ? 4 : rem;
    }

    public Result resolve(Map<UUID, Integer> selections, RngService rng) {
        Objects.requireNonNull(selections, "selections");
        Objects.requireNonNull(rng, "rng");
        if (selections.isEmpty()) {
            throw new IllegalArgumentException("At least one sector selection is required");
        }
        int hiddenBeadCount = MIN_BEADS + rng.nextInt(BEAD_SPAN);
        int winningSector = remainderSector(hiddenBeadCount);
        Map<UUID, PlayerOutcome> outcomes = new LinkedHashMap<>(selections.size());
        for (Map.Entry<UUID, Integer> entry : selections.entrySet()) {
            int chosen = entry.getValue();
            if (chosen < 1 || chosen > 4) {
                throw new IllegalArgumentException("Invalid Fan-Tan sector: " + chosen);
            }
            boolean matched = chosen == winningSector;
            outcomes.put(entry.getKey(), new PlayerOutcome(chosen, matched, matched ? MATCH_POINTS : 0));
        }
        return new Result(winningSector, outcomes);
    }
}
