package com.xshonsi.cobbleroyale.game.v3.core;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MinigameFundingTest {
    private static final UUID PLAYER = UUID.fromString("12345678-abcd-4321-8765-123456789012");

    @ParameterizedTest(name = "{0} waits for funding and quotes an authoritative gross return")
    @CsvSource({
            "coin_flip,flip,crown,1960",
            "hilo,start_round,'',0",
            "chuck_a_luck,select_number,1,4000",
            "red_dog,start_round,'',-1",
            "fan_tan,select_sector,4,3850",
            "andar_bahar,select_side,andar,-1",
            "boule,select_zone,number:1,8000",
            "stud,start_round,'',2000",
            "mines,start_round,5,-1",
            "limbo,launch,200,1940",
            "crash,board,'',970",
            "omaha,start_round,'',-1"
    })
    void handlersGateOutcomesAndKeepPracticePointsSeparate(String game, String action, String option, int expected) {
        V3MinigameBootstrap.initialize();
        MinigameHandler handler = MinigameRegistry.create(MinigameId.byId(game));
        FundingContext ctx = new FundingContext();
        ctx.seat(PLAYER, "player");
        assertTrue(handler.onAction(ctx, PLAYER, action, option));
        assertEquals(List.of(PLAYER), ctx.participants);
        assertNotNull(ctx.roundId());
        assertNull(ctx.lastVisualState());
        assertTrue(ctx.gross.isEmpty());

        ctx.start.run();
        finish(handler, ctx);
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(1, ctx.gross.size());
        int gross = ctx.gross.get(PLAYER);
        assertTrue(gross >= 0 && gross <= 100_000 * handler.id().reservedWagerUnits());
        if (expected >= 0) {
            assertEquals(expected, gross);
        }
        assertEquals(0, ctx.sessionPoints(PLAYER));
        assertTrue(handler.project(ctx, null).privateCards().isEmpty());
    }

    private static void finish(MinigameHandler handler, FundingContext ctx) {
        if (!MinigamePhase.PLAYING.equals(handler.phase())) {
            return;
        }
        switch (handler.id()) {
            case HILO -> handler.onAction(ctx, PLAYER, "finish_round", "");
            case RED_DOG -> handler.onAction(ctx, PLAYER, "draw_third", "");
            case STUD -> handler.onAction(ctx, PLAYER, "fold", "");
            case CRASH -> {
                ctx.advanceTicks(3);
                handler.onAction(ctx, PLAYER, "stop", "");
            }
            case MINES -> {
                handler.onAction(ctx, PLAYER, "reveal", "0");
                if (MinigamePhase.PLAYING.equals(handler.phase())) {
                    handler.onAction(ctx, PLAYER, "finish_round", "");
                }
            }
            case ANDAR_BAHAR -> {
                for (int i = 0; i < 51 && MinigamePhase.PLAYING.equals(handler.phase()); i++) {
                    ctx.advanceTicks(50);
                    handler.onTick(ctx);
                }
            }
            case OMAHA -> {
                for (int i = 0; i < 12 && MinigamePhase.PLAYING.equals(handler.phase()); i++) {
                    if (handler.project(ctx, PLAYER).controls().stream().anyMatch(c -> c.actionId().equals("fold"))) {
                        handler.onAction(ctx, PLAYER, "fold", "");
                    } else {
                        ctx.advanceTicks(100);
                        handler.onTick(ctx);
                    }
                }
            }
            default -> throw new AssertionError("Unexpected active game " + handler.id());
        }
    }

    private static final class FundingContext extends TestSessionContext {
        private List<UUID> participants;
        private Runnable start;
        private final Map<UUID, Integer> gross = new LinkedHashMap<>();

        FundingContext() {
            super(sequenceRng(0));
        }

        @Override
        public void afterFunding(List<UUID> participants, Runnable start) {
            assertNull(this.start);
            this.participants = List.copyOf(participants);
            this.start = start;
        }

        @Override
        public void award(UUID playerId, int practicePoints, int grossPermille) {
            assertNotNull(start);
            assertFalse(gross.containsKey(playerId), "The round must award once per participant");
            assertTrue(participants.contains(playerId));
            gross.put(playerId, grossPermille);
        }
    }
}
