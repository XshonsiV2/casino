package com.xshonsi.cobbleroyale.game.common;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Pure locale-aware currency formatting, wager ladder navigation, and chip decomposition. */
public final class MoneyFormat {
    public static final BigInteger DEFAULT_MAXIMUM_WAGER = BigInteger.valueOf(10_000_000L);

    public static final List<BigInteger> WAGER_LADDER = List.of(
            BigInteger.valueOf(1L),
            BigInteger.valueOf(5L),
            BigInteger.valueOf(10L),
            BigInteger.valueOf(25L),
            BigInteger.valueOf(50L),
            BigInteger.valueOf(100L),
            BigInteger.valueOf(250L),
            BigInteger.valueOf(500L),
            BigInteger.valueOf(1_000L),
            BigInteger.valueOf(2_500L),
            BigInteger.valueOf(5_000L),
            BigInteger.valueOf(10_000L),
            BigInteger.valueOf(25_000L),
            BigInteger.valueOf(50_000L),
            BigInteger.valueOf(100_000L),
            BigInteger.valueOf(250_000L),
            BigInteger.valueOf(500_000L),
            BigInteger.valueOf(1_000_000L),
            BigInteger.valueOf(2_500_000L),
            BigInteger.valueOf(5_000_000L),
            BigInteger.valueOf(10_000_000L)
    );

    public static final List<BigInteger> CHIP_DENOMINATIONS = List.of(
            BigInteger.valueOf(10L),
            BigInteger.valueOf(100L),
            BigInteger.valueOf(1_000L),
            BigInteger.valueOf(10_000L),
            BigInteger.valueOf(100_000L),
            BigInteger.valueOf(1_000_000L),
            BigInteger.valueOf(10_000_000L)
    );

    private static final BigInteger THOUSAND = BigInteger.valueOf(1_000L);
    private static final BigDecimal THOUSAND_DEC = BigDecimal.valueOf(1_000L);
    private static final BigInteger[] UNIT_THRESHOLDS = {
            BigInteger.valueOf(1_000L),
            BigInteger.valueOf(1_000_000L),
            BigInteger.valueOf(1_000_000_000L),
            BigInteger.valueOf(1_000_000_000_000L)
    };
    private static final String[] UNIT_SUFFIXES = {"K", "M", "B", "T"};

    public record ChipStack(List<Integer> denominations, int totalCount) {
        public ChipStack {
            denominations = List.copyOf(denominations);
        }
    }

    private MoneyFormat() {}

    public static String compact(BigInteger amount, Locale locale) {
        Objects.requireNonNull(amount, "amount");
        Locale effective = locale == null ? Locale.US : locale;
        boolean negative = amount.signum() < 0;
        BigInteger abs = amount.abs();
        String prefix = negative ? "-" : "";
        if (abs.compareTo(THOUSAND) < 0) {
            return prefix + abs;
        }
        int unitIndex = 0;
        while (unitIndex + 1 < UNIT_THRESHOLDS.length
                && abs.compareTo(UNIT_THRESHOLDS[unitIndex + 1]) >= 0) {
            unitIndex++;
        }
        BigDecimal scaled = new BigDecimal(abs)
                .divide(new BigDecimal(UNIT_THRESHOLDS[unitIndex]), 1, RoundingMode.HALF_UP);
        if (scaled.compareTo(THOUSAND_DEC) >= 0 && unitIndex + 1 < UNIT_THRESHOLDS.length) {
            unitIndex++;
            scaled = new BigDecimal(abs)
                    .divide(new BigDecimal(UNIT_THRESHOLDS[unitIndex]), 1, RoundingMode.HALF_UP);
        }
        BigDecimal stripped = scaled.stripTrailingZeros();
        String number;
        if (stripped.scale() <= 0) {
            number = stripped.toBigInteger().toString();
        } else {
            DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(effective);
            number = stripped.toPlainString().replace('.', symbols.getDecimalSeparator());
        }
        return prefix + number + UNIT_SUFFIXES[unitIndex];
    }

