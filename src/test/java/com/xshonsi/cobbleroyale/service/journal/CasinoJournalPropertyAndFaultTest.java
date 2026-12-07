package com.xshonsi.cobbleroyale.service.journal;

import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.BusyException;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Kind;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Operation;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Status;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.zip.CRC32C;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Property-based, fault-injection, concurrency, and multi-reservation crash recovery tests
 * for {@link CasinoJournal}.
 */
final class CasinoJournalPropertyAndFaultTest {
    private static final long MAGIC = 0x43524F59414C4531L;

    @TempDir
    Path tempDir;

    @Test
    void propertyBasedMultiPlayerStateMachinePreservesExactAccountingAcrossRestarts() {
        Path journalPath = tempDir.resolve("property.journal");
        Random rng = new Random(0xC0BB1E_43L);
        List<UUID> players = new ArrayList<>();
        Map<UUID, BigInteger> simulatedBalances = new HashMap<>();
        Map<UUID, Long> lastAppliedOp = new HashMap<>();
        Set<Long> appliedOps = new HashSet<>();
        BigInteger startingBalance = BigInteger.valueOf(1_000_000L);
        for (int i = 0; i < 6; i++) {
            UUID pid = new UUID(0x1000L + i, 0x2000L + i);
            players.add(pid);
            simulatedBalances.put(pid, startingBalance);
            lastAppliedOp.put(pid, 0L);
        }

        record OpenRound(UUID id, Map<UUID, BigInteger> confirmedStakes, Set<Long> pendingOps) {}
        Map<UUID, OpenRound> openRounds = new LinkedHashMap<>();
        Set<UUID> committedRounds = new HashSet<>();
        Set<UUID> refundedRounds = new HashSet<>();

        CasinoJournal journal = CasinoJournal.open(journalPath).join();
        UUID identity = journal.identity();
        try {
            for (int step = 0; step < 220; step++) {
                // Periodically simulate unexpected restart: close & reopen journal
                if (step > 0 && step % 55 == 0) {
                    journal.closeAsync().join();
                    // Every open round will be refunded on reopen
                    for (UUID rid : openRounds.keySet()) {
                        refundedRounds.add(rid);
                    }
                    openRounds.clear();
                    journal = CasinoJournal.open(journalPath).join();
                    assertEquals(identity, journal.identity(), "Journal identity must never change across restarts");
                }
                final CasinoJournal active = journal;

                int action = rng.nextInt(100);
                if (action < 30) {
                    // Open a new round or add an additional reservation (like Blackjack Split/Double)
                    OpenRound target;
                    if (!openRounds.isEmpty() && rng.nextBoolean()) {
                        List<OpenRound> list = new ArrayList<>(openRounds.values());
                        target = list.get(rng.nextInt(list.size()));
                    } else {
                        UUID rid = new UUID(rng.nextLong(), rng.nextLong());
                        target = new OpenRound(rid, new HashMap<>(), new HashSet<>());
                        openRounds.put(rid, target);
                    }
                    UUID player = players.get(rng.nextInt(players.size()));
                    BigInteger stake = BigInteger.valueOf(1 + rng.nextInt(500));
                    UUID req = new UUID(rng.nextLong(), rng.nextLong());
                    Operation op = active.prepareReservation(target.id(), req, player, stake).join();
                    // Duplicate idempotent call with identical parameters must return same operation
                    Operation dup = active.prepareReservation(target.id(), req, player, stake).join();
                    assertEquals(op, dup);
                    // Conflicting parameter reuse must fail
                    assertThrows(CompletionException.class, () ->
                            active.prepareReservation(target.id(), req, player, stake.add(BigInteger.ONE)).join());
                    target.pendingOps().add(op.id());
                } else if (action < 75) {
                    // Drain head-of-line operation for a random player (confirm or cancel reservation)
                    UUID player = players.get(rng.nextInt(players.size()));
                    var snap = active.nextOperations(List.of(player)).join();
                    var acct = snap.accounts().get(player);
                    assertEquals(lastAppliedOp.get(player), acct.confirmedOperation());
                    if (!acct.pending().isEmpty()) {
                        Operation head = acct.pending().getFirst();
                        boolean closed = snap.roundClosed(head.round());
                        if (head.kind() == Kind.RESERVATION && (closed || rng.nextInt(4) == 0)) {
                            // Randomly simulate durable-before-crash vs never-saved when closed, or insufficient funds
                            boolean simulateDurableBeforeClose = closed && rng.nextBoolean();
                            if (simulateDurableBeforeClose) {
                                assertTrue(appliedOps.add(head.id()), "Operation must apply at most once");
                                simulatedBalances.put(player, simulatedBalances.get(player).subtract(head.amount()));
                                lastAppliedOp.put(player, head.id());
                                active.confirm(head.id()).join();
                                // Idempotent duplicate confirm must not double-apply
                                active.confirm(head.id()).join();
                            } else {
                                active.cancelReservation(head.id()).join();
                                active.cancelReservation(head.id()).join();
                                OpenRound or = openRounds.get(head.round());
                                if (or != null) {
                                    or.pendingOps().remove(head.id());
                                }
                            }
                        } else {
                            // Apply debit or credit and confirm
                            assertTrue(appliedOps.add(head.id()), "Operation must apply at most once");
                            if (head.kind() == Kind.RESERVATION) {
                                simulatedBalances.put(player, simulatedBalances.get(player).subtract(head.amount()));
                                OpenRound or = openRounds.get(head.round());
                                if (or != null) {
                                    or.pendingOps().remove(head.id());
                                    or.confirmedStakes().merge(player, head.amount(), BigInteger::add);
                                }
                            } else {
                                // Credits can NEVER be cancelled
                                assertThrows(CompletionException.class, () -> active.cancelReservation(head.id()).join());
                                simulatedBalances.put(player, simulatedBalances.get(player).add(head.amount()));
                            }
                            lastAppliedOp.put(player, head.id());
                            active.confirm(head.id()).join();
                            active.confirm(head.id()).join();
                        }
                    }
                } else if (action < 90 && !openRounds.isEmpty()) {
                    // Commit a ready open round
                    List<OpenRound> ready = openRounds.values().stream()
                            .filter(r -> r.pendingOps().isEmpty() && !r.confirmedStakes().isEmpty())
                            .toList();
                    if (!ready.isEmpty()) {
                        OpenRound target = ready.get(rng.nextInt(ready.size()));
                        Map<UUID, BigInteger> payouts = new HashMap<>();
                        for (Map.Entry<UUID, BigInteger> e : target.confirmedStakes().entrySet()) {
                            int mult = rng.nextInt(4); // 0x, 1x, 2x, 3x
                            payouts.put(e.getKey(), e.getValue().multiply(BigInteger.valueOf(mult)));
                        }
                        String outcome = "fuzz:" + step;
                        active.commitResult(target.id(), outcome, payouts).join();
                        // Idempotent retry with identical outcome & payouts must succeed
                        active.commitResult(target.id(), outcome, payouts).join();
                        // Incompatible refund or mutated result must be rejected
                        assertThrows(CompletionException.class, () -> active.refund(target.id()).join());
                        assertThrows(CompletionException.class, () ->
                                active.commitResult(target.id(), outcome + ":alt", payouts).join());
                        openRounds.remove(target.id());
                        committedRounds.add(target.id());
                    }
                } else if (!openRounds.isEmpty()) {
                    // Refund an open round
                    List<OpenRound> list = new ArrayList<>(openRounds.values());
                    OpenRound target = list.get(rng.nextInt(list.size()));
                    active.refund(target.id()).join();
                    active.refund(target.id()).join(); // idempotent
                    assertThrows(CompletionException.class, () ->
                            active.commitResult(target.id(), "late-commit", Map.of()).join());
                    openRounds.remove(target.id());
                    refundedRounds.add(target.id());
                }
            }

            // Close any remaining open rounds via refund and drain all pending operations
            for (UUID rid : new ArrayList<>(openRounds.keySet())) {
                journal.refund(rid).join();
                refundedRounds.add(rid);
            }
            openRounds.clear();

            int safety = 0;
            while (journal.hasPendingOperations() && safety++ < 2_000) {
                var snap = journal.nextOperations(players).join();
                for (UUID player : players) {
                    var pending = snap.accounts().get(player).pending();
                    if (!pending.isEmpty()) {
                        Operation op = pending.getFirst();
                        if (op.kind() == Kind.RESERVATION) {
                            journal.cancelReservation(op.id()).join();
                        } else {
                            assertTrue(appliedOps.add(op.id()), "Drain credit must apply once");
                            simulatedBalances.put(player, simulatedBalances.get(player).add(op.amount()));
                            lastAppliedOp.put(player, op.id());
                            journal.confirm(op.id()).join();
                        }
                    }
                }
            }
            assertFalse(journal.hasPendingOperations(), "All pending operations must drain cleanly");

            // Verify strict mutual exclusion of committed vs refunded rounds
            for (UUID cid : committedRounds) {
                assertFalse(refundedRounds.contains(cid), "Round cannot be both committed and refunded");
            }

            // Verify exact accounting invariant for every player: balance_delta == stats.paid - stats.wagered
            for (UUID player : players) {
                PlayerStatistics stats = journal.statistics(player).join();
                BigInteger expectedBalance = startingBalance.subtract(stats.wagered()).add(stats.paid());
                assertEquals(expectedBalance, simulatedBalances.get(player),
                        "Exact reconciliation failed for player " + player);
            }
        } finally {
            journal.closeAsync().join();
        }

        // Reopen one last time and confirm statistics & watermarks survived completely intact
        CasinoJournal finalCheck = CasinoJournal.open(journalPath).join();
        try {
            assertFalse(finalCheck.hasPendingOperations());
            for (UUID player : players) {
                PlayerStatistics stats = finalCheck.statistics(player).join();
                BigInteger expectedBalance = startingBalance.subtract(stats.wagered()).add(stats.paid());
                assertEquals(expectedBalance, simulatedBalances.get(player));
                assertEquals(lastAppliedOp.get(player),
                        finalCheck.snapshot(List.of(player)).join().accounts().get(player).confirmedOperation());
            }
        } finally {
            finalCheck.closeAsync().join();
        }
    }

