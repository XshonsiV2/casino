package com.xshonsi.cobbleroyale.game.slots;

import java.util.Map;

public record SlotRules(
        Map<SlotSymbol, Integer> weights,
        Map<SlotSymbol, Integer> tripleMultipliers,
        int pairMultiplier
) {
    public SlotRules {
        weights = Map.copyOf(weights);
        tripleMultipliers = Map.copyOf(tripleMultipliers);
        long totalWeight = 0;
        for (SlotSymbol symbol : SlotSymbol.values()) {
            int weight = weights.getOrDefault(symbol, -1);
            if (weight < 0) {
                throw new IllegalArgumentException("Invalid reel weight for " + symbol);
            }
            if (tripleMultipliers.getOrDefault(symbol, -1) < 0) {
                throw new IllegalArgumentException("Invalid triple payout multiplier for " + symbol);
            }
            totalWeight += weight;
        }
        if (totalWeight <= 0 || totalWeight > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Total reel weight must be between 1 and Integer.MAX_VALUE");
        }
        if (pairMultiplier < 0) {
            throw new IllegalArgumentException("Pair payout multiplier cannot be negative");
        }
    }

    public static SlotRules defaults() {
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
                1
        );
    }
}
