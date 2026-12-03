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
}
