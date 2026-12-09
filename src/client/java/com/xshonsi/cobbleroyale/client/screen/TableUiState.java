package com.xshonsi.cobbleroyale.client.screen;

import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import com.xshonsi.cobbleroyale.game.slots.SlotRules;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.minecraft.network.chat.Component;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Separated, allocation-conscious presentation state parsed from server {@link TableSnapshot} lines.
 * Decouples server data derivation, cached currency formatting, and structured game seat/hand models
 * from rendering and widget lifecycles.
 */
public final class TableUiState {
    private static final String BALANCE_KEY = "casino.cobbleroyale.balance";
    private static final String PAYOUT_KEY = "casino.cobbleroyale.result.payout";
    private static final String WAGER_RANGE_KEY = "casino.cobbleroyale.wager.range";
    private static final String WAGER_PROPOSED_KEY = "casino.cobbleroyale.wager.proposed";
    private static final String WAGER_RESERVED_KEY = "casino.cobbleroyale.wager.reserved";
    private static final String WAGER_TOTAL_KEY = "casino.cobbleroyale.wager.total";

    public enum SeatStatus {
        ACTIVE, FOLDED, ALL_IN, WAITING, DISCONNECTED, WINNER
    }

    public enum BlackjackOutcome {
        NONE, WIN, PUSH, RETURN, LOSE
    }

    public record PokerSeatState(
            String name,
            String stackFormatted,
            String committedFormatted,
            BigInteger committedRaw,
            SeatStatus status,
            boolean localPlayer,
            boolean aiControlled,
            boolean dealer,
            boolean currentTurn,
            List<Card> revealedCards
    ) {}

    public record BlackjackHandState(
            List<Card> cards,
            String scoreLabel,
            String wagerFormatted,
            boolean active
    ) {}

    public record SlotPaytableRow(SlotSymbol symbol, int tripleMultiplier) {}

    // Cached currency formatting state (avoids reformatting identical values every snapshot)
    private Locale cachedLocale;
    private String cachedBalanceRaw = "";
    private String cachedBetRaw = "";
    private String cachedPayoutRaw = "";

    private String balance = "—";
    private String balanceExact = "";
    private String totalBet = "0";
    private String totalBetExact = "0";
    private String lastPayout = "—";
    private String lastPayoutExact = "";
    private String headerStatusLine = "";
    private boolean headerIsError;
    private boolean spectator;
    private String seatsSummary = "";
    private String wagerRangeLabel = "1–10M";
    private String slotsBanner = "";
    private final List<SlotPaytableRow> slotPaytable = new ArrayList<>();
    private int slotMaxTripleMultiplier;

    private String dealerScore = "?";
    private String ownScore = "0";
    private String blackjackBanner = "";
    private BlackjackOutcome blackjackOutcome = BlackjackOutcome.NONE;
    private int blackjackActiveHand;
    private final List<BlackjackHandState> blackjackOwnHands = new ArrayList<>();

    private String pokerModeKey = "casino.cobbleroyale.poker.mode.vs_ai";
    private String pokerAiProfileKey = "casino.cobbleroyale.poker.ai_profile.balanced";
    private String pokerStreetLabel = "";
    private String pokerBlindsLabel = "";
    private String pokerPotFormatted = "0";
    private String pokerOpponentSummary = "";
    private String pokerAiLastMove = "";
    private String pokerPotInfo = "";
    private String pokerOwnSummary = "";
    private String pokerDealerName = "";
    private String pokerTurnName = "";
    private final List<String> actionHistory = new ArrayList<>();
    private final List<PokerSeatState> pokerSeats = new ArrayList<>();
    private boolean pokerPlaying;
    private boolean practiceMode;
    private BigInteger minWagerBound = BigInteger.ONE;
    private BigInteger maxWagerBound = MoneyFormat.DEFAULT_MAXIMUM_WAGER;

