package com.xshonsi.cobbleroyale.service.journal;

import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.CompactionResult;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Operation;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies crash-safe atomic CasinoJournal compaction, interrupted-compaction recovery,
 * provider-independent game rules, and V3.1 admin permission & structure limit config bounds.
 */
final class CasinoJournalCompactionAndEconomyHardeningTest {
    @TempDir
    Path tempDir;

    @Test
    void safeCompactionShrinksJournalPreservesIdentityStatsWatermarksAndIdempotency() throws IOException {
        Path path = tempDir.resolve("compact.journal");
        UUID player = UUID.randomUUID();
        UUID committedRound = UUID.randomUUID();
        UUID refundedRound = UUID.randomUUID();
        UUID identity;
        long lastConfirmedOp;

        CasinoJournal journal = CasinoJournal.open(path).join();
        try {
            identity = journal.identity();
            // Round 1: committed with large verbose outcome payload
            Operation r1Debit = journal.prepareReservation(committedRound, UUID.randomUUID(), player, BigInteger.valueOf(100)).join();
            journal.confirm(r1Debit.id()).join();
            journal.commitResult(committedRound, "x".repeat(4000), Map.of(player, BigInteger.valueOf(250))).join();
            Operation r1Credit = journal.nextOperations(List.of(player)).join().accounts().get(player).pending().getFirst();
            // Must REFUSE compaction while credit is pending!
            CompactionResult refused = journal.compactIfSafe().join();
            assertFalse(refused.compacted(), "Must refuse compaction when pending credit exists");

            journal.confirm(r1Credit.id()).join();
            lastConfirmedOp = r1Credit.id();

            // Round 2: refunded
            Operation r2Debit = journal.prepareReservation(refundedRound, UUID.randomUUID(), player, BigInteger.valueOf(50)).join();
            journal.confirm(r2Debit.id()).join();
            journal.refund(refundedRound).join();
            Operation r2Refund = journal.nextOperations(List.of(player)).join().accounts().get(player).pending().getFirst();
            journal.confirm(r2Refund.id()).join();
            lastConfirmedOp = r2Refund.id();

            // Now 0 open rounds and 0 pending operations -> compaction MUST succeed and shrink file!
            CompactionResult compacted = journal.compactIfSafe().join();
            assertTrue(compacted.compacted(), "Compaction should succeed with 0 open rounds and 0 pending ops");
            assertTrue(compacted.bytesAfter() < compacted.bytesBefore(),
                    "Compacted journal should be smaller: " + compacted.bytesBefore() + " -> " + compacted.bytesAfter());

            // Subsequent round after compaction gets strictly higher monotonic operation ID
            UUID postRound = UUID.randomUUID();
            Operation postDebit = journal.prepareReservation(postRound, UUID.randomUUID(), player, BigInteger.TEN).join();
            assertTrue(postDebit.id() > lastConfirmedOp, "Operation IDs must stay strictly monotonic after compaction");
            journal.confirm(postDebit.id()).join();
            journal.commitResult(postRound, "after-compact", Map.of(player, BigInteger.valueOf(20))).join();
            Operation postCredit = journal.nextOperations(List.of(player)).join().accounts().get(player).pending().getFirst();
            journal.confirm(postCredit.id()).join();
            lastConfirmedOp = postCredit.id();
        } finally {
            journal.closeAsync().join();
        }

        // Reopen compacted journal and verify every invariant survived restart
        CasinoJournal reopened = CasinoJournal.open(path).join();
        try {
            assertEquals(identity, reopened.identity(), "Journal UUID identity must be preserved for PlayerWitness");
            var snap = reopened.snapshot(List.of(player)).join();
            assertEquals(lastConfirmedOp, snap.accounts().get(player).confirmedOperation());
            assertTrue(snap.accounts().get(player).pending().isEmpty());

            PlayerStatistics stats = reopened.statistics(player).join();
            assertEquals(2L, stats.rounds());
            assertEquals(BigInteger.valueOf(110), stats.wagered());
            assertEquals(BigInteger.valueOf(270), stats.paid());

            // Closed round idempotency: cannot refund already-committed round
            assertThrows(CompletionException.class, () -> reopened.refund(committedRound).join());
        } finally {
            reopened.closeAsync().join();
        }
    }

    @Test
    void interruptedCompactionLeftoverTempFileIsSafelyCleanedOnStartupWithoutDataLoss() throws IOException {
        Path path = tempDir.resolve("interrupted-compact.journal");
        Path strayTmp = tempDir.resolve("interrupted-compact.journal.compact.tmp");
        UUID player = UUID.randomUUID();
        UUID round = UUID.randomUUID();

        CasinoJournal journal = CasinoJournal.open(path).join();
        try {
            Operation debit = journal.prepareReservation(round, UUID.randomUUID(), player, BigInteger.valueOf(75)).join();
            journal.confirm(debit.id()).join();
            journal.commitResult(round, "ok", Map.of(player, BigInteger.valueOf(150))).join();
        } finally {
            journal.closeAsync().join();
        }

        // Simulate crash mid-compaction leaving half-written .compact.tmp behind
        Files.writeString(strayTmp, "corrupt-half-written-compaction");
        assertTrue(Files.exists(strayTmp));

        CasinoJournal reopened = CasinoJournal.open(path).join();
        try {
            assertFalse(Files.exists(strayTmp), "Leftover .compact.tmp must be cleaned safely on reopen");
            Operation pendingCredit = reopened.nextOperations(List.of(player)).join()
                    .accounts().get(player).pending().getFirst();
            assertEquals(BigInteger.valueOf(150), pendingCredit.amount());
        } finally {
            reopened.closeAsync().join();
        }
    }

