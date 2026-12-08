package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.ai.AiProfile;
import com.xshonsi.cobbleroyale.ai.PokerAgent;
import com.xshonsi.cobbleroyale.ai.ProfilePokerAgent;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.config.SettlementMode;
import com.xshonsi.cobbleroyale.game.blackjack.BlackjackRound;
import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.game.poker.HoldemRound;
import com.xshonsi.cobbleroyale.game.roulette.RouletteRules;
import com.xshonsi.cobbleroyale.game.slots.SlotRules;
import com.xshonsi.cobbleroyale.game.v3.andarbahar.AndarBaharHandler;
import com.xshonsi.cobbleroyale.game.v3.core.CardCode;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import com.xshonsi.cobbleroyale.game.v3.crash.CrashHandler;
import com.xshonsi.cobbleroyale.game.v3.hilo.HiLoHandler;
import com.xshonsi.cobbleroyale.game.v3.mines.MinesHandler;
import com.xshonsi.cobbleroyale.game.v3.omaha.BoundedOmahaAgent;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaHandler;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaRound;
import com.xshonsi.cobbleroyale.game.v3.stud.StudHandler;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.net.CasinoNetworking;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableControl;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameNetworking;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Vec3i;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 4 JUnit suite covering:
 * - 4B: Recipient information privacy across Hold'em, Omaha, Stud, Blackjack, Mines, Crash, Hi-Lo, Andar Bahar, and AI views.
 * - 4E: Multi-player isolation up to 9 seats (Hold'em), 6 seats (Omaha/Crash), and 4 seats (Stud/Blackjack/Andar Bahar).
 * - 4F: Defensive wire codec rejection of malformed, oversized, negative, and protocol-mismatched payloads.
 * - 4G: Admin permission config bounds and GrandStructurePlacer confirmation token actor/dimension/TTL/replay security.
 */
final class MultiplayerSecurityAndPrivacyTest {

    @AfterEach
    void tearDown() {
        GrandStructurePlacer.clearTransientStateForTests();
    }

    private static RngService seeded(long seed) {
        return new Random(seed)::nextInt;
    }

    private static TestSessionContext seededCtx(long seed, List<UUID> players) {
        TestSessionContext ctx = new TestSessionContext(seeded(seed));
        for (int i = 0; i < players.size(); i++) {
            ctx.seat(players.get(i), "P" + i);
        }
        return ctx;
    }

    // ---------- 4B: Recipient Information Privacy ----------

    @Test
    void holdemNinePlayersAndSpectatorStrictlyIsolateHoleCardsAndFoldedHands() {
        RngService rng = seeded(4201L);
        List<UUID> players = new ArrayList<>();
        List<HoldemRound.Seat> seats = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            UUID id = UUID.randomUUID();
            players.add(id);
            seats.add(new HoldemRound.Seat(id, BigInteger.valueOf(500)));
        }
        HoldemRound round = new HoldemRound(HoldemRound.Rules.defaults(), seats, 0, rng);

        Map<UUID, List<Card>> trueHoleCards = new LinkedHashMap<>();
        for (UUID p : players) {
            List<TableText> lines = new ArrayList<>();
            List<TableControl> controls = new ArrayList<>();
            TableVisualSnapshot.Cards cards = TableSnapshotBuilder.projectPoker(
                    round, p, id -> "P" + players.indexOf(id), List.of(), lines, controls, true);
            assertEquals(2, cards.own().size(), "Seated player sees own 2 hole cards");
            trueHoleCards.put(p, cards.own());
        }

        // Each player sees ONLY their own 2 hole cards in both Cards.own and TableText lines
        for (UUID viewer : players) {
            List<TableText> lines = new ArrayList<>();
            List<TableControl> controls = new ArrayList<>();
            TableVisualSnapshot.Cards cards = TableSnapshotBuilder.projectPoker(
                    round, viewer, id -> "P" + players.indexOf(id), List.of(), lines, controls, true);
            assertEquals(trueHoleCards.get(viewer), cards.own());
            long cardLines = lines.stream().filter(l -> l.key().equals("casino.cobbleroyale.poker.cards")).count();
            assertEquals(1, cardLines, "Only viewer's own poker.cards line may be emitted while active");
            String ownFormatted = TableSnapshotBuilder.formatCards(trueHoleCards.get(viewer));
            for (UUID other : players) {
                if (other.equals(viewer)) continue;
                String otherFormatted = TableSnapshotBuilder.formatCards(trueHoleCards.get(other));
                assertTrue(lines.stream().noneMatch(l -> l.args().contains(otherFormatted)),
                        "Opponent hole cards must never appear in viewer text lines");
            }
            assertTrue(lines.stream().anyMatch(l -> l.args().contains(ownFormatted)));
        }

        // Spectator (viewer == null) sees ZERO hole cards and ZERO controls
        List<TableText> specLines = new ArrayList<>();
        List<TableControl> specControls = new ArrayList<>();
        TableVisualSnapshot.Cards specCards = TableSnapshotBuilder.projectPoker(
                round, null, id -> "P" + players.indexOf(id), List.of(), specLines, specControls, false);
        assertTrue(specCards.own().isEmpty(), "Spectator sees zero hole cards");
        assertTrue(specControls.isEmpty(), "Spectator receives zero action controls");
        assertTrue(specLines.stream().noneMatch(l -> l.key().equals("casino.cobbleroyale.poker.cards")),
                "Spectator receives zero poker.cards lines during active hand");

        // AI PublicContext receives only AI's own 2 cards (never opponents')
        UUID aiSeat = players.get(0);
        PokerAgent.PublicContext aiCtx = PokerAgent.PublicContext.fromView(round.view(aiSeat), aiSeat);
        assertEquals(trueHoleCards.get(aiSeat), aiCtx.privateCards());
        ProfilePokerAgent agent = new ProfilePokerAgent(AiProfile.ADVANCED);
        assertTrue(round.view(aiSeat).actions().isEmpty()
                || round.view(aiSeat).actions().contains(agent.decide(aiCtx, rng).action()));

        // Fold the first actor, play the rest to showdown, and verify folded hand stays hidden forever
        UUID foldedPlayer = round.currentPlayer();
        round.act(foldedPlayer, HoldemRound.Action.FOLD, null);
        while (!round.finished()) {
            UUID cur = round.currentPlayer();
            Set<HoldemRound.Action> legal = round.actions(cur);
            if (legal.contains(HoldemRound.Action.CHECK)) {
                round.act(cur, HoldemRound.Action.CHECK, null);
            } else {
                round.act(cur, HoldemRound.Action.CALL, null);
            }
        }
        HoldemRound.View spectatorShowdown = round.view(null);
        HoldemRound.SeatView foldedView = spectatorShowdown.seats().stream()
                .filter(s -> s.player().equals(foldedPlayer)).findFirst().orElseThrow();
        assertTrue(foldedView.folded());
        assertTrue(foldedView.cards().isEmpty(), "Folded player's hole cards stay hidden even at showdown");
    }

    @Test
    void omahaSixPlayersSpectatorAndAiIsolateFourHoleCards() {
        List<UUID> players = List.of(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        TestSessionContext ctx = seededCtx(4202L, players);
        OmahaHandler handler = new OmahaHandler();
        handler.onAction(ctx, players.get(0), "omaha_mode_open", "");
        handler.onAction(ctx, players.get(0), "start_round", "");
        assertEquals(MinigamePhase.PLAYING, handler.phase());

        Map<UUID, List<String>> ownHands = new LinkedHashMap<>();
        for (UUID p : players) {
            MinigameProjection proj = handler.project(ctx, p);
            assertEquals(4, proj.privateCards().size(), "Omaha player sees own 4 hole cards");
            assertTrue(proj.publicCards().isEmpty(), "Preflop community board is empty");
            ownHands.put(p, proj.privateCards());
        }

        // Verify zero cross-player leakage and zero spectator leakage
        for (UUID viewer : players) {
            MinigameProjection proj = handler.project(ctx, viewer);
            String pubDump = proj.publicFields().toString() + proj.lines().toString();
            for (UUID other : players) {
                if (other.equals(viewer)) continue;
                assertNotEquals(ownHands.get(other), proj.privateCards());
                for (String code : ownHands.get(other)) {
                    assertFalse(proj.publicCards().contains(code));
                    assertFalse(pubDump.contains(code), "Opponent card must not leak into public fields/lines");
                }
            }
        }

        MinigameProjection specProj = handler.project(ctx, null);
        assertTrue(specProj.privateCards().isEmpty(), "Omaha spectator sees zero private cards");
        assertTrue(specProj.controls().isEmpty(), "Omaha spectator receives zero controls");
        assertTrue(ctx.lastVisualState().publicCards().size() <= 5, "GrandVisualState only carries community board");

        // Verify BoundedOmahaAgent consumes only own 4 cards + public board
        OmahaRound direct = new OmahaRound(players, 0, seeded(4203L));
        UUID turn = direct.currentPlayer();
        BoundedOmahaAgent.PublicContext aiCtx = BoundedOmahaAgent.PublicContext.fromView(direct.view(turn), turn);
        assertEquals(4, aiCtx.ownHoleCards().size());
        BoundedOmahaAgent.Decision decision = new BoundedOmahaAgent().decide(aiCtx, seeded(4204L));
        assertTrue(direct.legalActions(turn).contains(decision.action()));
    }

    @Test
    void studFourPlayersAndSpectatorIsolateHandsDecisionsAndHiddenDealerCards() {
        List<UUID> players = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        TestSessionContext ctx = seededCtx(4205L, players);
        StudHandler handler = new StudHandler();
        handler.onAction(ctx, players.get(0), "start_round", "");
        assertEquals(MinigamePhase.PLAYING, handler.phase());

        // Player 0 plays, Player 1 folds; Players 2 & 3 still pending
        handler.onAction(ctx, players.get(0), "play", "");
        handler.onAction(ctx, players.get(1), "fold", "");
        assertEquals(MinigamePhase.PLAYING, handler.phase());

        Map<UUID, List<String>> hands = new LinkedHashMap<>();
        for (UUID p : players) {
            MinigameProjection proj = handler.project(ctx, p);
            assertEquals(1, proj.publicCards().size(), "Only 1 dealer upcard visible while playing");
            assertEquals("4", proj.publicFields().get("dealer_hidden_count"));
            assertFalse(proj.publicFields().containsKey("dealer_qualified"), "dealer_qualified hidden while playing");
            assertFalse(proj.publicFields().containsKey("dealer_rank"), "dealer_rank hidden while playing");
            assertEquals(5, proj.privateCards().size(), "Seated player sees own 5 cards");
            hands.put(p, proj.privateCards());
        }

        // Player 2 cannot see Player 0's or Player 1's decision or cards
        MinigameProjection p2 = handler.project(ctx, players.get(2));
        assertEquals("pending", p2.privateFields().get("own_decision"));
        assertFalse(p2.publicFields().values().contains("play"));
        assertFalse(p2.publicFields().values().contains("fold"));
        for (UUID other : players) {
            if (!other.equals(players.get(2))) {
                assertNotEquals(hands.get(other), p2.privateCards());
            }
        }

        // Spectator sees only 1 dealer upcard, 0 private cards, 0 controls
        MinigameProjection spec = handler.project(ctx, null);
        assertEquals(1, spec.publicCards().size());
        assertTrue(spec.privateCards().isEmpty());
        assertTrue(spec.controls().isEmpty());
        assertEquals(1, ctx.lastVisualState().publicCards().size(), "BlockEntity visual exposes only dealer upcard");
    }

    @Test
    void blackjackHidesDealerHoleCardAndIsolatesSpectatorProjection() {
        List<UUID> players = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        Map<UUID, BigInteger> wagers = new LinkedHashMap<>();
        players.forEach(p -> wagers.put(p, BigInteger.valueOf(50)));
        BlackjackRound round = null;
        for (long seed = 1L; seed < 500L; seed++) {
            BlackjackRound candidate = new BlackjackRound(BlackjackRound.Rules.defaults(), wagers, seeded(seed));
            if (!candidate.finished()) {
                round = candidate;
                break;
            }
        }
        assertTrue(round != null && !round.finished());

        // Spectator projection (viewerId == null, canAct == false)
        List<TableText> specLines = new ArrayList<>();
        List<TableControl> specControls = new ArrayList<>();
        TableVisualSnapshot.Cards specCards = TableSnapshotBuilder.projectBlackjack(
                round, null, id -> "P" + players.indexOf(id), specLines, specControls, false);
        assertEquals(1, specCards.shared().size(), "Dealer shows only 1 upcard while playing");
        assertTrue(specCards.hiddenDealerCard(), "Dealer hole card flag set");
        assertTrue(specCards.own().isEmpty(), "Spectator has empty own cards");
        assertTrue(specControls.isEmpty(), "Spectator receives zero controls");
        assertTrue(specLines.stream().noneMatch(l -> l.key().equals("casino.cobbleroyale.blackjack.own_score")),
                "Spectator receives no own_score line");
    }

    @Test
    void minesCrashHiLoAndAndarBaharEnforceStrictHiddenStateBoundaries() {
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        UUID p4 = UUID.randomUUID();
        UUID p5 = UUID.randomUUID();
        UUID p6 = UUID.randomUUID();

        // Mines: zero hazard leakage during play or cancel, spectator isolated
        TestSessionContext minesCtx = seededCtx(4210L, List.of(p1));
        MinesHandler mines = new MinesHandler();
        mines.onAction(minesCtx, p1, "start_round", "5");
        MinigameProjection minesPlayer = mines.project(minesCtx, p1);
        MinigameProjection minesSpec = mines.project(minesCtx, null);
        assertFalse(minesPlayer.publicFields().get("board_mask").contains("H"), "Mines mask hides hazards while playing");
        assertEquals("false", minesSpec.privateFields().get("own_active"));
        assertTrue(minesSpec.controls().isEmpty());
        assertEquals(0, minesCtx.lastVisualState().intField("revealed_hazard_mask", -1));
        assertEquals(-1, minesCtx.lastVisualState().intField("triggered_hazard_index", 0));
        mines.cancel(minesCtx);
        assertEquals(GrandVisualState.STATE_CANCELLED, minesCtx.lastVisualState().state());
        assertEquals(0, minesCtx.lastVisualState().intField("revealed_hazard_mask", 0));

        // Crash: 6 riders, crash point hidden until finish, spectator gets no stop control
        TestSessionContext crashCtx = seededCtx(4211L, List.of(p1, p2, p3, p4, p5, p6));
        CrashHandler crash = new CrashHandler();
        for (UUID rider : List.of(p1, p2, p3, p4, p5, p6)) {
            crash.onAction(crashCtx, rider, "board", "");
        }
        assertEquals(MinigamePhase.PLAYING, crash.phase());
        crashCtx.advanceTicks(2);
        crash.onTelemetryTick(crashCtx);
        MinigameProjection crashRider = crash.project(crashCtx, p1);
        MinigameProjection crashSpec = crash.project(crashCtx, null);
        assertFalse(crashRider.publicFields().containsKey("crash_tick"));
        assertFalse(crashRider.publicFields().containsKey("crash_altitude_basis"));
        assertFalse(crashCtx.lastVisualState().ints().containsKey("crash_tick"));
        assertFalse(crashCtx.lastVisualState().ints().containsKey("crash_altitude_basis"));
        assertEquals("false", crashSpec.privateFields().get("own_boarded"));
        assertTrue(crashSpec.controls().isEmpty());

        // Hi-Lo: only 1 current card exposed; non-active player rejected
        TestSessionContext hiloCtx = seededCtx(4212L, List.of(p1));
        HiLoHandler hilo = new HiLoHandler();
        hilo.onAction(hiloCtx, p1, "start_round", "");
        MinigameProjection hiloProj = hilo.project(hiloCtx, p1);
        assertEquals(1, hiloProj.publicCards().size(), "Hi-Lo exposes only current card");
        assertEquals(1, hiloCtx.lastVisualState().publicCards().size());
        assertThrows(IllegalArgumentException.class, () -> hilo.onAction(hiloCtx, p2, "guess", "higher"),
                "Non-active player cannot act in Hi-Lo");

        // Andar Bahar: staging choices private per player; only revealed cards emitted during play
        TestSessionContext abCtx = seededCtx(4213L, List.of(p1, p2, p3, p4));
        AndarBaharHandler ab = new AndarBaharHandler();
        ab.onAction(abCtx, p1, "select_side", "andar");
        assertEquals(MinigamePhase.STAGING, ab.phase());
        assertEquals("andar", ab.project(abCtx, p1).privateFields().get("own_side"));
        assertFalse(ab.project(abCtx, p2).privateFields().containsKey("own_side"));
        assertFalse(ab.project(abCtx, p2).publicFields().containsKey("own_side"));
        assertFalse(ab.project(abCtx, null).privateFields().containsKey("own_side"));
        ab.onAction(abCtx, p1, "deal_now", "");
        MinigameProjection abPlaying = ab.project(abCtx, p1);
        int dealt = Integer.parseInt(abPlaying.publicFields().get("dealt_count"));
        assertEquals(dealt + 1, abPlaying.publicCards().size(), "Andar Bahar emits only joker + already-dealt cards");
    }

    // ---------- 4F: Defensive Network Payload & Codec Hardening ----------

    @Test
    void wireCodecsRejectMalformedOversizedAndMismatchedPayloads() {
        // TableAction: wrong protocol version, negative revision, bad action ID, bad amount, bad option
        RegistryFriendlyByteBuf badV2Ver = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        badV2Ver.writeVarInt(CasinoNetworking.PROTOCOL_VERSION + 1);
        badV2Ver.writeBlockPos(BlockPos.ZERO);
        badV2Ver.writeVarLong(1L);
        badV2Ver.writeUtf("join");
        badV2Ver.writeUtf("");
        badV2Ver.writeUtf("");
        assertThrows(IllegalArgumentException.class, () -> TableAction.CODEC.decode(badV2Ver));

        assertThrows(IllegalArgumentException.class, () -> new TableAction(BlockPos.ZERO, -1L, "join", "", ""));
        assertThrows(IllegalArgumentException.class, () -> new TableAction(BlockPos.ZERO, 1L, "JOIN!", "", ""));
        assertThrows(IllegalArgumentException.class, () -> new TableAction(BlockPos.ZERO, 1L, "a".repeat(41), "", ""));
        assertThrows(IllegalArgumentException.class, () -> new TableAction(BlockPos.ZERO, 1L, "bet", "-50", ""));
        assertThrows(IllegalArgumentException.class, () -> new TableAction(BlockPos.ZERO, 1L, "bet", "9".repeat(33), ""));
        assertThrows(IllegalArgumentException.class, () -> new TableAction(BlockPos.ZERO, 1L, "bet", "10", "red;drop"));

        // MinigameActionPayload: wrong protocol version, malformed sessionId, bad option
        RegistryFriendlyByteBuf badV3Ver = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        badV3Ver.writeVarInt(MinigameNetworking.PROTOCOL_VERSION_V3 - 1);
        badV3Ver.writeBlockPos(BlockPos.ZERO);
        badV3Ver.writeUtf("");
        badV3Ver.writeVarLong(1L);
        badV3Ver.writeUtf("mines");
        badV3Ver.writeUtf("reveal");
        badV3Ver.writeUtf("0");
        assertThrows(IllegalArgumentException.class, () -> MinigameActionPayload.CODEC.decode(badV3Ver));

        assertThrows(IllegalArgumentException.class,
                () -> new MinigameActionPayload(BlockPos.ZERO, "not-a-hex-uuid!", 1L, "mines", "reveal", "0"));
        assertThrows(IllegalArgumentException.class,
                () -> new MinigameActionPayload(BlockPos.ZERO, UUID.randomUUID().toString(), -5L, "mines", "reveal", "0"));
        assertThrows(IllegalArgumentException.class,
                () -> new MinigameActionPayload(BlockPos.ZERO, UUID.randomUUID().toString(), 1L, "mines", "reveal", "0;exec"));

        // MinigameSnapshotPayload: invalid card code, seat overflow, oversized field value
        assertThrows(IllegalArgumentException.class, () -> new MinigameSnapshotPayload(
                BlockPos.ZERO, 1L, "stud", UUID.randomUUID().toString(), "", "playing", true,
                0, 5, 4, true, Map.of(), Map.of(), List.of(), List.of(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MinigameSnapshotPayload(
                BlockPos.ZERO, 1L, "stud", UUID.randomUUID().toString(), "", "playing", true,
                0, 1, 4, true, Map.of(), Map.of(), List.of("ZZ"), List.of(), List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new MinigameSnapshotPayload(
                BlockPos.ZERO, 1L, "stud", UUID.randomUUID().toString(), "", "playing", true,
                0, 1, 4, true, Map.of("k", "x".repeat(193)), Map.of(), List.of(), List.of(), List.of(), List.of()));

        // GrandVisualState: privacy invariant enforcement
        assertThrows(IllegalArgumentException.class, () -> GrandVisualState.builder("mines")
                .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CELL_REVEAL)
                .putInt("revealed_hazard_mask", 1).build());
        assertThrows(IllegalArgumentException.class, () -> GrandVisualState.builder("crash")
                .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_FLIGHT_TICK)
                .putInt("crash_tick", 50).build());
        assertThrows(IllegalArgumentException.class, () -> GrandVisualState.builder("stud")
                .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CARD_DEAL)
                .publicCards(List.of(CardCode.encode(new Card(Card.Rank.ACE, Card.Suit.SPADES)),
                        CardCode.encode(new Card(Card.Rank.KING, Card.Suit.HEARTS)))).build());
        assertThrows(IllegalArgumentException.class, () -> GrandVisualState.builder("poker")
                .state(GrandVisualState.STATE_PLAYING, GrandVisualState.EVENT_CARD_DEAL)
                .putInt("secret_seed", 123).build());
    }

    // ---------- 4G: Admin Permission & Structure Confirmation Boundaries ----------

    @Test
    void adminConfigRejectsOutOfBoundsPermissionLevelsAndStructureTokensEnforceActorDimensionTtlAndSingleUse() {
        CasinoConfig base = CasinoConfig.defaults();
        assertThrows(IllegalArgumentException.class, () -> new CasinoConfig(
                CasinoConfig.SCHEMA, true, SettlementMode.INSTANT, false, List.of(), 0,
                AiProfile.BALANCED, true, 0.55F, BigInteger.ONE, base.maximumWager(), base.maximumRoundTotal(),
                base.reservationTicks(), 6, 32, 32, base.bettingTicks(), base.actionTicks(),
                base.animationTicks(), base.resultTicks(), SlotRules.defaults(),
                RouletteRules.european(), RouletteRules.american(), BlackjackRound.Rules.defaults(),
                HoldemRound.Rules.defaults(), false, 1, 3, CasinoConfig.DEFAULT_MAX_STRUCTURE_PLACEMENT_VOLUME, Map.of()),
                "adminPermissionLevel=1 must be rejected (minimum is 2)");
        assertThrows(IllegalArgumentException.class, () -> new CasinoConfig(
                CasinoConfig.SCHEMA, true, SettlementMode.INSTANT, false, List.of(), 0,
                AiProfile.BALANCED, true, 0.55F, BigInteger.ONE, base.maximumWager(), base.maximumRoundTotal(),
                base.reservationTicks(), 6, 32, 32, base.bettingTicks(), base.actionTicks(),
                base.animationTicks(), base.resultTicks(), SlotRules.defaults(),
                RouletteRules.european(), RouletteRules.american(), BlackjackRound.Rules.defaults(),
                HoldemRound.Rules.defaults(), false, 2, 1, CasinoConfig.DEFAULT_MAX_STRUCTURE_PLACEMENT_VOLUME, Map.of()),
                "structureAdminPermissionLevel=1 must be rejected (minimum is 2)");

        // Structure confirmation token actor, dimension, TTL, and single-use replay protection
        UUID adminA = UUID.randomUUID();
        UUID adminB = UUID.randomUUID();
        StubPlacementWorld world = new StubPlacementWorld("minecraft:overworld", 100L);
        GrandStructurePlacer.PlacementResult needsConfirm = GrandStructurePlacer.place(
                world, new BlockPos(0, 64, 0), "salon_royale", adminA, 300_000L, false);
        assertTrue(needsConfirm.confirmationRequired());
        String token = needsConfirm.inspection().confirmationToken();
        assertFalse(token.isBlank());

        // Wrong actor cannot hijack token
        GrandStructurePlacer.PlacementResult wrongActor = GrandStructurePlacer.confirmAndPlace(
                world, adminB, token, 300_000L);
        assertFalse(wrongActor.success());

        // Wrong dimension cannot replay token
        StubPlacementWorld nether = new StubPlacementWorld("minecraft:the_nether", 100L);
        GrandStructurePlacer.PlacementResult wrongDim = GrandStructurePlacer.confirmAndPlace(
                nether, adminA, token, 300_000L);
        assertFalse(wrongDim.success());

        // Valid actor + dimension succeeds ONCE; replay fails
        GrandStructurePlacer.PlacementResult ok = GrandStructurePlacer.confirmAndPlace(
                world, adminA, token, 300_000L);
        assertTrue(ok.success(), "Authorized actor confirm succeeds");
        GrandStructurePlacer.PlacementResult replay = GrandStructurePlacer.confirmAndPlace(
                world, adminA, token, 300_000L);
        assertFalse(replay.success(), "Replayed confirmation token must be rejected");

        // Expired TTL token is rejected
        GrandStructurePlacer.PlacementResult needsConfirm2 = GrandStructurePlacer.place(
                world, new BlockPos(0, 64, 0), "salon_royale", adminA, 300_000L, false);
        String token2 = needsConfirm2.inspection().confirmationToken();
        world.tick += GrandStructurePlacer.CONFIRMATION_TTL_TICKS + 1L;
        GrandStructurePlacer.PlacementResult expired = GrandStructurePlacer.confirmAndPlace(
                world, adminA, token2, 300_000L);
        assertFalse(expired.success(), "Expired confirmation token must be rejected");
    }

    private static final class StubPlacementWorld implements GrandStructurePlacer.PlacementWorld {
        private final String dim;
        long tick;

        StubPlacementWorld(String dim, long tick) {
            this.dim = dim;
            this.tick = tick;
        }

        @Override public String dimensionId() { return dim; }
        @Override public long currentTick() { return tick; }
        @Override public int minBuildHeight() { return -64; }
        @Override public int maxBuildHeight() { return 320; }
        @Override public boolean isWithinWorldBorder(BlockPos pos) { return true; }
        @Override public boolean isChunkLoaded(int chunkX, int chunkZ) { return true; }
        @Override public boolean isTemplateAvailable(ResourceLocation templateId) { return true; }
        @Override public Vec3i templateSize(ResourceLocation templateId) { return null; }
        @Override public GrandStructurePlacer.BlockClassification classifyBlock(BlockPos pos) {
            return pos.equals(new BlockPos(0, 64, 0))
                    ? GrandStructurePlacer.BlockClassification.CONTAINER
                    : GrandStructurePlacer.BlockClassification.AIR_OR_REPLACEABLE;
        }
        @Override public int countProtectedEntities(BlockPos min, BlockPos max) { return 0; }
        @Override public GrandStructurePlacer.BlockSnapshot captureSnapshot(BlockPos pos) {
            return new GrandStructurePlacer.BlockSnapshot(pos, "air", null);
        }
        @Override public void cancelStaleCleanups(BlockPos min, BlockPos max) { }
        @Override public boolean placeSegment(com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog.Segment segment, BlockPos segOrigin) { return true; }
        @Override public boolean verifyAnchor(BlockPos structureOrigin, com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog.AnchorPlacement anchor) { return true; }
        @Override public boolean restoreSnapshot(GrandStructurePlacer.BlockSnapshot snapshot) { return true; }
    }
}
