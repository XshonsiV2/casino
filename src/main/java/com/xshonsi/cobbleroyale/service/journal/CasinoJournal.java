package com.xshonsi.cobbleroyale.service.journal;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import java.io.EOFException;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32C;

/** The journal's single worker owns both the file and the replayed index. */
public final class CasinoJournal implements AutoCloseable {
    public enum Kind { RESERVATION, CREDIT }
    public enum Status { PENDING, CONFIRMED, CANCELLED }

    public static final class BusyException extends RejectedExecutionException {
        private static final long serialVersionUID = 1L;

        private BusyException() {
            super("Casino journal queue is full");
        }
    }

    public record Operation(long id, UUID round, UUID request, UUID player, BigInteger amount, Kind kind, Status status) {
        public Operation {
            Objects.requireNonNull(round);
            Objects.requireNonNull(player);
            Objects.requireNonNull(amount);
            Objects.requireNonNull(kind);
            Objects.requireNonNull(status);
        }

        private Operation withStatus(Status value) {
            return new Operation(id, round, request, player, amount, kind, value);
        }
    }

    public record Account(long confirmedOperation, List<Operation> pending) {
        public Account {
            pending = List.copyOf(pending);
        }
    }

    public record Snapshot(Map<UUID, Account> accounts, Set<UUID> closedRounds) {
        public Snapshot {
            accounts = Map.copyOf(accounts);
            closedRounds = Set.copyOf(closedRounds);
        }

        public boolean roundClosed(UUID round) {
            return closedRounds.contains(round);
        }
    }

    public record Diagnostics(
            UUID identity,
            int totalRounds,
            int openRounds,
            int committedRounds,
            int refundedRounds,
            int pendingOperations,
            int playersWithPending,
            int trackedPlayers,
            String lastFailure
    ) {}

    public record CompactionResult(
            boolean compacted,
            String reason,
            long bytesBefore,
            long bytesAfter
    ) {}

    private enum Event { RESERVE, CONFIRM, CANCEL, RESULT, REFUND, CHECKPOINT }
    private enum RoundStatus { OPEN, COMMITTED, REFUNDED }

    private record CheckpointData(
            long nextOperation,
            int committedRoundCount,
            int refundedRoundCount,
            Map<UUID, Long> confirmedByPlayer,
            Map<UUID, PlayerStatistics> statisticsByPlayer,
            Set<UUID> committedRounds,
            Set<UUID> refundedRounds
    ) {}

    private record Entry(Event event, UUID round, UUID request, UUID player, BigInteger amount,
                         long operation, String outcome, Map<UUID, BigInteger> payouts,
                         CheckpointData checkpoint) {
        private static Entry reservation(UUID round, UUID request, UUID player, BigInteger amount) {
            return new Entry(Event.RESERVE, round, request, player, amount, 0, null, null, null);
        }

        private static Entry operation(Event event, long operation) {
            return new Entry(event, null, null, null, null, operation, null, null, null);
        }

        private static Entry result(UUID round, String outcome, Map<UUID, BigInteger> payouts) {
            return new Entry(Event.RESULT, round, null, null, null, 0, outcome, payouts, null);
        }

        private static Entry refund(UUID round) {
            return new Entry(Event.REFUND, round, null, null, null, 0, null, null, null);
        }

        private static Entry checkpoint(CheckpointData data) {
            return new Entry(Event.CHECKPOINT, null, null, null, null, 0, null, null, data);
        }
    }

    private static final class Round {
        private Map<UUID, BigInteger> reservations = new TreeMap<>();
        private int pendingReservations;
        private RoundStatus status = RoundStatus.OPEN;
        private byte[] resultFingerprint;
    }

    @FunctionalInterface
    private interface JournalAction<T> {
        T run() throws IOException;
    }

