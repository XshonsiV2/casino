package com.xshonsi.cobbleroyale.client.screen;

import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.minecraft.network.chat.Component;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Separated presentation state parsed from server {@link TableSnapshot} lines.
 * Keeps UI data derivation decoupled from rendering and widget lifecycles.
 */
public final class TableUiState {
    private static final String BALANCE_KEY = "casino.cobbleroyale.balance";
    private static final String PAYOUT_KEY = "casino.cobbleroyale.result.payout";
    private static final String WAGER_RANGE_KEY = "casino.cobbleroyale.wager.range";
    private static final String WAGER_PROPOSED_KEY = "casino.cobbleroyale.wager.proposed";
    private static final String WAGER_RESERVED_KEY = "casino.cobbleroyale.wager.reserved";
    private static final String WAGER_TOTAL_KEY = "casino.cobbleroyale.wager.total";

    private String balance = "—";
    private String balanceExact = "";
    private String totalBet = "0";
    private String totalBetExact = "0";
    private String lastPayout = "—";
    private String lastPayoutExact = "";
    private String headerStatusLine = "";
    private String seatsSummary = "";
    private String wagerRangeLabel = "1–10M";
    private String slotsBanner = "";
    private String dealerScore = "?";
    private String ownScore = "0";
    private String blackjackBanner = "";
    private boolean blackjackBannerWin;
    private String blackjackHandType = "";
    private String pokerModeKey = "casino.cobbleroyale.poker.mode.vs_ai";
    private String pokerAiProfileKey = "casino.cobbleroyale.poker.ai_profile.balanced";
    private String pokerOpponentSummary = "";
    private String pokerAiLastMove = "";
    private String pokerPotInfo = "";
    private String pokerOwnSummary = "";
    private String pokerDealerName = "";
    private String pokerTurnName = "";
    private String educationalNote = "";
    private final List<String> actionHistory = new ArrayList<>();
    private boolean pokerPlaying;
    private boolean practiceMode;
    private BigInteger minWagerBound = BigInteger.ONE;
    private BigInteger maxWagerBound = MoneyFormat.DEFAULT_MAXIMUM_WAGER;

