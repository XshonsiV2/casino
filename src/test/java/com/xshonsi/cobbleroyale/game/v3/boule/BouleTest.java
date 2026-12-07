package com.xshonsi.cobbleroyale.game.v3.boule;

import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameProjection;
import com.xshonsi.cobbleroyale.game.v3.core.TestSessionContext;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BouleTest {
    @Test
    void nineSectorWheelOrderAndGoldFiveNeutralizesAllOutsideZones() {
        assertEquals(9, BouleSector.WHEEL_ORDER.size());
        for (int idx = 0; idx < 9; idx++) {
            BouleSector sector = BouleSector.atWheelIndex(idx);
            assertEquals(idx, sector.wheelIndex());
            assertEquals(sector, BouleSector.ofNumber(sector.number()));
        }

        // Gold 5 loses all 6 outside zones and wins only straight number:5
        BouleSector five = BouleSector.ofNumber(5);
        assertTrue(five.isGoldFive());
        for (String outside : new String[]{"red", "black", "odd", "even", "low", "high"}) {
            BouleRound.Zone zone = BouleRound.Zone.parse("outside:" + outside);
            assertFalse(zone.matches(five), "Sector 5 must neutralize outside:" + outside);
            assertEquals(0, zone.pointsIfMatched(five));
        }
        assertEquals(40, BouleRound.Zone.parse("number:5").pointsIfMatched(five));

        // Verify authentic color/parity/range mapping for all 9 sectors
        assertTrue(BouleSector.ofNumber(1).isRed() && BouleSector.ofNumber(1).isOdd() && BouleSector.ofNumber(1).isLow());
        assertTrue(BouleSector.ofNumber(2).isBlack() && BouleSector.ofNumber(2).isEven() && BouleSector.ofNumber(2).isLow());
        assertTrue(BouleSector.ofNumber(6).isRed() && BouleSector.ofNumber(6).isEven() && BouleSector.ofNumber(6).isHigh());
        assertTrue(BouleSector.ofNumber(9).isBlack() && BouleSector.ofNumber(9).isOdd() && BouleSector.ofNumber(9).isHigh());

        // Roulette numbers 0, 10, 36, 37 MUST be rejected
        assertThrows(IllegalArgumentException.class, () -> BouleSector.ofNumber(0));
        assertThrows(IllegalArgumentException.class, () -> BouleSector.ofNumber(10));
        assertThrows(IllegalArgumentException.class, () -> BouleRound.Zone.parse("number:0"));
        assertThrows(IllegalArgumentException.class, () -> BouleRound.Zone.parse("number:37"));
        assertThrows(IllegalArgumentException.class, () -> BouleRound.Zone.parse("outside:dozen1"));
    }

    @Test
    void exhaustsAllSectorsForEveryStraightAndOutsideZone() {
        List<Integer> wheel = List.of(1, 4, 7, 2, 5, 8, 3, 6, 9);
        var cover = new HashMap<String, Set<Integer>>();
        for (int i = 1; i <= 9; i++) {
            cover.put("number:" + i, Set.of(i));
        }
        cover.put("outside:red", Set.of(1, 3, 6, 8));
        cover.put("outside:black", Set.of(2, 4, 7, 9));
        cover.put("outside:odd", Set.of(1, 3, 7, 9));
        cover.put("outside:even", Set.of(2, 4, 6, 8));
        cover.put("outside:low", Set.of(1, 2, 3, 4));
        cover.put("outside:high", Set.of(6, 7, 8, 9));
        UUID player = new UUID(1, 1);
        for (int i = 0; i < wheel.size(); i++) {
            int draw = i;
            int number = wheel.get(i);
            cover.forEach((id, expected) -> {
                var result = new BouleRound().spin(Map.of(player, BouleRound.Zone.parse(id)), bound -> {
                    assertEquals(9, bound);
                    return draw;
                });
                assertEquals(number, result.landed().number());
                var outcome = result.outcomes().get(player);
                assertEquals(expected.contains(number), outcome.matched());
                int award = id.startsWith("number:") ? 40 : 15;
                assertEquals(expected.contains(number) ? award : 0, outcome.roundPoints());
            });
        }
    }

    @Test
    void keepsSelectionsPrivateAndHistoryAlignedWithEachFundedSettlement() {
        UUID alice = new UUID(2, 1);
        UUID bob = new UUID(2, 2);
        UUID carol = new UUID(2, 3);
        Map<UUID, Integer> gross = new HashMap<>();
        var ctx = new TestSessionContext(bound -> 0) {
            @Override
            public void award(UUID player, int points, int multiplierMilli) {
                gross.put(player, multiplierMilli);
                super.award(player, points, multiplierMilli);
            }
        };
        ctx.seat(alice, "Alice");
        ctx.seat(bob, "Bob");
        ctx.seat(carol, "Carol");
        BouleHandler handler = new BouleHandler();

        handler.onAction(ctx, alice, "select_zone", "number:5");
        handler.onAction(ctx, bob, "select_zone", "outside:red");
        assertEquals(MinigamePhase.STAGING, handler.phase());
        assertFalse(handler.project(ctx, null).privateFields().containsKey("own_zone"));
        assertEquals("outside:red", handler.project(ctx, bob).privateFields().get("own_zone"));
        assertFalse(handler.project(ctx, carol).publicFields().containsKey("winning_sector"));

        List<Integer> history = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            int index = (i + 4) % 9;
            ctx.setRng(bound -> index);
            handler.onAction(ctx, carol, "select_zone", "outside:low");
            int number = BouleSector.atWheelIndex(index).number();
            assertEquals(number, ctx.visualResult());
            assertEquals(index, ctx.visualAux());
            assertEquals(number == 5 ? 9_000 : 0, gross.get(alice));
            assertEquals(Set.of(1, 3, 6, 8).contains(number) ? 2_000 : 0, gross.get(bob));
            assertEquals(number < 5 ? 2_000 : 0, gross.get(carol));
            history.addFirst(number);
            if (history.size() > 12) {
                history.removeLast();
            }
            assertEquals(String.join(",", history.stream().map(String::valueOf).toList()),
                    handler.project(ctx, null).publicFields().get("history"));
            handler.onAction(ctx, alice, "new_round", "");
            handler.onAction(ctx, alice, "select_zone", "number:5");
            handler.onAction(ctx, bob, "select_zone", "outside:red");
        }
    }

    @Test
    void expiresStagingWithoutARewardForAPlayerWhoLeft() {
        UUID alice = new UUID(3, 1);
        UUID bob = new UUID(3, 2);
        UUID carol = new UUID(3, 3);
        var draws = new AtomicInteger();
        var ctx = new TestSessionContext(bound -> {
            draws.incrementAndGet();
            return 0;
        });
        ctx.seat(alice, "Alice");
        ctx.seat(bob, "Bob");
        ctx.seat(carol, "Carol");
        var handler = new BouleHandler();
        handler.onAction(ctx, alice, "select_zone", "number:1");
        handler.onAction(ctx, bob, "select_zone", "outside:red");
        ctx.unseat(bob);
        assertTrue(handler.onPlayerLeave(ctx, bob));
        ctx.advanceTicks(199);
        assertFalse(handler.onTick(ctx));
        assertEquals(0, draws.get());

        ctx.advanceTicks(1);
        assertTrue(handler.onTick(ctx));
        assertEquals(1, draws.get());
        assertEquals(40, ctx.sessionPoints(alice));
        assertEquals(0, ctx.sessionPoints(bob));
        assertEquals(0, ctx.sessionPoints(carol));
        assertEquals("1", handler.project(ctx, bob).publicFields().get("history"));

        ctx.advanceTicks(100);
        assertTrue(handler.onTick(ctx));
        assertEquals(MinigamePhase.LOBBY, handler.phase());
        assertFalse(handler.project(ctx, alice).publicFields().containsKey("winning_sector"));
    }

    @Test
    void handlerMapsWheelIndexToSnapshotSectorConsistently() {
        UUID p = UUID.randomUUID();
        // Wheel index 6 => sector 3 (RED)
        TestSessionContext ctx = new TestSessionContext(bound -> 6);
        ctx.seat(p, "Alice");
        BouleHandler handler = new BouleHandler();

        assertTrue(handler.onAction(ctx, p, "select_zone", "outside:red"));
        assertEquals(MinigamePhase.SHOWING, handler.phase());
        assertEquals(15, ctx.sessionPoints(p));

        MinigameProjection proj = handler.project(ctx, p);
        assertEquals("3", proj.publicFields().get("winning_sector"));
        assertEquals("6", proj.publicFields().get("winning_index"));
        assertEquals("red", proj.publicFields().get("winning_color"));
        assertEquals(3, ctx.visualResult());
        assertEquals(6, ctx.visualAux());
    }
}