    public static String exact(BigInteger amount, Locale locale) {
        Objects.requireNonNull(amount, "amount");
        Locale effective = locale == null ? Locale.US : locale;
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(effective);
        DecimalFormat format = new DecimalFormat("#,##0", symbols);
        format.setGroupingUsed(true);
        return format.format(amount);
    }

    public static Locale localeForMinecraftCode(String langCode) {
        if (langCode == null || langCode.isBlank()) {
            return Locale.US;
        }
        String normalized = langCode.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "es_es" -> Locale.forLanguageTag("es-ES");
            case "es_mx" -> Locale.forLanguageTag("es-MX");
            case "en_us" -> Locale.US;
            default -> {
                String[] parts = normalized.split("_");
                if (parts.length >= 2) {
                    yield Locale.forLanguageTag(parts[0] + "-" + parts[1].toUpperCase(Locale.ROOT));
                }
                yield Locale.forLanguageTag(parts[0]);
            }
        };
    }

    public static BigInteger stepUp(BigInteger current, BigInteger min, BigInteger max) {
        Objects.requireNonNull(min, "min");
        Objects.requireNonNull(max, "max");
        if (min.compareTo(max) > 0) {
            throw new IllegalArgumentException("min exceeds max");
        }
        if (current == null || current.compareTo(min) < 0) {
            return min;
        }
        if (current.compareTo(max) >= 0) {
            return max;
        }
        for (BigInteger step : WAGER_LADDER) {
            if (step.compareTo(current) > 0 && step.compareTo(min) >= 0) {
                return step.compareTo(max) <= 0 ? step : max;
            }
        }
        return max;
    }

    public static BigInteger stepDown(BigInteger current, BigInteger min, BigInteger max) {
        Objects.requireNonNull(min, "min");
        Objects.requireNonNull(max, "max");
        if (min.compareTo(max) > 0) {
            throw new IllegalArgumentException("min exceeds max");
        }
        if (current == null || current.compareTo(min) <= 0) {
            return min;
        }
        BigInteger effective = current.compareTo(max) > 0 ? max : current;
        for (int index = WAGER_LADDER.size() - 1; index >= 0; index--) {
            BigInteger step = WAGER_LADDER.get(index);
            if (step.compareTo(effective) < 0 && step.compareTo(max) <= 0) {
                return step.compareTo(min) >= 0 ? step : min;
            }
        }
        return min;
    }

    /**
     * Decomposes a positive amount into visual chip denomination indices (0..6) capped to maxVisible chips.
     */
    public static ChipStack decomposeChips(BigInteger amount, int maxVisible) {
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0 || maxVisible <= 0) {
            return new ChipStack(List.of(), 0);
        }
        List<Integer> visible = new ArrayList<>(maxVisible);
        BigInteger remaining = amount;
        long totalCount = 0;
        for (int index = CHIP_DENOMINATIONS.size() - 1; index >= 0; index--) {
            BigInteger denom = CHIP_DENOMINATIONS.get(index);
            BigInteger[] qr = remaining.divideAndRemainder(denom);
            BigInteger count = qr[0];
            remaining = qr[1];
            if (count.signum() > 0) {
                long cappedCount = count.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) > 0
                        ? Integer.MAX_VALUE : count.longValue();
                totalCount = Math.min(Integer.MAX_VALUE, totalCount + cappedCount);
                while (visible.size() < maxVisible && count.signum() > 0) {
                    visible.add(index);
                    count = count.subtract(BigInteger.ONE);
                }
            }
        }
        if (remaining.signum() > 0) {
            totalCount = Math.min(Integer.MAX_VALUE, totalCount + 1);
            if (visible.size() < maxVisible) {
                visible.add(0);
            }
        }
        return new ChipStack(visible, (int) totalCount);
    }
}
