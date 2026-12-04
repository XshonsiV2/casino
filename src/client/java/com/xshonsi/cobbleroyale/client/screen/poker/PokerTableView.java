package com.xshonsi.cobbleroyale.client.screen.poker;

import com.xshonsi.cobbleroyale.client.render.cards.CardRenderer;
import com.xshonsi.cobbleroyale.client.render.chips.ChipRenderer;
import com.xshonsi.cobbleroyale.client.render.textures.RoyaleIcons;
import com.xshonsi.cobbleroyale.client.screen.TableUiState;
import com.xshonsi.cobbleroyale.client.ui.animation.UiMotion;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleChrome;
import com.xshonsi.cobbleroyale.client.ui.layout.PokerOvalLayout;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.GameTheme;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.Cards;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Classic oval Poker table view:
 * - Dark emerald felt, aged bronze rail, obsidian frame.
 * - Adapts dynamically to 1vAI, 1v1, and up to 9 multiplayer participants.
 * - Local player consistently anchored bottom; community cards + pot + blinds centered.
 * - Original pixel-art AI avatars, dealer puck, turn glow, and clear participant states.
 */
public final class PokerTableView {
    private PokerTableView() {}

    public static void render(GuiGraphics graphics, Font font, GameTheme theme, UiRect stage,
                              PokerOvalLayout layout, Cards cards, TableUiState uiState, UiMotion motion) {
        RoyaleChrome.drawOrnateFrame(graphics, stage, theme.outerCase, theme.frameTrim, true);
        graphics.blit(theme.feltTexture, stage.x() + 3, stage.y() + 3,
                stage.width() - 6, stage.height() - 6, 0, 0, 64, 64, 64, 64);

        // Classic chamfered oval table rail in aged bronze & emerald
        drawOvalRail(graphics, layout.ovalBounds(), theme);

        // Center Pot + Street + Blinds pill
        UiRect potBox = layout.potBadge();
        String potText = buildPotCaption(uiState);
        RoyaleChrome.drawOrnateFrame(graphics, potBox, RoyalePalette.CHARCOAL, RoyalePalette.ANTIQUE_GOLD, false);
        RoyaleChrome.drawReadout(graphics, font, potText, potBox.inset(1), RoyalePalette.BRIGHT_GOLD, 1.0F);

        // Keep the five shared positions visible on a separate inset in the lunar surface.
        UiRect community = layout.communityBox();
        if (community.height() >= 28) {
            int inset = Math.min(22, community.width() / 12);
            RoyaleChrome.drawWell(graphics,
                    new UiRect(community.x() + inset, community.y(), community.width() - 2 * inset, community.height()),
                    theme.secondaryTrim);
        }
        CardRenderer.drawCardRow(graphics, font, layout.communityBox(), cards.shared(), 5, false,
                false, RoyalePalette.BRONZE_BRIGHT, motion, false);

        // Partition seats: opponents around top/flanks, local player anchored at bottom
        List<TableUiState.PokerSeatState> opponents = new ArrayList<>();
        TableUiState.PokerSeatState localSeat = null;
        for (TableUiState.PokerSeatState seat : uiState.pokerSeats()) {
            if (seat.localPlayer()) {
                localSeat = seat;
            } else {
                opponents.add(seat);
            }
        }

        List<UiRect> oppSlots = layout.opponentSeats();
        if (opponents.isEmpty()) {
            // Waiting for rival / solo lobby state
            UiRect slot = oppSlots.getFirst();
            drawWaitingOpponentSlot(graphics, font, slot, uiState);
        } else {
            int count = Math.min(opponents.size(), oppSlots.size());
            for (int i = 0; i < count; i++) {
                drawOpponentSeat(graphics, font, oppSlots.get(i), opponents.get(i), uiState, motion);
            }
        }

        // Local player anchored consistently at bottom
        drawLocalSeat(graphics, font, layout.localSeatBox(), layout.localCardsBox(),
                localSeat, cards.own(), uiState, motion);
    }

    private static void drawOvalRail(GuiGraphics graphics, UiRect oval, GameTheme theme) {
        int x = oval.x();
        int y = oval.y();
        int r = oval.right();
        int b = oval.bottom();
        int corner = Math.min(12, Math.min(oval.width() / 8, oval.height() / 4));

        // Outer bronze wooden rim (octagonal-oval silhouette in pixel art)
        graphics.fill(x + corner, y, r - corner, b, theme.secondaryTrim);
        graphics.fill(x, y + corner, r, b - corner, theme.secondaryTrim);
        graphics.fill(x + corner / 2, y + corner / 2, r - corner / 2, b - corner / 2, theme.secondaryTrim);

        // Bright bronze top inlay
        graphics.fill(x + corner, y + 1, r - corner, y + 3, theme.accentGold);
        graphics.fill(x + corner, b - 3, r - corner, b - 1, RoyalePalette.OBSIDIAN);

        // Inner deep emerald felt well
        int inset = 4;
        graphics.fill(x + corner + 1, y + inset, r - corner - 1, b - inset, theme.feltTint);
        graphics.fill(x + inset, y + corner + 1, r - inset, b - corner - 1, theme.feltTint);
        graphics.fill(x + corner / 2 + 2, y + corner / 2 + 2, r - corner / 2 - 2, b - corner / 2 - 2, theme.feltTint);
    }

