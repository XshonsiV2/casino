import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.game.poker.PokerHandRank;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.OutsideBet;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;
import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotRules;
import com.xshonsi.cobbleroyale.game.v3.andarbahar.AndarBaharRound;
import com.xshonsi.cobbleroyale.game.v3.boule.BouleRound;
import com.xshonsi.cobbleroyale.game.v3.chuckaluck.ChuckALuckRound;
import com.xshonsi.cobbleroyale.game.v3.coinflip.CoinFlipRound;
import com.xshonsi.cobbleroyale.game.v3.crash.CrashRound;
import com.xshonsi.cobbleroyale.game.v3.fantan.FanTanRound;
import com.xshonsi.cobbleroyale.game.v3.hilo.HiLoRound;
import com.xshonsi.cobbleroyale.game.v3.limbo.LimboRound;
import com.xshonsi.cobbleroyale.game.v3.mines.MinesRound;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaRound;
import com.xshonsi.cobbleroyale.game.v3.reddog.RedDogRound;
import com.xshonsi.cobbleroyale.game.v3.stud.StudRound;

import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

public final class CasinoReturnLab {
    private static final int STAKE = 1_000;
    private static final BigInteger WAGER = BigInteger.valueOf(STAKE);
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final List<UUID> HEADS_UP = List.of(A, B);
    private static final List<HoldemRound.Seat> HOLD_EM_SEATS =
            List.of(new HoldemRound.Seat(A, WAGER), new HoldemRound.Seat(B, WAGER));
    private static final BouleRound.Zone BOULE_NUMBER = BouleRound.Zone.parse("number:1");
    private static final BouleRound.Zone BOULE_OUTSIDE = BouleRound.Zone.parse("outside:red");
    private static final int CASH_OUT_TICK = 52;
    private static final int MINES_COUNT = 5;
    private static final int SAFE_PICKS = 3;
    private static final int LIMBO_TARGET = 200;

    private record Sample(int beforeStake, int beforeGross, int afterStake, int afterGross) {
        Sample(int beforeGross, int afterGross) {
            this(STAKE, beforeGross, STAKE, afterGross);
        }
    }

    private record Theoretical(double before, double after) {}

    @FunctionalInterface
    private interface Trials {
        Sample run(RngService rng, int index);
    }

    private static final class Moments {
        private double stake;
        private double gross;
        private double squareStake;
        private double squareGross;
        private double cross;
        private double netSquared;

        void add(int wager, int paid) {
            stake += wager;
            gross += paid;
            squareStake += (double) wager * wager;
            squareGross += (double) paid * paid;
            cross += (double) wager * paid;
            netSquared += Math.pow(paid - wager, 2);
        }

        double rtp() {
            return gross / stake;
        }

        double confidenceHalfWidth(int rounds) {
            double ratio = rtp();
            double residualSquares = Math.max(0, squareGross + ratio * ratio * squareStake - 2 * ratio * cross);
            return 1.96 * Math.sqrt(residualSquares * rounds / (rounds - 1)) / stake;
        }

        double netDeviation(int rounds) {
            double netMean = (gross - stake) / rounds;
            return Math.sqrt(Math.max(0, netSquared / rounds - netMean * netMean)) / STAKE;
        }
    }

    private final long seed;
    private final int rounds;
    private int gameSeed;

    private CasinoReturnLab(long seed, int rounds) {
        this.seed = seed;
        this.rounds = rounds;
    }

    public static void main(String[] args) {
        long seed = args.length > 0 ? Long.decode(args[0]) : 0xCA5120L;
        int rounds = args.length > 1 ? Integer.parseInt(args[1]) : 1_000_000;
        if (rounds < 1_000_000) {
            throw new IllegalArgumentException("At least one million rounds per row are required");
        }
        System.out.println("game,policy,rounds,seed,theory_before_pct,observed_before_pct,ci95_before_pp,"
                + "theory_after_pct,observed_after_pct,ci95_after_pp,theoretical_edge_after_pct,net_sd_after_base_stakes");
        new CasinoReturnLab(seed, rounds).run();
    }

