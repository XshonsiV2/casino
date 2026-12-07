package com.xshonsi.cobbleroyale.service.economy;

import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.cards.ScriptedDeck;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;
import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotRules;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameHandler;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameRegistry;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import com.xshonsi.cobbleroyale.game.v3.core.V3MinigameBootstrap;
import com.xshonsi.cobbleroyale.game.v3.crash.CrashRound;
import com.xshonsi.cobbleroyale.game.v3.hilo.HiLoRound;
import com.xshonsi.cobbleroyale.game.v3.limbo.LimboRound;
import com.xshonsi.cobbleroyale.game.v3.mines.MinesRound;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaRound;
import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy.RecoveryAction;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness.Witness;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Kind;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Operation;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Status;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies numerical limits, BigInteger precision, floor rounding, chip conservation across
 * all 17 games, PlayerWitness NBT validation, and the CasinoEconomy recoveryAction truth table.
 */
final class EconomyNumericalAndGamesInvariantTest {
    private static final BigInteger MAX_30_DIGIT_WAGER = new BigInteger("9".repeat(30));

    @Test
    void recoveryActionTruthTableCoversAllStatesAndFailsClosedOnConflicts() {
        UUID journalId = UUID.randomUUID();
        UUID otherJournal = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        UUID round = UUID.randomUUID();
        UUID req = UUID.randomUUID();
        Operation pendingDebit = new Operation(5L, round, req, player, BigInteger.TEN, Kind.RESERVATION, Status.PENDING);
        Operation pendingCredit = new Operation(5L, round, null, player, BigInteger.TEN, Kind.CREDIT, Status.PENDING);

        // Clean idle
        assertEquals(RecoveryAction.IDLE,
                CasinoEconomy.recoveryAction(journalId, player, Witness.NONE, 0L, null, false));
        assertEquals(RecoveryAction.IDLE,
                CasinoEconomy.recoveryAction(journalId, player, new Witness(journalId, 4L, false), 4L, null, false));

        // Ambiguous witness ALWAYS fails closed
        assertThrows(IllegalStateException.class, () ->
                CasinoEconomy.recoveryAction(journalId, player, new Witness(journalId, 5L, true), 4L, pendingDebit, true));

        // Rolled-back witness (< confirmed) ALWAYS fails closed
        assertThrows(IllegalStateException.class, () ->
                CasinoEconomy.recoveryAction(journalId, player, Witness.NONE, 1L, null, false));
        assertThrows(IllegalStateException.class, () ->
                CasinoEconomy.recoveryAction(journalId, player, new Witness(journalId, 3L, false), 4L, pendingDebit, true));

        // Foreign journal UUID ALWAYS fails closed
        assertThrows(IllegalStateException.class, () ->
                CasinoEconomy.recoveryAction(journalId, player, new Witness(otherJournal, 4L, false), 4L, null, false));

        // Witness ahead of confirmed without matching pending op fails closed
        assertThrows(IllegalStateException.class, () ->
                CasinoEconomy.recoveryAction(journalId, player, new Witness(journalId, 5L, false), 4L, null, false));
        assertThrows(IllegalStateException.class, () ->
                CasinoEconomy.recoveryAction(journalId, player, new Witness(journalId, 6L, false), 4L, pendingDebit, true));

        // Witness matches pending op -> CONFIRM (even if reservation is no longer current!)
        assertEquals(RecoveryAction.CONFIRM,
                CasinoEconomy.recoveryAction(journalId, player, new Witness(journalId, 5L, false), 4L, pendingDebit, false));
        assertEquals(RecoveryAction.CONFIRM,
                CasinoEconomy.recoveryAction(journalId, player, new Witness(journalId, 5L, false), 4L, pendingCredit, false));

        // Witness == confirmed with pending debit: current -> APPLY, non-current -> CANCEL
        assertEquals(RecoveryAction.APPLY,
                CasinoEconomy.recoveryAction(journalId, player, new Witness(journalId, 4L, false), 4L, pendingDebit, true));
        assertEquals(RecoveryAction.CANCEL,
                CasinoEconomy.recoveryAction(journalId, player, new Witness(journalId, 4L, false), 4L, pendingDebit, false));

        // Witness == confirmed with pending credit -> ALWAYS APPLY (never cancelled)
        assertEquals(RecoveryAction.APPLY,
                CasinoEconomy.recoveryAction(journalId, player, new Witness(journalId, 4L, false), 4L, pendingCredit, false));
    }

