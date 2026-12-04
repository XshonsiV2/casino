import com.xshonsi.cobbleroyale.client.screen.grand.GrandLayout;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;

import java.util.ArrayList;

public final class VerifyGrandLayout {
    public static void main(String[] args) {
        if (args.length == 3 && "--export".equals(args[0])) {
            export(Integer.parseInt(args[1]), Integer.parseInt(args[2]));
            return;
        }
        int checked = 0;
        int[][] screens = {{854, 480}, {1280, 720}, {1920, 1080}, {1440, 900}, {2560, 1080},
                {800, 480}, {2560, 1440}, {3440, 1440}};
        for (int[] screen : screens) {
            int auto = Math.min(screen[0] / 320, screen[1] / 240);
            for (int scale : new int[]{1, 2, 3, 4, auto}) {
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
                    regions.add(ui.previous());
                    regions.add(ui.next());
                    ui.captions().forEach(caption -> regions.add(caption.bounds()));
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

    private static void export(int width, int height) {
        for (GrandLayout.Game game : GrandLayout.Game.values()) {
            GrandLayout layout = GrandLayout.calculate(width, height, game);
            print(game, "shell", "", layout.shell());
            print(game, "stage", "", layout.stage());
            print(game, "header", "", layout.header());
            print(game, "readout", "", layout.readout());
            print(game, "meter", "", layout.meter());
            print(game, "pager", "‹", layout.previous());
            print(game, "pager", "›", layout.next());
            layout.tiles().forEach(tile -> print(game, "tile", "", tile));
            layout.controls().forEach(control -> print(game, "control", "", control));
            layout.captions().forEach(caption -> print(game, "caption", caption.key(), caption.bounds()));
        }
    }

    private static void print(GrandLayout.Game game, String role, String key, UiRect rect) {
        System.out.printf("%s\t%s\t%s\t%d\t%d\t%d\t%d%n", game.id(), role, key,
                rect.x(), rect.y(), rect.width(), rect.height());
    }

    private static void check(boolean condition, GrandLayout.Game game) {
        if (!condition) {
            throw new AssertionError(game.id());
        }
    }
}