    private void run() {
        verifyCashOutBounds();
        SlotRules slots = SlotRules.defaults();
        audit("slots", "five_lines", same(slots.returnNumerator().doubleValue() / slots.returnDenominator().doubleValue()),
                (rng, i) -> identical(new SlotGame(rng, slots).spin(WAGER).payout().intValueExact()));
        roulette("european_roulette", RouletteRules.european());
        roulette("american_roulette", RouletteRules.american());
        audit("coin_flip", "fixed_face", new Theoretical(1, CoinFlipRound.WIN_GROSS_PERMILLE / 2_000.0),
                (rng, i) -> new CoinFlipRound().flip(CoinFlipRound.Side.CROWN, rng).matched()
                        ? new Sample(2_000, CoinFlipRound.WIN_GROSS_PERMILLE) : identical(0));
        audit("fan_tan", "fixed_sector", new Theoretical(1, FanTanRound.WIN_GROSS_PERMILLE / 4_000.0),
                (rng, i) -> new FanTanRound().resolve(Map.of(A, 4), rng).outcomes().get(A).matched()
                        ? new Sample(4_000, FanTanRound.WIN_GROSS_PERMILLE) : identical(0));
        boule("straight", BOULE_NUMBER, 9_000, 1);
        boule("outside", BOULE_OUTSIDE, 2_000, 4);
        andarBahar(true);
        andarBahar(false);
        audit("chuck_a_luck", "fixed_face", same(199.0 / 216), (rng, i) -> {
            int matches = new ChuckALuckRound().roll(Map.of(A, 1), rng).outcomes().get(A).matches();
            return identical(matches == 0 ? 0 : (matches + 1) * 1_000);
        });
        audit("hilo", "likeliest_direction_one_success", same(hiLoTheory()), CasinoReturnLab::hiLo);
        audit("red_dog", "base_before_raise_when_favorable_after", redDogTheory(), CasinoReturnLab::redDog);
        audit("mines", "five_hazards_three_safe_picks", same(minesTheory()), CasinoReturnLab::mines);
        audit("limbo", "target_2x", same(LimboRound.winningDraws(LIMBO_TARGET)
                * LimboRound.grossPermille(LIMBO_TARGET) / 10_000_000.0), (rng, i) ->
                identical(new LimboRound().launch(LIMBO_TARGET, rng).hit() ? LimboRound.grossPermille(LIMBO_TARGET) : 0));
        audit("crash", "stop_tick_52", same(CrashRound.survivingRolls(CASH_OUT_TICK)
                        * CrashRound.grossPermilleAtElapsed(CASH_OUT_TICK) / 1_000_000.0),
                (rng, i) -> identical(new CrashRound(List.of(A), 0, rng).manualStop(A, CASH_OUT_TICK)
                        ? CrashRound.grossPermilleAtElapsed(CASH_OUT_TICK) : 0));
        audit("poker", "heads_up_both_call_or_check_wrt_total_buy_in", new Theoretical(1, 1999.0 / 2000),
                CasinoReturnLab::holdem);
        audit("omaha", "heads_up_both_call_or_check_wrt_total_buy_in", new Theoretical(1, 1998.0 / 2000),
                CasinoReturnLab::omaha);
        // Appendix 9 reports the composition-dependent reference per opening stake.
        audit("blackjack", "fresh_shoe_basic_decisions_wrt_opening_stake", same(1 - 0.004026), CasinoReturnLab::blackjack);
        var studTheory = StudExpectedReturn.compute();
        audit("stud", "always_play_before_pair_or_better_after",
                new Theoretical(studTheory.before(), studTheory.after()), CasinoReturnLab::stud);
    }