    public void update(TableSnapshot snapshot, GameKind game, Locale locale, String selfName) {
        balance = "—";
        balanceExact = "";
        totalBet = "0";
        totalBetExact = "0";
        minWagerBound = BigInteger.ONE;
        maxWagerBound = MoneyFormat.DEFAULT_MAXIMUM_WAGER;
        seatsSummary = "";
        wagerRangeLabel = "1–10M";
        slotsBanner = "";
        dealerScore = "?";
        ownScore = "0";
        blackjackBanner = "";
        blackjackBannerWin = false;
        blackjackHandType = "";
        pokerOpponentSummary = "";
        pokerAiLastMove = "";
        pokerPotInfo = "";
        pokerOwnSummary = "";
        pokerDealerName = "";
        pokerTurnName = "";
        educationalNote = "";
        actionHistory.clear();
        pokerPlaying = false;
        practiceMode = false;

        List<String> statusBits = new ArrayList<>();
        List<String> pokerOpponents = new ArrayList<>();
        String pokerCallLine = "";

        for (TableText line : snapshot.lines()) {
            String key = line.key();
            if (key.equals("casino.cobbleroyale.practice.active")) {
                practiceMode = true;
                statusBits.add(line.component().getString());
                continue;
            }
            if (key.startsWith("casino.cobbleroyale.phase.")
                    || key.equals("casino.cobbleroyale.round.seconds")
                    || key.equals("casino.cobbleroyale.round.turn")
                    || key.equals("casino.cobbleroyale.result.roulette")
                    || key.equals("casino.cobbleroyale.wager.pending")
                    || key.startsWith("casino.cobbleroyale.poker.mode.")
                    || key.startsWith("casino.cobbleroyale.poker.street.")
                    || key.equals("casino.cobbleroyale.economy.unavailable")
                    || key.equals("casino.cobbleroyale.economy.disabled")
                    || key.equals("casino.cobbleroyale.economy.starting")
                    || key.equals("casino.cobbleroyale.economy.provider_missing")
                    || key.equals("casino.cobbleroyale.economy.storage_failed")
                    || key.equals("casino.cobbleroyale.game.disabled")
                    || key.equals("casino.cobbleroyale.session.limit_reached")) {
                statusBits.add(line.component().getString());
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
            if (key.equals("casino.cobbleroyale.phase.playing")) {
                pokerPlaying = true;
            }
            if (key.equals("casino.cobbleroyale.table.seats")) {
                seatsSummary = line.component().getString();
            }
            if (key.equals("casino.cobbleroyale.result.slots_win") || key.equals("casino.cobbleroyale.result.slots")) {
                slotsBanner = line.component().getString();
            }
            if (key.startsWith("casino.cobbleroyale.poker.ai_") && !key.startsWith("casino.cobbleroyale.poker.ai_profile.")) {
                pokerAiLastMove = line.component().getString();
                actionHistory.add(pokerAiLastMove);
            }
            if (key.equals("casino.cobbleroyale.poker.history_entry")) {
                actionHistory.add(line.component().getString());
            }
            if (key.startsWith("casino.cobbleroyale.edu.bj.tip_")
                    || key.startsWith("casino.cobbleroyale.edu.poker.")) {
                educationalNote = line.component().getString();
            }
            if (key.startsWith("casino.cobbleroyale.edu.bj.type_")) {
                blackjackHandType = line.component().getString();
            }
            if (key.equals("casino.cobbleroyale.poker.call")) {
                pokerCallLine = formatPokerCall(line, locale);
            }
            if (key.startsWith("casino.cobbleroyale.poker.seat.")) {
                String seatLine = formatPokerSeat(line, locale);
                if (!line.args().isEmpty() && line.args().getFirst().equals(selfName)) {
                    pokerOwnSummary = seatLine;
                } else {
                    pokerOpponents.add(seatLine);
                }
            }
            if (key.equals("casino.cobbleroyale.poker.cards") && !line.args().isEmpty()
                    && !line.args().getFirst().equals(selfName)) {
                pokerAiLastMove = line.component().getString();
            }

            if (line.args().isEmpty()) {
                continue;
            }
            switch (key) {
                case BALANCE_KEY -> {
                    String raw = line.args().getFirst();
                    BigInteger parsed = parseAmount(raw);
                    balance = parsed != null ? MoneyFormat.compact(parsed, locale) : raw;
                    balanceExact = parsed != null ? MoneyFormat.exact(parsed, locale) : raw;
                }
                case PAYOUT_KEY -> {
                    String raw = line.args().getFirst();
                    BigInteger parsed = parseAmount(raw);
                    lastPayout = parsed != null ? MoneyFormat.compact(parsed, locale) : raw;
                    lastPayoutExact = parsed != null ? MoneyFormat.exact(parsed, locale) : raw;
                    if (game == GameKind.BLACKJACK) {
                        boolean won = parsed != null && parsed.signum() > 0;
                        blackjackBannerWin = won;
                        blackjackBanner = won
                                ? Component.translatable("screen.cobbleroyale.blackjack.win_banner", lastPayout).getString()
                                : Component.translatable("screen.cobbleroyale.blackjack.lose_banner").getString();
                    }
                }
                case WAGER_PROPOSED_KEY, WAGER_RESERVED_KEY, WAGER_TOTAL_KEY -> {
                    String raw = line.args().getFirst();
                    BigInteger parsed = parseAmount(raw);
                    totalBet = parsed != null ? MoneyFormat.compact(parsed, locale) : raw;
                    totalBetExact = parsed != null ? MoneyFormat.exact(parsed, locale) : raw;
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
        headerStatusLine = String.join(" · ", statusBits);
        if (!pokerOpponents.isEmpty()) {
            pokerOpponentSummary = String.join("  |  ", pokerOpponents);
        }
        if (!pokerCallLine.isEmpty()) {
            pokerPotInfo = pokerCallLine;
        }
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
        return value.chars().allMatch(digit -> digit >= '0' && digit <= '9');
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
    public String seatsSummary() { return seatsSummary; }
    public String wagerRangeLabel() { return wagerRangeLabel; }
    public String slotsBanner() { return slotsBanner; }
    public String dealerScore() { return dealerScore; }
    public String ownScore() { return ownScore; }
    public String blackjackBanner() { return blackjackBanner; }
    public boolean blackjackBannerWin() { return blackjackBannerWin; }
    public String blackjackHandType() { return blackjackHandType; }
    public String pokerModeKey() { return pokerModeKey; }
    public String pokerAiProfileKey() { return pokerAiProfileKey; }
    public String pokerOpponentSummary() { return pokerOpponentSummary; }
    public String pokerAiLastMove() { return pokerAiLastMove; }
    public String pokerPotInfo() { return pokerPotInfo; }
    public String pokerOwnSummary() { return pokerOwnSummary; }
    public String pokerDealerName() { return pokerDealerName; }
    public String pokerTurnName() { return pokerTurnName; }
    public String educationalNote() { return educationalNote; }
    public List<String> actionHistory() { return List.copyOf(actionHistory); }
    public boolean pokerPlaying() { return pokerPlaying; }
    public boolean practiceMode() { return practiceMode; }
    public BigInteger minWagerBound() { return minWagerBound; }
    public BigInteger maxWagerBound() { return maxWagerBound; }
}
