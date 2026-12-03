import com.xshonsi.cobbleroyale.game.roulette.RouletteBoardGeometry;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;

import java.util.Locale;

/** Exports the canonical coordinates and wheel order for the physical table textures. */
final class CasinoArtLayout {
    public static void main(String[] args) {
        export("european_roulette", RouletteRules.european());
        export("american_roulette", RouletteRules.american());
    }

    private static void export(String name, RouletteRules rules) {
        var geometry = RouletteBoardGeometry.normalized(rules.doubleZero());
        System.out.println(name);
        for (var pocket : RouletteGame.wheelOrder(rules.doubleZero())) {
            System.out.printf("wheel %s %s%n", pocket.uiLabel(), pocket.color());
        }
        for (var cell : geometry.layout().cells()) {
            box("inside", cell.pocket().uiLabel(), cell.pocket().color().name(),
                    cell.x0(), cell.y0(), cell.x1(), cell.y1());
        }
        for (var cell : geometry.outsideBoxes()) {
            box("outside", cell.outside().name(), cell.outside().name(),
                    cell.x0(), cell.y0(), cell.x1(), cell.y1());
        }
    }

    private static void box(String kind, String name, String color, double x0, double y0, double x1, double y1) {
        System.out.printf(Locale.ROOT, "%s %s %s %.8f %.8f %.8f %.8f%n", kind, name, color,
                x0 / RouletteBoardGeometry.GRID_COLS, y0 / RouletteBoardGeometry.GRID_ROWS,
                x1 / RouletteBoardGeometry.GRID_COLS, y1 / RouletteBoardGeometry.GRID_ROWS);
    }
}