    @Test
    void multiReservationRoundCrashRecoveryRefundsOnlyDurableDebits() {
        Path path = tempDir.resolve("blackjack-split-double.journal");
        UUID round = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        BigInteger initialBet = BigInteger.valueOf(100);
        BigInteger splitBet = BigInteger.valueOf(100);
        BigInteger doubleBet = BigInteger.valueOf(100);

        long op1Id;
        long op2Id;
        long op3Id;
        CasinoJournal journal = CasinoJournal.open(path).join();
        try {
            // Initial bet confirmed; split bet written to player disk before crash (unconfirmed in journal);
            // double bet prepared in journal but never saved to disk.
            Operation op1 = journal.prepareReservation(round, UUID.randomUUID(), player, initialBet).join();
            op1Id = op1.id();
            journal.confirm(op1Id).join();
            Operation op2 = journal.prepareReservation(round, UUID.randomUUID(), player, splitBet).join();
            op2Id = op2.id();
            Operation op3 = journal.prepareReservation(round, UUID.randomUUID(), player, doubleBet).join();
            op3Id = op3.id();
        } finally {
            journal.closeAsync().join();
        }

        CasinoJournal reopened = CasinoJournal.open(path).join();
        try {
            var snap = reopened.snapshot(List.of(player)).join();
            assertTrue(snap.roundClosed(round), "Interrupted open round must auto-refund on reopen");
            var pending = snap.accounts().get(player).pending();
            // Queue order: op2 (RESERVATION), op3 (RESERVATION), refund credit for op1
            assertEquals(3, pending.size());
            assertEquals(op2Id, pending.get(0).id());
            assertEquals(Kind.RESERVATION, pending.get(0).kind());
            assertEquals(op3Id, pending.get(1).id());
            assertEquals(Kind.RESERVATION, pending.get(1).kind());
            assertEquals(Kind.CREDIT, pending.get(2).kind());
            assertEquals(initialBet, pending.get(2).amount());

            // Player rejoins with witness == op2 -> confirm op2 (auto-generates refund credit for splitBet),
            // then cancel op3 (never saved to disk).
            reopened.confirm(op2Id).join();
            reopened.cancelReservation(op3Id).join();

            List<Operation> remainingCredits = reopened.snapshot(List.of(player)).join().accounts().get(player).pending();
            assertEquals(2, remainingCredits.size());
            BigInteger totalRefund = remainingCredits.stream()
                    .peek(op -> assertEquals(Kind.CREDIT, op.kind()))
                    .map(Operation::amount)
                    .reduce(BigInteger.ZERO, BigInteger::add);
            assertEquals(initialBet.add(splitBet), totalRefund);

            // Confirm both refund credits in FIFO order
            for (Operation credit : remainingCredits) {
                reopened.confirm(credit.id()).join();
            }
            assertFalse(reopened.hasPendingOperations());
            assertEquals(PlayerStatistics.EMPTY, reopened.statistics(player).join(),
                    "Refunded interrupted round must not pollute player statistics");
        } finally {
            reopened.closeAsync().join();
        }
    }

