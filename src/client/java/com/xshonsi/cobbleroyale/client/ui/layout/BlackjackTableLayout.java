package com.xshonsi.cobbleroyale.client.ui.layout;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure physical table geometry for Blackjack:
 * - Dealer cards grouped at the top.
 * - Deck shoe at the right flank.
 * - Chip stack at the left flank.
 * - Central result banner zone.
 * - Player hand(s) at the bottom, reorganizing cleanly side-by-side when split.
 */
public record BlackjackTableLayout(
        UiRect dealerArea,
        UiRect resultBanner,
        List<UiRect> playerHands,
        UiRect chipStackZone,
        UiRect deckShoeZone
) {
    public static BlackjackTableLayout fit(UiRect stage, UiRect rightActionColumn, int splitHandCount) {
        int hands = Math.clamp(splitHandCount, 1, 4);
        int rightReserve = rightActionColumn.isEmpty() ? 8 : (stage.right() - rightActionColumn.x() + 6);
        int leftReserve = stage.width() >= 290 ? 54 : 8;
        int centerX = stage.x() + leftReserve;
        int centerW = Math.max(76, stage.width() - leftReserve - rightReserve);

        if (stage.height() < 80) {
            int gap = 3;
            int half = (centerW - gap) / 2;
            int handY = stage.y() + 14;
            int handH = stage.bottom() - handY - 3;
            UiRect banner = new UiRect(centerX, stage.y() + 1, centerW, 12);
            UiRect dealer = new UiRect(centerX, handY, half, handH);
            List<UiRect> player = new ArrayList<>(hands);
            int each = Math.max(1, (centerW - half - gap * hands) / hands);
            for (int i = 0; i < hands; i++) {
                player.add(new UiRect(centerX + half + gap + i * (each + gap), handY, each, handH));
            }
            return new BlackjackTableLayout(dealer, banner, List.copyOf(player), UiRect.EMPTY, UiRect.EMPTY);
        }
        int bannerH = stage.height() >= 130 ? 18 : 14;
        int vPad = 6;
        int availH = Math.max(28, stage.height() - bannerH - vPad * 2 - 8);
        int dealerH = availH * 46 / 100;
        int playerH = Math.max(16, availH - dealerH);

        UiRect dealerArea = new UiRect(centerX, stage.y() + vPad, centerW, dealerH);
        int bannerW = Math.min(centerW - 8, Math.max(84, centerW * 68 / 100));
        UiRect resultBanner = new UiRect(centerX + (centerW - bannerW) / 2, dealerArea.bottom() + 4, bannerW, bannerH);

        int playerTop = resultBanner.bottom() + 4;
        List<UiRect> handBoxes = new ArrayList<>(hands);
        int gap = hands > 1 ? 5 : 0;
        int eachW = Math.max(30, (centerW - (hands - 1) * gap) / hands);
        int totalW = hands * eachW + (hands - 1) * gap;
        int startX = centerX + (centerW - totalW) / 2;
        for (int i = 0; i < hands; i++) {
            handBoxes.add(new UiRect(startX + i * (eachW + gap), playerTop, eachW, playerH));
        }

        UiRect chipZone = leftReserve >= 46
                ? new UiRect(stage.x() + 6, stage.centerY() - 20, leftReserve - 10, 44)
                : UiRect.EMPTY;

        UiRect deckZone = (!rightActionColumn.isEmpty() && rightActionColumn.y() - stage.y() >= 22)
                ? new UiRect(rightActionColumn.centerX() - 12, stage.y() + 5, 24,
                        Math.min(28, rightActionColumn.y() - stage.y() - 7))
                : UiRect.EMPTY;

        return new BlackjackTableLayout(dealerArea, resultBanner, List.copyOf(handBoxes), chipZone, deckZone);
    }
}
