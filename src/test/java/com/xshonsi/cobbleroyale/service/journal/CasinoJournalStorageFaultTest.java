package com.xshonsi.cobbleroyale.service.journal;

import com.google.gson.Gson;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.IoStage;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

final class CasinoJournalStorageFaultTest {
    private static final UUID ROUND = new UUID(21, 1);
    private static final UUID REQUEST = new UUID(22, 1);
    private static final UUID PLAYER = new UUID(23, 1);

    @TempDir
    Path directory;

    @ParameterizedTest
    @EnumSource(value = IoStage.class, names = {"BEFORE_APPEND", "DURING_APPEND", "BEFORE_APPEND_FORCE", "AFTER_APPEND_FORCE"})
    void abruptJvmExitDuringAppendPreservesPreviouslyForcedEvents(IoStage stage) throws Exception {
        Path path = directory.resolve("append.journal");
        var initial = CasinoJournal.open(path).join();
        UUID identity = initial.identity();
        // A valid header-only V1 journal also has to tolerate its first ordinary torn event.
        initial.closeAsync().join();
        try (var child = start(path, stage.name())) {
            assertEquals(71, child.exit());
        }

        var recovered = CasinoJournal.open(path).join();
        try {
            assertEquals(identity, recovered.identity());
            assertFalse(recovered.hasPendingOperations());
            int expected = stage == IoStage.BEFORE_APPEND || stage == IoStage.DURING_APPEND ? 0 : 1;
            assertEquals(expected, recovered.diagnostics().join().refundedRounds());
            assertEquals(PlayerStatistics.EMPTY, recovered.statistics(PLAYER).join());
        } finally {
            recovered.closeAsync().join();
        }
    }

    @ParameterizedTest
    @EnumSource(value = IoStage.class, names = {"AFTER_CHECKPOINT_FORCE", "BEFORE_REPLACE", "AFTER_REPLACE", "AFTER_DIRECTORY_FORCE"})
    void abruptJvmExitAcrossReplacementKeepsOneRecoverableHistory(IoStage stage) throws Exception {
        Path path = directory.resolve("replace.journal");
        UUID identity = closedResult(path);
        byte[] before = Files.readAllBytes(path);
        try (var child = start(path, stage.name())) {
            assertEquals(71, child.exit());
        }

        Path temporary = directory.resolve("replace.journal.compact.tmp");
        if (stage == IoStage.AFTER_CHECKPOINT_FORCE || stage == IoStage.BEFORE_REPLACE) {
            assertArrayEquals(before, Files.readAllBytes(path));
            assertTrue(Files.deleteIfExists(temporary), "Loss of staging file must not prevent reopening the primary");
        } else {
            assertFalse(Files.exists(temporary));
        }
        var recovered = CasinoJournal.open(path).join();
        try {
            assertEquals(identity, recovered.identity());
            assertEquals(new PlayerStatistics(1, BigInteger.TEN, BigInteger.TWO), recovered.statistics(PLAYER).join());
            assertEquals(2, recovered.snapshot(List.of(PLAYER)).join().accounts().get(PLAYER).confirmedOperation());
            recovered.commitResult(ROUND, "win", Map.of(PLAYER, BigInteger.TWO)).join();
            assertThrows(CompletionException.class, () -> recovered.refund(ROUND).join());
        } finally {
            recovered.closeAsync().join();
        }
    }

    @Test
    void failedReplacementRetainsBothPrimaryAndCandidateUntilVerifiedOpen() throws IOException {
        Path path = directory.resolve("failed.journal");
        UUID identity = closedResult(path);
        byte[] before = Files.readAllBytes(path);
        var journal = CasinoJournal.open(path, stage -> {
            if (stage == IoStage.BEFORE_REPLACE) {
                throw new IOException("injected replacement failure");
            }
        }).join();
        try {
            assertThrows(CompletionException.class, () -> journal.compactIfSafe().join());
            assertArrayEquals(before, Files.readAllBytes(path));
            assertTrue(Files.isRegularFile(directory.resolve("failed.journal.compact.tmp")));
        } finally {
            journal.closeAsync().join();
        }
        var reopened = CasinoJournal.open(path).join();
        try {
            assertEquals(identity, reopened.identity());
            assertFalse(Files.exists(directory.resolve("failed.journal.compact.tmp")));
        } finally {
            reopened.closeAsync().join();
        }
    }

    @Test
    void unsupportedAtomicReplacementLeavesJournalWritable() {
        Path path = directory.resolve("unsupported.journal");
        closedResult(path);
        var journal = CasinoJournal.open(path, stage -> {
            if (stage == IoStage.BEFORE_REPLACE) {
                throw new AtomicMoveNotSupportedException("candidate", "journal", "injected");
            }
        }).join();
        try {
            assertFalse(journal.compactIfSafe().join().compacted());
            assertNull(journal.diagnostics().join().lastFailure());
            journal.refund(UUID.randomUUID()).join();
        } finally {
            journal.closeAsync().join();
        }
    }

    @Test
    void incompleteDiskFullWritePausesAndRecoversOnlyForcedHistory() {
        Path path = directory.resolve("full.journal");
        UUID identity = closedResult(path);
        var full = CasinoJournal.open(path, stage -> {
            if (stage == IoStage.DURING_APPEND) {
                throw new FileSystemException(path.toString(), null, "injected ENOSPC");
            }
        }).join();
        try {
            assertThrows(CompletionException.class, () -> full.refund(UUID.randomUUID()).join());
            assertTrue(full.diagnostics().join().lastFailure().contains("ENOSPC"));
            assertThrows(CompletionException.class, () -> full.refund(UUID.randomUUID()).join());
        } finally {
            full.closeAsync().join();
        }
        var journal = CasinoJournal.open(path).join();
        try {
            assertEquals(identity, journal.identity());
            assertEquals(1, journal.diagnostics().join().committedRounds());
            assertEquals(0, journal.diagnostics().join().refundedRounds());
        } finally {
            journal.closeAsync().join();
        }
    }