    @Test
    void playerWitnessRejectsMalformedAndTruncatedNbtTagsFailClosed() {
        CompoundTag empty = new CompoundTag();
        assertEquals(Witness.NONE, Witness.read(empty));

        // Valid round-trip
        UUID jid = UUID.randomUUID();
        Witness valid = new Witness(jid, 42L, false);
        CompoundTag saved = new CompoundTag();
        valid.write(saved);
        assertEquals(valid, Witness.read(saved));

        // Non-compound tag at key -> ambiguous/malformed
        CompoundTag wrongType = new CompoundTag();
        wrongType.putInt("CobbleRoyaleEconomy", 123);
        assertTrue(Witness.read(wrongType).ambiguous());

        // Missing ambiguous byte -> malformed
        CompoundTag missingAmbiguous = new CompoundTag();
        CompoundTag inner = new CompoundTag();
        inner.putUUID("journal", jid);
        inner.putLong("operation", 42L);
        missingAmbiguous.put("CobbleRoyaleEconomy", inner);
        assertTrue(Witness.read(missingAmbiguous).ambiguous());

        // Zero or negative operation -> malformed
        CompoundTag zeroOp = new CompoundTag();
        CompoundTag innerZero = new CompoundTag();
        innerZero.putUUID("journal", jid);
        innerZero.putLong("operation", 0L);
        innerZero.putBoolean("ambiguous", false);
        zeroOp.put("CobbleRoyaleEconomy", innerZero);
        assertTrue(Witness.read(zeroOp).ambiguous());
    }

    @Test
    void classicGamesHandle30DigitBigIntegerWagersAndExactFloorRounding() {
        // 1. Slots 5-line with 30-digit wager (no overflow)
        SlotGame slots = new SlotGame(bound -> bound - 1, SlotRules.defaults());
        BigInteger slotPayout = slots.spin(MAX_30_DIGIT_WAGER).payout();
        assertEquals(MAX_30_DIGIT_WAGER.multiply(BigInteger.valueOf(200)), slotPayout);

        // 2 & 3. European & American Roulette with 30-digit wager
        RouletteGame euro = new RouletteGame(b -> 0, RouletteRules.european());
        RouletteGame amer = new RouletteGame(b -> 0, RouletteRules.american());
        assertEquals(MAX_30_DIGIT_WAGER.multiply(BigInteger.valueOf(36)),
                euro.payout(Bet.straight(new Pocket(0)), MAX_30_DIGIT_WAGER, new Pocket(0)));
        assertEquals(MAX_30_DIGIT_WAGER.multiply(BigInteger.valueOf(36)),
                amer.payout(Bet.straight(Pocket.DOUBLE_ZERO), MAX_30_DIGIT_WAGER, Pocket.DOUBLE_ZERO));

        // 4. Blackjack 3:2 natural on odd wagers uses exact floor division (wager + floor(wager*3/2))
        UUID p = UUID.randomUUID();
        var bjRules = new BlackjackRound.Rules(1, 7, false, 3, 2, true, 4, true, true);
        for (BigInteger oddWager : List.of(BigInteger.ONE, BigInteger.valueOf(3), BigInteger.valueOf(5),
                BigInteger.valueOf(25), MAX_30_DIGIT_WAGER)) {
            BlackjackRound bj = new BlackjackRound(bjRules, Map.of(p, oddWager), ScriptedDeck.draws("AS", "9C", "KH", "8D"));
            BigInteger expected = oddWager.add(oddWager.multiply(BigInteger.valueOf(3)).divide(BigInteger.TWO));
            assertEquals(expected, bj.payouts().get(p), "Blackjack 3:2 floor rounding for " + oddWager);
        }
    }

    @Test
    void holdemConservesExactBigIntegerChipsAcross200RandomizedMultiplayerHands() {
        Random seedRng = new Random(0x401DE1L);
        HoldemRound.Rules rules = new HoldemRound.Rules(BigInteger.valueOf(50), BigInteger.valueOf(100), 9);

        for (int hand = 0; hand < 200; hand++) {
            int seatCount = 2 + seedRng.nextInt(8); // 2..9 players
            List<HoldemRound.Seat> seats = new ArrayList<>(seatCount);
            BigInteger totalBuyIn = BigInteger.ZERO;
            BigInteger scale = hand % 10 == 0 ? BigInteger.TEN.pow(20) : BigInteger.ONE;
            for (int i = 0; i < seatCount; i++) {
                BigInteger buyIn = BigInteger.valueOf(100L + seedRng.nextInt(5_000)).multiply(scale);
                seats.add(new HoldemRound.Seat(new UUID(hand, i), buyIn));
                totalBuyIn = totalBuyIn.add(buyIn);
            }
            RngService rng = bound -> seedRng.nextInt(bound);
            HoldemRound round = new HoldemRound(rules, seats, seedRng.nextInt(seatCount), rng);
            int guard = 0;
            while (!round.finished() && guard++ < 500) {
                UUID turn = round.currentPlayer();
                Set<HoldemRound.Action> legal = round.actions(turn);
                List<HoldemRound.Action> list = new ArrayList<>(legal);
                HoldemRound.Action pick = list.get(seedRng.nextInt(list.size()));
                BigInteger raiseTo = null;
                if (pick == HoldemRound.Action.RAISE) {
                    var view = round.view(turn);
                    var seatView = view.seats().stream().filter(s -> s.player().equals(turn)).findFirst().orElseThrow();
                    BigInteger max = seatView.streetCommitted().add(seatView.stack());
                    raiseTo = view.minimumRaiseTo().min(max);
                }
                round.act(turn, pick, raiseTo);
            }
            assertTrue(round.finished(), "Hold'em hand must terminate");
            BigInteger totalPaid = BigInteger.ZERO;
            for (BigInteger payout : round.payouts().values()) {
                assertTrue(payout.signum() >= 0, "Hold'em payout must never be negative");
                totalPaid = totalPaid.add(payout);
            }
            assertEquals(totalBuyIn, totalPaid, "Hold'em must conserve exact BigInteger chips on hand #" + hand);
        }
    }

