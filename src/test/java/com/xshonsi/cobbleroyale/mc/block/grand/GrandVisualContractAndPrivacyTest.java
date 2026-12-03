package com.xshonsi.cobbleroyale.mc.block.grand;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandLayout;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentationAdapter;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.game.v3.andarbahar.AndarBaharHandler;
import com.xshonsi.cobbleroyale.game.v3.boule.BouleHandler;
import com.xshonsi.cobbleroyale.game.v3.chuckaluck.ChuckALuckHandler;
import com.xshonsi.cobbleroyale.game.v3.coinflip.CoinFlipHandler;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import com.xshonsi.cobbleroyale.game.v3.core.V3MinigameBootstrap;
import com.xshonsi.cobbleroyale.game.v3.crash.CrashHandler;
import com.xshonsi.cobbleroyale.game.v3.fantan.FanTanHandler;
import com.xshonsi.cobbleroyale.game.v3.limbo.LimboHandler;
import com.xshonsi.cobbleroyale.game.v3.mines.MinesHandler;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaHandler;
import com.xshonsi.cobbleroyale.game.v3.stud.StudHandler;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the V3.1 Visual Contract (version 2), shared fixtures for Codex, Mines five-boundary privacy,
 * strict server-side secret suppression, and exact per-game visual synchronization across all 17 games.
 */
final class GrandVisualContractAndPrivacyTest {
    @BeforeAll
    static void init() {
        V3MinigameBootstrap.initialize();
    }

    @Test
    void allSeventeenGameFixturesInVisualStatesJsonAreValidAndRoundTripNbt() throws IOException {
        Path file = Path.of("docs/v3.1/fixtures/visual_states.json");
        assertTrue(Files.exists(file), "Missing shared visual_states.json fixture");
        JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertEquals(GrandVisualState.CONTRACT_VERSION, root.get("contract_version").getAsInt());

        Set<String> coveredGames = new HashSet<>();
        for (JsonElement elem : root.getAsJsonArray("fixtures")) {
            JsonObject f = elem.getAsJsonObject();
            String gameId = f.get("game_id").getAsString();
            coveredGames.add(gameId);
            for (JsonElement stateElem : f.getAsJsonArray("states")) {
                GrandVisualState state = parseFixtureState(stateElem.getAsJsonObject());
                assertEquals(gameId, state.gameId());

                CompoundTag tag = new CompoundTag();
                state.writeToTag(tag);
                GrandVisualState decoded = GrandVisualState.readFromTag(tag, gameId);
                assertEquals(state, decoded, "NBT roundtrip mismatch for fixture " + f.get("fixture_id").getAsString());
            }
        }
        assertEquals(17, coveredGames.size(), "Fixtures must cover all 17 Grand V3 games");
    }

    @Test
    void sessionLifecycleFixturesAdaptCleanlyThroughClientPresentationAdapter() throws IOException {
        Path file = Path.of("docs/v3.1/fixtures/session_lifecycle.json");
        assertTrue(Files.exists(file), "Missing shared session_lifecycle.json fixture");
        JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertEquals(GrandVisualState.CONTRACT_VERSION, root.get("contract_version").getAsInt());

        JsonArray scenarios = root.getAsJsonArray("scenarios");
        assertTrue(scenarios.size() >= 7);

        // Verify Mines active participant vs spectator scenario matches GrandPresentationAdapter
        JsonObject minesScenario = scenarios.get(2).getAsJsonObject();
        assertEquals("active_round_mines_participant_vs_spectator", minesScenario.get("scenario_id").getAsString());
        JsonObject part = minesScenario.getAsJsonObject("participant_snapshot");
        JsonObject spec = minesScenario.getAsJsonObject("spectator_snapshot");

        String partMask = part.getAsJsonObject("public_fields").get("board_mask").getAsString();
        String specMask = spec.getAsJsonObject("public_fields").get("board_mask").getAsString();
        assertFalse(partMask.contains("H"), "Active Mines fixture must never expose hazards");
        assertFalse(specMask.contains("H"), "Spectator Mines fixture must never expose hazards");
        assertFalse(spec.getAsJsonObject("private_fields").has("own_last_revealed"));
        assertEquals(0, spec.getAsJsonArray("controls").size());

        MinigameSnapshotPayload snap = new MinigameSnapshotPayload(
                BlockPos.ZERO, 102L, "mines",
                minesScenario.get("session_id").getAsString(),
                minesScenario.get("round_id").getAsString(),
                "playing", true, 0, 1, 1, true,
                toStringMap(part.getAsJsonObject("public_fields")),
                toStringMap(part.getAsJsonObject("private_fields")),
                List.of(), List.of(), List.of(), List.of()
        );
        GrandPresentation pres = GrandPresentationAdapter.adapt(
                GrandLayout.Game.MINES, snap, 2, () -> {}, () -> {}, (a, o) -> {}, null);
        assertEquals(25, pres.tiles().size());
        assertEquals(GrandPresentation.TileState.REVEALED, pres.tiles().get(0).state());
        assertEquals(GrandPresentation.TileState.REVEALED, pres.tiles().get(4).state());
        assertNotEquals(GrandPresentation.TileState.ERROR, pres.tiles().get(5).state());
    }

