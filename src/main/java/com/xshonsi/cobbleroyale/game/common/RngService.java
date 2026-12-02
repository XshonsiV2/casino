package com.xshonsi.cobbleroyale.game.common;

import java.security.SecureRandom;

@FunctionalInterface
public interface RngService {
    /**
     * Draws a uniform value from zero (inclusive) to bound (exclusive).
     */
    int nextInt(int bound);

    static RngService secure() {
        SecureRandom random = new SecureRandom();
        random.nextInt();
        return random::nextInt;
    }
}