    private static void drawWaitingOpponentSlot(GuiGraphics graphics, Font font, UiRect slot, TableUiState uiState) {
        RoyaleChrome.drawOrnateFrame(graphics, slot, RoyalePalette.CHARCOAL, RoyalePalette.BRONZE_DARK, false);
        boolean vsAi = uiState.pokerModeKey().endsWith(".vs_ai");
        int avatarIdx = vsAi ? avatarIndexForProfile(uiState.pokerAiProfileKey()) : 0;
        int avSize = Math.min(18, slot.height() - 4);
        int textX = slot.x() + 6;
        if (slot.width() >= 90 && avSize >= 12) {
            RoyaleIcons.drawAvatar(graphics, avatarIdx, slot.x() + 4, slot.centerY() - avSize / 2, avSize);
            textX = slot.x() + avSize + 9;
        }
        String label = vsAi
                ? "CobbleBot · " + Component.translatable(uiState.pokerAiProfileKey()).getString()
                : Component.translatable("screen.cobbleroyale.poker.waiting_opponent").getString();
        RoyaleChrome.drawFit(graphics, font, label, textX, slot.centerY() - font.lineHeight / 2,
                Math.max(16, slot.right() - textX - 6), RoyalePalette.TEXT_MUTED, false);
    }

    private static void drawOpponentSeat(GuiGraphics graphics, Font font, UiRect slot,
                                         TableUiState.PokerSeatState seat, TableUiState uiState, UiMotion motion) {
        boolean folded = seat.status() == TableUiState.SeatStatus.FOLDED;
        boolean allIn = seat.status() == TableUiState.SeatStatus.ALL_IN;
        boolean turn = seat.currentTurn();

        int bg = folded ? 0xFF1A1B20 : allIn ? 0xFF3E2212 : RoyalePalette.CHARCOAL;
        int border;
        if (turn) {
            float p = motion == null ? 0.5F : motion.gentlePulse(1.6F);
            border = RoyalePalette.mix(RoyalePalette.ANTIQUE_GOLD, RoyalePalette.BRIGHT_GOLD, p);
        } else if (allIn) {
            border = RoyalePalette.ACTION_PRIMARY;
        } else if (folded) {
            border = RoyalePalette.BORDER_DISABLED;
        } else {
            border = RoyalePalette.BRONZE_BRIGHT;
        }
        RoyaleChrome.drawOrnateFrame(graphics, slot, bg, border, false);

        int cursorX = slot.x() + 4;
        int avSize = Math.min(18, slot.height() - 4);
        if (slot.width() >= 76 && avSize >= 12) {
            int avIdx = seat.aiControlled() ? avatarIndexForProfile(uiState.pokerAiProfileKey()) : 0;
            RoyaleIcons.drawAvatar(graphics, avIdx, cursorX, slot.centerY() - avSize / 2, avSize);
            cursorX += avSize + 4;
        }

        // Dealer puck or mini cards on right side of opponent plate
        int rightReserve = 4;
        if (slot.width() >= 110 && (uiState.pokerPlaying() || !seat.revealedCards().isEmpty())) {
            int cw = 11;
            int ch = Math.min(16, slot.height() - 6);
            int cx = slot.right() - cw * 2 - 6;
            int cy = slot.centerY() - ch / 2;
            List<Card> shown = seat.revealedCards();
            Card c0 = shown.size() > 0 ? shown.get(0) : null;
            Card c1 = shown.size() > 1 ? shown.get(1) : null;
            if (!folded || !shown.isEmpty()) {
                CardRenderer.drawCard(graphics, font, c0, cx, cy, cw, ch, 1.0F);
                CardRenderer.drawCard(graphics, font, c1, cx + cw + 2, cy, cw, ch, 1.0F);
                rightReserve = cw * 2 + 10;
            }
        }
        if (seat.dealer() && slot.height() >= 14 && slot.width() >= 35) {
            int puckSize = Math.min(12, slot.height() - 6);
            ChipRenderer.drawDealerPuck(graphics, slot.right() - rightReserve - puckSize - 1,
                    slot.centerY() - puckSize / 2, puckSize);
            rightReserve += puckSize + 4;
        }

        int textW = Math.max(16, slot.right() - rightReserve - cursorX);
        int nameColor = folded ? RoyalePalette.TEXT_MUTED : turn ? RoyalePalette.BRIGHT_GOLD : RoyalePalette.TEXT_PRIMARY;
        if (slot.height() >= 24) {
            String header = seat.aiControlled()
                    ? Component.translatable("screen.cobbleroyale.poker.ai_tag").getString() + " " + seat.name()
                    : seat.name();
            RoyaleChrome.drawFit(graphics, font, header, cursorX, slot.y() + 3, textW, nameColor, false);
            String sub = statusTag(seat);
            int subColor = allIn ? RoyalePalette.BRIGHT_GOLD : folded ? RoyalePalette.DANGER : RoyalePalette.POSITIVE;
            RoyaleChrome.drawFit(graphics, font, sub, cursorX, slot.y() + 14, textW, subColor, false);
        } else {
            String line = seat.name() + " " + seat.stackFormatted();
            RoyaleChrome.drawReadout(graphics, font, line,
                    new UiRect(cursorX, slot.y() + 1, textW, slot.height() - 2), nameColor, 1.0F);
        }
    }

