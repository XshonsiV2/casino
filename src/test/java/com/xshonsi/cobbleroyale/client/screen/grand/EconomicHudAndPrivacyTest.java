package com.xshonsi.cobbleroyale.client.screen.grand;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.client.screen.TableUiState;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.v3.core.MinigamePhase;
import com.xshonsi.cobbleroyale.mc.net.TableSnapshot;
import com.xshonsi.cobbleroyale.mc.net.TableText;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AUDIT-04 verification: authoritative economic HUD across all Grand & Classic states,
 * zero "Free points" / legacy copy remnants, and strict spectator privacy.
 */
final class EconomicHudAndPrivacyTest {

    private static MinigameSnapshotPayload snapshot(String phase, boolean seated,
                                                    Map<String, String> pub, Map<String, String> priv) {
        return new MinigameSnapshotPayload(
                BlockPos.ZERO, 10L, "coin_flip", UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                phase, false, 0, seated ? 1 : 0, 4, seated,
                pub, priv, List.of(), List.of(), List.of(), List.of()
        );
    }

    private static String translationKey(net.minecraft.network.chat.Component component) {
        if (component.getContents() instanceof TranslatableContents tc) {
            return tc.getKey();
        }
        return component.getString();
    }

    @Test
    void grandAdapterExplicitlyDistinguishesAllEconomicStates() {
        // 1. CobbleDollars available (seated player sees own balance + wager)
        var avail = GrandPresentationAdapter.adapt(GrandLayout.Game.COIN_FLIP,
                snapshot(MinigamePhase.LOBBY, true,
                        Map.of("economy_mode", "cobbledollars", "economy_status", "available", "wager", "25"),
                        Map.of("balance", "1250")),
                2, () -> {}, () -> {}, (a, o) -> {}, null);
        assertFalse(avail.practice());
        assertFalse(avail.waiting());
        assertEquals(GrandPresentation.EconomyTone.NORMAL, avail.economyTone());
        assertEquals("screen.cobbleroyale.grand.cd_balance", translationKey(avail.headerBadge()));
        assertEquals("screen.cobbleroyale.grand.cd_wager", translationKey(avail.points()));

        // 2. Spectator receives NO private balance, sees only public table wager
        var spectator = GrandPresentationAdapter.adapt(GrandLayout.Game.COIN_FLIP,
                snapshot(MinigamePhase.PLAYING, false,
                        Map.of("economy_mode", "cobbledollars", "economy_status", "available", "wager", "25"),
                        Map.of()),
                2, () -> {}, () -> {}, (a, o) -> {}, null);
        assertFalse(spectator.practice());
        assertEquals(GrandPresentation.EconomyTone.NORMAL, spectator.economyTone());
        assertEquals("screen.cobbleroyale.grand.cd_wager", translationKey(spectator.headerBadge()));

        // 3. Insufficient funds (private to seated player)
        var insufficient = GrandPresentationAdapter.adapt(GrandLayout.Game.COIN_FLIP,
                snapshot(MinigamePhase.LOBBY, true,
                        Map.of("economy_mode", "cobbledollars", "economy_status", "available", "wager", "100"),
                        Map.of("balance", "25", "affordability", "insufficient")),
                2, () -> {}, () -> {}, (a, o) -> {}, null);
        assertEquals(GrandPresentation.EconomyTone.WARNING, insufficient.economyTone());
        assertEquals("screen.cobbleroyale.grand.cd_insufficient", translationKey(insufficient.headerBadge()));
        assertEquals("casino.cobbleroyale.wager.insufficient", translationKey(insufficient.status()));

        // 4. Confirmed settlement receipt
        var confirmed = GrandPresentationAdapter.adapt(GrandLayout.Game.COIN_FLIP,
                snapshot(MinigamePhase.SHOWING, true,
                        Map.of("economy_mode", "cobbledollars", "economy_status", "available", "wager", "25"),
                        Map.of("balance", "1300", "economy_confirmed", "true")),
                2, () -> {}, () -> {}, (a, o) -> {}, null);
        assertEquals(GrandPresentation.EconomyTone.CONFIRMED, confirmed.economyTone());
        assertEquals("screen.cobbleroyale.grand.cd_confirmed", translationKey(confirmed.headerBadge()));

        // 5. Funding pending
        var funding = GrandPresentationAdapter.adapt(GrandLayout.Game.COIN_FLIP,
                snapshot(MinigamePhase.FUNDING, true,
                        Map.of("economy_mode", "cobbledollars", "economy_status", "funding", "wager", "25"),
                        Map.of("balance", "1250")),
                2, () -> {}, () -> {}, (a, o) -> {}, null);
        assertTrue(funding.waiting());
        assertEquals(GrandPresentation.EconomyTone.PENDING, funding.economyTone());
        assertEquals("screen.cobbleroyale.grand.eco_funding", translationKey(funding.headerBadge()));
        assertEquals("casino.cobbleroyale.v3.phase.funding", translationKey(funding.status()));

        // 6. Settlement pending (saving)
        var saving = GrandPresentationAdapter.adapt(GrandLayout.Game.COIN_FLIP,
                snapshot(MinigamePhase.SAVING, true,
                        Map.of("economy_mode", "cobbledollars", "economy_status", "saving", "wager", "25"),
                        Map.of("balance", "1225")),
                2, () -> {}, () -> {}, (a, o) -> {}, null);
        assertTrue(saving.waiting());
        assertEquals(GrandPresentation.EconomyTone.PENDING, saving.economyTone());
        assertEquals("screen.cobbleroyale.grand.eco_saving", translationKey(saving.headerBadge()));
        assertEquals("casino.cobbleroyale.v3.phase.saving", translationKey(saving.status()));

        // 7-12. Distinct error/unavailable states (including config_error from DEFAULT_FUNDED impossible bounds)
        Map<String, String> errorStates = Map.of(
                "disabled", "casino.cobbleroyale.economy.disabled",
                "paused", "casino.cobbleroyale.economy.paused",
                "storage_failed", "casino.cobbleroyale.economy.storage_failed",
                "provider_missing", "casino.cobbleroyale.economy.provider_missing",
                "provider_incompatible", "casino.cobbleroyale.economy.provider_incompatible",
                "config_error", "casino.cobbleroyale.economy.wager_unconfigured"
        );
        for (var entry : errorStates.entrySet()) {
            var pres = GrandPresentationAdapter.adapt(GrandLayout.Game.COIN_FLIP,
                    snapshot(MinigamePhase.LOBBY, true,
                            Map.of("economy_mode", "cobbledollars", "economy_status", entry.getKey(), "wager", "25"),
                            Map.of()),
                    2, () -> {}, () -> {}, (a, o) -> {}, null);
            assertFalse(pres.practice(), entry.getKey() + " must not be mislabeled as practice");
            assertEquals(GrandPresentation.EconomyTone.ERROR, pres.economyTone(), entry.getKey());
            assertEquals("screen.cobbleroyale.grand.eco_" + entry.getKey(), translationKey(pres.headerBadge()));
            assertEquals(entry.getValue(), translationKey(pres.status()));
        }

        // 12. Admin/explicit practice mode preserved
        var practice = GrandPresentationAdapter.adapt(GrandLayout.Game.COIN_FLIP,
                snapshot(MinigamePhase.LOBBY, true,
                        Map.of("economy_mode", "practice", "economy_status", "practice"),
                        Map.of()),
                2, () -> {}, () -> {}, (a, o) -> {}, null);
        assertTrue(practice.practice());
        assertFalse(practice.waiting());
        assertEquals(GrandPresentation.EconomyTone.PRACTICE, practice.economyTone());
        assertEquals("screen.cobbleroyale.grand.practice", translationKey(practice.headerBadge()));
        assertTrue(practice.points().getString().isEmpty());
    }