    private void audit(String game, String policy, Theoretical theory, Trials trials) {
        long trialSeed = seed + gameSeed++;
        RngService rng = new SplittableRandom(trialSeed)::nextInt;
        Moments before = new Moments();
        Moments after = new Moments();
        for (int i = 0; i < rounds; i++) {
            Sample sample = trials.run(rng, i);
            before.add(sample.beforeStake(), sample.beforeGross());
            after.add(sample.afterStake(), sample.afterGross());
        }
        System.out.printf(Locale.ROOT, "%s,%s,%d,%d,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f%n",
                game, policy, rounds, trialSeed, 100 * theory.before(), 100 * before.rtp(),
                100 * before.confidenceHalfWidth(rounds), 100 * theory.after(), 100 * after.rtp(),
                100 * after.confidenceHalfWidth(rounds), 100 * (1 - theory.after()), after.netDeviation(rounds));
        if (theory.after() >= 1 || !Double.isFinite(after.rtp())) {
            throw new AssertionError("Missing positive theoretical house edge: " + game + " " + policy);
        }
    }

    private void roulette(String id, RouletteRules rules) {
        Bet red = Bet.outside(OutsideBet.RED);
        audit(id, "red", same(36.0 / rules.pocketCount()), (rng, i) -> {
            RouletteGame roulette = new RouletteGame(rng, rules);
            return identical(roulette.payout(red, WAGER, roulette.spin()).intValueExact());
        });
    }

    private void boule(String policy, BouleRound.Zone zone, int oldGross, int pockets) {
        audit("boule", policy, new Theoretical(pockets * oldGross / 9_000.0, pockets * zone.grossPermille() / 9_000.0),
                (rng, i) -> new BouleRound().spin(Map.of(A, zone), rng).outcomes().get(A).matched()
                        ? new Sample(oldGross, zone.grossPermille()) : identical(0));
    }

    private void andarBahar(boolean first) {
        double hit = (first ? 10_725 : 10_100) / 20_825.0;
        int gross = AndarBaharRound.winningGrossPermille(first);
        audit("andar_bahar", first ? "first_tray" : "second_tray", new Theoretical(1.9 * hit, gross / 1_000.0 * hit),
                (rng, i) -> {
                    AndarBaharRound round = new AndarBaharRound(rng);
                    round.revealAll();
                    return (round.startingSide() == round.matchedSide()) == first
                            ? new Sample(1_900, gross) : identical(0);
                });
    }

    private static double hiLoTheory() {
        double total = 0;
        for (int rank = 2; rank <= 14; rank++) {
            int winning = 4 * Math.max(14 - rank, rank - 2);
            int permille = (48_000 / winning) * 97 / 100;
            total += permille * winning / 48_000.0;
        }
        return total / 13;
    }

    private static Sample hiLo(RngService rng, int index) {
        HiLoRound round = new HiLoRound(rng);
        var odds = round.nextOdds();
        var direction = odds.higher() >= odds.lower() ? HiLoRound.DirectionGuess.HIGHER : HiLoRound.DirectionGuess.LOWER;
        while (round.guess(direction) == HiLoRound.StepOutcome.TIE) {
            // Equal ranks leave the preferred direction unchanged.
        }
        return identical(round.grossPermille());
    }

    private static Theoretical redDogTheory() {
        // Equal ranks: 13 choices × 4 × 3 ordered suits. Two of the 50 remaining cards make a triple.
        double pairs = 156.0 / (52 * 51);
        double beforeGross = pairs * (48 + 2 * 2) / 50;
        double afterGross = pairs * (48 + 2 * 12) / 50;
        double afterStake = 1;
        for (int gap = 0; gap <= 11; gap++) {
            double opening = (12 - gap) * 32.0 / (52 * 51);
            double hit = 4 * gap / 50.0;
            int gross = switch (gap) {
                case 1 -> 6;
                case 2 -> 5;
                case 3 -> 3;
                default -> 2;
            };
            beforeGross += opening * (gap == 0 ? 1 : hit * (12_125 / gap) / 1_000);
            double afterReturn = gap == 0 ? 1 : hit * gross;
            boolean raise = afterReturn > 1;
            afterGross += opening * afterReturn * (raise ? 2 : 1);
            afterStake += raise ? opening : 0;
        }
        return new Theoretical(beforeGross, afterGross / afterStake);
    }

