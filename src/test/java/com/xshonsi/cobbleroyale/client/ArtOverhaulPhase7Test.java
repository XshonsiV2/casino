package com.xshonsi.cobbleroyale.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.client.render.GrandAssemblyRenderer;
import com.xshonsi.cobbleroyale.client.render.ReelAnimation;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandLayout;
import com.xshonsi.cobbleroyale.client.ui.theme.GameTheme;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class ArtOverhaulPhase7Test {
    private static final List<String> REQUIRED_SOUNDS = List.of(
            "slots_turn", "wheel_turn", "cards_deal", "round_end", "ui_click", "chip_place", "card_flip",
            "dice_roll", "coin_flip", "mine_gem", "mine_hazard", "crash_launch", "crash_cashout",
            "limbo_pulse", "win_fanfare"
    );

    @Test
    void allFifteenOriginalSynthesizedSoundsExistWithValidOggHeaderAndSubtitles() throws Exception {
        Path resources = Path.of("src/main/resources/assets/cobbleroyale");
        JsonObject soundsJson = JsonParser.parseString(
                Files.readString(resources.resolve("sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject enUs = JsonParser.parseString(
                Files.readString(resources.resolve("lang/en_us.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject esEs = JsonParser.parseString(
                Files.readString(resources.resolve("lang/es_es.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject esMx = JsonParser.parseString(
                Files.readString(resources.resolve("lang/es_mx.json"), StandardCharsets.UTF_8)).getAsJsonObject();

        for (String cue : REQUIRED_SOUNDS) {
            Path ogg = resources.resolve("sounds/" + cue + ".ogg");
            assertTrue(Files.isRegularFile(ogg), "Missing OGG file: " + ogg);
            byte[] header = Files.readAllBytes(ogg);
            assertTrue(header.length > 512, "OGG file too small: " + cue);
            assertEquals('O', (char) header[0], "Invalid OggS header in " + cue);
            assertEquals('g', (char) header[1], "Invalid OggS header in " + cue);
            assertEquals('g', (char) header[2], "Invalid OggS header in " + cue);
            assertEquals('S', (char) header[3], "Invalid OggS header in " + cue);

            assertTrue(soundsJson.has(cue), "Missing sounds.json entry: " + cue);
            String subtitleKey = "subtitles.cobbleroyale." + cue;
            assertTrue(enUs.has(subtitleKey), "Missing EN subtitle: " + subtitleKey);
            assertTrue(esEs.has(subtitleKey), "Missing ES_ES subtitle: " + subtitleKey);
            assertTrue(esMx.has(subtitleKey), "Missing ES_MX subtitle: " + subtitleKey);
        }
    }

    @Test
    void animationCurvesAreDeterministicBoundedAndExactAtEndpoints() {
        assertEquals(0.0F, GrandAssemblyRenderer.easeOutCubic(0.0F), 1e-6F);
        assertEquals(1.0F, GrandAssemblyRenderer.easeOutCubic(1.0F), 1e-6F);
        assertEquals(0.0F, GrandAssemblyRenderer.easeOutBackDamped(0.0F), 1e-6F);
        assertEquals(1.0F, GrandAssemblyRenderer.easeOutBackDamped(1.0F), 1e-6F);
        assertEquals(0.0F, GrandAssemblyRenderer.anticipationArc(0.0F), 1e-6F);
        assertEquals(0.0F, GrandAssemblyRenderer.anticipationArc(1.0F), 1e-6F);
        assertTrue(GrandAssemblyRenderer.anticipationArc(0.45F) > 0.5F);

        for (int i = 0; i <= 100; i++) {
            float t = i / 100.0F;
            float back = GrandAssemblyRenderer.easeOutBackDamped(t);
            float arc = GrandAssemblyRenderer.anticipationArc(t);
            assertTrue(Float.isFinite(back) && back >= 0.0F && back <= 1.03F);
            assertTrue(Float.isFinite(arc) && arc >= 0.0F && arc <= 1.0F);
        }
    }

    @Test
    void reelAnimationLandsExactlyOnAuthoritativeSymbolsWithoutDrift() {
        int result = 2 | (4 << 8) | (1 << 16);
        int[] expected = {2, 4, 1};
        for (int reel = 0; reel < 3; reel++) {
            ReelAnimation.Frame settled = ReelAnimation.frame(reel, 1, result, 1.0F);
            assertFalse(settled.rolling());
            assertEquals(expected[reel], settled.index());
            assertEquals(0.0F, settled.offset(), 1e-6F);
        }
    }

    @Test
    void classicAndGrandThemesMaintainDistinctVisualIdentities() {
        assertNotEquals(GameTheme.EUROPEAN_ROULETTE.outerCase, GameTheme.AMERICAN_ROULETTE.outerCase);
        assertNotEquals(GameTheme.EUROPEAN_ROULETTE.feltTint, GameTheme.AMERICAN_ROULETTE.feltTint);
        assertNotEquals(GameTheme.SLOTS.outerCase, GameTheme.BLACKJACK.outerCase);
        assertEquals(12, GrandLayout.Game.values().length);
        for (GrandLayout.Game g : GrandLayout.Game.values()) {
            assertNotEquals(g.tint(), g.accent(), "Tint and accent must contrast for " + g.id());
        }
    }

    @Test
    void allTwelveGrandTablesEnableCobbleDollarsByDefault() {
        var defaults = com.xshonsi.cobbleroyale.config.CasinoConfig.defaults();
        for (var id : com.xshonsi.cobbleroyale.game.v3.core.MinigameId.values()) {
            var wager = defaults.minigameWager(id);
            assertNotNull(wager, "Expected default CobbleDollars wager for " + id.id());
            assertTrue(wager.signum() > 0, "Expected positive CobbleDollars wager for " + id.id());
        }
    }

    @Test
    void allThirtyOneEditableBlockbenchModelsExist() throws Exception {
        Path bbDir = Path.of("art/grand_v3/blockbench");
        assertTrue(Files.isDirectory(bbDir));
        long count;
        try (var stream = Files.list(bbDir)) {
            count = stream.filter(p -> p.toString().endsWith(".bbmodel")).count();
        }
        assertEquals(61L, count, "Expected 61 editable .bbmodel exports (31 base + 30 interior expansion)");
    }
}