    @Test
    void grandVisualStateEnforcesStrictPrivacyInvariantsAndRejectsLeaks() {
        // Forbidden secret/private keys rejected
        assertThrows(IllegalArgumentException.class, () ->
                GrandVisualState.builder("coin_flip").state("showing", "flip_result")
                        .putInt("rng_seed", 42).build());
        assertThrows(IllegalArgumentException.class, () ->
                GrandVisualState.builder("omaha").state("playing", "card_deal")
                        .putString("hole_cards", "AS,KS").build());
        assertThrows(IllegalArgumentException.class, () ->
                GrandVisualState.builder("mines").state("playing", "cell_reveal")
                        .putInt("own_last_cell", 3).build());

        // Mines: hazard mask or triggered hazard index strictly forbidden while playing/idle/cancelled
        assertThrows(IllegalArgumentException.class, () ->
                GrandVisualState.builder("mines").state("playing", "cell_reveal")
                        .putInt("revealed_safe_mask", 1)
                        .putInt("revealed_hazard_mask", 4).build());
        assertThrows(IllegalArgumentException.class, () ->
                GrandVisualState.builder("mines").state("playing", "cell_reveal")
                        .putInt("triggered_hazard_index", 5).build());
        // Mines: overlapping safe and hazard bits rejected even in showing
        assertThrows(IllegalArgumentException.class, () ->
                GrandVisualState.builder("mines").state("showing", "showdown")
                        .putInt("revealed_safe_mask", 0b101)
                        .putInt("revealed_hazard_mask", 0b100).build());

        // Crash: crash_tick and crash_altitude_basis strictly forbidden while playing
        assertThrows(IllegalArgumentException.class, () ->
                GrandVisualState.builder("crash").state("playing", "flight_start")
                        .putInt("crash_altitude_basis", 250).build());
        assertThrows(IllegalArgumentException.class, () ->
                GrandVisualState.builder("crash").state("playing", "flight_start")
                        .putInt("crash_tick", 80).build());

        // Stud: max 1 dealer upcard while playing
        assertThrows(IllegalArgumentException.class, () ->
                GrandVisualState.builder("stud").state("playing", "card_deal")
                        .publicCards(List.of("AS", "KH")).build());

        // Red Dog: max 2 bound cards while playing
        assertThrows(IllegalArgumentException.class, () ->
                GrandVisualState.builder("red_dog").state("playing", "card_deal")
                        .publicCards(List.of("4C", "JD", "8H")).build());

        // Corrupt/hostile NBT with injected Mines hazard during playing is sanitized back to idle
        CompoundTag hostile = new CompoundTag();
        hostile.putInt("VisualContractVersion", GrandVisualState.CONTRACT_VERSION);
        hostile.putString("GameId", "mines");
        hostile.putString("VisualState", "playing");
        hostile.putString("VisualEvent", "cell_reveal");
        hostile.putInt("VisualPhase", 1);
        CompoundTag ints = new CompoundTag();
        ints.putInt("revealed_hazard_mask", 0b11111);
        hostile.put("VisualInts", ints);
        GrandVisualState sanitized = GrandVisualState.readFromTag(hostile, "mines");
        assertEquals(GrandVisualState.STATE_IDLE, sanitized.state());
        assertEquals(0, sanitized.intField("revealed_hazard_mask", 0));
    }

    @Test
    void minesHandlerEnforcesFiveBoundaryPrivacyAcrossPlayCancelAndShowdown() {
        UUID player = UUID.randomUUID();
        UUID spectator = UUID.randomUUID();
        // Deterministic RNG -> deterministic Fisher-Yates hazard layout
        TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(0, 0, 0, 0, 0));
        ctx.seat(player, "Alice");
        MinesHandler handler = new MinesHandler();

