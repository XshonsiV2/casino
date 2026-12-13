package com.xshonsi.cobbleroyale.game.poker;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.Deck;
import com.xshonsi.cobbleroyale.game.common.RngService;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** A no-limit Texas Hold'em hand over initially escrowed buy-ins. */
public final class HoldemRound {
    public enum Action { FOLD, CHECK, CALL, RAISE, ALL_IN }
    public enum Street { PREFLOP, FLOP, TURN, RIVER, FINISHED }

    public record Rules(BigInteger smallBlind, BigInteger bigBlind, int maxSeats) {
        public Rules {
            if (smallBlind == null || bigBlind == null || smallBlind.signum() <= 0
                || bigBlind.compareTo(smallBlind) <= 0) {
                throw new IllegalArgumentException("Poker blinds must be positive and ordered");
            }
            if (maxSeats < 2 || maxSeats > 10) {
                throw new IllegalArgumentException("Poker supports between 2 and 10 seats");
            }
        }

        public static Rules defaults() {
            return new Rules(BigInteger.valueOf(5), BigInteger.TEN, 9);
        }
    }

    public record Seat(UUID player, BigInteger buyIn) {
        public Seat {
            Objects.requireNonNull(player, "player");
            if (buyIn == null || buyIn.signum() <= 0) {
                throw new IllegalArgumentException("Poker buy-in must be positive");
            }
        }
    }

    public record SeatView(
        UUID player, BigInteger stack, BigInteger committed, BigInteger streetCommitted,
        boolean folded, boolean allIn, List<Card> cards
    ) {
        public SeatView {
            cards = List.copyOf(cards);
        }
    }

    public record View(
        Street street, List<Card> board, List<SeatView> seats, int dealerIndex,
        UUID currentPlayer, Set<Action> actions, BigInteger currentBet,
        BigInteger minimumRaiseTo, BigInteger amountToCall, Map<UUID, BigInteger> payouts
    ) {
        public View {
            board = List.copyOf(board);
            seats = List.copyOf(seats);
            actions = Set.copyOf(actions);
            payouts = Map.copyOf(payouts);
        }
    }

    public record Pot(BigInteger amount, Map<UUID, BigInteger> awards) {
        public Pot {
            awards = Map.copyOf(awards);
        }
    }

    private final Rules rules;
    private final PokerRake rake;
    private final List<SeatState> seats = new ArrayList<>();
    private final List<Card> board = new ArrayList<>(5);
    private final List<Pot> pots = new ArrayList<>();
    private final int dealerIndex;
    private final Deck deck;
    private Street street = Street.PREFLOP;
    private BigInteger currentBet;
    private BigInteger lastFullRaise;
    private int turnIndex = -1;
    private boolean showdown;
    private Map<UUID, BigInteger> payouts = Map.of();

    public HoldemRound(Rules rules, List<Seat> initialSeats, int dealerIndex, RngService rng) {
        this(rules, initialSeats, dealerIndex, rng, false);
    }

    public HoldemRound(Rules rules, List<Seat> initialSeats, int dealerIndex, RngService rng, boolean funded) {
        this.rules = Objects.requireNonNull(rules, "rules");
        rake = funded ? new PokerRake(rules.bigBlind()) : null;
        Objects.requireNonNull(initialSeats, "seats");
        if (initialSeats.size() < 2 || initialSeats.size() > rules.maxSeats()
            || dealerIndex < 0 || dealerIndex >= initialSeats.size()) {
            throw new IllegalArgumentException("Invalid poker table or dealer position");
        }
        Set<UUID> players = new HashSet<>();
        for (Seat seat : initialSeats) {
            if (!players.add(seat.player())) {
                throw new IllegalArgumentException("Duplicate poker player");
            }
            seats.add(new SeatState(seat));
        }
        this.dealerIndex = dealerIndex;
        deck = Deck.shuffled(1, rng);
        for (int deal = 0; deal < 2; deal++) {
            for (int offset = 1; offset <= seats.size(); offset++) {
                seats.get(indexAfter(dealerIndex, offset)).cards.add(deck.draw());
            }
        }

        int smallBlindIndex = seats.size() == 2 ? dealerIndex : indexAfter(dealerIndex, 1);
        int bigBlindIndex = indexAfter(smallBlindIndex, 1);
        postBlind(seats.get(smallBlindIndex), rules.smallBlind());
        postBlind(seats.get(bigBlindIndex), rules.bigBlind());
        currentBet = rules.bigBlind();
        lastFullRaise = rules.bigBlind();
        advance(bigBlindIndex);
    }

    public boolean finished() {
        return street == Street.FINISHED;
    }

    public UUID currentPlayer() {
        return turnIndex < 0 ? null : seats.get(turnIndex).player;
    }

