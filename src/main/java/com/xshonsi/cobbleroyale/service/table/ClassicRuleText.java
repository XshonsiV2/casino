package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;
import com.xshonsi.cobbleroyale.game.slots.SlotRules;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.mc.net.TableText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class ClassicRuleText {
    private ClassicRuleText() {}

    static List<TableText> of(GameKind kind, CasinoConfig config) {
        return switch (kind) {
            case EUROPEAN_ROULETTE -> roulette(config.europeanRoulette());
            case AMERICAN_ROULETTE -> roulette(config.americanRoulette());
            case SLOTS -> slots(config.slots());
            case POKER -> List.of(row("blinds", config.poker().smallBlind(), config.poker().bigBlind()));
            case BLACKJACK -> {
                var rules = config.blackjack();
                double cards = 52 * rules.decks();
                var rows = new ArrayList<>(List.of(row("blackjack_deck", rules.decks(),
                                percent(2 * (cards / 13) * (cards * 4 / 13) / (cards * (cards - 1)))),
                        row(rules.dealerHitsSoft17() ? "blackjack_h17" : "blackjack_s17"),
                        row("blackjack_natural", rules.blackjackProfitNumerator(), rules.blackjackProfitDenominator()),
                        row("blackjack_split", rules.maxHands()),
                        row(rules.allowDouble() ? "blackjack_double" : "blackjack_no_double"),
                        row(rules.doubleAfterSplit() && rules.allowDouble() ? "blackjack_das" : "blackjack_no_das"),
                        row(rules.splitAcesOneCard() ? "blackjack_one_ace" : "blackjack_hit_aces")));
                if (rules.equals(BlackjackRound.Rules.defaults())) {
                    rows.add(row("blackjack_reference"));
                }
                yield rows;
            }
        };
    }

    private static List<TableText> roulette(RouletteRules rules) {
        int pockets = rules.pocketCount();
        double inside = 36.0 / pockets;
        double straight = (double) rules.straightMultiplier() / pockets;
        double groups = 12.0 * rules.groupMultiplier() / pockets;
        double outside = 18.0 * rules.outsideMultiplier() / pockets;
        return List.of(
                row("roulette_pockets", pockets),
                row("roulette_straight", rules.straightMultiplier(), percent(straight)),
                row("roulette_inside", percent(inside)),
                row("roulette_outside", rules.groupMultiplier(), rules.outsideMultiplier(),
                        percent(groups), percent(outside)));
    }

    private static List<TableText> slots(SlotRules rules) {
        long weight = rules.weights().values().stream().mapToLong(Integer::longValue).sum();
        List<TableText> rows = new ArrayList<>();
        rows.add(row("slots_rtp", rules.paylines(),
                percent(rules.returnNumerator().doubleValue() / rules.returnDenominator().doubleValue())));
        for (SlotSymbol symbol : SlotSymbol.values()) {
            double p = rules.weights().get(symbol) / (double) weight;
            rows.add(row("slots_symbol." + symbol.id(), percent(p), percent(p * p * p),
                    rules.tripleMultipliers().get(symbol)));
        }
        rows.add(row("slots_pair", rules.pairMultiplier()));
        return rows;
    }

    private static TableText row(String key, Object... values) {
        List<String> arguments = new ArrayList<>(values.length);
        for (Object value : values) {
            arguments.add(value.toString());
        }
        return new TableText("casino.cobbleroyale.rules." + key, arguments);
    }

    private static String percent(double fraction) {
        return String.format(Locale.ROOT, "%.4f%%", fraction * 100);
    }
}