        assertTrue(handler.onAction(ctx, player, "start_round", "3"));
        GrandVisualState startVis = ctx.lastVisualState();
        assertNotNull(startVis);
        assertEquals(GrandVisualState.STATE_PLAYING, startVis.state());
        assertEquals(0, startVis.intField("revealed_safe_mask", -1));
        assertEquals(0, startVis.intField("revealed_hazard_mask", -1));
        assertEquals(-1, startVis.intField("triggered_hazard_index", 99));

        // Find a guaranteed safe tile by probing on a separate check or testing cell 0..24:
        // With sequenceRng(0), Fisher-Yates places indices 1,2,3 at the end and swaps 0 to end -> hazards are {1,2,3} or similar;
        // Let's reveal cell 10 (far from swapped indices 0..3 and 22..24)
        assertTrue(handler.onAction(ctx, player, "reveal", "10"));
        assertEquals(MinigamePhase.PLAYING, handler.phase());

        GrandVisualState playVis = ctx.lastVisualState();
        assertEquals(GrandVisualState.STATE_PLAYING, playVis.state());
        assertEquals(GrandVisualState.EVENT_CELL_REVEAL, playVis.event());
        assertEquals(1 << 10, playVis.intField("revealed_safe_mask", 0));
        assertEquals(0, playVis.intField("revealed_hazard_mask", -1));
        assertEquals(-1, playVis.intField("triggered_hazard_index", 99));
        assertEquals(10, playVis.intField("last_revealed_index", -1));

        // Participant vs Spectator projections
        MinigameProjection pProj = handler.project(ctx, player);
        MinigameProjection sProj = handler.project(ctx, spectator);
        assertFalse(pProj.publicFields().get("board_mask").contains("H"));
        assertFalse(sProj.publicFields().get("board_mask").contains("H"));
        assertEquals('S', pProj.publicFields().get("board_mask").charAt(10));
        assertEquals("true", pProj.privateFields().get("own_active"));
        assertEquals("10", pProj.privateFields().get("own_last_revealed"));
        assertEquals("false", sProj.privateFields().get("own_active"));
        assertFalse(sProj.privateFields().containsKey("own_last_revealed"));
        assertTrue(sProj.controls().isEmpty(), "Spectator must receive zero gameplay controls during active Mines round");