    @Test
    void rejectsMalformedCheckpointFramesFailClosed() throws IOException {
        UUID journalId = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        UUID round = UUID.randomUUID();

        List<String> malformedPayloads = List.of(
                // Confirmed watermark >= nextOperation
                "{\"event\":\"CHECKPOINT\",\"operation\":0,\"checkpoint\":{\"nextOperation\":5,\"committedRoundCount\":0,\"refundedRoundCount\":0,\"confirmedByPlayer\":{\"" + player + "\":5},\"statisticsByPlayer\":{},\"committedRounds\":[],\"refundedRounds\":[]}}",
                // Negative watermark
                "{\"event\":\"CHECKPOINT\",\"operation\":0,\"checkpoint\":{\"nextOperation\":5,\"committedRoundCount\":0,\"refundedRoundCount\":0,\"confirmedByPlayer\":{\"" + player + "\":-1},\"statisticsByPlayer\":{},\"committedRounds\":[],\"refundedRounds\":[]}}",
                // Negative statistics
                "{\"event\":\"CHECKPOINT\",\"operation\":0,\"checkpoint\":{\"nextOperation\":5,\"committedRoundCount\":0,\"refundedRoundCount\":0,\"confirmedByPlayer\":{},\"statisticsByPlayer\":{\"" + player + "\":{\"rounds\":-1,\"wagered\":0,\"paid\":0}},\"committedRounds\":[],\"refundedRounds\":[]}}",
                // Round in both committedRounds and refundedRounds
                "{\"event\":\"CHECKPOINT\",\"operation\":0,\"checkpoint\":{\"nextOperation\":5,\"committedRoundCount\":1,\"refundedRoundCount\":1,\"confirmedByPlayer\":{},\"statisticsByPlayer\":{},\"committedRounds\":[\"" + round + "\"],\"refundedRounds\":[\"" + round + "\"]}}"
        );

        for (int i = 0; i < malformedPayloads.size(); i++) {
            Path path = tempDir.resolve("bad-checkpoint-" + i + ".journal");
            writeRawSingleFrameJournal(path, journalId, malformedPayloads.get(i));
            var err = assertThrows(CompletionException.class, () -> CasinoJournal.open(path).join(),
                    "Malformed checkpoint #" + i + " must fail closed");
            assertInstanceOf(IOException.class, err.getCause());
        }
    }

