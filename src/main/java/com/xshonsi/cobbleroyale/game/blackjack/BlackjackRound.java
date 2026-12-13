package com.xshonsi.cobbleroyale.game.blackjack;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.Deck;
import com.xshonsi.cobbleroyale.game.common.RngService;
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

/** A shared blackjack round. The caller owns wagering and dispatches turns serially. */
public final class BlackjackRound {
    public enum Action { HIT, STAND, DOUBLE, SPLIT }

    public record Rules(
        int decks,
        int maxSeats,
        boolean dealerHitsSoft17,
        int blackjackProfitNumerator,
        int blackjackProfitDenominator,
        boolean allowDouble,
        int maxHands,
        boolean doubleAfterSplit,
        boolean splitAcesOneCard
    ) {
        public Rules {
            if (decks < 1 || decks > 8 || maxSeats < 1 || maxSeats > 7 || maxHands < 1 || maxHands > 4) {
                throw new IllegalArgumentException("Unsupported blackjack deck count, seat limit or hand limit");
            }
            if (blackjackProfitNumerator < 1 || blackjackProfitDenominator < 1
                    || blackjackProfitNumerator > 1_000 || blackjackProfitDenominator > 1_000) {
                throw new IllegalArgumentException("Blackjack profit ratio must be between 1 and 1000");
            }
        }

        /** Funded configurations may keep or tighten the audited default player's rules. */
        public boolean withinAuditedRules() {
            return decks >= 6 && 2 * blackjackProfitNumerator <= 3 * blackjackProfitDenominator
                    && (maxHands == 1 || splitAcesOneCard);
        }

        public static Rules defaults() {
            return new Rules(6, 7, false, 3, 2, true, 4, true, true);
        }
    }

    public record HandView(
        List<Card> cards, BigInteger wager, int total, boolean soft,
        boolean finished, boolean natural, BigInteger payout
    ) {
        public HandView {
            cards = List.copyOf(cards);
        }
    }

    public record PlayerView(UUID player, List<HandView> hands, int activeHand) {
        public PlayerView {
            hands = List.copyOf(hands);
        }
    }

    public record View(
        List<Card> dealerCards, List<PlayerView> players, UUID currentPlayer,
        Set<Action> actions, Map<UUID, BigInteger> payouts
    ) {
        public View {
            dealerCards = List.copyOf(dealerCards);
            players = List.copyOf(players);
            actions = Set.copyOf(actions);
            payouts = Map.copyOf(payouts);
        }
    }

    private static final int TWENTY_ONE = 21;
    private static final int DEALER_THRESHOLD = 17;

    private final Rules rules;
    private final RngService rng;
    private final List<SeatState> seats = new ArrayList<>();
    private final Hand dealer = new Hand(BigInteger.ZERO, false);
    private Deck shoe;
    private int seatIndex;
    private int handIndex;
    private boolean finished;
    private Map<UUID, BigInteger> payouts = Map.of();

    public BlackjackRound(Rules rules, Map<UUID, BigInteger> wagers, RngService rng) {
        this.rules = Objects.requireNonNull(rules, "rules");
        this.rng = Objects.requireNonNull(rng, "rng");
        Objects.requireNonNull(wagers, "wagers");
        if (wagers.isEmpty() || wagers.size() > rules.maxSeats()) {
            throw new IllegalArgumentException("Unsupported number of blackjack players");
        }
        wagers.forEach((player, wager) -> {
            Objects.requireNonNull(player, "player");
            if (wager == null || wager.signum() <= 0) {
                throw new IllegalArgumentException("Blackjack wager must be positive");
            }
            seats.add(new SeatState(player, wager));
        });

        for (int deal = 0; deal < 2; deal++) {
            for (SeatState seat : seats) {
                seat.hands.getFirst().cards.add(draw());
            }
            dealer.cards.add(draw());
        }
        for (SeatState seat : seats) {
            Hand hand = seat.hands.getFirst();
            hand.finished = hand.natural();
        }
        if (dealer.natural()) {
            settle();
        } else {
            advance();
        }
    }

    private Card draw() {
        if (shoe == null || shoe.isEmpty()) {
            shoe = Deck.shuffled(rules.decks(), rng);
        }
        return shoe.draw();
    }

    public boolean finished() {
        return finished;
    }

    public UUID currentPlayer() {
        return finished() ? null : seats.get(seatIndex).player;
    }

    public Set<Action> actions(UUID player) {
        if (finished() || !currentPlayer().equals(player)) {
            return Set.of();
        }

        SeatState seat = seats.get(seatIndex);
        Hand hand = seat.hands.get(handIndex);
        EnumSet<Action> allowed = EnumSet.of(Action.HIT, Action.STAND);
        if (hand.cards.size() == 2) {
            if (rules.allowDouble() && (!hand.split || rules.doubleAfterSplit())) {
                allowed.add(Action.DOUBLE);
            }
            if (seat.hands.size() < rules.maxHands()
                && hand.cards.getFirst().rank() == hand.cards.getLast().rank()) {
                allowed.add(Action.SPLIT);
            }
        }
        return Set.copyOf(allowed);
    }

    /** Extra escrow required before a split or double can be applied. */
    public BigInteger requiredAdditionalWager(UUID player, Action action) {
        validateAction(player, action);
        return switch (action) {
            case DOUBLE, SPLIT -> seats.get(seatIndex).hands.get(handIndex).wager;
            case HIT, STAND -> BigInteger.ZERO;
        };
    }

