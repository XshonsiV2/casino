package com.xshonsi.cobbleroyale.game.v3.omaha;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.Deck;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.poker.PokerRake;

import java.math.BigInteger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * Pure domain engine for Omaha · Imperial Table (2–6 seats, free non-transferable round tokens).
 * - Deals 4 private hole cards per seat and up to 5 community cards (PREFLOP -> FLOP -> TURN -> RIVER -> FINISHED).
 * - Pot-limit free-token betting (1000 starting round tokens per seat, blinds 10/20, reset each round).
 * - Exact 2+3 showdown evaluation via {@link OmahaHandEvaluator}, exact multi-tier side pots & split pots.
 * - Strict privacy via {@link #view(UUID)}: folded hands are NEVER revealed even at showdown.
 */
public final class OmahaRound {
    public static final int STARTING_ROUND_TOKENS = 1_000;
    public static final int SMALL_BLIND = 10;
    public static final int BIG_BLIND = 20;
    public static final int MAX_ROUND_POINTS = 200;

    public enum Street {
        PREFLOP("preflop"),
        FLOP("flop"),
        TURN("turn"),
        RIVER("river"),
        FINISHED("finished");

        private final String id;

        Street(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    public enum Action {
        FOLD("fold"),
        CHECK("check"),
        CALL("call"),
        RAISE("raise"),
        ALL_IN("all_in");

        private final String id;

        Action(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    public record SeatView(
            UUID player,
            int stack,
            int committed,
            boolean folded,
            boolean allIn,
            List<Card> visibleCards
    ) {}

    public record View(
            Street street,
            int dealerIndex,
            UUID currentPlayer,
            int pot,
            int amountToCall,
            int minRaiseTo,
            int maxRaiseTo,
            List<Card> board,
            List<SeatView> seats,
            Set<Action> legalActions
    ) {}

    private static final class SeatState {
        final UUID player;
        final List<Card> holeCards;
        int stack;
        int streetCommitted;
        int totalCommitted;
        boolean folded;
        boolean actedThisStreet;

        SeatState(UUID player, List<Card> holeCards, int stack) {
            this.player = player;
            this.holeCards = List.copyOf(holeCards);
            this.stack = stack;
        }

        boolean allIn() {
            return !folded && stack == 0;
        }

        boolean canAct() {
            return !folded && stack > 0;
        }
    }

    private final List<Card> remainingDeck = new ArrayList<>();
    private final List<Card> board = new ArrayList<>(5);
    private final List<SeatState> seats = new ArrayList<>();
    private final Map<UUID, Integer> finalStacks = new LinkedHashMap<>();
    private final Map<UUID, Integer> roundPoints = new LinkedHashMap<>();
    private final int dealerIndex;
    private final PokerRake rake;

    private Street street = Street.PREFLOP;
    private int currentBet;
    private int lastRaiseSize = BIG_BLIND;
    private int currentActorIndex = -1;
    private boolean finished;

    public OmahaRound(List<UUID> players, int dealerIndex, RngService rng) {
        this(players, dealerIndex, rng, false);
    }

    public OmahaRound(List<UUID> players, int dealerIndex, RngService rng, boolean funded) {
        this.rake = funded ? new PokerRake(BigInteger.valueOf(BIG_BLIND)) : null;
        Objects.requireNonNull(players, "players");
        Objects.requireNonNull(rng, "rng");
        if (players.size() < 2 || players.size() > 8) {
            throw new IllegalArgumentException("Omaha supports 2 to 8 seats, got " + players.size());
        }
        Deck deck = Deck.shuffled(1, rng);
        while (!deck.isEmpty()) {
            remainingDeck.add(deck.draw());
        }
        this.dealerIndex = Math.floorMod(dealerIndex, players.size());
        for (UUID pid : players) {
            List<Card> hole = new ArrayList<>(4);
            for (int i = 0; i < 4; i++) {
                hole.add(drawCard());
            }
            seats.add(new SeatState(pid, hole, STARTING_ROUND_TOKENS));
        }
        postBlindsAndStartPreflop();
    }

    /** Package-private deterministic constructor for unit tests. */
    OmahaRound(List<UUID> players, Map<UUID, List<Card>> holeMap, List<Card> boardCards, int dealerIndex) {
        this(players, holeMap, boardCards, dealerIndex, STARTING_ROUND_TOKENS);
    }

    OmahaRound(List<UUID> players, Map<UUID, List<Card>> holeMap, List<Card> boardCards,
               int dealerIndex, int startingStack) {
        this(players, holeMap, boardCards, dealerIndex, ignored -> startingStack);
    }

    OmahaRound(List<UUID> players, Map<UUID, List<Card>> holeMap, List<Card> boardCards,
               int dealerIndex, ToIntFunction<UUID> startingStacks) {
        rake = null;
        if (players.size() < 2 || players.size() > 8) {
            throw new IllegalArgumentException("Omaha supports 2 to 8 seats");
        }
        if (boardCards.size() < 5) {
            throw new IllegalArgumentException("Deterministic Omaha requires 5 board cards");
        }
        this.dealerIndex = Math.floorMod(dealerIndex, players.size());
        for (UUID pid : players) {
            List<Card> hole = Objects.requireNonNull(holeMap.get(pid), "Missing hole cards for " + pid);
            if (hole.size() != 4) {
                throw new IllegalArgumentException("Each Omaha seat requires 4 hole cards");
            }
            seats.add(new SeatState(pid, hole, startingStacks.applyAsInt(pid)));
        }
        // Store board cards in reverse order so drawCard() pops index 0..4 in order
        for (int i = 4; i >= 0; i--) {
            remainingDeck.add(boardCards.get(i));
        }
        postBlindsAndStartPreflop();
    }

    private Card drawCard() {
        return remainingDeck.remove(remainingDeck.size() - 1);
    }

    private void postBlindsAndStartPreflop() {
        int sbIdx = seats.size() == 2 ? dealerIndex : (dealerIndex + 1) % seats.size();
        int bbIdx = (sbIdx + 1) % seats.size();
        commit(seats.get(sbIdx), Math.min(SMALL_BLIND, seats.get(sbIdx).stack));
        commit(seats.get(bbIdx), Math.min(BIG_BLIND, seats.get(bbIdx).stack));
        currentBet = Math.max(seats.get(sbIdx).streetCommitted, seats.get(bbIdx).streetCommitted);
        lastRaiseSize = BIG_BLIND;
        currentActorIndex = findNextActor((bbIdx + 1) % seats.size());
        if (currentActorIndex < 0 || !hasMultipleUnfolded() || countCanAct() <= 1 && allMatched()) {
            advanceUntilFinishedOrActor();
        }
    }

    public UUID currentPlayer() {
        return finished || currentActorIndex < 0 ? null : seats.get(currentActorIndex).player;
    }

    public Street street() {
        return street;
    }

    public boolean finished() {
        return finished;
    }

    public int pot() {
        int total = 0;
        for (SeatState s : seats) {
            total += s.totalCommitted;
        }
        return total;
    }

    public int amountToCall(UUID playerId) {
        SeatState seat = seatOf(playerId);
        if (seat == null || seat.folded) {
            return 0;
        }
        return Math.min(seat.stack, Math.max(0, currentBet - seat.streetCommitted));
    }

    public int minRaiseTo(UUID playerId) {
        SeatState seat = seatOf(playerId);
        if (seat == null) {
            return BIG_BLIND;
        }
        int target = currentBet == 0 ? BIG_BLIND : currentBet + Math.max(BIG_BLIND, lastRaiseSize);
        return Math.min(seat.streetCommitted + seat.stack, target);
    }

    /** Pot-limit max raise-to = currentBet + (pot + toCall), capped by player's available stack. */
    public int maxRaiseTo(UUID playerId) {
        SeatState seat = seatOf(playerId);
        if (seat == null) {
            return BIG_BLIND;
        }
        int toCall = Math.max(0, currentBet - seat.streetCommitted);
        int potLimitTarget = currentBet + pot() + toCall;
        int maxPossible = seat.streetCommitted + seat.stack;
        return Math.min(maxPossible, potLimitTarget);
    }

    public Set<Action> legalActions(UUID playerId) {
        if (finished || !Objects.equals(playerId, currentPlayer())) {
            return Set.of();
        }
        SeatState seat = seats.get(currentActorIndex);
        EnumSet<Action> actions = EnumSet.of(Action.FOLD);
        int toCall = Math.max(0, currentBet - seat.streetCommitted);
        if (toCall == 0) {
            actions.add(Action.CHECK);
        } else if (seat.stack > toCall) {
            actions.add(Action.CALL);
        }
        int maxR = maxRaiseTo(playerId);
        if (seat.stack > toCall && maxR > currentBet && maxR >= minRaiseTo(playerId)) {
            actions.add(Action.RAISE);
        }
        if (seat.stack > 0 && seat.streetCommitted + seat.stack <= maxR) {
            actions.add(Action.ALL_IN);
        }
        return Collections.unmodifiableSet(actions);
    }

    public void act(UUID playerId, Action action, Integer raiseTo) {
        if (finished) {
            throw new IllegalStateException("Omaha round already finished");
        }
        Objects.requireNonNull(action, "action");
        if (!Objects.equals(playerId, currentPlayer())) {
            throw new IllegalArgumentException("Not player's turn");
        }
        if (!legalActions(playerId).contains(action)) {
            throw new IllegalArgumentException("Illegal Omaha action: " + action);
        }
        SeatState seat = seats.get(currentActorIndex);
        switch (action) {
            case FOLD -> {
                seat.folded = true;
                seat.actedThisStreet = true;
            }
            case CHECK -> seat.actedThisStreet = true;
            case CALL -> {
                int toCall = Math.min(seat.stack, Math.max(0, currentBet - seat.streetCommitted));
                commit(seat, toCall);
                seat.actedThisStreet = true;
            }
            case RAISE -> {
                if (raiseTo == null) {
                    throw new IllegalArgumentException("Raise requires target integer");
                }
                int minR = minRaiseTo(playerId);
                int maxR = maxRaiseTo(playerId);
                if (raiseTo < minR || raiseTo > maxR) {
                    throw new IllegalArgumentException("Raise target out of bounds [" + minR + ".." + maxR + "]: " + raiseTo);
                }
                int delta = raiseTo - seat.streetCommitted;
                int raiseIncrement = raiseTo - currentBet;
                commit(seat, delta);
                if (raiseIncrement >= lastRaiseSize) {
                    lastRaiseSize = raiseIncrement;
                }
                currentBet = seat.streetCommitted;
                resetActedExcept(currentActorIndex);
                seat.actedThisStreet = true;
            }
            case ALL_IN -> {
                int allInTotal = seat.streetCommitted + seat.stack;
                commit(seat, seat.stack);
                if (allInTotal > currentBet) {
                    int inc = allInTotal - currentBet;
                    if (inc >= lastRaiseSize) {
                        lastRaiseSize = inc;
                    }
                    currentBet = allInTotal;
                    resetActedExcept(currentActorIndex);
                }
                seat.actedThisStreet = true;
            }
        }
        advanceAfterAction();
    }

    public void timeout() {
        if (finished || currentActorIndex < 0) {
            return;
        }
        UUID actor = seats.get(currentActorIndex).player;
        Action fallback = legalActions(actor).contains(Action.CHECK) ? Action.CHECK : Action.FOLD;
        act(actor, fallback, null);
    }

    private void advanceAfterAction() {
        if (!hasMultipleUnfolded()) {
            settleSingleSurvivor();
            return;
        }
        int next = findNextActor((currentActorIndex + 1) % seats.size());
        if (next >= 0) {
            currentActorIndex = next;
            return;
        }
        advanceUntilFinishedOrActor();
    }

    private void advanceUntilFinishedOrActor() {
        while (!finished) {
            if (!hasMultipleUnfolded()) {
                settleSingleSurvivor();
                return;
            }
            if (street == Street.RIVER) {
                settleShowdown();
                return;
            }
            dealNextStreet();
            if (countCanAct() <= 1) {
                // Run out remaining board streets automatically when everyone else is all-in
                continue;
            }
            int firstPostflop = findNextActor((dealerIndex + 1) % seats.size());
            if (firstPostflop >= 0) {
                currentActorIndex = firstPostflop;
                return;
            }
        }
    }

    private void dealNextStreet() {
        switch (street) {
            case PREFLOP -> {
                board.add(drawCard());
                board.add(drawCard());
                board.add(drawCard());
                street = Street.FLOP;
            }
            case FLOP -> {
                board.add(drawCard());
                street = Street.TURN;
            }
            case TURN -> {
                board.add(drawCard());
                street = Street.RIVER;
            }
            default -> { }
        }
        currentBet = 0;
        lastRaiseSize = BIG_BLIND;
        for (SeatState s : seats) {
            s.streetCommitted = 0;
            s.actedThisStreet = false;
        }
    }

    private void settleSingleSurvivor() {
        SeatState winner = null;
        for (SeatState s : seats) {
            if (!s.folded) {
                winner = s;
                break;
            }
        }
        if (winner != null) {
            int opposing = 0;
            for (SeatState seat : seats) {
                if (seat != winner) {
                    opposing = Math.max(opposing, seat.totalCommitted);
                }
            }
            int unmatched = Math.max(0, winner.totalCommitted - opposing);
            winner.stack += pot() - collectRake(pot() - unmatched);
        }
        finalizeRound();
    }

    private void settleShowdown() {
        // Evaluate exact 2+3 Omaha hand score for every non-folded seat
        Map<SeatState, Integer> scores = new LinkedHashMap<>();
        for (SeatState s : seats) {
            if (!s.folded) {
                scores.put(s, OmahaHandEvaluator.bestScore(s.holeCards, board));
            }
        }

        // Exact side-pot slicing across distinct commitment levels
        List<Integer> levels = seats.stream()
                .map(s -> s.totalCommitted)
                .filter(c -> c > 0)
                .distinct()
                .sorted()
                .toList();

        int previousLevel = 0;
        for (int level : levels) {
            int slice = level - previousLevel;
            int potChunk = 0;
            List<SeatState> contributors = new ArrayList<>();
            List<SeatState> eligible = new ArrayList<>();
            for (SeatState s : seats) {
                if (s.totalCommitted >= level) {
                    potChunk += slice;
                    contributors.add(s);
                    if (!s.folded) {
                        eligible.add(s);
                    }
                } else if (s.totalCommitted > previousLevel) {
                    potChunk += (s.totalCommitted - previousLevel);
                    contributors.add(s);
                }
            }
            previousLevel = level;
            if (potChunk <= 0) {
                continue;
            }
            List<SeatState> winners;
            if (eligible.isEmpty()) {
                winners = contributors;
            } else {
                int bestScore = Integer.MIN_VALUE;
                for (SeatState s : eligible) {
                    bestScore = Math.max(bestScore, scores.get(s));
                }
                winners = new ArrayList<>();
                for (SeatState s : eligible) {
                    if (scores.get(s) == bestScore) {
                        winners.add(s);
                    }
                }
            }
            if (contributors.size() > 1 && !eligible.isEmpty()) {
                potChunk -= collectRake(potChunk);
            }
            int share = potChunk / winners.size();
            int remainder = potChunk % winners.size();
            for (SeatState w : winners) {
                w.stack += share;
            }
            // Deterministic odd-token distribution clockwise from left of dealer
            if (remainder > 0) {
                for (int offset = 1; offset <= seats.size() && remainder > 0; offset++) {
                    SeatState candidate = seats.get((dealerIndex + offset) % seats.size());
                    if (winners.contains(candidate)) {
                        candidate.stack += 1;
                        remainder--;
                    }
                }
            }
        }
        finalizeRound();
    }

    public int rakeCollected() {
        return rake == null ? 0 : rake.collected().intValueExact();
    }

    private int collectRake(int matchedPot) {
        return rake == null || board.isEmpty() ? 0 : rake.collect(BigInteger.valueOf(matchedPot)).intValueExact();
    }

    private void finalizeRound() {
        finished = true;
        street = Street.FINISHED;
        currentActorIndex = -1;
        for (SeatState s : seats) {
            finalStacks.put(s.player, s.stack);
            int netGain = s.stack - STARTING_ROUND_TOKENS;
            int pts = netGain > 0 ? Math.clamp(netGain / 10, 5, MAX_ROUND_POINTS) : 0;
            roundPoints.put(s.player, pts);
        }
    }

    private void commit(SeatState seat, int tokens) {
        int actual = Math.min(seat.stack, Math.max(0, tokens));
        seat.stack -= actual;
        seat.streetCommitted += actual;
        seat.totalCommitted += actual;
    }

    private void resetActedExcept(int actorIdx) {
        for (int i = 0; i < seats.size(); i++) {
            if (i != actorIdx && seats.get(i).canAct()) {
                seats.get(i).actedThisStreet = false;
            }
        }
    }

    private boolean hasMultipleUnfolded() {
        int count = 0;
        for (SeatState s : seats) {
            if (!s.folded) {
                count++;
            }
        }
        return count > 1;
    }

    private int countCanAct() {
        int count = 0;
        for (SeatState s : seats) {
            if (s.canAct()) {
                count++;
            }
        }
        return count;
    }

    private boolean allMatched() {
        for (SeatState s : seats) {
            if (s.canAct() && (!s.actedThisStreet || s.streetCommitted < currentBet)) {
                return false;
            }
        }
        return true;
    }

    private int findNextActor(int startIdx) {
        for (int i = 0; i < seats.size(); i++) {
            int idx = (startIdx + i) % seats.size();
            SeatState s = seats.get(idx);
            if (s.canAct() && (!s.actedThisStreet || s.streetCommitted < currentBet)) {
                return idx;
            }
        }
        return -1;
    }

    private SeatState seatOf(UUID playerId) {
        for (SeatState s : seats) {
            if (s.player.equals(playerId)) {
                return s;
            }
        }
        return null;
    }

    /**
     * Strictly privacy-filtered view for recipient {@code viewerId}:
     * - Active hand: ONLY viewerId's own 4 hole cards are visible.
     * - Finished showdown (2+ non-folded): non-folded seats reveal their 4 hole cards; folded seats stay hidden forever.
     */
    public View view(UUID viewerId) {
        boolean showdownReveal = finished && hasMultipleUnfolded();
        List<SeatView> seatViews = new ArrayList<>(seats.size());
        for (SeatState s : seats) {
            boolean showCards = s.player.equals(viewerId) || (showdownReveal && !s.folded);
            seatViews.add(new SeatView(
                    s.player,
                    s.stack,
                    s.totalCommitted,
                    s.folded,
                    s.allIn(),
                    showCards ? s.holeCards : List.of()
            ));
        }
        UUID turn = currentPlayer();
        int toCall = turn != null && turn.equals(viewerId) ? amountToCall(viewerId) : 0;
        int minR = turn != null && turn.equals(viewerId) ? minRaiseTo(viewerId) : 0;
        int maxR = turn != null && turn.equals(viewerId) ? maxRaiseTo(viewerId) : 0;
        return new View(
                street,
                dealerIndex,
                turn,
                pot(),
                toCall,
                minR,
                maxR,
                List.copyOf(board),
                List.copyOf(seatViews),
                legalActions(viewerId)
        );
    }

    public Map<UUID, Integer> finalStacks() {
        return Collections.unmodifiableMap(finalStacks);
    }

    public Map<UUID, Integer> roundPoints() {
        return Collections.unmodifiableMap(roundPoints);
    }
}
