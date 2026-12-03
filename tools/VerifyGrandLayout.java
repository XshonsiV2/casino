import com.xshonsi.cobbleroyale.client.screen.grand.GrandLayout;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;

import java.util.ArrayList;

public final class VerifyGrandLayout {
    public static void main(String[] args) {
        int checked = 0;
        int[][] screens = {{854, 480}, {1280, 720}, {1920, 1080}, {1440, 900}, {2560, 1080}};
        for (int[] screen : screens) {
            for (int scale = 1; scale <= 4; scale++) {
                int width = Math.ceilDiv(screen[0], scale);
                int height = Math.ceilDiv(screen[1], scale);
                for (GrandLayout.Game game : GrandLayout.Game.values()) {
                    GrandLayout ui = GrandLayout.calculate(width, height, game);
                    check(new UiRect(0, 0, width, height).containsRect(ui.shell()), game);
                    check(ui.tiles().size() == game.tiles(), game);
                    check(ui.controls().size() == GrandLayout.CONTROLS, game);
                    for (UiRect tile : ui.tiles()) {
                        check(ui.stage().containsRect(tile) && tile.height() >= 8, game);
                        check(!tile.overlaps(ui.meter()), game);
                    }
                    var regions = new ArrayList<>(ui.tiles());
                    regions.addAll(ui.controls());
                    regions.add(ui.header());
                    regions.add(ui.readout());
                    if (!ui.meter().isEmpty()) {
                        regions.add(ui.meter());
                    }
                    for (int i = 0; i < regions.size(); i++) {
                        UiRect item = regions.get(i);
                        check(!item.isEmpty() && ui.shell().containsRect(item), game);
                        for (int j = 0; j < i; j++) {
                            check(!item.overlaps(regions.get(j)), game);
                        }
                    }
                    checked++;
                }
            }
        }
        System.out.println("Grand UI: " + checked + " layout configurations verified.");
    }

    private static void check(boolean condition, GrandLayout.Game game) {
        if (!condition) {
            throw new AssertionError(game.id());
        }
    }
}
