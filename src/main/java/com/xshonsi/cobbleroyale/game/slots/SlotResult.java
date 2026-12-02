package com.xshonsi.cobbleroyale.game.slots;

import java.math.BigInteger;
import java.util.List;

public record SlotResult(List<SlotSymbol> reels, BigInteger payout, int multiplier) {
    public SlotResult {
        reels = List.copyOf(reels);
        if (reels.size() != 3 || payout.signum() < 0 || multiplier < 0) {
            throw new IllegalArgumentException("Invalid slot result");
        }
    }
}
