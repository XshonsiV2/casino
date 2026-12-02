package com.xshonsi.cobbleroyale.game.roulette;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Immutable canonical roulette bet covering a specific set of pockets.
 * Every valid bet has a unique canonical identifier (e.g. straight:17, split:17-20,
 * street:16, corner:17-18-20-21, sixline:16, trio:0-1-2, firstfour:0-1-2-3, outside:red).
 */
public final class Bet {
    private static final class Registry {
        private static final Map<String, Bet> ALL_VALID_BY_ID;

        static {
            Map<String, Bet> merged = new LinkedHashMap<>();
            merged.putAll(RouletteLayout.EUROPEAN.validBets());
            merged.putAll(RouletteLayout.AMERICAN.validBets());
            ALL_VALID_BY_ID = Collections.unmodifiableMap(merged);
        }
    }

    private final BetType type;
    private final List<Pocket> pockets;
    private final Set<Pocket> pocketSet;
    private final OutsideBet outside;
    private final String id;

    private Bet(BetType type, List<Pocket> sortedPockets, OutsideBet outside, String id) {
        this.type = type;
        this.pockets = List.copyOf(sortedPockets);
        this.pocketSet = Set.copyOf(sortedPockets);
        this.outside = outside;
        this.id = id;
    }

    static Bet create(BetType type, Collection<Pocket> rawPockets, OutsideBet outside) {
        Objects.requireNonNull(type, "type");
        List<Pocket> sorted = new ArrayList<>(rawPockets);
        sorted.sort(Pocket.CANONICAL_ORDER);
        String canonical = buildCanonicalId(type, sorted, outside);
        return new Bet(type, sorted, outside, canonical);
    }

    private static String buildCanonicalId(BetType type, List<Pocket> sorted, OutsideBet outside) {
        return switch (type) {
            case STRAIGHT -> "straight:" + sorted.getFirst().uiLabel();
            case SPLIT -> "split:" + sorted.stream().map(Pocket::uiLabel).collect(Collectors.joining("-"));
            case STREET -> "street:" + sorted.getFirst().uiLabel();
            case CORNER -> "corner:" + sorted.stream().map(Pocket::uiLabel).collect(Collectors.joining("-"));
            case SIX_LINE -> "sixline:" + sorted.getFirst().uiLabel();
            case TRIO -> "trio:" + sorted.stream().map(Pocket::uiLabel).collect(Collectors.joining("-"));
            case FIRST_FOUR -> "firstfour:" + sorted.stream().map(Pocket::uiLabel).collect(Collectors.joining("-"));
            case OUTSIDE -> "outside:" + Objects.requireNonNull(outside, "outside").id();
        };
    }

    public static Bet straight(Pocket pocket) {
        return fromId("straight:" + Objects.requireNonNull(pocket, "pocket").uiLabel());
    }

    public static Bet outside(OutsideBet outside) {
        return fromId("outside:" + Objects.requireNonNull(outside, "outside").id());
    }

    /**
     * Parses a strict canonical bet identifier. Rejects any non-canonical, malformed,
     * unsorted, non-adjacent, or disabled (e.g. basket) identifier.
     */
    public static Bet fromId(String id) {
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("Bet identifier cannot be empty");
        }
        Bet bet = Registry.ALL_VALID_BY_ID.get(id);
        if (bet == null) {
            throw new IllegalArgumentException("Invalid or non-canonical roulette bet: " + id);
        }
        return bet;
    }

    public BetType type() {
        return type;
    }

    /** Covered pockets in canonical order (0 < 00 < 1 < ... < 36). */
    public List<Pocket> pockets() {
        return pockets;
    }

    public OutsideBet outside() {
        return outside;
    }

    public String id() {
        return id;
    }

    public boolean covers(Pocket pocket) {
        return pocketSet.contains(pocket);
    }

    public int totalMultiplier(RouletteRules rules) {
        Objects.requireNonNull(rules, "rules");
        return switch (type) {
            case STRAIGHT -> rules.straightMultiplier();
            case OUTSIDE -> outside.isDozenOrColumn() ? rules.groupMultiplier() : rules.outsideMultiplier();
            case SPLIT, STREET, TRIO, CORNER, FIRST_FOUR, SIX_LINE -> type.defaultTotalMultiplier();
        };
    }

    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof Bet that && id.equals(that.id));
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return id;
    }
}
