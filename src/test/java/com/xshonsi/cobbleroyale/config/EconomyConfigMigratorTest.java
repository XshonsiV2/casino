package com.xshonsi.cobbleroyale.config;

import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer.ConfirmationActor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EconomyConfigMigratorTest {
    @TempDir
    Path tempDir;

    @Test
    void inspectAndConfirmMigratesPracticeAndCustomWithAtomicReversibleBackup() throws IOException {
        Path configPath = tempDir.resolve("config/cobbleroyale.json");
        Path journalSentinel = tempDir.resolve("world/data/cobbleroyale-economy.journal");
        Path playerDatSentinel = tempDir.resolve("world/playerdata/test.dat");
        Files.createDirectories(configPath.getParent());
        Files.createDirectories(journalSentinel.getParent());
        Files.createDirectories(playerDatSentinel.getParent());
        Files.writeString(journalSentinel, "JOURNAL_UNTOUCHED");
        Files.writeString(playerDatSentinel, "PLAYERDATA_UNTOUCHED");

        // Legacy V4.2 schema 6 config with {} -> loads as schema 7 PRACTICE
        Files.writeString(configPath, """
                {
                  "schemaVersion": 6,
                  "economyEnabled": true,
                  "demoOnlyMode": false,
                  "minigameWagers": {}
                }
                """);
        CasinoConfig before = CasinoConfig.load(configPath);
        assertEquals(MinigameFundingPolicy.PRACTICE, before.minigameFundingPolicy());
        String exactPreMigrationJson = Files.readString(configPath);

        EconomyConfigMigrator migrator = new EconomyConfigMigrator();
        ConfirmationActor adminA = ConfirmationActor.forPlayer(UUID.randomUUID());
        ConfirmationActor adminB = ConfirmationActor.forPlayer(UUID.randomUUID());
        long t0 = 1_700_000_000_000L;

        // 1. Inspect lists all 12 games changing and issues actor-bound token
        var inspection = migrator.inspect(configPath, adminA, t0);
        assertTrue(inspection.migrationNeeded());
        assertEquals(MinigameFundingPolicy.PRACTICE, inspection.currentPolicy());
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, inspection.targetPolicy());
        assertNotNull(inspection.token());
        assertEquals(12, inspection.changes().size());
        assertTrue(inspection.changes().stream().allMatch(c -> c.kind() == EconomyConfigMigrator.ChangeKind.ADDED));
        // Inspect must not mutate disk
        assertEquals(exactPreMigrationJson, Files.readString(configPath));

        // 2. Different admin cannot hijack token
        var hijack = migrator.confirm(configPath, adminB, inspection.token(), t0 + 1_000L);
        assertFalse(hijack.success());
        assertEquals(exactPreMigrationJson, Files.readString(configPath));

        // 3. Expired token is rejected
        var expired = migrator.confirm(configPath, adminA, inspection.token(),
                t0 + EconomyConfigMigrator.CONFIRMATION_TTL_MILLIS + 1L);
        assertFalse(expired.success());
        assertEquals(exactPreMigrationJson, Files.readString(configPath));

        // 4. Fresh inspect -> confirm succeeds, writes atomic backup, migrates to DEFAULT_FUNDED
        var fresh = migrator.inspect(configPath, adminA, t0 + 70_000L);
        var confirmed = migrator.confirm(configPath, adminA, fresh.token(), t0 + 75_000L);
        assertTrue(confirmed.success(), confirmed.message());
        assertNotNull(confirmed.backupPath());
        assertTrue(Files.isRegularFile(confirmed.backupPath()));
        assertEquals(exactPreMigrationJson, Files.readString(confirmed.backupPath()),
                "Atomic backup must match exact pre-migration config bytes for lossless rollback");

        CasinoConfig after = CasinoConfig.load(configPath);
        assertEquals(MinigameFundingPolicy.DEFAULT_FUNDED, after.minigameFundingPolicy());
        for (MinigameId id : MinigameId.values()) {
            BigInteger expected = id == MinigameId.OMAHA ? BigInteger.valueOf(1000) : BigInteger.valueOf(100);
            assertEquals(expected, after.minigameWager(id), id.id());
        }

        // 5. Token is single-use
        assertFalse(migrator.confirm(configPath, adminA, fresh.token(), t0 + 76_000L).success());

        // 6. Re-inspecting after migration reports no changes needed
        var afterInspect = migrator.inspect(configPath, adminA, t0 + 77_000L);
        assertFalse(afterInspect.migrationNeeded());
        assertNull(afterInspect.token());

        // 7. Reversibility via backup copy
        Files.copy(confirmed.backupPath(), configPath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        CasinoConfig reverted = CasinoConfig.load(configPath);
        assertEquals(MinigameFundingPolicy.PRACTICE, reverted.minigameFundingPolicy());
        assertTrue(reverted.minigameWagers().isEmpty());

        // 8. Journal & playerdata untouched
        assertEquals("JOURNAL_UNTOUCHED", Files.readString(journalSentinel));
        assertEquals("PLAYERDATA_UNTOUCHED", Files.readString(playerDatSentinel));
    }

    @Test
    void confirmAbortsIfConfigChangedOnDiskBetweenInspectAndConfirmAndNeverFlipsEconomyDisabled() throws IOException {
        Path configPath = tempDir.resolve("config/cobbleroyale.json");
        Files.createDirectories(configPath.getParent());
        Files.writeString(configPath, """
                {
                  "schemaVersion": 6,
                  "economyEnabled": false,
                  "demoOnlyMode": true,
                  "minigameWagers": {"coin_flip": 50}
                }
                """);
        CasinoConfig loaded = CasinoConfig.load(configPath);
        assertEquals(MinigameFundingPolicy.CUSTOM, loaded.minigameFundingPolicy());

        EconomyConfigMigrator migrator = new EconomyConfigMigrator();
        ConfirmationActor admin = ConfirmationActor.forPlayer(UUID.randomUUID());
        long now = 1_700_000_000_000L;

        var inspection = migrator.inspect(configPath, admin, now);
        assertTrue(inspection.migrationNeeded());
        assertTrue(inspection.summaryText().contains("economyEnabled=false"));
        assertTrue(inspection.summaryText().contains("demoOnlyMode=true"));

        // Mutate file on disk after inspect -> confirm MUST abort fail-closed
        Files.writeString(configPath, Files.readString(configPath) + "\n");
        var aborted = migrator.confirm(configPath, admin, inspection.token(), now + 1_000L);
        assertFalse(aborted.success());
        assertTrue(aborted.message().contains("changed on disk"));

        // Re-inspect and confirm: economyEnabled=false and demoOnlyMode=true remain preserved!
        var reinspect = migrator.inspect(configPath, admin, now + 2_000L);
        var confirmed = migrator.confirm(configPath, admin, reinspect.token(), now + 3_000L);
        assertTrue(confirmed.success());
        assertFalse(confirmed.migratedConfig().economyEnabled(), "Must not silently enable economy");
        assertTrue(confirmed.migratedConfig().demoOnlyMode(), "Must not silently disable demoOnlyMode");
    }
}
