package com.xshonsi.cobbleroyale.service.table;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GroupWagerConsentTest {
    @Test
    void everyParticipantConfirmsTheSameWagerAndVaryingTermsInvalidateConsent() {
        var consent = new GroupWagerConsent();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        var players = List.of(a, b);
        BigInteger wager = BigInteger.valueOf(1_000);

        assertThrows(IllegalArgumentException.class, () -> consent.confirm(c, players, wager, "open", 1));
        assertFalse(consent.confirm(a, players, wager, "open", 1));
        assertFalse(consent.confirm(a, players, wager, "open", 2));
        assertFalse(consent.confirm(b, players, wager.add(BigInteger.ONE), "open", 3));
        assertFalse(consent.confirm(a, players, wager, "open", 4));
        assertFalse(consent.confirm(b, players, wager, "vs_ai", 5));
        assertFalse(consent.confirm(a, List.of(a, c), wager, "vs_ai", 6));
        assertFalse(consent.confirm(c, List.of(a, c), wager, "vs_ai", 207));
        assertTrue(consent.confirm(a, List.of(a, c), wager, "vs_ai", 208));
        consent.clear();
        assertFalse(consent.waiting(a, wager, 209));
    }
}