    private void validateAction(UUID player, Action action) {
        if (action == null || !actions(player).contains(action)) {
            throw new IllegalArgumentException("Blackjack action is unavailable");
        }
    }

    public void act(UUID player, Action action) {
        validateAction(player, action);
        SeatState seat = seats.get(seatIndex);
        Hand hand = seat.hands.get(handIndex);
        switch (action) {
            case HIT -> hit(hand);
            case STAND -> hand.finished = true;
            case DOUBLE -> {
                hand.wager = hand.wager.add(hand.wager);
                hit(hand);
                hand.finished = true;
            }
            case SPLIT -> split(seat, hand);
        }
        advance();
    }

    public void timeout() {
        if (!finished()) {
            act(currentPlayer(), Action.STAND);
        }
    }

    private void hit(Hand hand) {
        hand.cards.add(draw());
        hand.finished = hand.score().total >= TWENTY_ONE;
    }

    private void split(SeatState seat, Hand hand) {
        Hand sibling = new Hand(hand.wager, true);
        sibling.cards.add(hand.cards.removeLast());
        hand.split = true;
        boolean splitAces = hand.cards.getFirst().rank() == Card.Rank.ACE;
        hit(hand);
        hit(sibling);
        if (splitAces && rules.splitAcesOneCard()) {
            hand.finished = true;
            sibling.finished = true;
        }
        seat.hands.add(handIndex + 1, sibling);
    }

    private void advance() {
        while (seatIndex < seats.size()) {
            List<Hand> hands = seats.get(seatIndex).hands;
            while (handIndex < hands.size()) {
                if (!hands.get(handIndex).finished) {
                    return;
                }
                handIndex++;
            }
            seatIndex++;
            handIndex = 0;
        }

        boolean dealerMustPlay = seats.stream().flatMap(seat -> seat.hands.stream())
            .anyMatch(hand -> !hand.natural() && hand.score().total <= TWENTY_ONE);
        if (dealerMustPlay) {
            while (dealerDraws(dealer.score())) {
                dealer.cards.add(draw());
            }
        }
        settle();
    }

    private boolean dealerDraws(Score score) {
        return score.total < DEALER_THRESHOLD
            || score.total == DEALER_THRESHOLD && score.soft && rules.dealerHitsSoft17();
    }

    private void settle() {
        Map<UUID, BigInteger> settlement = new LinkedHashMap<>();
        Score dealerScore = dealer.score();
        for (SeatState seat : seats) {
            BigInteger gross = BigInteger.ZERO;
            for (Hand hand : seat.hands) {
                hand.finished = true;
                hand.payout = computePayout(hand, dealerScore);
                gross = gross.add(hand.payout);
            }
            settlement.put(seat.player, gross);
        }
        payouts = Collections.unmodifiableMap(settlement);
        finished = true;
    }

    private BigInteger computePayout(Hand hand, Score dealerScore) {
        if (dealer.natural()) {
            return hand.natural() ? hand.wager : BigInteger.ZERO;
        }
        if (hand.natural()) {
            BigInteger profit = hand.wager.multiply(BigInteger.valueOf(rules.blackjackProfitNumerator()))
                .divide(BigInteger.valueOf(rules.blackjackProfitDenominator()));
            return hand.wager.add(profit);
        }
        int total = hand.score().total;
        if (total > TWENTY_ONE) {
            return BigInteger.ZERO;
        }
        if (dealerScore.total > TWENTY_ONE || total > dealerScore.total) {
            return hand.wager.add(hand.wager);
        }
        return total == dealerScore.total ? hand.wager : BigInteger.ZERO;
    }

    public Map<UUID, BigInteger> payouts() {
        return payouts;
    }

    public View view(UUID viewer) {
        List<PlayerView> players = new ArrayList<>(seats.size());
        for (SeatState seat : seats) {
            List<HandView> hands = seat.hands.stream().map(Hand::view).toList();
            int activeHand = seat.player.equals(currentPlayer()) ? handIndex : -1;
            players.add(new PlayerView(seat.player, hands, activeHand));
        }
        List<Card> visibleDealer = finished() ? dealer.cards : List.of(dealer.cards.getFirst());
        return new View(visibleDealer, players, currentPlayer(), actions(viewer), payouts);
    }

    private record Score(int total, boolean soft) {
    }

    private static final class SeatState {
        private final UUID player;
        private final List<Hand> hands = new ArrayList<>();

        private SeatState(UUID player, BigInteger wager) {
            this.player = player;
            hands.add(new Hand(wager, false));
        }
    }

    private static final class Hand {
        private final List<Card> cards = new ArrayList<>();
        private BigInteger wager;
        private BigInteger payout = BigInteger.ZERO;
        private boolean split;
        private boolean finished;

        private Hand(BigInteger wager, boolean split) {
            this.wager = wager;
            this.split = split;
        }

        private Score score() {
            int total = 0;
            boolean hasAce = false;
            for (Card card : cards) {
                total += card.rank().blackjackValue();
                hasAce |= card.rank() == Card.Rank.ACE;
            }
            boolean soft = hasAce && total + 10 <= TWENTY_ONE;
            return new Score(soft ? total + 10 : total, soft);
        }

        private boolean natural() {
            return !split && cards.size() == 2 && score().total == TWENTY_ONE;
        }

        private HandView view() {
            Score score = score();
            return new HandView(cards, wager, score.total, score.soft, finished, natural(), payout);
        }
    }
}