    public void update(TableSnapshot snapshot, GameKind game, Locale locale, String selfName) {
        boolean localeChanged = !locale.equals(cachedLocale);
        if (localeChanged) {
            cachedLocale = locale;
            cachedBalanceRaw = "";
            cachedBetRaw = "";
            cachedPayoutRaw = "";
        }

        boolean sawBalance = false;
        boolean sawBet = false;
        boolean sawPayout = false;
        BigInteger roundWagerRaw = null;
        BigInteger roundPayoutRaw = null;
        minWagerBound = BigInteger.ONE;
        maxWagerBound = MoneyFormat.DEFAULT_MAXIMUM_WAGER;
        headerIsError = false;
        spectator = true;
        for (var ctrl : snapshot.controls()) {
            if ("leave".equals(ctrl.action())) {
                spectator = false;
                break;
            }
        }

        seatsSummary = "";
        wagerRangeLabel = "1–10M";
        slotsBanner = "";
        slotPaytable.clear();
        slotMaxTripleMultiplier = 0;
        dealerScore = "?";
        ownScore = "0";
        blackjackBanner = "";
        blackjackOutcome = BlackjackOutcome.NONE;
        blackjackActiveHand = 0;
        blackjackOwnHands.clear();

        pokerStreetLabel = "";
        pokerBlindsLabel = "";
        pokerPotFormatted = "0";
        pokerOpponentSummary = "";
        pokerAiLastMove = "";
        pokerPotInfo = "";
        pokerOwnSummary = "";
        pokerDealerName = "";
        pokerTurnName = "";
        actionHistory.clear();
        pokerSeats.clear();
        pokerPlaying = false;
        practiceMode = false;

        List<String> statusBits = new ArrayList<>(4);
        List<String> pokerOpponents = new ArrayList<>(4);
        String pokerCallLine = "";
        Map<String, List<Card>> revealedPokerCards = new HashMap<>();
        List<RawPokerSeat> rawPokerSeats = new ArrayList<>(9);
        List<RawBjHand> rawBjHands = new ArrayList<>(4);
        Map<SlotSymbol, Integer> serverSlotRules = new EnumMap<>(SlotSymbol.class);

        for (TableText line : snapshot.lines()) {
            String key = line.key();
            if (key.equals("casino.cobbleroyale.practice.active")) {
                practiceMode = true;
                continue;
            }
            if (key.equals("casino.cobbleroyale.economy.unavailable")
                    || key.equals("casino.cobbleroyale.economy.disabled")
                    || key.equals("casino.cobbleroyale.economy.provider_missing")
                    || key.equals("casino.cobbleroyale.economy.provider_incompatible")
                    || key.equals("casino.cobbleroyale.economy.storage_failed")
                    || key.equals("casino.cobbleroyale.economy.paused")
                    || key.equals("casino.cobbleroyale.game.disabled")
                    || key.equals("casino.cobbleroyale.session.limit_reached")) {
                headerIsError = true;
                statusBits.add(line.component().getString());
                continue;
            }
            if (key.startsWith("casino.cobbleroyale.phase.")
                    || key.equals("casino.cobbleroyale.round.seconds")
                    || key.equals("casino.cobbleroyale.round.turn")
                    || key.equals("casino.cobbleroyale.result.roulette")
                    || key.equals("casino.cobbleroyale.wager.pending")
                    || key.equals("casino.cobbleroyale.economy.starting")) {
                statusBits.add(line.component().getString());
            }
            if (key.startsWith("casino.cobbleroyale.poker.street.")) {
                pokerStreetLabel = line.component().getString();
            }
            if (key.equals("casino.cobbleroyale.round.turn") && !line.args().isEmpty()) {
                pokerTurnName = line.args().getFirst();
            }
            if (key.startsWith("casino.cobbleroyale.poker.mode.")) {
                pokerModeKey = key;
            }
            if (key.startsWith("casino.cobbleroyale.poker.ai_profile.")) {
                pokerAiProfileKey = key;
            }
            if (key.equals("casino.cobbleroyale.poker.dealer") && !line.args().isEmpty()) {
                pokerDealerName = line.args().getFirst();
            }
            if (key.equals("casino.cobbleroyale.poker.blinds") && line.args().size() >= 2) {
                pokerBlindsLabel = formatCompactOrRaw(line.args().get(0), locale)
                        + "/" + formatCompactOrRaw(line.args().get(1), locale);
            }
            if (key.equals("casino.cobbleroyale.phase.playing")) {
                pokerPlaying = true;
            }
            if (key.equals("casino.cobbleroyale.table.seats")) {
                seatsSummary = line.component().getString();
            }
            if (key.equals("casino.cobbleroyale.result.slots_win") || key.equals("casino.cobbleroyale.result.slots")) {
                slotsBanner = line.component().getString();
            }
            if (key.equals("casino.cobbleroyale.slots.rule") && line.args().size() >= 2) {
                SlotSymbol sym = symbolById(line.args().get(0));
                BigInteger mult = parseAmount(line.args().get(1));
                if (sym != null && mult != null && mult.signum() >= 0
                        && mult.compareTo(BigInteger.valueOf(SlotRules.MAX_MULTIPLIER)) <= 0) {
                    serverSlotRules.put(sym, mult.intValue());
                }
            }
            if (key.startsWith("casino.cobbleroyale.poker.ai_") && !key.startsWith("casino.cobbleroyale.poker.ai_profile.")) {
                pokerAiLastMove = line.component().getString();
                actionHistory.add(pokerAiLastMove);
            }
            if (key.equals("casino.cobbleroyale.poker.history_entry")) {
                actionHistory.add(line.component().getString());
            }
            if (key.equals("casino.cobbleroyale.blackjack.active_hand") && !line.args().isEmpty()) {
                BigInteger parsedIdx = parseAmount(line.args().getFirst());
                if (parsedIdx != null) {
                    blackjackActiveHand = parsedIdx.intValue();
                }
            }
            if (key.equals("casino.cobbleroyale.blackjack.hand") && line.args().size() >= 4
                    && line.args().get(0).equals(selfName)) {
                rawBjHands.add(new RawBjHand(
                        parseCards(line.args().get(1)),
                        line.args().get(2),
                        formatCompactOrRaw(line.args().get(3), locale)
                ));
            }
            if (key.equals("casino.cobbleroyale.poker.call")) {
                pokerCallLine = formatPokerCall(line, locale);
            }
            if (key.startsWith("casino.cobbleroyale.poker.seat.") && line.args().size() >= 3) {
                String seatName = line.args().get(0);
                String rawStack = line.args().get(1);
                String rawCommitted = line.args().get(2);
                SeatStatus status = key.endsWith(".folded") ? SeatStatus.FOLDED
                        : key.endsWith(".all_in") ? SeatStatus.ALL_IN : SeatStatus.ACTIVE;
                BigInteger committed = parseAmount(rawCommitted);
                rawPokerSeats.add(new RawPokerSeat(
                        seatName,
                        formatCompactOrRaw(rawStack, locale),
                        formatCompactOrRaw(rawCommitted, locale),
                        committed == null ? BigInteger.ZERO : committed,
                        status
                ));
                String seatLine = formatPokerSeat(line, locale);
                if (seatName.equals(selfName)) {
                    pokerOwnSummary = seatLine;
                } else {
                    pokerOpponents.add(seatLine);
                }
            }
            if (key.equals("casino.cobbleroyale.poker.cards") && line.args().size() >= 2) {
                String owner = line.args().get(0);
                revealedPokerCards.put(owner, parseCards(line.args().get(1)));
                if (!owner.equals(selfName)) {
                    pokerAiLastMove = line.component().getString();
                }
            }

            if (line.args().isEmpty()) {
                continue;
            }
            switch (key) {
                case BALANCE_KEY -> {
                    sawBalance = true;
                    String raw = line.args().getFirst();
                    if (!raw.equals(cachedBalanceRaw)) {
                        cachedBalanceRaw = raw;
                        BigInteger parsed = parseAmount(raw);
                        balance = parsed != null ? MoneyFormat.compact(parsed, locale) : raw;
                        balanceExact = parsed != null ? MoneyFormat.exact(parsed, locale) : raw;
                    }
                }
                case PAYOUT_KEY -> {
                    sawPayout = true;
                    String raw = line.args().getFirst();
                    roundPayoutRaw = parseAmount(raw);
                    if (!raw.equals(cachedPayoutRaw)) {
                        cachedPayoutRaw = raw;
                        lastPayout = roundPayoutRaw != null ? MoneyFormat.compact(roundPayoutRaw, locale) : raw;
                        lastPayoutExact = roundPayoutRaw != null ? MoneyFormat.exact(roundPayoutRaw, locale) : raw;
                    }
                }
                case WAGER_PROPOSED_KEY, WAGER_RESERVED_KEY, WAGER_TOTAL_KEY -> {
                    sawBet = true;
                    String raw = line.args().getFirst();
                    roundWagerRaw = parseAmount(raw);
                    if (!raw.equals(cachedBetRaw)) {
                        cachedBetRaw = raw;
                        totalBet = roundWagerRaw != null ? MoneyFormat.compact(roundWagerRaw, locale) : raw;
                        totalBetExact = roundWagerRaw != null ? MoneyFormat.exact(roundWagerRaw, locale) : raw;
                    }
                }
                case WAGER_RANGE_KEY -> {
                    if (line.args().size() >= 2) {
                        BigInteger min = parseAmount(line.args().get(0));
                        BigInteger max = parseAmount(line.args().get(1));
                        if (min != null) {
                            minWagerBound = min;
                        }
                        if (max != null && max.compareTo(minWagerBound) >= 0) {
                            maxWagerBound = max;
                        }
                        wagerRangeLabel = MoneyFormat.compact(minWagerBound, locale) + "–"
                                + MoneyFormat.compact(maxWagerBound, locale);
                    }
                }
                case "casino.cobbleroyale.blackjack.dealer_score" -> dealerScore = line.args().getFirst();
                case "casino.cobbleroyale.blackjack.own_score" -> ownScore = line.args().getFirst();
            }
        }

        if (!sawBalance) {
            cachedBalanceRaw = "";
            balance = "—";
            balanceExact = "";
        }
        if (!sawBet) {
            cachedBetRaw = "";
            totalBet = "0";
            totalBetExact = "0";
        }

        if (game == GameKind.BLACKJACK && sawPayout) {
            BigInteger payoutVal = roundPayoutRaw == null ? BigInteger.ZERO : roundPayoutRaw;
            BigInteger wagerVal = roundWagerRaw == null ? BigInteger.ZERO : roundWagerRaw;
            if (payoutVal.signum() <= 0) {
                blackjackOutcome = BlackjackOutcome.LOSE;
                blackjackBanner = Component.translatable("screen.cobbleroyale.blackjack.lose_banner").getString();
            } else if (wagerVal.signum() > 0 && payoutVal.compareTo(wagerVal) == 0) {
                blackjackOutcome = BlackjackOutcome.PUSH;
                blackjackBanner = Component.translatable("screen.cobbleroyale.blackjack.push_banner").getString();
            } else if (wagerVal.signum() > 0 && payoutVal.compareTo(wagerVal) < 0) {
                blackjackOutcome = BlackjackOutcome.RETURN;
                blackjackBanner = Component.translatable("screen.cobbleroyale.blackjack.return_banner", lastPayout).getString();
            } else {
                blackjackOutcome = BlackjackOutcome.WIN;
                blackjackBanner = Component.translatable("screen.cobbleroyale.blackjack.win_banner", lastPayout).getString();
            }
        }

        // Keep the cabinet's symbol order even when the multipliers change.
        if (!serverSlotRules.isEmpty()) {
            SlotSymbol[] displayOrder = {
                    SlotSymbol.STAR, SlotSymbol.BERRY, SlotSymbol.ULTRA_BALL,
                    SlotSymbol.GREAT_BALL, SlotSymbol.POKE_BALL
            };
            for (SlotSymbol sym : displayOrder) {
                Integer mult = serverSlotRules.get(sym);
                if (mult != null) {
                    slotPaytable.add(new SlotPaytableRow(sym, mult));
                    slotMaxTripleMultiplier = Math.max(slotMaxTripleMultiplier, mult);
                }
            }
        }

        // Assemble structured Blackjack split hands
        for (int i = 0; i < rawBjHands.size(); i++) {
            RawBjHand h = rawBjHands.get(i);
            boolean active = i == Math.clamp(blackjackActiveHand, 0, Math.max(0, rawBjHands.size() - 1));
            String score = (active && !ownScore.isEmpty() && !ownScore.equals("0")) ? ownScore : h.score();
            blackjackOwnHands.add(new BlackjackHandState(h.cards(), score, h.wager(), active));
        }

        // Assemble structured Poker seats and exact server-derived pot total
        BigInteger potSum = BigInteger.ZERO;
        for (RawPokerSeat raw : rawPokerSeats) {
            potSum = potSum.add(raw.committedRaw());
            boolean isSelf = raw.name().equals(selfName);
            boolean isAi = raw.name().equals("CobbleBot");
            boolean isDealer = raw.name().equals(pokerDealerName);
            boolean isTurn = raw.name().equals(pokerTurnName);
            List<Card> shown = revealedPokerCards.getOrDefault(raw.name(), List.of());
            pokerSeats.add(new PokerSeatState(
                    raw.name(), raw.stack(), raw.committed(), raw.committedRaw(),
                    raw.status(), isSelf, isAi, isDealer, isTurn, shown
            ));
        }
        pokerPotFormatted = MoneyFormat.compact(potSum, locale);

        headerStatusLine = String.join(" · ", statusBits);
        if (!pokerOpponents.isEmpty()) {
            pokerOpponentSummary = String.join("  |  ", pokerOpponents);
        }
        if (!pokerCallLine.isEmpty()) {
            pokerPotInfo = pokerCallLine;
        }
    }