        // Cancelling active round MUST NOT reveal hazards anywhere!
        assertTrue(handler.cancel(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
        GrandVisualState cancelVis = ctx.lastVisualState();
        assertEquals(GrandVisualState.STATE_CANCELLED, cancelVis.state());
        assertEquals(0, cancelVis.intField("revealed_safe_mask", 0));
        assertEquals(0, cancelVis.intField("revealed_hazard_mask", 0));
        assertEquals(-1, cancelVis.intField("triggered_hazard_index", -1));
        assertFalse(handler.project(ctx, player).publicFields().containsKey("board_mask"));

        // New round -> voluntary finish -> hazards authorized ONLY in SHOWING
        assertTrue(handler.onAction(ctx, player, "start_round", "3"));
        assertTrue(handler.onAction(ctx, player, "reveal", "10"));
        assertTrue(handler.onAction(ctx, player, "finish_round", ""));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        GrandVisualState showVis = ctx.lastVisualState();
        assertEquals(GrandVisualState.STATE_SHOWING, showVis.state());
        assertEquals(1 << 10, showVis.intField("revealed_safe_mask", 0));
        assertEquals(3, Integer.bitCount(showVis.intField("revealed_hazard_mask", 0)));
        assertEquals(-1, showVis.intField("triggered_hazard_index", 0));
    }

    @Test
    void allRemainingV3HandlersEmitExactTypedVisualResultsAndProtectSecrets() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();

        // Coin Flip
        TestSessionContext cfCtx = new TestSessionContext(TestSessionContext.sequenceRng(1));
        cfCtx.seat(alice, "Alice");
        CoinFlipHandler cf = new CoinFlipHandler();
        cf.onAction(cfCtx, alice, "flip", "crest");
        assertEquals("crest", cfCtx.lastVisualState().stringField("result_side", ""));
        assertEquals(1, cfCtx.lastVisualState().intField("side_code", -1));
        assertEquals(1, cfCtx.lastVisualState().intField("matched", 0));

        // Chuck-a-Luck exact individual dice
        TestSessionContext calCtx = new TestSessionContext(TestSessionContext.sequenceRng(0, 3, 5));
        calCtx.seat(alice, "Alice");
        ChuckALuckHandler cal = new ChuckALuckHandler();
        cal.onAction(calCtx, alice, "select_number", "4");
        GrandVisualState calVis = calCtx.lastVisualState();
        assertEquals(1, calVis.intField("die_1", 0));
        assertEquals(4, calVis.intField("die_2", 0));
        assertEquals(6, calVis.intField("die_3", 0));
        assertEquals("1,4,6", calVis.stringField("dice", ""));

        // Boule exact sector and wheel index
        TestSessionContext bCtx = new TestSessionContext(TestSessionContext.sequenceRng(4));
        bCtx.seat(alice, "Alice");
        BouleHandler boule = new BouleHandler();
        boule.onAction(bCtx, alice, "select_zone", "number:5");
        GrandVisualState bVis = bCtx.lastVisualState();
        assertEquals(5, bVis.intField("winning_sector", 0));
        assertEquals(4, bVis.intField("winning_index", -1));
        assertEquals("gold", bVis.stringField("winning_color", ""));

        // Fan-Tan winning sector only in showing
        TestSessionContext ftCtx = new TestSessionContext(TestSessionContext.sequenceRng(2));
        ftCtx.seat(alice, "Alice");
        FanTanHandler ft = new FanTanHandler();
        ft.onAction(ftCtx, alice, "select_sector", "3");
        int ftWin = ftCtx.lastVisualState().intField("winning_sector", 0);
        assertTrue(ftWin >= 1 && ftWin <= 4);

        // Limbo confirmed result & normalized permille
        TestSessionContext lCtx = new TestSessionContext(TestSessionContext.sequenceRng(250));
        lCtx.seat(alice, "Alice");
        LimboHandler limbo = new LimboHandler();
        limbo.onAction(lCtx, alice, "launch", "200");
        GrandVisualState lVis = lCtx.lastVisualState();
        assertEquals(200, lVis.intField("target_basis", 0));
        assertTrue(lVis.intField("result_basis", 0) >= 100);
        int permille = lVis.intField("normalized_permille", -1);
        assertTrue(permille >= 0 && permille <= 1000);

        // Crash hides crash point while flying and reveals on end
        TestSessionContext cCtx = new TestSessionContext(TestSessionContext.sequenceRng(500));
        cCtx.seat(alice, "Alice");
        CrashHandler crash = new CrashHandler();
        crash.onAction(cCtx, alice, "board", "");
        GrandVisualState flyVis = cCtx.lastVisualState();
        assertEquals(GrandVisualState.STATE_PLAYING, flyVis.state());
        assertFalse(flyVis.ints().containsKey("crash_altitude_basis"));
        assertFalse(flyVis.ints().containsKey("crash_tick"));

        // Stud & Omaha world visual state NEVER contains private hole cards
        TestSessionContext sCtx = new TestSessionContext(TestSessionContext.sequenceRng(3, 5, 7, 11, 13));
        sCtx.seat(alice, "Alice");
        sCtx.seat(bob, "Bob");
        StudHandler stud = new StudHandler();
        stud.onAction(sCtx, alice, "start_round", "");
        assertEquals(1, sCtx.lastVisualState().publicCards().size());
        assertEquals(4, sCtx.lastVisualState().intField("dealer_hidden_count", -1));
        assertNotEquals(stud.project(sCtx, alice).privateCards(), stud.project(sCtx, bob).privateCards());

        TestSessionContext oCtx = new TestSessionContext(TestSessionContext.sequenceRng(1, 2, 3, 4, 5));
        oCtx.seat(alice, "Alice");
        oCtx.seat(bob, "Bob");
        OmahaHandler omaha = new OmahaHandler();
        omaha.onAction(oCtx, alice, "start_round", "");
        assertTrue(oCtx.lastVisualState().publicCards().isEmpty(), "Preflop Omaha world visual must have 0 board cards");
        assertEquals(4, omaha.project(oCtx, alice).privateCards().size());
        assertEquals(4, omaha.project(oCtx, bob).privateCards().size());
        assertNotEquals(omaha.project(oCtx, alice).privateCards(), omaha.project(oCtx, bob).privateCards());

        // Andar Bahar exposes last_dealt_side and first_visible_side
        TestSessionContext abCtx = new TestSessionContext(TestSessionContext.sequenceRng(0, 1, 2, 3, 4));
        abCtx.seat(alice, "Alice");
        AndarBaharHandler ab = new AndarBaharHandler();
        ab.onAction(abCtx, alice, "select_side", "andar");
        assertFalse(abCtx.lastVisualState().stringField("last_dealt_side", "").isEmpty());
        assertTrue(ab.project(abCtx, alice).publicFields().containsKey("first_visible_side"));
    }

