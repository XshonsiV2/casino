package com.xshonsi.cobbleroyale.client.screen.grand;

import com.xshonsi.cobbleroyale.game.v3.core.CardCode;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.limbo.LimboRound;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameControl;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.Action;
import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.Connection;
import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.Icon;
import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.Meter;
import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.Tile;
import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.TileState;

/**
 * Pure client-side adapter projecting authoritative {@link MinigameSnapshotPayload} data into
 * Codex's {@link GrandPresentation} model for all 12 Grand V3 minigames.
 * Respects strict server privacy, tile counts ({@code <= game.tiles()}), and the 4-control bar cap.
 */
public final class GrandPresentationAdapter {
    private static final int[] LIMBO_PRESETS = {125, 150, 200, 300, 500, 1000, 2500, 5000};

    private GrandPresentationAdapter() {}

    public static GrandLayout.Game layoutGame(String gameId) {
        if (gameId == null) {
            return null;
        }
        for (GrandLayout.Game g : GrandLayout.Game.values()) {
            if (g.id().equals(gameId)) {
                return g;
            }
        }
        return null;
    }

    public static GrandPresentation adapt(
            GrandLayout.Game game,
            MinigameSnapshotPayload snap,
            int limboPresetIndex,
            Runnable limboStepDown,
            Runnable limboStepUp,
            BiConsumer<String, String> submitAction,
            Component errorOverride
    ) {
        if (snap == null) {
            return GrandPresentation.awaiting();
        }
        Map<String, String> pub = snap.publicFields();
        Map<String, String> priv = snap.privateFields();
        boolean seated = snap.seated();
        String phase = snap.phase();

        Component points = Component.translatable("casino.cobbleroyale.v3.points.session",
                Integer.toString(snap.sessionPoints()));
        Component status = errorOverride != null ? errorOverride : buildStatus(snap);
        Connection conn = errorOverride != null ? Connection.ERROR : Connection.CONNECTED;

        List<Tile> tiles = buildTiles(game, snap, limboPresetIndex, submitAction);
        List<Action> controls = buildControls(game, snap, limboPresetIndex, limboStepDown, limboStepUp, submitAction);
        Meter meter = buildMeter(game, snap, limboPresetIndex);

        return new GrandPresentation(conn, true, false, status, points, tiles, controls, meter);
    }

    public static int limboBasisForPreset(int index) {
        return LIMBO_PRESETS[Math.floorMod(index, LIMBO_PRESETS.length)];
    }

    public static int limboPresetCount() {
        return LIMBO_PRESETS.length;
    }

    private static Component buildStatus(MinigameSnapshotPayload snap) {
        if (!snap.lines().isEmpty()) {
            return snap.lines().getLast().component();
        }
        return Component.translatable("casino.cobbleroyale.v3.phase." + snap.phase());
    }

    private static boolean hasControl(MinigameSnapshotPayload snap, String actionId) {
        for (MinigameControl c : snap.controls()) {
            if (c.actionId().equals(actionId)) {
                return true;
            }
        }
        return false;
    }

