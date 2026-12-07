import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

final class JournalConcurrency {
    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            throw new IllegalArgumentException("Usage: JournalConcurrency <new-directory> <total-rounds> <parallelism>...");
        }
        Path root = Files.createDirectory(Path.of(args[0]));
        int rounds = Integer.parseInt(args[1]);
        System.out.println("clients,rounds,throughput_per_s,p50_ms,p95_ms,p99_ms,wall_ms,queue_sample_peak");
        for (int i = 2; i < args.length; i++) {
            int clients = Integer.parseInt(args[i]);
            run(root.resolve("series-" + i + ".journal"), rounds, clients);
        }
    }

    private static void run(Path file, int rounds, int clients) throws Exception {
        var journal = CasinoJournal.open(file).join();
        var stake = BigInteger.TEN;
        var queues = new AtomicInteger();
        long[] latency = new long[rounds];
        long elapsed;
        var start = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var work = new ArrayList<Future<?>>();
            for (int client = 0; client < clients; client++) {
                UUID player = new UUID(1, client);
                int first = client;
                work.add(pool.submit(() -> {
                    start.await();
                    int count = 0;
                    for (int i = first; i < rounds; i += clients) {
                        long begin = System.nanoTime();
                        UUID round = new UUID(2, i);
                        var reservation = journal.prepareReservation(round, new UUID(3, i), player, stake);
                        queues.accumulateAndGet(journal.admittedActions(), Math::max);
                        var debit = reservation.join();
                        journal.confirm(debit.id()).join();
                        journal.commitResult(round, "load", Map.of(player, stake)).join();
                        var credit = journal.nextOperations(List.of(player)).join().accounts().get(player).pending().getFirst();
                        journal.confirm(credit.id()).join();
                        latency[i] = System.nanoTime() - begin;
                        count++;
                    }
                    BigInteger total = stake.multiply(BigInteger.valueOf(count));
                    if (!new PlayerStatistics(count, total, total).equals(journal.statistics(player).join())) {
                        throw new IllegalStateException("Incorrect accounting for simulated player " + player);
                    }
                    return null;
                }));
            }
            long begin = System.nanoTime();
            start.countDown();
            for (Future<?> future : work) {
                future.get();
            }
            elapsed = System.nanoTime() - begin;
            var diagnostics = journal.diagnostics().join();
            if (diagnostics.pendingOperations() != 0 || diagnostics.committedRounds() != rounds) {
                throw new IllegalStateException("Unsettled transactions after load");
            }
        } finally {
            journal.closeAsync().join();
        }
        Arrays.sort(latency);
        System.out.printf(Locale.ROOT, "%d,%d,%.2f,%.4f,%.4f,%.4f,%.3f,%d%n",
                clients, rounds, rounds * 1e9 / elapsed, p(latency, .5), p(latency, .95), p(latency, .99),
                elapsed / 1e6, queues.get());
    }

    private static double p(long[] sorted, double fraction) {
        return sorted[(int) Math.ceil(sorted.length * fraction) - 1] / 1e6;
    }
}
