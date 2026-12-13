package com.xshonsi.cobbleroyale.game.v3.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ratified Grand V3 minigame catalog.
 * Kept strictly separate from {@link com.xshonsi.cobbleroyale.game.common.GameKind}
 * so the 5 original CobbleDollars games and v2 client/renderer switches remain untouched.
 */
public enum MinigameId {
    COIN_FLIP("coin_flip", PhaseGroup.A, 4, 3, 4, 1,
            List.of(new SeatAnchor(1.5, 0.0, -0.8, 0.0F))),
    HILO("hilo", PhaseGroup.A, 4, 3, 2, 1,
            List.of(new SeatAnchor(1.5, 0.0, -0.8, 0.0F))),
    CHUCK_A_LUCK("chuck_a_luck", PhaseGroup.A, 5, 3, 4, 4,
            List.of(
                    new SeatAnchor(0.5, 0.0, -0.8, 0.0F),
                    new SeatAnchor(1.8, 0.0, -0.8, 0.0F),
                    new SeatAnchor(3.2, 0.0, -0.8, 0.0F),
                    new SeatAnchor(4.5, 0.0, -0.8, 0.0F))),
    RED_DOG("red_dog", PhaseGroup.A, 5, 3, 2, 1,
            List.of(new SeatAnchor(2.0, 0.0, -0.8, 0.0F))),

    FAN_TAN("fan_tan", PhaseGroup.B, 5, 3, 2, 4,
            List.of(
                    new SeatAnchor(0.5, 0.0, -0.8, 0.0F),
                    new SeatAnchor(1.8, 0.0, -0.8, 0.0F),
                    new SeatAnchor(3.2, 0.0, -0.8, 0.0F),
                    new SeatAnchor(4.5, 0.0, -0.8, 0.0F))),
    ANDAR_BAHAR("andar_bahar", PhaseGroup.B, 6, 3, 2, 4,
            List.of(
                    new SeatAnchor(0.8, 0.0, -0.8, 0.0F),
                    new SeatAnchor(2.2, 0.0, -0.8, 0.0F),
                    new SeatAnchor(3.8, 0.0, -0.8, 0.0F),
                    new SeatAnchor(5.2, 0.0, -0.8, 0.0F))),
    BOULE("boule", PhaseGroup.B, 6, 5, 3, 6,
            List.of(
                    new SeatAnchor(0.5, 0.0, -0.8, 0.0F),
                    new SeatAnchor(1.7, 0.0, -0.8, 0.0F),
                    new SeatAnchor(2.9, 0.0, -0.8, 0.0F),
                    new SeatAnchor(4.1, 0.0, -0.8, 0.0F),
                    new SeatAnchor(5.3, 0.0, -0.8, 0.0F),
                    new SeatAnchor(6.4, 0.0, 1.5, 90.0F))),
    STUD("stud", PhaseGroup.B, 6, 3, 2, 4,
            List.of(
                    new SeatAnchor(0.8, 0.0, -0.8, 0.0F),
                    new SeatAnchor(2.2, 0.0, -0.8, 0.0F),
                    new SeatAnchor(3.8, 0.0, -0.8, 0.0F),
                    new SeatAnchor(5.2, 0.0, -0.8, 0.0F))),

    MINES("mines", PhaseGroup.C, 5, 5, 2, 1,
            List.of(new SeatAnchor(2.0, 0.0, -0.8, 0.0F))),
    LIMBO("limbo", PhaseGroup.C, 5, 3, 4, 1,
            List.of(new SeatAnchor(2.0, 0.0, -0.8, 0.0F))),
    CRASH("crash", PhaseGroup.C, 7, 4, 5, 6,
            List.of(
                    new SeatAnchor(0.6, 0.0, -0.8, 0.0F),
                    new SeatAnchor(1.8, 0.0, -0.8, 0.0F),
                    new SeatAnchor(3.0, 0.0, -0.8, 0.0F),
                    new SeatAnchor(4.2, 0.0, -0.8, 0.0F),
                    new SeatAnchor(5.4, 0.0, -0.8, 0.0F),
                    new SeatAnchor(6.4, 0.0, -0.8, 0.0F))),
    OMAHA("omaha", PhaseGroup.C, 7, 4, 2, 8,
            List.of(
                    new SeatAnchor(0.6, 0.0, -0.8, 0.0F),
                    new SeatAnchor(2.2, 0.0, -0.8, 0.0F),
                    new SeatAnchor(3.5, 0.0, -0.8, 0.0F),
                    new SeatAnchor(4.8, 0.0, -0.8, 0.0F),
                    new SeatAnchor(6.4, 0.0, -0.8, 0.0F),
                    new SeatAnchor(6.4, 0.0, 2.2, 90.0F),
                    new SeatAnchor(3.5, 0.0, 4.8, 180.0F),
                    new SeatAnchor(0.6, 0.0, 2.2, -90.0F)));

    public enum PhaseGroup { A, B, C }

    public record SeatAnchor(double localX, double localY, double localZ, float yawOffset) {}

    private static final Map<String, MinigameId> BY_ID;

    static {
        Map<String, MinigameId> map = new LinkedHashMap<>();
        for (MinigameId value : values()) {
            map.put(value.id, value);
        }
        BY_ID = Collections.unmodifiableMap(map);
    }

    private final String id;
    private final PhaseGroup phaseGroup;
    private final int width;
    private final int depth;
    private final int height;
    private final int maxSeats;
    private final List<SeatAnchor> seats;

    MinigameId(String id, PhaseGroup phaseGroup, int width, int depth, int height,
               int maxSeats, List<SeatAnchor> seats) {
        this.id = id;
        this.phaseGroup = phaseGroup;
        this.width = width;
        this.depth = depth;
        this.height = height;
        this.maxSeats = maxSeats;
        this.seats = List.copyOf(seats);
    }

    public String id() {
        return id;
    }

    /** Includes the optional stake held before any cards are revealed. */
    public int reservedWagerUnits() {
        return switch (this) {
            case STUD -> 3;
            case RED_DOG -> 2;
            default -> 1;
        };
    }

    public String rootBlockId() {
        return id + "_grand";
    }

    public String partBlockId() {
        return id + "_grand_part";
    }

    public PhaseGroup phaseGroup() {
        return phaseGroup;
    }

    public int width() {
        return width;
    }

    public int depth() {
        return depth;
    }

    public int height() {
        return height;
    }

    public int maxSeats() {
        return maxSeats;
    }

    public List<SeatAnchor> seats() {
        return seats;
    }

    public SeatAnchor seatAnchor(int index) {
        if (index < 0 || index >= seats.size()) {
            return seats.getFirst();
        }
        return seats.get(index);
    }

    public static MinigameId byId(String raw) {
        if (raw == null) {
            return null;
        }
        return BY_ID.get(raw.toLowerCase(Locale.ROOT).trim());
    }

    public static boolean isKnown(String raw) {
        return byId(raw) != null;
    }
}
