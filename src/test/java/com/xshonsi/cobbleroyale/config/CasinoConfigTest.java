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

class CasinoConfigTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void createsAndReloadsSafeDefaults() throws IOException {
        Path configFile = temporaryDirectory.resolve("config/cobbleroyale.json");
        CasinoConfig created = CasinoConfig.load(configFile);

        assertEquals(CasinoConfig.defaults(), created);
        assertEquals(created, CasinoConfig.load(configFile));
        assertFalse(created.economyEnabled());
    }

    @Test
    void migratesUnversionedConfigAndPreservesWager() throws IOException {
        Path configFile = temporaryDirectory.resolve("cobbleroyale.json");
        Files.writeString(configFile, "{\"minimumWager\": 12}");

        CasinoConfig migrated = CasinoConfig.load(configFile);

        assertEquals(1, migrated.schemaVersion());
        assertEquals(BigInteger.valueOf(12), migrated.minimumWager());
        assertEquals(CasinoConfig.defaults().maximumWager(), migrated.maximumWager());
        assertEquals(migrated, CasinoConfig.load(configFile));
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
}
