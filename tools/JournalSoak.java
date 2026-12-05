import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import java.lang.management.ManagementFactory;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

/** Wall-clock stress for the real journal. Each synthetic identity owns independent rounds. */
class JournalSoak {
    private static final BigInteger STAKE = BigInteger.valueOf(25);
    private static final BigInteger PAYOUT = BigInteger.valueOf(50);

    public static void main(String[] args) throws Exception {
        Path workspace = Path.of(args[0]);
        Duration duration = Duration.ofSeconds(Long.parseLong(args[1]));
        if (duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException("Duration must be positive");
        }
        Files.createDirectory(workspace);
        Path journalPath = workspace.resolve("soak.journal");
        List<UUID> players = IntStream.range(1, 21).mapToObj(i -> new UUID(0, i)).toList();
        var heap = ManagementFactory.getMemoryMXBean();
        var collectors = ManagementFactory.getGarbageCollectorMXBeans();
        long start = System.nanoTime();
        long nextSample = start;
        long nextRestart = start + Duration.ofMinutes(1).toNanos();
        long cycle = 0;
        int restarts = 0;
        System.out.println("elapsed_seconds,identities,cycles,restarts,pending,heap_bytes,gc_count,journal_bytes,cycle_ms");
        CasinoJournal journal = CasinoJournal.open(journalPath).join();
        UUID identity = journal.identity();
        try {
            while (System.nanoTime() - start < duration.toNanos()) {
                long cycleStart = System.nanoTime();
                int stage = (int) Math.min(3, (cycleStart - start) * 4 / duration.toNanos());
                int count = new int[] {2, 5, 10, 20}[stage];
                List<UUID> active = players.subList(0, count);
                var completions = active.stream().map(player -> {
                    UUID round = UUID.randomUUID();
                    UUID reservation = UUID.randomUUID();
                    return new Round(player, round, reservation);
                }).toList();
                var store = journal;
                var reservations = completions.stream().map(round ->
                        store.prepareReservation(round.id(), round.request(), round.player(), STAKE)).toList();
                for (int i = 0; i < count; i++) {
                    Round round = completions.get(i);
                    var debit = reservations.get(i).join();
                    require(journal.prepareReservation(round.id(), round.request(), round.player(), STAKE).join().id() == debit.id(),
                            "Duplicate reservation allocated a new debit");
                    journal.confirm(debit.id()).join();
                    BigInteger credit = cycle % 3 == 0 ? STAKE : cycle % 3 == 1 ? PAYOUT : BigInteger.ZERO;
                    if (cycle % 3 == 0) {
                        journal.refund(round.id()).join();
                        journal.refund(round.id()).join();
                    } else {
                        var payouts = Map.of(round.player(), credit);
                        journal.commitResult(round.id(), "soak:deterministic", payouts).join();
                        journal.commitResult(round.id(), "soak:deterministic", payouts).join();
                    }
                    var pending = journal.nextOperations(List.of(round.player())).join().accounts().get(round.player()).pending();
                    require(pending.size() == (credit.signum() == 0 ? 0 : 1), "Incorrect number of credits");
                    if (!pending.isEmpty()) {
                        var operation = pending.getFirst();
                        require(operation.kind() == CasinoJournal.Kind.CREDIT && operation.amount().equals(credit), "Incorrect credit");
                        journal.confirm(operation.id()).join();
                        journal.confirm(operation.id()).join();
                    }
                }
                cycle++;
                long now = System.nanoTime();
                if (now >= nextRestart) {
                    require(journal.compactIfSafe().join().compacted(), "Idle journal did not compact");
                    journal.closeAsync().join();
                    journal = CasinoJournal.open(journalPath).join();
                    require(journal.identity().equals(identity), "Journal identity changed after reopen");
                    restarts++;
                    nextRestart += Duration.ofMinutes(1).toNanos();
                }
                if (now >= nextSample) {
                    var state = journal.diagnostics().join();
                    require(state.pendingOperations() == 0 && state.openRounds() == 0, "Work remains after a settled batch");
                    long gc = collectors.stream().mapToLong(bean -> Math.max(0, bean.getCollectionCount())).sum();
                    System.out.printf(java.util.Locale.ROOT, "%d,%d,%d,%d,%d,%d,%d,%d,%.3f%n",
                            Duration.ofNanos(now - start).toSeconds(), count, cycle, restarts, state.pendingOperations(),
                            heap.getHeapMemoryUsage().getUsed(), gc, Files.size(journalPath), (now - cycleStart) / 1e6);
                    nextSample += Duration.ofSeconds(10).toNanos();
                }
                Thread.sleep(750);
            }
        } finally {
            journal.closeAsync().join();
        }
        System.out.printf("PASS seconds=%d cycles=%d restarts=%d%n", Duration.ofNanos(System.nanoTime() - start).toSeconds(), cycle, restarts);
    }

    private record Round(UUID player, UUID id, UUID request) {}

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
