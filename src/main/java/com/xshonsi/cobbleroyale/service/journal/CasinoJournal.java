package com.xshonsi.cobbleroyale.service.journal;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import java.io.DataInputStream;
import java.io.DataOutputStream;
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
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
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

/** The journal's single worker owns both the file and the replayed index. */
public final class CasinoJournal implements AutoCloseable {
    public enum Kind { RESERVATION, CREDIT }
    public enum Status { PENDING, CONFIRMED, CANCELLED }
    public enum MerchantPayment { ABSENT, OPEN, REFUNDED, PAID, CONFLICT }
    public static final String MERCHANT_ITEM_RESULT_PREFIX = "MERCHANT_ITEM_V2:";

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

    }

    private static final class Round {
        private Map<UUID, BigInteger> reservations;
        private int pendingReservations;
        private RoundStatus status;
        private byte[] resultFingerprint;

        private Round(RoundStatus status) {
            this.status = status;
            reservations = status == RoundStatus.OPEN ? new TreeMap<>() : Map.of();
        }
    }

    enum IoStage {
        BEFORE_APPEND, DURING_APPEND, BEFORE_APPEND_FORCE, AFTER_APPEND_FORCE,
        AFTER_CHECKPOINT_FORCE, BEFORE_REPLACE, AFTER_REPLACE, AFTER_DIRECTORY_FORCE
    }

    @FunctionalInterface
    interface IoProbe {
        IoProbe NONE = stage -> {};
        void at(IoStage stage) throws IOException;
    }

    @FunctionalInterface
    private interface JournalAction<T> {
        T run() throws IOException;
    }

    private enum WorkKind { MUTATION, BARRIER, DIAGNOSTIC }

    private static final class Work<T> {
        private final JournalAction<T> action;
        private final WorkKind kind;
        private final boolean settlement;
        private final CompletableFuture<T> future = new CompletableFuture<>();
        private T result;
        private RuntimeException rejected;

        private Work(JournalAction<T> action, WorkKind kind, boolean settlement) {
            this.action = action;
            this.kind = kind;
            this.settlement = settlement;
        }

        private void run() throws IOException {
            try {
                result = action.run();
            } catch (RuntimeException invalid) {
                rejected = invalid;
            }
        }

        private void complete(IOException storageFailure) {
            if (storageFailure != null) {
                future.completeExceptionally(storageFailure);
            } else if (rejected != null) {
                future.completeExceptionally(rejected);
            } else {
                future.complete(result);
            }
        }
    }

    private static final Gson GSON = new Gson();
    private static final long LEGACY_MAGIC = 0x43524F59414C4531L;
    private static final long SEGMENTED_MAGIC = 0x43524F59414C4532L;
    private static final int HEADER_SIZE = 3 * Long.BYTES;
    private static final int RESULT_FINGERPRINT_BYTES = 32;
    private static final int MAX_AMOUNT_BITS = 8192;
    // An aggregate can sum up to Long.MAX_VALUE individual amounts, plus the sign bit.
    private static final int MAX_AGGREGATE_BYTES = (MAX_AMOUNT_BITS + Long.SIZE) / Byte.SIZE;
    private static final int REFUNDED = 1;
    private static final int COMMITTED_WITHOUT_FINGERPRINT = 2;
    private static final int COMMITTED_WITH_FINGERPRINT = 3;
    private static final int CONFIRMED_RESERVATION = 1;
    private static final int CANCELLED_RESERVATION = 2;
    private static final int CONFIRMED_CREDIT = 3;
    private static final int MAX_OUTCOME_LENGTH = 256 * 1024;
    private static final int MAX_PAYOUT_RECIPIENTS = 64;
    private static final int MAX_ACTIONS = 1024;
    private static final int RESERVED_SETTLEMENT_ACTIONS = 128;
    private static final int MAX_COMMIT_GROUP = 32;

    private final IoProbe probe;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task ->
        Thread.ofPlatform().name("Casinomon Royale journal").unstarted(task));
    private final ArrayDeque<Work<?>> queue = new ArrayDeque<>();
    private boolean draining;
    private boolean grouping;
    private boolean unforcedAppends;
    private final Semaphore actionSlots = new Semaphore(MAX_ACTIONS);
    private final Semaphore routineSlots = new Semaphore(MAX_ACTIONS - RESERVED_SETTLEMENT_ACTIONS);
    private final CompletableFuture<Void> termination = new CompletableFuture<>();
    private final Map<UUID, Round> rounds = new HashMap<>();
    private final Map<Long, Operation> operations = new HashMap<>();
    private final Map<UUID, Long> requests = new HashMap<>();
    private final Map<UUID, LinkedHashMap<Long, Operation>> pendingByPlayer = new HashMap<>();
    private final Map<UUID, Long> confirmedByPlayer = new HashMap<>();
    private final Map<UUID, PlayerStatistics> statisticsByPlayer = new HashMap<>();
    private int pendingOperationCount;
    private volatile int durablePendingOperationCount;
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
    private Diagnostics failureDiagnostics;

    private CasinoJournal(IoProbe probe) {
        this.probe = probe;
    }

    public static CompletableFuture<CasinoJournal> open(Path path) {
        return open(path, IoProbe.NONE);
    }

    static CompletableFuture<CasinoJournal> open(Path path, IoProbe probe) {
        CasinoJournal journal = new CasinoJournal(probe);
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
        return durablePendingOperationCount > 0;
    }

    public CompletableFuture<Diagnostics> diagnostics() {
        return submit(() -> failureDiagnostics != null ? failureDiagnostics : new Diagnostics(
                identity,
                rounds.size(),
                openRoundCount,
                committedRoundCount,
                refundedRoundCount,
                durablePendingOperationCount,
                pendingByPlayer.size(),
                statisticsByPlayer.size(),
                failure == null ? null : failure.getMessage()
        ), false, WorkKind.DIAGNOSTIC);
    }

    public int admittedActions() {
        return MAX_ACTIONS - actionSlots.availablePermits();
    }

    public CompletableFuture<Operation> prepareReservation(UUID round, UUID request, UUID player, BigInteger amount) {
        Objects.requireNonNull(round);
        Objects.requireNonNull(request);
        Objects.requireNonNull(player);
        requirePositive(amount);
        return submitMutation(() -> {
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
        }, false);
    }

    public CompletableFuture<Void> commitResult(UUID round, String outcome, Map<UUID, BigInteger> payouts) {
        Objects.requireNonNull(round);
        validateResultSize(outcome, payouts);
        Map<UUID, BigInteger> positivePayouts = new HashMap<>(payouts);
        positivePayouts.values().removeIf(BigInteger.ZERO::equals);
        Map<UUID, BigInteger> immutablePayouts = Map.copyOf(positivePayouts);
        immutablePayouts.values().forEach(CasinoJournal::requirePositive);
        return submitMutation(() -> {
            Round prior = rounds.get(round);
            if (prior != null && prior.status == RoundStatus.COMMITTED
                && Arrays.equals(prior.resultFingerprint, fingerprint(outcome, immutablePayouts))) {
                return null;
            }
            append(Entry.result(round, outcome, immutablePayouts));
            return null;
        }, true);
    }

    /** Reads durable evidence for this exact merchant intent, including after journal compaction. */
    public CompletableFuture<MerchantPayment> merchantPayment(UUID roundId, UUID request, UUID player,
                                                               BigInteger amount, String outcome) {
        return submit(() -> {
            Round round = rounds.get(roundId);
            Long operationId = requests.get(request);
            if (round == null && operationId == null) {
                return MerchantPayment.ABSENT;
            }
            Operation operation = operationId == null ? null : operations.get(operationId);
            if (round == null || operation == null || !operation.round().equals(roundId)
                    || !operation.player().equals(player) || !operation.amount().equals(amount)) {
                return MerchantPayment.CONFLICT;
            }
            return switch (round.status) {
                case OPEN -> MerchantPayment.OPEN;
                case REFUNDED -> MerchantPayment.REFUNDED;
                case COMMITTED -> operation.status() == Status.CONFIRMED && outcome.startsWith(MERCHANT_ITEM_RESULT_PREFIX)
                        && Arrays.equals(round.resultFingerprint, fingerprint(outcome, Map.of()))
                        ? MerchantPayment.PAID : MerchantPayment.CONFLICT;
            };
        });
    }

    public CompletableFuture<Void> refund(UUID round) {
        Objects.requireNonNull(round);
        return submitMutation(() -> {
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
        return submitMutation(() -> {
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

    /** Replaces a quiescent journal with a durable, segmented checkpoint. */
    public CompletableFuture<CompactionResult> compactIfSafe() {
        return submit(() -> {
            long bytesBefore = channel.size();
            if (openRoundCount > 0 || durablePendingOperationCount > 0 || !pendingByPlayer.isEmpty()) {
                return new CompactionResult(false,
                        "Cannot compact while open rounds (" + openRoundCount
                                + ") or pending operations (" + durablePendingOperationCount + ") exist",
                        bytesBefore, bytesBefore);
            }
            Path directory = journalPath.getParent();
            Path tempPath = compactionPath();
            Files.deleteIfExists(tempPath);
            FileChannel replacement = FileChannel.open(tempPath,
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, StandardOpenOption.READ);
            try {
                if (replacement.tryLock() == null) {
                    throw new IOException("Could not lock the casino journal replacement");
                }
                writeSegmentedCheckpoint(replacement);
                replacement.force(true);
                probe.at(IoStage.AFTER_CHECKPOINT_FORCE);
                long bytesAfter = replacement.size();
                try {
                    // Readers of either inode must wait until the active journal owns the new file.
                    probe.at(IoStage.BEFORE_REPLACE);
                    Files.move(tempPath, journalPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    replacement.close();
                    replacement = null;
                    Files.deleteIfExists(tempPath);
                    return new CompactionResult(false, "Filesystem does not support atomic journal replacement",
                            bytesBefore, bytesBefore);
                }
                FileChannel previous = channel;
                channel = replacement;
                replacement = null;
                previous.close();
                probe.at(IoStage.AFTER_REPLACE);
                forceDirectory(directory);
                probe.at(IoStage.AFTER_DIRECTORY_FORCE);
                return new CompactionResult(true, "Compacted journal safely", bytesBefore, bytesAfter);
            } finally {
                if (replacement != null) {
                    replacement.close();
                }
            }
        }, true);
    }

    private <T> CompletableFuture<T> submit(JournalAction<T> action) {
        return submit(action, false, WorkKind.BARRIER);
    }

    private <T> CompletableFuture<T> submit(JournalAction<T> action, boolean settlement) {
        return submit(action, settlement, WorkKind.BARRIER);
    }

    private <T> CompletableFuture<T> submitMutation(JournalAction<T> action, boolean settlement) {
        return submit(action, settlement, WorkKind.MUTATION);
    }

    private synchronized <T> CompletableFuture<T> submit(JournalAction<T> action, boolean settlement, WorkKind kind) {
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

        var work = new Work<>(action, kind, settlement);
        queue.addLast(work);
        if (!draining) {
            draining = true;
            worker.execute(this::drain);
        }
        return work.future;
    }

    private synchronized Work<?> takeWork(List<Work<?>> followers) {
        Work<?> first = queue.pollFirst();
        if (first == null) {
            draining = false;
        } else if (first.kind == WorkKind.MUTATION) {
            while (followers.size() < MAX_COMMIT_GROUP - 1 && !queue.isEmpty()
                    && queue.getFirst().kind == WorkKind.MUTATION) {
                followers.add(queue.removeFirst());
            }
        }
        return first;
    }

    private void drain() {
        List<Work<?>> followers = new ArrayList<>(MAX_COMMIT_GROUP - 1);
        Work<?> first;
        while ((first = takeWork(followers)) != null) {
            grouping = !followers.isEmpty();
            IOException groupFailure = first.kind == WorkKind.DIAGNOSTIC ? null : failure;
            if (groupFailure == null) {
                int priorRounds = rounds.size();
                int priorOpen = openRoundCount;
                int priorCommitted = committedRoundCount;
                int priorRefunded = refundedRoundCount;
                int priorPendingPlayers = pendingByPlayer.size();
                int priorTracked = statisticsByPlayer.size();
                try {
                    // Mutations see earlier frames in the group. Queries and acknowledgements wait
                    // until the entire written prefix has been forced.
                    first.run();
                    for (Work<?> work : followers) {
                        work.run();
                    }
                    if (unforcedAppends) {
                        forceAppends();
                    }
                    if (failure == null) {
                        durablePendingOperationCount = pendingOperationCount;
                    }
                } catch (IOException error) {
                    failure = error;
                    groupFailure = error;
                    failureDiagnostics = new Diagnostics(identity, priorRounds, priorOpen, priorCommitted, priorRefunded,
                            durablePendingOperationCount, priorPendingPlayers, priorTracked, error.getMessage());
                }
            }
            grouping = false;
            unforcedAppends = false;
            finishWork(first, groupFailure);
            for (Work<?> work : followers) {
                finishWork(work, groupFailure);
            }
            followers.clear();
        }
    }

    private void finishWork(Work<?> work, IOException error) {
        releaseSlot(work.settlement);
        work.complete(error);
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
        Path temporary = compactionPath();
        boolean created = false;
        if (ownershipChannel.size() == 0 && Files.notExists(temporary, LinkOption.NOFOLLOW_LINKS)) {
            try {
                channel = FileChannel.open(journalPath, StandardOpenOption.CREATE_NEW,
                        StandardOpenOption.READ, StandardOpenOption.WRITE);
                created = true;
            } catch (FileAlreadyExistsException existing) {
                // The journal already exists. Open it without CREATE below.
            }
        }
        if (!created) {
            // A temporary replacement is never sufficient to establish a new identity.
            channel = FileChannel.open(journalPath, StandardOpenOption.READ, StandardOpenOption.WRITE);
        }
        // Keep the data-file lock for older releases using the same world.
        FileLock lock = channel.tryLock();
        if (lock == null) {
            throw new IOException("Casino journal is already open");
        }
        if (created) {
            identity = UUID.randomUUID();
            JournalFrames.writeFully(channel, ByteBuffer.wrap(encodeHeader(LEGACY_MAGIC)));
            channel.force(true);
            markInitialized(directory);
            return;
        }

        if (channel.size() < HEADER_SIZE) {
            throw new IOException("Existing casino journal has an incomplete header");
        }

        ByteBuffer header = ByteBuffer.allocate(HEADER_SIZE);
        JournalFrames.readFully(channel, header);
        long magic = header.getLong();
        if (magic != LEGACY_MAGIC && magic != SEGMENTED_MAGIC) {
            throw new IOException("Invalid casino journal header");
        }
        identity = new UUID(header.getLong(), header.getLong());
        if (magic == SEGMENTED_MAGIC) {
            JournalCheckpoint.read(channel, header.array(), this::readCheckpoint);
        }
        replayEvents(magic == LEGACY_MAGIC);
        markInitialized(directory);
        // Discard a stale candidate only after validating the authoritative journal.
        Files.deleteIfExists(temporary);
    }

    private void replayEvents(boolean legacy) throws IOException {
        long end = channel.size();
        while (channel.position() < end) {
            long start = channel.position();
            boolean legacyPrefix = legacy && start == HEADER_SIZE;
            byte[] content;
            try {
                content = JournalFrames.read(channel, JournalFrames.MAX_PAYLOAD_BYTES);
            } catch (EOFException incomplete) {
                channel.truncate(start);
                channel.force(true);
                break;
            }
            try {
                Entry entry = GSON.fromJson(new String(content, StandardCharsets.UTF_8), Entry.class);
                if (entry != null && entry.event() == Event.CHECKPOINT && !legacyPrefix) {
                    throw new IllegalStateException("Legacy checkpoint must be the first journal frame");
                }
                validate(entry);
                apply(entry);
            } catch (RuntimeException error) {
                throw new IOException("Invalid casino journal event at " + start, error);
            }
        }
    }

    private void markInitialized(Path directory) throws IOException {
        if (ownershipChannel.size() == 0) {
            // Historical lock files are empty. This marker prevents creation of a new
            // identity if the established primary later disappears.
            JournalFrames.writeFully(ownershipChannel, ByteBuffer.wrap(new byte[]{1}));
            ownershipChannel.force(true);
            forceDirectory(directory);
        }
    }

    private Path compactionPath() {
        return journalPath.resolveSibling(journalPath.getFileName() + ".compact.tmp");
    }

    private static void forceDirectory(Path directory) throws IOException {
        try (FileChannel directoryChannel = FileChannel.open(directory, StandardOpenOption.READ)) {
            directoryChannel.force(true);
        }
    }

    private void append(Entry entry) throws IOException {
        validate(entry);
        byte[] content = GSON.toJson(entry).getBytes(StandardCharsets.UTF_8);
        if (content.length > JournalFrames.MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("Casino journal event is too large");
        }
        probe.at(IoStage.BEFORE_APPEND);
        ByteBuffer frame = JournalFrames.encode(content);
        if (probe != IoProbe.NONE) {
            int split = JournalFrames.HEADER_BYTES + content.length / 2;
            JournalFrames.writeFully(channel, frame.slice(0, split));
            frame.position(split);
            probe.at(IoStage.DURING_APPEND);
        }
        JournalFrames.writeFully(channel, frame);
        if (grouping) {
            unforcedAppends = true;
        } else {
            forceAppends();
        }
        try {
            apply(entry);
        } catch (RuntimeException error) {
            throw new IOException("Could not apply a written casino journal frame", error);
        }
    }

    private void forceAppends() throws IOException {
        probe.at(IoStage.BEFORE_APPEND_FORCE);
        channel.force(true);
        probe.at(IoStage.AFTER_APPEND_FORCE);
    }

    private void writeSegmentedCheckpoint(FileChannel target) throws IOException {
        byte[] header = encodeHeader(SEGMENTED_MAGIC);
        JournalFrames.writeFully(target, ByteBuffer.wrap(header));
        JournalCheckpoint.write(target, header, this::writeCheckpoint);
    }

    private byte[] encodeHeader(long magic) {
        return ByteBuffer.allocate(HEADER_SIZE).putLong(magic)
                .putLong(identity.getMostSignificantBits()).putLong(identity.getLeastSignificantBits()).array();
    }

    private void writeCheckpoint(DataOutputStream output) throws IOException {
        output.writeLong(nextOperation);
        output.writeInt(rounds.size());
        output.writeInt(confirmedByPlayer.size());
        output.writeInt(statisticsByPlayer.size());
        output.writeInt(operations.size());

        for (var entry : rounds.entrySet()) {
            writeUuid(output, entry.getKey());
            Round round = entry.getValue();
            switch (round.status) {
                case OPEN -> throw new IOException("Cannot checkpoint an open casino round");
                case REFUNDED -> output.writeByte(REFUNDED);
                case COMMITTED -> {
                    if (round.resultFingerprint == null) {
                        output.writeByte(COMMITTED_WITHOUT_FINGERPRINT);
                    } else {
                        output.writeByte(COMMITTED_WITH_FINGERPRINT);
                        output.write(round.resultFingerprint);
                    }
                }
            }
        }
        for (var entry : confirmedByPlayer.entrySet()) {
            writeUuid(output, entry.getKey());
            output.writeLong(entry.getValue());
        }
        for (var entry : statisticsByPlayer.entrySet()) {
            writeUuid(output, entry.getKey());
            PlayerStatistics stats = entry.getValue();
            output.writeLong(stats.rounds());
            writeAmount(output, stats.wagered());
            writeAmount(output, stats.paid());
        }
        for (Operation operation : operations.values()) {
            if (operation.status() == Status.PENDING) {
                throw new IOException("Cannot checkpoint a pending casino operation");
            }
            output.writeLong(operation.id());
            writeUuid(output, operation.round());
            writeUuid(output, operation.player());
            writeAmount(output, operation.amount());
            if (operation.kind() == Kind.CREDIT) {
                output.writeByte(CONFIRMED_CREDIT);
            } else {
                output.writeByte(operation.status() == Status.CONFIRMED ? CONFIRMED_RESERVATION : CANCELLED_RESERVATION);
                writeUuid(output, operation.request());
            }
        }
    }

    private void readCheckpoint(DataInputStream input) throws IOException {
        long next = input.readLong();
        int roundCount = input.readInt();
        int watermarkCount = input.readInt();
        int statCount = input.readInt();
        int operationCount = input.readInt();
        if (next < 1 || roundCount < 0 || watermarkCount < 0 || statCount < 0
                || operationCount < 0 || operationCount >= next) {
            throw new IOException("Invalid casino checkpoint counts");
        }
        for (int i = 0; i < roundCount; i++) {
            UUID id = readUuid(input);
            int type = input.readUnsignedByte();
            Round round;
            switch (type) {
                case REFUNDED -> {
                    round = new Round(RoundStatus.REFUNDED);
                    refundedRoundCount++;
                }
                case COMMITTED_WITH_FINGERPRINT, COMMITTED_WITHOUT_FINGERPRINT -> {
                    round = new Round(RoundStatus.COMMITTED);
                    committedRoundCount++;
                    if (type == COMMITTED_WITH_FINGERPRINT) {
                        round.resultFingerprint = new byte[RESULT_FINGERPRINT_BYTES];
                        input.readFully(round.resultFingerprint);
                    }
                }
                default -> throw new IOException("Invalid casino checkpoint round type");
            }
            if (rounds.putIfAbsent(id, round) != null) {
                throw new IOException("Duplicate casino checkpoint round");
            }
        }
        for (int i = 0; i < watermarkCount; i++) {
            UUID id = readUuid(input);
            long watermark = input.readLong();
            if (watermark < 0 || watermark >= next || confirmedByPlayer.putIfAbsent(id, watermark) != null) {
                throw new IOException("Invalid or duplicate casino checkpoint watermark");
            }
        }
        for (int i = 0; i < statCount; i++) {
            UUID id = readUuid(input);
            long count = input.readLong();
            var stats = new PlayerStatistics(count, readAmount(input), readAmount(input));
            if (count < 0 || statisticsByPlayer.putIfAbsent(id, stats) != null) {
                throw new IOException("Invalid or duplicate casino checkpoint statistics");
            }
        }
        for (int i = 0; i < operationCount; i++) {
            readCheckpointOperation(input, next);
        }
        nextOperation = next;
    }

    private void readCheckpointOperation(DataInputStream input, long next) throws IOException {
        long id = input.readLong();
        UUID round = readUuid(input);
        UUID player = readUuid(input);
        BigInteger amount = readAmount(input);
        int type = input.readUnsignedByte();
        if (type < CONFIRMED_RESERVATION || type > CONFIRMED_CREDIT
                || id <= 0 || id >= next || !rounds.containsKey(round) || amount.signum() <= 0) {
            throw new IOException("Invalid casino checkpoint operation");
        }
        Kind kind = type == CONFIRMED_CREDIT ? Kind.CREDIT : Kind.RESERVATION;
        Status status = type == CANCELLED_RESERVATION ? Status.CANCELLED : Status.CONFIRMED;
        UUID request = kind == Kind.RESERVATION ? readUuid(input) : null;
        if ((kind == Kind.RESERVATION && amount.bitLength() > MAX_AMOUNT_BITS)
                || (status == Status.CONFIRMED && confirmedByPlayer.getOrDefault(player, 0L) < id)
                || (request != null && requests.putIfAbsent(request, id) != null)
                || operations.putIfAbsent(id, new Operation(id, round, request, player, amount, kind, status)) != null) {
            throw new IOException("Invalid or duplicate casino checkpoint operation receipt");
        }
    }

    private static void writeUuid(DataOutputStream output, UUID id) throws IOException {
        output.writeLong(id.getMostSignificantBits());
        output.writeLong(id.getLeastSignificantBits());
    }

    private static UUID readUuid(DataInputStream input) throws IOException {
        return new UUID(input.readLong(), input.readLong());
    }

    private static void writeAmount(DataOutputStream output, BigInteger amount) throws IOException {
        byte[] bytes = amount.toByteArray();
        if (amount.signum() < 0 || bytes.length > MAX_AGGREGATE_BYTES) {
            throw new IOException("Invalid casino checkpoint amount");
        }
        output.writeShort(bytes.length);
        output.write(bytes);
    }

    private static BigInteger readAmount(DataInputStream input) throws IOException {
        int length = input.readUnsignedShort();
        if (length < 1 || length > MAX_AGGREGATE_BYTES) {
            throw new IOException("Invalid casino checkpoint amount length");
        }
        byte[] bytes = new byte[length];
        input.readFully(bytes);
        BigInteger amount = new BigInteger(bytes);
        if (amount.signum() < 0) {
            throw new IOException("Invalid negative casino checkpoint amount");
        }
        return amount;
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
                requireOperationCapacity(1);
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
                if (entry.event() == Event.CONFIRM && operation.kind() == Kind.RESERVATION
                        && rounds.get(operation.round()).status == RoundStatus.REFUNDED) {
                    requireOperationCapacity(1);
                }
            }
            case RESULT -> {
                Objects.requireNonNull(entry.round());
                validateResultSize(entry.outcome(), entry.payouts());
                Round round = requireOpen(entry.round());
                if (round == null || round.pendingReservations != 0 || round.reservations.isEmpty()) {
                    throw new IllegalStateException("A result requires confirmed stakes and no pending reservation");
                }
                requireOperationCapacity(entry.payouts().size());
                for (Map.Entry<UUID, BigInteger> payout : entry.payouts().entrySet()) {
                    requirePositive(payout.getValue());
                    if (!round.reservations.containsKey(payout.getKey())) {
                        throw new IllegalArgumentException("Payout recipient did not stake CobbleDollars in this round");
                    }
                }
            }
            case REFUND -> {
                Objects.requireNonNull(entry.round());
                Round round = requireOpen(entry.round());
                if (round != null) {
                    requireOperationCapacity(round.reservations.size());
                }
            }
            case CHECKPOINT -> {
                CheckpointData cp = entry.checkpoint();
                if (cp == null || cp.nextOperation() < 1L || cp.committedRoundCount() < 0
                        || cp.refundedRoundCount() < 0 || cp.confirmedByPlayer() == null
                        || cp.statisticsByPlayer() == null
                        || (cp.committedRounds() == null ? 0 : cp.committedRounds().size()) != cp.committedRoundCount()
                        || (cp.refundedRounds() == null ? 0 : cp.refundedRounds().size()) != cp.refundedRoundCount()) {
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

    private void requireOperationCapacity(int count) {
        if (count > Long.MAX_VALUE - nextOperation) {
            throw new IllegalStateException("Casino journal operation IDs are exhausted");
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
                    round = new Round(RoundStatus.OPEN);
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
                pendingOperationCount--;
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
                if (!entry.outcome().startsWith(MERCHANT_ITEM_RESULT_PREFIX)) {
                    round.reservations.forEach((player, stake) -> {
                        PlayerStatistics previous = statisticsByPlayer.getOrDefault(player, PlayerStatistics.EMPTY);
                        BigInteger gross = entry.payouts().getOrDefault(player, BigInteger.ZERO);
                        statisticsByPlayer.put(player, previous.addResult(stake, gross));
                    });
                }
                new TreeMap<>(entry.payouts()).forEach((player, amount) ->
                    addOperation(entry.round(), null, player, amount, Kind.CREDIT));
                round.reservations = Map.of();
            }
            case REFUND -> {
                Round round = rounds.get(entry.round());
                if (round == null) {
                    round = new Round(RoundStatus.REFUNDED);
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
                nextOperation = cp.nextOperation();
                committedRoundCount = cp.committedRoundCount();
                refundedRoundCount = cp.refundedRoundCount();
                confirmedByPlayer.putAll(cp.confirmedByPlayer());
                statisticsByPlayer.putAll(cp.statisticsByPlayer());
                if (cp.committedRounds() != null) {
                    for (UUID rid : cp.committedRounds()) {
                        rounds.put(rid, new Round(RoundStatus.COMMITTED));
                    }
                }
                if (cp.refundedRounds() != null) {
                    for (UUID rid : cp.refundedRounds()) {
                        rounds.put(rid, new Round(RoundStatus.REFUNDED));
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
        pendingOperationCount++;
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