    public Set<Action> actions(UUID player) {
        if (turnIndex < 0 || !currentPlayer().equals(player)) {
            return Set.of();
        }
        SeatState seat = seats.get(turnIndex);
        BigInteger owed = amountOwed(seat);
        EnumSet<Action> result = EnumSet.of(Action.FOLD, owed.signum() == 0 ? Action.CHECK : Action.CALL);
        BigInteger maximum = seat.streetCommitted.add(seat.stack);
        boolean canIncrease = mayIncreaseBet(seat);
        if (canIncrease && maximum.compareTo(minimumRaiseTo()) >= 0) {
            result.add(Action.RAISE);
        }
        if (canIncrease || seat.stack.compareTo(owed) <= 0) {
            result.add(Action.ALL_IN);
        }
        return Set.copyOf(result);
    }

    /** Raise targets are the total commitment on the current street. */
    public void act(UUID player, Action action, BigInteger raiseTo) {
        if (action == null || !actions(player).contains(action)) {
            throw new IllegalArgumentException("Poker action is unavailable");
        }
        SeatState seat = seats.get(turnIndex);
        switch (action) {
            case FOLD -> seat.folded = true;
            case CHECK -> { }
            case CALL -> contribute(seat, amountOwed(seat).min(seat.stack));
            case RAISE -> {
                BigInteger max = seat.streetCommitted.add(seat.stack);
                if (raiseTo == null || raiseTo.compareTo(minimumRaiseTo()) < 0 || raiseTo.compareTo(max) > 0) {
                    throw new IllegalArgumentException("Poker raise target is outside the legal range");
                }
                increaseBet(seat, raiseTo);
            }
            case ALL_IN -> {
                BigInteger target = seat.streetCommitted.add(seat.stack);
                if (mayIncreaseBet(seat)) {
                    increaseBet(seat, target);
                } else {
                    contribute(seat, seat.stack);
                }
            }
        }
        seat.actedAt = currentBet;
        advance(turnIndex);
    }

    public void timeout() {
        if (turnIndex >= 0) {
            UUID player = currentPlayer();
            Action action = actions(player).contains(Action.CHECK) ? Action.CHECK : Action.FOLD;
            act(player, action, null);
        }
    }

    public View view(UUID viewer) {
        List<SeatView> visibleSeats = new ArrayList<>(seats.size());
        for (SeatState seat : seats) {
            boolean maySeeCards = seat.player.equals(viewer) || showdown && !seat.folded;
            visibleSeats.add(new SeatView(seat.player, seat.stack, seat.committed, seat.streetCommitted,
                seat.folded, !seat.folded && seat.stack.signum() == 0, maySeeCards ? seat.cards : List.of()));
        }
        boolean viewerActs = currentPlayer() != null && currentPlayer().equals(viewer);
        BigInteger displayedBet = turnIndex < 0 ? BigInteger.ZERO : targetBet(seats.get(turnIndex));
        return new View(street, board, visibleSeats, dealerIndex, currentPlayer(), actions(viewer), displayedBet,
            finished() ? BigInteger.ZERO : minimumRaiseTo(),
            viewerActs ? amountOwed(seats.get(turnIndex)) : BigInteger.ZERO, payouts);
    }

    public Map<UUID, BigInteger> payouts() {
        return payouts;
    }

    public List<Pot> pots() {
        return List.copyOf(pots);
    }

    private void postBlind(SeatState seat, BigInteger amount) {
        contribute(seat, amount.min(seat.stack));
    }

    private void contribute(SeatState seat, BigInteger amount) {
        seat.stack = seat.stack.subtract(amount);
        seat.committed = seat.committed.add(amount);
        seat.streetCommitted = seat.streetCommitted.add(amount);
    }

    private BigInteger targetBet(SeatState seat) {
        if (seats.stream().filter(SeatState::canAct).count() > 1) {
            return currentBet;
        }
        return seats.stream().filter(other -> other != seat && !other.folded)
            .map(other -> other.streetCommitted).max(BigInteger::compareTo).orElse(BigInteger.ZERO);
    }

    private BigInteger amountOwed(SeatState seat) {
        return targetBet(seat).subtract(seat.streetCommitted).max(BigInteger.ZERO);
    }

    private BigInteger minimumRaiseTo() {
        return currentBet.add(lastFullRaise);
    }

    private boolean mayIncreaseBet(SeatState seat) {
        return seat.streetCommitted.add(seat.stack).compareTo(currentBet) > 0
            && seats.stream().anyMatch(other -> other != seat && other.canAct())
            && (seat.actedAt == null || currentBet.subtract(seat.actedAt).compareTo(lastFullRaise) >= 0);
    }

    private void increaseBet(SeatState seat, BigInteger target) {
        BigInteger increase = target.subtract(currentBet);
        contribute(seat, target.subtract(seat.streetCommitted));
        currentBet = target;
        if (increase.compareTo(lastFullRaise) >= 0) {
            lastFullRaise = increase;
        }
    }