    private static final Gson GSON = new Gson();
    private static final long MAGIC = 0x43524F59414C4531L;
    private static final int HEADER_SIZE = 3 * Long.BYTES;
    private static final int FRAME_HEADER_SIZE = 2 * Integer.BYTES;
    private static final int MAX_FRAME_SIZE = 2 * 1024 * 1024;
    private static final int MAX_OUTCOME_LENGTH = 256 * 1024;
    private static final int MAX_PAYOUT_RECIPIENTS = 64;
    private static final int MAX_AMOUNT_BITS = 8192;
    private static final int MAX_ACTIONS = 1024;
    private static final int RESERVED_SETTLEMENT_ACTIONS = 128;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(task ->
        Thread.ofPlatform().name("Cobble Royale journal").unstarted(task));
    private final Semaphore actionSlots = new Semaphore(MAX_ACTIONS);
    private final Semaphore routineSlots = new Semaphore(MAX_ACTIONS - RESERVED_SETTLEMENT_ACTIONS);
    private final CompletableFuture<Void> termination = new CompletableFuture<>();
    private final Map<UUID, Round> rounds = new HashMap<>();
    private final Map<Long, Operation> operations = new HashMap<>();
    private final Map<UUID, Long> requests = new HashMap<>();
    private final Map<UUID, LinkedHashMap<Long, Operation>> pendingByPlayer = new HashMap<>();
    private final Map<UUID, Long> confirmedByPlayer = new HashMap<>();
    private final Map<UUID, PlayerStatistics> statisticsByPlayer = new HashMap<>();
    private final AtomicInteger pendingOperationCount = new AtomicInteger();
    private int openRoundCount;
    private int committedRoundCount;
    private int refundedRoundCount;
    private Path journalPath;
    private FileChannel ownershipChannel;
    private FileChannel channel;
    private boolean closing;
    private UUID identity;
    private long nextOperation = 1;
    private IOException failure;

    private CasinoJournal() {}

    public static CompletableFuture<CasinoJournal> open(Path path) {
        CasinoJournal journal = new CasinoJournal();
        return journal.submit(() -> {
            journal.openFile(path);
            List<UUID> interrupted = journal.rounds.entrySet().stream()
                .filter(entry -> entry.getValue().status == RoundStatus.OPEN).map(Map.Entry::getKey).toList();
            for (UUID round : interrupted) {
                journal.append(Entry.refund(round));
            }
            return journal;
        }).exceptionallyCompose(error -> journal.closeAsync().handle((ignored, closeError) -> {
            if (closeError != null) {
                error.addSuppressed(closeError);
            }
            throw new CompletionException(error);
        }));
    }

    public UUID identity() {
        return identity;
    }

    /** Wait-free check used by the server tick loop to skip idle journal polling. */
    public boolean hasPendingOperations() {
        return pendingOperationCount.get() > 0;
    }

    public CompletableFuture<Diagnostics> diagnostics() {
        return submit(() -> new Diagnostics(
                identity,
                rounds.size(),
                openRoundCount,
                committedRoundCount,
                refundedRoundCount,
                pendingOperationCount.get(),
                pendingByPlayer.size(),
                statisticsByPlayer.size(),
                failure == null ? null : failure.getMessage()
        ), false, true);
    }

    public int admittedActions() {
        return MAX_ACTIONS - actionSlots.availablePermits();
    }

    public CompletableFuture<Operation> prepareReservation(UUID round, UUID request, UUID player, BigInteger amount) {
        Objects.requireNonNull(round);
        Objects.requireNonNull(request);
        Objects.requireNonNull(player);
        requirePositive(amount);
        return submit(() -> {
            Long prior = requests.get(request);
            if (prior != null) {
                Operation operation = operations.get(prior);
                if (!operation.round().equals(round) || !operation.player().equals(player) || !operation.amount().equals(amount)) {
                    throw new IllegalArgumentException("Reservation ID was reused with different parameters");
                }
                return operation;
            }
            append(Entry.reservation(round, request, player, amount));
            return operations.get(requests.get(request));
        });
    }

    public CompletableFuture<Void> commitResult(UUID round, String outcome, Map<UUID, BigInteger> payouts) {
        Objects.requireNonNull(round);
        validateResultSize(outcome, payouts);
        Map<UUID, BigInteger> positivePayouts = new HashMap<>(payouts);
        positivePayouts.values().removeIf(BigInteger.ZERO::equals);
        Map<UUID, BigInteger> immutablePayouts = Map.copyOf(positivePayouts);
        immutablePayouts.values().forEach(CasinoJournal::requirePositive);
        return submit(() -> {
            Round prior = rounds.get(round);
            if (prior != null && prior.status == RoundStatus.COMMITTED
                && Arrays.equals(prior.resultFingerprint, fingerprint(outcome, immutablePayouts))) {
                return null;
            }
            append(Entry.result(round, outcome, immutablePayouts));
            return null;
        }, true);
    }