    @Test
    void ownershipLockAppliesBeforeTheDataFileExists() throws IOException {
        Path path = tempDir.resolve("not-created.journal");
        Path lock = tempDir.resolve("not-created.journal.lock");
        try (var channel = java.nio.channels.FileChannel.open(lock, java.nio.file.StandardOpenOption.CREATE_NEW,
                java.nio.file.StandardOpenOption.WRITE); var ignored = channel.lock()) {
            assertThrows(CompletionException.class, () -> CasinoJournal.open(path).join());
            assertFalse(Files.exists(path));
        }
        CasinoJournal journal = CasinoJournal.open(path).join();
        journal.closeAsync().join();
        assertTrue(Files.exists(lock));
    }

    @Test
    void refusesToInitializeAnExistingTruncatedHeader() throws IOException {
        Path path = tempDir.resolve("truncated-header.journal");
        for (byte[] contents : List.of(new byte[0], new byte[] {1, 2, 3, 4})) {
            Files.write(path, contents);
            var failure = assertThrows(CompletionException.class, () -> CasinoJournal.open(path).join());
            assertTrue(failure.getMessage().contains("incomplete header"));
            org.junit.jupiter.api.Assertions.assertArrayEquals(contents, Files.readAllBytes(path));
        }
    }

    @Test
    void compactionIoFailurePreservesDataAndKeepsDiagnosticsAvailable() throws IOException {
        Path path = tempDir.resolve("compaction-io.journal");
        CasinoJournal journal = CasinoJournal.open(path).join();
        try {
            byte[] original = Files.readAllBytes(path);
            Path replacement = Files.createDirectory(tempDir.resolve("compaction-io.journal.compact.tmp"));
            Files.writeString(replacement.resolve("occupied"), "fixture");
            assertThrows(CompletionException.class, () -> journal.compactIfSafe().join());
            assertTrue(journal.diagnostics().join().lastFailure() != null);
            assertThrows(CompletionException.class, () -> journal.prepareReservation(
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), BigInteger.ONE).join());
            org.junit.jupiter.api.Assertions.assertArrayEquals(original, Files.readAllBytes(path));
        } finally {
            journal.closeAsync().join();
        }
    }

    @Test
    void lockedJournalKeepsItsCompactionTemporaryFileOnCompetingOpen() throws IOException {
        Path path = tempDir.resolve("locked.journal");
        Path temporary = tempDir.resolve("locked.journal.compact.tmp");
        CasinoJournal journal = CasinoJournal.open(path).join();
        try {
            assertTrue(journal.compactIfSafe().join().compacted());
            Files.writeString(temporary, "owned by the active journal");
            assertThrows(CompletionException.class, () -> CasinoJournal.open(path).join());
            assertEquals("owned by the active journal", Files.readString(temporary));
        } finally {
            journal.closeAsync().join();
        }
        CasinoJournal reopened = CasinoJournal.open(path).join();
        try {
            assertFalse(Files.exists(temporary));
        } finally {
            reopened.closeAsync().join();
        }
    }

    @Test
    void minigameRulesRemainIndependentOfWalletAndJournalImplementation() throws IOException {
        Path v3GamesRoot = Path.of("src/main/java/com/xshonsi/cobbleroyale/game/v3");
        List<String> forbidden = List.of("CasinoEconomy", "CasinoJournal", "CobbleDollarsAdapter");
        List<Path> targets = new java.util.ArrayList<>();
        try (Stream<Path> walk = Files.walk(v3GamesRoot)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(targets::add);
        }
        assertTrue(targets.size() >= 32, "Expected all 12 minigame rule packages");
        for (Path file : targets) {
            // Strip /* ... */ and // ... comments so only executable code and imports are inspected
            String raw = Files.readString(file);
            String codeOnly = raw.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", "");
            for (String token : forbidden) {
                assertFalse(codeOnly.contains(token),
                        "Game rule code in " + file + " must never reference " + token);
            }
        }
    }

    @Test
    void v31AdminPermissionAndStructureVolumeConfigBoundsAreEnforced() throws IOException {
        Path configFile = tempDir.resolve("v31-config.json");
        CasinoConfig created = CasinoConfig.load(configFile);
        assertEquals(2, created.adminPermissionLevel());
        assertEquals(3, created.structureAdminPermissionLevel());
        assertEquals(300_000L, created.maxStructurePlacementVolume());

        var obj = JsonParser.parseString(Files.readString(configFile)).getAsJsonObject();
        obj.addProperty("adminPermissionLevel", 4);
        obj.addProperty("structureAdminPermissionLevel", 4);
        obj.addProperty("maxStructurePlacementVolume", 500_000L);
        Files.writeString(configFile, obj.toString());
        CasinoConfig custom = CasinoConfig.load(configFile);
        assertEquals(4, custom.adminPermissionLevel());
        assertEquals(4, custom.structureAdminPermissionLevel());
        assertEquals(500_000L, custom.maxStructurePlacementVolume());

        obj.addProperty("structureAdminPermissionLevel", 1);
        Files.writeString(configFile, obj.toString());
        assertThrows(RuntimeException.class, () -> CasinoConfig.load(configFile));

        obj.addProperty("structureAdminPermissionLevel", 3);
        obj.addProperty("maxStructurePlacementVolume", 5_000L);
        Files.writeString(configFile, obj.toString());
        assertThrows(RuntimeException.class, () -> CasinoConfig.load(configFile));
    }
}
