package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.mc.net.ControlInput;
import com.xshonsi.cobbleroyale.mc.net.TableControl;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.Cards;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pure projection helper that serializes Blackjack and Texas Hold'em views into
 * protocol-v2 {@link TableText}, {@link TableControl}, and {@link Cards} payloads
 * while enforcing strict server-side card privacy.
 */
final class TableSnapshotBuilder {
    static final String TEXT_PREFIX = "casino.cobbleroyale.";

    private TableSnapshotBuilder() {}

    static TableText text(String key, String... args) {
        return new TableText(TEXT_PREFIX + key, args);
    }

    static void control(List<TableControl> controls, String id, ControlInput input) {
        controls.add(new TableControl(id, text("action." + id), input));
    }

    static Cards projectBlackjack(BlackjackRound round, UUID viewerId, Function<UUID, String> nameLookup,
                                  List<TableText> lines, List<TableControl> controls, boolean canAct) {
        BlackjackRound.View view = round.view(viewerId);
        boolean hiddenHole = view.dealerCards().size() == 1;
        lines.add(text("blackjack.dealer", formatCards(view.dealerCards())));
        lines.add(text("blackjack.dealer_score", dealerScoreLabel(view.dealerCards(), hiddenHole)));
        if (view.currentPlayer() != null) {
            lines.add(text("round.turn", nameLookup.apply(view.currentPlayer())));
        }
        List<Card> own = List.of();
        for (BlackjackRound.PlayerView participant : view.players()) {
            if (participant.player().equals(viewerId) && !participant.hands().isEmpty()) {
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
            }
            for (BlackjackRound.HandView hand : participant.hands()) {
                lines.add(text("blackjack.hand", nameLookup.apply(participant.player()), formatCards(hand.cards()),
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

    static Cards projectPoker(HoldemRound round, UUID viewerId, Function<UUID, String> nameLookup,
                              Collection<TableText> pokerHistoryLog,
                              List<TableText> lines, List<TableControl> controls, boolean canAct) {
        HoldemRound.View view = round.view(viewerId);
        lines.add(text("poker.street." + view.street().name().toLowerCase(Locale.ROOT)));
        lines.add(text("poker.board", formatCards(view.board())));
        if (view.dealerIndex() >= 0 && view.dealerIndex() < view.seats().size()) {
            lines.add(text("poker.dealer", nameLookup.apply(view.seats().get(view.dealerIndex()).player())));
        }
        for (TableText logEntry : pokerHistoryLog) {
            lines.add(logEntry);
        }
        if (view.currentPlayer() != null) {
            lines.add(text("round.turn", nameLookup.apply(view.currentPlayer())));
        }
        List<Card> own = List.of();
        for (HoldemRound.SeatView seat : view.seats()) {
            if (seat.player().equals(viewerId)) {
                own = seat.cards();
            }
            String status = seat.folded() ? "folded" : seat.allIn() ? "all_in" : "active";
            lines.add(text("poker.seat." + status, nameLookup.apply(seat.player()), seat.stack().toString(),
                    seat.committed().toString()));
            if (!seat.cards().isEmpty()) {
                lines.add(text("poker.cards", nameLookup.apply(seat.player()), formatCards(seat.cards())));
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

    static String dealerScoreLabel(List<Card> dealerCards, boolean hiddenHole) {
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

    static String formatCards(List<Card> cards) {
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
}
