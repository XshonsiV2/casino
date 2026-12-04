package com.xshonsi.cobbleroyale.service.table;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Consent covers one set of opponents, one game mode, and the displayed wager. */
final class GroupWagerConsent {
    private static final int CONSENT_TICKS = 200;

    private record Terms(List<UUID> players, BigInteger wager, String mode) {}

    private final Map<UUID, Long> expiresAt = new HashMap<>();
    private Terms terms;

    boolean confirm(UUID actor, List<UUID> players, BigInteger wager, String mode, long tick) {
        if (!players.contains(actor)) {
            throw new IllegalArgumentException("Only a participant can confirm their wager");
        }
        Terms next = new Terms(List.copyOf(players), wager, mode);
        if (!next.equals(terms)) {
            clear();
            terms = next;
        }
        expiresAt.put(actor, tick + CONSENT_TICKS);
        return players.stream().allMatch(player -> waiting(player, wager, tick));
    }

    boolean waiting(UUID player, BigInteger wager, long tick) {
        return terms != null && terms.wager().equals(wager) && expiresAt.getOrDefault(player, Long.MIN_VALUE) > tick;
    }

    void clear() {
        terms = null;
        expiresAt.clear();
    }
}