    @Test
    void classicTableUiStateFlagsPausedAndIncompatibleProviderAsHeaderErrors() {
        for (String key : List.of(
                "casino.cobbleroyale.economy.disabled",
                "casino.cobbleroyale.economy.paused",
                "casino.cobbleroyale.economy.provider_missing",
                "casino.cobbleroyale.economy.provider_incompatible",
                "casino.cobbleroyale.economy.storage_failed")) {
            TableUiState state = new TableUiState();
            TableSnapshot snap = new TableSnapshot(BlockPos.ZERO, 1L, "slots", true,
                    List.of(new TableText(key)), List.of());
            state.update(snap, GameKind.SLOTS, Locale.US, "Steve");
            assertTrue(state.headerIsError(), "Expected headerIsError=true for " + key);
            assertEquals("—", state.balance(), "No balance leaked when economy unavailable: " + key);
        }
    }

    @Test
    void noTranslationLocaleContainsLegacyFreePointsOrFreeRoundCopy() throws Exception {
        for (String lang : List.of("en_us", "es_es", "es_mx")) {
            try (var stream = EconomicHudAndPrivacyTest.class.getResourceAsStream(
                    "/assets/cobbleroyale/lang/" + lang + ".json")) {
                JsonObject obj = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                    String lower = entry.getValue().getAsString().toLowerCase(Locale.ROOT);
                    assertFalse(lower.contains("free points"), lang + ":" + entry.getKey() + " contains 'free points'");
                    assertFalse(lower.contains("ready for a free"), lang + ":" + entry.getKey() + " contains 'ready for a free'");
                    assertFalse(lower.contains("free, non-transferable"), lang + ":" + entry.getKey());
                    assertFalse(lower.contains("gratuitos, no transferibles"), lang + ":" + entry.getKey());
                }
            }
        }
    }
}
