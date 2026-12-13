package com.xshonsi.cobbleroyale.service.table;

import com.google.gson.Gson;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.ai.AiProfile;
import com.xshonsi.cobbleroyale.ai.PokerAgent;
import com.xshonsi.cobbleroyale.ai.ProfilePokerAgent;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotResult;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.game.v3.core.CardCode;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import com.xshonsi.cobbleroyale.mc.net.CasinoNetworking;
import com.xshonsi.cobbleroyale.mc.net.ControlInput;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableControl;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.Cards;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.RouletteState;
import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

import static com.xshonsi.cobbleroyale.service.table.TableSnapshotBuilder.TEXT_PREFIX;
import static com.xshonsi.cobbleroyale.service.table.TableSnapshotBuilder.control;
import static com.xshonsi.cobbleroyale.service.table.TableSnapshotBuilder.text;

public final class TableSession implements SessionHandle {
    enum Phase { LOBBY, BETTING, FUNDING, PLAYING, SAVING, ANIMATING, SHOWING }
    private enum PokerMode { VS_AI, HEADS_UP_1V1, OPEN_TABLE }
    private record Occupant(int index, CasinoSeat mount) {}

    public record SessionDiagnostics(
            GameKind kind,
            String phase,
            int seats,
            int viewers,
            boolean pending,
            boolean practice,
            boolean active,
            boolean stuck,
            long snapshotsSent
    ) {}

    private static final UUID AI_PLAYER_ID = UUID.fromString("00000000-0000-4000-8000-00000000a101");
    private static final String AI_DISPLAY_NAME = "CobbleBot";
    private static final int AI_THINK_TICKS = 14;
    private static final int ACTION_COOLDOWN_TICKS = 2;
    private static final int INTERACT_COOLDOWN_TICKS = 2;
    private static final int MIN_SAVING_WATCHDOG_TICKS = 600;

    private static final Map<AiProfile, PokerAgent> AI_AGENTS = buildAgents();
    private static final Gson GSON = new Gson();

    private static final class Viewer {
        private long lastAction = Long.MIN_VALUE;
        private long lastInteract = Long.MIN_VALUE;
        private TableVisualSnapshot lastSnapshot;
    }

    private final CasinoBlockEntity table;
    private final ServerLevel level;
    private final CasinoServer runtime;
    private final GameKind kind;
    private final UUID sessionId = UUID.randomUUID();
    private final Map<UUID, Occupant> seats = new LinkedHashMap<>();
    private final Map<UUID, Viewer> viewers = new LinkedHashMap<>();
    private final Map<UUID, BigInteger> stakes = new LinkedHashMap<>();
    private final Map<UUID, Integer> stakedSeats = new LinkedHashMap<>();
    private final RouletteBetLedger rouletteLedger;

    private final long initialRevision = ThreadLocalRandom.current().nextLong(1L << 58);
    private long revision = initialRevision;
    private long deadline;
    private long phaseEnteredAt;
    private int dealerIndex;
    private Phase phase = Phase.LOBBY;
    private boolean pending;
    private final Map<UUID, CompletableFuture<Boolean>> fundingRequests = new LinkedHashMap<>();
    private UUID fundingPlayer;
    private UUID fundingRequest;
    private boolean fundingAbandoning;
    private long fundingAbandonRetryAt;
    private long fundingStarted;
    private boolean closed;
    private UUID roundId;
    private CasinoConfig rules;
    private BlackjackRound blackjack;
    private HoldemRound holdem;
    private PokerMode pokerMode = PokerMode.VS_AI;
    private AiProfile pokerAiProfile;
    private boolean practiceRequested;
    private boolean publishedPractice;
    private boolean roundIsPractice;
    private long aiActAt;
    private final ArrayDeque<TableText> pokerHistoryLog = new ArrayDeque<>(6);
    private TableText resultLine;
    private Map<UUID, BigInteger> payouts = Map.of();
    private int visualResult = -1;
    private SlotResult lastSlotResult;
    private Pocket lastRoulettePocket;
    private int cardDealStep;
    private long snapshotsSent;

    public TableSession(CasinoBlockEntity table, ServerLevel level, CasinoServer runtime) {
        this.table = table;
        this.level = level;
        this.runtime = runtime;
        this.kind = table.kind();
        this.pokerAiProfile = runtime.config().defaultPokerAiProfile();
        this.practiceRequested = table.practiceMode();
        this.publishedPractice = isPractice();
        this.rouletteLedger = new RouletteBetLedger(table.rouletteHistory());
        this.phaseEnteredAt = now();
        runtime.registerTable(this);
    }

    private static Map<AiProfile, PokerAgent> buildAgents() {
        Map<AiProfile, PokerAgent> map = new EnumMap<>(AiProfile.class);
        for (AiProfile profile : AiProfile.values()) {
            map.put(profile, new ProfilePokerAgent(profile));
        }
        return map;
    }

    private boolean isPractice() {
        return roundId == null
                ? practiceRequested || runtime.config().demoOnlyMode() || kind == GameKind.POKER && pokerMode == PokerMode.VS_AI
                : roundIsPractice;
    }

    public void interact(ServerPlayer player) {
        interact(player, -1);
    }