    private static List<Tile> buildTiles(GrandLayout.Game game, MinigameSnapshotPayload snap,
                                         int limboPresetIndex, BiConsumer<String, String> submit) {
        Map<String, String> pub = snap.publicFields();
        Map<String, String> priv = snap.privateFields();
        boolean canPlay = snap.seated();
        String phase = snap.phase();

        return switch (game) {
            case COIN_FLIP -> {
                String landed = pub.getOrDefault("result_side", "");
                String selected = pub.getOrDefault("selected_side", "");
                boolean canFlip = canPlay && hasControl(snap, "flip");
                TileState crownSt = "crown".equals(landed) ? TileState.REVEALED
                        : "crown".equals(selected) ? TileState.SELECTED : TileState.DISPLAY;
                TileState crestSt = "crest".equals(landed) ? TileState.REVEALED
                        : "crest".equals(selected) ? TileState.SELECTED : TileState.DISPLAY;
                Action flipCrown = canFlip ? new Action(Component.literal("Crown"), true,
                        () -> submit.accept("flip", "crown")) : null;
                Action flipCrest = canFlip ? new Action(Component.literal("Crest"), true,
                        () -> submit.accept("flip", "crest")) : null;
                yield List.of(
                        new Tile(Component.literal("Crown"), Icon.CROWN, crownSt, flipCrown),
                        new Tile(Component.literal("Crest"), Icon.SUN, crestSt, flipCrest)
                );
            }
            case HILO -> {
                boolean canGuess = canPlay && hasControl(snap, "guess");
                String curCard = snap.publicCards().isEmpty() ? "" : prettyCode(snap.publicCards().getFirst());
                Tile higher = new Tile(Component.literal("Higher"), Icon.UP,
                        canGuess ? TileState.SELECTED : TileState.DISPLAY,
                        canGuess ? new Action(Component.literal("Higher"), true, () -> submit.accept("guess", "higher")) : null);
                Tile current = curCard.isEmpty()
                        ? new Tile(Component.empty(), Icon.CARD_BACK, TileState.HIDDEN, null)
                        : new Tile(Component.literal(curCard), Icon.DIAMOND, TileState.REVEALED, null);
                Tile lower = new Tile(Component.literal("Lower"), Icon.DOWN,
                        canGuess ? TileState.SELECTED : TileState.DISPLAY,
                        canGuess ? new Action(Component.literal("Lower"), true, () -> submit.accept("guess", "lower")) : null);
                yield List.of(higher, current, lower);
            }
            case CHUCK_A_LUCK -> {
                List<Tile> list = new ArrayList<>(9);
                String[] dice = pub.getOrDefault("dice", "").split(",");
                for (int i = 0; i < 3; i++) {
                    int face = parseIntSafe(i < dice.length ? dice[i] : "", 0);
                    if (face >= 1 && face <= 6) {
                        list.add(new Tile(Component.literal(Integer.toString(face)), dieIcon(face), TileState.REVEALED, null));
                    } else {
                        list.add(new Tile(Component.empty(), Icon.LOCK, TileState.HIDDEN, null));
                    }
                }
                boolean canSelect = canPlay && hasControl(snap, "select_number");
                int ownFace = parseIntSafe(priv.getOrDefault("own_selection", ""), 0);
                for (int face = 1; face <= 6; face++) {
                    String fStr = Integer.toString(face);
                    TileState st = face == ownFace ? TileState.SELECTED : TileState.DISPLAY;
                    Action act = canSelect ? new Action(Component.literal("#" + fStr), true,
                            () -> submit.accept("select_number", fStr)) : null;
                    list.add(new Tile(Component.literal(fStr), dieIcon(face), st, act));
                }
                yield list;
            }
            case RED_DOG -> {
                List<String> cards = snap.publicCards();
                Tile low = cards.size() >= 1
                        ? new Tile(Component.literal(prettyCode(cards.get(0))), Icon.DIAMOND, TileState.DISPLAY, null)
                        : new Tile(Component.empty(), Icon.CARD_BACK, TileState.HIDDEN, null);
                Tile mid;
                if (cards.size() >= 3) {
                    boolean won = "in_spread".equals(pub.get("outcome")) || "pair_triple".equals(pub.get("outcome"));
                    mid = new Tile(Component.literal(prettyCode(cards.get(2))), won ? Icon.CHECK : Icon.STAR,
                            TileState.REVEALED, null);
                } else if (pub.containsKey("spread")) {
                    boolean canDraw = canPlay && hasControl(snap, "draw_third");
                    mid = new Tile(Component.literal("Spread " + pub.get("spread")), Icon.CARD_BACK,
                            canDraw ? TileState.SELECTED : TileState.HIDDEN,
                            canDraw ? new Action(Component.translatable("casino.cobbleroyale.v3.action.draw_third"),
                                    true, () -> submit.accept("draw_third", "")) : null);
                } else {
                    mid = new Tile(Component.empty(), Icon.CARD_BACK, TileState.HIDDEN, null);
                }
                Tile high = cards.size() >= 2
                        ? new Tile(Component.literal(prettyCode(cards.get(1))), Icon.DIAMOND, TileState.DISPLAY, null)
                        : new Tile(Component.empty(), Icon.CARD_BACK, TileState.HIDDEN, null);
                yield List.of(low, mid, high);
            }
            case FAN_TAN -> {
                List<Tile> list = new ArrayList<>(4);
                boolean canSelect = canPlay && hasControl(snap, "select_sector");
                int own = parseIntSafe(priv.getOrDefault("own_sector", ""), 0);
                int winner = parseIntSafe(pub.getOrDefault("winning_sector", ""), 0);
                for (int s = 1; s <= 4; s++) {
                    String sStr = Integer.toString(s);
                    TileState st = s == winner ? TileState.REVEALED
                            : s == own ? TileState.SELECTED : TileState.DISPLAY;
                    Action act = canSelect ? new Action(Component.literal("Sector " + sStr), true,
                            () -> submit.accept("select_sector", sStr)) : null;
                    list.add(new Tile(Component.literal(sStr), s == winner ? Icon.CHECK : Icon.STAR, st, act));
                }
                yield list;
            }
            case ANDAR_BAHAR -> {
                List<Tile> list = new ArrayList<>(15);
                for (int i = 0; i < 15; i++) {
                    list.add(new Tile(Component.empty(), null, TileState.EMPTY, null));
                }
                List<String> cards = snap.publicCards();
                if (!cards.isEmpty()) {
                    list.set(2, new Tile(Component.literal(prettyCode(cards.getFirst())), Icon.CROWN, TileState.REVEALED, null));
                } else {
                    list.set(2, new Tile(Component.empty(), Icon.CARD_BACK, TileState.HIDDEN, null));
                }
                boolean canSelect = canPlay && hasControl(snap, "select_side");
                String ownSide = priv.getOrDefault("own_side", "");
                String matched = pub.getOrDefault("matched_side", "");
                // Row 1 (5..9): Andar wing; Row 2 (10..14): Bahar wing
                list.set(5, new Tile(Component.literal("Andar (" + pub.getOrDefault("andar_count", "0") + ")"),
                        "andar".equals(matched) ? Icon.CHECK : Icon.STAR,
                        "andar".equals(matched) ? TileState.REVEALED : "andar".equals(ownSide) ? TileState.SELECTED : TileState.DISPLAY,
                        canSelect ? new Action(Component.literal("Andar"), true, () -> submit.accept("select_side", "andar")) : null));
                list.set(10, new Tile(Component.literal("Bahar (" + pub.getOrDefault("bahar_count", "0") + ")"),
                        "bahar".equals(matched) ? Icon.CHECK : Icon.STAR,
                        "bahar".equals(matched) ? TileState.REVEALED : "bahar".equals(ownSide) ? TileState.SELECTED : TileState.DISPLAY,
                        canSelect ? new Action(Component.literal("Bahar"), true, () -> submit.accept("select_side", "bahar")) : null));
                // Show most recent revealed cards in slots 6..9 and 11..14
                int aSlot = 6;
                int bSlot = 11;
                String firstSide = pub.getOrDefault("first_visible_side", pub.getOrDefault("starting_side", "andar"));
                boolean andarTurn = "andar".equals(firstSide);
                for (int i = 1; i < cards.size(); i++) {
                    String label = prettyCode(cards.get(i));
                    if (andarTurn && aSlot <= 9) {
                        list.set(aSlot++, new Tile(Component.literal(label), Icon.DIAMOND, TileState.DISPLAY, null));
                    } else if (!andarTurn && bSlot <= 14) {
                        list.set(bSlot++, new Tile(Component.literal(label), Icon.DIAMOND, TileState.DISPLAY, null));
                    }
                    andarTurn = !andarTurn;
                }
                yield list;
            }
            case BOULE -> {
                List<Tile> list = new ArrayList<>(9);
                boolean canSelect = canPlay && hasControl(snap, "select_zone");
                String ownZone = priv.getOrDefault("own_zone", "");
                int winner = parseIntSafe(pub.getOrDefault("winning_sector", ""), 0);
                for (int n = 1; n <= 9; n++) {
                    String zoneId = "number:" + n;
                    TileState st = n == winner ? TileState.REVEALED
                            : zoneId.equals(ownZone) ? TileState.SELECTED : TileState.DISPLAY;
                    Icon icon = n == winner ? Icon.BALL : (n == 5 ? Icon.CROWN : Icon.STAR);
                    Action act = canSelect ? new Action(Component.literal("#" + n), true,
                            () -> submit.accept("select_zone", zoneId)) : null;
                    list.add(new Tile(Component.literal(Integer.toString(n)), icon, st, act));
                }
                yield list;
            }
            case STUD -> {
                List<Tile> list = new ArrayList<>(10);
                List<String> dealer = snap.publicCards();
                for (int i = 0; i < 5; i++) {
                    if (i < dealer.size()) {
                        list.add(new Tile(Component.literal(prettyCode(dealer.get(i))), Icon.CROWN, TileState.REVEALED, null));
                    } else if (!MinigamePhase.LOBBY.equals(phase)) {
                        list.add(new Tile(Component.empty(), Icon.LOCK, TileState.HIDDEN, null));
                    } else {
                        list.add(new Tile(Component.empty(), null, TileState.EMPTY, null));
                    }
                }
                List<String> own = snap.privateCards();
                for (int i = 0; i < 5; i++) {
                    if (i < own.size()) {
                        list.add(new Tile(Component.literal(prettyCode(own.get(i))), Icon.DIAMOND, TileState.SELECTED, null));
                    } else {
                        list.add(new Tile(Component.empty(), null, TileState.EMPTY, null));
                    }
                }
                yield list;
            }
            case MINES -> {
                List<Tile> list = new ArrayList<>(25);
                String mask = pub.getOrDefault("board_mask", ".".repeat(25));
                boolean canReveal = canPlay && hasControl(snap, "reveal");
                for (int i = 0; i < 25; i++) {
                    char c = i < mask.length() ? mask.charAt(i) : '.';
                    if (c == 'S') {
                        list.add(new Tile(Component.empty(), Icon.DIAMOND, TileState.REVEALED, null));
                    } else if (c == 'H') {
                        list.add(new Tile(Component.empty(), Icon.DANGER, TileState.ERROR, null));
                    } else {
                        String idxStr = Integer.toString(i);
                        Action act = canReveal ? new Action(Component.literal("Tile " + (i + 1)), true,
                                () -> submit.accept("reveal", idxStr)) : null;
                        list.add(new Tile(Component.empty(), Icon.COVER,
                                canReveal ? TileState.DISPLAY : TileState.HIDDEN, act));
                    }
                }
                yield list;
            }
            case LIMBO -> {
                int targetBasis = parseIntSafe(pub.getOrDefault("target_basis", ""),
                        limboBasisForPreset(limboPresetIndex));
                String resStr = pub.get("result_basis");
                Tile targetTile = new Tile(Component.literal("x" + LimboRound.formatBasis(targetBasis)),
                        Icon.TARGET, TileState.SELECTED, null);
                Tile resultTile;
                if (resStr != null && !resStr.isEmpty()) {
                    int resBasis = parseIntSafe(resStr, 100);
                    boolean hit = "hit".equals(pub.get("outcome"));
                    resultTile = new Tile(Component.literal("x" + LimboRound.formatBasis(resBasis)),
                            hit ? Icon.CHECK : Icon.DANGER, hit ? TileState.REVEALED : TileState.ERROR, null);
                } else {
                    resultTile = new Tile(Component.literal("?"), Icon.STAR, TileState.DISPLAY, null);
                }
                yield List.of(targetTile, resultTile);
            }
            case CRASH -> {
                String altStr = pub.get("current_altitude_basis");
                if (altStr != null && !altStr.isEmpty()) {
                    int alt = parseIntSafe(altStr, 100);
                    boolean crashed = "crashed".equals(pub.get("outcome"));
                    yield List.of(new Tile(
                            Component.literal("x" + LimboRound.formatBasis(alt)),
                            crashed ? Icon.DANGER : Icon.ROCKET,
                            crashed ? TileState.ERROR : TileState.REVEALED,
                            null));
                }
                yield List.of(new Tile(Component.literal("Ready"), Icon.ROCKET, TileState.DISPLAY, null));
            }
            case OMAHA -> {
                List<Tile> list = new ArrayList<>(10);
                List<String> board = snap.publicCards();
                for (int i = 0; i < 5; i++) {
                    if (i < board.size()) {
                        list.add(new Tile(Component.literal(prettyCode(board.get(i))), Icon.STAR, TileState.REVEALED, null));
                    } else if (!MinigamePhase.LOBBY.equals(phase)) {
                        list.add(new Tile(Component.empty(), Icon.LOCK, TileState.HIDDEN, null));
                    } else {
                        list.add(new Tile(Component.empty(), null, TileState.EMPTY, null));
                    }
                }
                List<String> hole = snap.privateCards();
                for (int i = 0; i < 4; i++) {
                    if (i < hole.size()) {
                        list.add(new Tile(Component.literal(prettyCode(hole.get(i))), Icon.DIAMOND, TileState.SELECTED, null));
                    } else {
                        list.add(new Tile(Component.empty(), null, TileState.EMPTY, null));
                    }
                }
                String pot = pub.getOrDefault("pot", "");
                if (!pot.isEmpty()) {
                    list.add(new Tile(Component.literal("Pot " + pot), Icon.CROWN, TileState.DISPLAY, null));
                } else {
                    list.add(new Tile(Component.empty(), null, TileState.EMPTY, null));
                }
                yield list;
            }
        };
    }