    private static void drawLocalSeat(GuiGraphics graphics, Font font, UiRect seatBox, UiRect cardsBox,
                                      TableUiState.PokerSeatState localSeat, List<Card> ownCards,
                                      TableUiState uiState, UiMotion motion) {
        boolean isTurn = localSeat != null && localSeat.currentTurn();
        int border = isTurn ? RoyalePalette.BRIGHT_GOLD : RoyalePalette.BRONZE_BRIGHT;
        RoyaleChrome.drawOrnateFrame(graphics, seatBox, RoyalePalette.withAlpha(RoyalePalette.CHARCOAL, 235), border, false);

        // Local hole cards prominently centered inside bottom seat
        CardRenderer.drawCardRow(graphics, font, cardsBox, ownCards, 2, false,
                isTurn, RoyalePalette.ANTIQUE_GOLD, motion, false);

        // Dealer puck beside local seat if local player is button
        if (localSeat != null && localSeat.dealer() && seatBox.width() >= 84) {
            ChipRenderer.drawDealerPuck(graphics, seatBox.x() + 5, seatBox.y() + 4, 12);
        }

        // Concise stack / bet / turn footer strip inside local seat
        String caption;
        int color = RoyalePalette.POSITIVE;
        if (localSeat != null) {
            caption = localSeat.name() + " · " + localSeat.stackFormatted()
                    + (localSeat.committedRaw().signum() > 0 ? " (" + localSeat.committedFormatted() + ")" : "");
            if (isTurn) {
                caption = Component.translatable("screen.cobbleroyale.poker.your_turn").getString() + " · " + caption;
                color = RoyalePalette.BRIGHT_GOLD;
            } else if (localSeat.status() == TableUiState.SeatStatus.FOLDED) {
                color = RoyalePalette.DANGER;
            }
        } else if (uiState.spectator()) {
            caption = Component.translatable("screen.cobbleroyale.spectator").getString();
            color = RoyalePalette.TEXT_MUTED;
        } else {
            caption = uiState.pokerOwnSummary().isEmpty()
                    ? Component.translatable("screen.cobbleroyale.your_cards").getString()
                    : uiState.pokerOwnSummary();
        }
        RoyaleChrome.drawReadout(graphics, font, caption,
                new UiRect(seatBox.x() + 3, seatBox.bottom() - 10, seatBox.width() - 6, 9), color, 1.0F);
    }

    private static String buildPotCaption(TableUiState uiState) {
        StringBuilder sb = new StringBuilder();
        sb.append(Component.translatable("screen.cobbleroyale.pot").getString())
                .append(' ').append(uiState.pokerPotFormatted());
        if (!uiState.pokerStreetLabel().isEmpty()) {
            sb.append(" · ").append(uiState.pokerStreetLabel());
        } else if (!uiState.pokerBlindsLabel().isEmpty()) {
            sb.append(" · ").append(Component.translatable("screen.cobbleroyale.blinds").getString())
                    .append(' ').append(uiState.pokerBlindsLabel());
        }
        if (!uiState.pokerPotInfo().isEmpty()) {
            sb.append(" · ").append(uiState.pokerPotInfo());
        }
        return sb.toString();
    }

    private static String statusTag(TableUiState.PokerSeatState seat) {
        return switch (seat.status()) {
            case FOLDED -> Component.translatable("screen.cobbleroyale.poker.status.folded").getString();
            case ALL_IN -> Component.translatable("screen.cobbleroyale.poker.status.all_in").getString()
                    + " · " + seat.committedFormatted();
            case DISCONNECTED -> Component.translatable("screen.cobbleroyale.disconnected").getString();
            case WINNER -> Component.translatable("screen.cobbleroyale.poker.status.winner").getString();
            default -> seat.stackFormatted()
                    + (seat.committedRaw().signum() > 0 ? " · +" + seat.committedFormatted() : "");
        };
    }

    private static int avatarIndexForProfile(String profileKey) {
        if (profileKey == null) {
            return 3;
        }
        if (profileKey.endsWith(".beginner")) return 1;
        if (profileKey.endsWith(".conservative")) return 2;
        if (profileKey.endsWith(".unpredictable")) return 4;
        if (profileKey.endsWith(".advanced")) return 5;
        return 3;
    }
}
