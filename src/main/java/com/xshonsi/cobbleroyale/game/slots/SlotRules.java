package com.xshonsi.cobbleroyale.game.slots;

import java.math.BigInteger;
import java.util.Map;

public record SlotRules(
        Map<SlotSymbol, Integer> weights,
        Map<SlotSymbol, Integer> tripleMultipliers,
        int pairMultiplier,
        int paylines
) {
    public static final int MAX_MULTIPLIER = 100_000;

    public SlotRules(Map<SlotSymbol, Integer> weights, Map<SlotSymbol, Integer> tripleMultipliers, int pairMultiplier) {
        this(weights, tripleMultipliers, pairMultiplier, 5);
    }

    public SlotRules {
        if (weights == null || tripleMultipliers == null) {
            throw new IllegalArgumentException("Slot weights and multipliers are required");
        }
        weights = Map.copyOf(weights);
        tripleMultipliers = Map.copyOf(tripleMultipliers);
        if (paylines == 0) {
            paylines = 5;
        }
        if (paylines != 1 && paylines != 5) {
            throw new IllegalArgumentException("Slot paylines must be 1 or 5");
        }
        long totalWeight = 0;
        for (SlotSymbol symbol : SlotSymbol.values()) {
            int weight = weights.getOrDefault(symbol, -1);
            if (weight < 0) {
                throw new IllegalArgumentException("Invalid reel weight for " + symbol);
            }
            int triple = tripleMultipliers.getOrDefault(symbol, -1);
            if (triple < 0 || triple > MAX_MULTIPLIER) {
                throw new IllegalArgumentException("Invalid triple payout multiplier for " + symbol);
            }
            totalWeight += weight;
        }
        if (totalWeight <= 0 || totalWeight > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Total reel weight must be between 1 and Integer.MAX_VALUE");
        }
        if (pairMultiplier < 0 || pairMultiplier > MAX_MULTIPLIER) {
            throw new IllegalArgumentException("Pair payout multiplier must be between 0 and " + MAX_MULTIPLIER);
        }
    }

    public BigInteger returnNumerator() {
        BigInteger total = totalWeight();
        BigInteger sum = BigInteger.ZERO;
        for (SlotSymbol symbol : SlotSymbol.values()) {
            BigInteger weight = BigInteger.valueOf(weights.get(symbol));
            BigInteger triples = weight.pow(3).multiply(BigInteger.valueOf(tripleMultipliers.get(symbol)));
            BigInteger pairs = weight.pow(2).multiply(total.subtract(weight))
                    .multiply(BigInteger.valueOf(3L * pairMultiplier));
            sum = sum.add(triples).add(pairs);
        }
        return sum.multiply(BigInteger.valueOf(paylines));
    }

    public BigInteger returnDenominator() {
        return totalWeight().pow(3);
    }

    private BigInteger totalWeight() {
        return BigInteger.valueOf(weights.values().stream().mapToLong(Integer::longValue).sum());
    }

    /**
     * 5-payline defaults across a 3x3 grid.
     * Analytical return per line:
     *   2*(0.35^3) + 3*(0.26^3) + 4*(0.18^3) + 6*(0.16^3) + 40*(0.05^3) = 0.191382.
     * Across 5 paylines: 5 * 0.191382 = 0.956910 (95.691% RTP, 4.309% house edge).
     */
    public static SlotRules defaults() {
        return new SlotRules(
                Map.of(
                        SlotSymbol.POKE_BALL, 35,
                        SlotSymbol.GREAT_BALL, 26,
                        SlotSymbol.ULTRA_BALL, 18,
                        SlotSymbol.BERRY, 16,
                        SlotSymbol.STAR, 5
                ),
                Map.of(
                        SlotSymbol.POKE_BALL, 2,
                        SlotSymbol.GREAT_BALL, 3,
                        SlotSymbol.ULTRA_BALL, 4,
                        SlotSymbol.BERRY, 6,
                        SlotSymbol.STAR, 40
                ),
                0,
                5
        );
    }

    /** Legacy single-line defaults (used only for config migration detection). */
    public static SlotRules legacySingleLineDefaults() {
        return new SlotRules(
                Map.of(
                        SlotSymbol.POKE_BALL, 38,
                        SlotSymbol.GREAT_BALL, 25,
                        SlotSymbol.ULTRA_BALL, 17,
                        SlotSymbol.BERRY, 15,
                        SlotSymbol.STAR, 5
                ),
                Map.of(
                        SlotSymbol.POKE_BALL, 4,
                        SlotSymbol.GREAT_BALL, 5,
                        SlotSymbol.ULTRA_BALL, 10,
                        SlotSymbol.BERRY, 14,
                        SlotSymbol.STAR, 50
                ),
                1,
                1
        );
    }
}