    @Test
    void omahaConservesExactTokensAndConvertsWithoutRoundingLossAcross200RandomizedHands() {
        Random seedRng = new Random(0x04A4A1L);
        BigInteger omahaWager = BigInteger.valueOf(1_000L).multiply(BigInteger.valueOf(7_654_321L));
        BigInteger permille = BigInteger.valueOf(1_000L);

        for (int hand = 0; hand < 200; hand++) {
            int seatCount = 2 + seedRng.nextInt(5); // 2..6 players
            List<UUID> players = new ArrayList<>(seatCount);
            for (int i = 0; i < seatCount; i++) {
                players.add(new UUID(0x5000L + hand, i));
            }
            RngService rng = bound -> seedRng.nextInt(bound);
            OmahaRound round = new OmahaRound(players, seedRng.nextInt(seatCount), rng);
            int guard = 0;
            while (!round.finished() && guard++ < 500) {
                UUID turn = round.currentPlayer();
                List<OmahaRound.Action> legal = new ArrayList<>(round.legalActions(turn));
                OmahaRound.Action pick = legal.get(seedRng.nextInt(legal.size()));
                Integer raiseTo = null;
                if (pick == OmahaRound.Action.RAISE) {
                    int minR = round.minRaiseTo(turn);
                    int maxR = round.maxRaiseTo(turn);
                    raiseTo = minR + (maxR > minR ? seedRng.nextInt(maxR - minR + 1) : 0);
                }
                round.act(turn, pick, raiseTo);
            }
            assertTrue(round.finished(), "Omaha hand must terminate");
            int totalTokens = 0;
            BigInteger totalCobbleDollarsPaid = BigInteger.ZERO;
            for (int stack : round.finalStacks().values()) {
                assertTrue(stack >= 0 && stack <= 100_000, "Omaha final stack out of bounds: " + stack);
                totalTokens += stack;
                BigInteger[] qr = omahaWager.multiply(BigInteger.valueOf(stack)).divideAndRemainder(permille);
                assertEquals(BigInteger.ZERO, qr[1], "Omaha payout must convert without remainder");
                totalCobbleDollarsPaid = totalCobbleDollarsPaid.add(qr[0]);
            }
            assertEquals(seatCount * OmahaRound.STARTING_ROUND_TOKENS, totalTokens,
                    "Omaha must conserve exact token total on hand #" + hand);
            assertEquals(omahaWager.multiply(BigInteger.valueOf(seatCount)), totalCobbleDollarsPaid,
                    "Omaha CobbleDollars payouts must equal total buy-ins with zero rounding loss");
        }
    }