    private static void verifyCashOutBounds() {
        for (int target = LimboRound.MIN_TARGET_BASIS; target <= LimboRound.MAX_TARGET_BASIS; target++) {
            if ((long) LimboRound.winningDraws(target) * LimboRound.grossPermille(target) > 9_700_000) {
                throw new AssertionError("Limbo target exceeds its published RTP bound");
            }
        }
        for (int tick = 0; tick <= CrashRound.MAX_CRASH_TICKS; tick++) {
            if ((long) CrashRound.survivingRolls(tick) * CrashRound.grossPermilleAtElapsed(tick) > 970_000) {
                throw new AssertionError("Crash tick exceeds its published RTP bound");
            }
        }
        for (int mines = MinesRound.MIN_HAZARDS; mines <= MinesRound.MAX_HAZARDS; mines++) {
            double survival = 1;
            for (int depth = 1; depth <= MinesRound.CELL_COUNT - mines; depth++) {
                survival *= (MinesRound.CELL_COUNT + 1.0 - mines - depth) / (MinesRound.CELL_COUNT + 1 - depth);
                if (survival * MinesRound.grossPermille(mines, depth) > 970.0000001) {
                    throw new AssertionError("Mines cash-out exceeds its published RTP bound");
                }
            }
        }
    }

    private static Sample redDog(RngService rng, int index) {
        RedDogRound round = new RedDogRound(rng);
        boolean raise = !round.isPair() && round.spread() >= 7;
        if (!round.finished()) {
            round.drawThird();
        }
        int before = switch (round.outcome()) {
            case CONSECUTIVE_PUSH, PAIR_PUSH -> 1_000;
            case PAIR_TRIPLE -> 2_000;
            case IN_SPREAD -> 12_125 / round.spread();
            case OUT_OF_SPREAD, PASSED -> 0;
        };
        int after = round.grossPermille(raise) - (raise ? 0 : STAKE);
        return new Sample(STAKE, before, raise ? 2 * STAKE : STAKE, after);
    }

    private static Sample stud(RngService rng, int index) {
        StudRound round = new StudRound(List.of(A), rng);
        var hand = PokerHandRank.bestOf(round.visibleHandFor(A));
        boolean raise = hand.category() != PokerHandRank.Category.HIGH_CARD;
        round.decide(A, StudRound.Decision.PLAY);
        var settlement = round.settlements().get(A);
        int before = switch (settlement.outcome()) {
            case PUSH, DEALER_NO_QUALIFY -> 1_000;
            case WIN -> 2_000;
            case LOSS, FOLDED -> 0;
        };
        int after = raise ? StudRound.grossPermille(settlement) : 0;
        return new Sample(STAKE, before, raise ? 3 * STAKE : STAKE, after);
    }

    private static Sample mines(RngService rng, int index) {
        MinesRound round = new MinesRound(MINES_COUNT, rng);
        for (int tile = 0; tile < SAFE_PICKS; tile++) {
            if (round.reveal(tile) == MinesRound.Outcome.HAZARD) {
                return identical(0);
            }
        }
        return identical(MinesRound.grossPermille(MINES_COUNT, SAFE_PICKS));
    }

    private static double minesTheory() {
        double safe = 1;
        for (int i = 0; i < SAFE_PICKS; i++) {
            safe *= (25.0 - MINES_COUNT - i) / (25 - i);
        }
        return safe * MinesRound.grossPermille(MINES_COUNT, SAFE_PICKS) / 1_000;
    }

