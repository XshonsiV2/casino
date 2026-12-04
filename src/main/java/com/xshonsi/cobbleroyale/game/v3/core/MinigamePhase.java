package com.xshonsi.cobbleroyale.game.v3.core;

/** Standard V3 minigame lifecycle phase identifiers (string wire values, never ordinals). */
public final class MinigamePhase {
    public static final String LOBBY = "lobby";
    public static final String STAGING = "staging";
    public static final String FUNDING = "funding";
    public static final String SAVING = "saving";
    public static final String PLAYING = "playing";
    public static final String SHOWING = "showing";

    public static final int MAX_SESSION_POINTS = 10_000;

    private MinigamePhase() {}
}
