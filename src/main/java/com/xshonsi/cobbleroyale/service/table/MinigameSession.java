package com.xshonsi.cobbleroyale.service.table;

import com.google.gson.Gson;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameHandler;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameRegistry;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameSessionContext;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaRound;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameControl;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameNetworking;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Authoritative session for the Grand minigames. Handlers resolve gameplay and this session
 * coordinates practice scoring or a journaled round with the world's shared economy.
 */
public final class MinigameSession implements SessionHandle {
    private static final int ACTION_COOLDOWN_TICKS = 2;
    private static final int INTERACT_COOLDOWN_TICKS = 2;
    private static final int MIN_SAVING_WATCHDOG_TICKS = 600;
    private static final int MAX_STALE_ROUND_TICKS = 12_000;
    private static final BigInteger PERMILLE = BigInteger.valueOf(1_000);
    private static final Gson GSON = new Gson();

    private enum Settlement { FUNDING, PLAYING, SAVING }

    private static final class FundedRound {
        final UUID id;
        final CasinoEconomy economy;
        final BigInteger wager;
        final List<UUID> players;
        final long fundingDeadline;
        final Map<UUID, BigInteger> payouts = new LinkedHashMap<>();
        Settlement state = Settlement.FUNDING;
        long savingStartedAt;
        GrandVisualState resultVisual;

        FundedRound(UUID id, CasinoEconomy economy, BigInteger wager, List<UUID> players, long fundingDeadline) {
            this.id = id;
            this.economy = economy;
            this.wager = wager;
            this.players = List.copyOf(players);
            this.fundingDeadline = fundingDeadline;
        }
    }

    private record RecordedResult(String game, String resolution, GrandVisualState visual) {}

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
    private final GroupWagerConsent groupConsent = new GroupWagerConsent();
    private final Map<UUID, Integer> sessionPoints = new HashMap<>();