    private static List<Action> buildControls(GrandLayout.Game game, MinigameSnapshotPayload snap,
                                              int limboPresetIndex, Runnable limboStepDown, Runnable limboStepUp,
                                              BiConsumer<String, String> submit) {
        List<Action> actions = new ArrayList<>(GrandLayout.CONTROLS);
        if (!snap.seated()) {
            if (hasControl(snap, "join")) {
                actions.add(new Action(Component.translatable("casino.cobbleroyale.action.join"), true,
                        () -> submit.accept("join", "")));
            }
            return actions;
        }

        if (game == GrandLayout.Game.LIMBO && hasControl(snap, "launch")) {
            int basis = limboBasisForPreset(limboPresetIndex);
            actions.add(new Action(Component.literal("- Target"), true, limboStepDown));
            actions.add(new Action(Component.literal("+ Target"), true, limboStepUp));
            actions.add(new Action(Component.literal("Launch " + LimboRound.formatBasis(basis)), true,
                    () -> submit.accept("launch", Integer.toString(basis))));
            actions.add(new Action(Component.translatable("casino.cobbleroyale.action.leave"), true,
                    () -> submit.accept("leave", "")));
            return actions;
        }

        if (game == GrandLayout.Game.BOULE && hasControl(snap, "select_zone")) {
            actions.add(new Action(Component.translatable("casino.cobbleroyale.bet.red"), true,
                    () -> submit.accept("select_zone", "outside:red")));
            actions.add(new Action(Component.translatable("casino.cobbleroyale.bet.black"), true,
                    () -> submit.accept("select_zone", "outside:black")));
            if (hasControl(snap, "spin_now")) {
                actions.add(new Action(Component.translatable("casino.cobbleroyale.v3.action.spin_now"), true,
                        () -> submit.accept("spin_now", "")));
            } else {
                actions.add(new Action(Component.translatable("casino.cobbleroyale.bet.even"), true,
                        () -> submit.accept("select_zone", "outside:even")));
            }
            actions.add(new Action(Component.translatable("casino.cobbleroyale.action.leave"), true,
                    () -> submit.accept("leave", "")));
            return actions;
        }

        // Priority-ordered non-tile controls capped cleanly at GrandLayout.CONTROLS (4)
        for (MinigameControl ctrl : snap.controls()) {
            if (actions.size() >= GrandLayout.CONTROLS - 1) {
                break;
            }
            String id = ctrl.actionId();
            if ("leave".equals(id) || "join".equals(id)) {
                continue;
            }
            // Tile-bound selectors are already directly clickable on the grid
            if (("flip".equals(id) && game == GrandLayout.Game.COIN_FLIP)
                    || ("guess".equals(id) && game == GrandLayout.Game.HILO)
                    || ("select_number".equals(id) && game == GrandLayout.Game.CHUCK_A_LUCK)
                    || ("select_sector".equals(id) && game == GrandLayout.Game.FAN_TAN)
                    || ("select_side".equals(id) && game == GrandLayout.Game.ANDAR_BAHAR)
                    || ("reveal".equals(id) && game == GrandLayout.Game.MINES)) {
                continue;
            }
            String optionToSend = ctrl.optionHint();
            if ("raise".equals(id)) {
                optionToSend = snap.publicFields().getOrDefault("min_raise_to", "40");
            }
            String finalOpt = optionToSend;
            Component label = ctrl.optionHint().isEmpty() || "raise".equals(id)
                    ? ctrl.label().component()
                    : Component.literal(ctrl.label().component().getString() + " " + ctrl.optionHint());
            actions.add(new Action(label, true, () -> submit.accept(id, finalOpt)));
        }

        if (actions.size() < GrandLayout.CONTROLS && hasControl(snap, "leave")) {
            actions.add(new Action(Component.translatable("casino.cobbleroyale.action.leave"), true,
                    () -> submit.accept("leave", "")));
        }
        return actions;
    }

