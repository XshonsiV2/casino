package com.xshonsi.cobbleroyale.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** A paged modal within the table screen, so reading the rules keeps the session open. */
public final class CasinoRulesPanel {
    public static final String PREFIX = "casino.cobbleroyale.rules.";
    public static final Component TITLE = Component.translatable(PREFIX + "title");
    private boolean open;
    private int page;
    private int lastPage;
    private UiRect frame = UiRect.EMPTY;

    public boolean isOpen() {
        return open;
    }

    public void toggle() {
        open = !open;
        page = 0;
    }

    public void render(GuiGraphics graphics, Font font, int width, int height, Component gameTitle,
                       String gameId, List<TableText> snapshotLines) {
        frame = new UiRect(Math.max(4, (width - 368) / 2), Math.max(4, (height - 204) / 2),
                Math.min(368, width - 8), Math.min(204, height - 8));
        List<Component> paragraphs = new ArrayList<>();
        paragraphs.add(Component.translatable(PREFIX + gameId + ".play"));
        paragraphs.add(Component.translatable(PREFIX + gameId + ".payout"));
        snapshotLines.stream().filter(line -> line.key().startsWith(PREFIX)).map(TableText::component)
                .forEach(paragraphs::add);
        paragraphs.add(Component.translatable(PREFIX + "gross"));

        List<FormattedCharSequence> wrapped = new ArrayList<>();
        for (Component paragraph : paragraphs) {
            wrapped.addAll(font.split(paragraph, frame.width() - 22));
            wrapped.add(FormattedCharSequence.EMPTY);
        }
        wrapped.removeLast();
        int linesPerPage = Math.max(1, (frame.height() - 46) / 11);
        lastPage = Math.max(0, (wrapped.size() - 1) / linesPerPage);
        page = Math.min(page, lastPage);

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 700);
        graphics.fill(0, 0, width, height, 0xE20A0C14);
        graphics.fill(frame.x(), frame.y(), frame.right(), frame.bottom(), 0xFFB99654);
        graphics.fill(frame.x() + 1, frame.y() + 1, frame.right() - 1, frame.bottom() - 1, 0xFF101828);
        Component title = Component.translatable(PREFIX + "game_title", gameTitle);
        graphics.drawString(font, font.substrByWidth(title, frame.width() - 40).getString(),
                frame.x() + 10, frame.y() + 9, 0xFFFFD98C, true);
        graphics.drawString(font, "×", frame.right() - 17, frame.y() + 8, 0xFFFFFFFF, true);
        int first = page * linesPerPage;
        for (int i = first; i < Math.min(first + linesPerPage, wrapped.size()); i++) {
            graphics.drawString(font, wrapped.get(i), frame.x() + 10,
                    frame.y() + 25 + (i - first) * 11, 0xFFF6EDD9, false);
        }
        if (lastPage > 0) {
            int y = frame.bottom() - 15;
            graphics.drawCenteredString(font, (page + 1) + " / " + (lastPage + 1), frame.centerX(), y, 0xFFDDCBAA);
            graphics.drawString(font, "◀", frame.x() + 12, y, page > 0 ? 0xFFFFFFFF : 0xFF847D72, true);
            graphics.drawString(font, "▶", frame.right() - 20, y, page < lastPage ? 0xFFFFFFFF : 0xFF847D72, true);
        }
        graphics.pose().popPose();
    }

    public boolean click(double x, double y, int button) {
        if (!open) {
            return false;
        }
        if (button == 0 && frame.contains(x, y)) {
            if (x >= frame.right() - 30 && y < frame.y() + 24) {
                toggle();
            } else if (y >= frame.bottom() - 22) {
                page += x < frame.centerX() ? -1 : 1;
            }
        }
        page = Math.clamp(page, 0, lastPage);
        return true;
    }

    public boolean key(int key) {
        if (!open) {
            return false;
        }
        if (key == InputConstants.KEY_ESCAPE || key == InputConstants.KEY_F1) {
            toggle();
        } else if (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_PAGEUP) {
            page = Math.max(0, page - 1);
        } else if (key == InputConstants.KEY_RIGHT || key == InputConstants.KEY_PAGEDOWN) {
            page = Math.min(lastPage, page + 1);
        }
        return true;
    }
}
