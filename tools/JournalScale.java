import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.CRC32C;

/** Journal-only experiment. Synthetic records use buffered writes; durable rounds use four production forces. */
final class JournalScale {
    private static final UUID PLAYER = new UUID(1, 1);
    private static final UUID RECOVERY_PLAYER = new UUID(1, 2);
    private static final BigInteger STAKE = BigInteger.TEN;
    private static final BigInteger PAYOUT = BigInteger.valueOf(20);

    public static void main(String[] args) throws Exception {
        if (args.length < 3 || !(args[1].equals("synthetic") || args[1].equals("durable"))) {
            throw new IllegalArgumentException("Usage: JournalScale <new-directory> <synthetic|durable> <rounds>...");
        }
        Path root = Files.createDirectory(Path.of(args[0]));
        boolean synthetic = args[1].equals("synthetic");
        System.out.println("mode,rounds,log_bytes,checkpoint_bytes,legacy_json_min_bytes,load_ms,open_log_ms,compact_ms,"
                + "open_checkpoint_ms,open_recover_one_ms,heap_sample_peak_bytes,retained_heap_delta_bytes,"
                + "rounds_per_second,round_p50_ms,round_p95_ms,round_p99_ms,round_index,receipt_index,request_index,"
                + "pending_before,pending_after,recovery_pending,stats_rounds_before,stats_rounds_after,"
                + "wagered_before,wagered_after,paid_before,paid_after");
        for (int index = 2; index < args.length; index++) {
            int count = Integer.parseInt(args[index]);
            if (count < 1) {
                throw new IllegalArgumentException("Round count must be positive");
            }
            run(root.resolve(count + ".journal"), synthetic, count);
        }
    }

    private static void run(Path path, boolean synthetic, int count) throws Exception {
        long[] latencies = new long[count];
        System.gc();
        long baseHeap = heap();
        AtomicLong peak = new AtomicLong(baseHeap);
        Thread sample = Thread.ofVirtual().start(() -> {
            try {
                while (true) {
                    peak.accumulateAndGet(heap(), Math::max);
                    Thread.sleep(5);
                }
            } catch (InterruptedException finished) {
                peak.accumulateAndGet(heap(), Math::max);
            }
        });
        try {
            runMeasured(path, synthetic, count, latencies, baseHeap, peak);
        } finally {
            sample.interrupt();
            sample.join();
        }
    }

    private static void runMeasured(Path path, boolean synthetic, int count, long[] latencies, long baseHeap, AtomicLong peak)
            throws Exception {
        long started = System.nanoTime();
        if (synthetic) {
            writeSynthetic(path, count, latencies);
        } else {
            writeDurable(path, count, latencies);
        }
        long load = System.nanoTime() - started;
        started = System.nanoTime();
        var journal = CasinoJournal.open(path).join();
        long openLog = System.nanoTime() - started;
        UUID identity = journal.identity();
        var expected = new PlayerStatistics(count, STAKE.multiply(BigInteger.valueOf(count)),
                PAYOUT.multiply(BigInteger.valueOf(count)));
        var before = journal.statistics(PLAYER).join();
        var diagnostics = journal.diagnostics().join();
        require(expected.equals(before) && diagnostics.committedRounds() == count && diagnostics.pendingOperations() == 0,
                "Generated history did not reconcile");
        started = System.nanoTime();
        var compacted = journal.compactIfSafe().join();
        long compactTime = System.nanoTime() - started;
        require(compacted.compacted(), compacted.reason());
        journal.closeAsync().join();

        started = System.nanoTime();
        journal = CasinoJournal.open(path).join();
        long openCheckpoint = System.nanoTime() - started;
        var after = journal.statistics(PLAYER).join();
        var reopened = journal.diagnostics().join();
        require(identity.equals(journal.identity()) && before.equals(after) && diagnostics.equals(reopened),
                "Checkpoint state differs from original");
        var receipt = journal.prepareReservation(round(count), request(count), PLAYER, STAKE).join();
        require(receipt.id() == 2L * count - 1 && receipt.status() == CasinoJournal.Status.CONFIRMED, "Lost debit receipt");
        require(journal.snapshot(List.of(PLAYER)).join().accounts().get(PLAYER).confirmedOperation() == 2L * count,
                "Lost player watermark");
        // Record counts follow from the validated closed IDs and exact events generated by this workload.
        System.gc();
        long retainedHeap = heap() - baseHeap;
        UUID interruptedRound = new UUID(0, 42);
        var debit = journal.prepareReservation(interruptedRound, new UUID(0, 43), RECOVERY_PLAYER, STAKE).join();
        journal.confirm(debit.id()).join();
        journal.closeAsync().join();

        started = System.nanoTime();
        journal = CasinoJournal.open(path).join();
        long recover = System.nanoTime() - started;
        var recovery = journal.snapshot(List.of(RECOVERY_PLAYER)).join();
        int recoveryPending = recovery.accounts().get(RECOVERY_PLAYER).pending().size();
        require(recovery.roundClosed(interruptedRound) && recoveryPending == 1
                && recovery.accounts().get(RECOVERY_PLAYER).pending().getFirst().amount().equals(STAKE), "Lost interrupted refund");
        journal.closeAsync().join();

        Arrays.sort(latencies);
        System.out.printf(Locale.ROOT,
                "%s,%d,%d,%d,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%d,%d,%.1f,%.6f,%.6f,%.6f,%d,%d,%d,%d,%d,%d,%d,%d,%s,%s,%s,%s%n",
                synthetic ? "synthetic" : "durable", count, compacted.bytesBefore(), compacted.bytesAfter(),
                39L * count - 1, millis(load), millis(openLog), millis(compactTime), millis(openCheckpoint), millis(recover),
                peak.get(), retainedHeap, count * 1e9 / load,
                percentile(latencies, 0.50), percentile(latencies, 0.95), percentile(latencies, 0.99),
                reopened.totalRounds(), 2L * count, count, diagnostics.pendingOperations(), reopened.pendingOperations(),
                recoveryPending, before.rounds(), after.rounds(), before.wagered(), after.wagered(), before.paid(), after.paid());
    }

