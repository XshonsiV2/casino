package com.xshonsi.cobbleroyale.game.v3.boule;

import com.xshonsi.cobbleroyale.game.common.RngService;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain engine and zone parser for Boule · Nine Crowns.
 */
public final class BouleRound {
    public static final int STRAIGHT_GROSS_PERMILLE = 8_000;
    public static final int OUTSIDE_GROSS_PERMILLE = 2_000;

    public static final int STRAIGHT_POINTS = 40;
    public static final int OUTSIDE_POINTS = 15;

    public record Zone(String id, boolean straight, BouleSector targetSector, String outsideKey) {
        public static Zone parse(String raw) {
            if (raw == null || raw.isBlank()) {
                throw new IllegalArgumentException("Boule zone is required");
            }
            String norm = raw.trim().toLowerCase(Locale.ROOT);
            if (norm.startsWith("number:")) {
                BouleSector sector = BouleSector.parseNumberString(norm.substring("number:".length()));
                return new Zone("number:" + sector.number(), true, sector, null);
            }
            if (norm.startsWith("outside:")) {
                String outside = norm.substring("outside:".length());
                return switch (outside) {
                    case "red", "black", "odd", "even", "low", "high" ->
                            new Zone("outside:" + outside, false, null, outside);
                    default -> throw new IllegalArgumentException("Invalid Boule outside zone: " + raw);
                };
            }
            throw new IllegalArgumentException("Invalid Boule zone format: " + raw);
        }

        public boolean matches(BouleSector landed) {
            Objects.requireNonNull(landed, "landed");
            if (straight) {
                return targetSector == landed;
            }
            return switch (outsideKey) {
                case "red" -> landed.isRed();
                case "black" -> landed.isBlack();
                case "odd" -> landed.isOdd();
                case "even" -> landed.isEven();
                case "low" -> landed.isLow();
                case "high" -> landed.isHigh();
                default -> false;
            };
        }

        public int grossPermille() {
            return straight ? STRAIGHT_GROSS_PERMILLE : OUTSIDE_GROSS_PERMILLE;
        }

        public int pointsIfMatched(BouleSector landed) {
            if (!matches(landed)) {
                return 0;
            }
            return straight ? STRAIGHT_POINTS : OUTSIDE_POINTS;
        }
    }

    public record PlayerOutcome(Zone zone, boolean matched, int roundPoints) {}

    public record Result(BouleSector landed, Map<UUID, PlayerOutcome> outcomes) {
        public Result {
            Objects.requireNonNull(landed, "landed");
            outcomes = Collections.unmodifiableMap(new LinkedHashMap<>(outcomes));
        }
    }

    public Result spin(Map<UUID, Zone> selections, RngService rng) {
        Objects.requireNonNull(selections, "selections");
        Objects.requireNonNull(rng, "rng");
        if (selections.isEmpty()) {
            throw new IllegalArgumentException("At least one Boule selection is required");
        }
        BouleSector landed = BouleSector.atWheelIndex(rng.nextInt(BouleSector.WHEEL_ORDER.size()));
        Map<UUID, PlayerOutcome> outcomes = new LinkedHashMap<>(selections.size());
        for (Map.Entry<UUID, Zone> entry : selections.entrySet()) {
            Zone zone = Objects.requireNonNull(entry.getValue(), "zone");
            int pts = zone.pointsIfMatched(landed);
            outcomes.put(entry.getKey(), new PlayerOutcome(zone, pts > 0, pts));
        }
        return new Result(landed, outcomes);
    }
}
