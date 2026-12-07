package com.xshonsi.cobbleroyale.client.render;

import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotPayline;
import com.xshonsi.cobbleroyale.game.slots.SlotResult;
import com.xshonsi.cobbleroyale.game.slots.SlotRules;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

final class ReelAnimationTest {
    @Test
    void animatedReelsStopAtEachServerSymbolInOrder() {
        int result = SlotSymbol.BERRY.ordinal() | SlotSymbol.STAR.ordinal() << 8
                | SlotSymbol.GREAT_BALL.ordinal() << 16;
        assertTrue(ReelAnimation.frame(0, 1, result, 0).rolling());
        assertFalse(ReelAnimation.frame(0, 1, result, .8F).rolling());
        assertTrue(ReelAnimation.frame(2, 1, result, .8F).rolling());
        assertEquals(SlotSymbol.BERRY.ordinal(), ReelAnimation.frame(0, 2, result, 1).symbol(0));
        assertEquals(SlotSymbol.STAR.ordinal(), ReelAnimation.frame(1, 2, result, 1).symbol(0));
        assertEquals(SlotSymbol.GREAT_BALL.ordinal(), ReelAnimation.frame(2, 2, result, 1).symbol(0));
        assertFalse(ReelAnimation.jackpot(result));
    }

    @Test
    void packed3x3GridExposesExactTopMiddleBottomSymbolsAndDiagonalJackpot() {
        int packed = SlotGame.packGrid(List.of(
                List.of(SlotSymbol.STAR, SlotSymbol.POKE_BALL, SlotSymbol.GREAT_BALL),
                List.of(SlotSymbol.BERRY, SlotSymbol.STAR, SlotSymbol.ULTRA_BALL),
                List.of(SlotSymbol.POKE_BALL, SlotSymbol.BERRY, SlotSymbol.STAR)
        ));
        assertTrue(ReelAnimation.jackpot(packed));
        var reel0 = ReelAnimation.frame(0, 2, packed, 1);
        assertEquals(SlotSymbol.STAR.ordinal(), reel0.symbol(-1));
        assertEquals(SlotSymbol.POKE_BALL.ordinal(), reel0.symbol(0));
        assertEquals(SlotSymbol.GREAT_BALL.ordinal(), reel0.symbol(1));
    }

    @Test
    void revealsPaidMiddlePairWithoutLightingInactiveTopJackpot() {
        SlotRules defaults = SlotRules.defaults();
        SlotRules singleLineWithPairs = new SlotRules(defaults.weights(), defaults.tripleMultipliers(), 2, 1);
        int[] tickets = {95, 0, 61, 96, 35, 79, 99, 1, 35};
        AtomicInteger next = new AtomicInteger();
        SlotResult spin = new SlotGame(bound -> tickets[next.getAndIncrement()], singleLineWithPairs)
                .spin(BigInteger.TEN);

        assertEquals(BigInteger.valueOf(20), spin.payout());
        assertEquals(List.of(SlotPayline.TOP), SlotGame.winningTriplePaylines(spin.packGrid()));

        GrandVisualState.Builder visual = GrandVisualState.builder("slots")
                .putInt(GrandVisualState.SLOTS_WINNING_LINE_MASK, spin.winningLineMask())
                .putInt("jackpot", spin.jackpot() ? 1 : 0);
        GrandVisualState rolling = visual.state(GrandVisualState.STATE_ANIMATING, GrandVisualState.EVENT_SPIN_START)
                .legacy(1, spin.packGrid(), spin.winningLines().size(), 40)
                .build();
        assertTrue(ReelAnimation.winningLines(rolling).isEmpty());
        assertFalse(ReelAnimation.jackpot(rolling));

        CompoundTag tag = new CompoundTag();
        visual.state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_SPIN_RESULT)
                .legacy(2, spin.packGrid(), spin.winningLines().size(), 40)
                .build()
                .writeToTag(tag);
        GrandVisualState revealed = GrandVisualState.readFromTag(tag, "slots");
        assertEquals(List.of(SlotPayline.MIDDLE), ReelAnimation.winningLines(revealed));
        assertFalse(ReelAnimation.jackpot(revealed));
        for (int reel = 0; reel < ReelAnimation.REELS; reel++) {
            var settled = ReelAnimation.frame(reel, revealed.visualPhase(), revealed.visualResult(), 1);
            for (int row = 0; row < 3; row++) {
                assertEquals(spin.grid().get(reel).get(row).ordinal(), settled.symbol(row - 1));
            }
        }
    }

    @Test
    void legacySlotVisualFallsBackToTriplesButExplicitZeroMaskDoesNot() {
        int packed = SlotGame.packGrid(List.of(
                List.of(SlotSymbol.STAR, SlotSymbol.POKE_BALL, SlotSymbol.GREAT_BALL),
                List.of(SlotSymbol.STAR, SlotSymbol.GREAT_BALL, SlotSymbol.ULTRA_BALL),
                List.of(SlotSymbol.STAR, SlotSymbol.ULTRA_BALL, SlotSymbol.BERRY)
        ));
        var visual = GrandVisualState.builder("slots")
                .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_SPIN_RESULT)
                .legacy(2, packed, 0, 40);
        GrandVisualState older = visual.build();
        assertEquals(List.of(SlotPayline.TOP), ReelAnimation.winningLines(older));
        assertTrue(ReelAnimation.jackpot(older));

        GrandVisualState losing = visual.putInt(GrandVisualState.SLOTS_WINNING_LINE_MASK, 0)
                .putInt("jackpot", 0)
                .build();
        assertTrue(ReelAnimation.winningLines(losing).isEmpty());
        assertFalse(ReelAnimation.jackpot(losing));
    }

    @Test
    void onlyThreeGoldenNinesLightTheJackpotFrame() {
        int nine = SlotSymbol.STAR.ordinal();
        int result = nine | nine << 8 | nine << 16;
        assertTrue(ReelAnimation.jackpot(result));
        assertFalse(ReelAnimation.jackpot(-1));
        for (int reel = 0; reel < ReelAnimation.REELS; reel++) {
            var frame = ReelAnimation.frame(reel, 1, result, 1);
            assertFalse(frame.rolling());
            assertEquals(nine, frame.symbol(0));
        }
    }
}