    @Test
    void americanRouletteDistinguishesZeroAndDoubleZeroExplicitly() {
        List<Pocket> american = RouletteGame.wheelOrder(true);
        Pocket zero = new Pocket(0);
        Pocket doubleZero = Pocket.DOUBLE_ZERO;
        assertEquals("0", zero.uiLabel());
        assertEquals("00", doubleZero.uiLabel());
        assertEquals(0, zero.number());
        assertEquals(37, doubleZero.number());
        assertEquals(0, american.indexOf(zero));
        assertEquals(19, american.indexOf(doubleZero));
        assertNotEquals(american.indexOf(zero), american.indexOf(doubleZero));
    }

    @Test
    void slotsPackedGridRoundTripsThroughGrandVisualStateNbtWithoutClampingBit27() {
        List<List<SlotSymbol>> grid = List.of(
                List.of(SlotSymbol.STAR, SlotSymbol.POKE_BALL, SlotSymbol.BERRY),
                List.of(SlotSymbol.ULTRA_BALL, SlotSymbol.STAR, SlotSymbol.GREAT_BALL),
                List.of(SlotSymbol.BERRY, SlotSymbol.STAR, SlotSymbol.STAR)
        );
        int packed = SlotGame.packGrid(grid);
        assertTrue(SlotGame.isPackedGrid(packed));
        assertTrue(packed > 100_000_000, "Packed grid includes GRID_PACK_FLAG (1 << 27 = 134,217,728)");

        GrandVisualState original = GrandVisualState.builder("slots")
                .session(UUID.randomUUID().toString(), UUID.randomUUID().toString(), 4L, 2L)
                .state(GrandVisualState.STATE_SHOWING, GrandVisualState.EVENT_SPIN_RESULT)
                .legacy(2, packed, 1, 60)
                .putInt("grid_packed", packed)
                .build();

        CompoundTag tag = new CompoundTag();
        original.writeToTag(tag);
        GrandVisualState decoded = GrandVisualState.readFromTag(tag, "slots");

        assertEquals(packed, decoded.visualResult(), "VisualResult must never clamp bit 27 of packed 3x3 slot grid");
        assertTrue(SlotGame.isPackedGrid(decoded.visualResult()));
        for (int reel = 0; reel < 3; reel++) {
            for (int row = 0; row < 3; row++) {
                assertEquals(grid.get(reel).get(row).ordinal(),
                        SlotGame.unpackCell(decoded.visualResult(), reel, row));
            }
        }
    }

    @Test
    void serverNoticeDisplaysInGrandPresentationWithoutLockingInput() {
        MinigameSnapshotPayload snap = new MinigameSnapshotPayload(
                BlockPos.ZERO, 3L, "coin_flip", UUID.randomUUID().toString(), "",
                MinigamePhase.LOBBY, true, 0, 1, 1, true,
                Map.of(), Map.of(), List.of(), List.of(), List.of(), List.of()
        );
        Component notice = Component.literal("Seat unavailable");
        GrandPresentation pres = GrandPresentationAdapter.adapt(
                GrandLayout.Game.COIN_FLIP, snap, 2, () -> {}, () -> {}, (a, o) -> {}, notice);
        assertEquals(GrandPresentation.Connection.CONNECTED, pres.connection());
        assertTrue(pres.acceptsInput(), "Transient server notices must never permanently lock GrandTableScreen input");
        assertEquals(notice, pres.status());
    }

    private static GrandVisualState parseFixtureState(JsonObject obj) {
        List<String> cards = new ArrayList<>();
        for (JsonElement c : obj.getAsJsonArray("publicCards")) {
            cards.add(c.getAsString());
        }
        Map<String, Integer> ints = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : obj.getAsJsonObject("ints").entrySet()) {
            ints.put(e.getKey(), e.getValue().getAsInt());
        }
        Map<String, String> strings = toStringMap(obj.getAsJsonObject("strings"));
        return new GrandVisualState(
                obj.get("contractVersion").getAsInt(),
                obj.get("gameId").getAsString(),
                obj.get("sessionId").getAsString(),
                obj.get("roundId").getAsString(),
                obj.get("revision").getAsLong(),
                obj.get("sequence").getAsLong(),
                obj.get("state").getAsString(),
                obj.get("event").getAsString(),
                obj.get("visualPhase").getAsInt(),
                obj.get("visualTicks").getAsInt(),
                obj.get("visualDuration").getAsInt(),
                obj.get("visualResult").getAsInt(),
                obj.get("visualAux").getAsInt(),
                cards, ints, strings
        );
    }

    private static Map<String, String> toStringMap(JsonObject obj) {
        Map<String, String> map = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
            map.put(e.getKey(), e.getValue().getAsString());
        }
        return map;
    }
}
