package com.xshonsi.cobbleroyale.config;

import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.cards.ScriptedDeck;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;
import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotRules;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigInteger;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MaxWagerIntegrationTest {
    private static final BigInteger MAX = BigInteger.valueOf(10_000_000L);
    private static final BigInteger OVER_MAX = MAX.add(BigInteger.ONE);

    @TempDir
    Path tempDir;

    @Test
    void enforcesExactMaximumAndRejectsMaximumPlusOne() {
        CasinoConfig config = CasinoConfig.defaults();
        assertTrue(MAX.compareTo(config.minimumWager()) >= 0 && MAX.compareTo(config.maximumWager()) <= 0);
        assertFalse(OVER_MAX.compareTo(config.maximumWager()) <= 0);
        assertTrue(MAX.compareTo(config.maximumRoundTotal()) <= 0);
        assertFalse(OVER_MAX.compareTo(config.maximumRoundTotal()) <= 0);
    }

    @Test
    void computesExactMaximumPayoutsAcrossAllGamesWithoutOverflow() {
        // Roulette straight: 36 * 10,000,000 = 360,000,000
        RouletteGame roulette = new RouletteGame(bound -> 0, RouletteRules.european());
        BigInteger roulettePayout = roulette.payout(Bet.straight(new Pocket(17)), MAX, new Pocket(17));
        assertEquals(BigInteger.valueOf(360_000_000L), roulettePayout);

        // Slots 5-line full STAR screen: 5 * 40 * 10,000,000 = 2,000,000,000
        SlotGame slots = new SlotGame(bound -> bound - 1, SlotRules.defaults());
        BigInteger slotPayout = slots.spin(MAX).payout();
        assertEquals(BigInteger.valueOf(2_000_000_000L), slotPayout);

        // Blackjack natural 3:2 on 10,000,000 = 25,000,000
        UUID p1 = UUID.randomUUID();
        var bjRules = new BlackjackRound.Rules(1, 7, false, 3, 2, true, 4, true, true);
        BlackjackRound bj = new BlackjackRound(bjRules, Map.of(p1, MAX), ScriptedDeck.draws("AS", "9C", "KH", "8D"));
        assertTrue(bj.finished());
        assertEquals(BigInteger.valueOf(25_000_000L), bj.payouts().get(p1));

        // Hold'em 9-player all-in pot = 90,000,000
        List<HoldemRound.Seat> seats = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            seats.add(new HoldemRound.Seat(UUID.randomUUID(), MAX));
        }
        HoldemRound holdem = new HoldemRound(HoldemRound.Rules.defaults(), seats, 0, bound -> 0);
        while (!holdem.finished()) {
            UUID turn = holdem.currentPlayer();
            var actions = holdem.actions(turn);
            if (actions.contains(HoldemRound.Action.ALL_IN)) {
                holdem.act(turn, HoldemRound.Action.ALL_IN, null);
            } else if (actions.contains(HoldemRound.Action.CALL)) {
                holdem.act(turn, HoldemRound.Action.CALL, null);
            } else {
                holdem.act(turn, HoldemRound.Action.CHECK, null);
            }
        }
        BigInteger totalPaid = holdem.payouts().values().stream().reduce(BigInteger.ZERO, BigInteger::add);
        assertEquals(BigInteger.valueOf(90_000_000L), totalPaid);
    }

    @Test
    void roundTripsMaximumPayoutThroughPacketJsonJournalAndNbt() throws Exception {
        BigInteger maxPayout = BigInteger.valueOf(360_000_000L);

        // Packet round-trip
        TableAction action = new TableAction(BlockPos.ZERO, 7, "bet", MAX.toString(), "");
        TableSnapshot snapshot = new TableSnapshot(BlockPos.ZERO, 7, "european_roulette", true,
                List.of(new TableText("casino.cobbleroyale.result.payout", maxPayout.toString())), List.of());
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            TableAction.CODEC.encode(buf, action);
            assertEquals(MAX, TableAction.CODEC.decode(buf).amountValue());
            TableSnapshot.CODEC.encode(buf, snapshot);
            assertEquals(maxPayout.toString(), TableSnapshot.CODEC.decode(buf).lines().getFirst().args().getFirst());
        } finally {
            buf.release();
        }

        // JSON config round-trip
        Path cfgPath = tempDir.resolve("config.json");
        CasinoConfig loaded = CasinoConfig.load(cfgPath);
        assertEquals(MAX, loaded.maximumWager());
        assertEquals(MAX, loaded.maximumRoundTotal());

        // Journal JSON frame round-trip
        Path journalPath = tempDir.resolve("economy.journal");
        UUID round = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        try (CasinoJournal journal = CasinoJournal.open(journalPath).join()) {
            var op = journal.prepareReservation(round, UUID.randomUUID(), player, MAX).join();
            journal.confirm(op.id()).join();
            journal.commitResult(round, "roulette:17", Map.of(player, maxPayout)).join();
            var stats = journal.statistics(player).join();
            assertEquals(MAX, stats.wagered());
            assertEquals(maxPayout, stats.paid());
        }
        try (CasinoJournal reopened = CasinoJournal.open(journalPath).join()) {
            var stats = reopened.statistics(player).join();
            assertEquals(MAX, stats.wagered());
            assertEquals(maxPayout, stats.paid());
        }

        // NBT string representation round-trip (CobbleDollars stores balances as decimal strings)
        CompoundTag tag = new CompoundTag();
        tag.putString("CobbleDollars", maxPayout.toString());
        assertEquals(maxPayout, new BigInteger(tag.getString("CobbleDollars")));
    }
}
