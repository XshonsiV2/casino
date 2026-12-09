package com.xshonsi.cobbleroyale.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.ai.AiProfile;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CasinoConfigTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void createsAndReloadsPlayableDefaults() throws IOException {
        Path configFile = temporaryDirectory.resolve("config/cobbleroyale.json");
        CasinoConfig created = CasinoConfig.load(configFile);

        assertEquals(CasinoConfig.defaults(), created);
        assertEquals(7, created.schemaVersion());
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, created.minigameFundingPolicy());
        assertTrue(created.economyEnabled());
        assertEquals(SettlementMode.INSTANT, created.settlementMode());
        assertFalse(created.demoOnlyMode());
        assertTrue(created.disabledGames().isEmpty());
        assertEquals(0, created.maxRoundsPerSession());
        assertEquals(AiProfile.BALANCED, created.defaultPokerAiProfile());
        assertTrue(created.soundEnabled());
        assertEquals(0.55F, created.soundVolume(), 1e-4F);
        assertEquals(5, created.slots().paylines());
        assertEquals(BigInteger.valueOf(10_000_000), created.maximumWager());
        assertEquals(BigInteger.valueOf(10_000_000), created.maximumRoundTotal());
        assertEquals(600, created.bettingTicks());
        assertEquals(created, CasinoConfig.load(configFile));
        assertFalse(CasinoConfig.disabledDefaults().economyEnabled());
    }

    @Test
    void migratesUnversionedConfigAndPreservesWager() throws IOException {
        Path configFile = temporaryDirectory.resolve("cobbleroyale.json");
        Files.writeString(configFile, "{\"minimumWager\": 12}");

        CasinoConfig migrated = CasinoConfig.load(configFile);

        assertEquals(7, migrated.schemaVersion());
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, migrated.minigameFundingPolicy());
        assertTrue(migrated.economyEnabled());
        assertEquals(SettlementMode.INSTANT, migrated.settlementMode());
        assertEquals(BigInteger.valueOf(12), migrated.minimumWager());
        assertEquals(CasinoConfig.defaults().maximumWager(), migrated.maximumWager());
        assertEquals(CasinoConfig.defaults().maximumRoundTotal(), migrated.maximumRoundTotal());
        assertEquals(migrated, CasinoConfig.load(configFile));
    }

    @Test
    void migratesSchemaOneDefaultMaximumWagerAndPreservesBettingTicks() throws IOException {
        Path configFile = temporaryDirectory.resolve("cobbleroyale.json");
        Files.writeString(configFile, """
                {
                  "schemaVersion": 1,
                  "economyEnabled": true,
                  "minimumWager": 1,
                  "maximumWager": 100000,
                  "bettingTicks": 400
                }
                """);

        CasinoConfig migrated = CasinoConfig.load(configFile);

        assertEquals(7, migrated.schemaVersion());
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, migrated.minigameFundingPolicy());
        assertTrue(migrated.economyEnabled());
        assertEquals(SettlementMode.INSTANT, migrated.settlementMode());
        assertEquals(BigInteger.valueOf(10_000_000), migrated.maximumWager());
        assertEquals(BigInteger.valueOf(10_000_000), migrated.maximumRoundTotal());
        assertEquals(400, migrated.bettingTicks());
        assertEquals(migrated, CasinoConfig.load(configFile));
    }

    @Test
    void migratesSchemaOneCustomMaximumWagerWithoutOverwritingIt() throws IOException {
        Path configFile = temporaryDirectory.resolve("cobbleroyale.json");
        Files.writeString(configFile, """
                {
                  "schemaVersion": 1,
                  "economyEnabled": false,
                  "minimumWager": 10,
                  "maximumWager": 250000,
                  "bettingTicks": 300
                }
                """);

        CasinoConfig migrated = CasinoConfig.load(configFile);

        assertEquals(7, migrated.schemaVersion());
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, migrated.minigameFundingPolicy());
        assertFalse(migrated.economyEnabled());
        assertEquals(SettlementMode.INSTANT, migrated.settlementMode());
        assertEquals(BigInteger.valueOf(250_000), migrated.maximumWager());
        assertEquals(BigInteger.valueOf(250_000), migrated.maximumRoundTotal());
        assertEquals(300, migrated.bettingTicks());
        assertEquals(migrated, CasinoConfig.load(configFile));
    }

    @Test
    void migratesSchemaTwoAddingInstantSettlementAndAdminDefaults() throws IOException {
        Path configFile = temporaryDirectory.resolve("cobbleroyale.json");
        Files.writeString(configFile, """
                {
                  "schemaVersion": 2,
                  "economyEnabled": false,
                  "minimumWager": 5,
                  "maximumWager": 10000000,
                  "maximumRoundTotal": 10000000,
                  "bettingTicks": 600
                }
                """);

        CasinoConfig migrated = CasinoConfig.load(configFile);

        assertEquals(7, migrated.schemaVersion());
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, migrated.minigameFundingPolicy());
        assertFalse(migrated.economyEnabled());
        assertEquals(SettlementMode.INSTANT, migrated.settlementMode());
        assertFalse(migrated.demoOnlyMode());
        assertEquals(AiProfile.BALANCED, migrated.defaultPokerAiProfile());
        assertEquals(BigInteger.valueOf(5), migrated.minimumWager());
        assertEquals(migrated, CasinoConfig.load(configFile));
    }

    @Test
    void enforcesAdminGameToggleDemoOnlySessionLimitAndAudioBounds() throws IOException {
        Path configFile = temporaryDirectory.resolve("cobbleroyale.json");
        CasinoConfig.load(configFile);
        var obj = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
        obj.addProperty("demoOnlyMode", true);
        obj.addProperty("maxRoundsPerSession", 25);
        obj.addProperty("defaultPokerAiProfile", "ADVANCED");
        obj.addProperty("soundEnabled", false);
        obj.addProperty("soundVolume", 0.25);
        obj.add("disabledGames", JsonParser.parseString("[\"slots\", \"POKER\"]"));
        Files.writeString(configFile, obj.toString());

        CasinoConfig loaded = CasinoConfig.load(configFile);
        assertTrue(loaded.demoOnlyMode());
        assertEquals(25, loaded.maxRoundsPerSession());
        assertEquals(AiProfile.ADVANCED, loaded.defaultPokerAiProfile());
        assertFalse(loaded.soundEnabled());
        assertEquals(0.25F, loaded.soundVolume(), 1e-4F);
        assertFalse(loaded.isGameEnabled(GameKind.SLOTS));
        assertFalse(loaded.isGameEnabled(GameKind.POKER));
        assertTrue(loaded.isGameEnabled(GameKind.BLACKJACK));
        assertEquals(List.of("slots", "poker"), loaded.disabledGames());

        obj.addProperty("soundVolume", 1.5);
        Files.writeString(configFile, obj.toString());
        assertThrows(RuntimeException.class, () -> CasinoConfig.load(configFile));
    }

    @Test
    void supportsStrictSettlementModeAndRejectsUnknownMode() throws IOException {
        Path configFile = temporaryDirectory.resolve("cobbleroyale.json");
        CasinoConfig.load(configFile);
        var strict = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
        strict.addProperty("settlementMode", "STRICT");
        Files.writeString(configFile, strict.toString());

        assertEquals(SettlementMode.STRICT, CasinoConfig.load(configFile).settlementMode());

        strict.addProperty("settlementMode", "UNKNOWN_MODE");
        Files.writeString(configFile, strict.toString());
        assertThrows(IllegalArgumentException.class, () -> CasinoConfig.load(configFile));
    }

    @Test
    void migratesAndEnablesDefaultMinigameWagersWithExplicitOverrides() throws IOException {
        Path configFile = temporaryDirectory.resolve("v5.json");
        Files.writeString(configFile, "{\"schemaVersion\":5}");
        CasinoConfig migrated = CasinoConfig.load(configFile);
        assertEquals(7, migrated.schemaVersion());
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, migrated.minigameFundingPolicy());
        assertEquals(CasinoConfig.DEFAULT_MINIGAME_WAGERS, migrated.minigameWagers());
        for (MinigameId game : MinigameId.values()) {
            org.junit.jupiter.api.Assertions.assertNotNull(migrated.minigameWager(game),
                    "Default CobbleDollars wager expected for " + game.id());
        }

        // Under DEFAULT_FUNDED, omitting keys in minigameWagers NEVER degrades silently to practice
        var data = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
        data.add("minigameWagers", JsonParser.parseString("{\"coin_flip\":25, \"omaha\":1000}"));
        Files.writeString(configFile, data.toString());
        CasinoConfig defaultMissingKeys = CasinoConfig.load(configFile);
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, defaultMissingKeys.minigameFundingPolicy());
        assertEquals(BigInteger.valueOf(25), defaultMissingKeys.minigameWager(MinigameId.COIN_FLIP));
        assertEquals(BigInteger.valueOf(100), defaultMissingKeys.minigameWager(MinigameId.CRASH));

        // Under explicit CUSTOM policy, unlisted keys stay explicit practice
        data.addProperty("minigameFundingPolicy", "CUSTOM");
        Files.writeString(configFile, data.toString());
        CasinoConfig customPartial = CasinoConfig.load(configFile);
        assertEquals(MinigameFundingPolicy.CUSTOM, customPartial.minigameFundingPolicy());
        assertEquals(BigInteger.valueOf(25), customPartial.minigameWager(MinigameId.COIN_FLIP));
        assertNull(customPartial.minigameWager(MinigameId.CRASH));
        assertTrue(customPartial.resolveMinigameFunding(MinigameId.CRASH).isExplicitPractice());

        JsonObject allWagers = new JsonObject();
        for (MinigameId game : MinigameId.values()) {
            allWagers.addProperty(game.id(), game == MinigameId.OMAHA ? 1000 : 25);
        }
        data.add("minigameWagers", allWagers);
        Files.writeString(configFile, data.toString());
        var allEnabled = CasinoConfig.load(configFile);
        for (MinigameId game : MinigameId.values()) {
            assertEquals(allWagers.get(game.id()).getAsBigInteger(), allEnabled.minigameWager(game), game.id());
        }

        data.addProperty("demoOnlyMode", true);
        Files.writeString(configFile, data.toString());
        var practiceOnly = CasinoConfig.load(configFile);
        for (MinigameId game : MinigameId.values()) {
            assertNull(practiceOnly.minigameWager(game), game.id());
            assertTrue(practiceOnly.resolveMinigameFunding(game).isExplicitPractice(), game.id());
        }

        for (String invalid : List.of("{\"coin_flip\":0}", "{\"slots\":25}", "{\"omaha\":999}", "{\"coin_flip_grand\":100}")) {
            data.add("minigameWagers", JsonParser.parseString(invalid));
            Files.writeString(configFile, data.toString());
            assertThrows(RuntimeException.class, () -> CasinoConfig.load(configFile));
        }
    }

    @Test
    void rejectsInvertedWagerBounds() throws IOException {
        Path configFile = temporaryDirectory.resolve("cobbleroyale.json");
        CasinoConfig.load(configFile);
        var invalid = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
        invalid.addProperty("minimumWager", 20);
        invalid.addProperty("maximumWager", 10);
        Files.writeString(configFile, invalid.toString());

        RuntimeException failure = assertThrows(RuntimeException.class, () -> CasinoConfig.load(configFile));
        assertEquals("Invalid minimumWager or maximumWager", failure.getCause().getMessage());
    }

    @Test
    void rejectsPokerBigBlindExceedingMaximumWager() throws IOException {
        Path configFile = temporaryDirectory.resolve("cobbleroyale.json");
        CasinoConfig.load(configFile);
        var invalid = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
        invalid.addProperty("maximumWager", 5);
        invalid.addProperty("maximumRoundTotal", 5);
        Files.writeString(configFile, invalid.toString());

        RuntimeException failure = assertThrows(RuntimeException.class, () -> CasinoConfig.load(configFile));
        assertEquals("poker.bigBlind exceeds maximumWager", failure.getCause().getMessage());
    }

    @Test
    void schemaSixAbsentMinigameWagersAppliesCobbleDollarsDefaults() throws IOException {
        Path configFile = temporaryDirectory.resolve("schema6-absent.json");
        CasinoConfig.load(configFile);
        JsonObject obj = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
        obj.addProperty("schemaVersion", 6);
        obj.remove("minigameFundingPolicy");
        obj.remove("minigameWagers");
        Files.writeString(configFile, obj.toString());

        CasinoConfig loaded = CasinoConfig.load(configFile);
        assertEquals(7, loaded.schemaVersion());
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, loaded.minigameFundingPolicy());
        assertEquals(CasinoConfig.DEFAULT_MINIGAME_WAGERS, loaded.minigameWagers());
        for (MinigameId game : MinigameId.values()) {
            org.junit.jupiter.api.Assertions.assertNotNull(loaded.minigameWager(game),
                    "Schema 6 without minigameWagers must migrate to DEFAULT_FUNDED for " + game.id());
        }
    }

    @Test
    void schemaSixExplicitEmptyMinigameWagersPreservesPracticeMode() throws IOException {
        Path configFile = temporaryDirectory.resolve("schema6-empty.json");
        CasinoConfig.load(configFile);
        JsonObject obj = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
        obj.addProperty("schemaVersion", 6);
        obj.remove("minigameFundingPolicy");
        obj.add("minigameWagers", new JsonObject());
        Files.writeString(configFile, obj.toString());

        CasinoConfig loaded = CasinoConfig.load(configFile);
        assertEquals(7, loaded.schemaVersion());
        assertEquals(MinigameFundingPolicy.PRACTICE, loaded.minigameFundingPolicy());
        assertTrue(loaded.minigameWagers().isEmpty(),
                "Explicit empty minigameWagers {} must stay practice mode and never be silently overwritten");
        for (MinigameId game : MinigameId.values()) {
            assertNull(loaded.minigameWager(game), game.id());
            assertTrue(loaded.resolveMinigameFunding(game).isExplicitPractice(), game.id());
        }
    }

    @Test
    void schemaFiveExplicitEmptyMinigameWagersPreservesPracticeModeOnMigration() throws IOException {
        Path configFile = temporaryDirectory.resolve("schema5-empty.json");
        Files.writeString(configFile, "{\"schemaVersion\":5,\"minigameWagers\":{}}");

        CasinoConfig migrated = CasinoConfig.load(configFile);
        assertEquals(7, migrated.schemaVersion());
        assertEquals(MinigameFundingPolicy.PRACTICE, migrated.minigameFundingPolicy());
        assertTrue(migrated.minigameWagers().isEmpty());
        for (MinigameId game : MinigameId.values()) {
            assertNull(migrated.minigameWager(game), game.id());
        }
    }

    @Test
    void rejectsNullNonObjectAndMalformedMinigameWagersFailClosed() throws IOException {
        Path configFile = temporaryDirectory.resolve("schema6-invalid-wagers.json");
        CasinoConfig.load(configFile);
        String base = Files.readString(configFile);

        for (String badJsonValue : List.of("null", "[]", "\"practice\"", "42", "true",
                "{\"coin_flip\":null}", "{\"coin_flip\":\"25\"}", "{\"coin_flip\":12.5}", "{\"coin_flip\":-5}")) {
            JsonObject obj = JsonParser.parseString(base).getAsJsonObject();
            obj.add("minigameWagers", JsonParser.parseString(badJsonValue));
            Files.writeString(configFile, obj.toString());
            assertThrows(RuntimeException.class, () -> CasinoConfig.load(configFile),
                    "Expected rejection for minigameWagers=" + badJsonValue);
        }

        // Also reject explicit null in schema 5 migration
        Path v5Null = temporaryDirectory.resolve("schema5-null.json");
        Files.writeString(v5Null, "{\"schemaVersion\":5,\"minigameWagers\":null}");
        assertThrows(IllegalArgumentException.class, () -> CasinoConfig.load(v5Null));

        // Reject non-object JSON root
        Path nonObject = temporaryDirectory.resolve("non-object.json");
        Files.writeString(nonObject, "[]");
        assertThrows(IllegalArgumentException.class, () -> CasinoConfig.load(nonObject));
    }

    @Test
    void economyDisabledPreservesConfiguredWagersWhileDisablingEconomy() throws IOException {
        Path configFile = temporaryDirectory.resolve("schema6-eco-disabled.json");
        CasinoConfig.load(configFile);
        JsonObject obj = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
        obj.addProperty("economyEnabled", false);
        Files.writeString(configFile, obj.toString());

        CasinoConfig loaded = CasinoConfig.load(configFile);
        assertFalse(loaded.economyEnabled());
        assertFalse(loaded.demoOnlyMode());
        assertEquals(CasinoConfig.DEFAULT_MINIGAME_WAGERS, loaded.minigameWagers());
    }

    @Test
    void schemaSixAbsentMinigameWagersAdaptsCleanlyToCustomWagerBounds() throws IOException {
        Path lowCap = temporaryDirectory.resolve("schema6-lowcap.json");
        CasinoConfig.load(lowCap);
        JsonObject obj = JsonParser.parseString(Files.readString(lowCap)).getAsJsonObject();
        obj.addProperty("minimumWager", 1);
        obj.addProperty("maximumWager", 500);
        obj.addProperty("maximumRoundTotal", 500);
        obj.remove("minigameWagers");
        Files.writeString(lowCap, obj.toString());

        CasinoConfig loadedLow = CasinoConfig.load(lowCap);
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, loadedLow.minigameFundingPolicy());
        assertEquals(BigInteger.valueOf(100), loadedLow.minigameWager(MinigameId.COIN_FLIP));
        assertNull(loadedLow.minigameWager(MinigameId.OMAHA),
                "Omaha must be omitted rather than crashing config load when cap < 1000");
        assertTrue(loadedLow.resolveMinigameFunding(MinigameId.OMAHA).isUnconfiguredWager(),
                "In DEFAULT_FUNDED mode, Omaha with cap < 1000 must report UNCONFIGURED_WAGER, NEVER silent practice");

        Path highMin = temporaryDirectory.resolve("schema6-highmin.json");
        CasinoConfig.load(highMin);
        JsonObject obj2 = JsonParser.parseString(Files.readString(highMin)).getAsJsonObject();
        obj2.addProperty("minimumWager", 250);
        obj2.addProperty("maximumWager", 5000);
        obj2.addProperty("maximumRoundTotal", 5000);
        obj2.remove("minigameWagers");
        Files.writeString(highMin, obj2.toString());

        CasinoConfig loadedHighMin = CasinoConfig.load(highMin);
        assertEquals(BigInteger.valueOf(250), loadedHighMin.minigameWager(MinigameId.COIN_FLIP));
        assertEquals(BigInteger.valueOf(1000), loadedHighMin.minigameWager(MinigameId.OMAHA));
    }
}
