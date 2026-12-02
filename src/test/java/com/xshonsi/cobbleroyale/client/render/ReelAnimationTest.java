package com.xshonsi.cobbleroyale.client.render;

import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import org.junit.jupiter.api.Test;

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