    public CompletableFuture<Void> refund(UUID round) {
        Objects.requireNonNull(round);
        return submit(() -> {
            Round prior = rounds.get(round);
            if (prior == null || prior.status != RoundStatus.REFUNDED) {
                append(Entry.refund(round));
            }
            return null;
        }, true);
    }

    public CompletableFuture<Void> confirm(long operation) {
        return finishOperation(Event.CONFIRM, operation, Status.CONFIRMED);
    }

    public CompletableFuture<Void> cancelReservation(long operation) {
        return finishOperation(Event.CANCEL, operation, Status.CANCELLED);
    }

    private CompletableFuture<Void> finishOperation(Event event, long id, Status status) {
        return submit(() -> {
            Operation operation = operations.get(id);
            if (operation == null || operation.status() != status) {
                append(Entry.operation(event, id));
            }
            return null;
        }, true);
    }

    public CompletableFuture<Snapshot> snapshot(List<UUID> players) {
        return snapshot(players, false);
    }

    public CompletableFuture<Snapshot> nextOperations(List<UUID> players) {
        return snapshot(players, true);
    }

    private CompletableFuture<Snapshot> snapshot(List<UUID> players, boolean firstOnly) {
        List<UUID> requestedPlayers = List.copyOf(players);
        return submit(() -> {
            Map<UUID, Account> accounts = new HashMap<>();
            Set<UUID> closed = new HashSet<>();
            for (UUID player : requestedPlayers) {
                LinkedHashMap<Long, Operation> entries = pendingByPlayer.get(player);
                List<Operation> pending = List.of();
                if (entries != null) {
                    pending = firstOnly ? List.of(entries.firstEntry().getValue()) : new ArrayList<>(entries.values());
                }
                for (Operation operation : pending) {
                    if (rounds.get(operation.round()).status != RoundStatus.OPEN) {
                        closed.add(operation.round());
                    }
                }
                accounts.put(player, new Account(confirmedByPlayer.getOrDefault(player, 0L), pending));
            }
            return new Snapshot(accounts, closed);
        });
    }

    public CompletableFuture<PlayerStatistics> statistics(UUID player) {
        Objects.requireNonNull(player);
        return submit(() -> statisticsByPlayer.getOrDefault(player, PlayerStatistics.EMPTY));
    }

