package com.xshonsi.cobbleroyale.game.slots;

import com.xshonsi.cobbleroyale.game.common.RngService;

import java.math.BigInteger;
import java.util.List;
import java.util.Objects;

public final class SlotGame {
    private static final SlotSymbol[] SYMBOLS = SlotSymbol.values();

    private final RngService rng;
    private final SlotRules rules;
    private final int totalWeight;

    public SlotGame(RngService rng, SlotRules rules) {
        this.rng = Objects.requireNonNull(rng);
        this.rules = Objects.requireNonNull(rules);
        totalWeight = rules.weights().values().stream().mapToInt(Integer::intValue).sum();
    }

    public SlotResult spin(BigInteger wager) {
        if (wager.signum() <= 0) {
            throw new IllegalArgumentException("Wager must be positive");
        }
        SlotSymbol first = draw();
        SlotSymbol second = draw();
        SlotSymbol third = draw();

        int multiplier = 0;
        if (first == second && second == third) {
            multiplier = rules.tripleMultipliers().get(first);
        } else if (first == second || first == third || second == third) {
            multiplier = rules.pairMultiplier();
        }
        BigInteger payout = wager.multiply(BigInteger.valueOf(multiplier));
        return new SlotResult(List.of(first, second, third), payout, multiplier);
    }

    private SlotSymbol draw() {
        int ticket = rng.nextInt(totalWeight);
        for (SlotSymbol symbol : SYMBOLS) {
            ticket -= rules.weights().get(symbol);
            if (ticket < 0) {
                return symbol;
            }
        }
        throw new IllegalStateException("Random draw exceeded the total reel weight");
    }
}
