package com.xshonsi.cobbleroyale.service.journal;

import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.IoStage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

final class CasinoJournalGroupCommitTest {
    @TempDir
    Path directory;

    @Test
    void queuesAdjacentMutationsBehindOneForceAndDoesNotAcknowledgeEarly() throws Exception {
        Path path = directory.resolve("group.journal");
        var firstAtForce = new CountDownLatch(1);
        var resumeFirst = new CountDownLatch(1);
        var groupAtForce = new CountDownLatch(1);
        var resumeGroup = new CountDownLatch(1);
        var forces = new AtomicInteger();
        var journal = CasinoJournal.open(path, stage -> {
            if (stage == IoStage.BEFORE_APPEND_FORCE) {
                switch (forces.incrementAndGet()) {
                    case 1 -> await(firstAtForce, resumeFirst);
                    case 2 -> await(groupAtForce, resumeGroup);
                    default -> { }
                }
            }
        }).join();
        try {
            var first = journal.refund(new UUID(1, 0));
            assertTrue(firstAtForce.await(5, TimeUnit.SECONDS));
            var group = enqueueRefunds(journal);
            var afterGroup = journal.diagnostics();
            resumeFirst.countDown();
            assertTrue(groupAtForce.await(5, TimeUnit.SECONDS));
            assertFalse(group.stream().anyMatch(CompletableFuture::isDone));
            assertFalse(afterGroup.isDone());
            resumeGroup.countDown();
            first.join();
            CompletableFuture.allOf(group.toArray(CompletableFuture[]::new)).join();
            assertEquals(13, afterGroup.join().refundedRounds());
            assertEquals(2, forces.get());
        } finally {
            resumeFirst.countDown();
            resumeGroup.countDown();
            journal.closeAsync().join();
        }
        var reopened = CasinoJournal.open(path).join();
        try {
            assertEquals(13, reopened.diagnostics().join().refundedRounds());
        } finally {
            reopened.closeAsync().join();
        }
    }

    @Test
    void failedGroupForceAcknowledgesNoSpeculativeMutation() throws Exception {
        Path path = directory.resolve("group-failed.journal");
        var firstAtForce = new CountDownLatch(1);
        var resumeFirst = new CountDownLatch(1);
        var forces = new AtomicInteger();
        var journal = CasinoJournal.open(path, stage -> {
            if (stage == IoStage.BEFORE_APPEND_FORCE) {
                int count = forces.incrementAndGet();
                if (count == 1) {
                    await(firstAtForce, resumeFirst);
                } else {
                    throw new IOException("group force failed");
                }
            }
        }).join();
        try {
            var first = journal.refund(new UUID(1, 0));
            assertTrue(firstAtForce.await(5, TimeUnit.SECONDS));
            var group = enqueueRefunds(journal);
            var duplicate = journal.refund(new UUID(1, 1));
            var afterGroup = journal.statistics(new UUID(3, 1));
            resumeFirst.countDown();
            first.join();
            group.forEach(future -> assertThrows(CompletionException.class, future::join));
            assertThrows(CompletionException.class, duplicate::join);
            assertThrows(CompletionException.class, afterGroup::join);
            var diagnostics = journal.diagnostics().join();
            assertTrue(diagnostics.lastFailure().contains("group force failed"));
            assertEquals(1, diagnostics.totalRounds());
            assertEquals(1, diagnostics.refundedRounds());
        } finally {
            resumeFirst.countDown();
            journal.closeAsync().join();
        }
    }

    @Test
    void pendingHintAndCloseRespectTheInFlightGroupBoundary() throws Exception {
        Path path = directory.resolve("group-close.journal");
        var firstAtForce = new CountDownLatch(1);
        var resumeFirst = new CountDownLatch(1);
        var groupAtForce = new CountDownLatch(1);
        var resumeGroup = new CountDownLatch(1);
        var forces = new AtomicInteger();
        var journal = CasinoJournal.open(path, stage -> {
            if (stage == IoStage.BEFORE_APPEND_FORCE) {
                switch (forces.incrementAndGet()) {
                    case 1 -> await(firstAtForce, resumeFirst);
                    case 2 -> await(groupAtForce, resumeGroup);
                    default -> { }
                }
            }
        }).join();
        try {
            var first = journal.refund(new UUID(1, 0));
            assertTrue(firstAtForce.await(5, TimeUnit.SECONDS));
            var debit = journal.prepareReservation(new UUID(1, 1), new UUID(2, 1), new UUID(3, 1),
                    BigInteger.ONE);
            var refund = journal.refund(new UUID(1, 2));
            resumeFirst.countDown();
            assertTrue(groupAtForce.await(5, TimeUnit.SECONDS));
            assertFalse(journal.hasPendingOperations());
            var closed = journal.closeAsync();
            assertFalse(closed.isDone());
            assertThrows(CompletionException.class, () -> journal.refund(new UUID(1, 3)).join());
            resumeGroup.countDown();
            first.join();
            debit.join();
            refund.join();
            closed.join();
            assertTrue(journal.hasPendingOperations());
        } finally {
            resumeFirst.countDown();
            resumeGroup.countDown();
            journal.closeAsync().join();
        }
    }

    private static List<CompletableFuture<Void>> enqueueRefunds(CasinoJournal journal) {
        return IntStream.rangeClosed(1, 12).mapToObj(id -> journal.refund(new UUID(1, id))).toList();
    }

    private static void await(CountDownLatch reached, CountDownLatch resume) throws IOException {
        reached.countDown();
        try {
            if (!resume.await(10, TimeUnit.SECONDS)) {
                throw new IOException("test timed out waiting to release file force");
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException(error);
        }
    }
}
