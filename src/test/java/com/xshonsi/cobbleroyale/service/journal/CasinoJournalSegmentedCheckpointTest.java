package com.xshonsi.cobbleroyale.service.journal;

import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.zip.CRC32C;

import static org.junit.jupiter.api.Assertions.*;

final class CasinoJournalSegmentedCheckpointTest {
    private static final long LEGACY_MAGIC = 0x43524F59414C4531L;
    private static final UUID IDENTITY = new UUID(16, 17);
    private static final UUID PLAYER = new UUID(1, 1);
    private static final UUID ROUND = new UUID(2, 1);
    private static final UUID REQUEST = new UUID(3, 1);
    private static final int LARGE_HISTORY = 55_000;

    @TempDir
    Path directory;

    @Test
    void compactsBeyondLegacyFrameLimitAndPreservesHistoricalReceipts() throws IOException {
        Path path = directory.resolve("large.journal");
        try (var output = legacyFile(path)) {
            for (int i = 1; i <= LARGE_HISTORY; i++) {
                frame(output, """
                        {"event":"REFUND","round":"%s","operation":0}
                        """.formatted(new UUID(10, i)));
            }
        }

        var journal = CasinoJournal.open(path).join();
        try {
            var debit = journal.prepareReservation(ROUND, REQUEST, PLAYER, BigInteger.TEN).join();
            journal.confirm(debit.id()).join();
            journal.commitResult(ROUND, "won", Map.of(PLAYER, BigInteger.valueOf(20))).join();
            journal.confirm(2).join();
            var result = journal.compactIfSafe().join();
            assertTrue(result.compacted(), result.reason());
            assertTrue(result.bytesAfter() < result.bytesBefore());
        } finally {
            journal.closeAsync().join();
        }

        var reopened = CasinoJournal.open(path).join();
        try {
            assertEquals(IDENTITY, reopened.identity());
            assertEquals(LARGE_HISTORY, reopened.diagnostics().join().refundedRounds());
            assertEquals(new PlayerStatistics(1, BigInteger.TEN, BigInteger.valueOf(20)), reopened.statistics(PLAYER).join());
            assertEquals(2, reopened.snapshot(List.of(PLAYER)).join().accounts().get(PLAYER).confirmedOperation());
            assertEquals(1, reopened.prepareReservation(ROUND, REQUEST, PLAYER, BigInteger.TEN).join().id());
            reopened.confirm(2).join();
            reopened.commitResult(ROUND, "won", Map.of(PLAYER, BigInteger.valueOf(20))).join();
            assertThrows(CompletionException.class, () -> reopened.commitResult(ROUND, "different", Map.of()).join());
            assertThrows(CompletionException.class, () -> reopened.refund(ROUND).join());
            for (int id : new int[]{1, LARGE_HISTORY / 2, LARGE_HISTORY}) {
                UUID refunded = new UUID(10, id);
                assertThrows(CompletionException.class, () -> reopened.prepareReservation(
                        refunded, UUID.randomUUID(), PLAYER, BigInteger.ONE).join());
            }
            assertFalse(reopened.hasPendingOperations());
            assertEquals(3, reopened.prepareReservation(UUID.randomUUID(), UUID.randomUUID(), PLAYER, BigInteger.ONE).join().id());
        } finally {
            reopened.closeAsync().join();
        }
    }

    @Test
    void missingPrimaryNeverTreatsACompactionTemporaryAsNewStorage() throws IOException {
        Path path = directory.resolve("missing.journal");
        Path temporary = directory.resolve("missing.journal.compact.tmp");
        byte[] partial = {1, 2, 3};
        Files.write(temporary, partial);
        assertThrows(CompletionException.class, () -> CasinoJournal.open(path).join());
        assertFalse(Files.exists(path));
        assertArrayEquals(partial, Files.readAllBytes(temporary));
    }

    @Test
    void corruptPrimaryPreservesCompactionEvidence() throws IOException {
        Path path = directory.resolve("corrupt.journal");
        Path temporary = directory.resolve("corrupt.journal.compact.tmp");
        byte[] partial = {1, 2, 3};
        Files.write(path, partial);
        Files.write(temporary, partial);
        assertThrows(CompletionException.class, () -> CasinoJournal.open(path).join());
        assertArrayEquals(partial, Files.readAllBytes(path));
        assertArrayEquals(partial, Files.readAllBytes(temporary));
    }

    @Test
    void migratesLegacyCheckpointWithAppendedOperations() throws IOException {
        Path path = copyFixture("phase-2a-checkpoint-and-tail.crj");
        UUID player = new UUID(0, 2);
        var expected = new PlayerStatistics(2, BigInteger.valueOf(20), BigInteger.valueOf(50));
        var old = CasinoJournal.open(path).join();
        try {
            assertEquals(expected, old.statistics(player).join());
            assertEquals(4, old.nextOperations(List.of(player)).join().accounts().get(player).confirmedOperation());
            assertTrue(old.compactIfSafe().join().compacted());
        } finally {
            old.closeAsync().join();
        }
        var current = CasinoJournal.open(path).join();
        try {
            assertEquals(new UUID(0, 1), current.identity());
            assertEquals(expected, current.statistics(player).join());
            assertEquals(2, current.diagnostics().join().committedRounds());
            assertEquals(1, current.diagnostics().join().refundedRounds());
            assertThrows(CompletionException.class, () -> current.refund(new UUID(0, 3)).join());
            assertThrows(CompletionException.class, () -> current.prepareReservation(
                    new UUID(0, 7), UUID.randomUUID(), player, BigInteger.ONE).join());
            assertEquals(3, current.prepareReservation(new UUID(0, 5), new UUID(0, 6), player, BigInteger.TEN).join().id());
        } finally {
            current.closeAsync().join();
        }
    }

