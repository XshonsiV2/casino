package com.xshonsi.cobbleroyale.client.screen.grand;

import com.xshonsi.cobbleroyale.game.v3.core.CardCode;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.crash.CrashRound;
import com.xshonsi.cobbleroyale.game.v3.limbo.LimboRound;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameControl;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.Action;
import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.ActionTone;
import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.Connection;
import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.Icon;
import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.Meter;
import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.Tile;
import static com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.TileState;

/**
 * Pure client-side adapter projecting authoritative {@link MinigameSnapshotPayload} data into
 * Codex's {@link GrandPresentation} model for all 12 Grand V3 minigames.
 * Recipient cards stay in this presentation. The view pages the server's authorized controls.
 */
public final class GrandPresentationAdapter {
    private static final int[] LIMBO_PRESETS = {125, 150, 200, 300, 500, 1000, 2500, 5000};
    private static final int MAX_CRASH_CURVE_POINTS = 48;

    /** Optional client-interpolated Crash telemetry strictly bounded to server-confirmed altitude. */
    public record CrashTelemetry(int displayAltitudeBasis, List<Double> samples) {
        public CrashTelemetry {
            samples = samples == null ? List.of() : List.copyOf(samples);
        }
    }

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
        return adapt(game, snap, limboPresetIndex, limboStepDown, limboStepUp, submitAction, errorOverride, null);
    }

    public static GrandPresentation adapt(
            GrandLayout.Game game,
            MinigameSnapshotPayload snap,
            int limboPresetIndex,
            Runnable limboStepDown,
            Runnable limboStepUp,
            BiConsumer<String, String> submitAction,
            Component errorOverride,
            CrashTelemetry crashTelemetry
    ) {
        if (snap == null) {
            return GrandPresentation.awaiting();
        }
        String wager = snap.publicFields().get("wager");
        String wallet = snap.privateFields().get("balance");
        boolean insufficient = "insufficient".equals(snap.privateFields().get("affordability"));
        boolean confirmed = "true".equals(snap.privateFields().get("economy_confirmed"));
        String economyStatus = resolveEconomyStatus(snap, wager);
        boolean practice = "practice".equals(economyStatus);
        boolean ecoWaiting = "funding".equals(economyStatus) || "saving".equals(economyStatus)
                || "starting".equals(economyStatus);
        String reserved = snap.publicFields().get("reserved_wager");
        Component points = practice || wager == null ? Component.empty()
                : reserved == null ? ui("cd_wager", formatCd(wager))
                : ui("cd_wager_reserve", formatCd(wager), formatCd(reserved));
        GrandPresentation.EconomyTone tone;
        Component headerBadge;
        Component statusOverride = null;
        switch (economyStatus) {
            case "practice" -> {
                tone = GrandPresentation.EconomyTone.PRACTICE;
                headerBadge = ui("practice");
            }
            case "funding" -> {
                tone = GrandPresentation.EconomyTone.PENDING;
                headerBadge = ui("eco_funding");
                statusOverride = Component.translatable("casino.cobbleroyale.v3.phase.funding");
            }
            case "saving" -> {
                tone = GrandPresentation.EconomyTone.PENDING;
                headerBadge = ui("eco_saving");
                statusOverride = Component.translatable("casino.cobbleroyale.v3.phase.saving");
            }
            case "starting" -> {
                tone = GrandPresentation.EconomyTone.PENDING;
                headerBadge = ui("eco_starting");
                statusOverride = Component.translatable("casino.cobbleroyale.economy.starting");
            }
            case "disabled" -> {
                tone = GrandPresentation.EconomyTone.ERROR;
                headerBadge = ui("eco_disabled");
                statusOverride = Component.translatable("casino.cobbleroyale.economy.disabled");
            }
            case "paused" -> {
                tone = GrandPresentation.EconomyTone.ERROR;
                headerBadge = ui("eco_paused");
                statusOverride = Component.translatable("casino.cobbleroyale.economy.paused");
            }
            case "storage_failed" -> {
                tone = GrandPresentation.EconomyTone.ERROR;
                headerBadge = ui("eco_storage_failed");
                statusOverride = Component.translatable("casino.cobbleroyale.economy.storage_failed");
            }
            case "provider_missing" -> {
                tone = GrandPresentation.EconomyTone.ERROR;
                headerBadge = ui("eco_provider_missing");
                statusOverride = Component.translatable("casino.cobbleroyale.economy.provider_missing");
            }
            case "provider_incompatible" -> {
                tone = GrandPresentation.EconomyTone.ERROR;
                headerBadge = ui("eco_provider_incompatible");
                statusOverride = Component.translatable("casino.cobbleroyale.economy.provider_incompatible");
            }
            case "config_error" -> {
                tone = GrandPresentation.EconomyTone.ERROR;
                headerBadge = ui("eco_config_error");
                statusOverride = Component.translatable("casino.cobbleroyale.economy.wager_unconfigured");
            }
            case "unavailable" -> {
                tone = GrandPresentation.EconomyTone.ERROR;
                headerBadge = ui("eco_unavailable");
                statusOverride = Component.translatable("casino.cobbleroyale.economy.unavailable");
            }
            default -> {
                if (insufficient) {
                    tone = GrandPresentation.EconomyTone.WARNING;
                    headerBadge = wallet != null ? ui("cd_insufficient", formatCd(wallet))
                            : wager != null ? ui("cd_wager", formatCd(wager)) : Component.empty();
                    if (MinigamePhase.LOBBY.equals(snap.phase())) {
                        statusOverride = Component.translatable("casino.cobbleroyale.wager.insufficient");
                    }
                } else if (confirmed) {
                    tone = GrandPresentation.EconomyTone.CONFIRMED;
                    headerBadge = wallet != null ? ui("cd_confirmed", formatCd(wallet))
                            : wager != null ? ui("cd_wager", formatCd(wager)) : Component.empty();
                } else {
                    tone = GrandPresentation.EconomyTone.NORMAL;
                    headerBadge = wallet != null ? ui("cd_balance", formatCd(wallet))
                            : wager != null ? ui("cd_wager", formatCd(wager)) : Component.empty();
                }
            }
        }
        Component status = errorOverride != null ? errorOverride
                : statusOverride != null ? statusOverride : buildStatus(game, snap, crashTelemetry);
        // Keep CONNECTED for in-session server notices so buttons (e.g. Leave) remain interactive.
        Connection conn = Connection.CONNECTED;

        List<Tile> tiles = buildTiles(game, snap, limboPresetIndex, submitAction, crashTelemetry);
        List<Action> controls = buildControls(game, snap, limboPresetIndex, limboStepDown, limboStepUp, submitAction);
        Meter meter = buildMeter(game, snap, limboPresetIndex, crashTelemetry);

        return new GrandPresentation(conn, practice, ecoWaiting, status, points, headerBadge, tone,
                tiles, controls, meter);
    }

    private static String resolveEconomyStatus(MinigameSnapshotPayload snap, String wager) {
        String explicit = snap.publicFields().get("economy_status");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        if (MinigamePhase.FUNDING.equals(snap.phase())) {
            return "funding";
        }
        if (MinigamePhase.SAVING.equals(snap.phase())) {
            return "saving";
        }
        return wager == null ? "practice" : "available";
    }

    private static String formatCd(String raw) {
        if (raw == null || raw.isEmpty() || raw.contains("…")) {
            return raw == null ? "0" : raw;
        }
        try {
            return java.text.NumberFormat.getIntegerInstance(java.util.Locale.US)
                    .format(new java.math.BigInteger(raw));
        } catch (NumberFormatException ignored) {
            return raw;
        }
    }

    static String formatPermille(int permille) {
        int clamped = Math.max(0, permille);
        return String.format(java.util.Locale.US, "%d.%02d", clamped / 1000, (clamped % 1000) / 10);
    }

    public static int limboBasisForPreset(int index) {
        return LIMBO_PRESETS[Math.floorMod(index, LIMBO_PRESETS.length)];
    }

    public static int limboPresetCount() {
        return LIMBO_PRESETS.length;
    }

    private static Component buildStatus(GrandLayout.Game game, MinigameSnapshotPayload snap,
                                         CrashTelemetry crashTelemetry) {
        if (game == GrandLayout.Game.CRASH && MinigamePhase.PLAYING.equals(snap.phase())) {
            int payoutPermille = snap.publicFields().containsKey("wager")
                    ? parseIntSafe(snap.publicFields().get("payout_permille"), -1) : -1;
            if (payoutPermille >= 0) {
                String tick = snap.publicFields().getOrDefault("elapsed_ticks", "0");
                return Component.translatable("casino.cobbleroyale.v3.crash.status",
                        formatPermille(payoutPermille), tick);
            }
            int confirmedAlt = parseIntSafe(snap.publicFields().get("current_altitude_basis"), -1);
            int displayAlt = resolveCrashDisplayAlt(confirmedAlt, crashTelemetry);
            if (validAltitude(displayAlt)) {
                String tick = snap.publicFields().getOrDefault("elapsed_ticks", "0");
                return Component.translatable("casino.cobbleroyale.v3.crash.status",
                        LimboRound.formatBasis(displayAlt), tick);
            }
        }
        if (game == GrandLayout.Game.CRASH && MinigamePhase.SHOWING.equals(snap.phase())
                && !snap.lines().isEmpty()
                && "casino.cobbleroyale.v3.crash.result".equals(snap.lines().getLast().key())
                && snap.publicFields().containsKey("wager")) {
            int payoutPermille = parseIntSafe(snap.publicFields().get("payout_permille"), -1);
            if (payoutPermille >= 0) {
                return Component.translatable("casino.cobbleroyale.v3.crash.result", formatPermille(payoutPermille));
            }
        }
        if (!snap.lines().isEmpty()) {
            return localizedStatus(snap.lines().getLast());
        }
        return Component.translatable("casino.cobbleroyale.v3.phase." + snap.phase());
    }

    private static Component localizedStatus(TableText line) {
        var args = line.args();
        if (line.translateArguments() || args.size() < 2) {
            return line.component();
        }
        return switch (line.key()) {
            case "casino.cobbleroyale.v3.coin_flip.result" -> Component.translatable(line.key(),
                    ui("crown".equals(args.getFirst()) ? "heads" : "tails"), outcome(args.get(1)));
            case "casino.cobbleroyale.v3.hilo.result", "casino.cobbleroyale.v3.mines.result" ->
                    Component.translatable(line.key(), outcome(args.getFirst()), args.get(1));
            case "casino.cobbleroyale.v3.red_dog.result" -> Component.translatable(line.key(), args.getFirst(),
                    ui("red_dog_result_" + args.get(1)));
            case "casino.cobbleroyale.v3.andar_bahar.result" -> Component.translatable(line.key(),
                    side(args.getFirst()), args.get(1));
            case "casino.cobbleroyale.v3.boule.result" ->
                    Component.translatable(line.key(), args.getFirst(), ui(args.get(1)));
            case "casino.cobbleroyale.v3.stud.result" -> Component.translatable(line.key(),
                    ui("rank_" + args.getFirst()), outcome(args.get(1)));
            case "casino.cobbleroyale.v3.limbo.result" -> args.size() == 3
                    ? Component.translatable(line.key(), args.getFirst(), args.get(1), outcome(args.get(2)))
                    : line.component();
            case "casino.cobbleroyale.v3.omaha.status" -> args.size() == 3
                    ? Component.translatable(line.key(),
                            Component.translatable("casino.cobbleroyale.poker.street." + args.getFirst()),
                            args.get(1), args.get(2))
                    : line.component();
            case "casino.cobbleroyale.v3.andar_bahar.status" -> args.size() == 3
                    ? Component.translatable(line.key(), args.getFirst(), side(args.get(1)), args.get(2))
                    : line.component();
            default -> line.component();
        };
    }

    private static Component side(String id) {
        return "andar".equals(id) || "bahar".equals(id) ? ui(id) : outcome(id);
    }

    private static Component outcome(String id) {
        return ui("outcome_" + id);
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
                                         int limboPresetIndex, BiConsumer<String, String> submit,
                                         CrashTelemetry crashTelemetry) {
        Map<String, String> pub = snap.publicFields();
        Map<String, String> priv = snap.privateFields();
        boolean canPlay = snap.seated();
        String phase = snap.phase();

        return switch (game) {
            case COIN_FLIP -> {
                String landed = pub.getOrDefault("result_side", "");
                String selected = pub.getOrDefault("selected_side", "");
                TileState crownSt = "crown".equals(landed) ? TileState.REVEALED
                        : "crown".equals(selected) ? TileState.SELECTED : TileState.DISPLAY;
                TileState crestSt = "crest".equals(landed) ? TileState.REVEALED
                        : "crest".equals(selected) ? TileState.SELECTED : TileState.DISPLAY;
                Action flipCrown = canPlay && hasOption(snap, "flip", "crown") ? new Action(ui("heads"), true,
                        () -> submit.accept("flip", "crown")) : null;
                Action flipCrest = canPlay && hasOption(snap, "flip", "crest") ? new Action(ui("tails"), true,
                        () -> submit.accept("flip", "crest")) : null;
                yield List.of(
                        new Tile(ui("heads"), Icon.CROWN, crownSt, flipCrown),
                        new Tile(ui("tails"), Icon.SUN, crestSt, flipCrest)
                );
            }
            case HILO -> {
                boolean canGuess = canPlay && hasControl(snap, "guess");
                String curCard = snap.publicCards().isEmpty() ? "" : prettyCode(snap.publicCards().getFirst());
                Tile higher = new Tile(ui("up"), Icon.UP,
                        canGuess ? TileState.SELECTED : TileState.DISPLAY,
                        canGuess ? new Action(ui("up"), true, () -> submit.accept("guess", "higher")) : null);
                Tile current = curCard.isEmpty()
                        ? new Tile(Component.empty(), Icon.CARD_BACK, TileState.HIDDEN, null)
                        : new Tile(Component.literal(curCard), Icon.DIAMOND, TileState.REVEALED, null);
                Tile lower = new Tile(ui("down"), Icon.DOWN,
                        canGuess ? TileState.SELECTED : TileState.DISPLAY,
                        canGuess ? new Action(ui("down"), true, () -> submit.accept("guess", "lower")) : null);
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
                    mid = new Tile(ui("spread", pub.get("spread")), Icon.CARD_BACK,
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
                    Action act = canSelect ? new Action(ui("pick", sStr), true,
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
                list.set(5, new Tile(ui("side_count", ui("andar"), pub.getOrDefault("andar_count", "0")),
                        "andar".equals(matched) ? Icon.CHECK : Icon.STAR,
                        "andar".equals(matched) ? TileState.REVEALED : "andar".equals(ownSide) ? TileState.SELECTED : TileState.DISPLAY,
                        canSelect ? new Action(ui("andar"), true, () -> submit.accept("select_side", "andar")) : null));
                list.set(10, new Tile(ui("side_count", ui("bahar"), pub.getOrDefault("bahar_count", "0")),
                        "bahar".equals(matched) ? Icon.CHECK : Icon.STAR,
                        "bahar".equals(matched) ? TileState.REVEALED : "bahar".equals(ownSide) ? TileState.SELECTED : TileState.DISPLAY,
                        canSelect ? new Action(ui("bahar"), true, () -> submit.accept("select_side", "bahar")) : null));
                int andarSlot = 6;
                int baharSlot = 11;
                String firstSide = pub.getOrDefault("first_visible_side", pub.getOrDefault("starting_side", "andar"));
                // The joker occupies index 0; dropping an odd number of deals swaps the first side.
                int firstRecentCard = Math.max(1, cards.size() - 8);
                int skippedDeals = firstRecentCard - 1;
                boolean andarTurn = "andar".equals(firstSide) == (skippedDeals % 2 == 0);
                for (int i = firstRecentCard; i < cards.size(); i++) {
                    int slot = andarTurn ? andarSlot++ : baharSlot++;
                    String label = prettyCode(cards.get(i));
                    list.set(slot, new Tile(Component.literal(label), Icon.DIAMOND, TileState.DISPLAY, null));
                    andarTurn = !andarTurn;
                }
                yield list;
            }
            case BOULE -> {
                List<Tile> list = new ArrayList<>(9);
                String ownZone = priv.getOrDefault("own_zone", "");
                int winner = parseIntSafe(pub.getOrDefault("winning_sector", ""), 0);
                for (int n = 1; n <= 9; n++) {
                    String zoneId = "number:" + n;
                    TileState st = n == winner ? TileState.REVEALED
                            : zoneId.equals(ownZone) ? TileState.SELECTED : TileState.DISPLAY;
                    Icon icon = n == winner ? Icon.BALL : (n == 5 ? Icon.CROWN : Icon.STAR);
                    Action act = canPlay && hasOption(snap, "select_zone", zoneId) ? new Action(ui("pick", n), true,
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
                    } else if (c == 'H' && MinigamePhase.SHOWING.equals(phase)) {
                        list.add(new Tile(Component.empty(), Icon.DANGER, TileState.ERROR, null));
                    } else {
                        String idxStr = Integer.toString(i);
                        Action act = canReveal ? new Action(ui("open", i + 1), true,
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
                int confirmedAlt = parseIntSafe(pub.get("current_altitude_basis"), -1);
                int alt = resolveCrashDisplayAlt(confirmedAlt, crashTelemetry);
                if (validAltitude(alt)) {
                    boolean crashed = MinigamePhase.SHOWING.equals(phase)
                            && "crashed".equals(pub.get("outcome"));
                    int ownStopped = parseIntSafe(priv.get("own_stopped_altitude"), -1);
                    boolean playerSafe = validAltitude(ownStopped);
                    boolean fundedCrash = pub.containsKey("wager") && pub.containsKey("payout_permille");
                    String curDisplay = fundedCrash
                            ? formatPermille(parseIntSafe(pub.get("payout_permille"), 0))
                            : LimboRound.formatBasis(alt);
                    String ownDisplay = fundedCrash && priv.containsKey("own_payout_permille")
                            ? formatPermille(parseIntSafe(priv.get("own_payout_permille"), 0))
                            : LimboRound.formatBasis(ownStopped);
                    Component label = playerSafe && !crashed
                            ? Component.literal("x" + curDisplay + " · ✓ x" + ownDisplay)
                            : Component.literal("x" + curDisplay);
                    Icon icon = crashed ? Icon.DANGER : playerSafe ? Icon.CHECK : Icon.ROCKET;
                    TileState state = crashed ? TileState.ERROR : playerSafe ? TileState.SELECTED : TileState.REVEALED;
                    yield List.of(new Tile(label, icon, state, null));
                }
                yield List.of(new Tile(ui("ready"), Icon.ROCKET, TileState.DISPLAY, null));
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
                    list.add(new Tile(ui("pot_value", pot), Icon.CROWN, TileState.DISPLAY, null));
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
        List<Action> actions = new ArrayList<>();
        if (!snap.seated()) {
            if (hasControl(snap, "join")) {
                actions.add(new Action(Component.translatable("casino.cobbleroyale.action.join"), true,
                        () -> submit.accept("join", ""), false, toneFor("join", "")));
            }
            return actions;
        }

        for (MinigameControl control : snap.controls()) {
            String id = control.actionId();
            String hint = control.optionHint();
            if ("join".equals(id) || isTileControl(game, id, hint)) {
                continue;
            }
            if (game == GrandLayout.Game.LIMBO && "launch".equals(id)) {
                int basis = limboBasisForPreset(limboPresetIndex);
                actions.add(new Action(ui("target_down"), limboPresetIndex > 0, limboStepDown, false, ActionTone.SECONDARY));
                actions.add(new Action(ui("target_up"), limboPresetIndex < limboPresetCount() - 1, limboStepUp, false, ActionTone.SECONDARY));
                actions.add(new Action(ui("launch_value", LimboRound.formatBasis(basis)), true,
                        () -> submit.accept(id, Integer.toString(basis)), false, toneFor(id, "")));
                continue;
            }
            if ("raise".equals(id)) {
                String minimum = snap.publicFields().getOrDefault("min_raise_to", "");
                if (parseIntSafe(minimum, 0) > 0) {
                    actions.add(new Action(ui("raise_value", minimum), true, () -> submit.accept(id, minimum), false, toneFor(id, minimum)));
                }
                continue;
            }
            Component label = control.label().component();
            if ("select_zone".equals(id) && hint.startsWith("outside:")) {
                label = ui(hint.substring("outside:".length()));
            } else if (!hint.isEmpty()) {
                label = ui("action_value", label, hint);
            }
            boolean confirm = "all_in".equals(id) || "cancel".equals(id)
                    || ("leave".equals(id) && MinigamePhase.PLAYING.equals(snap.phase()));
            actions.add(new Action(label, true, () -> submit.accept(id, hint), confirm, toneFor(id, hint)));
        }
        return actions;
    }

    static ActionTone toneFor(String action, String option) {
        return switch (action) {
            case "join", "start", "deal", "flip", "spin", "roll", "launch", "play", "draw_third" -> ActionTone.PRIMARY;
            case "cashout", "cash_out", "stop", "call", "check" -> ActionTone.POSITIVE;
            case "fold", "cancel" -> ActionTone.DANGER;
            case "all_in" -> ActionTone.CAUTION;
            case "raise", "increase_wager", "decrease_wager" -> ActionTone.SECONDARY;
            case "select_zone" -> option.startsWith("outside:") ? ActionTone.SECONDARY : ActionTone.NEUTRAL;
            default -> ActionTone.NEUTRAL;
        };
    }

    private static boolean isTileControl(GrandLayout.Game game, String action, String option) {
        return switch (game) {
            case COIN_FLIP -> "flip".equals(action);
            case HILO -> "guess".equals(action);
            case CHUCK_A_LUCK -> "select_number".equals(action);
            case FAN_TAN -> "select_sector".equals(action);
            case ANDAR_BAHAR -> "select_side".equals(action);
            case MINES -> "reveal".equals(action);
            case BOULE -> "select_zone".equals(action) && option.startsWith("number:");
            case RED_DOG, STUD, LIMBO, CRASH, OMAHA -> false;
        };
    }

    private static boolean hasOption(MinigameSnapshotPayload snap, String action, String option) {
        return snap.controls().stream().anyMatch(c -> c.actionId().equals(action) && c.optionHint().equals(option));
    }

    private static Meter buildMeter(GrandLayout.Game game, MinigameSnapshotPayload snap,
                                    int limboPresetIndex, CrashTelemetry crashTelemetry) {
        Map<String, String> pub = snap.publicFields();
        Map<String, String> priv = snap.privateFields();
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
            int confirmedAlt = parseIntSafe(pub.get("current_altitude_basis"), -1);
            int displayAlt = resolveCrashDisplayAlt(confirmedAlt, crashTelemetry);
            if (!validAltitude(displayAlt)) {
                return null;
            }
            List<Double> samples;
            if (crashTelemetry != null && !crashTelemetry.samples().isEmpty()) {
                samples = crashTelemetry.samples();
            } else {
                int elapsed = parseIntSafe(pub.get("elapsed_ticks"),
                        Math.max(0, parseIntSafe(pub.get("server_tick"), 0) - parseIntSafe(pub.get("start_tick"), 0)));
                samples = buildConfirmedCrashCurve(elapsed, displayAlt);
            }
            int ownStopped = parseIntSafe(priv.get("own_stopped_altitude"), -1);
            Double ejectMarker = validAltitude(ownStopped)
                    ? normalizeLogScale(ownStopped, 100, maxAltitude()) : null;
            return new Meter(samples, ejectMarker);
        }
        return null;
    }

    /**
     * Reconstructs the exact server-confirmed Crash trajectory from tick 0 up to {@code confirmedElapsedTicks}
     * and {@code displayAlt}. Strictly never extrapolates beyond confirmed altitude.
     */
    public static List<Double> buildConfirmedCrashCurve(int confirmedElapsedTicks, int displayAlt) {
        int clampedAlt = Math.clamp(displayAlt, 100, maxAltitude());
        int ticks = Math.clamp(confirmedElapsedTicks, 0, CrashRound.MAX_CRASH_TICKS);
        if (ticks <= 0 && clampedAlt <= 100) {
            return List.of(0.0);
        }
        int altTicks = Math.max(1, estimateElapsedTicksForAltitude(clampedAlt));
        int effectiveTicks = ticks > 0 ? Math.min(ticks, altTicks) : altTicks;
        int points = Math.clamp(Math.max(2, effectiveTicks / 2 + 1), 2, MAX_CRASH_CURVE_POINTS);
        List<Double> out = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            double frac = (double) i / (points - 1);
            int sampleAlt = i == points - 1
                    ? clampedAlt
                    : Math.min(clampedAlt, CrashRound.altitudeBasisAtElapsed(Math.round(frac * effectiveTicks)));
            out.add(normalizeLogScale(sampleAlt, 100, maxAltitude()));
        }
        return List.copyOf(out);
    }

    private static int estimateElapsedTicksForAltitude(int altitudeBasis) {
        int lo = 0;
        int hi = CrashRound.MAX_CRASH_TICKS;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (CrashRound.altitudeBasisAtElapsed(mid) < altitudeBasis) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    private static int resolveCrashDisplayAlt(int confirmedAlt, CrashTelemetry telemetry) {
        if (!validAltitude(confirmedAlt)) {
            return -1;
        }
        if (telemetry != null && validAltitude(telemetry.displayAltitudeBasis())) {
            return Math.min(confirmedAlt, telemetry.displayAltitudeBasis());
        }
        return confirmedAlt;
    }

    public static double normalizeCrashAltitude(int altitudeBasis) {
        return normalizeLogScale(altitudeBasis, 100, maxAltitude());
    }

    private static int maxAltitude() {
        return CrashRound.altitudeBasisAtElapsed(CrashRound.MAX_CRASH_TICKS);
    }

    private static boolean validAltitude(int altitude) {
        return altitude >= 100 && altitude <= maxAltitude();
    }

    private static Component ui(String key, Object... args) {
        return Component.translatable("screen.cobbleroyale.grand." + key, args);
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
