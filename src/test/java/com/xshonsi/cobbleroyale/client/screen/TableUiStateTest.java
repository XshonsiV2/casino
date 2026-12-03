package com.xshonsi.cobbleroyale.client.screen;

import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TableUiStateTest {
    @Test
    void parsesBalanceWagerRangePracticeModeAndBlackjackScores() {
        TableSnapshot snapshot = new TableSnapshot(
                BlockPos.ZERO,
                42L,
                "blackjack",
                true,
                List.of(
                        new TableText("casino.cobbleroyale.practice.active"),
                        new TableText("casino.cobbleroyale.balance", "1250000"),
                        new TableText("casino.cobbleroyale.wager.range", "10", "10000000"),
                        new TableText("casino.cobbleroyale.blackjack.dealer_score", "10 + ?"),
                        new TableText("casino.cobbleroyale.blackjack.own_score", "7/17")
                ),
                List.of()
        );
        TableUiState state = new TableUiState();
        state.update(snapshot, GameKind.BLACKJACK, Locale.US, "Steve");

        assertTrue(state.practiceMode());
        assertEquals("1.3M", state.balance());
        assertEquals("1,250,000", state.balanceExact());
        assertEquals(BigInteger.TEN, state.minWagerBound());
        assertEquals(BigInteger.valueOf(10_000_000L), state.maxWagerBound());
        assertEquals("10 + ?", state.dealerScore());
        assertEquals("7/17", state.ownScore());
    }

    @Test
    void classifiesBlackjackWinPushPartialReturnAndLossAccurately() {
        TableUiState state = new TableUiState();

        // Win: bet 100, payout 250 (natural blackjack 3:2)
        state.update(bjResultSnapshot("100", "250"), GameKind.BLACKJACK, Locale.US, "Steve");
        assertEquals(TableUiState.BlackjackOutcome.WIN, state.blackjackOutcome());
        assertTrue(state.blackjackBannerWin());

        // Push (tie): bet 100, payout 100
        state.update(bjResultSnapshot("100", "100"), GameKind.BLACKJACK, Locale.US, "Steve");
        assertEquals(TableUiState.BlackjackOutcome.PUSH, state.blackjackOutcome());
        assertFalse(state.blackjackBannerWin());

        // Split partial return: bet 200 across 2 hands, payout 100
        state.update(bjResultSnapshot("200", "100"), GameKind.BLACKJACK, Locale.US, "Steve");
        assertEquals(TableUiState.BlackjackOutcome.RETURN, state.blackjackOutcome());
        assertFalse(state.blackjackBannerWin());

        // Loss: bet 100, payout 0
        state.update(bjResultSnapshot("100", "0"), GameKind.BLACKJACK, Locale.US, "Steve");
        assertEquals(TableUiState.BlackjackOutcome.LOSE, state.blackjackOutcome());
        assertFalse(state.blackjackBannerWin());
    }

    private static TableSnapshot bjResultSnapshot(String wager, String payout) {
        return new TableSnapshot(
                BlockPos.ZERO,
                99L,
                "blackjack",
                false,
                List.of(
                        new TableText("casino.cobbleroyale.wager.total", wager),
                        new TableText("casino.cobbleroyale.result.payout", payout)
                ),
                List.of()
        );
    }
}
