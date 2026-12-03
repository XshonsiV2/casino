package com.xshonsi.cobbleroyale.service.table;

import com.google.gson.Gson;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.ai.AiProfile;
import com.xshonsi.cobbleroyale.ai.BlackjackTutor;
import com.xshonsi.cobbleroyale.ai.HandExplanation;
import com.xshonsi.cobbleroyale.ai.PokerAgent;
import com.xshonsi.cobbleroyale.ai.ProfilePokerAgent;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.poker.HoldemAi;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import com.xshonsi.cobbleroyale.mc.net.CasinoNetworking;
import com.xshonsi.cobbleroyale.mc.net.ControlInput;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableControl;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.Cards;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.RouletteChip;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.RouletteState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

public final class TableSession {
    private enum Phase { LOBBY, BETTING, FUNDING, PLAYING, SAVING, ANIMATING, SHOWING }
    private enum PokerMode { VS_AI, HEADS_UP_1V1, OPEN_TABLE }
    private record PlacedChip(Bet target, BigInteger amount) {}
    private record Occupant(int index, CasinoSeat mount) {}

    private static final UUID AI_PLAYER_ID = UUID.fromString("00000000-0000-4000-8000-00000000a101");
    private static final String AI_DISPLAY_NAME = "CobbleBot";
    private static final int AI_THINK_TICKS = 14;

    private static final class Viewer {
        private long lastAction = Long.MIN_VALUE;
        private TableVisualSnapshot lastSnapshot;
    }

    private static final String TEXT = "casino.cobbleroyale.";
    private static final Gson GSON = new Gson();

    private final CasinoBlockEntity table;
    private final ServerLevel level;
    private final CasinoServer runtime;
    private final GameKind kind;
    private final Map<UUID, Occupant> seats = new LinkedHashMap<>();
    private final Map<UUID, Viewer> viewers = new LinkedHashMap<>();
    private final Map<UUID, BigInteger> stakes = new LinkedHashMap<>();
    private final Map<UUID, Integer> stakedSeats = new LinkedHashMap<>();
    private final Map<UUID, Map<Bet, BigInteger>> rouletteZones = new LinkedHashMap<>();
    private final Map<UUID, List<PlacedChip>> rouletteUndoLog = new LinkedHashMap<>();
    private final Map<UUID, Map<Bet, BigInteger>> lastRouletteBets = new LinkedHashMap<>();
    private final ArrayDeque<Integer> rouletteHistory = new ArrayDeque<>(TableVisualSnapshot.MAX_ROULETTE_HISTORY);

    private final long initialRevision = ThreadLocalRandom.current().nextLong(1L << 58);
    private long revision = initialRevision;
    private long deadline;
    private int dealerIndex;
    private Phase phase = Phase.LOBBY;
    private boolean pending;
    private final Map<UUID, CompletableFuture<Boolean>> fundingRequests = new LinkedHashMap<>();
    private UUID fundingPlayer;
    private long fundingStarted;
    private boolean closed;
    private UUID roundId;
    private CasinoConfig rules;
    private BlackjackRound blackjack;
    private HoldemRound holdem;
    private PokerMode pokerMode = PokerMode.VS_AI;
    private AiProfile pokerAiProfile;
    private boolean practiceRequested;
    private boolean roundIsPractice;
    private long aiActAt;
    private TableText aiLastAction;
    private TableText postHandExplanation;
    private final ArrayDeque<TableText> pokerHistoryLog = new ArrayDeque<>(6);
    private TableText resultLine;
    private Map<UUID, BigInteger> payouts = Map.of();
    private int visualResult = -1;

    public TableSession(CasinoBlockEntity table, ServerLevel level, CasinoServer runtime) {
        this.table = table;
        this.level = level;
        this.runtime = runtime;
        kind = table.kind();
        pokerAiProfile = runtime.config().defaultPokerAiProfile();
    }

    private boolean isPractice() {
        return practiceRequested || runtime.config().demoOnlyMode();
    }

    public void interact(ServerPlayer player) {
        interact(player, -1);
    }

