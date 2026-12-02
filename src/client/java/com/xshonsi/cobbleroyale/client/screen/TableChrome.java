package com.xshonsi.cobbleroyale.client.screen;

import net.minecraft.client.gui.GuiGraphics;

final class TableChrome {
    private static final int SHADOW = 0xff161221;

    private TableChrome() {}

    static void panel(GuiGraphics graphics, TableStage.Area area, int face, int trim) {
        int x = area.x();
        int y = area.y();
        int right = area.right();
        int bottom = area.bottom();
        graphics.fill(x + 2, y + 2, right + 2, bottom + 2, SHADOW);
        graphics.fill(x + 2, y, right - 2, bottom, trim);
        graphics.fill(x, y + 2, right, bottom - 2, trim);
        graphics.fill(x + 2, y + 2, right - 2, bottom - 2, face);
        graphics.fill(x + 3, y + 1, right - 3, y + 2, mix(trim, 0xffffff, 3));
        graphics.fill(x + 3, bottom - 2, right - 3, bottom - 1, mix(trim, 0, 2));
    }

    static void button(GuiGraphics graphics, TableStage.Area area, int face, boolean highlighted) {
        panel(graphics, area, face, highlighted ? TableStage.GOLD : mix(face, 0, 5));
        int x = area.x();
        int y = area.y();
        int right = area.right();
        int bottom = area.bottom();
        graphics.fill(x + 3, y + 2, right - 3, y + 4, mix(face, 0xffffff, 3));
        graphics.fill(x + 2, y + 4, x + 3, bottom - 4, mix(face, 0xffffff, 3));
        graphics.fill(x + 3, bottom - 4, right - 3, bottom - 2, mix(face, 0, 3));
        graphics.fill(right - 3, y + 4, right - 2, bottom - 4, mix(face, 0, 2));
    }

    static int mix(int color, int toward, int eighths) {
        int red = ((color >>> 16 & 255) * (8 - eighths) + (toward >>> 16 & 255) * eighths) / 8;
        int green = ((color >>> 8 & 255) * (8 - eighths) + (toward >>> 8 & 255) * eighths) / 8;
        int blue = ((color & 255) * (8 - eighths) + (toward & 255) * eighths) / 8;
        return 0xff000000 | red << 16 | green << 8 | blue;
    }
}
