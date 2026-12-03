package com.xshonsi.cobbleroyale.client.screen;

import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;

public final class TableStage {
    public record Area(int x, int y, int width, int height) {
        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }

        public boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < right() && mouseY >= y && mouseY < bottom();
        }
    }

    public record Motion(int phase, int result, float progress) {
        public static Motion at(CasinoBlockEntity table, float partialTick, boolean animate) {
            if (table == null || (!animate && table.visualPhase() == 1)) {
                return new Motion(0, -1, 0);
            }
            int duration = table.visualDuration() > 0 ? table.visualDuration() : 40;
            return new Motion(table.visualPhase(), table.visualResult(), (table.visualTicks() + partialTick) / duration);
        }

        public int revealed() {
            return phase == 2 ? result : -1;
        }
    }

    private TableStage() {}
}