    public void interact(ServerPlayer player, int preferredSeat) {
        if (player.isSpectator() || closed) {
            return;
        }
        if (CasinoNetworking.isLegacyClient(player)) {
            CasinoNetworking.notifyIncompatible(player);
            return;
        }
        UUID id = player.getUUID();
        if (!viewers.containsKey(id) && viewers.size() >= runtime.config().spectatorLimit()) {
            fail(player, "table.full");
            return;
        }
        if (preferredSeat >= 0 && !seated(player) && (phase == Phase.LOBBY || phase == Phase.BETTING)) {
            join(player, preferredSeat, false);
        }
        runtime.watch(id, this);
        viewers.computeIfAbsent(id, ignored -> new Viewer());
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
        if (player.isSpectator() || (viewer.lastAction != Long.MIN_VALUE && now - viewer.lastAction < 2)) {
            return;
        }
        viewer.lastAction = now;
        if (revision != action.revision()) {
            sendSnapshot(player, false, true);
            return;
        }
        if (action.action().equals("leave")) {
            if (seated(player)) {
                unseat(id);
                changed();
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
        if (closed) {
            return;
        }
        long now = now();
        if (Math.floorMod(now + table.getBlockPos().asLong(), 20) == 0) {
            boolean changedSeats = pruneViewers();
            if (changedSeats) {
                revision++;
            }
            if (phase != Phase.LOBBY || changedSeats) {
                publish();
            }
        }
        boolean interruptedBatch = phase == Phase.FUNDING && (now >= deadline
                || fundingRequests.entrySet().stream().anyMatch(entry -> !entry.getValue().isDone()
                && level.getServer().getPlayerList().getPlayer(entry.getKey()) == null));
        if (interruptedBatch || pending && (player(fundingPlayer) == null
                || now - fundingStarted >= rules.reservationTicks())) {
            publishNotice("wager.cancelled");
            refund(roundId);
            reset();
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
                    PokerAgent agent = new ProfilePokerAgent(pokerAiProfile);
                    PokerAgent.PublicContext ctx = PokerAgent.PublicContext.fromView(holdem.view(AI_PLAYER_ID), AI_PLAYER_ID);
                    PokerAgent.Decision decision = agent.decide(ctx, runtime.rng());
                    holdem.act(AI_PLAYER_ID, decision.action(), decision.raiseTo());
                    aiLastAction = decision.action() == HoldemRound.Action.RAISE
                            ? text("poker.ai_raise", AI_DISPLAY_NAME, decision.raiseTo().toString())
                            : text("poker.ai_" + decision.action().name().toLowerCase(Locale.ROOT), AI_DISPLAY_NAME);
                    appendPokerLog(aiLastAction);
                    afterCardAction();
                }
                return;
            }
            ServerPlayer player = turn == null ? null : player(turn);
            absentTurn = player == null || !seated(player);
        }
        if (pending || now < deadline && !absentTurn) {
            return;
        }
        switch (phase) {
            case BETTING -> beginFunding();
            case PLAYING -> {
                if (blackjack != null) {
                    blackjack.timeout();
                } else {
                    holdem.timeout();
                }
                afterCardAction();
            }
            case ANIMATING -> {
                if (isRoulette() && visualResult >= 0 && visualResult <= Pocket.DOUBLE_ZERO.number()) {
                    recordRouletteHistory(visualResult);
                    syncRouletteVisual();
                }
                table.visual(2, visualResult);
                advance(Phase.SHOWING, rules.resultTicks());
            }
            case SHOWING -> reset();
            case LOBBY, FUNDING, SAVING -> { }
        }
    }