    private static Meter buildMeter(GrandLayout.Game game, MinigameSnapshotPayload snap, int limboPresetIndex) {
        Map<String, String> pub = snap.publicFields();
        if (game == GrandLayout.Game.LIMBO) {
            int targetBasis = parseIntSafe(pub.getOrDefault("target_basis", ""), limboBasisForPreset(limboPresetIndex));
            double normTarget = normalizeLogScale(targetBasis, 100, 10_000);
            List<Double> samples = new ArrayList<>(1);
            if (pub.containsKey("result_basis")) {
                samples.add(normalizeLogScale(parseIntSafe(pub.get("result_basis"), 100), 100, 10_000));
            }
            return new Meter(samples, normTarget);
        }
        if (game == GrandLayout.Game.CRASH) {
            int alt = parseIntSafe(pub.getOrDefault("current_altitude_basis", ""), 100);
            double norm = normalizeLogScale(alt, 100, 10_000);
            List<Double> curve = new ArrayList<>(16);
            for (int i = 0; i <= 15; i++) {
                double t = i / 15.0;
                curve.add(Math.clamp(norm * t * t, 0.0, 1.0));
            }
            return new Meter(curve, null);
        }
        return null;
    }

    private static double normalizeLogScale(int value, int min, int max) {
        int clamped = Math.clamp(value, min, max);
        double num = Math.log((double) clamped / min);
        double den = Math.log((double) max / min);
        return Math.clamp(den <= 0 ? 0.0 : num / den, 0.0, 1.0);
    }

    private static String prettyCode(String code) {
        try {
            return CardCode.pretty(CardCode.decode(code));
        } catch (IllegalArgumentException ignored) {
            return code;
        }
    }

    private static Icon dieIcon(int face) {
        return switch (face) {
            case 1 -> Icon.DIE_ONE;
            case 2 -> Icon.DIE_TWO;
            case 3 -> Icon.DIE_THREE;
            case 4 -> Icon.DIE_FOUR;
            case 5 -> Icon.DIE_FIVE;
            case 6 -> Icon.DIE_SIX;
            default -> Icon.STAR;
        };
    }

    private static int parseIntSafe(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
