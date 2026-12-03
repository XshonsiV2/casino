package com.xshonsi.cobbleroyale.ai;

import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;

import java.util.Objects;

/**
 * Educational no-wager statistical simulator for European (37 pockets) and American (38 pockets)
 * roulette. Observes empirical frequencies vs exact theoretical probabilities — NEVER predicts spins.
 */
public final class RouletteSimulator {
    public static final int MAX_SPINS = 10_000;

    public record Report(
            boolean american,
            int spins,
            int redCount,
            int blackCount,
            int greenCount,
            double theoreticalRedPct,
            double theoreticalGreenPct,
            double theoreticalRtpPct,
            double houseEdgePct
    ) {
        public double observedRedPct() { return spins == 0 ? 0.0 : 100.0 * redCount / spins; }
        public double observedBlackPct() { return spins == 0 ? 0.0 : 100.0 * blackCount / spins; }
        public double observedGreenPct() { return spins == 0 ? 0.0 : 100.0 * greenCount / spins; }
    }

    private RouletteSimulator() {}

    public static Report simulate(boolean american, int spins, RngService rng) {
        Objects.requireNonNull(rng, "rng");
        int clamped = Math.max(1, Math.min(MAX_SPINS, spins));
        RouletteGame game = new RouletteGame(rng, american ? RouletteRules.american() : RouletteRules.european());
        int red = 0;
        int black = 0;
        int green = 0;
        for (int i = 0; i < clamped; i++) {
            Pocket p = game.spin();
            switch (p.color()) {
                case RED -> red++;
                case BLACK -> black++;
                case GREEN -> green++;
            }
        }
        int totalPockets = american ? 38 : 37;
        double redPct = 100.0 * 18.0 / totalPockets;
        double greenPct = 100.0 * (american ? 2.0 : 1.0) / totalPockets;
        double rtp = 100.0 * 36.0 / totalPockets;
        double edge = 100.0 - rtp;
        return new Report(american, clamped, red, black, green, redPct, greenPct, rtp, edge);
    }
}
