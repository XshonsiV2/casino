package com.xshonsi.cobbleroyale.game.common;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MoneyFormatTest {
    private static final Locale EN_US = MoneyFormat.localeForMinecraftCode("en_us");
    private static final Locale ES_ES = MoneyFormat.localeForMinecraftCode("es_es");
    private static final Locale ES_MX = MoneyFormat.localeForMinecraftCode("es_mx");

    @Test
    void formatsCompactValuesPerLocale() {
        assertEquals("0", MoneyFormat.compact(BigInteger.ZERO, EN_US));
        assertEquals("500", MoneyFormat.compact(BigInteger.valueOf(500), EN_US));
        assertEquals("1K", MoneyFormat.compact(BigInteger.valueOf(1_000), EN_US));
        assertEquals("2.5K", MoneyFormat.compact(BigInteger.valueOf(2_500), EN_US));
        assertEquals("2,5K", MoneyFormat.compact(BigInteger.valueOf(2_500), ES_ES));
        assertEquals("2.5K", MoneyFormat.compact(BigInteger.valueOf(2_500), ES_MX));
        assertEquals("500K", MoneyFormat.compact(BigInteger.valueOf(500_000), ES_ES));
        assertEquals("1M", MoneyFormat.compact(BigInteger.valueOf(1_000_000), EN_US));
        assertEquals("10M", MoneyFormat.compact(BigInteger.valueOf(10_000_000), ES_ES));
        assertEquals("360M", MoneyFormat.compact(BigInteger.valueOf(360_000_000), EN_US));
        assertEquals("1M", MoneyFormat.compact(BigInteger.valueOf(999_999), EN_US));
        assertEquals("1.5B", MoneyFormat.compact(BigInteger.valueOf(1_500_000_000L), EN_US));
        assertEquals("-2,5K", MoneyFormat.compact(BigInteger.valueOf(-2_500), ES_ES));
    }

    @Test
    void formatsExactValuesWithLocaleGrouping() {
        assertEquals("10,000,000", MoneyFormat.exact(BigInteger.valueOf(10_000_000), EN_US));
        assertEquals("360,000,000", MoneyFormat.exact(BigInteger.valueOf(360_000_000), ES_MX));
        String esExact = MoneyFormat.exact(BigInteger.valueOf(10_000_000), ES_ES);
        assertEquals("10000000", esExact.replaceAll("[^0-9]", ""));
        assertTrue(esExact.length() > 8, "Spanish exact formatting should include grouping separators: " + esExact);
    }

    @Test
    void stepsUpAndDownAlongWagerLadder() {
        BigInteger min = BigInteger.ONE;
        BigInteger max = MoneyFormat.DEFAULT_MAXIMUM_WAGER;

        assertEquals(21, MoneyFormat.WAGER_LADDER.size());
        assertEquals(BigInteger.ONE, MoneyFormat.WAGER_LADDER.getFirst());
        assertEquals(max, MoneyFormat.WAGER_LADDER.getLast());

        assertEquals(BigInteger.ONE, MoneyFormat.stepUp(null, min, max));
        assertEquals(BigInteger.valueOf(5), MoneyFormat.stepUp(BigInteger.ONE, min, max));
        assertEquals(BigInteger.valueOf(2_500), MoneyFormat.stepUp(BigInteger.valueOf(1_000), min, max));
        assertEquals(BigInteger.valueOf(2_500), MoneyFormat.stepUp(BigInteger.valueOf(1_234), min, max));
        assertEquals(max, MoneyFormat.stepUp(max, min, max));

        assertEquals(BigInteger.valueOf(5_000_000), MoneyFormat.stepDown(max, min, max));
        assertEquals(BigInteger.valueOf(1_000), MoneyFormat.stepDown(BigInteger.valueOf(1_234), min, max));
        assertEquals(min, MoneyFormat.stepDown(min, min, max));
        assertEquals(BigInteger.TEN, MoneyFormat.stepDown(BigInteger.valueOf(20), BigInteger.TEN, max));
    }

    @Test
    void decomposesChipsIntoSevenDenominationsWithVisibleCap() {
        assertEquals(7, MoneyFormat.CHIP_DENOMINATIONS.size());
        assertEquals(List.of(10, 100, 1_000, 10_000, 100_000, 1_000_000, 10_000_000).stream()
                .map(BigInteger::valueOf).toList(), MoneyFormat.CHIP_DENOMINATIONS);

        MoneyFormat.ChipStack tenMillion = MoneyFormat.decomposeChips(BigInteger.valueOf(10_000_000), 6);
        assertEquals(List.of(6), tenMillion.denominations());
        assertEquals(1, tenMillion.totalCount());

        MoneyFormat.ChipStack mixed = MoneyFormat.decomposeChips(BigInteger.valueOf(1_230), 6);
        assertEquals(List.of(2, 1, 1, 0, 0, 0), mixed.denominations());
        assertEquals(6, mixed.totalCount());

        MoneyFormat.ChipStack capped = MoneyFormat.decomposeChips(BigInteger.valueOf(90_000_000), 6);
        assertEquals(6, capped.denominations().size());
        assertEquals(9, capped.totalCount());

        MoneyFormat.ChipStack tiny = MoneyFormat.decomposeChips(BigInteger.ONE, 6);
        assertEquals(List.of(0), tiny.denominations());
        assertEquals(1, tiny.totalCount());
    }
}
