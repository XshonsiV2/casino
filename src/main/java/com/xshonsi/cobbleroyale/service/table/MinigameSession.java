package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameHandler;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameRegistry;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameSessionContext;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameControl;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameNetworking;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Authoritative server-side session orchestrator for Grand V3 free-points minigames.
 * Completely isolated from CobbleDollars / CasinoEconomy; delegates all game rules to
 * a pluggable {@link MinigameHandler} resolved via {@link MinigameRegistry}.
 */
public final class MinigameSession implements SessionHandle {
    private static final int ACTION_COOLDOWN_TICKS = 2;
    private static final int INTERACT_COOLDOWN_TICKS = 2;
    private static final int MAX_STALE_ROUND_TICKS = 12_000;

    private record Occupant(int seatIndex, CasinoSeat mount) {}

    private static final class Viewer {
        private long lastAction = Long.MIN_VALUE;
        private long lastInteract = Long.MIN_VALUE;
        private MinigameSnapshotPayload lastSnapshot;
    }

    private final MinigameBlockEntity table;
    private final ServerLevel level;
    private final CasinoServer runtime;
    private final MinigameId minigameId;
    private final MinigameHandler handler;
    private final UUID sessionId = UUID.randomUUID();
    private final Map<UUID, Occupant> seats = new LinkedHashMap<>();
    private final Map<UUID, Viewer> viewers = new LinkedHashMap<>();
    private final Map<UUID, Integer> sessionPoints = new HashMap<>();

    private final long initialRevision = ThreadLocalRandom.current().nextLong(1L << 58);
    private long revision = initialRevision;
    private UUID roundId;
    private long phaseEnteredAt;
    private String lastPhase = MinigamePhase.LOBBY;
    private boolean closed;
    private long snapshotsSent;

    private final MinigameSessionContext context = new MinigameSessionContext() {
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
            return runtime.rng();
        }

        @Override
        public long currentTick() {
            return now();
        }

        @Override
        public long revision() {
            return revision;
        }

        @Override
        public List<UUID> seatedPlayers() {
            int size = seats.size();
            if (size == 0) {
                return List.of();
            }
            if (size == 1) {
                return List.of(seats.keySet().iterator().next());
            }
            List<Map.Entry<UUID, Occupant>> entries = new ArrayList<>(seats.entrySet());
            entries.sort(Comparator.comparingInt(e -> e.getValue().seatIndex()));
            List<UUID> ordered = new ArrayList<>(size);
            for (Map.Entry<UUID, Occupant> e : entries) {
                ordered.add(e.getKey());
            }
            return ordered;
        }

        @Override
        public boolean isSeated(UUID playerId) {
            return seats.containsKey(playerId);
        }

        @Override
        public String displayName(UUID playerId) {
            return name(playerId);
        }

        @Override
        public int sessionPoints(UUID playerId) {
            return sessionPoints.getOrDefault(playerId, 0);
        }

        @Override
        public void addSessionPoints(UUID playerId, int delta) {
            if (playerId == null || delta <= 0) {
                return;
            }
            int current = sessionPoints.getOrDefault(playerId, 0);
            int clamped = (int) Math.min(MinigamePhase.MAX_SESSION_POINTS, (long) current + delta);
            sessionPoints.put(playerId, clamped);
        }

        @Override
        public void updateVisual(int visualPhase, int visualResult, int visualAux, int visualDuration) {
            table.updateVisual(visualPhase, visualResult, visualAux, visualDuration);
        }

        @Override
        public void updateVisual(GrandVisualState state) {
            table.updateVisual(state);
        }

        @Override
        public void sendNotice(UUID playerId, String key, String... args) {
            ServerPlayer player = player(playerId);
            if (player != null) {
                fail(player, key, args);
            }
        }

