package com.xshonsi.cobbleroyale.game.v3.stud;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.Deck;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain engine for Sovereign Court · Five-Card Stud (original variant against Court/Dealer).
 * Reuses {@link PokerHandRank#bestOf(List)} for exact 5-card evaluation.
 * - Deals 5 private cards to each seated player (1..4) and 5 cards to the Court (only card 0 face-up initially).
 * - Each player chooses PLAY or FOLD.
 * - Court qualifies with Ace-King high or better (HIGH_CARD with top two ranks >= 14,13 or any PAIR+).
 * - Enforces strict privacy via recipient-filtered views.
 */
public final class StudRound {
    public enum Decision {
        PENDING("pending"),
        PLAY("play"),
        FOLD("fold");

        private final String id;

        Decision(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    public enum PlayerOutcome {
        FOLDED("folded"),
        DEALER_NO_QUALIFY("dealer_no_qualify"),
        WIN("win"),
        PUSH("push"),
        LOSS("loss");

        private final String id;

        PlayerOutcome(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    public record Settlement(PlayerOutcome outcome, PokerHandRank playerRank, int roundPoints) {}

    private final List<Card> dealerHand;
    private final PokerHandRank dealerRank;
    private final boolean dealerQualified;
    private final Map<UUID, List<Card>> playerHands = new LinkedHashMap<>();
    private final Map<UUID, Decision> decisions = new LinkedHashMap<>();
    private final Map<UUID, Settlement> settlements = new LinkedHashMap<>();
    private boolean finished;

    public StudRound(List<UUID> players, RngService rng) {
        Objects.requireNonNull(players, "players");
        Objects.requireNonNull(rng, "rng");
        if (players.isEmpty() || players.size() > 4) {
            throw new IllegalArgumentException("Five-Card Stud supports 1 to 4 players");
        }
        Deck deck = Deck.shuffled(1, rng);
        for (UUID pid : players) {
            List<Card> hand = new ArrayList<>(5);
            for (int i = 0; i < 5; i++) {
                hand.add(deck.draw());
            }
            playerHands.put(pid, List.copyOf(hand));
            decisions.put(pid, Decision.PENDING);
        }
        List<Card> dealer = new ArrayList<>(5);
        for (int i = 0; i < 5; i++) {
            dealer.add(deck.draw());
        }
        this.dealerHand = List.copyOf(dealer);
        this.dealerRank = PokerHandRank.bestOf(dealerHand);
        this.dealerQualified = qualifies(dealerRank);
    }

    /** Package-private deterministic constructor for unit tests. */
    StudRound(Map<UUID, List<Card>> hands, List<Card> dealerHand) {
        Objects.requireNonNull(hands, "hands");
        Objects.requireNonNull(dealerHand, "dealerHand");
        if (hands.isEmpty() || hands.size() > 4 || dealerHand.size() != 5) {
            throw new IllegalArgumentException("Invalid deterministic Stud hands");
        }
        for (Map.Entry<UUID, List<Card>> entry : hands.entrySet()) {
            if (entry.getValue().size() != 5) {
                throw new IllegalArgumentException("Every Stud hand must have 5 cards");
            }
            playerHands.put(entry.getKey(), List.copyOf(entry.getValue()));
            decisions.put(entry.getKey(), Decision.PENDING);
        }
        this.dealerHand = List.copyOf(dealerHand);
        this.dealerRank = PokerHandRank.bestOf(this.dealerHand);
        this.dealerQualified = qualifies(this.dealerRank);
    }

    /** Court qualifies with Ace-King high or better. */
    public static boolean qualifies(PokerHandRank rank) {
        Objects.requireNonNull(rank, "rank");
        if (rank.category() != PokerHandRank.Category.HIGH_CARD) {
            return true;
        }
        List<Integer> tb = rank.tiebreakers();
        return tb.size() >= 2 && tb.get(0) == 14 && tb.get(1) == 13;
    }

    public static int winPointsFor(PokerHandRank rank) {
        return switch (rank.category()) {
            case STRAIGHT_FLUSH -> 50;
            case FOUR_OF_A_KIND, FULL_HOUSE, FLUSH -> 40;
            case STRAIGHT, THREE_OF_A_KIND -> 30;
            default -> 25;
        };
    }

    public static int grossPermille(Settlement settlement) {
        return switch (settlement.outcome()) {
            case FOLDED -> 2_000; // unused 2× raise reserve
            case DEALER_NO_QUALIFY -> 4_000; // ante pays even money; raise returned
            case PUSH -> 3_000;
            case LOSS -> 0;
            case WIN -> 4_000 + 2_000 * raiseProfit(settlement.playerRank());
        };
    }

    public static int raiseProfit(PokerHandRank rank) {
        return switch (rank.category()) {
            case STRAIGHT_FLUSH -> rank.tiebreakers().getFirst() == 14 ? 100 : 50;
            case FOUR_OF_A_KIND -> 20;
            case FULL_HOUSE -> 7;
            case FLUSH -> 5;
            case STRAIGHT -> 4;
            case THREE_OF_A_KIND -> 3;
            case TWO_PAIR -> 2;
            default -> 1;
        };
    }

    public void decide(UUID playerId, Decision decision) {
        if (finished) {
            throw new IllegalStateException("Stud round already finished");
        }
        if (decision == null || decision == Decision.PENDING) {
            throw new IllegalArgumentException("Decision must be PLAY or FOLD");
        }
        Decision current = decisions.get(playerId);
        if (current == null) {
            throw new IllegalArgumentException("Unknown Stud participant: " + playerId);
        }
        if (current != Decision.PENDING) {
            throw new IllegalArgumentException("Player already decided");
        }
        decisions.put(playerId, decision);
        if (decisions.values().stream().noneMatch(d -> d == Decision.PENDING)) {
            settleAll();
        }
    }

    public void foldPending() {
        if (finished) {
            return;
        }
        for (Map.Entry<UUID, Decision> entry : decisions.entrySet()) {
            if (entry.getValue() == Decision.PENDING) {
                entry.setValue(Decision.FOLD);
            }
        }
        settleAll();
    }

    private void settleAll() {
        for (Map.Entry<UUID, List<Card>> entry : playerHands.entrySet()) {
            UUID pid = entry.getKey();
            PokerHandRank pRank = PokerHandRank.bestOf(entry.getValue());
            if (decisions.get(pid) == Decision.FOLD) {
                settlements.put(pid, new Settlement(PlayerOutcome.FOLDED, pRank, 0));
                continue;
            }
            if (!dealerQualified) {
                settlements.put(pid, new Settlement(PlayerOutcome.DEALER_NO_QUALIFY, pRank, 15));
                continue;
            }
            int cmp = pRank.compareTo(dealerRank);
            if (cmp > 0) {
                settlements.put(pid, new Settlement(PlayerOutcome.WIN, pRank, winPointsFor(pRank)));
            } else if (cmp == 0) {
                settlements.put(pid, new Settlement(PlayerOutcome.PUSH, pRank, 0));
            } else {
                settlements.put(pid, new Settlement(PlayerOutcome.LOSS, pRank, 0));
            }
        }
        finished = true;
    }

    /** Strictly privacy-filtered dealer visible cards: 1 card while active, all 5 once finished. */
    public List<Card> visibleDealerCards() {
        return finished ? dealerHand : List.of(dealerHand.getFirst());
    }

    /** Strictly privacy-filtered hand for recipient: only own hand while active. */
    public List<Card> visibleHandFor(UUID viewerId) {
        if (viewerId == null) {
            return List.of();
        }
        return playerHands.getOrDefault(viewerId, List.of());
    }

    public Decision decisionOf(UUID playerId) {
        return decisions.get(playerId);
    }

    public Map<UUID, Decision> decisions() {
        return Collections.unmodifiableMap(decisions);
    }

    public boolean dealerQualified() {
        return dealerQualified;
    }

    public PokerHandRank dealerRank() {
        return finished ? dealerRank : null;
    }

    public Map<UUID, Settlement> settlements() {
        return Collections.unmodifiableMap(settlements);
    }

    public boolean finished() {
        return finished;
    }
}
