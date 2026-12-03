package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.cards.ScriptedDeck;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.mc.net.TableControl;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.Cards;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TableSnapshotBuilderTest {
    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);
    private static final UUID SPECTATOR = new UUID(0, 99);

    @Test
    void blackjackProjectionHidesDealerHoleCardUntilFinish() {
        BlackjackRound round = new BlackjackRound(
                new BlackjackRound.Rules(1, 7, false, 3, 2, true, 4, true, true),
                Map.of(ALICE, BigInteger.TEN),
                ScriptedDeck.draws("9C", "AC", "8D", "5D", "TC")
        );
        List<TableText> lines = new ArrayList<>();
        List<TableControl> controls = new ArrayList<>();
        Cards playing = TableSnapshotBuilder.projectBlackjack(round, ALICE, id -> "Alice", lines, controls, true);

        assertTrue(playing.hiddenDealerCard());
        assertEquals(1, playing.shared().size());
        assertEquals(2, playing.own().size());
        assertTrue(lines.stream().anyMatch(l -> l.key().equals("casino.cobbleroyale.blackjack.dealer_score")
                && l.args().equals(List.of("11 + ?"))));

        round.act(ALICE, BlackjackRound.Action.STAND);
        lines.clear();
        controls.clear();
        Cards finished = TableSnapshotBuilder.projectBlackjack(round, ALICE, id -> "Alice", lines, controls, false);
        assertFalse(finished.hiddenDealerCard());
        assertTrue(finished.shared().size() >= 2);
    }

    @Test
    void pokerProjectionEnforcesStrictCardPrivacyAndEmitsHistoryOnce() {
        HoldemRound round = new HoldemRound(
                HoldemRound.Rules.defaults(),
                List.of(new HoldemRound.Seat(ALICE, BigInteger.valueOf(100)),
                        new HoldemRound.Seat(BOB, BigInteger.valueOf(100))),
                0,
                ScriptedDeck.draws("AS", "KH", "AD", "KD", "2C", "3D", "4H", "5S", "6C", "7D", "8H", "9S")
        );
        List<TableText> log = List.of(TableSnapshotBuilder.text("poker.ai_call", "CobbleBot"));

        List<TableText> aliceLines = new ArrayList<>();
        Cards aliceCards = TableSnapshotBuilder.projectPoker(round, ALICE, id -> id.equals(ALICE) ? "Alice" : "Bob",
                log, aliceLines, new ArrayList<>(), true);
        assertEquals(2, aliceCards.own().size());
        assertEquals(1L, aliceLines.stream().filter(l -> l.key().equals("casino.cobbleroyale.poker.cards")).count());
        assertEquals(1L, aliceLines.stream().filter(l -> l.key().equals("casino.cobbleroyale.poker.ai_call")).count());

        List<TableText> spectatorLines = new ArrayList<>();
        Cards spectatorCards = TableSnapshotBuilder.projectPoker(round, SPECTATOR, id -> id.equals(ALICE) ? "Alice" : "Bob",
                log, spectatorLines, new ArrayList<>(), false);
        assertTrue(spectatorCards.own().isEmpty());
        assertEquals(0L, spectatorLines.stream().filter(l -> l.key().equals("casino.cobbleroyale.poker.cards")).count());
    }
}