    private void advance(int after) {
        while (true) {
            List<SeatState> live = seats.stream().filter(seat -> !seat.folded).toList();
            if (live.size() == 1) {
                BigInteger pot = seats.stream().map(seat -> seat.committed).reduce(BigInteger.ZERO, BigInteger::add);
                SeatState winner = live.getFirst();
                BigInteger opposing = seats.stream().filter(seat -> seat != winner)
                        .map(seat -> seat.committed).max(BigInteger::compareTo).orElseThrow();
                BigInteger unmatched = winner.committed.subtract(opposing).max(BigInteger.ZERO);
                awardPot(pot.subtract(collectRake(pot.subtract(unmatched))), live);
                finish();
                return;
            }

            long actionable = live.stream().filter(SeatState::canAct).count();
            for (int offset = 1; offset <= seats.size(); offset++) {
                int candidate = indexAfter(after, offset);
                SeatState seat = seats.get(candidate);
                if (seat.canAct() && (amountOwed(seat).signum() > 0 || actionable > 1 && seat.actedAt == null)) {
                    turnIndex = candidate;
                    return;
                }
            }

            if (street == Street.RIVER) {
                settleShowdown(live);
                return;
            }
            nextStreet();
            after = dealerIndex;
        }
    }

    private void nextStreet() {
        street = switch (street) {
            case PREFLOP -> Street.FLOP;
            case FLOP -> Street.TURN;
            case TURN -> Street.RIVER;
            default -> throw new IllegalStateException("No next poker street");
        };
        deck.draw(); // Burn before exposing community cards.
        int cardsToDeal = street == Street.FLOP ? 3 : 1;
        for (int card = 0; card < cardsToDeal; card++) {
            board.add(deck.draw());
        }
        currentBet = BigInteger.ZERO;
        lastFullRaise = rules.bigBlind();
        for (SeatState seat : seats) {
            seat.streetCommitted = BigInteger.ZERO;
            seat.actedAt = null;
        }
    }

    private void settleShowdown(List<SeatState> live) {
        showdown = true;
        Map<SeatState, PokerHandRank> rankings = new HashMap<>();
        for (SeatState seat : live) {
            List<Card> cards = new ArrayList<>(board);
            cards.addAll(seat.cards);
            rankings.put(seat, PokerHandRank.bestOf(cards));
        }

        List<BigInteger> levels = seats.stream().map(seat -> seat.committed)
            .filter(level -> level.signum() > 0).distinct().sorted().toList();
        BigInteger prior = BigInteger.ZERO;
        for (BigInteger level : levels) {
            List<SeatState> contributors = seats.stream()
                .filter(seat -> seat.committed.compareTo(level) >= 0).toList();
            BigInteger amount = level.subtract(prior).multiply(BigInteger.valueOf(contributors.size()));
            if (contributors.size() == 1) {
                // Excess that no opponent matched returns to the contributor.
                awardPot(amount, contributors);
            } else {
                PokerHandRank best = contributors.stream().filter(rankings::containsKey)
                    .map(rankings::get).max(PokerHandRank::compareTo).orElse(null);
                if (best == null) {
                    awardPot(amount, contributors);
                } else {
                    List<SeatState> winners = contributors.stream().filter(seat -> best.equals(rankings.get(seat))).toList();
                    awardPot(amount.subtract(collectRake(amount)), winners);
                }
            }
            prior = level;
        }
        finish();
    }

    public BigInteger rakeCollected() {
        return rake == null ? BigInteger.ZERO : rake.collected();
    }

    private BigInteger collectRake(BigInteger matchedPot) {
        return rake == null || board.isEmpty() ? BigInteger.ZERO : rake.collect(matchedPot);
    }

    private void awardPot(BigInteger amount, List<SeatState> winners) {
        BigInteger[] shares = amount.divideAndRemainder(BigInteger.valueOf(winners.size()));
        int remainder = shares[1].intValueExact();
        Map<UUID, BigInteger> awards = new LinkedHashMap<>();
        for (int offset = 1; offset <= seats.size(); offset++) {
            SeatState seat = seats.get(indexAfter(dealerIndex, offset));
            if (winners.contains(seat)) {
                BigInteger share = shares[0];
                if (remainder > 0) {
                    share = share.add(BigInteger.ONE);
                    remainder--;
                }
                seat.stack = seat.stack.add(share);
                awards.put(seat.player, share);
            }
        }
        pots.add(new Pot(amount, awards));
    }

    private void finish() {
        turnIndex = -1;
        street = Street.FINISHED;
        Map<UUID, BigInteger> settlement = new LinkedHashMap<>();
        for (SeatState seat : seats) {
            settlement.put(seat.player, seat.stack);
        }
        payouts = Collections.unmodifiableMap(settlement);
    }

    private int indexAfter(int position, int offset) {
        return (position + offset) % seats.size();
    }

    private static final class SeatState {
        private final UUID player;
        private final List<Card> cards = new ArrayList<>(2);
        private BigInteger stack;
        private BigInteger committed = BigInteger.ZERO;
        private BigInteger streetCommitted = BigInteger.ZERO;
        private BigInteger actedAt;
        private boolean folded;

        private SeatState(Seat seat) {
            player = seat.player();
            stack = seat.buyIn();
        }

        private boolean canAct() {
            return !folded && stack.signum() > 0;
        }
    }
}