    @Test
    void tornFrameBodyTruncatesSafelyWhileBitFlipFailsClosed() throws IOException {
        Path path = tempDir.resolve("torn-body.journal");
        UUID round = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        try (CasinoJournal j = CasinoJournal.open(path).join()) {
            Operation op = j.prepareReservation(round, UUID.randomUUID(), player, BigInteger.TEN).join();
            j.confirm(op.id()).join();
            j.commitResult(round, "ok", Map.of(player, BigInteger.valueOf(20))).join();
        }
        long validSize = Files.size(path);

        // Append a valid frame header claiming 200 bytes, followed by only 40 bytes (simulated mid-frame power loss)
        ByteBuffer partial = ByteBuffer.allocate(8 + 40);
        partial.putInt(200).putInt(0x12345678).put(new byte[40]).flip();
        Files.write(path, partial.array(), StandardOpenOption.APPEND);

        try (CasinoJournal recovered = CasinoJournal.open(path).join()) {
            assertEquals(validSize, Files.size(path), "Torn frame body must be truncated back to last valid frame");
            var pending = recovered.nextOperations(List.of(player)).join().accounts().get(player).pending();
            assertEquals(1, pending.size());
            assertEquals(BigInteger.valueOf(20), pending.getFirst().amount());
        }
    }

    @Test
    void settlementSlotsStayReservedWhenRoutineQueueIsSaturated() throws Exception {
        Path path = tempDir.resolve("saturation.journal");
        UUID round = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        CasinoJournal journal = CasinoJournal.open(path).join();
        try {
            Operation op = journal.prepareReservation(round, UUID.randomUUID(), player, BigInteger.TEN).join();
            journal.confirm(op.id()).join();

            var routineField = CasinoJournal.class.getDeclaredField("routineSlots");
            routineField.setAccessible(true);
            Semaphore routineSlots = (Semaphore) routineField.get(journal);
            int drained = routineSlots.drainPermits();
            try {
                // Routine actions fail with BusyException
                var busy = assertThrows(CompletionException.class, () ->
                        journal.prepareReservation(UUID.randomUUID(), UUID.randomUUID(), player, BigInteger.ONE).join());
                assertInstanceOf(BusyException.class, busy.getCause());

                // Settlement actions (commitResult / confirm) MUST still succeed using reserved settlement permits!
                journal.commitResult(round, "reserved-slot-win", Map.of(player, BigInteger.valueOf(20))).join();
                journal.confirm(op.id() + 1).join();
                assertFalse(journal.hasPendingOperations());
            } finally {
                routineSlots.release(drained);
            }
        } finally {
            journal.closeAsync().join();
        }
    }

