package com.xshonsi.cobbleroyale.client.render;

import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import org.junit.jupiter.api.Test;

import java.util.List;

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