    @Test
    void rejectsUnavailableDirectoryAndDoesNotRecreateAnEstablishedPrimary() throws IOException {
        Path unavailable = Files.createFile(directory.resolve("regular-file"));
        assertThrows(CompletionException.class, () -> CasinoJournal.open(unavailable.resolve("journal")).join());
        Path path = directory.resolve("removed.journal");
        closedResult(path);
        Files.move(path, directory.resolve("saved-copy.journal"));
        assertThrows(CompletionException.class, () -> CasinoJournal.open(path).join());
        assertFalse(Files.exists(path));
    }

    @Test
    void competingProcessCannotOpenAndRecoversImmediatelyAfterOwnerDies() throws Exception {
        Path path = directory.resolve("lock.journal");
        UUID identity = closedResult(path);
        try (var child = start(path, "lock")) {
            Path ready = directory.resolve("ready");
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (!Files.exists(ready) && child.process.isAlive() && System.nanoTime() < end) {
                Thread.sleep(10);
            }
            assertTrue(Files.exists(ready));
            assertThrows(CompletionException.class, () -> CasinoJournal.open(path).join());
            child.process.destroyForcibly();
            child.exit();
        }
        var reopened = CasinoJournal.open(path).join();
        try {
            assertEquals(identity, reopened.identity());
        } finally {
            reopened.closeAsync().join();
        }
    }

    @Test
    void slowForceAppliesBackpressureAndKeepsAdmittedSettlement() throws Exception {
        Path path = directory.resolve("slow.journal");
        CountDownLatch reached = new CountDownLatch(1);
        CountDownLatch resume = new CountDownLatch(1);
        var journal = CasinoJournal.open(path, stage -> {
            if (stage == IoStage.BEFORE_APPEND_FORCE && reached.getCount() != 0) {
                reached.countDown();
                try {
                    if (!resume.await(10, TimeUnit.SECONDS)) {
                        throw new IOException("Timed out in slow-storage fixture");
                    }
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    throw new IOException(failure);
                }
            }
        }).join();
        try {
            var debit = journal.prepareReservation(ROUND, REQUEST, PLAYER, BigInteger.TEN);
            assertTrue(reached.await(5, TimeUnit.SECONDS));
            assertFalse(debit.isDone());
            var reads = new java.util.ArrayList<java.util.concurrent.CompletableFuture<PlayerStatistics>>();
            for (int i = 0; i < 900; i++) {
                reads.add(journal.statistics(PLAYER));
            }
            assertThrows(CompletionException.class, () -> reads.getLast().join());
            var refund = journal.refund(ROUND);
            resume.countDown();
            var operation = debit.join();
            refund.join();
            journal.confirm(operation.id()).join();
            var credit = journal.snapshot(List.of(PLAYER)).join().accounts().get(PLAYER).pending().getFirst();
            assertEquals(BigInteger.TEN, credit.amount());
            assertThrows(CompletionException.class, () -> journal.cancelReservation(credit.id()).join());
        } finally {
            resume.countDown();
            journal.closeAsync().join();
        }
    }

    private static UUID closedResult(Path path) {
        var journal = CasinoJournal.open(path).join();
        try {
            journal.confirm(journal.prepareReservation(ROUND, REQUEST, PLAYER, BigInteger.TEN).join().id()).join();
            journal.commitResult(ROUND, "win", Map.of(PLAYER, BigInteger.TWO)).join();
            journal.confirm(2).join();
            return journal.identity();
        } finally {
            journal.closeAsync().join();
        }
    }

    private static Child start(Path path, String action) throws Exception {
        var types = List.of(CasinoJournalStorageFaultTest.class, CasinoJournal.class, Gson.class);
        String classpath = String.join(File.pathSeparator, types.stream().map(type -> {
            try {
                return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
        }).toList());
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        return new Child(new ProcessBuilder(java, "-cp", classpath, CrashProcess.class.getName(), path.toString(), action)
                .redirectErrorStream(true).start());
    }

    private record Child(Process process) implements AutoCloseable {
        int exit() throws IOException, InterruptedException {
            assertTrue(process.waitFor(15, TimeUnit.SECONDS), "Child JVM timed out");
            return process.exitValue();
        }

        @Override
        public void close() {
            process.destroyForcibly();
        }
    }

    public static final class CrashProcess {
        public static void main(String[] args) throws Exception {
            Path path = Path.of(args[0]);
            if ("lock".equals(args[1])) {
                CasinoJournal.open(path).join();
                Files.createFile(path.resolveSibling("ready"));
                new CountDownLatch(1).await();
                return;
            }
            IoStage crashAt = IoStage.valueOf(args[1]);
            var journal = CasinoJournal.open(path, stage -> {
                if (stage == crashAt) {
                    Runtime.getRuntime().halt(71);
                }
            }).join();
            if (crashAt.name().contains("APPEND")) {
                journal.refund(ROUND).join();
            } else {
                journal.compactIfSafe().join();
            }
            journal.closeAsync().join();
        }
    }
}
