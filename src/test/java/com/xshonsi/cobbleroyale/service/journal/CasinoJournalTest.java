package com.xshonsi.cobbleroyale.service.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Kind;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Operation;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Status;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class CasinoJournalTest {
    private static final BigInteger STAKE = new BigInteger("22337203685477580819");

    @TempDir
    private Path directory;

    @Test
    void merchantPaymentStatusSurvivesCompactionAndSeparatesPurchasesFromWagers(@TempDir Path directory) {
        Path path = directory.resolve("merchant.journal");
        UUID round = UUID.randomUUID();
        UUID request = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        String outcome = "MERCHANT_ITEM_V2:sitrus";
        UUID interrupted = UUID.randomUUID();
        UUID interruptedRequest = UUID.randomUUID();
        try (CasinoJournal journal = CasinoJournal.open(path).join()) {
            assertEquals(CasinoJournal.MerchantPayment.ABSENT,
                    journal.merchantPayment(round, request, player, STAKE, outcome).join());
            Operation debit = journal.prepareReservation(round, request, player, STAKE).join();
            assertEquals(CasinoJournal.MerchantPayment.OPEN,
                    journal.merchantPayment(round, request, player, STAKE, outcome).join());
            journal.confirm(debit.id()).join();
            journal.commitResult(round, outcome, Map.of()).join();
            assertEquals(CasinoJournal.MerchantPayment.PAID,
                    journal.merchantPayment(round, request, player, STAKE, outcome).join());
            assertEquals(CasinoJournal.MerchantPayment.CONFLICT,
                    journal.merchantPayment(round, request, player, STAKE, "different").join());
            assertEquals(0L, journal.statistics(player).join().rounds());
            assertTrue(journal.compactIfSafe().join().compacted());
            journal.prepareReservation(interrupted, interruptedRequest, player, STAKE).join();
        }
        try (CasinoJournal journal = CasinoJournal.open(path).join()) {
            assertEquals(CasinoJournal.MerchantPayment.PAID,
                    journal.merchantPayment(round, request, player, STAKE, outcome).join());
            assertEquals(CasinoJournal.MerchantPayment.REFUNDED,
                    journal.merchantPayment(interrupted, interruptedRequest, player, STAKE, outcome).join());
        }
    }

    @Test
    void confirmedStakeAndResultReplayWithoutDuplicatingCredits() {
        Path path = directory.resolve("round.journal");
        UUID round = UUID.randomUUID();
        UUID request = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        UUID identity;
        long debitId;
        BigInteger payout = STAKE.multiply(BigInteger.TWO);
        CasinoJournal journal = CasinoJournal.open(path).join();
        try {
            identity = journal.identity();
            Operation debit = journal.prepareReservation(round, request, player, STAKE).join();
            debitId = debit.id();
            assertEquals(debit, journal.prepareReservation(round, request, player, STAKE).join());
            assertThrows(CompletionException.class, () -> journal.commitResult(round, "result", Map.of(player, payout)).join());
            journal.confirm(debitId).join();
            assertEquals(Status.CONFIRMED, journal.prepareReservation(round, request, player, STAKE).join().status());
            assertThrows(CompletionException.class, () ->
                journal.prepareReservation(round, request, player, STAKE.add(BigInteger.ONE)).join());
            journal.commitResult(round, "result", Map.of(player, payout)).join();
            journal.commitResult(round, "result", Map.of(player, payout)).join();
            assertThrows(CompletionException.class, () -> journal.commitResult(round, "replacement", Map.of(player, payout)).join());
            assertThrows(CompletionException.class, () -> journal.refund(round).join());
        } finally {
            journal.closeAsync().join();
        }

        CasinoJournal reopened = CasinoJournal.open(path).join();
        try {
            assertEquals(identity, reopened.identity());
            var snapshot = reopened.snapshot(List.of(player)).join();
            var account = snapshot.accounts().get(player);
            assertEquals(debitId, account.confirmedOperation());
            assertTrue(snapshot.roundClosed(round));
            assertEquals(1, account.pending().size());
            Operation credit = account.pending().getFirst();
            assertEquals(payout, credit.amount());
            assertEquals(Kind.CREDIT, credit.kind());
            reopened.confirm(credit.id()).join();
            reopened.confirm(credit.id()).join();
            assertTrue(reopened.snapshot(List.of(player)).join().accounts().get(player).pending().isEmpty());
        } finally {
            reopened.closeAsync().join();
        }
    }

    @Test
    void interruptedReservationsRefundOnlyDebitsProvenByCheckpoints() {
        Path path = directory.resolve("interrupted.journal");
        UUID round = UUID.randomUUID();
        UUID confirmedPlayer = UUID.randomUUID();
        UUID pendingPlayer = UUID.randomUUID();
        UUID cancelledPlayer = UUID.randomUUID();

        CasinoJournal journal = CasinoJournal.open(path).join();
        try {
            Operation confirmed = journal.prepareReservation(round, UUID.randomUUID(), confirmedPlayer, STAKE).join();
            journal.confirm(confirmed.id()).join();
            journal.prepareReservation(round, UUID.randomUUID(), pendingPlayer, STAKE).join();
            journal.prepareReservation(round, UUID.randomUUID(), cancelledPlayer, STAKE).join();
        } finally {
            journal.closeAsync().join();
        }

        CasinoJournal reopened = CasinoJournal.open(path).join();
        try {
            var players = List.of(confirmedPlayer, pendingPlayer, cancelledPlayer);
            var snapshot = reopened.snapshot(players).join();
            assertTrue(snapshot.roundClosed(round));
            assertEquals(Kind.CREDIT, snapshot.accounts().get(confirmedPlayer).pending().getFirst().kind());
            assertEquals(Kind.RESERVATION, snapshot.accounts().get(pendingPlayer).pending().getFirst().kind());
            reopened.confirm(snapshot.accounts().get(pendingPlayer).pending().getFirst().id()).join();
            reopened.cancelReservation(snapshot.accounts().get(cancelledPlayer).pending().getFirst().id()).join();
            reopened.refund(round).join();

            var recovered = reopened.snapshot(players).join();
            var pendingRefund = recovered.accounts().get(pendingPlayer).pending();
            assertEquals(1, pendingRefund.size());
            assertEquals(Kind.CREDIT, pendingRefund.getFirst().kind());
            assertEquals(STAKE, pendingRefund.getFirst().amount());
            assertTrue(recovered.accounts().get(cancelledPlayer).pending().isEmpty());
        } finally {
            reopened.closeAsync().join();
        }
    }

    @Test
    void tornTailIsTruncatedAndCorruptCompleteFrameFailsClosed() throws IOException {
        Path path = directory.resolve("torn.journal");
        UUID round = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        CasinoJournal journal = CasinoJournal.open(path).join();
        try {
            journal.prepareReservation(round, UUID.randomUUID(), player, STAKE).join();
            journal.refund(round).join();
        } finally {
            journal.closeAsync().join();
        }
        long goodSize = Files.size(path);
        Files.write(path, new byte[]{0, 0, 0}, StandardOpenOption.APPEND);
        CasinoJournal recovered = CasinoJournal.open(path).join();
        recovered.closeAsync().join();
        assertEquals(goodSize, Files.size(path));

        byte[] corrupt = Files.readAllBytes(path);
        corrupt[corrupt.length - 1] ^= 1;
        Files.write(path, corrupt);
        assertThrows(CompletionException.class, () -> CasinoJournal.open(path).join());
    }

    @Test
    void tracksPendingOperationsAndDiagnosticsAndRejectsIllegalPayouts() {
        Path path = directory.resolve("diag.journal");
        UUID round = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        UUID outsider = UUID.randomUUID();

        CasinoJournal journal = CasinoJournal.open(path).join();
        try {
            assertEquals(false, journal.hasPendingOperations());
            Operation debit = journal.prepareReservation(round, UUID.randomUUID(), player, STAKE).join();
            assertTrue(journal.hasPendingOperations());
            journal.confirm(debit.id()).join();
            assertEquals(false, journal.hasPendingOperations());

            // Non-staker payout and negative payout must be rejected
            assertThrows(CompletionException.class,
                    () -> journal.commitResult(round, "bad-recipient", Map.of(outsider, BigInteger.TEN)).join());
            assertThrows(IllegalArgumentException.class,
                    () -> journal.commitResult(round, "neg", Map.of(player, BigInteger.valueOf(-5))).join());

            journal.commitResult(round, "ok", Map.of(player, STAKE)).join();
            assertTrue(journal.hasPendingOperations());
            var diag = journal.diagnostics().join();
            assertEquals(1, diag.totalRounds());
            assertEquals(0, diag.openRounds());
            assertEquals(1, diag.committedRounds());
            assertEquals(0, diag.refundedRounds());
            assertEquals(1, diag.pendingOperations());

            Operation credit = journal.nextOperations(List.of(player)).join().accounts().get(player).pending().getFirst();
            journal.confirm(credit.id()).join();
            assertEquals(false, journal.hasPendingOperations());
        } finally {
            journal.closeAsync().join();
        }
    }
}