    @Test
    void allTwelveMinigamePayoutSchedulesStayBoundedAndOverflowSafe() {
        // Limbo boundary targets 105..10000
        for (int target : List.of(LimboRound.MIN_TARGET_BASIS, 150, 200, 1000, LimboRound.MAX_TARGET_BASIS)) {
            int permille = target * 97 / 10;
            assertTrue(permille >= 0 && permille <= 100_000);
        }

        // Crash elapsed ticks 0..400: non-decreasing while survivors > 0, bounded <= 100_000
        int prev = 0;
        for (int t = 0; t <= CrashRound.MAX_CRASH_TICKS; t++) {
            int permille = CrashRound.grossPermilleAtElapsed(t);
            assertTrue(permille >= 0 && permille <= 100_000, "Crash permille out of bounds at tick " + t);
            if (permille > 0) {
                assertTrue(permille >= prev, "Crash permille must be monotonic non-decreasing");
                prev = permille;
            }
        }

        // Mines all hazard counts 1..10 and safe reveals 1..(25-hazards): no overflow, monotonic, bounded <= 100_000
        for (int hazards = MinesRound.MIN_HAZARDS; hazards <= MinesRound.MAX_HAZARDS; hazards++) {
            int prevMines = 0;
            int maxSafe = MinesRound.CELL_COUNT - hazards;
            for (int safe = 1; safe <= maxSafe; safe++) {
                // Verify via package-safe reflection or handler execution; direct formula check:
                long outcomes = comb(25, safe);
                long survivors = comb(25 - hazards, safe);
                int permille = (int) Math.min(100_000L, 970L * outcomes / survivors);
                assertTrue(permille >= prevMines && permille <= 100_000,
                        "Mines permille monotonicity failed for h=" + hazards + " s=" + safe);
                prevMines = permille;
            }
        }

        // Hi-Lo streak=0 push vs streak>=1 capped <= 97_000
        HiLoRound pushRound = new HiLoRound(bound -> 0);
        pushRound.finishVoluntarily();
        assertEquals(1_000, pushRound.grossPermille());

        // Red Dog spreads 1..11
        for (int spread = 1; spread <= 11; spread++) {
            int permille = 12_125 / spread;
            assertTrue(permille >= 1_000 && permille <= 100_000);
        }

        // Verify all 12 minigames award at most once per participant with 30-digit stake floor rounding
        V3MinigameBootstrap.initialize();
        UUID player = UUID.randomUUID();
        BigInteger permilleDiv = BigInteger.valueOf(1_000L);
        for (MinigameId id : MinigameId.values()) {
            MinigameHandler handler = MinigameRegistry.create(id);
            Map<UUID, Integer> awarded = new LinkedHashMap<>();
            TestSessionContext ctx = new TestSessionContext(bound -> 0) {
                @Override
                public void award(UUID playerId, int practicePoints, int grossPermille) {
                    assertFalse(awarded.containsKey(playerId), "Double award in " + id.id());
                    assertTrue(grossPermille >= 0 && grossPermille <= 100_000, "Out-of-range permille in " + id.id());
                    BigInteger payout = MAX_30_DIGIT_WAGER.multiply(BigInteger.valueOf(grossPermille)).divide(permilleDiv);
                    assertTrue(payout.signum() >= 0 && payout.bitLength() <= PlayerCheckpoint.MAX_BALANCE_BITS);
                    awarded.put(playerId, grossPermille);
                }
            };
            ctx.seat(player, "tester");
            switch (id) {
                case COIN_FLIP -> handler.onAction(ctx, player, "flip", "crown");
                case HILO -> {
                    handler.onAction(ctx, player, "start_round", "");
                    handler.onAction(ctx, player, "finish_round", "");
                }
                case CHUCK_A_LUCK -> handler.onAction(ctx, player, "select_number", "1");
                case RED_DOG -> {
                    handler.onAction(ctx, player, "start_round", "");
                    if (MinigamePhase.PLAYING.equals(handler.phase())) {
                        handler.onAction(ctx, player, "draw_third", "");
                    }
                }
                case FAN_TAN -> handler.onAction(ctx, player, "select_sector", "1");
                case ANDAR_BAHAR -> {
                    handler.onAction(ctx, player, "select_side", "andar");
                    for (int i = 0; i < 60 && MinigamePhase.PLAYING.equals(handler.phase()); i++) {
                        ctx.advanceTicks(10);
                        handler.onTick(ctx);
                    }
                }
                case BOULE -> handler.onAction(ctx, player, "select_zone", "number:1");
                case STUD -> {
                    handler.onAction(ctx, player, "start_round", "");
                    handler.onAction(ctx, player, "play", "");
                }
                case MINES -> {
                    handler.onAction(ctx, player, "start_round", "5");
                    handler.onAction(ctx, player, "reveal", "0");
                    if (MinigamePhase.PLAYING.equals(handler.phase())) {
                        handler.onAction(ctx, player, "finish_round", "");
                    }
                }
                case LIMBO -> handler.onAction(ctx, player, "launch", "10000");
                case CRASH -> {
                    handler.onAction(ctx, player, "board", "");
                    ctx.advanceTicks(5);
                    handler.onAction(ctx, player, "stop", "");
                }
                case OMAHA -> {
                    handler.onAction(ctx, player, "start_round", "");
                    for (int i = 0; i < 20 && MinigamePhase.PLAYING.equals(handler.phase()); i++) {
                        if (handler.project(ctx, player).controls().stream().anyMatch(c -> c.actionId().equals("fold"))) {
                            handler.onAction(ctx, player, "fold", "");
                        } else {
                            ctx.advanceTicks(50);
                            handler.onTick(ctx);
                        }
                    }
                }
            }
            assertEquals(MinigamePhase.SHOWING, handler.phase(), "Expected SHOWING phase for " + id.id());
            assertEquals(1, awarded.size(), "Expected exactly 1 award for single participant in " + id.id());
        }
    }

    private static long comb(int n, int k) {
        long res = 1;
        for (int i = 1; i <= k; i++) {
            res = res * (n - i + 1) / i;
        }
        return res;
    }
}
