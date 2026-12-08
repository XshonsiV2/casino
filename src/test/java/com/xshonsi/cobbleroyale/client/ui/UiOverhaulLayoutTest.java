package com.xshonsi.cobbleroyale.client.ui;

import com.xshonsi.cobbleroyale.client.screen.ReferenceScreenLayout;
import com.xshonsi.cobbleroyale.client.screen.RouletteScreenLayout;
import com.xshonsi.cobbleroyale.client.screen.TableUiState;
import com.xshonsi.cobbleroyale.client.screen.slots.SlotsTableView;
import com.xshonsi.cobbleroyale.client.ui.animation.UiMotion;
import com.xshonsi.cobbleroyale.client.ui.layout.BlackjackTableLayout;
import com.xshonsi.cobbleroyale.client.ui.layout.LayoutCache;
import com.xshonsi.cobbleroyale.client.ui.layout.PokerOvalLayout;
import com.xshonsi.cobbleroyale.client.ui.layout.UiRect;
import com.xshonsi.cobbleroyale.client.ui.theme.GameTheme;
import com.xshonsi.cobbleroyale.client.ui.theme.RoyalePalette;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.roulette.RouletteBoardGeometry;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

final class UiOverhaulLayoutTest {
    @ParameterizedTest(name = "{2} ({0}x{1})")
    @MethodSource("resolutionMatrix")
    void slotsCabinetAndLeverFitCleanlyAcrossResolutions(int w, int h, String label) {
        ReferenceScreenLayout ref = ReferenceScreenLayout.fit(w, h, GameKind.SLOTS);
        UiRect stage = new UiRect(ref.stage().x(), ref.stage().y(), ref.stage().width(), ref.stage().height());
        SlotsTableView.CabinetMetrics m = SlotsTableView.computeMetrics(stage);

        assertAll(
                () -> assertTrue(m.reelWidth() >= 48, "Reels visible width at " + label),
                () -> assertTrue(m.reelHeight() >= 24, "Reels visible height at " + label),
                () -> assertTrue(m.cabinetBox().x() >= stage.x() - 2, "Cabinet inside left at " + label),
                () -> assertTrue(m.leverHitbox().width() >= 16, "Lever hitbox usable at " + label),
                () -> assertTrue(m.leverHitbox().x() >= m.cabinetBox().right(), "Lever clear of cabinet at " + label)
        );
    }

    @ParameterizedTest(name = "{2} ({0}x{1})")
    @MethodSource("resolutionMatrix")
    void blackjackSingleAndSplitHandsFitWithoutOverlap(int w, int h, String label) {
        ReferenceScreenLayout ref = ReferenceScreenLayout.fit(w, h, GameKind.BLACKJACK);
        UiRect stage = new UiRect(ref.stage().x(), ref.stage().y(), ref.stage().width(), ref.stage().height());
        UiRect actions = new UiRect(ref.actionBox().x(), ref.actionBox().y(), ref.actionBox().width(), ref.actionBox().height());

        for (int hands = 1; hands <= 4; hands++) {
            BlackjackTableLayout bj = BlackjackTableLayout.fit(stage, actions, hands);
            int expectedHands = hands;
            assertAll(
                    () -> assertEquals(expectedHands, bj.playerHands().size()),
                    () -> {
                        if (stage.height() < 80) {
                            assertTrue(bj.resultBanner().bottom() <= bj.dealerArea().y(), "Compact result above both hands");
                            assertFalse(bj.dealerArea().overlaps(bj.playerHands().getFirst()), "Compact card rows overlap");
                        } else {
                            assertTrue(bj.dealerArea().bottom() <= bj.resultBanner().y(), "Dealer above banner at " + label);
                        }
                    },
                    () -> assertTrue(bj.resultBanner().bottom() <= bj.playerHands().getFirst().y(), "Banner above hands at " + label),
                    () -> {
                        for (int i = 0; i < bj.playerHands().size() - 1; i++) {
                            assertFalse(bj.playerHands().get(i).overlaps(bj.playerHands().get(i + 1)),
                                    "Split hands must not overlap at " + label);
                        }
                    }
            );
        }
    }