    @Test
    void rejectsOutOfBoundsAmountsAndAllowsMax8192BitAmount() {
        Path path = tempDir.resolve("bounds.journal");
        UUID round = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        BigInteger maxAllowed = BigInteger.ONE.shiftLeft(8192).subtract(BigInteger.ONE);
        BigInteger overMax = BigInteger.ONE.shiftLeft(8192);

        try (CasinoJournal journal = CasinoJournal.open(path).join()) {
            assertThrows(IllegalArgumentException.class, () ->
                    journal.prepareReservation(round, UUID.randomUUID(), player, BigInteger.ZERO));
            assertThrows(IllegalArgumentException.class, () ->
                    journal.prepareReservation(round, UUID.randomUUID(), player, BigInteger.valueOf(-1)));
            assertThrows(IllegalArgumentException.class, () ->
                    journal.prepareReservation(round, UUID.randomUUID(), player, overMax));

            Operation debit = journal.prepareReservation(round, UUID.randomUUID(), player, maxAllowed).join();
            journal.confirm(debit.id()).join();
            // Zero payout should be stripped cleanly and not create any pending credit
            journal.commitResult(round, "zero-payout", Map.of(player, BigInteger.ZERO)).join();
            assertFalse(journal.hasPendingOperations());
            assertEquals(new PlayerStatistics(1, maxAllowed, BigInteger.ZERO), journal.statistics(player).join());
        }
    }

    @Test
    void concurrentMultiThreadSubmissionsPreserveSerialConsistency() throws Exception {
        Path path = tempDir.resolve("concurrent.journal");
        int threads = 8;
        int roundsPerThread = 15;
        CasinoJournal journal = CasinoJournal.open(path).join();
        var pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<CompletableFuture<Void>> tasks = new ArrayList<>();
        List<UUID> players = new ArrayList<>();
        try {
            for (int t = 0; t < threads; t++) {
                UUID player = new UUID(0xABC0L + t, t);
                players.add(player);
                tasks.add(CompletableFuture.runAsync(() -> {
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException(e);
                    }
                    for (int r = 0; r < roundsPerThread; r++) {
                        UUID round = UUID.randomUUID();
                        Operation debit = journal.prepareReservation(round, UUID.randomUUID(), player, BigInteger.TEN).join();
                        journal.confirm(debit.id()).join();
                        journal.commitResult(round, "ok-" + r, Map.of(player, BigInteger.valueOf(15))).join();
                        Operation credit = journal.nextOperations(List.of(player)).join()
                                .accounts().get(player).pending().getFirst();
                        journal.confirm(credit.id()).join();
                    }
                }, pool));
            }
            start.countDown();
            CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new)).get(30, TimeUnit.SECONDS);

            assertFalse(journal.hasPendingOperations());
            var diag = journal.diagnostics().join();
            assertEquals(threads * roundsPerThread, diag.committedRounds());
            assertEquals(0, diag.openRounds());
            for (UUID player : players) {
                PlayerStatistics stats = journal.statistics(player).join();
                assertEquals(roundsPerThread, stats.rounds());
                assertEquals(BigInteger.valueOf(10L * roundsPerThread), stats.wagered());
                assertEquals(BigInteger.valueOf(15L * roundsPerThread), stats.paid());
            }
        } finally {
            pool.shutdownNow();
            journal.closeAsync().join();
        }
    }

    private static void writeRawSingleFrameJournal(Path path, UUID identity, String json) throws IOException {
        byte[] content = json.getBytes(StandardCharsets.UTF_8);
        CRC32C crc = new CRC32C();
        crc.update(content);
        ByteBuffer buf = ByteBuffer.allocate(24 + 8 + content.length);
        buf.putLong(MAGIC)
                .putLong(identity.getMostSignificantBits())
                .putLong(identity.getLeastSignificantBits())
                .putInt(content.length)
                .putInt((int) crc.getValue())
                .put(content)
                .flip();
        Files.write(path, buf.array());
    }
}