    public void close() {
        closed = true;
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

    void stopWatching(UUID player) {
        viewers.remove(player);
        runtime.removeWatch(player, this);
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
                changed();
                return;
            }
        }
        if (!silent) {
            fail(player, "table.no_chair");
        }
    }

    private int capacity() {
        CasinoConfig config = rules == null ? runtime.config() : rules;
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

    private boolean seated(ServerPlayer player) {
        Occupant occupant = seats.get(player.getUUID());
        return occupant != null && player.getVehicle() == occupant.mount();
    }

    private void unseat(UUID id) {
        Occupant occupant = seats.remove(id);
        if (occupant != null) {
            ServerPlayer player = player(id);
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
        for (UUID id : List.copyOf(viewers.keySet())) {
            if (player(id) == null) {
                stopWatching(id);
            }
        }
        boolean changed = false;
        for (UUID id : List.copyOf(seats.keySet())) {
            ServerPlayer player = player(id);
            if (player == null || !seated(player)) {
                unseat(id);
                changed = true;
            }
        }
        return changed;
    }

    private ServerPlayer player(UUID id) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
        return player != null && player.serverLevel() == level && CasinoBlockEntity.inRange(player, table.getBlockPos())
                ? player : null;
    }

    private void wager(ServerPlayer player, TableAction action) {
        UUID id = player.getUUID();
        if (action.action().equals("practice_toggle") && phase == Phase.LOBBY && stakes.isEmpty()) {
            if (!runtime.config().demoOnlyMode()) {
                practiceRequested = !practiceRequested;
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
        CasinoConfig current = rules == null ? runtime.config() : rules;
        if (!current.isGameEnabled(kind)) {
            fail(player, "game.disabled");
            return;
        }
        boolean practice = isPractice();
        BigInteger amount = action.amountValue();
        BigInteger minimum = kind == GameKind.POKER
                ? current.minimumWager().max(current.poker().bigBlind()) : current.minimumWager();
        if (amount.compareTo(minimum) < 0 || amount.compareTo(current.maximumWager()) > 0) {
            fail(player, "wager.limit", minimum.toString(), current.maximumWager().toString());
            return;
        }
        if (!practice) {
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
            roundId = UUID.randomUUID();
            rules = current;
        }
        stakedSeats.putIfAbsent(id, seatIndex);
        stakes.merge(id, amount, BigInteger::add);
        boolean startImmediately = switch (kind) {
            case SLOTS -> true;
            case BLACKJACK -> seats.size() <= 1 || stakes.size() >= seats.size();
            case POKER -> switch (pokerMode) {
                case VS_AI -> true;
                case HEADS_UP_1V1 -> stakes.size() >= 2;
                case OPEN_TABLE -> stakes.size() >= 2 && stakes.size() >= seats.size();
            };
            case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> false;
        };
        if (startImmediately) {
            beginFunding();
        } else if (phase == Phase.LOBBY) {
            advance(Phase.BETTING, rules.bettingTicks());
        } else {
            changed();
        }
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
        CasinoConfig current = rules == null ? runtime.config() : rules;
        Bet target = Bet.fromId(action.option());
        roulette(current).validate(target);

        BigInteger amount = action.amountValue();
        BigInteger minimum = current.minimumWager();
        if (amount.compareTo(minimum) < 0) {
            fail(player, "wager.limit", minimum.toString(), current.maximumWager().toString());
            return;
        }
        Map<Bet, BigInteger> playerZones = rouletteZones.getOrDefault(id, Map.of());
        if (!playerZones.containsKey(target) && playerZones.size() >= current.rouletteBetsPerPlayer()) {
            fail(player, "wager.too_many", Integer.toString(current.rouletteBetsPerPlayer()));
            return;
        }
        BigInteger newZoneTotal = playerZones.getOrDefault(target, BigInteger.ZERO).add(amount);
        if (newZoneTotal.compareTo(current.maximumWager()) > 0) {
            fail(player, "wager.limit", minimum.toString(), current.maximumWager().toString());
            return;
        }
        BigInteger newRoundTotal = stakes.getOrDefault(id, BigInteger.ZERO).add(amount);
        if (newRoundTotal.compareTo(current.maximumRoundTotal()) > 0) {
            fail(player, "wager.round_limit", current.maximumRoundTotal().toString());
            return;
        }
        if (!current.isGameEnabled(kind)) {
            fail(player, "game.disabled");
            return;
        }
        if (!isPractice()) {
            if (!runtime.canWager()) {
                fail(player, runtime.unavailableReasonKey());
                return;
            }
            if (runtime.isSessionLimitReached(id)) {
                fail(player, "session.limit_reached");
                return;
            }
            if (newRoundTotal.compareTo(runtime.economy().balance(player)) > 0) {
                fail(player, "wager.insufficient");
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
            roundId = UUID.randomUUID();
            rules = current;
        }
        stakedSeats.putIfAbsent(id, seatIndex);
        stakes.put(id, newRoundTotal);
        rouletteZones.computeIfAbsent(id, ignored -> new LinkedHashMap<>()).put(target, newZoneTotal);
        rouletteUndoLog.computeIfAbsent(id, ignored -> new ArrayList<>()).add(new PlacedChip(target, amount));
        syncRouletteVisual();
        if (phase == Phase.LOBBY) {
            advance(Phase.BETTING, rules.bettingTicks());
        } else {
            changed();
        }
    }

    private void undoRouletteBet(ServerPlayer player) {
        UUID id = player.getUUID();
        List<PlacedChip> log = rouletteUndoLog.get(id);
        if (log == null || log.isEmpty()) {
            sendSnapshot(player, false, true);
            return;
        }
        PlacedChip last = log.removeLast();
        if (log.isEmpty()) {
            rouletteUndoLog.remove(id);
        }
        Map<Bet, BigInteger> zones = rouletteZones.get(id);
        if (zones != null) {
            BigInteger remainingZone = zones.getOrDefault(last.target(), BigInteger.ZERO).subtract(last.amount());
            if (remainingZone.signum() <= 0) {
                zones.remove(last.target());
            } else {
                zones.put(last.target(), remainingZone);
            }
            if (zones.isEmpty()) {
                rouletteZones.remove(id);
            }
        }
        BigInteger remainingTotal = stakes.getOrDefault(id, BigInteger.ZERO).subtract(last.amount());
        if (remainingTotal.signum() <= 0) {
            stakes.remove(id);
            stakedSeats.remove(id);
        } else {
            stakes.put(id, remainingTotal);
        }
        afterRouletteBetRemoval();
    }

    private void clearRouletteBets(ServerPlayer player) {
        UUID id = player.getUUID();
        if (!stakes.containsKey(id)) {
            sendSnapshot(player, false, true);
            return;
        }
        rouletteZones.remove(id);
        rouletteUndoLog.remove(id);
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
        Map<Bet, BigInteger> previous = lastRouletteBets.get(id);
        if (previous == null || previous.isEmpty()) {
            fail(player, "roulette.no_previous");
            return;
        }
        CasinoConfig current = rules == null ? runtime.config() : rules;
        if (!current.isGameEnabled(kind)) {
            fail(player, "game.disabled");
            return;
        }
        if (!isPractice()) {
            if (!runtime.canWager()) {
                fail(player, runtime.unavailableReasonKey());
                return;
            }
            if (runtime.isSessionLimitReached(id)) {
                fail(player, "session.limit_reached");
                return;
            }
        }
        RouletteGame game = roulette(current);
        Map<Bet, BigInteger> merged = new LinkedHashMap<>(rouletteZones.getOrDefault(id, Map.of()));
        BigInteger added = BigInteger.ZERO;
        BigInteger minimum = current.minimumWager();
        for (Map.Entry<Bet, BigInteger> entry : previous.entrySet()) {
            game.validate(entry.getKey());
            BigInteger addAmt = entry.getValue();
            if (addAmt.compareTo(minimum) < 0) {
                fail(player, "wager.limit", minimum.toString(), current.maximumWager().toString());
                return;
            }
            BigInteger zoneTotal = merged.getOrDefault(entry.getKey(), BigInteger.ZERO).add(addAmt);
            if (zoneTotal.compareTo(current.maximumWager()) > 0) {
                fail(player, "wager.limit", minimum.toString(), current.maximumWager().toString());
                return;
            }
            merged.put(entry.getKey(), zoneTotal);
            added = added.add(addAmt);
        }
        if (merged.size() > current.rouletteBetsPerPlayer()) {
            fail(player, "wager.too_many", Integer.toString(current.rouletteBetsPerPlayer()));
            return;
        }
        BigInteger newRoundTotal = stakes.getOrDefault(id, BigInteger.ZERO).add(added);
        if (newRoundTotal.compareTo(current.maximumRoundTotal()) > 0) {
            fail(player, "wager.round_limit", current.maximumRoundTotal().toString());
            return;
        }
        if (!isPractice() && newRoundTotal.compareTo(runtime.economy().balance(player)) > 0) {
            fail(player, "wager.insufficient");
            return;
        }
        int seatIndex = seats.get(id).index();
        if (seatIndex >= capacity()) {
            unseat(id);
            fail(player, "table.no_chair");
            changed();
            return;
        }
        if (roundId == null) {
            roundId = UUID.randomUUID();
            rules = current;
        }
        stakedSeats.putIfAbsent(id, seatIndex);
        stakes.put(id, newRoundTotal);
        rouletteZones.put(id, merged);
        List<PlacedChip> log = rouletteUndoLog.computeIfAbsent(id, ignored -> new ArrayList<>());
        previous.forEach((bet, amt) -> log.add(new PlacedChip(bet, amt)));
        syncRouletteVisual();
        if (phase == Phase.LOBBY) {
            advance(Phase.BETTING, rules.bettingTicks());
        } else {
            changed();
        }
    }

    private void doubleRouletteBets(ServerPlayer player) {
        UUID id = player.getUUID();
        Map<Bet, BigInteger> currentZones = rouletteZones.get(id);
        if (currentZones == null || currentZones.isEmpty()) {
            fail(player, "roulette.no_bets");
            return;
        }
        CasinoConfig current = rules == null ? runtime.config() : rules;
        if (!current.isGameEnabled(kind)) {
            fail(player, "game.disabled");
            return;
        }
        if (!isPractice()) {
            if (!runtime.canWager()) {
                fail(player, runtime.unavailableReasonKey());
                return;
            }
            if (runtime.isSessionLimitReached(id)) {
                fail(player, "session.limit_reached");
                return;
            }
        }
        BigInteger minimum = current.minimumWager();
        Map<Bet, BigInteger> doubled = new LinkedHashMap<>(currentZones.size());
        BigInteger newRoundTotal = BigInteger.ZERO;
        for (Map.Entry<Bet, BigInteger> entry : currentZones.entrySet()) {
            BigInteger zoneTotal = entry.getValue().multiply(BigInteger.TWO);
            if (zoneTotal.compareTo(current.maximumWager()) > 0) {
                fail(player, "wager.limit", minimum.toString(), current.maximumWager().toString());
                return;
            }
            doubled.put(entry.getKey(), zoneTotal);
            newRoundTotal = newRoundTotal.add(zoneTotal);
        }
        if (newRoundTotal.compareTo(current.maximumRoundTotal()) > 0) {
            fail(player, "wager.round_limit", current.maximumRoundTotal().toString());
            return;
        }
        if (!isPractice() && newRoundTotal.compareTo(runtime.economy().balance(player)) > 0) {
            fail(player, "wager.insufficient");
            return;
        }
        List<PlacedChip> log = rouletteUndoLog.computeIfAbsent(id, ignored -> new ArrayList<>());
        currentZones.forEach((bet, amt) -> log.add(new PlacedChip(bet, amt)));
        rouletteZones.put(id, doubled);
        stakes.put(id, newRoundTotal);
        syncRouletteVisual();
        changed();
    }

    private void beginFunding() {
        stakes.keySet().removeIf(id -> {
            ServerPlayer player = player(id);
            return player == null || !seated(player);
        });
        rouletteZones.keySet().retainAll(stakes.keySet());
        rouletteUndoLog.keySet().retainAll(stakes.keySet());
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
        roundIsPractice = practice;
        if (practice) {
            startRound();
            return;
        }
        UUID expected = roundId;
        advance(Phase.FUNDING, rules.reservationTicks());
        for (var stake : orderedStakes()) {
            UUID id = stake.getKey();
            runtime.recordRealRound(id);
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
                            ServerPlayer player = player(id);
                            if (player != null) {
                                fail(player, "wager.insufficient");
                            }
                        }
                    }
                    fundingRequests.clear();
                    rouletteZones.keySet().retainAll(stakes.keySet());
                    rouletteUndoLog.keySet().retainAll(stakes.keySet());
                    if (isRoulette()) {
                        syncRouletteVisual();
                    }
                    if (stakes.isEmpty()) {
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
        pending = true;
        fundingPlayer = player.getUUID();
        fundingStarted = now();
        changed();
        runtime.economy().reserve(expected, UUID.randomUUID(), player, amount).whenComplete((funded, failure) ->
                level.getServer().execute(() -> {
                    if (closed || !expected.equals(roundId)) {
                        return;
                    }
                    pending = false;
                    fundingPlayer = null;
                    deadline += now() - fundingStarted;
                    if (failure != null) {
                        CobbleRoyale.LOGGER.error("Wager reservation failed for round {}", expected, failure);
                        fail(player, "economy.failed");
                        refund(expected);
                        reset();
                    } else if (Boolean.TRUE.equals(funded)) {
                        onFunded.run();
                    } else {
                        fail(player, "wager.insufficient");
                        changed();
                    }
                }));
    }

    private void startRound() {
        switch (kind) {
            case SLOTS -> {
                var stake = stakes.entrySet().iterator().next();
                var result = new SlotGame(runtime.rng(), rules.slots()).spin(stake.getValue());
                List<SlotSymbol> reels = result.reels();
                int packed = result.packGrid();
                TableText summary = !result.winningLines().isEmpty()
                        ? text("result.slots_win", Integer.toString(result.winningLines().size()),
                                Integer.toString(result.multiplier()))
                        : TableText.withTranslatedArgs(TEXT + "result.slots",
                                TEXT + "symbol." + reels.get(0).id(),
                                TEXT + "symbol." + reels.get(1).id(),
                                TEXT + "symbol." + reels.get(2).id());
                finish(result, Map.of(stake.getKey(), result.payout()), packed, summary);
            }
            case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> {
                RouletteGame roulette = roulette(rules);
                Pocket pocket = roulette.spin();
                Map<UUID, BigInteger> gross = new LinkedHashMap<>();
                for (Map.Entry<UUID, Map<Bet, BigInteger>> playerEntry : rouletteZones.entrySet()) {
                    UUID playerId = playerEntry.getKey();
                    Map<Bet, BigInteger> zones = playerEntry.getValue();
                    if (!zones.isEmpty()) {
                        lastRouletteBets.put(playerId, Map.copyOf(zones));
                    }
                    for (Map.Entry<Bet, BigInteger> zone : zones.entrySet()) {
                        gross.merge(playerId, roulette.payout(zone.getKey(), zone.getValue(), pocket), BigInteger::add);
                    }
                }
                finish(pocket, gross, pocket.number(), text("result.roulette", pocket.uiLabel()));
            }
            case BLACKJACK -> {
                LinkedHashMap<UUID, BigInteger> ordered = new LinkedHashMap<>();
                orderedStakes().forEach(stake -> ordered.put(stake.getKey(), stake.getValue()));
                blackjack = new BlackjackRound(rules.blackjack(), ordered, runtime.rng());
                startCards();
            }
            case POKER -> {
                if (pokerMode != PokerMode.VS_AI && stakes.size() < 2) {
                    publishNotice(pokerMode == PokerMode.HEADS_UP_1V1 ? "poker.waiting_1v1" : "poker.more_players");
                    refund(roundId);
                    reset();
                    return;
                }
                List<HoldemRound.Seat> players = new ArrayList<>(orderedStakes().stream()
                        .map(stake -> new HoldemRound.Seat(stake.getKey(), stake.getValue())).toList());
                if (pokerMode == PokerMode.VS_AI && players.size() == 1) {
                    players.add(new HoldemRound.Seat(AI_PLAYER_ID, players.getFirst().buyIn()));
                }
                aiActAt = 0L;
                aiLastAction = null;
                postHandExplanation = null;
                pokerHistoryLog.clear();
                holdem = new HoldemRound(rules.poker(), players, Math.floorMod(dealerIndex++, players.size()), runtime.rng());
                startCards();
            }
        }
    }

    private List<Map.Entry<UUID, BigInteger>> orderedStakes() {
        return stakes.entrySet().stream()
                .sorted(Comparator.comparingInt(stake -> stakedSeats.get(stake.getKey()))).toList();
    }

    private void startCards() {
        if (blackjack != null ? !blackjack.finished() : !holdem.finished()) {
            table.visual(1, -1);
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
                if (handWager.compareTo(rules.maximumWager()) > 0 || (!roundIsPractice && !runtime.canWager())) {
                    fail(player, "wager.limit", rules.minimumWager().toString(), rules.maximumWager().toString());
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
        } else {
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
            HoldemRound.View finalView = holdem.view(null);
            UUID winnerId = finalView.payouts().entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse(AI_PLAYER_ID);
            HandExplanation.Summary expl = HandExplanation.explain(finalView, null, name(winnerId));
            postHandExplanation = new TableText(expl.key(), expl.args().toArray(String[]::new));
            finish(finalView, holdem.payouts(), -1, text("result.cards"));
        } else {
            advance(Phase.PLAYING, rules.actionTicks());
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
        String outcome = GSON.toJson(new RecordedOutcome(kind.id(), projection));
        advance(Phase.SAVING, 0);
        runtime.economy().commitResult(expected, outcome, Map.copyOf(humanPayouts)).whenComplete((ignored, failure) ->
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
        resultLine = summary;
        payouts = Map.copyOf(humanPayouts);
        visualResult = result;
        if (kind == GameKind.BLACKJACK || kind == GameKind.POKER) {
            table.visual(2, result);
            advance(Phase.SHOWING, Math.min(rules.resultTicks(), 100));
        } else {
            table.visual(1, result, rules.animationTicks());
            advance(Phase.ANIMATING, rules.animationTicks());
        }
    }

    private record RecordedOutcome(String game, Object result) {}

    private void refund(UUID round) {
        if (roundIsPractice || round == null) {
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
        aiLastAction = null;
        postHandExplanation = null;
        pokerHistoryLog.clear();
        resultLine = null;
        stakes.clear();
        stakedSeats.clear();
        fundingPlayer = null;
        fundingRequests.clear();
        rouletteZones.clear();
        rouletteUndoLog.clear();
        payouts = Map.of();
        visualResult = -1;
        if (isRoulette()) {
            syncRouletteVisual();
        }
        table.visual(0, -1);
        advance(Phase.LOBBY, 0);
    }

    private void recordRouletteHistory(int pocketNumber) {
        while (rouletteHistory.size() >= TableVisualSnapshot.MAX_ROULETTE_HISTORY) {
            rouletteHistory.removeLast();
        }
        rouletteHistory.addFirst(pocketNumber);
    }

    private void syncRouletteVisual() {
        List<CasinoBlockEntity.WorldChip> worldChips = new ArrayList<>();
        for (Map.Entry<UUID, Map<Bet, BigInteger>> playerEntry : rouletteZones.entrySet()) {
            int color = seatColorIndex(playerEntry.getKey());
            for (Map.Entry<Bet, BigInteger> zone : playerEntry.getValue().entrySet()) {
                worldChips.add(new CasinoBlockEntity.WorldChip(zone.getKey().id(), color, zone.getValue()));
            }
        }
        table.updateRouletteVisual(worldChips, List.copyOf(rouletteHistory));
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
        if (phase != next) {
            CobbleRoyale.LOGGER.debug("Casino table {} {}: {} -> {} (round {})",
                    level.dimension().location(), table.getBlockPos(), phase, next, roundId);
        }
        phase = next;
        deadline = now() + ticks;
        changed();
    }

    private long now() {
        return level.getGameTime();
    }

    private void changed() {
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
            CasinoNetworking.send(player, current);
        }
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
            String balance = runtime.economy().balance(player).toString();
            lines.add(text("balance", balance.length() > 30
                    ? balance.substring(0, 16) + "…" + balance.substring(balance.length() - 8) : balance));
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

        if (kind == GameKind.POKER) {
            lines.add(text("poker.mode." + pokerMode.name().toLowerCase(Locale.ROOT)));
            lines.add(text("poker.ai_profile." + pokerAiProfile.id()));
            CasinoConfig activeCfg = rules == null ? runtime.config() : rules;
            lines.add(text("poker.blinds", activeCfg.poker().smallBlind().toString(),
                    activeCfg.poker().bigBlind().toString()));
        } else if (kind == GameKind.SLOTS) {
            CasinoConfig activeCfg = rules == null ? runtime.config() : rules;
            var slotRules = activeCfg.slots();
            for (SlotSymbol sym : SlotSymbol.values()) {
                int mult = slotRules.tripleMultipliers().getOrDefault(sym, 0);
                lines.add(text("slots.rule", sym.id(), Integer.toString(mult)));
            }
        }
        boolean rouletteBettingOpen = false;
        boolean canPlayHere = runtime.config().isGameEnabled(kind) && (practice || runtime.canWager());
        if (!pending && sitting && (phase == Phase.LOBBY || phase == Phase.BETTING)) {
            if (phase == Phase.LOBBY && stakes.isEmpty() && !runtime.config().demoOnlyMode()) {
                control(controls, "practice_toggle", ControlInput.NONE);
            }
            if (canPlayHere) {
                CasinoConfig limits = rules == null ? runtime.config() : rules;
                BigInteger minimum = kind == GameKind.POKER
                        ? limits.poker().bigBlind().max(limits.minimumWager()) : limits.minimumWager();
                lines.add(text("wager.range", minimum.toString(), limits.maximumWager().toString()));
                if (isRoulette()) {
                    rouletteBettingOpen = true;
                    boolean hasBets = !rouletteZones.getOrDefault(id, Map.of()).isEmpty();
                    if (hasBets) {
                        control(controls, "roulette_undo", ControlInput.NONE);
                        control(controls, "roulette_clear", ControlInput.NONE);
                        control(controls, "roulette_double", ControlInput.NONE);
                    }
                    if (lastRouletteBets.containsKey(id) && !lastRouletteBets.get(id).isEmpty()) {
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
            if (blackjack != null) {
                visibleCards = blackjackSnapshot(id, lines, controls, sitting && !pending && phase == Phase.PLAYING);
            } else if (holdem != null) {
                visibleCards = pokerSnapshot(id, lines, controls, sitting && !pending && phase == Phase.PLAYING);
            }
        }
        if (phase == Phase.SHOWING && resultLine != null) {
            lines.add(resultLine);
            if (payouts.containsKey(id)) {
                lines.add(text("result.payout", payouts.get(id).toString()));
            }
        }

        RouletteState rouletteState = RouletteState.EMPTY;
        if (isRoulette()) {
            List<RouletteChip> chips = new ArrayList<>();
            for (Map.Entry<UUID, Map<Bet, BigInteger>> playerEntry : rouletteZones.entrySet()) {
                UUID owner = playerEntry.getKey();
                int color = seatColorIndex(owner);
                boolean mine = owner.equals(id);
                for (Map.Entry<Bet, BigInteger> zone : playerEntry.getValue().entrySet()) {
                    chips.add(new RouletteChip(zone.getKey().id(), color, zone.getValue(), mine));
                }
            }
            rouletteState = new RouletteState(rouletteBettingOpen, chips, List.copyOf(rouletteHistory));
        }

        TableSnapshot snapshot = new TableSnapshot(table.getBlockPos(), revision, kind.id(), open, lines, controls);
        return new TableVisualSnapshot(snapshot, visibleCards, rouletteState);
    }

    private Cards blackjackSnapshot(UUID id, List<TableText> lines, List<TableControl> controls, boolean canAct) {
        BlackjackRound.View view = blackjack.view(id);
        boolean hiddenHole = view.dealerCards().size() == 1;
        lines.add(text("blackjack.dealer", cards(view.dealerCards())));
        lines.add(text("blackjack.dealer_score", dealerScoreLabel(view.dealerCards(), hiddenHole)));
        if (view.currentPlayer() != null) {
            lines.add(text("round.turn", name(view.currentPlayer())));
        }
        List<Card> own = List.of();
        for (BlackjackRound.PlayerView participant : view.players()) {
            if (participant.player().equals(id) && !participant.hands().isEmpty()) {
                int idx = Math.max(0, participant.activeHand());
                BlackjackRound.HandView active = participant.hands().get(idx);
                own = active.cards();
                String scoreLabel = active.soft() && active.total() <= 21
                        ? (active.total() - 10) + "/" + active.total()
                        : Integer.toString(active.total());
                lines.add(text("blackjack.own_score", scoreLabel));
                if (participant.hands().size() > 1) {
                    lines.add(text("blackjack.active_hand", Integer.toString(idx),
                            Integer.toString(participant.hands().size())));
                }
                Card dealerUp = view.dealerCards().isEmpty() ? null : view.dealerCards().getFirst();
                BlackjackTutor.Tip tip = BlackjackTutor.evaluate(active, dealerUp, view.actions());
                lines.add(new TableText(tip.handTypeKey()));
                if (roundIsPractice) {
                    lines.add(new TableText(tip.adviceKey(), tip.args().toArray(String[]::new)));
                }
            }
            for (BlackjackRound.HandView hand : participant.hands()) {
                lines.add(text("blackjack.hand", name(participant.player()), cards(hand.cards()),
                        Integer.toString(hand.total()), hand.wager().toString()));
            }
        }
        if (canAct) {
            for (BlackjackRound.Action action : view.actions().stream().sorted().toList()) {
                control(controls, action.name().toLowerCase(Locale.ROOT), ControlInput.NONE);
            }
        }
        return new Cards(view.dealerCards(), own, hiddenHole);
    }

    private static String dealerScoreLabel(List<Card> dealerCards, boolean hiddenHole) {
        if (dealerCards.isEmpty()) {
            return "?";
        }
        if (hiddenHole) {
            Card up = dealerCards.getFirst();
            int val = up.rank() == Card.Rank.ACE ? 11 : up.rank().blackjackValue();
            return val + " + ?";
        }
        int total = 0;
        boolean hasAce = false;
        for (Card c : dealerCards) {
            total += c.rank().blackjackValue();
            hasAce |= c.rank() == Card.Rank.ACE;
        }
        if (hasAce && total + 10 <= 21) {
            total += 10;
        }
        return Integer.toString(total);
    }

    private Cards pokerSnapshot(UUID id, List<TableText> lines, List<TableControl> controls, boolean canAct) {
        HoldemRound.View view = holdem.view(id);
        lines.add(text("poker.street." + view.street().name().toLowerCase(Locale.ROOT)));
        lines.add(text("poker.board", cards(view.board())));
        if (view.dealerIndex() >= 0 && view.dealerIndex() < view.seats().size()) {
            lines.add(text("poker.dealer", name(view.seats().get(view.dealerIndex()).player())));
        }
        if (aiLastAction != null) {
            lines.add(aiLastAction);
        }
        for (TableText logEntry : pokerHistoryLog) {
            lines.add(logEntry);
        }
        if (postHandExplanation != null && phase == Phase.SHOWING) {
            lines.add(postHandExplanation);
        }
        if (view.currentPlayer() != null) {
            lines.add(text("round.turn", name(view.currentPlayer())));
        }
        List<Card> own = List.of();
        for (HoldemRound.SeatView seat : view.seats()) {
            if (seat.player().equals(id)) {
                own = seat.cards();
            }
            String status = seat.folded() ? "folded" : seat.allIn() ? "all_in" : "active";
            lines.add(text("poker.seat." + status, name(seat.player()), seat.stack().toString(),
                    seat.committed().toString()));
            if (!seat.cards().isEmpty()) {
                lines.add(text("poker.cards", name(seat.player()), cards(seat.cards())));
            }
        }
        if (canAct && !view.actions().isEmpty()) {
            lines.add(text("poker.call", view.amountToCall().toString(), view.minimumRaiseTo().toString()));
            for (HoldemRound.Action action : view.actions().stream().sorted().toList()) {
                control(controls, action.name().toLowerCase(Locale.ROOT),
                        action == HoldemRound.Action.RAISE ? ControlInput.WAGER : ControlInput.NONE);
            }
        }
        return new Cards(view.board(), own, false);
    }

    private String name(UUID id) {
        if (AI_PLAYER_ID.equals(id)) {
            return AI_DISPLAY_NAME;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
        return player == null ? id.toString().substring(0, 8) : player.getGameProfile().getName();
    }

    private static String cards(List<Card> cards) {
        return cards.stream().map(card -> {
            String rank = switch (card.rank()) {
                case ACE -> "A";
                case KING -> "K";
                case QUEEN -> "Q";
                case JACK -> "J";
                default -> Integer.toString(card.rank().highValue());
            };
            String suit = switch (card.suit()) {
                case CLUBS -> "♣";
                case DIAMONDS -> "♦";
                case HEARTS -> "♥";
                case SPADES -> "♠";
            };
            return rank + suit;
        }).collect(Collectors.joining("  "));
    }

    private static TableText text(String key, String... args) {
        return new TableText(TEXT + key, args);
    }

    private static void control(List<TableControl> controls, String id, ControlInput input) {
        controls.add(new TableControl(id, text("action." + id), input));
    }

    private void fail(ServerPlayer player, String key, String... args) {
        CasinoNetworking.notice(player, table.getBlockPos(), text(key, args));
    }
}