    @ParameterizedTest(name = "{2} ({0}x{1})")
    @MethodSource("resolutionMatrix")
    void pokerOvalAdaptsFromTwoToNineParticipantsWithoutOverlap(int w, int h, String label) {
        ReferenceScreenLayout ref = ReferenceScreenLayout.fit(w, h, GameKind.POKER);
        UiRect stage = new UiRect(ref.stage().x(), ref.stage().y(), ref.stage().width(), ref.stage().height());

        for (int opponents = 1; opponents <= 8; opponents++) {
            PokerOvalLayout poker = PokerOvalLayout.fit(stage, opponents);
            int expected = opponents;
            assertAll(
                    () -> assertEquals(expected, poker.opponentSeats().size()),
                    () -> assertTrue(poker.localSeatBox().bottom() <= stage.bottom(),
                            "Local player anchored inside bottom at " + label),
                    () -> assertTrue(poker.potBadge().bottom() <= poker.communityBox().y(),
                            "Pot badge above community cards at " + label),
                    () -> {
                        for (UiRect seat : poker.opponentSeats()) {
                            assertFalse(seat.overlaps(poker.localSeatBox()),
                                    "Opponent must not overlap local player at " + label);
                        }
                    }
            );
        }
    }

    @ParameterizedTest(name = "{2} ({0}x{1})")
    @MethodSource("resolutionMatrix")
    void europeanAndAmericanRouletteKeepExactGeometryAndDistinctThemes(int w, int h, String label) {
        RouletteScreenLayout layout = RouletteScreenLayout.fit(w, h);
        RouletteBoardGeometry eu = layout.boardGeometry(false);
        RouletteBoardGeometry us = layout.boardGeometry(true);

        assertAll(
                () -> assertEquals(157, eu.anchors().size()),
                () -> assertEquals(158, us.anchors().size()),
                () -> assertNotEquals(GameTheme.EUROPEAN_ROULETTE.outerCase, GameTheme.AMERICAN_ROULETTE.outerCase),
                () -> assertNotEquals(GameTheme.EUROPEAN_ROULETTE.feltTint, GameTheme.AMERICAN_ROULETTE.feltTint),
                () -> {
                    if (!layout.tabbed()) {
                        assertTrue(layout.wheelBox().bottom() <= layout.boardBox().y(),
                                "Wheel and board never overlap when stacked at " + label);
                    }
                }
        );
    }

    @Test
    void parsesServerAuthoritativeSlotRulesBlackjackSplitsAndNineSeatPokerState() {
        // 1. Custom server slot rules (NOT defaults!)
        TableSnapshot slotSnap = new TableSnapshot(BlockPos.ZERO, 1L, "slots", true, List.of(
                new TableText("casino.cobbleroyale.slots.rule", "star", "77"),
                new TableText("casino.cobbleroyale.slots.rule", "berry", "12"),
                new TableText("casino.cobbleroyale.slots.rule", "poke_ball", "3")
        ), List.of());
        TableUiState state = new TableUiState();
        state.update(slotSnap, GameKind.SLOTS, Locale.US, "Steve");
        assertEquals(3, state.slotPaytable().size());
        assertEquals(SlotSymbol.STAR, state.slotPaytable().get(0).symbol());
        assertEquals(77, state.slotPaytable().get(0).tripleMultiplier());

        // 2. Blackjack split hands
        TableSnapshot bjSnap = new TableSnapshot(BlockPos.ZERO, 2L, "blackjack", true, List.of(
                new TableText("casino.cobbleroyale.blackjack.active_hand", "1", "2"),
                new TableText("casino.cobbleroyale.blackjack.own_score", "18"),
                new TableText("casino.cobbleroyale.blackjack.hand", "Steve", "8♠  9♥", "17", "100"),
                new TableText("casino.cobbleroyale.blackjack.hand", "Steve", "8♣  10♦", "18", "100")
        ), List.of());
        state.update(bjSnap, GameKind.BLACKJACK, Locale.US, "Steve");
        assertEquals(2, state.blackjackOwnHands().size());
        assertFalse(state.blackjackOwnHands().get(0).active());
        assertTrue(state.blackjackOwnHands().get(1).active());
        assertEquals(2, state.blackjackOwnHands().get(1).cards().size());

        // 3. Nine-player poker table + exact pot aggregation + blinds
        List<TableText> pokerLines = new ArrayList<>();
        pokerLines.add(new TableText("casino.cobbleroyale.poker.blinds", "25", "50"));
        pokerLines.add(new TableText("casino.cobbleroyale.poker.dealer", "CobbleBot"));
        pokerLines.add(new TableText("casino.cobbleroyale.round.turn", "Steve"));
        pokerLines.add(new TableText("casino.cobbleroyale.poker.seat.active", "Steve", "950", "50"));
        pokerLines.add(new TableText("casino.cobbleroyale.poker.seat.all_in", "CobbleBot", "0", "200"));
        for (int i = 1; i <= 7; i++) {
            pokerLines.add(new TableText("casino.cobbleroyale.poker.seat.folded", "Player" + i, "1000", "25"));
        }
        TableSnapshot pokerSnap = new TableSnapshot(BlockPos.ZERO, 3L, "poker", true, pokerLines, List.of());
        state.update(pokerSnap, GameKind.POKER, Locale.US, "Steve");
        assertEquals(9, state.pokerSeats().size());
        assertEquals("25/50", state.pokerBlindsLabel());
        assertEquals("425", state.pokerPotFormatted()); // 50 + 200 + 7*25 = 425
        assertTrue(state.pokerSeats().get(0).localPlayer());
        assertTrue(state.pokerSeats().get(0).currentTurn());
        assertTrue(state.pokerSeats().get(1).aiControlled());
        assertTrue(state.pokerSeats().get(1).dealer());
        assertEquals(TableUiState.SeatStatus.ALL_IN, state.pokerSeats().get(1).status());
    }