    /**
     * Crash-safe atomic journal compaction.
     * Refuses unconditionally if ANY open round or pending operation exists so no uncommitted or
     * unconfirmed player funds can ever be dropped. Preserves journal {@code identity}, monotonic
     * {@code nextOperation}, per-player {@code confirmedByPlayer} watermarks, {@code statisticsByPlayer},
     * and closed round idempotency sets in a single fsynced CRC32C-verified {@code CHECKPOINT} frame.
     */
    public CompletableFuture<CompactionResult> compactIfSafe() {
        return submit(() -> {
            if (openRoundCount > 0 || pendingOperationCount.get() > 0 || !pendingByPlayer.isEmpty()) {
                long size = channel.size();
                return new CompactionResult(false,
                        "Cannot compact while open rounds (" + openRoundCount
                                + ") or pending operations (" + pendingOperationCount.get() + ") exist",
                        size, size);
            }
            long bytesBefore = channel.size();
            Set<UUID> committedIds = new HashSet<>();
            Set<UUID> refundedIds = new HashSet<>();
            for (Map.Entry<UUID, Round> e : rounds.entrySet()) {
                if (e.getValue().status == RoundStatus.COMMITTED) {
                    committedIds.add(e.getKey());
                } else if (e.getValue().status == RoundStatus.REFUNDED) {
                    refundedIds.add(e.getKey());
                }
            }
            CheckpointData data = new CheckpointData(
                    nextOperation,
                    committedRoundCount,
                    refundedRoundCount,
                    new LinkedHashMap<>(confirmedByPlayer),
                    new LinkedHashMap<>(statisticsByPlayer),
                    committedIds,
                    refundedIds
            );
            byte[] content = GSON.toJson(Entry.checkpoint(data)).getBytes(StandardCharsets.UTF_8);
            if (content.length > MAX_FRAME_SIZE) {
                return new CompactionResult(false,
                        "Checkpoint frame exceeds MAX_FRAME_SIZE (" + content.length + " bytes); skipping compaction",
                        bytesBefore, bytesBefore);
            }
            Path directory = journalPath.toAbsolutePath().getParent();
            Path tempPath = directory.resolve(journalPath.getFileName().toString() + ".compact.tmp");
            Files.deleteIfExists(tempPath);
            FileChannel replacement = FileChannel.open(tempPath,
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, StandardOpenOption.READ);
            try {
                if (replacement.tryLock() == null) {
                    throw new IOException("Could not lock the casino journal replacement");
                }
                ByteBuffer header = ByteBuffer.allocate(HEADER_SIZE);
                header.putLong(MAGIC)
                        .putLong(identity.getMostSignificantBits())
                        .putLong(identity.getLeastSignificantBits())
                        .flip();
                writeFullyTo(replacement, header);
                ByteBuffer frame = ByteBuffer.allocate(FRAME_HEADER_SIZE);
                frame.putInt(content.length).putInt(checksum(content)).flip();
                writeFullyTo(replacement, frame);
                writeFullyTo(replacement, ByteBuffer.wrap(content));
                replacement.force(true);
                long bytesAfter = replacement.size();
                try {
                    // Readers of either inode must wait until the active journal owns the new file.
                    Files.move(tempPath, journalPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    return new CompactionResult(false, "Filesystem does not support atomic journal replacement",
                            bytesBefore, bytesBefore);
                }
                FileChannel previous = channel;
                channel = replacement;
                replacement = null;
                previous.close();
                forceDirectory(directory);
                return new CompactionResult(true, "Compacted journal safely", bytesBefore, bytesAfter);
            } finally {
                if (replacement != null) {
                    replacement.close();
                    Files.deleteIfExists(tempPath);
                }
            }
        }, true);
    }

    private <T> CompletableFuture<T> submit(JournalAction<T> action) {
        return submit(action, false);
    }

    private <T> CompletableFuture<T> submit(JournalAction<T> action, boolean settlement) {
        return submit(action, settlement, false);
    }

    private synchronized <T> CompletableFuture<T> submit(JournalAction<T> action, boolean settlement, boolean diagnostic) {
        if (closing) {
            return CompletableFuture.failedFuture(new IllegalStateException("Casino journal is closing"));
        }
        if (!settlement && !routineSlots.tryAcquire()) {
            return CompletableFuture.failedFuture(new BusyException());
        }
        if (!actionSlots.tryAcquire()) {
            if (!settlement) {
                routineSlots.release();
            }
            return CompletableFuture.failedFuture(new BusyException());
        }
        CompletableFuture<T> future = new CompletableFuture<>();
        try {
            worker.execute(() -> {
                T result = null;
                Throwable cause = null;
                try {
                    if (failure != null && !diagnostic) {
                        throw failure;
                    }
                    result = action.run();
                } catch (IOException error) {
                    failure = error;
                    cause = error;
                } catch (RuntimeException error) {
                    cause = error;
                } finally {
                    releaseSlot(settlement);
                }
                if (cause == null) {
                    future.complete(result);
                } else {
                    future.completeExceptionally(cause);
                }
            });
        } catch (RejectedExecutionException error) {
            releaseSlot(settlement);
            future.completeExceptionally(error);
        }
        return future;
    }

    private void releaseSlot(boolean settlement) {
        actionSlots.release();
        if (!settlement) {
            routineSlots.release();
        }
    }

    private void openFile(Path path) throws IOException {
        this.journalPath = path.toAbsolutePath();
        Path directory = journalPath.getParent();
        boolean createDirectory = !Files.exists(directory);
        Files.createDirectories(directory);
        if (createDirectory) {
            forceDirectory(directory.getParent());
        }
        // Acquire ownership before opening a path whose inode can change during compaction.
        Path lockPath = directory.resolve(journalPath.getFileName() + ".lock");
        ownershipChannel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        if (ownershipChannel.tryLock() == null) {
            throw new IOException("Casino journal is already open");
        }
        boolean created = false;
        try {
            channel = FileChannel.open(journalPath, StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.READ, StandardOpenOption.WRITE);
            created = true;
        } catch (FileAlreadyExistsException existing) {
            channel = FileChannel.open(journalPath, StandardOpenOption.READ, StandardOpenOption.WRITE);
        }
        // Keep the data-file lock for older releases using the same world.
        FileLock lock = channel.tryLock();
        if (lock == null) {
            throw new IOException("Casino journal is already open");
        }
        Files.deleteIfExists(directory.resolve(journalPath.getFileName().toString() + ".compact.tmp"));
        if (created) {
            identity = UUID.randomUUID();
            ByteBuffer header = ByteBuffer.allocate(HEADER_SIZE);
            header.putLong(MAGIC).putLong(identity.getMostSignificantBits()).putLong(identity.getLeastSignificantBits()).flip();
            writeFully(header);
            channel.force(true);
            forceDirectory(directory);
            return;
        }

        if (channel.size() < HEADER_SIZE) {
            throw new IOException("Existing casino journal has an incomplete header");
        }

        ByteBuffer header = ByteBuffer.allocate(HEADER_SIZE);
        readFully(header);
        if (header.getLong() != MAGIC) {
            throw new IOException("Invalid casino journal header");
        }
        identity = new UUID(header.getLong(), header.getLong());
        while (channel.position() < channel.size()) {
            long start = channel.position();
            if (channel.size() - start < FRAME_HEADER_SIZE) {
                truncateTail(start);
                break;
            }
            ByteBuffer frame = ByteBuffer.allocate(FRAME_HEADER_SIZE);
            readFully(frame);
            int length = frame.getInt();
            int checksum = frame.getInt();
            if (length <= 0 || length > MAX_FRAME_SIZE) {
                throw new IOException("Invalid casino journal frame length at " + start);
            }
            if (channel.size() - channel.position() < length) {
                truncateTail(start);
                break;
            }
            byte[] content = new byte[length];
            readFully(ByteBuffer.wrap(content));
            if (checksum != checksum(content)) {
                throw new IOException("Invalid casino journal checksum at " + start);
            }
            try {
                Entry entry = GSON.fromJson(new String(content, StandardCharsets.UTF_8), Entry.class);
                validate(entry);
                apply(entry);
            } catch (RuntimeException error) {
                throw new IOException("Invalid casino journal event at " + start, error);
            }
        }
    }

    private static void forceDirectory(Path directory) throws IOException {
        try (FileChannel directoryChannel = FileChannel.open(directory, StandardOpenOption.READ)) {
            directoryChannel.force(true);
        }
    }

    private void truncateTail(long start) throws IOException {
        channel.truncate(start);
        channel.force(true);
    }

    private void append(Entry entry) throws IOException {
        validate(entry);
        byte[] content = GSON.toJson(entry).getBytes(StandardCharsets.UTF_8);
        if (content.length > MAX_FRAME_SIZE) {
            throw new IllegalArgumentException("Casino journal event is too large");
        }
        ByteBuffer frame = ByteBuffer.allocate(FRAME_HEADER_SIZE + content.length);
        frame.putInt(content.length).putInt(checksum(content)).put(content).flip();
        writeFully(frame);
        channel.force(true);
        apply(entry);
    }

    private void readFully(ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) == -1) {
                throw new EOFException("Unexpected end of casino journal");
            }
        }
        buffer.flip();
    }

    private void writeFully(ByteBuffer buffer) throws IOException {
        writeFullyTo(channel, buffer);
    }

    private static void writeFullyTo(FileChannel target, ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) {
            target.write(buffer);
        }
    }

    private static int checksum(byte[] content) {
        CRC32C checksum = new CRC32C();
        checksum.update(content);
        return (int) checksum.getValue();
    }

    private void validate(Entry entry) {
        if (entry == null || entry.event() == null) {
            throw new JsonParseException("Missing casino journal event");
        }
        switch (entry.event()) {
            case RESERVE -> {
                Objects.requireNonNull(entry.round());
                Objects.requireNonNull(entry.player());
                Objects.requireNonNull(entry.request());
                requirePositive(entry.amount());
                requireOpen(entry.round());
                if (requests.containsKey(entry.request())) {
                    throw new IllegalStateException("Duplicate reservation ID");
                }
            }
            case CONFIRM, CANCEL -> {
                Operation operation = operations.get(entry.operation());
                if (operation == null || operation.status() != Status.PENDING) {
                    throw new IllegalStateException("Missing pending casino operation");
                }
                if (operation.id() != pendingByPlayer.get(operation.player()).firstEntry().getKey()) {
                    throw new IllegalStateException("Casino operations must apply in order per player");
                }
                if (entry.event() == Event.CANCEL && operation.kind() != Kind.RESERVATION) {
                    throw new IllegalStateException("An authorized credit cannot be cancelled");
                }
            }
            case RESULT -> {
                Objects.requireNonNull(entry.round());
                validateResultSize(entry.outcome(), entry.payouts());
                Round round = requireOpen(entry.round());
                if (round == null || round.pendingReservations != 0 || round.reservations.isEmpty()) {
                    throw new IllegalStateException("A result requires confirmed stakes and no pending reservation");
                }
                for (Map.Entry<UUID, BigInteger> payout : entry.payouts().entrySet()) {
                    requirePositive(payout.getValue());
                    if (!round.reservations.containsKey(payout.getKey())) {
                        throw new IllegalArgumentException("Payout recipient did not stake CobbleDollars in this round");
                    }
                }
            }
            case REFUND -> {
                Objects.requireNonNull(entry.round());
                requireOpen(entry.round());
            }
            case CHECKPOINT -> {
                CheckpointData cp = entry.checkpoint();
                if (cp == null || cp.nextOperation() < 1L || cp.committedRoundCount() < 0
                        || cp.refundedRoundCount() < 0 || cp.confirmedByPlayer() == null
                        || cp.statisticsByPlayer() == null) {
                    throw new IllegalStateException("Malformed casino journal checkpoint frame");
                }
                for (Map.Entry<UUID, Long> confirmed : cp.confirmedByPlayer().entrySet()) {
                    if (confirmed.getKey() == null || confirmed.getValue() == null
                            || confirmed.getValue() < 0L || confirmed.getValue() >= cp.nextOperation()) {
                        throw new IllegalStateException("Malformed player watermark in casino journal checkpoint");
                    }
                }
                for (Map.Entry<UUID, PlayerStatistics> statEntry : cp.statisticsByPlayer().entrySet()) {
                    PlayerStatistics stats = statEntry.getValue();
                    if (statEntry.getKey() == null || stats == null || stats.rounds() < 0L
                            || stats.wagered() == null || stats.wagered().signum() < 0
                            || stats.paid() == null || stats.paid().signum() < 0) {
                        throw new IllegalStateException("Malformed player statistics in casino journal checkpoint");
                    }
                }
                if (cp.committedRounds() != null && cp.committedRounds().contains(null)) {
                    throw new IllegalStateException("Null committed round in casino journal checkpoint");
                }
                if (cp.refundedRounds() != null && cp.refundedRounds().contains(null)) {
                    throw new IllegalStateException("Null refunded round in casino journal checkpoint");
                }
                if (cp.committedRounds() != null && cp.refundedRounds() != null) {
                    for (UUID rid : cp.committedRounds()) {
                        if (cp.refundedRounds().contains(rid)) {
                            throw new IllegalStateException("Round cannot be both committed and refunded in checkpoint");
                        }
                    }
                }
            }
        }
    }

    private Round requireOpen(UUID id) {
        Round round = rounds.get(id);
        if (round != null && round.status != RoundStatus.OPEN) {
            throw new IllegalStateException("Casino round has already closed");
        }
        return round;
    }

    private void apply(Entry entry) {
        switch (entry.event()) {
            case RESERVE -> {
                Round round = rounds.get(entry.round());
                if (round == null) {
                    round = new Round();
                    rounds.put(entry.round(), round);
                    openRoundCount++;
                }
                round.pendingReservations++;
                Operation operation = addOperation(entry.round(), entry.request(), entry.player(), entry.amount(), Kind.RESERVATION);
                requests.put(entry.request(), operation.id());
            }
            case CONFIRM, CANCEL -> {
                Operation operation = operations.get(entry.operation());
                boolean confirm = entry.event() == Event.CONFIRM;
                operations.put(operation.id(), operation.withStatus(confirm ? Status.CONFIRMED : Status.CANCELLED));
                LinkedHashMap<Long, Operation> pending = pendingByPlayer.get(operation.player());
                pending.remove(operation.id());
                pendingOperationCount.decrementAndGet();
                if (pending.isEmpty()) {
                    pendingByPlayer.remove(operation.player());
                }
                if (confirm) {
                    confirmedByPlayer.put(operation.player(), operation.id());
                }
                if (operation.kind() == Kind.RESERVATION) {
                    finishReservation(operation, confirm);
                }
            }
            case RESULT -> {
                Round round = rounds.get(entry.round());
                if (round.status == RoundStatus.OPEN) {
                    openRoundCount--;
                }
                round.status = RoundStatus.COMMITTED;
                committedRoundCount++;
                round.resultFingerprint = fingerprint(entry.outcome(), entry.payouts());
                round.reservations.forEach((player, stake) -> {
                    PlayerStatistics previous = statisticsByPlayer.getOrDefault(player, PlayerStatistics.EMPTY);
                    BigInteger gross = entry.payouts().getOrDefault(player, BigInteger.ZERO);
                    statisticsByPlayer.put(player, previous.addResult(stake, gross));
                });
                new TreeMap<>(entry.payouts()).forEach((player, amount) ->
                    addOperation(entry.round(), null, player, amount, Kind.CREDIT));
                round.reservations = Map.of();
            }
            case REFUND -> {
                Round round = rounds.get(entry.round());
                if (round == null) {
                    round = new Round();
                    rounds.put(entry.round(), round);
                } else if (round.status == RoundStatus.OPEN) {
                    openRoundCount--;
                }
                round.status = RoundStatus.REFUNDED;
                refundedRoundCount++;
                round.reservations.forEach((player, amount) ->
                    addOperation(entry.round(), null, player, amount, Kind.CREDIT));
                round.reservations = Map.of();
            }
            case CHECKPOINT -> {
                CheckpointData cp = entry.checkpoint();
                nextOperation = Math.max(nextOperation, cp.nextOperation());
                committedRoundCount = Math.max(committedRoundCount, cp.committedRoundCount());
                refundedRoundCount = Math.max(refundedRoundCount, cp.refundedRoundCount());
                confirmedByPlayer.putAll(cp.confirmedByPlayer());
                statisticsByPlayer.putAll(cp.statisticsByPlayer());
                if (cp.committedRounds() != null) {
                    for (UUID rid : cp.committedRounds()) {
                        Round r = new Round();
                        r.status = RoundStatus.COMMITTED;
                        r.reservations = Map.of();
                        rounds.put(rid, r);
                    }
                }
                if (cp.refundedRounds() != null) {
                    for (UUID rid : cp.refundedRounds()) {
                        Round r = new Round();
                        r.status = RoundStatus.REFUNDED;
                        r.reservations = Map.of();
                        rounds.put(rid, r);
                    }
                }
            }
        }
    }

    private void finishReservation(Operation operation, boolean confirm) {
        Round round = rounds.get(operation.round());
        round.pendingReservations--;
        if (confirm) {
            if (round.status == RoundStatus.REFUNDED) {
                addOperation(operation.round(), null, operation.player(), operation.amount(), Kind.CREDIT);
            } else {
                round.reservations.merge(operation.player(), operation.amount(), BigInteger::add);
            }
        }
    }

    private Operation addOperation(UUID round, UUID request, UUID player, BigInteger amount, Kind kind) {
        Operation operation = new Operation(nextOperation++, round, request, player, amount, kind, Status.PENDING);
        operations.put(operation.id(), operation);
        pendingByPlayer.computeIfAbsent(player, ignored -> new LinkedHashMap<>()).put(operation.id(), operation);
        pendingOperationCount.incrementAndGet();
        return operation;
    }

    private static void requirePositive(BigInteger amount) {
        if (amount == null || amount.signum() <= 0 || amount.bitLength() > MAX_AMOUNT_BITS) {
            throw new IllegalArgumentException("Unsupported positive casino amount");
        }
    }

    private static void validateResultSize(String outcome, Map<UUID, BigInteger> payouts) {
        if (outcome == null || outcome.length() > MAX_OUTCOME_LENGTH || outcome.isBlank()
            || !StandardCharsets.UTF_8.newEncoder().canEncode(outcome)) {
            throw new IllegalArgumentException("Unsupported casino round outcome");
        }
        if (payouts == null || payouts.size() > MAX_PAYOUT_RECIPIENTS) {
            throw new IllegalArgumentException("Too many casino payout recipients");
        }
    }

    private static byte[] fingerprint(String outcome, Map<UUID, BigInteger> payouts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(GSON.toJson(outcome).getBytes(StandardCharsets.UTF_8));
            return digest.digest(GSON.toJson(new TreeMap<>(payouts)).getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable on this JVM", error);
        }
    }

    @Override
    public void close() {
        closeAsync();
    }

    public synchronized CompletableFuture<Void> closeAsync() {
        if (!closing) {
            closing = true;
            worker.execute(() -> {
                try (FileChannel ownership = ownershipChannel; FileChannel data = channel) {
                    // Release the stable lock after the active data descriptor.
                } catch (IOException error) {
                    termination.completeExceptionally(error);
                    return;
                }
                termination.complete(null);
            });
            worker.shutdown();
        }
        return termination;
    }
}