        @Override
        public void broadcastNotice(String key, String... args) {
            for (UUID viewerId : viewers.keySet()) {
                ServerPlayer player = player(viewerId);
                if (player != null) {
                    fail(player, key, args);
                }
            }
        }
    };

    public MinigameSession(MinigameBlockEntity table, ServerLevel level, CasinoServer runtime) {
        this.table = table;
        this.level = level;
        this.runtime = runtime;
        this.minigameId = table.minigameId();
        this.handler = MinigameRegistry.create(minigameId);
        this.phaseEnteredAt = now();
        runtime.registerTable(this);
    }

    public UUID sessionId() {
        return sessionId;
    }

    public UUID roundId() {
        return roundId;
    }

    public long revision() {
        return revision;
    }

    public void interact(ServerPlayer player, int preferredSeat) {
        if (closed || !isEligiblePlayer(player)) {
            return;
        }
        if (!MinigameNetworking.supportsV3(player)) {
            MinigameNetworking.notifyIncompatibleV3(player);
            return;
        }
        UUID id = player.getUUID();
        long now = now();
        Viewer existing = viewers.get(id);
        boolean wantsSeat = preferredSeat >= 0 && !seated(player) && canJoinNow();
        if (existing != null && !wantsSeat
                && existing.lastInteract != Long.MIN_VALUE && now - existing.lastInteract < INTERACT_COOLDOWN_TICKS) {
            return;
        }
        if (existing == null && viewers.size() >= runtime.config().spectatorLimit()) {
            fail(player, "table.full");
            return;
        }
        if (wantsSeat) {
            join(player, preferredSeat, true);
        }
        runtime.watch(id, this);
        Viewer viewer = viewers.computeIfAbsent(id, ignored -> new Viewer());
        viewer.lastInteract = now;
        sendSnapshot(player, true, true);
    }

    public void onAction(ServerPlayer player, MinigameActionPayload action) {
        UUID id = player.getUUID();
        Viewer viewer = viewers.get(id);
        if (closed || viewer == null || !runtime.isWatching(id, this)) {
            return;
        }
        if (player.serverLevel() != level || !MinigameBlockEntity.inRange(player, table.getBlockPos())) {
            return;
        }
        // Strict session binding: packets from a prior closed/reopened session at the same BlockPos are ignored!
        if (!sessionId.toString().equals(action.sessionId())) {
            return;
        }
        if (!minigameId.id().equals(action.gameId())) {
            fail(player, "action.invalid");
            sendSnapshot(player, false, true);
            return;
        }
        if ("close".equals(action.actionId())) {
            if (action.revision() >= initialRevision && action.revision() <= revision) {
                stopWatching(id);
            }
            return;
        }
        long now = now();
        if (!isEligiblePlayer(player)) {
            return;
        }
        if (viewer.lastAction != Long.MIN_VALUE && now - viewer.lastAction < ACTION_COOLDOWN_TICKS) {
            sendSnapshot(player, false, true);
            return;
        }
        viewer.lastAction = now;
        if (revision != action.revision()) {
            sendSnapshot(player, false, true);
            return;
        }
        if ("leave".equals(action.actionId())) {
            if (seated(player)) {
                tryReleaseSeat(id);
            } else {
                sendSnapshot(player, false, true);
            }
            return;
        }
        if ("join".equals(action.actionId())) {
            if (seated(player)) {
                sendSnapshot(player, false, true);
            } else {
                join(player, -1, false);
            }
            return;
        }
        if (!seated(player)) {
            sendSnapshot(player, false, true);
            return;
        }
        if (!runtime.config().isMinigameEnabled(minigameId)) {
            fail(player, "game.disabled");
            sendSnapshot(player, false, true);
            return;
        }
        try {
            boolean mutated = "cancel".equals(action.actionId())
                    ? handler.cancel(context)
                    : handler.onAction(context, id, action.actionId(), action.option());
            if (mutated) {
                syncPhaseTracker();
                changed();
            } else {
                sendSnapshot(player, false, true);
            }
        } catch (IllegalArgumentException error) {
            fail(player, "action.invalid");
            sendSnapshot(player, false, true);
        }
    }

    public void tick() {
        if (closed || (MinigamePhase.LOBBY.equals(handler.phase()) && viewers.isEmpty() && seats.isEmpty())) {
            return;
        }
        long now = now();
        boolean changed = false;
        if (Math.floorMod(now + table.getBlockPos().asLong(), 20) == 0) {
            changed |= pruneViewers();
        }
        if (handler.onTick(context)) {
            changed = true;
        }
        if (changed) {
            syncPhaseTracker();
            changed();
        } else if (handler.onTelemetryTick(context)) {
            publishTelemetry();
        }
    }

    private void syncPhaseTracker() {
        String current = handler.phase();
        if (!current.equals(lastPhase)) {
            lastPhase = current;
            phaseEnteredAt = now();
        }
    }

    private boolean canJoinNow() {
        String phase = handler.phase();
        return MinigamePhase.LOBBY.equals(phase) || MinigamePhase.STAGING.equals(phase);
    }

    private void join(ServerPlayer player, int preferredSeat, boolean silent) {
        if (!canJoinNow()) {
            if (!silent) {
                fail(player, "table.join_closed");
            }
            return;
        }
        UUID id = player.getUUID();
        if (seated(player)) {
            return;
        }
        if (!runtime.prepareSeat(id, this)) {
            if (!silent) {
                fail(player, "wager.pending");
            }
            return;
        }
        unseat(id);
        int capacity = minigameId.maxSeats();
        List<Integer> order = new ArrayList<>(capacity);
        if (preferredSeat >= 0 && preferredSeat < capacity) {
            order.add(preferredSeat);
        }
        for (int i = 0; i < capacity; i++) {
            if (i != preferredSeat) {
                order.add(i);
            }
        }
        for (int candidate : order) {
            boolean taken = false;
            for (Occupant occ : seats.values()) {
                if (occ.seatIndex() == candidate) {
                    taken = true;
                    break;
                }
            }
            if (taken) {
                continue;
            }
            CasinoSeat mount = table.mount(player, candidate);
            if (mount != null) {
                seats.put(id, new Occupant(candidate, mount));
                sessionPoints.putIfAbsent(id, 0);
                runtime.recordSeat(id, this);
                changed();
                return;
            }
        }
        if (!silent) {
            fail(player, "table.no_chair");
        }
    }

    private boolean seated(ServerPlayer player) {
        Occupant occ = seats.get(player.getUUID());
        return occ != null && player.getVehicle() == occ.mount();
    }

    private void unseat(UUID id) {
        Occupant occ = seats.remove(id);
        sessionPoints.remove(id);
        runtime.removeSeat(id, this);
        if (occ != null) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && player.getVehicle() == occ.mount()) {
                player.stopRiding();
            }
            occ.mount().discard();
        }
    }

    private boolean pruneViewers() {
        if (viewers.isEmpty() && seats.isEmpty()) {
            return false;
        }
        List<UUID> staleViewers = null;
        for (UUID id : viewers.keySet()) {
            if (player(id) == null) {
                if (staleViewers == null) {
                    staleViewers = new ArrayList<>(2);
                }
                staleViewers.add(id);
            }
        }
        if (staleViewers != null) {
            for (UUID id : staleViewers) {
                stopWatching(id);
            }
        }
        List<UUID> staleSeats = null;
        for (UUID id : seats.keySet()) {
            ServerPlayer p = player(id);
            if (p == null || !seated(p)) {
                if (staleSeats == null) {
                    staleSeats = new ArrayList<>(2);
                }
                staleSeats.add(id);
            }
        }
        if (staleSeats != null) {
            for (UUID id : staleSeats) {
                unseat(id);
                handler.onPlayerLeave(context, id);
            }
            return true;
        }
        return false;
    }

    @Override
    public void stopWatching(UUID player) {
        viewers.remove(player);
        runtime.removeWatch(player, this);
    }

    @Override
    public void onPlayerLeave(UUID playerId) {
        if (closed) {
            return;
        }
        if (seats.containsKey(playerId)) {
            unseat(playerId);
            handler.onPlayerLeave(context, playerId);
            syncPhaseTracker();
            changed();
        }
    }

    @Override
    public boolean tryReleaseSeat(UUID playerId) {
        if (!seats.containsKey(playerId)) {
            return true;
        }
        unseat(playerId);
        handler.onPlayerLeave(context, playerId);
        syncPhaseTracker();
        changed();
        return true;
    }

    @Override
    public boolean isActiveForDiagnostics() {
        return !MinigamePhase.LOBBY.equals(handler.phase()) || !seats.isEmpty() || !viewers.isEmpty();
    }

    @Override
    public boolean isStuckForDiagnostics() {
        if (closed || MinigamePhase.LOBBY.equals(handler.phase())) {
            return false;
        }
        boolean noOnlineSeats = seats.keySet().stream().noneMatch(id -> player(id) != null);
        return noOnlineSeats || (now() - phaseEnteredAt >= MAX_STALE_ROUND_TICKS);
    }

    @Override
    public boolean recoverIfStuck() {
        if (!isStuckForDiagnostics()) {
            return false;
        }
        CobbleRoyale.LOGGER.warn("Admin recovery resetting stuck V3 table {} ({}) at {}",
                minigameId.id(), handler.phase(), table.getBlockPos());
        handler.cancel(context);
        syncPhaseTracker();
        changed();
        return true;
    }

    @Override
    public long snapshotsSent() {
        return snapshotsSent;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        runtime.unregisterTable(this);
        handler.cancel(context);
        for (UUID id : List.copyOf(seats.keySet())) {
            unseat(id);
        }
        sessionPoints.clear();
        for (UUID id : List.copyOf(viewers.keySet())) {
            stopWatching(id);
        }
    }

    public MinigameSnapshotPayload snapshotFor(ServerPlayer player, boolean open) {
        UUID id = player.getUUID();
        boolean sitting = seated(player);
        MinigameProjection projection = handler.project(context, id);
        List<MinigameControl> controls = new ArrayList<>();
        if (sitting) {
            controls.add(MinigameControl.button("leave", new TableText("casino.cobbleroyale.action.leave")));
        } else if (canJoinNow()) {
            controls.add(MinigameControl.button("join", new TableText("casino.cobbleroyale.action.join")));
        }
        if (sitting && runtime.config().isMinigameEnabled(minigameId)) {
            controls.addAll(projection.controls());
        }
        List<TableText> lines = new ArrayList<>();
        lines.add(new TableText("casino.cobbleroyale.table.seats",
                Integer.toString(seats.size()), Integer.toString(minigameId.maxSeats())));
        lines.add(new TableText(sitting ? "casino.cobbleroyale.table.seated" : "casino.cobbleroyale.table.watching"));
        lines.add(new TableText("casino.cobbleroyale.v3.points.session",
                Integer.toString(sessionPoints.getOrDefault(id, 0))));
        if (!runtime.config().isMinigameEnabled(minigameId)) {
            lines.add(new TableText("casino.cobbleroyale.game.disabled"));
        }
        lines.addAll(projection.lines());

        return new MinigameSnapshotPayload(
                table.getBlockPos(),
                revision,
                minigameId.id(),
                sessionId.toString(),
                roundId == null ? "" : roundId.toString(),
                projection.phase(),
                open,
                sessionPoints.getOrDefault(id, 0),
                seats.size(),
                minigameId.maxSeats(),
                sitting,
                projection.publicFields(),
                projection.privateFields(),
                projection.publicCards(),
                projection.privateCards(),
                lines,
                controls
        );
    }

    private void changed() {
        revision++;
        publishToViewers();
    }

    /** Sends updated server-confirmed telemetry (e.g. Crash flight altitude) without bumping revision. */
    private void publishTelemetry() {
        publishToViewers();
    }

    private void publishToViewers() {
        for (UUID id : viewers.keySet()) {
            ServerPlayer player = player(id);
            if (player != null) {
                sendSnapshot(player, false, false);
            }
        }
    }

    private void sendSnapshot(ServerPlayer player, boolean open, boolean response) {
        Viewer viewer = viewers.get(player.getUUID());
        if (viewer == null) {
            return;
        }
        MinigameSnapshotPayload current = snapshotFor(player, open);
        MinigameSnapshotPayload previous = viewer.lastSnapshot;
        boolean unchanged = previous != null && current.revision() == previous.revision()
                && current.phase().equals(previous.phase())
                && current.sessionPoints() == previous.sessionPoints()
                && current.seatCount() == previous.seatCount()
                && current.seated() == previous.seated()
                && current.publicFields().equals(previous.publicFields())
                && current.privateFields().equals(previous.privateFields())
                && current.publicCards().equals(previous.publicCards())
                && current.privateCards().equals(previous.privateCards())
                && current.lines().equals(previous.lines())
                && current.controls().equals(previous.controls());
        if (open || response || !unchanged) {
            viewer.lastSnapshot = current;
            snapshotsSent++;
            MinigameNetworking.sendSnapshot(player, current);
        }
    }

    private boolean isEligiblePlayer(ServerPlayer player) {
        return player != null && !player.isRemoved() && player.isAlive() && !player.isSpectator();
    }

    private ServerPlayer player(UUID id) {
        if (id == null) {
            return null;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
        return player != null && player.serverLevel() == level && isEligiblePlayer(player)
                && MinigameBlockEntity.inRange(player, table.getBlockPos())
                ? player : null;
    }

    private String name(UUID id) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
        return player == null ? id.toString().substring(0, 8) : player.getGameProfile().getName();
    }

    private long now() {
        return level.getGameTime();
    }

    private void fail(ServerPlayer player, String key, String... args) {
        String fullKey = key.startsWith("casino.cobbleroyale.") ? key : "casino.cobbleroyale." + key;
        MinigameNetworking.sendNotice(player, table.getBlockPos(), sessionId.toString(), new TableText(fullKey, args));
    }
}
