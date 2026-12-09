package com.xshonsi.cobbleroyale.client.render.cards;

import com.xshonsi.cobbleroyale.client.render.textures.RoyaleTextures;
import com.xshonsi.cobbleroyale.client.ui.animation.UiMotion;
import com.xshonsi.cobbleroyale.client.ui.components.RoyaleChrome;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import com.xshonsi.cobbleroyale.game.cards.Card;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/**
 * High-legibility playing card renderer with soft drop shadows, exclusive Casinomon Royale
 * backs, crisp suit/rank corners, empty felt outlines, and time-based deal/reveal motion.
 */
public final class CardRenderer {
    private static final int CRIMSON_INK = 0xFFB0223C;
    private static final int OBSIDIAN_INK = RoyalePalette.OBSIDIAN;

    private CardRenderer() {}

    /** Renders a single card (or face-down Casinomon Royale back if {@code card == null}). */
    public static void drawCard(GuiGraphics graphics, Font font, Card card, int x, int y,
                                int width, int height, float horizontalScale) {
        if (width < 6 || height < 8) {
            return;
        }
        int scaledW = Math.max(4, Math.round(width * Math.clamp(horizontalScale, 0.15F, 1.0F)));
        int drawX = x + (width - scaledW) / 2;

        // Soft cast shadow on felt
        graphics.fill(drawX + 2, y + 2, drawX + scaledW + 2, y + height + 2, RoyalePalette.DROP_SHADOW);

        int tileU = card == null ? RoyaleTextures.CARD_W : 0;
        graphics.blit(
                RoyaleTextures.CARDS,
                drawX,
                y,
                scaledW,
                height,
                tileU,
                0,
                RoyaleTextures.CARD_W,
                RoyaleTextures.CARD_H,
                RoyaleTextures.CARDS_ATLAS_W,
                RoyaleTextures.CARDS_ATLAS_H
        );

        if (card != null && horizontalScale >= 0.45F) {
            drawFaceOverlay(graphics, font, card, drawX, y, scaledW, height);
        }
    }