    private final long initialRevision = ThreadLocalRandom.current().nextLong(1L << 58);
    private long revision = initialRevision;
    private UUID roundId;
    private CasinoConfig roundConfig;
    private BigInteger lobbyWager;
    private BigInteger roundWager;
    private CasinoConfig.MinigameFundingResolution publishedLobbyFunding;
    private FundedRound fundedRound;
    private Map<UUID, BigInteger> receipt = Map.of();
    private long lastDecisionAt;
    private long showUntil;
    private long phaseFirstRevision = initialRevision;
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
            roundConfig = runtime.config();
            roundWager = lobbyWager;
            groupConsent.clear();
            receipt = Map.of();
            showUntil = 0L;
            return roundId;
        }

        @Override
        public void clearRound() {
            roundId = null;
            roundConfig = null;
            roundWager = null;
            receipt = Map.of();
            showUntil = 0L;
        }

        @Override
        public boolean confirmGroupWager(UUID actor, List<UUID> participants, String mode) {
            CasinoConfig.MinigameFundingResolution funding = fundingResolution();
            if (funding.isUnconfiguredWager()) {
                return false;
            }
            BigInteger stake = funding.wager();
            return stake == null || groupConsent.confirm(actor, participants, stake, mode, now());
        }

        @Override
        public void afterFunding(List<UUID> participants, Runnable start) {
            fundRound(participants, start);
        }

        @Override
        public boolean isFunded() {
            return fundedRound != null;
        }

        @Override
        public void award(UUID playerId, int practicePoints, int grossPermille) {
            FundedRound round = fundedRound;
            if (round == null) {
                MinigameSessionContext.super.award(playerId, practicePoints, grossPermille);
                return;
            }
            if (round.state != Settlement.PLAYING || !round.players.contains(playerId)
                    || grossPermille < 0 || grossPermille > 100_000 * minigameId.reservedWagerUnits()
                    || round.payouts.putIfAbsent(playerId, round.wager.multiply(BigInteger.valueOf(grossPermille))
                            .divide(PERMILLE)) != null) {
                throw new IllegalStateException("Invalid funded minigame award for round " + round.id);
            }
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
            if (!seats.containsKey(playerId) || delta <= 0) {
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
            if (fundedRound != null && MinigamePhase.SHOWING.equals(handler.phase())) {
                fundedRound.resultVisual = state;
            } else {
                table.updateVisual(state);
            }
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
        this.publishedLobbyFunding = runtime.config().resolveMinigameFunding(minigameId);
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
        refreshLobbyWager();
        if (!MinigameNetworking.supportsV3(player)) {
            MinigameNetworking.notifyIncompatibleV3(player);
            return;
        }
        if (wager() != null && !MinigameNetworking.supportsEconomy(player)) {
            MinigameNetworking.notifyEconomyClientRequired(player);
            return;
        }
        UUID id = player.getUUID();
        long now = now();
        Viewer existing = viewers.get(id);
        boolean wantsSeat = preferredSeat >= 0 && !seated(player) && canJoinNow();
        if (existing != null
                && existing.lastInteract != Long.MIN_VALUE && now - existing.lastInteract < INTERACT_COOLDOWN_TICKS) {
            return;
        }
        if (!runtime.allowPlayerAction(id, level.getServer().getTickCount())) {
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
            return;
        }
        viewer.lastAction = now;
        refreshLobbyWager();
        boolean sameFlightStop = minigameId == MinigameId.CRASH && "stop".equals(action.actionId())
                && MinigamePhase.PLAYING.equals(phase()) && action.revision() >= phaseFirstRevision
                && action.revision() <= revision;
        if (revision != action.revision() && !sameFlightStop) {
            sendSnapshot(player, false, true);
            return;
        }
        if ("leave".equals(action.actionId())) {
            if (seated(player)) {
                if (!tryReleaseSeat(id)) {
                    fail(player, "wager.pending");
                    sendSnapshot(player, false, true);
                }
            } else {
                sendSnapshot(player, false, true);
            }
            return;
        }
        if (fundingResolution().isFunded() && !MinigameNetworking.supportsEconomy(player)) {
            MinigameNetworking.notifyEconomyClientRequired(player);
            return;
        }
        if (settlementPending()) {
            sendSnapshot(player, false, true);
            return;
        }
        CasinoConfig.MinigameFundingResolution currentFunding = fundingResolution();
        BigInteger currentWager = currentFunding.wager();
        String offeredWager = currentWager == null ? null : currentWager.toString();
        String expectedMode = currentFunding.isExplicitPractice() ? "practice" : "cobbledollars";
        if (viewer.lastSnapshot == null
                || !Objects.equals(offeredWager, viewer.lastSnapshot.publicFields().get("wager"))
                || !Objects.equals(expectedMode, viewer.lastSnapshot.publicFields().get("economy_mode"))) {
            sendSnapshot(player, false, true);
            return;
        }
        if (MinigamePhase.SHOWING.equals(phase())
                && !Objects.equals(roundConfig == null ? currentFunding : roundConfig.resolveMinigameFunding(minigameId),
                        runtime.config().resolveMinigameFunding(minigameId))) {
            // Require a fresh action after displaying the updated cost/funding mode of the next round.
            handler.cancel(context);
            publishMutation();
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
        if ("set_wager".equals(action.actionId())) {
            setWager(player, action.option(), currentFunding);
            return;
        }
        if (currentFunding.isUnconfiguredWager() && !MinigamePhase.PLAYING.equals(phase())) {
            fail(player, "economy.wager_unconfigured");
            sendSnapshot(player, false, true);
            return;
        }
        if (!runtime.config().isMinigameEnabled(minigameId) && !MinigamePhase.PLAYING.equals(phase())) {
            fail(player, "game.disabled");
            sendSnapshot(player, false, true);
            return;
        }
        try {
            boolean mutated;
            if ("cancel".equals(action.actionId())) {
                if (!currentFunding.isExplicitPractice() || !hasSoloDecisions() || !MinigamePhase.PLAYING.equals(handler.phase())) {
                    throw new IllegalArgumentException("Cancellation is unavailable");
                }
                mutated = handler.cancel(context);
            } else {
                mutated = handler.onAction(context, id, action.actionId(), action.option());
            }
            if (mutated) {
                if (action.actionId().startsWith("omaha_mode_")) {
                    groupConsent.clear();
                }
                lastDecisionAt = now;
                publishMutation();
            } else {
                sendSnapshot(player, false, true);
            }
        } catch (IllegalArgumentException error) {
            fail(player, "action.invalid");
            sendSnapshot(player, false, true);
        }
    }

    public void tick() {
        if (closed || (fundedRound == null && MinigamePhase.LOBBY.equals(handler.phase())
                && viewers.isEmpty() && seats.isEmpty())) {
            return;
        }
        long now = now();
        boolean periodicUpdate = Math.floorMod(now + table.getBlockPos().asLong(), 20) == 0;
        if (periodicUpdate) {
            refreshLobbyWager();
        }
        boolean changed = periodicUpdate && pruneViewers();
        FundedRound round = fundedRound;
        if (changed && round != null && round.state == Settlement.PLAYING && !round.id.equals(roundId)) {
            publishMutation();
            return;
        }
        if (round != null && round.state == Settlement.FUNDING) {
            if (isEconomyUnavailable(round.economy)) {
                failRound(round, "economy.failed", null);
                return;
            }
            if (now >= round.fundingDeadline) {
                failRound(round, "wager.cancelled", null);
                return;
            }
        }
        if (round != null && round.state == Settlement.SAVING) {
            int watchdog = Math.max(effectiveReservationTicks(), MIN_SAVING_WATCHDOG_TICKS);
            if (isEconomyUnavailable(round.economy) || now - round.savingStartedAt >= watchdog) {
                CobbleRoyale.LOGGER.warn("Minigame {} {} exceeded SAVING watchdog or economy unavailable; recovering round {}",
                        minigameId.id(), table.getBlockPos(), round.id);
                failRound(round, "economy.failed", null);
            }
            return;
        }
        if (round != null && round.state == Settlement.PLAYING && round.id.equals(roundId) && hasSoloDecisions()
                && now - lastDecisionAt >= effectiveActionTicks()) {
            handler.cancel(context);
            publishMutation();
            return;
        }
        if (!settlementPending() && now >= showUntil) {
            changed |= handler.onTick(context);
        }
        if (changed) {
            publishMutation();
        } else if (!settlementPending() && handler.onTelemetryTick(context)) {
            publishToViewers();
        } else if (periodicUpdate && wager() != null && !viewers.isEmpty()) {
            publishToViewers();
        }
    }

    private CasinoConfig.MinigameFundingResolution fundingResolution() {
        CasinoConfig config = roundConfig == null ? runtime.config() : roundConfig;
        CasinoConfig.MinigameFundingResolution base = config.resolveMinigameFunding(minigameId);
        if (base.isFunded() && handler.practiceOnly()) {
            return new CasinoConfig.MinigameFundingResolution(CasinoConfig.MinigameFundingState.EXPLICIT_PRACTICE,
                    null, "practice_opponent");
        }
        BigInteger selected = roundConfig == null ? lobbyWager : roundWager;
        if (base.isFunded() && selected != null && wagerBounds(config).contains(selected)) {
            return new CasinoConfig.MinigameFundingResolution(base.state(), selected, base.diagnosticReason());
        }
        return base;
    }

    private boolean canSetWager(CasinoConfig.MinigameFundingResolution funding) {
        return funding.isFunded() && MinigamePhase.LOBBY.equals(phase())
                && runtime.canWager() && runtime.config().isMinigameEnabled(minigameId);
    }

    private WagerBounds wagerBounds(CasinoConfig config) {
        return new WagerBounds(config.minimumWager(), config.maximumWager().min(
                        config.maximumRoundTotal().divide(BigInteger.valueOf(minigameId.reservedWagerUnits()))),
                minigameId == MinigameId.OMAHA ? BigInteger.valueOf(OmahaRound.STARTING_ROUND_TOKENS) : BigInteger.ONE);
    }

    private record WagerBounds(BigInteger min, BigInteger max, BigInteger step) {
        private boolean contains(BigInteger value) {
            return value.compareTo(min) >= 0 && value.compareTo(max) <= 0 && value.mod(step).signum() == 0;
        }
    }

    private void setWager(ServerPlayer player, String amount, CasinoConfig.MinigameFundingResolution funding) {
        WagerBounds bounds = wagerBounds(runtime.config());
        if (!canSetWager(funding) || !TableAction.isPositiveAmount(amount)) {
            fail(player, "action.invalid");
        } else {
            BigInteger proposed = new BigInteger(amount);
            if (proposed.compareTo(bounds.min()) < 0 || proposed.compareTo(bounds.max()) > 0) {
                fail(player, "wager.limit", bounds.min().toString(), bounds.max().toString());
            } else if (!bounds.contains(proposed)) {
                fail(player, "v3.economy.wager_step", bounds.step().toString());
            } else if (!proposed.equals(funding.wager())) {
                lobbyWager = proposed;
                groupConsent.clear();
                lastDecisionAt = now();
                changed();
                return;
            }
        }
        sendSnapshot(player, false, true);
    }

    private BigInteger wager() {
        return fundingResolution().wager();
    }

    private boolean settlementPending() {
        return fundedRound != null && fundedRound.state != Settlement.PLAYING;
    }

    private String phase() {
        if (!settlementPending()) {
            return handler.phase();
        }
        return fundedRound.state == Settlement.FUNDING ? MinigamePhase.FUNDING : MinigamePhase.SAVING;
    }

    private boolean hasSoloDecisions() {
        return minigameId == MinigameId.HILO || minigameId == MinigameId.RED_DOG || minigameId == MinigameId.MINES;
    }

    private void fundRound(List<UUID> participants, Runnable start) {
        CasinoConfig.MinigameFundingResolution funding = fundingResolution();
        if (funding.isUnconfiguredWager()) {
            rejectStart("economy.wager_unconfigured");
            return;
        }
        if (funding.isExplicitPractice()) {
            start.run();
            return;
        }
        BigInteger stake = funding.wager();
        if (stake == null) {
            rejectStart("economy.wager_unconfigured");
            return;
        }
        if (roundId == null || fundedRound != null) {
            throw new IllegalStateException("Cannot fund minigame round while another funded round is active");
        }
        if (!runtime.canWager()) {
            rejectStart(runtime.unavailableReasonKey());
            return;
        }
        if (participants.isEmpty() || new HashSet<>(participants).size() != participants.size()) {
            rejectStart("wager.cancelled");
            return;
        }
        BigInteger reserved = stake.multiply(BigInteger.valueOf(minigameId.reservedWagerUnits()));
        if (reserved.multiply(BigInteger.valueOf(participants.size()))
                .compareTo(roundConfig.maximumRoundTotal()) > 0) {
            rejectStart("wager.round_limit", roundConfig.maximumRoundTotal().toString());
            return;
        }
        List<ServerPlayer> players = new ArrayList<>(participants.size());
        for (UUID id : participants) {
            ServerPlayer player = player(id);
            if (player == null || !seated(player) || !MinigameNetworking.supportsEconomy(player)) {
                rejectStart("wager.cancelled");
                return;
            }
            if (runtime.isSessionLimitReached(id)) {
                rejectStart("session.limit_reached");
                return;
            }
            players.add(player);
        }
        FundedRound round = new FundedRound(roundId, runtime.economy(), stake, participants,
                now() + roundConfig.reservationTicks());
        fundedRound = round;
        var requests = players.stream()
                .map(player -> round.economy.reserve(round.id, UUID.randomUUID(), player, reserved))
                .toList();
        CompletableFuture.allOf(requests.toArray(CompletableFuture[]::new)).whenComplete((unused, error) ->
                level.getServer().execute(() -> {
                    if (closed || fundedRound != round) {
                        return;
                    }
                    if (error != null) {
                        failRound(round, "economy.failed", error);
                        return;
                    }
                    if (requests.stream().anyMatch(result -> !result.join())) {
                        failRound(round, "wager.insufficient", null);
                        return;
                    }
                    if (players.stream().anyMatch(player -> player(player.getUUID()) != player || !seated(player))) {
                        failRound(round, "wager.cancelled", null);
                        return;
                    }
                    round.state = Settlement.PLAYING;
                    round.players.forEach(runtime::recordRealRound);
                    lastDecisionAt = now();
                    try {
                        start.run();
                        publishMutation();
                    } catch (RuntimeException failure) {
                        failRound(round, "economy.failed", failure);
                    }
                }));
    }

    private void rejectStart(String notice, String... args) {
        handler.cancel(context);
        context.clearRound();
        context.broadcastNotice(notice, args);
    }

    private void failRound(FundedRound round, String notice, Throwable failure) {
        if (failure != null) {
            CobbleRoyale.LOGGER.error("Minigame {} settlement failed for {}", minigameId.id(), round.id, failure);
        }
        refund(round);
        if (fundedRound == round && !closed) {
            fundedRound = null;
            rejectStart(notice);
            syncPhaseTracker();
            changed();
        }
    }

    private void refund(FundedRound round) {
        if (round == null || isEconomyUnavailable(round.economy)) {
            return;
        }
        round.economy.refund(round.id).whenComplete((ignored, failure) -> {
            if (failure != null) {
                CobbleRoyale.LOGGER.error("Minigame refund failed for {}", round.id, failure);
            }
        });
    }

    private boolean isEconomyUnavailable(CasinoEconomy economy) {
        return economy == null || !economy.isAvailable();
    }

    private int effectiveReservationTicks() {
        CasinoConfig config = roundConfig == null ? runtime.config() : roundConfig;
        return config.reservationTicks();
    }

    private int effectiveActionTicks() {
        CasinoConfig config = roundConfig == null ? runtime.config() : roundConfig;
        return config.actionTicks();
    }

    private void publishMutation() {
        FundedRound round = fundedRound;
        if (round != null && round.state == Settlement.PLAYING) {
            if (MinigamePhase.SHOWING.equals(handler.phase())) {
                recordResult(round, "completed");
            } else if (!round.id.equals(roundId)) {
                recordResult(round, "forfeit");
            }
        }
        syncPhaseTracker();
        changed();
    }

    private void recordResult(FundedRound round, String resolution) {
        round.state = Settlement.SAVING;
        round.savingStartedAt = now();
        // A Red Dog timeout/dismount forfeits the ante. The unused raise remains the player's.
        if ("forfeit".equals(resolution) && minigameId == MinigameId.RED_DOG) {
            round.players.forEach(id -> round.payouts.putIfAbsent(id, round.wager));
        }
        Map<UUID, BigInteger> gross = Map.copyOf(round.payouts);
        String result = GSON.toJson(new RecordedResult(minigameId.id(), resolution, round.resultVisual));
        round.economy.commitResult(round.id, result, gross).whenComplete((ignored, failure) ->
                level.getServer().execute(() -> {
                    if (closed || fundedRound != round) {
                        // Closing during SAVING leaves the submitted result in charge of settlement.
                        // A failed result still needs its refund, even when the table has gone away.
                        if (failure != null) {
                            refund(round);
                        }
                        return;
                    }
                    if (failure != null) {
                        failRound(round, "economy.failed", failure);
                        return;
                    }
                    fundedRound = null;
                    if (round.id.equals(roundId)) {
                        Map<UUID, BigInteger> returns = new LinkedHashMap<>();
                        round.players.forEach(id -> returns.put(id, gross.getOrDefault(id, BigInteger.ZERO)));
                        receipt = Map.copyOf(returns);
                        if (round.resultVisual != null) {
                            showUntil = now() + round.resultVisual.visualDuration();
                            table.updateVisual(round.resultVisual);
                        }
                    }
                    syncPhaseTracker();
                    changed();
                }));
    }

    private void syncPhaseTracker() {
        String current = phase();
        if (!current.equals(lastPhase)) {
            lastPhase = current;
            phaseEnteredAt = now();
            phaseFirstRevision = revision + 1;
        }
    }

    private boolean canJoinNow() {
        String phase = phase();
        return MinigamePhase.LOBBY.equals(phase) || MinigamePhase.STAGING.equals(phase);
    }

    private void playerLeft(UUID id) {
        unseat(id);
        FundedRound round = fundedRound;
        if (round != null && round.state == Settlement.FUNDING && round.players.contains(id)) {
            failRound(round, "wager.cancelled", null);
        } else if (!settlementPending()) {
            handler.onPlayerLeave(context, id);
        }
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
                groupConsent.clear();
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
            groupConsent.clear();
            if (seats.isEmpty()) {
                lobbyWager = null;
            }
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
                playerLeft(id);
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
            playerLeft(playerId);
            publishMutation();
        }
    }

    @Override
    public boolean tryReleaseSeat(UUID playerId) {
        if (!seats.containsKey(playerId)) {
            return true;
        }
        if (fundedRound != null && fundedRound.state == Settlement.FUNDING && fundedRound.players.contains(playerId)) {
            return false;
        }
        playerLeft(playerId);
        publishMutation();
        return true;
    }

    @Override
    public boolean isActiveForDiagnostics() {
        return !MinigamePhase.LOBBY.equals(phase()) || !seats.isEmpty() || !viewers.isEmpty();
    }

    public int seatedCount() {
        return seats.size();
    }

    public boolean hasPendingEconomicSettlement() {
        return !closed && fundedRound != null;
    }

    @Override
    public boolean isStuckForDiagnostics() {
        if (closed) {
            return false;
        }
        if (settlementPending()) {
            long entered = fundedRound.state == Settlement.SAVING ? fundedRound.savingStartedAt : phaseEnteredAt;
            return now() - entered >= Math.max(effectiveReservationTicks(), MIN_SAVING_WATCHDOG_TICKS);
        }
        String currentPhase = handler.phase();
        if (MinigamePhase.LOBBY.equals(currentPhase)) {
            return false;
        }
        long age = now() - phaseEnteredAt;
        if (age >= MAX_STALE_ROUND_TICKS) {
            return true;
        }
        if (MinigamePhase.SHOWING.equals(currentPhase)) {
            return false;
        }
        boolean noOnlineSeats = seats.keySet().stream().noneMatch(id -> player(id) != null);
        if (!noOnlineSeats) {
            return false;
        }
        if (fundedRound != null) {
            return age >= Math.max(effectiveReservationTicks(), MIN_SAVING_WATCHDOG_TICKS);
        }
        return MinigamePhase.STAGING.equals(currentPhase);
    }

    @Override
    public boolean recoverIfStuck() {
        if (!isStuckForDiagnostics()) {
            return false;
        }
        CobbleRoyale.LOGGER.warn("Admin recovery resetting stuck V3 table {} ({}) at {}",
                minigameId.id(), phase(), table.getBlockPos());
        FundedRound round = fundedRound;
        fundedRound = null;
        if (round != null) {
            refund(round);
        }
        handler.cancel(context);
        syncPhaseTracker();
        changed();
        return true;
    }

    private void cancelUnsettledRound() {
        FundedRound round = fundedRound;
        fundedRound = null;
        if (round != null && round.state != Settlement.SAVING) {
            refund(round);
        }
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
        cancelUnsettledRound();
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
        CasinoConfig.MinigameFundingResolution funding = fundingResolution();
        BigInteger stake = funding.wager();
        boolean explicitPractice = funding.isExplicitPractice();
        boolean persistent = funding.isFunded();
        boolean unconfigured = funding.isUnconfiguredWager();
        String phase = phase();
        MinigameProjection projection = settlementPending()
                ? new MinigameProjection(phase, Map.of(), Map.of(), List.of(), List.of(),
                        List.of(MinigameProjection.v3Text("phase." + phase)), List.of())
                : handler.project(context, sitting ? id : null);
        List<MinigameControl> controls = new ArrayList<>();
        if (sitting) {
            controls.add(MinigameControl.button("leave", new TableText("casino.cobbleroyale.action.leave")));
        } else if (canJoinNow()) {
            controls.add(MinigameControl.button("join", new TableText("casino.cobbleroyale.action.join")));
        }
        boolean enabled = runtime.config().isMinigameEnabled(minigameId);
        if (sitting && !unconfigured && (enabled || MinigamePhase.PLAYING.equals(phase))) {
            projection.controls().stream()
                    .filter(control -> explicitPractice || !"cancel".equals(control.actionId()))
                    .filter(control -> !persistent || runtime.canWager() || MinigamePhase.PLAYING.equals(phase))
                    .forEach(controls::add);
        }
        int points = explicitPractice ? sessionPoints.getOrDefault(id, 0) : 0;
        List<TableText> lines = new ArrayList<>();
        lines.add(new TableText("casino.cobbleroyale.table.seats",
                Integer.toString(seats.size()), Integer.toString(minigameId.maxSeats())));
        lines.add(new TableText(sitting ? "casino.cobbleroyale.table.seated" : "casino.cobbleroyale.table.watching"));
        var publicFields = new LinkedHashMap<>(projection.publicFields());
        var privateFields = new LinkedHashMap<>(sitting ? projection.privateFields() : Map.<String, String>of());
        publicFields.put("economy_mode", explicitPractice ? "practice" : "cobbledollars");
        publicFields.put("economy_status", resolveEconomyStatus(funding, phase));
        if (persistent) {
            publicFields.put("wager", stake.toString());
            if (minigameId.reservedWagerUnits() > 1) {
                publicFields.put("reserved_wager", stake.multiply(BigInteger.valueOf(minigameId.reservedWagerUnits())).toString());
            }
            publicFields.remove("round_points");
            privateFields.remove("own_points");
            privateFields.remove("own_round_points");
            if (sitting && runtime.canWager()) {
                if (canSetWager(funding)) {
                    WagerBounds bounds = wagerBounds(runtime.config());
                    privateFields.put("wager_minimum", bounds.min().toString());
                    privateFields.put("wager_maximum", bounds.max().toString());
                    privateFields.put("wager_step", bounds.step().toString());
                }
                BigInteger playerBalance = runtime.economy().balance(player);
                String balance = playerBalance.toString();
                privateFields.put("balance", balance.length() > 30
                        ? balance.substring(0, 16) + "…" + balance.substring(balance.length() - 8) : balance);
                if (canJoinNow() && playerBalance.compareTo(stake.multiply(BigInteger.valueOf(minigameId.reservedWagerUnits()))) < 0) {
                    privateFields.put("affordability", "insufficient");
                }
            }
            projection.lines().stream().filter(line -> !line.key().equals("casino.cobbleroyale.v3.points.round"))
                    .forEach(lines::add);
            if (sitting && groupConsent.waiting(id, stake, now())) {
                lines.add(MinigameProjection.v3Text("economy.waiting_for_players"));
            }
            if (sitting && receipt.containsKey(id)) {
                privateFields.put("economy_confirmed", "true");
                privateFields.put("own_receipt", receipt.get(id).toString());
                lines.add(MinigameProjection.v3Text("economy.gross", receipt.get(id).toString()));
            } else if (!runtime.canWager() && canJoinNow()) {
                lines.add(new TableText("casino.cobbleroyale." + runtime.unavailableReasonKey()));
            }
        } else if (unconfigured) {
            publicFields.remove("round_points");
            privateFields.remove("own_points");
            privateFields.remove("own_round_points");
            lines.add(new TableText("casino.cobbleroyale.economy.wager_unconfigured"));
        } else {
            lines.add(MinigameProjection.v3Text("points.session", Integer.toString(points)));
            lines.addAll(projection.lines());
        }
        if (!enabled && !MinigamePhase.PLAYING.equals(phase)) {
            lines.add(new TableText("casino.cobbleroyale.game.disabled"));
        }
        return new MinigameSnapshotPayload(table.getBlockPos(), revision, minigameId.id(),
                sessionId.toString(), roundId == null ? "" : roundId.toString(), phase, open, points,
                seats.size(), minigameId.maxSeats(), sitting, publicFields, privateFields, projection.publicCards(),
                sitting ? projection.privateCards() : List.of(), lines, controls);
    }

    private String resolveEconomyStatus(CasinoConfig.MinigameFundingResolution funding, String phase) {
        if (funding.isExplicitPractice()) {
            return "practice";
        }
        if (funding.isUnconfiguredWager()) {
            return "config_error";
        }
        if (MinigamePhase.FUNDING.equals(phase)) {
            return "funding";
        }
        if (MinigamePhase.SAVING.equals(phase)) {
            return "saving";
        }
        if (!runtime.canWager()) {
            return switch (runtime.unavailableReasonKey()) {
                case "economy.disabled" -> "disabled";
                case "economy.starting" -> "starting";
                case "economy.provider_missing" -> "provider_missing";
                case "economy.provider_incompatible" -> "provider_incompatible";
                case "economy.storage_failed" -> "storage_failed";
                case "economy.paused" -> "paused";
                default -> "unavailable";
            };
        }
        return "available";
    }

    private void refreshLobbyWager() {
        if (roundConfig != null) {
            return;
        }
        CasinoConfig config = runtime.config();
        if (!Objects.equals(publishedLobbyFunding, config.resolveMinigameFunding(minigameId))
                || lobbyWager != null && !wagerBounds(config).contains(lobbyWager)) {
            lobbyWager = null;
            groupConsent.clear();
            changed();
        }
    }

    private void changed() {
        if (roundConfig == null) {
            publishedLobbyFunding = runtime.config().resolveMinigameFunding(minigameId);
        }
        revision++;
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
