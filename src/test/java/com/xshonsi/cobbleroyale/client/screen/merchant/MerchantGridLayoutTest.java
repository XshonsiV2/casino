package com.xshonsi.cobbleroyale.client.screen.merchant;

import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MerchantGridLayoutTest {
    @Test
    void keepsSixNonOverlappingCardsAndRoomForDetailsAtMultipleGuiScales() {
        List<UiRect> sizes = List.of(
                new UiRect(0, 0, 320, 180),
                new UiRect(0, 0, 854 / 2, 480 / 2),
                new UiRect(0, 0, 1920 / 4, 1080 / 4),
                new UiRect(0, 0, 3840 / 4, 2160 / 4),
                new UiRect(0, 0, 3840 / 8, 2160 / 8));

        for (UiRect screen : sizes) {
            var layout = MerchantGridLayout.fit(screen.width(), screen.height());
            var cards = IntStream.range(0, MerchantGridLayout.CAPACITY).mapToObj(layout::card).toList();
            assertTrue(screen.containsRect(layout.frame()));
            assertTrue(layout.frame().containsRect(layout.showcase()));
            assertTrue(layout.showcase().height() >= 90);
            assertEquals(6, cards.size());
            assertEquals(2, cards.stream().map(UiRect::y).distinct().count());
            for (int i = 0; i < cards.size(); i++) {
                UiRect card = cards.get(i);
                assertTrue(layout.frame().containsRect(card), card::toString);
                assertTrue(card.width() >= 55 && card.height() >= 45, card::toString);
                assertFalse(card.overlaps(layout.showcase()));
                for (int j = i + 1; j < cards.size(); j++) {
                    assertFalse(card.overlaps(cards.get(j)));
                }
            }
        }
    }
}