    public void interact(ServerPlayer player, int preferredSeat) {
        if (closed || !isEligiblePlayer(player)) {
            return;
        }
        refreshPracticeMode();
        if (CasinoNetworking.isLegacyClient(player)) {
            CasinoNetworking.notifyIncompatible(player);
            return;
        }
        UUID id = player.getUUID();
        long now = now();
        Viewer existing = viewers.get(id);
        boolean wantsSeat = preferredSeat >= 0 && !seated(player) && (phase == Phase.LOBBY || phase == Phase.BETTING);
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
            join(player, preferredSeat, false);
        }
        runtime.watch(id, this);
        Viewer viewer = viewers.computeIfAbsent(id, ignored -> new Viewer());
        viewer.lastInteract = now;
        sendSnapshot(player, true, true);
    }

    public void onAction(ServerPlayer player, TableAction action) {
        UUID id = player.getUUID();
        Viewer viewer = viewers.get(id);
        if (closed || viewer == null || !runtime.isWatching(id, this)) {
            return;
        }
        if (action.action().equals("close")) {
            if (action.revision() >= initialRevision && action.revision() <= revision) {
                stopWatching(id);
            }
            return;
        }
        long now = now();
        if (!isEligiblePlayer(player)
                || (viewer.lastAction != Long.MIN_VALUE && now - viewer.lastAction < ACTION_COOLDOWN_TICKS)) {
            return;
        }
        viewer.lastAction = now;
        refreshPracticeMode();
        if (revision != action.revision()) {
            sendSnapshot(player, false, true);
            return;
        }
        if (action.action().equals("leave")) {
            if (seated(player)) {
                if (!tryReleaseSeat(id)) {
                    fail(player, "wager.pending");
                    sendSnapshot(player, false, true);
                }
            }
            return;
        }
        if (action.action().equals("join")) {
            join(player, -1, false);
            return;
        }
        if (!seated(player) || pending || ((phase == Phase.BETTING || phase == Phase.PLAYING) && now >= deadline)) {
            sendSnapshot(player, false, true);
            return;
        }
        try {
            if (phase == Phase.LOBBY || phase == Phase.BETTING) {
                wager(player, action);
            } else if (phase == Phase.PLAYING) {
                play(player, action);
            }
        } catch (IllegalArgumentException e) {
            fail(player, "action.invalid");
            sendSnapshot(player, false, true);
        }
    }

    public void tick() {
        if (closed || (phase == Phase.LOBBY && viewers.isEmpty() && seats.isEmpty() && !pending)) {
            return;
        }
        long now = now();
        if (Math.floorMod(now + table.getBlockPos().asLong(), 20) == 0) {
            refreshPracticeMode();
            boolean changedSeats = pruneViewers();
            if (changedSeats) {
                revision++;
            }
            if (phase != Phase.LOBBY || changedSeats || !viewers.isEmpty()) {
                publish();
            }
        }
        CasinoEconomy eco = runtime.economy();
        boolean ecoDown = !roundIsPractice && (eco == null || eco.availability() == CasinoEconomy.Availability.CLOSED
                || eco.availability() == CasinoEconomy.Availability.PAUSED);
        boolean interruptedBatch = phase == Phase.FUNDING && (ecoDown || now >= deadline
                || fundingRequests.keySet().stream().anyMatch(id -> {
                    ServerPlayer participant = player(id);
                    return participant == null || !seated(participant);
                }));
        if (interruptedBatch) {
            publishNotice(ecoDown ? "economy.failed" : "wager.cancelled");
            refund(roundId);
            reset();
            return;
        }
        if (pending) {
            if (ecoDown) {
                publishNotice("economy.failed");
                reset();
                return;
            }
            if (!fundingAbandoning && now >= fundingAbandonRetryAt && (player(fundingPlayer) == null
                    || now - fundingStarted >= effectiveRules().reservationTicks())) {
                // Never refund an already-dealt Blackjack round when an optional DOUBLE/SPLIT disconnects or times out.
                fundingAbandoning = true;
                UUID expectedRound = roundId;
                UUID reqId = fundingRequest;
                UUID playerId = fundingPlayer;
                if (eco != null && reqId != null && playerId != null) {
                    eco.resolveOrCancelPendingReservation(expectedRound, reqId, playerId).whenComplete((handled, err) ->
                            level.getServer().execute(() -> {
                                if (!closed && expectedRound.equals(roundId) && !Boolean.TRUE.equals(handled)) {
                                    fundingAbandoning = false;
                                    fundingAbandonRetryAt = now() + 20L;
                                }
                            }));
                } else {
                    fundingAbandoning = false;
                    fundingAbandonRetryAt = now + 20L;
                }
            }
        }
        if (phase == Phase.SAVING) {
            int watchdog = Math.max(effectiveRules().reservationTicks(), MIN_SAVING_WATCHDOG_TICKS);
            if (ecoDown || now - phaseEnteredAt >= watchdog) {
                CobbleRoyale.LOGGER.warn("Table {} {} exceeded SAVING watchdog or economy unavailable; recovering round {}",
                        level.dimension().location(), table.getBlockPos(), roundId);
                publishNotice("economy.failed");
                refund(roundId);
                reset();
            }
            return;
        }
        boolean absentTurn = false;
        if (phase == Phase.PLAYING && !pending) {
            UUID turn = blackjack != null ? blackjack.currentPlayer() : holdem.currentPlayer();
            if (AI_PLAYER_ID.equals(turn) && holdem != null) {
                if (aiActAt == 0L) {
                    aiActAt = now + AI_THINK_TICKS;
                }
                if (now >= aiActAt) {
                    aiActAt = 0L;
                    runAiTurn();
                }
                return;
            }
            ServerPlayer player = turn == null ? null : player(turn);
            absentTurn = player == null || !seated(player);
        }
        if (pending || (now < deadline && !absentTurn)) {
            return;
        }
        switch (phase) {
            case BETTING -> beginFunding();
            case PLAYING -> {
                if (blackjack != null) {
                    blackjack.timeout();
                } else if (holdem != null) {
                    holdem.timeout();
                }
                afterCardAction();
            }
            case ANIMATING -> {
                if (isRoulette() && visualResult >= 0 && visualResult <= Pocket.DOUBLE_ZERO.number()) {
                    rouletteLedger.recordHistory(visualResult);
                    syncRouletteVisual();
                }
                emitClassicVisual(GrandVisualState.STATE_SHOWING, 2, effectiveRules().resultTicks());
                advance(Phase.SHOWING, effectiveRules().resultTicks());
            }
            case SHOWING -> reset();
            case LOBBY, FUNDING, SAVING -> { }
        }
    }

    private void runAiTurn() {
        try {
            PokerAgent agent = AI_AGENTS.getOrDefault(pokerAiProfile, AI_AGENTS.get(AiProfile.BALANCED));
            PokerAgent.PublicContext ctx = PokerAgent.PublicContext.fromView(holdem.view(AI_PLAYER_ID), AI_PLAYER_ID);
            PokerAgent.Decision decision = agent.decide(ctx, runtime.rng());
            holdem.act(AI_PLAYER_ID, decision.action(), decision.raiseTo());
            TableText entry = decision.action() == HoldemRound.Action.RAISE
                    ? text("poker.ai_raise", AI_DISPLAY_NAME, decision.raiseTo().toString())
                    : text("poker.ai_" + decision.action().name().toLowerCase(Locale.ROOT), AI_DISPLAY_NAME);
            appendPokerLog(entry);
        } catch (RuntimeException error) {
            CobbleRoyale.LOGGER.error("Poker AI fallback triggered on table {}", table.getBlockPos(), error);
            if (holdem != null && !holdem.finished()) {
                holdem.timeout();
            }
        }
        afterCardAction();
    }

    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        runtime.unregisterTable(this);
        for (UUID id : List.copyOf(seats.keySet())) {
            unseat(id);
        }
        if (roundId != null && phase != Phase.SAVING && phase != Phase.ANIMATING && phase != Phase.SHOWING) {
            refund(roundId);
        }
        for (UUID id : List.copyOf(viewers.keySet())) {
            stopWatching(id);
        }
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
            if ((phase == Phase.LOBBY || phase == Phase.BETTING) && !pending) {
                clearUnfundedStake(playerId);
            } else {
                changed();
            }
        }
    }

    @Override
    public boolean tryReleaseSeat(UUID playerId) {
        if (!seats.containsKey(playerId)) {
            return true;
        }
        if (phase == Phase.FUNDING || (pending && playerId.equals(fundingPlayer))) {
            return false;
        }
        unseat(playerId);
        if ((phase == Phase.LOBBY || phase == Phase.BETTING) && !pending) {
            clearUnfundedStake(playerId);
        } else {
            changed();
        }
        return true;
    }

    private void clearUnfundedStake(UUID playerId) {
        boolean hadStake = stakes.remove(playerId) != null;
        stakedSeats.remove(playerId);
        boolean hadRoulette = rouletteLedger.clear(playerId);
        if (isRoulette() && hadRoulette) {
            syncRouletteVisual();
        }
        if (phase == Phase.BETTING) {
            if (stakes.isEmpty()) {
                roundId = null;
                rules = null;
                advance(Phase.LOBBY, 0);
                return;
            }
            if (!isRoulette() && shouldStartImmediately()) {
                beginFunding();
                return;
            }
        }
        changed();
    }

    SessionDiagnostics diagnostics() {
        boolean active = phase != Phase.LOBBY || !seats.isEmpty() || !viewers.isEmpty() || pending;
        return new SessionDiagnostics(
                kind, phase.name(), seats.size(), viewers.size(), pending,
                isPractice(), active, isStuck(), snapshotsSent
        );
    }

    @Override
    public long snapshotsSent() {
        return snapshotsSent;
    }

    @Override
    public boolean isActiveForDiagnostics() {
        return phase != Phase.LOBBY || !seats.isEmpty() || !viewers.isEmpty() || pending;
    }

    public int seatedCount() {
        return seats.size();
    }

    public boolean hasPendingEconomicSettlement() {
        if (closed || roundIsPractice) {
            return false;
        }
        return pending || !fundingRequests.isEmpty()
                || (roundId != null && (phase == Phase.FUNDING || phase == Phase.PLAYING || phase == Phase.SAVING));
    }

    @Override
    public boolean isStuckForDiagnostics() {
        return isStuck();
    }

    private boolean isStuck() {
        if (closed || phase == Phase.LOBBY) {
            return false;
        }
        long age = now() - phaseEnteredAt;
        if (phase == Phase.SAVING || phase == Phase.FUNDING) {
            return age >= Math.max(effectiveRules().reservationTicks(), MIN_SAVING_WATCHDOG_TICKS);
        }
        if (phase == Phase.PLAYING) {
            long playWatchdog = Math.max(effectiveRules().actionTicks() * 2L, MIN_SAVING_WATCHDOG_TICKS);
            return age >= playWatchdog && seats.keySet().stream().noneMatch(id -> player(id) != null);
        }
        return false;
    }

    @Override
    public boolean recoverIfStuck() {
        if (!isStuck()) {
            return false;
        }
        CobbleRoyale.LOGGER.warn("Admin recovery resetting stuck table {} {} in phase {} (round {})",
                level.dimension().location(), table.getBlockPos(), phase, roundId);
        publishNotice("wager.cancelled");
        if (roundId != null && phase != Phase.ANIMATING && phase != Phase.SHOWING) {
            refund(roundId);
        }
        reset();
        return true;
    }

    private void join(ServerPlayer player, int preferredSeat, boolean silent) {
        if (phase != Phase.LOBBY && phase != Phase.BETTING) {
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
        int capacity = capacity();
        List<Integer> order = new ArrayList<>(capacity);
        if (preferredSeat >= 0 && preferredSeat < capacity) {
            order.add(preferredSeat);
        }
        for (int index = 0; index < capacity; index++) {
            if (index != preferredSeat) {
                order.add(index);
            }
        }
        for (int candidate : order) {
            int ownSeat = stakedSeats.getOrDefault(id, candidate);
            if (candidate != ownSeat || seats.values().stream().anyMatch(seat -> seat.index() == candidate)
                    || stakedSeats.entrySet().stream().anyMatch(stake -> stake.getValue() == candidate
                    && !stake.getKey().equals(id))) {
                continue;
            }
            CasinoSeat mount = table.mount(player, candidate, capacity);
            if (mount != null) {
                seats.put(id, new Occupant(candidate, mount));
                runtime.recordSeat(id, this);
                changed();
                return;
            }
        }
        if (!silent) {
            fail(player, "table.no_chair");
        }
    }

    private int capacity() {
        CasinoConfig config = effectiveRules();
        return switch (kind) {
            case SLOTS -> 1;
            case BLACKJACK -> config.blackjack().maxSeats();
            case POKER -> switch (pokerMode) {
                case VS_AI -> 1;
                case HEADS_UP_1V1 -> 2;
                case OPEN_TABLE -> config.poker().maxSeats();
            };
            case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> config.rouletteSeats();
        };
    }

    private CasinoConfig effectiveRules() {
        return rules == null ? runtime.config() : rules;
    }

    private boolean seated(ServerPlayer player) {
        Occupant occupant = seats.get(player.getUUID());
        return occupant != null && player.getVehicle() == occupant.mount();
    }

    private void unseat(UUID id) {
        Occupant occupant = seats.remove(id);
        runtime.removeSeat(id, this);
        if (occupant != null) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && player.getVehicle() == occupant.mount()) {
                player.stopRiding();
            }
            occupant.mount().discard();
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
            ServerPlayer player = player(id);
            if (player == null || !seated(player)) {
                if (staleSeats == null) {
                    staleSeats = new ArrayList<>(2);
                }
                staleSeats.add(id);
            }
        }
        if (staleSeats != null) {
            for (UUID id : staleSeats) {
                unseat(id);
                if ((phase == Phase.LOBBY || phase == Phase.BETTING) && !pending) {
                    stakes.remove(id);
                    stakedSeats.remove(id);
                    rouletteLedger.clear(id);
                }
            }
            if (isRoulette() && (phase == Phase.LOBBY || phase == Phase.BETTING)) {
                syncRouletteVisual();
            }
            if (phase == Phase.BETTING && stakes.isEmpty()) {
                roundId = null;
                rules = null;
                advance(Phase.LOBBY, 0);
            }
            return true;
        }
        return false;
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
                && CasinoBlockEntity.inRange(player, table.getBlockPos())
                ? player : null;
    }

    private void wager(ServerPlayer player, TableAction action) {
        UUID id = player.getUUID();
        if (action.action().equals("practice_toggle") && phase == Phase.LOBBY && stakes.isEmpty()) {
            if (!runtime.config().demoOnlyMode()) {
                practiceRequested = !practiceRequested;
                table.setPracticeMode(practiceRequested);
                changed();
            }
            return;
        }
        if (isRoulette()) {
            rouletteAction(player, action);
            return;
        }
        if (kind == GameKind.POKER && phase == Phase.LOBBY && stakes.isEmpty()) {
            if (action.action().startsWith("poker_mode_")) {
                switchPokerMode(player, action.action());
                return;
            }
            if (action.action().equals("poker_ai_cycle")) {
                pokerAiProfile = pokerAiProfile.next();
                changed();
                return;
            }
        }
        if (action.action().equals("deal_now") && phase == Phase.BETTING && stakes.containsKey(id)) {
            if (kind == GameKind.BLACKJACK || (kind == GameKind.POKER && stakes.size() >= 2)) {
                beginFunding();
                return;
            }
        }
        if (!action.action().equals("bet") || stakes.containsKey(id)) {
            throw new IllegalArgumentException("Unexpected repeat wager");
        }
        CasinoConfig current = effectiveRules();
        if (!current.isGameEnabled(kind)) {
            fail(player, "game.disabled");
            return;
        }
        boolean practice = isPractice();
        BigInteger amount = action.amountValue();
        BigInteger minimum = kind == GameKind.POKER
                ? current.minimumWager().max(current.poker().bigBlind()) : current.minimumWager();
        BigInteger effectiveMax = current.maximumWager().min(current.maximumRoundTotal());
        if (amount.compareTo(minimum) < 0 || amount.compareTo(effectiveMax) > 0) {
            fail(player, "wager.limit", minimum.toString(), effectiveMax.toString());
            return;
        }
        if (!practice) {
            if (!hasFundedHouseEdge(current)) {
                fail(player, "rules.practice_only");
                return;
            }
            if (!runtime.canWager()) {
                fail(player, runtime.unavailableReasonKey());
                return;
            }
            if (runtime.isSessionLimitReached(id)) {
                fail(player, "session.limit_reached");
                return;
            }
        }
        int seatIndex = seats.get(id).index();
        if (seatIndex >= capacity()) {
            unseat(id);
            fail(player, "table.no_chair");
            changed();
            return;
        }
        if (roundId == null) {
            roundIsPractice = isPractice();
            roundId = UUID.randomUUID();
            rules = current;
        }
        stakedSeats.putIfAbsent(id, seatIndex);
        stakes.merge(id, amount, BigInteger::add);
        if (shouldStartImmediately()) {
            beginFunding();
        } else if (phase == Phase.LOBBY) {
            advance(Phase.BETTING, rules.bettingTicks());
        } else {
            changed();
        }
    }

    private boolean shouldStartImmediately() {
        return switch (kind) {
            case SLOTS -> true;
            case BLACKJACK -> seats.size() <= 1 || stakes.size() >= seats.size();
            case POKER -> switch (pokerMode) {
                case VS_AI -> true;
                case HEADS_UP_1V1 -> stakes.size() >= 2;
                case OPEN_TABLE -> stakes.size() >= 2 && stakes.size() >= seats.size();
            };
            case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> false;
        };
    }

    private void switchPokerMode(ServerPlayer player, String modeAction) {
        PokerMode target = switch (modeAction) {
            case "poker_mode_ai" -> PokerMode.VS_AI;
            case "poker_mode_1v1" -> PokerMode.HEADS_UP_1V1;
            case "poker_mode_open" -> PokerMode.OPEN_TABLE;
            default -> throw new IllegalArgumentException("Unknown poker mode: " + modeAction);
        };
        int targetCap = switch (target) {
            case VS_AI -> 1;
            case HEADS_UP_1V1 -> 2;
            case OPEN_TABLE -> runtime.config().poker().maxSeats();
        };
        if (seats.size() > targetCap) {
            fail(player, "poker.mode_too_many");
            return;
        }
        if (pokerMode != target) {
            pokerMode = target;
            changed();
        }
    }

    private void rouletteAction(ServerPlayer player, TableAction action) {
        switch (action.action()) {
            case "roulette_bet" -> placeRouletteBet(player, action);
            case "roulette_undo" -> undoRouletteBet(player);
            case "roulette_clear" -> clearRouletteBets(player);
            case "roulette_repeat" -> repeatRouletteBets(player);
            case "roulette_double" -> doubleRouletteBets(player);
            default -> throw new IllegalArgumentException("Unexpected roulette action: " + action.action());
        }
    }

    private void placeRouletteBet(ServerPlayer player, TableAction action) {
        UUID id = player.getUUID();
        CasinoConfig current = effectiveRules();
        Bet target = Bet.fromId(action.option());
        roulette(current).validate(target);
        if (!current.isGameEnabled(kind)) {
            fail(player, "game.disabled");
            return;
        }
        BigInteger balance = checkRealWagerEligibility(player, id);
        if (balance == null && !isPractice()) {
            return;
        }
        int seatIndex = seats.get(id).index();
        if (seatIndex >= capacity()) {
            unseat(id);
            fail(player, "table.no_chair");
            changed();
            return;
        }
        var outcome = rouletteLedger.place(id, target, action.amountValue(),
                stakes.getOrDefault(id, BigInteger.ZERO),
                current.minimumWager(), current.maximumWager(), current.maximumRoundTotal(),
                current.rouletteBetsPerPlayer(), isPractice() ? null : balance);
        if (!outcome.success()) {
            fail(player, outcome.errorKey(), outcome.errorArgs());
            return;
        }
        commitRouletteWager(current, id, seatIndex, outcome.newRoundTotal());
    }

    private void undoRouletteBet(ServerPlayer player) {
        UUID id = player.getUUID();
        BigInteger remaining = rouletteLedger.undo(id, stakes.getOrDefault(id, BigInteger.ZERO));
        if (remaining == null) {
            sendSnapshot(player, false, true);
            return;
        }
        if (remaining.signum() <= 0) {
            stakes.remove(id);
            stakedSeats.remove(id);
        } else {
            stakes.put(id, remaining);
        }
        afterRouletteBetRemoval();
    }

    private void clearRouletteBets(ServerPlayer player) {
        UUID id = player.getUUID();
        if (!stakes.containsKey(id)) {
            sendSnapshot(player, false, true);
            return;
        }
        rouletteLedger.clear(id);
        stakes.remove(id);
        stakedSeats.remove(id);
        afterRouletteBetRemoval();
    }

    private void afterRouletteBetRemoval() {
        syncRouletteVisual();
        if (stakes.isEmpty() && phase == Phase.BETTING) {
            roundId = null;
            rules = null;
            advance(Phase.LOBBY, 0);
        } else {
            changed();
        }
    }

    private void repeatRouletteBets(ServerPlayer player) {
        UUID id = player.getUUID();
        CasinoConfig current = effectiveRules();
        if (!current.isGameEnabled(kind)) {
            fail(player, "game.disabled");
            return;
        }
        BigInteger balance = checkRealWagerEligibility(player, id);
        if (balance == null && !isPractice()) {
            return;
        }
        int seatIndex = seats.get(id).index();
        if (seatIndex >= capacity()) {
            unseat(id);
            fail(player, "table.no_chair");
            changed();
            return;
        }
        var outcome = rouletteLedger.repeat(id, roulette(current), stakes.getOrDefault(id, BigInteger.ZERO),
                current.minimumWager(), current.maximumWager(), current.maximumRoundTotal(),
                current.rouletteBetsPerPlayer(), isPractice() ? null : balance);
        if (!outcome.success()) {
            fail(player, outcome.errorKey(), outcome.errorArgs());
            return;
        }
        commitRouletteWager(current, id, seatIndex, outcome.newRoundTotal());
    }

    private void doubleRouletteBets(ServerPlayer player) {
        UUID id = player.getUUID();
        CasinoConfig current = effectiveRules();
        if (!current.isGameEnabled(kind)) {
            fail(player, "game.disabled");
            return;
        }
        BigInteger balance = checkRealWagerEligibility(player, id);
        if (balance == null && !isPractice()) {
            return;
        }
        var outcome = rouletteLedger.doubleBets(id, current.minimumWager(), current.maximumWager(),
                current.maximumRoundTotal(), isPractice() ? null : balance);
        if (!outcome.success()) {
            fail(player, outcome.errorKey(), outcome.errorArgs());
            return;
        }
        stakes.put(id, outcome.newRoundTotal());
        syncRouletteVisual();
        changed();
    }

    private boolean hasFundedHouseEdge(CasinoConfig config) {
        return switch (kind) {
            case SLOTS -> config.slots().returnNumerator().compareTo(config.slots().returnDenominator()) < 0;
            case EUROPEAN_ROULETTE -> config.europeanRoulette().hasHouseEdge();
            case AMERICAN_ROULETTE -> config.americanRoulette().hasHouseEdge();
            case BLACKJACK -> config.blackjack().withinAuditedRules();
            case POKER -> true;
        };
    }

    private BigInteger checkRealWagerEligibility(ServerPlayer player, UUID id) {
        if (isPractice()) {
            return null;
        }
        if (!hasFundedHouseEdge(effectiveRules())) {
            fail(player, "rules.practice_only");
            return null;
        }
        if (!runtime.canWager()) {
            fail(player, runtime.unavailableReasonKey());
            return null;
        }
        if (runtime.isSessionLimitReached(id)) {
            fail(player, "session.limit_reached");
            return null;
        }
        return runtime.economy().balance(player);
    }

    private void commitRouletteWager(CasinoConfig current, UUID id, int seatIndex, BigInteger newRoundTotal) {
        if (roundId == null) {
            roundIsPractice = isPractice();
            roundId = UUID.randomUUID();
            rules = current;
        }
        stakedSeats.putIfAbsent(id, seatIndex);
        stakes.put(id, newRoundTotal);
        syncRouletteVisual();
        if (phase == Phase.LOBBY) {
            advance(Phase.BETTING, rules.bettingTicks());
        } else {
            changed();
        }
    }

    private void beginFunding() {
        stakes.keySet().removeIf(id -> {
            ServerPlayer player = player(id);
            return player == null || !seated(player);
        });
        rouletteLedger.retainPlayers(stakes.keySet());
        if (isRoulette()) {
            syncRouletteVisual();
        }
        boolean practice = isPractice();
        if (stakes.isEmpty() || (!practice && !runtime.canWager())) {
            reset();
            return;
        }
        if (kind == GameKind.POKER && pokerMode != PokerMode.VS_AI && stakes.size() < 2) {
            publishNotice(pokerMode == PokerMode.HEADS_UP_1V1 ? "poker.waiting_1v1" : "poker.more_players");
            reset();
            return;
        }
        if (practice) {
            startRound();
            return;
        }
        UUID expected = roundId;
        advance(Phase.FUNDING, effectiveRules().reservationTicks());
        for (var stake : orderedStakes()) {
            UUID id = stake.getKey();
            fundingRequests.put(id, runtime.economy().reserve(expected, UUID.randomUUID(), player(id), stake.getValue()));
        }
        CompletableFuture.allOf(fundingRequests.values().toArray(CompletableFuture[]::new)).whenComplete((ignored, failure) ->
                level.getServer().execute(() -> {
                    if (closed || !expected.equals(roundId)) {
                        return;
                    }
                    if (failure != null) {
                        CobbleRoyale.LOGGER.error("Wager reservation failed for round {}", expected, failure);
                        publishNotice("economy.failed");
                        refund(expected);
                        reset();
                        return;
                    }
                    for (var request : fundingRequests.entrySet()) {
                        if (!Boolean.TRUE.equals(request.getValue().getNow(false))) {
                            UUID id = request.getKey();
                            stakes.remove(id);
                            stakedSeats.remove(id);
                            ServerPlayer player = player(id);
                            if (player != null) {
                                fail(player, "wager.insufficient");
                            }
                        }
                    }
                    fundingRequests.clear();
                    rouletteLedger.retainPlayers(stakes.keySet());
                    if (isRoulette()) {
                        syncRouletteVisual();
                    }
                    boolean departedFunded = stakes.keySet().stream().anyMatch(id -> {
                        ServerPlayer participant = player(id);
                        return participant == null || !seated(participant);
                    });
                    if (departedFunded) {
                        publishNotice("wager.cancelled");
                        refund(expected);
                        reset();
                    } else if (stakes.isEmpty()) {
                        refund(expected);
                        reset();
                    } else {
                        startRound();
                    }
                }));
    }

    private void fund(ServerPlayer player, BigInteger amount, Runnable onFunded) {
        if (roundIsPractice) {
            onFunded.run();
            return;
        }
        UUID expected = roundId;
        UUID requestId = UUID.randomUUID();
        pending = true;
        fundingPlayer = player.getUUID();
        fundingRequest = requestId;
        fundingAbandoning = false;
        fundingStarted = now();
        changed();
        runtime.economy().reserve(expected, requestId, player, amount).whenComplete((funded, failure) ->
                level.getServer().execute(() -> {
                    if (closed || !expected.equals(roundId)) {
                        return;
                    }
                    pending = false;
                    fundingPlayer = null;
                    fundingRequest = null;
                    fundingAbandoning = false;
                    deadline += now() - fundingStarted;
                    if (failure != null) {
                        CobbleRoyale.LOGGER.error("Additional wager reservation failed for round {}", expected, failure);
                        if (player(player.getUUID()) == player) {
                            fail(player, "economy.failed");
                        }
                        changed();
                    } else if (Boolean.TRUE.equals(funded)) {
                        if (phase != Phase.PLAYING || blackjack == null || blackjack.finished()) {
                            return;
                        }
                        // Extra stake is already durably committed; always apply it even if the player dismounted/disconnected.
                        onFunded.run();
                    } else {
                        if (player(player.getUUID()) == player) {
                            fail(player, "wager.insufficient");
                        }
                        changed();
                    }
                }));
    }

    private void startRound() {
        if (kind == GameKind.POKER && pokerMode != PokerMode.VS_AI && stakes.size() < 2) {
            publishNotice(pokerMode == PokerMode.HEADS_UP_1V1 ? "poker.waiting_1v1" : "poker.more_players");
            refund(roundId);
            reset();
            return;
        }
        if (!roundIsPractice) {
            for (UUID playerId : stakes.keySet()) {
                runtime.recordRealRound(playerId);
            }
        }
        switch (kind) {
            case SLOTS -> {
                var stake = stakes.entrySet().iterator().next();
                var result = new SlotGame(runtime.rng(), rules.slots()).spin(stake.getValue());
                lastSlotResult = result;
                lastRoulettePocket = null;
                List<SlotSymbol> reels = result.reels();
                int packed = result.packGrid();
                TableText summary = !result.winningLines().isEmpty()
                        ? text("result.slots_win", Integer.toString(result.winningLines().size()),
                                Integer.toString(result.multiplier()))
                        : TableText.withTranslatedArgs(TEXT_PREFIX + "result.slots",
                                TEXT_PREFIX + "symbol." + reels.get(0).id(),
                                TEXT_PREFIX + "symbol." + reels.get(1).id(),
                                TEXT_PREFIX + "symbol." + reels.get(2).id());
                finish(result, Map.of(stake.getKey(), result.payout()), packed, summary);
            }
            case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> {
                RouletteGame roulette = roulette(rules);
                Pocket pocket = roulette.spin();
                lastRoulettePocket = pocket;
                lastSlotResult = null;
                Map<UUID, BigInteger> gross = rouletteLedger.settle(roulette, pocket);
                finish(pocket, gross, pocket.number(), text("result.roulette", pocket.uiLabel()));
            }
            case BLACKJACK -> {
                LinkedHashMap<UUID, BigInteger> ordered = new LinkedHashMap<>();
                orderedStakes().forEach(stake -> ordered.put(stake.getKey(), stake.getValue()));
                blackjack = new BlackjackRound(rules.blackjack(), ordered, runtime.rng());
                startCards();
            }
            case POKER -> {
                List<HoldemRound.Seat> players = new ArrayList<>(orderedStakes().stream()
                        .map(stake -> new HoldemRound.Seat(stake.getKey(), stake.getValue())).toList());
                if (pokerMode == PokerMode.VS_AI && players.size() == 1) {
                    players.add(new HoldemRound.Seat(AI_PLAYER_ID, players.getFirst().buyIn()));
                }
                aiActAt = 0L;
                pokerHistoryLog.clear();
                holdem = new HoldemRound(rules.poker(), players, Math.floorMod(dealerIndex++, players.size()),
                        runtime.rng(), !roundIsPractice);
                startCards();
            }
        }
    }

    private List<Map.Entry<UUID, BigInteger>> orderedStakes() {
        return stakes.entrySet().stream()
                .sorted(Comparator.comparingInt(stake -> stakedSeats.getOrDefault(stake.getKey(), Integer.MAX_VALUE)))
                .toList();
    }

    private void startCards() {
        cardDealStep = 0;
        if (blackjack != null ? !blackjack.finished() : !holdem.finished()) {
            cardDealStep = 1;
            emitClassicVisual(GrandVisualState.STATE_PLAYING, 1, effectiveRules().actionTicks());
        }
        afterCardAction();
    }

    private void play(ServerPlayer player, TableAction action) {
        UUID id = player.getUUID();
        if (blackjack != null) {
            BlackjackRound.Action next = BlackjackRound.Action.valueOf(action.action().toUpperCase(Locale.ROOT));
            if (!blackjack.actions(id).contains(next)) {
                throw new IllegalArgumentException("Blackjack action is unavailable");
            }
            BigInteger extra = blackjack.requiredAdditionalWager(id, next);
            if (extra.signum() > 0) {
                BigInteger handWager = next == BlackjackRound.Action.DOUBLE
                        ? extra.multiply(BigInteger.TWO) : extra;
                BigInteger total = stakes.get(id).add(extra);
                if (!roundIsPractice && !runtime.canWager()) {
                    fail(player, runtime.unavailableReasonKey());
                    return;
                }
                if (!roundIsPractice && runtime.economy().balance(player).compareTo(extra) < 0) {
                    fail(player, "wager.insufficient");
                    return;
                }
                if (handWager.compareTo(rules.maximumWager()) > 0) {
                    fail(player, "wager.limit", rules.minimumWager().toString(), rules.maximumWager().toString());
                    return;
                }
                if (total.compareTo(rules.maximumRoundTotal()) > 0) {
                    fail(player, "wager.round_limit", rules.maximumRoundTotal().toString());
                    return;
                }
                fund(player, extra, () -> {
                    stakes.put(id, total);
                    blackjack.act(id, next);
                    afterCardAction();
                });
                return;
            }
            blackjack.act(id, next);
        } else if (holdem != null) {
            HoldemRound.Action next = HoldemRound.Action.valueOf(action.action().toUpperCase(Locale.ROOT));
            BigInteger raiseTo = next == HoldemRound.Action.RAISE ? action.amountValue() : null;
            holdem.act(id, next, raiseTo);
            TableText entry = next == HoldemRound.Action.RAISE
                    ? text("poker.ai_raise", name(id), raiseTo.toString())
                    : text("poker.ai_" + next.name().toLowerCase(Locale.ROOT), name(id));
            appendPokerLog(entry);
        }
        afterCardAction();
    }

    private void appendPokerLog(TableText entry) {
        while (pokerHistoryLog.size() >= 4) {
            pokerHistoryLog.removeFirst();
        }
        pokerHistoryLog.addLast(entry);
    }

    private void afterCardAction() {
        if (blackjack != null && blackjack.finished()) {
            finish(blackjack.view(null), blackjack.payouts(), -1, text("result.cards"));
        } else if (holdem != null && holdem.finished()) {
            finish(holdem.view(null), holdem.payouts(), -1, text("result.cards"));
        } else {
            cardDealStep++;
            emitClassicVisual(GrandVisualState.STATE_PLAYING, 1, effectiveRules().actionTicks());
            advance(Phase.PLAYING, effectiveRules().actionTicks());
        }
    }

    private void finish(Object projection, Map<UUID, BigInteger> gross, int result, TableText summary) {
        UUID expected = roundId;
        Map<UUID, BigInteger> humanPayouts = new LinkedHashMap<>();
        gross.forEach((pid, amt) -> {
            if (!AI_PLAYER_ID.equals(pid)) {
                humanPayouts.put(pid, amt);
            }
        });
        if (roundIsPractice) {
            applyRoundResult(summary, humanPayouts, result);
            return;
        }
        CasinoEconomy eco = runtime.economy();
        if (eco == null) {
            publishNotice("economy.failed");
            reset();
            return;
        }
        String outcome = GSON.toJson(new RecordedOutcome(kind.id(), projection));
        advance(Phase.SAVING, 0);
        eco.commitResult(expected, outcome, Map.copyOf(humanPayouts)).whenComplete((ignored, failure) ->
                level.getServer().execute(() -> {
                    if (failure != null) {
                        CobbleRoyale.LOGGER.error("Could not commit result for round {}", expected, failure);
                        refund(expected);
                    }
                    if (closed || !expected.equals(roundId)) {
                        return;
                    }
                    if (failure != null) {
                        publishNotice("economy.failed");
                        reset();
                        return;
                    }
                    applyRoundResult(summary, humanPayouts, result);
                }));
    }

    private void applyRoundResult(TableText summary, Map<UUID, BigInteger> humanPayouts, int result) {
        if (!roundIsPractice && runtime.economy() != null && runtime.canWager()) {
            runtime.economy().tick();
        }
        resultLine = summary;
        payouts = Map.copyOf(humanPayouts);
        visualResult = result;
        if (kind == GameKind.BLACKJACK || kind == GameKind.POKER) {
            int duration = Math.min(effectiveRules().resultTicks(), 100);
            cardDealStep++;
            emitClassicVisual(GrandVisualState.STATE_SHOWING, 2, duration);
            advance(Phase.SHOWING, duration);
        } else {
            int duration = effectiveRules().animationTicks();
            emitClassicVisual(GrandVisualState.STATE_ANIMATING, 1, duration);
            advance(Phase.ANIMATING, duration);
        }
    }

    private void emitClassicVisual(String state, int legacyPhase, int duration) {
        String rId = roundId == null ? "" : roundId.toString();
        GrandVisualState.Builder b = GrandVisualState.builder(kind.id())
                .session(sessionId.toString(), rId, revision, 0L);
        switch (kind) {
            case SLOTS -> {
                String event = GrandVisualState.STATE_SHOWING.equals(state)
                        ? GrandVisualState.EVENT_SPIN_RESULT : GrandVisualState.EVENT_SPIN_START;
                b.state(state, event).legacy(legacyPhase, visualResult,
                        lastSlotResult == null ? 0 : lastSlotResult.winningLines().size(), duration);
                if (lastSlotResult != null) {
                    List<SlotSymbol> reels = lastSlotResult.reels();
                    b.putInt("grid_packed", visualResult)
                            .putInt("reel_1", reels.get(0).ordinal())
                            .putInt("reel_2", reels.get(1).ordinal())
                            .putInt("reel_3", reels.get(2).ordinal())
                            .putInt("winning_lines", lastSlotResult.winningLines().size())
                            .putInt(GrandVisualState.SLOTS_WINNING_LINE_MASK, lastSlotResult.winningLineMask())
                            .putInt("jackpot", lastSlotResult.jackpot() ? 1 : 0);
                }
            }
            case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> {
                boolean american = kind == GameKind.AMERICAN_ROULETTE;
                String event = GrandVisualState.STATE_SHOWING.equals(state)
                        ? GrandVisualState.EVENT_SPIN_RESULT : GrandVisualState.EVENT_WHEEL_SPIN;
                Pocket pocket = lastRoulettePocket;
                int wheelIdx = pocket == null ? -1 : RouletteGame.wheelOrder(american).indexOf(pocket);
                b.state(state, event).legacy(legacyPhase, visualResult, Math.max(0, wheelIdx), duration);
                if (pocket != null) {
                    b.putInt("pocket_number", pocket.number())
                            .putInt("wheel_index", wheelIdx)
                            .putInt("wheel_size", american ? 38 : 37)
                            .putString("pocket_label", pocket.uiLabel())
                            .putString("pocket_color", pocket.color().name().toLowerCase(Locale.ROOT));
                }
            }
            case BLACKJACK -> {
                boolean showing = GrandVisualState.STATE_SHOWING.equals(state);
                String event = showing ? GrandVisualState.EVENT_SHOWDOWN : GrandVisualState.EVENT_CARD_DEAL;
                List<String> dealerPublic = List.of();
                int hiddenCount = 0;
                if (blackjack != null) {
                    BlackjackRound.View pubView = blackjack.view(null);
                    dealerPublic = pubView.dealerCards().stream().map(CardCode::encode).toList();
                    hiddenCount = (!showing && dealerPublic.size() == 1) ? 1 : 0;
                }
                b.state(state, event)
                        .legacy(legacyPhase, dealerPublic.size(), hiddenCount, duration)
                        .publicCards(dealerPublic)
                        .putInt("dealer_hidden_count", hiddenCount)
                        .putInt("deal_step", cardDealStep);
            }
            case POKER -> {
                boolean showing = GrandVisualState.STATE_SHOWING.equals(state);
                String event = showing ? GrandVisualState.EVENT_SHOWDOWN : GrandVisualState.EVENT_CARD_DEAL;
                List<String> boardPublic = List.of();
                String street = "preflop";
                if (holdem != null) {
                    HoldemRound.View pubView = holdem.view(null);
                    boardPublic = pubView.board().stream().map(CardCode::encode).toList();
                    street = pubView.street().name().toLowerCase(Locale.ROOT);
                }
                b.state(state, event)
                        .legacy(legacyPhase, boardPublic.size(), cardDealStep, duration)
                        .publicCards(boardPublic)
                        .putInt("board_count", boardPublic.size())
                        .putInt("deal_step", cardDealStep)
                        .putString("street", street);
            }
        }
        table.updateVisual(b.build());
    }

    private record RecordedOutcome(String game, Object result) {}

    private void refund(UUID round) {
        if (roundIsPractice || round == null || runtime.economy() == null
                || runtime.economy().availability() == CasinoEconomy.Availability.CLOSED
                || runtime.economy().availability() == CasinoEconomy.Availability.PAUSED) {
            return;
        }
        runtime.economy().refund(round).exceptionally(failure -> {
            CobbleRoyale.LOGGER.error("Could not refund round {}", round, failure);
            return null;
        });
    }

    private void reset() {
        roundId = null;
        rules = null;
        pending = false;
        blackjack = null;
        holdem = null;
        roundIsPractice = false;
        aiActAt = 0L;
        pokerHistoryLog.clear();
        resultLine = null;
        stakes.clear();
        stakedSeats.clear();
        fundingPlayer = null;
        fundingRequest = null;
        fundingAbandoning = false;
        fundingAbandonRetryAt = 0L;
        fundingRequests.clear();
        rouletteLedger.clearRound();
        payouts = Map.of();
        visualResult = -1;
        lastSlotResult = null;
        lastRoulettePocket = null;
        cardDealStep = 0;
        if (isRoulette()) {
            syncRouletteVisual();
        }
        table.updateVisual(GrandVisualState.idle(kind.id(), sessionId.toString(), revision, 0L));
        advance(Phase.LOBBY, 0);
    }

    private void syncRouletteVisual() {
        table.updateRouletteVisual(rouletteLedger.toWorldChips(this::seatColorIndex), rouletteLedger.history());
    }

    private int seatColorIndex(UUID playerId) {
        Integer staked = stakedSeats.get(playerId);
        if (staked != null) {
            return Math.floorMod(staked, 8);
        }
        Occupant occupant = seats.get(playerId);
        return occupant == null ? 0 : Math.floorMod(occupant.index(), 8);
    }

    private RouletteGame roulette(CasinoConfig config) {
        return new RouletteGame(runtime.rng(),
                kind == GameKind.AMERICAN_ROULETTE ? config.americanRoulette() : config.europeanRoulette());
    }

    private boolean isRoulette() {
        return kind == GameKind.EUROPEAN_ROULETTE || kind == GameKind.AMERICAN_ROULETTE;
    }

    private void advance(Phase next, int ticks) {
        long currentTick = now();
        if (phase != next) {
            CobbleRoyale.LOGGER.debug("Casino table {} {}: {} -> {} (round {})",
                    level.dimension().location(), table.getBlockPos(), phase, next, roundId);
            phaseEnteredAt = currentTick;
        }
        phase = next;
        deadline = currentTick + ticks;
        changed();
    }

    private long now() {
        return level.getGameTime();
    }

    private void refreshPracticeMode() {
        if (isPractice() != publishedPractice) {
            changed();
        }
    }

    private void changed() {
        publishedPractice = isPractice();
        revision++;
        publish();
    }

    private void publish() {
        for (UUID id : viewers.keySet()) {
            ServerPlayer player = player(id);
            if (player != null) {
                sendSnapshot(player, false, false);
            }
        }
    }

    private void publishNotice(String key) {
        for (UUID id : viewers.keySet()) {
            ServerPlayer player = player(id);
            if (player != null) {
                fail(player, key);
            }
        }
    }

    private void sendSnapshot(ServerPlayer player, boolean open, boolean response) {
        Viewer viewer = viewers.get(player.getUUID());
        if (viewer == null) {
            return;
        }
        TableVisualSnapshot current = snapshot(player, open);
        TableVisualSnapshot previous = viewer.lastSnapshot;
        boolean unchanged = previous != null && current.table().revision() == previous.table().revision()
                && current.table().lines().equals(previous.table().lines())
                && current.table().controls().equals(previous.table().controls())
                && current.cards().equals(previous.cards())
                && current.roulette().equals(previous.roulette());
        if (open || response || !unchanged) {
            viewer.lastSnapshot = current;
            snapshotsSent++;
            CasinoNetworking.send(player, current);
        }
    }

    public TableVisualSnapshot snapshotFor(ServerPlayer player, boolean open) {
        return snapshot(player, open);
    }

    TableVisualSnapshot snapshot(ServerPlayer player, boolean open) {
        UUID id = player.getUUID();
        List<TableText> lines = new ArrayList<>();
        List<TableControl> controls = new ArrayList<>();
        boolean sitting = seated(player);
        lines.add(text("table.seats", Integer.toString(seats.size()), Integer.toString(capacity())));
        lines.add(text(sitting ? "table.seated" : "table.watching"));
        lines.add(text("phase." + phase.name().toLowerCase(Locale.ROOT)));
        if (pending || phase == Phase.FUNDING) {
            lines.add(text("wager.pending"));
        } else if (phase == Phase.BETTING || phase == Phase.PLAYING) {
            lines.add(text("round.seconds", Long.toString(Math.max(0, (deadline - now() + 19) / 20))));
        }
        boolean practice = isPractice();
        if (practice) {
            lines.add(text("practice.active"));
        }
        if (!runtime.config().isGameEnabled(kind)) {
            lines.add(text("game.disabled"));
        } else if (runtime.canWager()) {
            if (sitting || seats.isEmpty()) {
                String balance = runtime.economy().balance(player).toString();
                lines.add(text("balance", balance.length() > 30
                        ? balance.substring(0, 16) + "…" + balance.substring(balance.length() - 8) : balance));
            }
        } else if (!practice) {
            lines.add(text(runtime.unavailableReasonKey()));
        }
        if (stakes.containsKey(id)) {
            String key = switch (phase) {
                case BETTING, FUNDING -> "wager.proposed";
                case ANIMATING, SHOWING -> "wager.total";
                default -> "wager.reserved";
            };
            lines.add(text(key, stakes.get(id).toString()));
        }
        if (sitting) {
            control(controls, "leave", ControlInput.NONE);
        } else if (phase == Phase.LOBBY || phase == Phase.BETTING) {
            control(controls, "join", ControlInput.NONE);
        }

        CasinoConfig activeCfg = effectiveRules();
        if (kind == GameKind.POKER) {
            lines.add(text("poker.mode." + pokerMode.name().toLowerCase(Locale.ROOT)));
            lines.add(text("poker.ai_profile." + pokerAiProfile.id()));
            lines.add(text("poker.blinds", activeCfg.poker().smallBlind().toString(),
                    activeCfg.poker().bigBlind().toString()));
        } else if (kind == GameKind.SLOTS) {
            var slotRules = activeCfg.slots();
            for (SlotSymbol sym : SlotSymbol.values()) {
                int mult = slotRules.tripleMultipliers().getOrDefault(sym, 0);
                lines.add(text("slots.rule", sym.id(), Integer.toString(mult)));
            }
        }
        boolean rouletteBettingOpen = false;
        boolean audited = hasFundedHouseEdge(activeCfg);
        if (!practice && !audited) {
            lines.add(text("rules.practice_only"));
        }
        boolean canPlayHere = runtime.config().isGameEnabled(kind) && (practice || audited && runtime.canWager());
        if (!pending && sitting && (phase == Phase.LOBBY || phase == Phase.BETTING)) {
            if (phase == Phase.LOBBY && stakes.isEmpty() && !runtime.config().demoOnlyMode()
                    && (kind != GameKind.POKER || pokerMode != PokerMode.VS_AI)) {
                control(controls, "practice_toggle", ControlInput.NONE);
            }
            if (canPlayHere) {
                BigInteger minimum = kind == GameKind.POKER
                        ? activeCfg.poker().bigBlind().max(activeCfg.minimumWager()) : activeCfg.minimumWager();
                BigInteger displayMax = isRoulette()
                        ? activeCfg.maximumWager() : activeCfg.maximumWager().min(activeCfg.maximumRoundTotal());
                lines.add(text("wager.range", minimum.toString(), displayMax.toString()));
                if (isRoulette()) {
                    rouletteBettingOpen = true;
                    if (rouletteLedger.hasBets(id)) {
                        control(controls, "roulette_undo", ControlInput.NONE);
                        control(controls, "roulette_clear", ControlInput.NONE);
                        control(controls, "roulette_double", ControlInput.NONE);
                    }
                    if (rouletteLedger.hasLastBets(id)) {
                        control(controls, "roulette_repeat", ControlInput.NONE);
                    }
                } else {
                    if (kind == GameKind.POKER && phase == Phase.LOBBY && stakes.isEmpty()) {
                        control(controls, "poker_mode_ai", ControlInput.NONE);
                        control(controls, "poker_mode_1v1", ControlInput.NONE);
                        control(controls, "poker_mode_open", ControlInput.NONE);
                        if (pokerMode == PokerMode.VS_AI) {
                            control(controls, "poker_ai_cycle", ControlInput.NONE);
                        }
                    }
                    if (!stakes.containsKey(id)) {
                        control(controls, "bet", ControlInput.WAGER);
                    } else if (phase == Phase.BETTING
                            && (kind == GameKind.BLACKJACK || (kind == GameKind.POKER && stakes.size() >= 2))) {
                        control(controls, "deal_now", ControlInput.NONE);
                    }
                }
            }
        }

        Cards visibleCards = Cards.EMPTY;
        if (phase == Phase.PLAYING || phase == Phase.ANIMATING || phase == Phase.SHOWING) {
            boolean canAct = sitting && !pending && phase == Phase.PLAYING;
            if (blackjack != null) {
                visibleCards = TableSnapshotBuilder.projectBlackjack(blackjack, sitting ? id : null, this::name, lines, controls, canAct);
            } else if (holdem != null) {
                visibleCards = TableSnapshotBuilder.projectPoker(holdem, sitting ? id : null, this::name, pokerHistoryLog, lines, controls, canAct);
            }
        }
        if (phase == Phase.SHOWING && resultLine != null) {
            lines.add(resultLine);
            if (payouts.containsKey(id)) {
                lines.add(text("result.payout", payouts.get(id).toString()));
            }
        }

        RouletteState rouletteState = isRoulette()
                ? new RouletteState(rouletteBettingOpen, rouletteLedger.toVisualChips(id, this::seatColorIndex), rouletteLedger.history())
                : RouletteState.EMPTY;

        lines.addAll(ClassicRuleText.of(kind, activeCfg));
        TableSnapshot snapshot = new TableSnapshot(table.getBlockPos(), revision, kind.id(), open, lines, controls);
        return new TableVisualSnapshot(snapshot, visibleCards, rouletteState);
    }

    private String name(UUID id) {
        if (AI_PLAYER_ID.equals(id)) {
            return AI_DISPLAY_NAME;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
        return player == null ? id.toString().substring(0, 8) : player.getGameProfile().getName();
    }

    private void fail(ServerPlayer player, String key, String... args) {
        CasinoNetworking.notice(player, table.getBlockPos(), text(key, args));
    }
}
