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

        // Right flank: stacked dealing shoe above stable action buttons
        if (!layout.deckShoeZone().isEmpty()) {
            UiRect dz = layout.deckShoeZone();
            int cardH = Math.min(24, dz.height() - 2);
            int cardW = Math.max(12, cardH * 20 / 28);
            CardRenderer.drawDeckShoe(graphics, dz.centerX() - cardW / 2 - 2, dz.y(), cardW, cardH);
        }

        // 1. Dealer Hand (top)
        UiRect dealerArea = layout.dealerArea();
        String dealerTag = Component.translatable("screen.cobbleroyale.blackjack.dealer_hand",
                uiState.dealerScore().isEmpty() ? "?" : uiState.dealerScore()).getString();
        CardRenderer.drawHandTag(graphics, font, dealerArea.centerX(), dealerArea.y(),
                dealerTag, dealerArea.width(), false, RoyalePalette.ANTIQUE_GOLD);
        UiRect dealerCardsRect = new UiRect(dealerArea.x(), dealerArea.y() + 13,
                dealerArea.width(), Math.max(12, dealerArea.height() - 13));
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
        RoyaleChrome.drawOrnateFrame(graphics, banner, bannerBg, bannerBorder, false);
        graphics.drawCenteredString(font, RoyaleChrome.fit(font, bannerLabel, banner.width() - 12),
                banner.centerX(), banner.centerY() - font.lineHeight / 2, bannerText);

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
                UiRect cr = new UiRect(hb.x(), hb.y() + 13, hb.width(), Math.max(12, hb.height() - 13));
                CardRenderer.drawCardRow(graphics, font, cr, hand.cards(), 2, false,
                        hand.active(), RoyalePalette.ANTIQUE_GOLD, motion, false);
            }
        } else {
            UiRect hb = handBoxes.getFirst();
            String ownScore = uiState.ownScore().isEmpty() ? "0" : uiState.ownScore();
            String ownTag = Component.translatable("screen.cobbleroyale.blackjack.player_hand", ownScore).getString();
            CardRenderer.drawHandTag(graphics, font, hb.centerX(), hb.y(),
                    ownTag, hb.width(), !cards.own().isEmpty(), RoyalePalette.ANTIQUE_GOLD);
            UiRect cr = new UiRect(hb.x(), hb.y() + 13, hb.width(), Math.max(12, hb.height() - 13));
            CardRenderer.drawCardRow(graphics, font, cr, cards.own(), 2, false,
                    !cards.own().isEmpty() && !hasResult, RoyalePalette.ANTIQUE_GOLD, motion, false);
        }
    }
}