    @Test
    void preservesOfflineCreditFromV42UntilItHasBeenConfirmed() throws IOException {
        Path path = copyFixture("v42-pending-credit.crj");
        byte[] original = Files.readAllBytes(path);
        UUID player = new UUID(0, 2);
        var journal = CasinoJournal.open(path).join();
        try {
            assertFalse(journal.compactIfSafe().join().compacted());
            assertArrayEquals(original, Files.readAllBytes(path));
            var pending = journal.nextOperations(List.of(player)).join().accounts().get(player).pending();
            assertEquals(1, pending.size());
            assertEquals(BigInteger.valueOf(25), pending.getFirst().amount());
            journal.confirm(pending.getFirst().id()).join();
            assertTrue(journal.compactIfSafe().join().compacted());
        } finally {
            journal.closeAsync().join();
        }
        var current = CasinoJournal.open(path).join();
        try {
            assertFalse(current.hasPendingOperations());
            current.confirm(2).join();
            assertEquals(new PlayerStatistics(1, BigInteger.TEN, BigInteger.valueOf(25)), current.statistics(player).join());
        } finally {
            current.closeAsync().join();
        }
    }

    @Test
    void rejectsIncompleteOrInconsistentSegmentedCheckpointWithoutTruncatingEvidence() throws IOException {
        Path source = directory.resolve("segment-source.crj");
        try (var output = legacyFile(source)) {
            for (int i = 1; i <= 8_000; i++) {
                frame(output, """
                        {"event":"REFUND","round":"%s","operation":0}
                        """.formatted(new UUID(10, i)));
            }
        }
        var journal = CasinoJournal.open(source).join();
        try {
            assertTrue(journal.compactIfSafe().join().compacted());
        } finally {
            journal.closeAsync().join();
        }
        byte[] complete = Files.readAllBytes(source);
        byte[] header = Arrays.copyOf(complete, 24);
        List<byte[]> frames = new ArrayList<>();
        int pos = header.length;
        while (pos < complete.length) {
            int end = pos + 8 + ByteBuffer.wrap(complete).getInt(pos);
            frames.add(Arrays.copyOfRange(complete, pos, end));
            pos = end;
        }
        assertEquals(4, frames.size(), "Expected three data segments and their commit");
        byte[] damaged = complete.clone();
        damaged[24 + 8 + 6] ^= 1;
        byte[] differentIdentity = complete.clone();
        differentIdentity[17] ^= 1;
        byte[] alteredSegment = Arrays.copyOfRange(frames.get(0), 8, frames.getFirst().length);
        alteredSegment[alteredSegment.length - 4] ^= 1;
        byte[] wrongDigest = join(header, JournalFrames.encode(alteredSegment).array(), frames.get(1), frames.get(2), frames.get(3));
        List<byte[]> invalid = List.of(
                header, Arrays.copyOf(complete, 28), Arrays.copyOf(complete, 100),
                Arrays.copyOf(complete, complete.length - frames.getLast().length), Arrays.copyOf(complete, complete.length - 1),
                join(header, frames.get(0), frames.get(0), frames.get(2), frames.get(3)),
                join(header, frames.get(1), frames.get(0), frames.get(2), frames.get(3)),
                join(header, frames.get(0), frames.get(2), frames.get(3)),
                damaged, differentIdentity, wrongDigest);
        int index = 0;
        for (byte[] bytes : invalid) {
            Path path = directory.resolve("corrupt-" + index++ + ".crj");
            Files.write(path, bytes);
            assertThrows(CompletionException.class, () -> CasinoJournal.open(path).join(), path.toString());
            assertArrayEquals(bytes, Files.readAllBytes(path));
        }
    }

    private Path copyFixture(String name) throws IOException {
        try (var fixture = getClass().getResourceAsStream("/journal/" + name)) {
            Path path = directory.resolve(name);
            Files.copy(java.util.Objects.requireNonNull(fixture, name), path);
            return path;
        }
    }

    private static byte[] join(byte[]... buffers) throws IOException {
        var output = new java.io.ByteArrayOutputStream();
        for (byte[] buffer : buffers) {
            output.write(buffer);
        }
        return output.toByteArray();
    }

    private static DataOutputStream legacyFile(Path path) throws IOException {
        var output = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(path)));
        output.writeLong(LEGACY_MAGIC);
        output.writeLong(IDENTITY.getMostSignificantBits());
        output.writeLong(IDENTITY.getLeastSignificantBits());
        return output;
    }

    private static void frame(DataOutputStream output, String json) throws IOException {
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        var checksum = new CRC32C();
        checksum.update(payload);
        output.writeInt(payload.length);
        output.writeInt((int) checksum.getValue());
        output.write(payload);
    }
}
