package com.xshonsi.cobbleroyale.game.roulette;

import com.xshonsi.cobbleroyale.game.common.RngService;

import java.math.BigInteger;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

public final class RouletteGame {
    private static final List<Pocket> EUROPEAN_WHEEL = IntStream.of(
            0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10,
            5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26
    ).mapToObj(Pocket::new).toList();
    private static final List<Pocket> AMERICAN_WHEEL = IntStream.of(
            0, 28, 9, 26, 30, 11, 7, 20, 32, 17, 5, 22, 34, 15, 3, 24, 36, 13, 1,
            Pocket.DOUBLE_ZERO.number(), 27, 10, 25, 29, 12, 8, 19, 31, 18, 6, 21, 33, 16, 4, 23, 35, 14, 2
    ).mapToObj(Pocket::new).toList();

    private final RngService rng;
    private final RouletteRules rules;

    public RouletteGame(RngService rng, RouletteRules rules) {
        this.rng = Objects.requireNonNull(rng);
        this.rules = Objects.requireNonNull(rules);
    }

    public List<Pocket> wheel() {
        return wheelOrder(rules.doubleZero());
    }

    public static List<Pocket> wheelOrder(boolean doubleZero) {
        return doubleZero ? AMERICAN_WHEEL : EUROPEAN_WHEEL;
    }

    public Pocket spin() {
        List<Pocket> wheel = wheel();
        return wheel.get(rng.nextInt(wheel.size()));
    }

    public void validate(Bet bet) {
        if (bet.pocket() != null) {
            validatePocket(bet.pocket());
        }
    }

    public BigInteger payout(Bet bet, BigInteger wager, Pocket result) {
        validate(bet);
        validatePocket(result);
        if (wager.signum() <= 0) {
            throw new IllegalArgumentException("Wager must be positive");
        }
        if (bet.pocket() != null) {
            return bet.pocket().equals(result)
                    ? wager.multiply(BigInteger.valueOf(rules.straightMultiplier())) : BigInteger.ZERO;
        }
        OutsideBet outside = bet.outside();
        if (!outside.matches(result)) {
            return BigInteger.ZERO;
        }
        int multiplier = outside.isDozenOrColumn() ? rules.groupMultiplier() : rules.outsideMultiplier();
        return wager.multiply(BigInteger.valueOf(multiplier));
    }

    private void validatePocket(Pocket pocket) {
        if (Pocket.DOUBLE_ZERO.equals(Objects.requireNonNull(pocket)) && !rules.doubleZero()) {
            throw new IllegalArgumentException("Double zero is only available on the American wheel");
        }
    }
}
