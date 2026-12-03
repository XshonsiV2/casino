package com.xshonsi.cobbleroyale.game.v3.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.game.cards.Card;
import com.xshonsi.cobbleroyale.game.v3.omaha.BoundedOmahaAgent;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaHandEvaluator;
import com.xshonsi.cobbleroyale.game.v3.omaha.OmahaRound;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class V3SecurityAndRegistryTest {
    @BeforeAll
    static void initRegistry() {
        V3MinigameBootstrap.initialize();
    }

    @Test
    void allTwelveMinigamesRegisteredIdleZeroWorkRejectMalformedActionsAndProduceWireValidSnapshots() {
        assertEquals(12, MinigameRegistry.registeredIds().size());
        UUID player = UUID.randomUUID();
        UUID spectator = UUID.randomUUID();

        for (MinigameId id : MinigameId.values()) {
            assertTrue(MinigameRegistry.isRegistered(id), "Missing registry entry: " + id.id());
            MinigameHandler handler = MinigameRegistry.create(id);
            assertEquals(id, handler.id());
            assertEquals(MinigamePhase.LOBBY, handler.phase());

            TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(1, 2, 3, 4, 5, 6));
            ctx.seat(player, "Alice");

            // Zero-work idle tick invariant in LOBBY
            assertFalse(handler.onTick(ctx), "Idle lobby tick must return false for " + id.id());

            // Unknown/forged action MUST throw IllegalArgumentException
            assertThrows(IllegalArgumentException.class,
                    () -> handler.onAction(ctx, player, "forged_admin_payout", "999999"),
                    "Must reject unknown action on " + id.id());

            // Projection for both seated player and spectator must serialize cleanly over v3 wire codec
            for (UUID viewer : List.of(player, spectator)) {
                MinigameProjection proj = handler.project(ctx, viewer);
                MinigameSnapshotPayload payload = new MinigameSnapshotPayload(
                        new BlockPos(1, 64, 2), 1L, id.id(),
                        ctx.sessionId().toString(), "",
                        proj.phase(), true,
                        ctx.sessionPoints(viewer), 1, id.maxSeats(), viewer.equals(player),
                        proj.publicFields(), proj.privateFields(),
                        proj.publicCards(), proj.privateCards(),
                        proj.lines(), proj.controls()
                );
                RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
                try {
                    MinigameSnapshotPayload.CODEC.encode(buf, payload);
                    assertEquals(payload, MinigameSnapshotPayload.CODEC.decode(buf));
                    assertEquals(0, buf.readableBytes());
                } finally {
                    buf.release();
                }
            }
        }
    }

    @Test
    void sessionPointsCapPreventsOverflowAndResetOnUnseat() {
        UUID player = UUID.randomUUID();
        TestSessionContext ctx = new TestSessionContext(bound -> 0);
        ctx.seat(player, "Alice");

        ctx.addSessionPoints(player, -50);
        assertEquals(0, ctx.sessionPoints(player));
        ctx.addSessionPoints(player, Integer.MAX_VALUE);
        assertEquals(MinigamePhase.MAX_SESSION_POINTS, ctx.sessionPoints(player));

        ctx.unseat(player);
        assertEquals(0, ctx.sessionPoints(player));
    }

    @Test
    void allTwelveJsonFixturesExistAndMatchRatifiedIds() throws IOException {
        Path fixturesDir = Path.of("docs/v3/fixtures");
        for (MinigameId id : MinigameId.values()) {
            Path file = fixturesDir.resolve(id.id() + ".json");
            assertTrue(Files.exists(file), "Missing fixture: " + file);
            JsonObject obj = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            assertEquals(id.id(), obj.get("gameId").getAsString());
            assertNotNull(obj.getAsJsonObject("sampleAction"));
            assertNotNull(obj.getAsJsonObject("sampleSnapshots"));
        }
    }

    @Test
    void omahaEvaluatorAndBoundedAgentStayFastAndStrictlyLegal() {
        List<Card> hole = List.of(
                new Card(Card.Rank.ACE, Card.Suit.SPADES),
                new Card(Card.Rank.KING, Card.Suit.SPADES),
                new Card(Card.Rank.QUEEN, Card.Suit.HEARTS),
                new Card(Card.Rank.JACK, Card.Suit.HEARTS)
        );
        List<Card> board = List.of(
                new Card(Card.Rank.TEN, Card.Suit.SPADES),
                new Card(Card.Rank.NINE, Card.Suit.SPADES),
                new Card(Card.Rank.TWO, Card.Suit.CLUBS),
                new Card(Card.Rank.THREE, Card.Suit.DIAMONDS),
                new Card(Card.Rank.FOUR, Card.Suit.HEARTS)
        );
        int expected = OmahaHandEvaluator.bestScore(hole, board);
        for (int i = 0; i < 200; i++) {
            assertEquals(expected, OmahaHandEvaluator.bestScore(hole, board));
        }

        BoundedOmahaAgent agent = new BoundedOmahaAgent();
        Set<OmahaRound.Action> legal = Set.of(OmahaRound.Action.FOLD, OmahaRound.Action.CALL, OmahaRound.Action.RAISE);
        BoundedOmahaAgent.PublicContext pubCtx = new BoundedOmahaAgent.PublicContext(
                OmahaRound.Street.FLOP, hole, board.subList(0, 3),
                100, 900, 20, 40, 120, 2, legal
        );
        for (int i = 0; i < 100; i++) {
            BoundedOmahaAgent.Decision d = agent.decide(pubCtx, TestSessionContext.sequenceRng(i + 1, i + 7, i + 13));
            assertTrue(legal.contains(d.action()));
            if (d.action() == OmahaRound.Action.RAISE) {
                assertNotNull(d.raiseTo());
                assertTrue(d.raiseTo() >= 40 && d.raiseTo() <= 120);
            }
        }
    }
}
