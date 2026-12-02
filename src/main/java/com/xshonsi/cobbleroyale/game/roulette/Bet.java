package com.xshonsi.cobbleroyale.game.roulette;

import java.util.Locale;

public record Bet(Pocket pocket, OutsideBet outside) {
    public Bet {
        if ((pocket == null) == (outside == null)) {
            throw new IllegalArgumentException("Bet requires a single pocket or outside target");
        }
    }

    public static Bet straight(Pocket pocket) {
        return new Bet(pocket, null);
    }

    public static Bet outside(OutsideBet outside) {
        return new Bet(null, outside);
    }

    public static Bet fromId(String id) {
        if (!id.isEmpty() && Character.isDigit(id.charAt(0))) {
            return straight(Pocket.fromLabel(id));
        }
        return outside(OutsideBet.valueOf(id.toUpperCase(Locale.ROOT)));
    }

    public String id() {
        return pocket != null ? pocket.uiLabel() : outside.id();
    }
}
