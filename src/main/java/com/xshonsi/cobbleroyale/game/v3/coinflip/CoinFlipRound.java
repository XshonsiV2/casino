package com.xshonsi.cobbleroyale.game.v3.coinflip;

import com.xshonsi.cobbleroyale.game.common.RngService;

import java.util.Locale;
import java.util.Objects;

/**
 * Pure domain engine for Coin Flip · Royal Mint.
 * Single explicit toss per round, uniform 50/50 via injectable {@link RngService}, no auto-chaining.
 */
public final class CoinFlipRound {
    public static final int WIN_GROSS_PERMILLE = 1_960;
    public static final int WIN_POINTS = 10;

    public enum Side {
        CROWN("crown", 0),
        CREST("crest", 1);

        private final String id;
        private final int visualCode;

        Side(String id, int visualCode) {
            this.id = id;
            this.visualCode = visualCode;
        }

        public String id() {
            return id;
        }

        public int visualCode() {
            return visualCode;
        }

        public static Side parse(String raw) {
            if (raw == null) {
                throw new IllegalArgumentException("Coin side is required");
            }
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "crown" -> CROWN;
                case "crest" -> CREST;
                default -> throw new IllegalArgumentException("Invalid coin side: " + raw);
            };
        }
    }

    public record Result(Side selected, Side landed, boolean matched, int roundPoints) {}

    private Result result;
    private boolean finished;

    public Result flip(Side selected, RngService rng) {
        Objects.requireNonNull(selected, "selected");
        Objects.requireNonNull(rng, "rng");
        if (finished) {
            throw new IllegalStateException("Coin flip round already finished");
        }
        Side landed = rng.nextInt(2) == 0 ? Side.CROWN : Side.CREST;
        boolean matched = selected == landed;
        result = new Result(selected, landed, matched, matched ? WIN_POINTS : 0);
        finished = true;
        return result;
    }

    public boolean finished() {
        return finished;
    }

    public Result result() {
        return result;
    }
}