    private static void writeDurable(Path path, int count, long[] latencies) {
        var journal = CasinoJournal.open(path).join();
        try {
            for (int i = 1; i <= count; i++) {
                long start = System.nanoTime();
                var debit = journal.prepareReservation(round(i), request(i), PLAYER, STAKE).join();
                journal.confirm(debit.id()).join();
                journal.commitResult(round(i), "scale", Map.of(PLAYER, PAYOUT)).join();
                journal.confirm(debit.id() + 1).join();
                latencies[i - 1] = System.nanoTime() - start;
            }
        } finally {
            journal.closeAsync().join();
        }
    }

    private static void writeSynthetic(Path path, int count, long[] latencies) throws IOException {
        try (var output = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(path), 64 * 1024))) {
            output.writeLong(0x43524F59414C4531L);
            output.writeLong(1);
            output.writeLong(9);
            var crc = new CRC32C();
            for (int i = 1; i <= count; i++) {
                long start = System.nanoTime();
                String round = round(i).toString();
                frame(output, crc, "{\"event\":\"RESERVE\",\"round\":\"" + round + "\",\"request\":\"" + request(i)
                        + "\",\"player\":\"" + PLAYER + "\",\"amount\":10,\"operation\":0}");
                frame(output, crc, "{\"event\":\"CONFIRM\",\"operation\":" + (2L * i - 1) + "}");
                frame(output, crc, "{\"event\":\"RESULT\",\"round\":\"" + round
                        + "\",\"operation\":0,\"outcome\":\"scale\",\"payouts\":{\"" + PLAYER + "\":20}}");
                frame(output, crc, "{\"event\":\"CONFIRM\",\"operation\":" + (2L * i) + "}");
                latencies[i - 1] = System.nanoTime() - start;
            }
        }
    }

    private static void frame(DataOutputStream output, CRC32C crc, String json) throws IOException {
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        crc.reset();
        crc.update(payload);
        output.writeInt(payload.length);
        output.writeInt((int) crc.getValue());
        output.write(payload);
    }

    private static UUID round(long index) {
        return new UUID(2, index);
    }

    private static UUID request(long index) {
        return new UUID(3, index);
    }

    private static double millis(long nanos) {
        return nanos / 1e6;
    }

    private static double percentile(long[] sorted, double percentile) {
        return millis(sorted[(int) Math.ceil(percentile * sorted.length) - 1]);
    }

    private static long heap() {
        var runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