    private record RawPokerSeat(String name, String stack, String committed, BigInteger committedRaw, SeatStatus status) {}
    private record RawBjHand(List<Card> cards, String score, String wager) {}

    public static List<Card> parseCards(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return List.of();
        }
        String[] tokens = encoded.trim().split("\\s+");
        List<Card> parsed = new ArrayList<>(tokens.length);
        for (String token : tokens) {
            if (token.length() < 2) {
                continue;
            }
            char suitCh = token.charAt(token.length() - 1);
            Card.Suit suit = switch (suitCh) {
                case '♣' -> Card.Suit.CLUBS;
                case '♦' -> Card.Suit.DIAMONDS;
                case '♥' -> Card.Suit.HEARTS;
                case '♠' -> Card.Suit.SPADES;
                default -> null;
            };
            String rankPart = token.substring(0, token.length() - 1);
            Card.Rank rank = switch (rankPart) {
                case "A" -> Card.Rank.ACE;
                case "K" -> Card.Rank.KING;
                case "Q" -> Card.Rank.QUEEN;
                case "J" -> Card.Rank.JACK;
                case "10" -> Card.Rank.TEN;
                case "9" -> Card.Rank.NINE;
                case "8" -> Card.Rank.EIGHT;
                case "7" -> Card.Rank.SEVEN;
                case "6" -> Card.Rank.SIX;
                case "5" -> Card.Rank.FIVE;
                case "4" -> Card.Rank.FOUR;
                case "3" -> Card.Rank.THREE;
                case "2" -> Card.Rank.TWO;
                default -> null;
            };
            if (suit != null && rank != null) {
                parsed.add(new Card(rank, suit));
            }
        }
        return List.copyOf(parsed);
    }

    private static SlotSymbol symbolById(String id) {
        for (SlotSymbol sym : SlotSymbol.values()) {
            if (sym.id().equals(id)) {
                return sym;
            }
        }
        return null;
    }

    public static BigInteger parseAmount(String raw) {
        if (raw == null || raw.isEmpty() || !digitsOnly(raw)) {
            return null;
        }
        try {
            return new BigInteger(raw);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static boolean digitsOnly(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static String formatCompactOrRaw(String raw, Locale locale) {
        BigInteger parsed = parseAmount(raw);
        return parsed == null ? raw : MoneyFormat.compact(parsed, locale);
    }

    private static String formatPokerSeat(TableText line, Locale locale) {
        if (line.args().size() >= 3) {
            return Component.translatable(line.key(), line.args().get(0),
                    formatCompactOrRaw(line.args().get(1), locale),
                    formatCompactOrRaw(line.args().get(2), locale)).getString();
        }
        return line.component().getString();
    }

    private static String formatPokerCall(TableText line, Locale locale) {
        if (line.args().size() >= 2) {
            return Component.translatable(line.key(),
                    formatCompactOrRaw(line.args().get(0), locale),
                    formatCompactOrRaw(line.args().get(1), locale)).getString();
        }
        return line.component().getString();
    }

    public String balance() { return balance; }
    public String balanceExact() { return balanceExact; }
    public String totalBet() { return totalBet; }
    public String totalBetExact() { return totalBetExact; }
    public String lastPayout() { return lastPayout; }
    public String lastPayoutExact() { return lastPayoutExact; }
    public String headerStatusLine() { return headerStatusLine; }
    public boolean headerIsError() { return headerIsError; }
    public boolean spectator() { return spectator; }
    public String seatsSummary() { return seatsSummary; }
    public String wagerRangeLabel() { return wagerRangeLabel; }
    public String slotsBanner() { return slotsBanner; }
    public List<SlotPaytableRow> slotPaytable() { return List.copyOf(slotPaytable); }
    public int slotMaxTripleMultiplier() { return slotMaxTripleMultiplier; }
    public String dealerScore() { return dealerScore; }
    public String ownScore() { return ownScore; }
    public String blackjackBanner() { return blackjackBanner; }
    public BlackjackOutcome blackjackOutcome() { return blackjackOutcome; }
    public boolean blackjackBannerWin() { return blackjackOutcome == BlackjackOutcome.WIN; }
    public int blackjackActiveHand() { return blackjackActiveHand; }
    public List<BlackjackHandState> blackjackOwnHands() { return List.copyOf(blackjackOwnHands); }
    public String pokerModeKey() { return pokerModeKey; }
    public String pokerAiProfileKey() { return pokerAiProfileKey; }
    public String pokerStreetLabel() { return pokerStreetLabel; }
    public String pokerBlindsLabel() { return pokerBlindsLabel; }
    public String pokerPotFormatted() { return pokerPotFormatted; }
    public String pokerOpponentSummary() { return pokerOpponentSummary; }
    public String pokerAiLastMove() { return pokerAiLastMove; }
    public String pokerPotInfo() { return pokerPotInfo; }
    public String pokerOwnSummary() { return pokerOwnSummary; }
    public String pokerDealerName() { return pokerDealerName; }
    public String pokerTurnName() { return pokerTurnName; }
    public List<PokerSeatState> pokerSeats() { return List.copyOf(pokerSeats); }
    public List<String> actionHistory() { return List.copyOf(actionHistory); }
    public boolean pokerPlaying() { return pokerPlaying; }
    public boolean practiceMode() { return practiceMode; }
    public BigInteger minWagerBound() { return minWagerBound; }
    public BigInteger maxWagerBound() { return maxWagerBound; }
}
