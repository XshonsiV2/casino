package com.xshonsi.cobbleroyale.client.ui.components;

import com.xshonsi.cobbleroyale.client.render.textures.RoyaleIcons;
import com.xshonsi.cobbleroyale.client.ui.animation.UiMotion;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

/**
 * Reusable Casinomon Royale interactive button supporting every required state:
 * Normal, Hover, Pressed, Selected, Disabled, Waiting, and Error, with optional
 * custom pixel-art icon and smooth time-based hover interpolation.
 */
public final class RoyaleButton extends Button {
    private int fillColor;
    private int activeTextColor;
    private final RoyaleIcons icon;
    private final UiMotion motion;
    private Supplier<ControlVisualState> stateOverride;
    private float hoverBlend;
    private boolean pressed;

    public RoyaleButton(int x, int y, int width, int height, Component label, OnPress onPress,
                        int fillColor, RoyaleIcons icon, UiMotion motion) {
        this(x, y, width, height, label, onPress, fillColor, RoyalePalette.TEXT_PRIMARY, icon, motion);
    }

    public RoyaleButton(int x, int y, int width, int height, Component label, OnPress onPress,
                        int fillColor, int activeTextColor, RoyaleIcons icon, UiMotion motion) {
        super(x, y, width, height, label, onPress, DEFAULT_NARRATION);
        this.fillColor = fillColor;
        this.activeTextColor = activeTextColor;
        this.icon = icon;
        this.motion = motion;
    }

    public void setStyle(int fillColor, int activeTextColor) {
        this.fillColor = fillColor;
        this.activeTextColor = activeTextColor;
    }

    public RoyaleButton withStateOverride(Supplier<ControlVisualState> override) {
        this.stateOverride = override;
        return this;
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        pressed = true;
        super.onClick(mouseX, mouseY);
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        pressed = false;
        super.onRelease(mouseX, mouseY);
    }

    private ControlVisualState resolveState() {
        if (stateOverride != null) {
            ControlVisualState overridden = stateOverride.get();
            if (overridden != null) {
                return overridden;
            }
        }
        if (!active) {
            return ControlVisualState.DISABLED;
        }
        if (pressed && isHoveredOrFocused()) {
            return ControlVisualState.PRESSED;
        }
        if (isHoveredOrFocused()) {
            return ControlVisualState.HOVER;
        }
        return ControlVisualState.NORMAL;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!isHoveredOrFocused()) {
            pressed = false;
        }
        ControlVisualState state = resolveState();
        float targetHover = (state == ControlVisualState.HOVER || state == ControlVisualState.SELECTED
                || state == ControlVisualState.PRESSED) ? 1.0F : 0.0F;
        if (motion == null || motion.isReducedMotion()) {
            hoverBlend = targetHover;
        } else {
            hoverBlend = UiMotion.approach(hoverBlend, targetHover, motion.dt() * 8.0F);
        }

        UiRect bounds = new UiRect(getX(), getY(), getWidth(), getHeight());
        RoyaleChrome.drawButtonSurface(graphics, bounds, fillColor, state, hoverBlend, motion);

        Font font = Minecraft.getInstance().font;
        int textColor = state == ControlVisualState.DISABLED ? RoyalePalette.TEXT_MUTED : activeTextColor;
        int yOffset = state == ControlVisualState.PRESSED ? 1 : 0;
        String text = getMessage().getString();
        boolean hasText = !text.isEmpty();

        if (icon != null && (!hasText || getWidth() >= font.width(text) + 22)) {
            int iconSize = Math.min(12, Math.max(8, getHeight() - 5));
            if (!hasText) {
                icon.draw(graphics, getX() + (getWidth() - iconSize) / 2,
                        getY() + (getHeight() - iconSize) / 2 + yOffset, iconSize);
                return;
            }
            int textW = Math.min(font.width(text), getWidth() - iconSize - 10);
            int totalW = iconSize + 3 + textW;
            int startX = getX() + Math.max(3, (getWidth() - totalW) / 2);
            icon.draw(graphics, startX, getY() + (getHeight() - iconSize) / 2 + yOffset, iconSize);
            RoyaleChrome.drawFit(graphics, font, text, startX + iconSize + 3,
                    getY() + (getHeight() - font.lineHeight) / 2 + yOffset,
                    Math.max(6, getRight() - (startX + iconSize + 5)), textColor, false);
            return;
        }

        RoyaleChrome.drawReadout(graphics, font, text,
                new UiRect(getX() + 2, getY() + 1 + yOffset, getWidth() - 4, getHeight() - 2),
                textColor, 1.0F);
    }
}
