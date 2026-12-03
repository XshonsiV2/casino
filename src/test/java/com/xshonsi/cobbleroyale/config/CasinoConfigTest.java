package com.xshonsi.cobbleroyale.config;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        assertEquals(4, created.schemaVersion());
        assertTrue(created.economyEnabled());
        assertEquals(SettlementMode.INSTANT, created.settlementMode());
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

        assertEquals(4, migrated.schemaVersion());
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

        assertEquals(4, migrated.schemaVersion());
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

        assertEquals(4, migrated.schemaVersion());
        assertFalse(migrated.economyEnabled());
        assertEquals(SettlementMode.INSTANT, migrated.settlementMode());
        assertEquals(BigInteger.valueOf(250_000), migrated.maximumWager());
        assertEquals(BigInteger.valueOf(250_000), migrated.maximumRoundTotal());
        assertEquals(300, migrated.bettingTicks());
        assertEquals(migrated, CasinoConfig.load(configFile));
    }

    @Test
    void migratesSchemaTwoToSchemaThreeAddingInstantSettlement() throws IOException {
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

        assertEquals(4, migrated.schemaVersion());
        assertFalse(migrated.economyEnabled());
        assertEquals(SettlementMode.INSTANT, migrated.settlementMode());
        assertEquals(BigInteger.valueOf(5), migrated.minimumWager());
        assertEquals(BigInteger.valueOf(10_000_000), migrated.maximumWager());
        assertEquals(migrated, CasinoConfig.load(configFile));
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
}
