package com.xshonsi.cobbleroyale.game.v3.core;

import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Deterministic in-memory {@link MinigameSessionContext} for pure JUnit testing of V3 handlers.
 */
public final class TestSessionContext implements MinigameSessionContext {
    private final UUID sessionId = UUID.randomUUID();
    private final List<UUID> seats = new ArrayList<>();
    private final Map<UUID, String> names = new LinkedHashMap<>();
    private final Map<UUID, Integer> points = new HashMap<>();
    private final List<String> notices = new ArrayList<>();

    private RngService rng;
    private long tick;
    private UUID roundId;
    private int visualPhase;
    private int visualResult = -1;
    private int visualAux;
    private int visualDuration;
    private GrandVisualState lastVisualState;
    private final List<GrandVisualState> visualHistory = new ArrayList<>();

    public TestSessionContext(RngService rng) {
        this.rng = rng;
    }

    public static RngService sequenceRng(int... values) {
        final int[] index = {0};
        return bound -> {
            int raw = values[index[0]++ % values.length];
            return Math.floorMod(raw, bound);
        };
    }

    public void seat(UUID playerId, String name) {
        if (!seats.contains(playerId)) {
            seats.add(playerId);
        }
        names.put(playerId, name);
        points.putIfAbsent(playerId, 0);
    }

    public void unseat(UUID playerId) {
        seats.remove(playerId);
        points.remove(playerId);
    }

    public void setRng(RngService rng) {
        this.rng = rng;
    }

    public void setTick(long tick) {
        this.tick = tick;
    }

    public void advanceTicks(long delta) {
        this.tick += delta;
    }

    public int visualPhase() {
        return visualPhase;
    }

    public int visualResult() {
        return visualResult;
    }

    public int visualAux() {
        return visualAux;
    }

    public int visualDuration() {
        return visualDuration;
    }

    public GrandVisualState lastVisualState() {
        return lastVisualState;
    }

    public List<GrandVisualState> visualHistory() {
        return List.copyOf(visualHistory);
    }

    public List<String> notices() {
        return List.copyOf(notices);
    }

    @Override
    public UUID sessionId() {
        return sessionId;
    }

    @Override
    public UUID roundId() {
        return roundId;
    }

    @Override
    public UUID beginNewRound() {
        roundId = UUID.randomUUID();
        return roundId;
    }

    @Override
    public void clearRound() {
        roundId = null;
    }

    @Override
    public RngService rng() {
        return rng;
    }

    @Override
    public long currentTick() {
        return tick;
    }

    @Override
    public List<UUID> seatedPlayers() {
        return List.copyOf(seats);
    }

    @Override
    public boolean isSeated(UUID playerId) {
        return seats.contains(playerId);
    }

    @Override
    public String displayName(UUID playerId) {
        return names.getOrDefault(playerId, playerId.toString().substring(0, 8));
    }

    @Override
    public int sessionPoints(UUID playerId) {
        return points.getOrDefault(playerId, 0);
    }

    @Override
    public void addSessionPoints(UUID playerId, int delta) {
        if (playerId == null || delta <= 0) {
            return;
        }
        int cur = points.getOrDefault(playerId, 0);
        points.put(playerId, (int) Math.min(MinigamePhase.MAX_SESSION_POINTS, (long) cur + delta));
    }

    @Override
    public void updateVisual(int visualPhase, int visualResult, int visualAux, int visualDuration) {
        this.visualPhase = visualPhase;
        this.visualResult = visualResult;
        this.visualAux = visualAux;
        this.visualDuration = visualDuration;
    }

    @Override
    public void updateVisual(GrandVisualState state) {
        if (state != null) {
            this.lastVisualState = state;
            this.visualHistory.add(state);
            updateVisual(state.visualPhase(), state.visualResult(), state.visualAux(), state.visualDuration());
        }
    }

    @Override
    public void sendNotice(UUID playerId, String key, String... args) {
        notices.add(playerId + ":" + key);
    }

    @Override
    public void broadcastNotice(String key, String... args) {
        notices.add("*:" + key);
    }
}
