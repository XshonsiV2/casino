package com.xshonsi.cobbleroyale.client.ui.layout;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure geometric layout solver for the classic oval Poker table.
 * Adapts dynamically to 1vAI, 1v1 (2 seats), and multiplayer tables of up to 9 seats,
 * keeping the local player consistently anchored at the bottom and community cards centered.
 */
public record PokerOvalLayout(
        UiRect ovalBounds,
        UiRect communityBox,
        UiRect potBadge,
        UiRect localSeatBox,
        UiRect localCardsBox,
        List<UiRect> opponentSeats
) {
    public static PokerOvalLayout fit(UiRect stage, int opponentCount) {
        int clampedOpponents = Math.clamp(opponentCount, 1, 8);
        int padX = Math.max(2, Math.min(10, stage.width() / 42));
        int padY = Math.max(2, Math.min(8, stage.height() / 36));
        UiRect inner = new UiRect(stage.x() + padX, stage.y() + padY,
                Math.max(40, stage.width() - 2 * padX), Math.max(20, stage.height() - 2 * padY));

        if (inner.height() < 60) {
            int seatH = 10;
            List<UiRect> seats = new ArrayList<>(clampedOpponents);
            for (int i = 0; i < clampedOpponents; i++) {
                int x = inner.x() + i * inner.width() / clampedOpponents;
                int right = inner.x() + (i + 1) * inner.width() / clampedOpponents;
                seats.add(new UiRect(x, inner.y(), right - x - 1, seatH));
            }
            int tableY = inner.y() + seatH + 1;
            int communityWidth = inner.width() * 3 / 5;
            UiRect oval = new UiRect(inner.x(), tableY, communityWidth, inner.bottom() - tableY);
            UiRect pot = new UiRect(oval.x() + 2, oval.y() + 1, oval.width() - 4, 9);
            UiRect shared = new UiRect(oval.x() + 2, pot.bottom(), oval.width() - 4,
                    oval.bottom() - pot.bottom());
            UiRect local = new UiRect(oval.right() + 2, tableY,
                    inner.right() - oval.right() - 2, inner.bottom() - tableY);
            UiRect own = new UiRect(local.x() + 2, local.y() + 1, local.width() - 4, local.height() - 11);
            return new PokerOvalLayout(oval, shared, pot, local, own, List.copyOf(seats));
        }

        // Vertical budget: top opponent ring, center oval community + pot, bottom local player
        int oppRowH;
        int localRowH;
        int centerH;
        if (inner.height() >= 155) {
            oppRowH = 30;
            localRowH = 46;
            centerH = inner.height() - oppRowH - localRowH - 6;
        } else if (inner.height() >= 115) {
            oppRowH = 24;
            localRowH = 36;
            centerH = inner.height() - oppRowH - localRowH - 6;
        } else if (inner.height() >= 68) {
            oppRowH = 18;
            localRowH = 24;
            centerH = inner.height() - oppRowH - localRowH - 4;
        } else {
            // Micro viewports (e.g. 854x480 GUI scale 3-4): proportional vertical bands with zero overlap
            oppRowH = Math.max(6, inner.height() * 24 / 100);
            localRowH = Math.max(6, inner.height() * 30 / 100);
            centerH = Math.max(6, inner.height() - oppRowH - localRowH - 2);
        }

        // Local player anchored consistently at bottom center
        int localW = Math.min(inner.width(), Math.max(120, inner.width() * 72 / 100));
        int localX = inner.centerX() - localW / 2;
        int localY = inner.bottom() - localRowH;
        UiRect localSeatBox = new UiRect(localX, localY, localW, localRowH);
        int localCardsW = Math.min(localW - 12, Math.max(54, localW * 42 / 100));
        UiRect localCardsBox = new UiRect(localSeatBox.centerX() - localCardsW / 2, localY + 1,
                localCardsW, Math.max(4, localRowH - Math.min(13, localRowH / 2)));

        // Classic oval felt sits strictly between top seats and bottom seat
        int ovalInsetX = clampedOpponents >= 5 ? Math.min(48, inner.width() / 6) : Math.min(18, inner.width() / 16);
        int ovalTop = inner.y() + oppRowH + 1;
        int clampedCenterH = Math.max(4, Math.min(centerH, localY - ovalTop - 1));
        UiRect ovalBounds = new UiRect(inner.x() + ovalInsetX, ovalTop,
                Math.max(48, inner.width() - 2 * ovalInsetX), clampedCenterH);

        int potH = clampedCenterH >= 58 ? 13 : Math.min(11, Math.max(4, clampedCenterH / 3));
        int potW = Math.min(ovalBounds.width() - 12, Math.max(70, ovalBounds.width() * 55 / 100));
        UiRect potBadge = new UiRect(ovalBounds.centerX() - potW / 2, ovalBounds.y() + 1, potW, potH);
        UiRect communityBox = new UiRect(ovalBounds.x() + 6, potBadge.bottom() + 1,
                Math.max(36, ovalBounds.width() - 12), Math.max(2, ovalBounds.bottom() - potBadge.bottom() - 2));

        // Distribute 1..8 opponents dynamically around top arc and flanks without overlapping
        List<UiRect> seats = new ArrayList<>(clampedOpponents);
        if (clampedOpponents <= 4 || clampedCenterH < 24) {
            // Single clean horizontal arc across the top (also used on micro stages to prevent flank overflow)
            int gap = clampedOpponents > 4 ? 2 : 4;
            int maxSeatW = clampedOpponents == 1 ? Math.min(inner.width(), 240)
                    : Math.min(130, Math.max(14, (inner.width() - (clampedOpponents - 1) * gap) / clampedOpponents));
            int seatW = Math.max(14, maxSeatW);
            int totalW = clampedOpponents * seatW + (clampedOpponents - 1) * gap;
            int startX = inner.centerX() - totalW / 2;
            for (int i = 0; i < clampedOpponents; i++) {
                seats.add(new UiRect(startX + i * (seatW + gap), inner.y(), seatW, oppRowH));
            }
        } else {
            // Up to 8 opponents: side flanks (left + right) + top arc
            int sidePairs = clampedOpponents >= 7 && clampedCenterH >= 44 ? 2 : 1;
            int topCount = clampedOpponents - sidePairs * 2;
            int sideW = Math.max(30, Math.min(ovalInsetX + 16, inner.width() / 5));
            int sideGap = sidePairs > 1 ? 3 : 0;
            int sideH = Math.max(10, Math.min(28, (ovalBounds.height() - (sidePairs - 1) * sideGap) / sidePairs));

            // Left flank seats (bottom-to-top)
            for (int s = 0; s < sidePairs; s++) {
                int sy = ovalBounds.y() + (ovalBounds.height() - (sidePairs * sideH + (sidePairs - 1) * sideGap)) / 2
                        + (sidePairs - 1 - s) * (sideH + sideGap);
                seats.add(new UiRect(inner.x(), sy, sideW, sideH));
            }
            // Top arc seats (left-to-right)
            int gap = 3;
            int topW = Math.max(24, Math.min(110, (inner.width() - (topCount - 1) * gap) / topCount));
            int totalTopW = topCount * topW + (topCount - 1) * gap;
            int startX = inner.centerX() - totalTopW / 2;
            for (int i = 0; i < topCount; i++) {
                seats.add(new UiRect(startX + i * (topW + gap), inner.y(), topW, oppRowH));
            }
            // Right flank seats (top-to-bottom)
            for (int s = 0; s < sidePairs; s++) {
                int sy = ovalBounds.y() + (ovalBounds.height() - (sidePairs * sideH + (sidePairs - 1) * sideGap)) / 2
                        + s * (sideH + sideGap);
                seats.add(new UiRect(inner.right() - sideW, sy, sideW, sideH));
            }
        }

        return new PokerOvalLayout(ovalBounds, communityBox, potBadge, localSeatBox, localCardsBox, List.copyOf(seats));
    }
}