    /** Renders a recessed Art Deco empty felt slot where a card will be dealt. */
    public static void drawEmptySlot(GuiGraphics graphics, int x, int y, int width, int height, int borderColor) {
        int fill = RoyalePalette.withAlpha(RoyalePalette.OBSIDIAN, 185);
        int edge = RoyalePalette.withAlpha(RoyalePalette.mix(borderColor, RoyalePalette.ANTIQUE_GOLD, 0.72F), 195);
        int corner = RoyalePalette.withAlpha(RoyalePalette.BRIGHT_GOLD, 230);
        graphics.fill(x + 1, y, x + width - 1, y + height, edge);
        graphics.fill(x, y + 1, x + width, y + height - 1, edge);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, fill);
        if (width >= 10 && height >= 12) {
            graphics.fill(x + 2, y + 2, x + 4, y + 3, corner);
            graphics.fill(x + 2, y + 2, x + 3, y + 4, corner);
            graphics.fill(x + width - 4, y + 2, x + width - 2, y + 3, corner);
            graphics.fill(x + width - 3, y + 2, x + width - 2, y + 4, corner);
            graphics.fill(x + 2, y + height - 3, x + 4, y + height - 2, corner);
            graphics.fill(x + width - 4, y + height - 3, x + width - 2, y + height - 2, corner);
        }
    }

    /** Renders a small stacked shoe/deck on the table edge. */
    public static void drawDeckShoe(GuiGraphics graphics, int x, int y, int cardW, int cardH) {
        for (int layer = 2; layer >= 0; layer--) {
            int dx = x + layer * 2;
            int dy = y + layer;
            graphics.fill(dx + 1, dy + 1, dx + cardW + 1, dy + cardH + 1, RoyalePalette.DROP_SHADOW);
            graphics.blit(
                    RoyaleTextures.CARDS,
                    dx,
                    dy,
                    cardW,
                    cardH,
                    RoyaleTextures.CARD_W,
                    0,
                    RoyaleTextures.CARD_W,
                    RoyaleTextures.CARD_H,
                    RoyaleTextures.CARDS_ATLAS_W,
                    RoyaleTextures.CARDS_ATLAS_H
            );
        }
    }

    /**
     * Renders a centered horizontal row of cards (with optional active-hand gold aura,
     * face-down hole card, and slide-in deal motion).
     */
    public static void drawCardRow(GuiGraphics graphics, Font font, UiRect bounds,
                                   List<Card> faces, int minSlots, boolean hiddenHole,
                                   boolean activeHighlight, int trimColor, UiMotion motion,
                                   boolean isDealerRow) {
        if (bounds.height() < 8 || bounds.width() < 12) {
            return;
        }
        int totalSlots = Math.max(minSlots, faces.size() + (hiddenHole ? 1 : 0));
        int h = Math.min(bounds.height() - 2, 68);
        int w = Math.min(bounds.width() - 2, Math.max(6, h * RoyaleTextures.CARD_W / RoyaleTextures.CARD_H));
        int maxStride = w + 5;
        int stride = totalSlots <= 1 ? 0
                : Math.min(maxStride, Math.max(0, (bounds.width() - w - 2) / (totalSlots - 1)));
        int totalW = w + (totalSlots - 1) * stride;
        int startX = bounds.x() + (bounds.width() - totalW) / 2;
        int cardY = bounds.y() + (bounds.height() - h) / 2;

        if (activeHighlight) {
            int pad = 3;
            int gx0 = Math.max(bounds.x(), startX - pad);
            int gy0 = Math.max(bounds.y(), cardY - pad);
            int gx1 = Math.min(bounds.right(), startX + totalW + pad);
            int gy1 = Math.min(bounds.bottom(), cardY + h + pad);
            float pulse = motion == null ? 0.5F : motion.gentlePulse(1.2F);
            int aura = RoyalePalette.mix(RoyalePalette.ANTIQUE_GOLD, RoyalePalette.BRIGHT_GOLD, pulse);
            graphics.fill(gx0, gy0, gx1, gy0 + 1, aura);
            graphics.fill(gx0, gy1 - 1, gx1, gy1, aura);
            graphics.fill(gx0, gy0, gx0 + 1, gy1, aura);
            graphics.fill(gx1 - 1, gy0, gx1, gy1, aura);
        }

        for (int idx = 0; idx < totalSlots; idx++) {
            int cx = startX + idx * stride;
            Card card = idx < faces.size() ? faces.get(idx) : null;
            boolean drawBack = card == null && hiddenHole && idx == faces.size();
            if (card == null && !drawBack) {
                drawEmptySlot(graphics, cx, cardY, w, h, trimColor);
                continue;
            }
            float dealT = motion == null ? 1.0F : motion.cardDealProgress(idx);
            int slide = Math.min(10, Math.max(0, (bounds.height() - h) / 2));
            int slideY = Math.round((1.0F - dealT) * (isDealerRow ? -slide : slide));
            float flipScale = (isDealerRow && idx == 1 && !hiddenHole && motion != null)
                    ? motion.dealerRevealScale()
                    : 1.0F;
            drawCard(graphics, font, drawBack ? null : card, cx, cardY + slideY, w, h, flipScale);
        }
    }

    /** Renders a compact score pill right beside or above a hand. */
    public static void drawHandTag(GuiGraphics graphics, Font font, int centerX, int y,
                                   String text, int maxW, boolean highlighted, int trimColor) {
        int w = Math.min(maxW, font.width(text) + 12);
        int x = centerX - w / 2;
        int bg = highlighted ? RoyalePalette.mix(RoyalePalette.CHARCOAL, RoyalePalette.ANTIQUE_GOLD, 0.25F)
                : RoyalePalette.withAlpha(RoyalePalette.OBSIDIAN, 210);
        int border = highlighted ? RoyalePalette.BRIGHT_GOLD : trimColor;
        int fg = highlighted ? RoyalePalette.BRIGHT_GOLD : RoyalePalette.TEXT_PRIMARY;
        graphics.fill(x, y, x + w, y + 11, border);
        graphics.fill(x + 1, y + 1, x + w - 1, y + 10, bg);
        RoyaleChrome.drawReadout(graphics, font, text, new UiRect(x + 1, y + 1, w - 2, 9), fg, 1.0F);
    }

    private static void drawFaceOverlay(GuiGraphics graphics, Font font, Card card,
                                        int x, int y, int width, int height) {
        String rank = rankLabel(card.rank());
        boolean red = card.suit() == Card.Suit.DIAMONDS || card.suit() == Card.Suit.HEARTS;
        int ink = red ? CRIMSON_INK : OBSIDIAN_INK;
        int suitU = card.suit().ordinal() * 8;
        int pipSize = Math.min(width - 1, Math.max(3, Math.min(16, height * 34 / 100)));

        if (height <= 15) {
            int rankWidth = Math.max(1, width - pipSize - 1);
            RoyaleChrome.drawReadout(graphics, font, rank, new UiRect(x + 1, y, rankWidth, height), ink, 1.0F);
            graphics.blit(RoyaleTextures.CARDS, x + width - pipSize, y + (height - pipSize) / 2, pipSize, pipSize,
                    suitU, 32, 8, 8, RoyaleTextures.CARDS_ATLAS_W, RoyaleTextures.CARDS_ATLAS_H);
            return;
        }
        if (height < 26) {
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(x + 2, y + 2, 0);
            pose.scale(0.66F, 0.66F, 1.0F);
            graphics.drawString(font, rank, 0, 0, ink, false);
            pose.popPose();
        } else {
            graphics.drawString(font, rank, x + 3, y + 3, ink, false);
            // Secondary mini suit right below corner rank on full-size cards
            if (height >= 40 && width >= 26) {
                graphics.blit(RoyaleTextures.CARDS, x + 3, y + 12, 6, 6,
                        suitU, 32, 8, 8, RoyaleTextures.CARDS_ATLAS_W, RoyaleTextures.CARDS_ATLAS_H);
            }
        }

        // Large central suit pip
        graphics.blit(
                RoyaleTextures.CARDS,
                x + (width - pipSize) / 2,
                y + height * 62 / 100 - pipSize / 2,
                pipSize,
                pipSize,
                suitU,
                32,
                8,
                8,
                RoyaleTextures.CARDS_ATLAS_W,
                RoyaleTextures.CARDS_ATLAS_H
        );
    }

    public static String rankLabel(Card.Rank rank) {
        return switch (rank) {
            case ACE -> "A";
            case KING -> "K";
            case QUEEN -> "Q";
            case JACK -> "J";
            default -> Integer.toString(rank.highValue());
        };
    }
}