    @Test
    void motionEngineIsTimeDrivenAndHonorsReducedMotion() {
        UiMotion motion = new UiMotion();
        long t0 = System.nanoTime();
        motion.beginFrame(t0);
        motion.triggerLeverPull();
        motion.beginFrame(t0 + 100_000_000L); // +100ms
        assertTrue(motion.leverPull() > 0.2F, "Lever moves forward with elapsed wall time");

        motion.setReducedMotion(true);
        motion.beginFrame(t0 + 150_000_000L);
        assertEquals(0.0F, motion.leverPull(), 0.0001F);
        assertEquals(1.0F, motion.cardDealProgress(0), 0.0001F);
        assertEquals(1.0F, motion.dealerRevealScale(), 0.0001F);
        assertEquals(0.0F, UiMotion.easeOutCubic(0.0F), 0.0001F);
        assertEquals(1.0F, UiMotion.easeOutCubic(1.0F), 0.0001F);
        assertEquals(0.5F, UiMotion.easeInOut(0.5F), 0.0001F);
    }

    @Test
    void layoutCacheEliminatesPerFrameRecomputationAndSpeedsUpRendering() {
        LayoutCache<PokerOvalLayout> cache = new LayoutCache<>();
        UiRect stage = new UiRect(0, 0, 520, 280);

        long tUncachedStart = System.nanoTime();
        int checksum = 0;
        for (int i = 0; i < 5_000; i++) {
            checksum += PokerOvalLayout.fit(stage, 8).opponentSeats().size();
        }
        long uncachedNanos = System.nanoTime() - tUncachedStart;

        long tCachedStart = System.nanoTime();
        for (int i = 0; i < 5_000; i++) {
            checksum += cache.get(520, 280, GameKind.POKER, 8, () -> PokerOvalLayout.fit(stage, 8))
                    .opponentSeats().size();
        }
        long cachedNanos = System.nanoTime() - tCachedStart;

        assertTrue(checksum > 0);
        assertEquals(1L, cache.misses());
        assertEquals(4_999L, cache.hits());
        assertTrue(cachedNanos < uncachedNanos,
                "Cached layout lookup (" + cachedNanos + "ns) should beat uncached (" + uncachedNanos + "ns)");
    }

