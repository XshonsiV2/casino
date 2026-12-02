package com.xshonsi.cobbleroyale.game.slots;

public enum SlotSymbol {
    POKE_BALL("poke_ball"),
    GREAT_BALL("great_ball"),
    ULTRA_BALL("ultra_ball"),
    BERRY("berry"),
    STAR("star");

    private final String id;

    SlotSymbol(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
