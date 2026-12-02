package com.xshonsi.cobbleroyale.game.common;

public enum GameKind {
    SLOTS("slots"),
    BLACKJACK("blackjack"),
    EUROPEAN_ROULETTE("european_roulette"),
    AMERICAN_ROULETTE("american_roulette"),
    POKER("poker");

    private final String id;

    GameKind(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
