package com.xshonsi.cobbleroyale.client.screen.blackjack;

import com.xshonsi.cobbleroyale.client.render.cards.CardRenderer;
import com.xshonsi.cobbleroyale.client.render.chips.ChipRenderer;
import com.xshonsi.cobbleroyale.client.screen.TableUiState;
import com.xshonsi.cobbleroyale.client.ui.animation.UiMotion;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleChrome;
import com.xshonsi.cobbleroyale.client.ui.layout.BlackjackTableLayout;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.GameTheme;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot.Cards;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Physical Blackjack table view:
 * - Classic emerald felt, ivory details, and warm walnut wood trim.
 * - Dealer cards grouped top, deck shoe on right, chip stack on left, central result emblem.
 * - Player hand(s) bottom supporting Split side-by-side layout with discreet active-hand outline.
 * - Zero permanent educational guides or verbose tutorials.
 */
public final class BlackjackTableView {
    private BlackjackTableView() {}

    public static void render(GuiGraphics graphics, Font font, GameTheme theme, UiRect stage,
                              BlackjackTableLayout layout, Cards cards, TableUiState uiState,
                              UiMotion motion) {
        RoyaleChrome.drawOrnateFrame(graphics, stage, theme.outerCase, theme.frameTrim, true);
        graphics.blit(theme.feltTexture, stage.x() + 3, stage.y() + 3,
                stage.width() - 6, stage.height() - 6, 0, 0, 64, 64, 64, 64);

        // Classic inlaid brass table rails
        int railColor = RoyalePalette.withAlpha(RoyalePalette.ANTIQUE_GOLD, 95);
        graphics.fill(stage.x() + 8, stage.y() + 7, stage.right() - 8, stage.y() + 8, railColor);
        graphics.fill(stage.x() + 8, stage.bottom() - 8, stage.right() - 8, stage.bottom() - 7, railColor);

        // Left flank: physical chip stack + live stake readout + seat count
        if (!layout.chipStackZone().isEmpty()) {
            UiRect cz = layout.chipStackZone();
            ChipRenderer.drawTableStack(graphics, cz.centerX(), cz.centerY() + 2);
            String stake = uiState.totalBet();
            if (stake != null && !stake.isEmpty() && !stake.equals("0")) {
                graphics.drawCenteredString(font, RoyaleChrome.fit(font, stake, cz.width()),
                        cz.centerX(), cz.centerY() + 14, RoyalePalette.BRIGHT_GOLD);
            }
            String seats = uiState.seatsSummary();
            if (seats != null && !seats.isEmpty()) {
                graphics.drawCenteredString(font, RoyaleChrome.fit(font, seats, cz.width() + 4),
                        cz.centerX(), stage.bottom() - 17, RoyalePalette.TEXT_MUTED);
            }
        }

        // Distinct wells keep the public cards and private hands apart from the controls.
        UiRect dealerArea = layout.dealerArea();
        drawHandBay(graphics, dealerArea, 0xFF1F3D37, 0xFF829A78);
        for (UiRect hand : layout.playerHands()) {
            drawHandBay(graphics, hand, 0xFF213E2C, 0xFF82B38A);
        }
        if (stage.height() >= 80) {
            int bayX = dealerArea.right() + 3;
            UiRect actionBay = new UiRect(bayX, stage.y() + 3, stage.right() - bayX - 3, stage.height() - 6);
            RoyaleChrome.drawOrnateFrame(graphics, actionBay, 0xFF182C2A, 0xFF87A88E, true);
        }
        // Right flank: stacked dealing shoe above stable action buttons
        if (!layout.deckShoeZone().isEmpty()) {
            UiRect dz = layout.deckShoeZone();
            int cardH = Math.min(24, dz.height() - 2);
            int cardW = Math.max(12, cardH * 20 / 28);
            CardRenderer.drawDeckShoe(graphics, dz.centerX() - cardW / 2 - 2, dz.y(), cardW, cardH);
        }

        String dealerTag = Component.translatable("screen.cobbleroyale.blackjack.dealer_hand",
                uiState.dealerScore().isEmpty() ? "?" : uiState.dealerScore()).getString();
        CardRenderer.drawHandTag(graphics, font, dealerArea.centerX(), dealerArea.y(),
                dealerTag, dealerArea.width(), false, RoyalePalette.ANTIQUE_GOLD);
        int labelHeight = stage.height() < 80 ? 11 : 13;
        UiRect dealerCardsRect = new UiRect(dealerArea.x(), dealerArea.y() + labelHeight,
                dealerArea.width(), dealerArea.height() - labelHeight);
        CardRenderer.drawCardRow(graphics, font, dealerCardsRect, cards.shared(), 2,
                cards.hiddenDealerCard(), false, RoyalePalette.ANTIQUE_GOLD, motion, true);

        // 2. Central Result Banner / Table Emblem
        UiRect banner = layout.resultBanner();
        TableUiState.BlackjackOutcome outcome = uiState.blackjackOutcome();
        boolean hasResult = outcome != TableUiState.BlackjackOutcome.NONE && !uiState.blackjackBanner().isEmpty();
        String bannerLabel = hasResult
                ? uiState.blackjackBanner()
                : Component.translatable("screen.cobbleroyale.blackjack.banner").getString();
        int bannerBg = switch (outcome) {
            case WIN -> 0xFF3E2D12;
            case PUSH, RETURN -> RoyalePalette.CHARCOAL;
            case LOSE -> RoyalePalette.BURGUNDY_DEEP;
            case NONE -> RoyalePalette.DARK_EMERALD;
        };
        int bannerBorder = switch (outcome) {
            case WIN -> RoyalePalette.BRIGHT_GOLD;
            case PUSH, RETURN -> RoyalePalette.ANTIQUE_GOLD;
            case LOSE -> RoyalePalette.DANGER;
            case NONE -> RoyalePalette.ANTIQUE_GOLD;
        };
        int bannerText = switch (outcome) {
            case WIN -> RoyalePalette.BRIGHT_GOLD;
            case PUSH, RETURN -> RoyalePalette.IVORY;
            case LOSE -> RoyalePalette.IVORY;
            case NONE -> RoyalePalette.ANTIQUE_GOLD;
        };
        if (hasResult || (cards.own().isEmpty() && stage.height() >= 80)) {
            RoyaleChrome.drawOrnateFrame(graphics, banner, bannerBg, bannerBorder, false);
            RoyaleChrome.drawReadout(graphics, font, bannerLabel, banner.inset(2), bannerText, 1.0F);
        }

        // 3. Player Hand(s) (bottom) — gracefully splits side-by-side without hiding elements
        List<TableUiState.BlackjackHandState> splitHands = uiState.blackjackOwnHands();
        List<UiRect> handBoxes = layout.playerHands();
        if (splitHands.size() > 1 && handBoxes.size() == splitHands.size()) {
            for (int i = 0; i < splitHands.size(); i++) {
                TableUiState.BlackjackHandState hand = splitHands.get(i);
                UiRect hb = handBoxes.get(i);
                String label = "#" + (i + 1) + " · " + hand.scoreLabel();
                CardRenderer.drawHandTag(graphics, font, hb.centerX(), hb.y(),
                        label, hb.width(), hand.active(), RoyalePalette.ANTIQUE_GOLD);
                UiRect cr = new UiRect(hb.x(), hb.y() + labelHeight, hb.width(), hb.height() - labelHeight);
                CardRenderer.drawCardRow(graphics, font, cr, hand.cards(), 2, false,
                        hand.active(), RoyalePalette.ANTIQUE_GOLD, motion, false);
            }
        } else {
            UiRect hb = handBoxes.getFirst();
            String ownScore = uiState.ownScore().isEmpty() ? "0" : uiState.ownScore();
            String ownTag = Component.translatable("screen.cobbleroyale.blackjack.player_hand", ownScore).getString();
            CardRenderer.drawHandTag(graphics, font, hb.centerX(), hb.y(),
                    ownTag, hb.width(), !cards.own().isEmpty(), RoyalePalette.ANTIQUE_GOLD);
            UiRect cr = new UiRect(hb.x(), hb.y() + labelHeight, hb.width(), hb.height() - labelHeight);
            CardRenderer.drawCardRow(graphics, font, cr, cards.own(), 2, false,
                    !cards.own().isEmpty() && !hasResult, RoyalePalette.ANTIQUE_GOLD, motion, false);
        }
    }
    private static void drawHandBay(GuiGraphics graphics, UiRect box, int fill, int edge) {
        if (box.width() >= 28 && box.height() >= 24) {
            RoyaleChrome.drawOrnateFrame(graphics, box, fill, edge, box.height() >= 54);
        }
    }

}