    private static Sample holdem(RngService rng, int index) {
        HoldemRound round = new HoldemRound(HoldemRound.Rules.defaults(), HOLD_EM_SEATS, index % 2, rng, true);
        while (!round.finished()) {
            UUID actor = round.currentPlayer();
            var move = round.actions(actor).contains(HoldemRound.Action.CHECK)
                    ? HoldemRound.Action.CHECK : HoldemRound.Action.CALL;
            round.act(actor, move, null);
        }
        int returns = round.payouts().values().stream().mapToInt(BigInteger::intValueExact).sum();
        if (returns + round.rakeCollected().intValueExact() != 2 * STAKE) {
            throw new AssertionError("Hold'em settlement does not conserve funds");
        }
        return new Sample(2 * STAKE, 2 * STAKE, 2 * STAKE, returns);
    }

    private static Sample omaha(RngService rng, int index) {
        OmahaRound round = new OmahaRound(HEADS_UP, index % 2, rng, true);
        while (!round.finished()) {
            UUID actor = round.currentPlayer();
            var move = round.legalActions(actor).contains(OmahaRound.Action.CHECK)
                    ? OmahaRound.Action.CHECK : OmahaRound.Action.CALL;
            round.act(actor, move, null);
        }
        int returns = round.finalStacks().values().stream().mapToInt(Integer::intValue).sum();
        if (returns + round.rakeCollected() != 2 * STAKE) {
            throw new AssertionError("Omaha settlement does not conserve funds");
        }
        return new Sample(2 * STAKE, 2 * STAKE, 2 * STAKE, returns);
    }

    private static Sample blackjack(RngService rng, int index) {
        BlackjackRound round = new BlackjackRound(BlackjackRound.Rules.defaults(), Map.of(A, WAGER), rng);
        int stake = STAKE;
        while (!round.finished()) {
            var view = round.view(A);
            int up = view.dealerCards().getFirst().rank().blackjackValue();
            var player = view.players().getFirst();
            var hand = player.hands().get(player.activeHand());
            var action = blackjackDecision(up, hand, view.actions());
            stake += round.requiredAdditionalWager(A, action).intValueExact();
            round.act(A, action);
        }
        int gross = round.payouts().get(A).intValueExact();
        return identical(gross - (stake - STAKE));
    }

    private static BlackjackRound.Action blackjackDecision(int up, BlackjackRound.HandView hand,
                                                            Set<BlackjackRound.Action> choices) {
        if (choices.contains(BlackjackRound.Action.SPLIT)) {
            Card.Rank rank = hand.cards().getFirst().rank();
            boolean split = switch (rank) {
                case ACE, EIGHT -> true;
                case TWO, THREE, SEVEN -> up >= 2 && up <= 7;
                case FOUR -> up == 5 || up == 6;
                case SIX -> up >= 2 && up <= 6;
                case NINE -> up >= 2 && up <= 9 && up != 7;
                default -> false;
            };
            if (split) {
                return BlackjackRound.Action.SPLIT;
            }
        }
        int total = hand.total();
        boolean doubleDown;
        boolean stand;
        if (hand.soft()) {
            doubleDown = switch (total) {
                case 13, 14 -> up == 5 || up == 6;
                case 15, 16 -> up >= 4 && up <= 6;
                case 17, 18 -> up >= 3 && up <= 6;
                default -> false;
            };
            stand = total >= 19 || total == 18 && up >= 2 && up <= 8;
        } else {
            doubleDown = total == 9 && up >= 3 && up <= 6 || total == 10 && up >= 2 && up <= 9
                    || total == 11 && up != 1;
            stand = total >= 17 || total >= 13 && up >= 2 && up <= 6 || total == 12 && up >= 4 && up <= 6;
        }
        if (doubleDown && choices.contains(BlackjackRound.Action.DOUBLE)) {
            return BlackjackRound.Action.DOUBLE;
        }
        return stand ? BlackjackRound.Action.STAND : BlackjackRound.Action.HIT;
    }

    private static Theoretical same(double value) {
        return new Theoretical(value, value);
    }

    private static Sample identical(int gross) {
        return new Sample(gross, gross);
    }

}