    @Test
    void allGeneratedGuiAtlasesAndFeltsExistWithExactDimensions() throws Exception {
        Path guiDir = Path.of("src/main/resources/assets/cobbleroyale/textures/gui");
        Map<String, int[]> expected = Map.ofEntries(
                Map.entry("ui_icons.png", new int[]{256, 32}),
                Map.entry("ui_chips.png", new int[]{128, 32}),
                Map.entry("ai_avatars.png", new int[]{144, 24}),
                Map.entry("cards.png", new int[]{64, 48}),
                Map.entry("slot_symbols.png", new int[]{128, 32}),
                Map.entry("marquee.png", new int[]{96, 24}),
                Map.entry("felt_slots.png", new int[]{64, 64}),
                Map.entry("felt_blackjack.png", new int[]{64, 64}),
                Map.entry("felt_poker.png", new int[]{64, 64}),
                Map.entry("felt_european_roulette.png", new int[]{64, 64}),
                Map.entry("felt_american_roulette.png", new int[]{64, 64}),
                Map.entry("grand_v3/terminal_icons.png", new int[]{128, 48})
        );
        for (Map.Entry<String, int[]> entry : expected.entrySet()) {
            Path file = guiDir.resolve(entry.getKey());
            assertTrue(Files.isRegularFile(file), "Missing GUI texture: " + file);
            byte[] bytes = Files.readAllBytes(file);
            assertTrue(bytes.length > 24);
            assertEquals((byte) 0x89, bytes[0]);
            assertEquals((byte) 'P', bytes[1]);
            int w = ByteBuffer.wrap(bytes, 16, 4).getInt();
            int h = ByteBuffer.wrap(bytes, 20, 4).getInt();
            assertEquals(entry.getValue()[0], w, "Width mismatch for " + entry.getKey());
            assertEquals(entry.getValue()[1], h, "Height mismatch for " + entry.getKey());
        }
        assertEquals(0xFF0B0D1A, RoyalePalette.OBSIDIAN);
        assertEquals(0xFF171830, RoyalePalette.CHARCOAL);
        assertEquals(0xFF111428, RoyalePalette.MIDNIGHT_NAVY);
        assertEquals(0xFF0E3E2B, RoyalePalette.DARK_EMERALD);
        assertEquals(0xFF176342, RoyalePalette.FELT_GREEN);
        assertEquals(0xFFC9973A, RoyalePalette.ANTIQUE_GOLD);
        assertEquals(0xFFF5D06A, RoyalePalette.BRIGHT_GOLD);
        assertEquals(0xFFF8F2E4, RoyalePalette.IVORY);
        assertEquals(0xFF741A32, RoyalePalette.BURGUNDY);
        assertEquals(0xFFD63244, RoyalePalette.POKE_CRIMSON);
    }

    private static Stream<Arguments> resolutionMatrix() {
        int[][] requested = {{854, 480}, {1280, 720}, {1920, 1080}, {2560, 1440}, {3440, 1440}};
        var requestedScales = Stream.of(requested).flatMap(screen -> IntStream.rangeClosed(0, 4).mapToObj(scale -> {
            int effective = scale == 0 ? Math.min(screen[0] / 320, screen[1] / 240) : scale;
            String label = screen[0] + "x" + screen[1] + " scale " + (scale == 0 ? "Auto" : scale);
            return Arguments.of(Math.ceilDiv(screen[0], effective), Math.ceilDiv(screen[1], effective), label);
        }));
        return Stream.concat(requestedScales, Stream.of(
                // 720p (16:9) scales 1..3
                Arguments.of(1280, 720, "720p scale 1"),
                Arguments.of(640, 360, "720p scale 2"),
                Arguments.of(426, 240, "720p scale 3"),
                // 1080p (16:9) scales 1..4
                Arguments.of(1920, 1080, "1080p scale 1"),
                Arguments.of(960, 540, "1080p scale 2"),
                Arguments.of(640, 360, "1080p scale 3"),
                Arguments.of(480, 270, "1080p scale 4"),
                // 1440p (16:9) scales 2..4
                Arguments.of(1280, 720, "1440p scale 2"),
                Arguments.of(853, 480, "1440p scale 3"),
                Arguments.of(640, 360, "1440p scale 4"),
                // 4K (16:9) scales 1..4
                Arguments.of(3840, 2160, "4K scale 1"),
                Arguments.of(1920, 1080, "4K scale 2"),
                Arguments.of(960, 540, "4K scale 4"),
                // 16:10 & 21:9 ultrawide
                Arguments.of(960, 600, "16:10 1920x1200 scale 2"),
                Arguments.of(720, 450, "16:10 1440x900 scale 2"),
                Arguments.of(1280, 540, "21:9 2560x1080 scale 2"),
                Arguments.of(1720, 720, "21:9 3440x1440 scale 2"),
                // Compact / small windows
                Arguments.of(854, 480, "854x480 scale 1"),
                Arguments.of(427, 240, "854x480 scale 2"),
                Arguments.of(284, 160, "854x480 scale 3"),
                Arguments.of(213, 120, "854x480 scale 4")
        ));
    }
}
