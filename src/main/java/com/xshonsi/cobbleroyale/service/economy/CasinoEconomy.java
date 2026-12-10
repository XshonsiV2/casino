package com.xshonsi.cobbleroyale.service.economy;

import com.mojang.logging.LogUtils;
import com.xshonsi.cobbleroyale.config.SettlementMode;
import com.xshonsi.cobbleroyale.mc.mixin.MinecraftServerSaveMixin;
import com.xshonsi.cobbleroyale.mc.mixin.PlayerListSaveMixin;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness.Witness;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Account;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.BusyException;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Kind;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Operation;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Snapshot;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Status;
import com.xshonsi.cobbleroyale.service.stats.PlayerStatistics;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

/** World-scoped economy. The Minecraft state belongs to the server thread. */
public final class CasinoEconomy implements AutoCloseable {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int POLL_INTERVAL_TICKS = 20;
    private static final int PLAYERS_PER_POLL = 32;
    private static final int MAX_CHECKPOINTS_IN_FLIGHT = 32;
    private static final long CLOSE_TIMEOUT_SECONDS = 5L;

    public enum Availability {
        AVAILABLE,
        DISABLED,
        PROVIDER_UNAVAILABLE,
        PROVIDER_INCOMPATIBLE,
        STORAGE_FAILED,
        PAUSED,
        CLOSED
    }

    public record Diagnostics(
            Availability availability,
            SettlementMode settlementMode,
            int inFlightReservations,
            int updatingPlayers,
            long operationsApplied,
            long checkpointsConfirmed,
            long reservationsCancelled,
            int admittedJournalActions,
            int pendingRefunds,
            SaveTiming instantSaves,
            String lastFailure,
            CasinoJournal.Diagnostics journal
    ) {}

    public record SaveTiming(long count, long totalNanos, long maxNanos) {}

    enum RecoveryAction { IDLE, CONFIRM, CANCEL, APPLY }

    private record Reservation(UUID round, UUID player, BigInteger amount, CompletableFuture<Boolean> result) {}

    private final MinecraftServer server;
    private final Path playerData;
    private final CobbleDollarsAdapter provider;
    private final CasinoJournal journal;
    private final Availability initialAvailability;
    private final ExecutorService checkpointWorker;
    private final Map<UUID, Reservation> reservations = new HashMap<>();
    private final Map<UUID, CompletableFuture<Void>> refunds = new LinkedHashMap<>();
    private final Set<UUID> activeRefunds = new HashSet<>();
    private final Set<UUID> updating = new HashSet<>();
    private final Set<UUID> joinVerificationPending = new HashSet<>();
    private final Set<UUID> instantResaveNeeded = new HashSet<>();
    private volatile SettlementMode settlementMode;
    private boolean polling;
    private int pollDelay;
    private int pollStart;
    private long operationsApplied;
    private long checkpointsConfirmed;
    private long reservationsCancelled;
    private long instantSaveCount;
    private long instantSaveNanos;
    private long instantSaveMaxNanos;
    private volatile String lastFailureReason;
    private volatile boolean failed;
    private volatile boolean closed;

    private CasinoEconomy(MinecraftServer server, Path playerData, CobbleDollarsAdapter provider, CasinoJournal journal,
                          SettlementMode settlementMode, Availability initialAvailability) {
        this.server = server;
        this.playerData = playerData;
        this.provider = provider;
        this.journal = journal;
        this.settlementMode = Objects.requireNonNull(settlementMode, "settlementMode");
        this.initialAvailability = Objects.requireNonNull(initialAvailability, "initialAvailability");
        this.checkpointWorker = journal == null ? null : Executors.newSingleThreadExecutor(task ->
            Thread.ofPlatform().name("Casinomon Royale player checkpoints").unstarted(task));
    }

    public static CompletableFuture<CasinoEconomy> open(MinecraftServer server, boolean enabled) {
        return open(server, enabled, SettlementMode.INSTANT);
    }

    public static CompletableFuture<CasinoEconomy> open(MinecraftServer server, boolean enabled, SettlementMode settlementMode) {
        Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        Path journalFile = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("cobbleroyale-economy.journal");
        return open(server, playerData, journalFile, enabled, settlementMode);
    }

    static CompletableFuture<CasinoEconomy> open(MinecraftServer server, Path playerData, Path journalFile,
                                                 boolean enabled, SettlementMode settlementMode) {
        SettlementMode mode = Objects.requireNonNull(settlementMode, "settlementMode");
        if (!enabled) {
            LOGGER.info("Casinomon Royale economy is disabled in config/cobbleroyale.json (set economyEnabled=true to enable wagers).");
            return CompletableFuture.completedFuture(
                new CasinoEconomy(server, playerData, null, null, mode, Availability.DISABLED));
        }
        CobbleDollarsAdapter adapter;
        try {
            adapter = CobbleDollarsAdapter.link(server);
        } catch (CobbleDollarsAdapter.MissingProviderException error) {
            LOGGER.error("Casinomon Royale cannot enable CobbleDollars operations: provider missing", error);
            CasinoEconomy unavailable = new CasinoEconomy(server, playerData, null, null, mode, Availability.PROVIDER_UNAVAILABLE);
            unavailable.lastFailureReason = error.getMessage();
            return CompletableFuture.completedFuture(unavailable);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            LOGGER.error("Casinomon Royale cannot enable CobbleDollars operations: incompatible provider", error);
            CasinoEconomy incompatible = new CasinoEconomy(server, playerData, null, null, mode, Availability.PROVIDER_INCOMPATIBLE);
            incompatible.lastFailureReason = error.getMessage();
            return CompletableFuture.completedFuture(incompatible);
        }
        return CompletableFuture.runAsync(() -> {
            try {
                PlayerCheckpoint.requireSupportedDirectory(playerData);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }).thenCompose(ignored -> CasinoJournal.open(journalFile))
            .thenApply(journal -> {
                LOGGER.info("Casinomon Royale economy enabled with CobbleDollars (settlementMode={})", mode);
                return new CasinoEconomy(server, playerData, adapter, journal, mode, Availability.AVAILABLE);
            })
            .exceptionally(error -> {
                LOGGER.error("Casinomon Royale cannot verify its journal or player checkpoint directory", error);
                CasinoEconomy unavailable = new CasinoEconomy(server, playerData, null, null, mode, Availability.STORAGE_FAILED);
                unavailable.lastFailureReason = underlying(error).getMessage();
                return unavailable;
            });
    }

    public boolean isAvailable() {
        return provider != null && !failed && !closed;
    }

    public Availability availability() {
        if (closed) {
            return Availability.CLOSED;
        }
        if (failed) {
            return Availability.PAUSED;
        }
        return provider != null ? Availability.AVAILABLE : initialAvailability;
    }

    public SettlementMode settlementMode() {
        return settlementMode;
    }

    public void setSettlementMode(SettlementMode settlementMode) {
        this.settlementMode = Objects.requireNonNull(settlementMode, "settlementMode");
    }

    public BigInteger balance(ServerPlayer player) {
        requireServerThread();
        if (!isAvailable()) {
            throw new IllegalStateException("Casinomon Royale economy is unavailable");
        }
        return provider.balance(player);
    }

    public CompletableFuture<PlayerStatistics> statistics(UUID player) {
        requireServerThread();
        if (journal == null || closed) {
            return CompletableFuture.failedFuture(new IllegalStateException("Casino journal is unavailable"));
        }
        return journal.statistics(player);
    }

    public CompletableFuture<CasinoJournal.CompactionResult> compactJournal() {
        requireServerThread();
        if (journal == null || closed || !isAvailable()) {
            return CompletableFuture.failedFuture(new IllegalStateException("Casino journal is unavailable"));
        }
        if (!reservations.isEmpty() || !refunds.isEmpty() || !updating.isEmpty()) {
            return CompletableFuture.completedFuture(new CasinoJournal.CompactionResult(
                    false, "Cannot compact while reservations or checkpoints are in flight", 0L, 0L));
        }
        return journal.compactIfSafe().whenComplete((result, error) -> {
            if (error != null) {
                server.execute(() -> reportJournalFailure(error));
            }
        });
    }

    public CompletableFuture<Diagnostics> diagnostics() {
        requireServerThread();
        Availability currentAvailability = availability();
        SettlementMode mode = settlementMode;
        int inFlight = reservations.size();
        int updatingCount = updating.size();
        long applied = operationsApplied;
        long confirmed = checkpointsConfirmed;
        long cancelled = reservationsCancelled;
        int admitted = journal == null ? 0 : journal.admittedActions();
        int pendingRefunds = refunds.size();
        SaveTiming timing = new SaveTiming(instantSaveCount, instantSaveNanos, instantSaveMaxNanos);
        String failureReason = lastFailureReason;
        if (journal == null || closed) {
            return CompletableFuture.completedFuture(new Diagnostics(
                    currentAvailability, mode, inFlight, updatingCount,
                    applied, confirmed, cancelled, admitted, pendingRefunds, timing, failureReason, null));
        }
        return journal.diagnostics().handle((jDiag, err) -> new Diagnostics(
                currentAvailability, mode, inFlight, updatingCount,
                applied, confirmed, cancelled, admitted, pendingRefunds, timing,
                failureReason != null ? failureReason : (err == null ? null : underlying(err).getMessage()),
                jDiag));
    }

    public CompletableFuture<Boolean> reserve(UUID round, UUID request, ServerPlayer player, BigInteger amount) {
        requireServerThread();
        Objects.requireNonNull(round);
        Objects.requireNonNull(request);
        Objects.requireNonNull(amount);
        if (!isAvailable() || refunds.containsKey(round) || refunds.size() > activeRefunds.size() || amount.signum() <= 0
                || server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return CompletableFuture.completedFuture(false);
        }
        Reservation previous = reservations.get(request);
        if (previous != null) {
            if (!previous.round().equals(round) || !previous.player().equals(player.getUUID()) || !previous.amount().equals(amount)) {
                return CompletableFuture.failedFuture(new IllegalArgumentException("Reservation ID was reused with different parameters"));
            }
            return previous.result();
        }

        UUID playerId = player.getUUID();
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        Reservation reservation = new Reservation(round, playerId, amount, result);
        reservations.put(request, reservation);
        CompletableFuture<Operation> prepared;
        try {
            prepared = journal.prepareReservation(round, request, playerId, amount);
        } catch (RuntimeException error) {
            reservations.remove(request);
            return CompletableFuture.failedFuture(error);
        }
        prepared.whenComplete((operation, error) -> server.execute(() -> {
            if (error != null) {
                reportJournalFailure(error);
                completeReservation(request, false, error);
            } else if (operation.status() != Status.PENDING) {
                completeReservation(request, operation.status() == Status.CONFIRMED, null);
            } else {
                pollDelay = 0;
            }
        }));
        return result;
    }

    public CompletableFuture<Void> commitResult(UUID round, String encodedOutcome, Map<UUID, BigInteger> payouts) {
        requireServerThread();
        if (!isAvailable()) {
            return CompletableFuture.failedFuture(new IllegalStateException("Casinomon Royale economy is unavailable"));
        }
        return journal.commitResult(round, encodedOutcome, payouts).whenComplete((ignored, error) -> {
            if (error != null) {
                server.execute(() -> reportJournalFailure(error));
            } else {
                server.execute(() -> pollDelay = 0);
            }
        });
    }

    public CompletableFuture<CasinoJournal.MerchantPayment> merchantPayment(UUID round, UUID request, UUID player,
                                                                              BigInteger amount, String outcome) {
        requireServerThread();
        if (!isAvailable()) {
            return CompletableFuture.failedFuture(new IllegalStateException("Casinomon Royale economy is unavailable"));
        }
        return journal.merchantPayment(round, request, player, amount, outcome);
    }

    public CompletableFuture<Void> refund(UUID round) {
        requireServerThread();
        if (journal == null) {
            return CompletableFuture.completedFuture(null);
        }
        CompletableFuture<Void> existing = refunds.get(round);
        if (existing != null) {
            return existing;
        }
        if (closed) {
            return CompletableFuture.failedFuture(new IllegalStateException("Casinomon Royale economy is closing"));
        }
        if (failed) {
            return CompletableFuture.failedFuture(new IllegalStateException("Casinomon Royale economy is paused"));
        }
        CompletableFuture<Void> result = new CompletableFuture<>();
        refunds.put(round, result);
        submitRefund(round, result);
        return result;
    }

    /**
     * Resolves or cancels a single in-flight additional reservation (e.g. Blackjack DOUBLE/SPLIT)
     * without refunding the already-dealt round. Returns {@code true} only once the request has
     * been terminally confirmed or cancelled (or was already completed), and {@code false} if an
     * earlier FIFO operation, concurrent checkpoint/save, or STRICT durability wait requires retry.
     */
    public CompletableFuture<Boolean> resolveOrCancelPendingReservation(UUID round, UUID request, UUID playerId) {
        requireServerThread();
        if (request == null || playerId == null || !isAvailable()) {
            return CompletableFuture.completedFuture(false);
        }
        Reservation active = reservations.get(request);
        if (active == null || !active.round().equals(round) || !active.player().equals(playerId)) {
            return CompletableFuture.completedFuture(true);
        }
        if (updating.contains(playerId)) {
            return CompletableFuture.completedFuture(false);
        }
        updating.add(playerId);
        // Use full snapshot (firstOnly=false) so a reservation queued behind a prior credit is never misclassified.
        return journal.snapshot(List.of(playerId)).handle((snapshot, error) -> {
            CompletableFuture<Boolean> outcome = new CompletableFuture<>();
            server.execute(() -> {
                if (closed) {
                    updating.remove(playerId);
                    outcome.complete(false);
                    return;
                }
                if (error != null) {
                    updating.remove(playerId);
                    failUnlessBusy(error);
                    outcome.complete(false);
                    return;
                }
                Account account = snapshot.accounts().get(playerId);
                Operation match = null;
                if (account != null) {
                    for (Operation op : account.pending()) {
                        if (op.kind() == Kind.RESERVATION && request.equals(op.request()) && round.equals(op.round())) {
                            match = op;
                            break;
                        }
                    }
                }
                if (match == null) {
                    updating.remove(playerId);
                    completeReservation(request, false, null);
                    outcome.complete(true);
                    return;
                }
                // Preserve FIFO ordering: if an earlier op sits ahead of this reservation, let the head op drain first.
                if (!match.equals(account.pending().getFirst())) {
                    updating.remove(playerId);
                    pollDelay = 0;
                    outcome.complete(false);
                    return;
                }
                ServerPlayer online = server.getPlayerList().getPlayer(playerId);
                if (online != null) {
                    Witness w = ((PlayerWitness) online).cobbleroyale$getWitness();
                    if (w.ambiguous() || (w.operation() != 0 && !journal.identity().equals(w.journal()))
                            || w.operation() < account.confirmedOperation() || w.operation() > match.id()) {
                        updating.remove(playerId);
                        fail(new IllegalStateException("Player economy witness conflicts with the journal for " + playerId));
                        outcome.complete(false);
                        return;
                    }
                    if (w.operation() == match.id()) {
                        if (settlementMode == SettlementMode.INSTANT) {
                            savePlayerCheckpointWithTiming(online);
                        }
                        confirmAfterCheckpoint(online, match, w).whenComplete((confirmed, ignoredErr) ->
                                outcome.complete(Boolean.TRUE.equals(confirmed)));
                        return;
                    }
                    // Not yet debited in memory: keep reservation in map while updating holds lock; cancel cleanly.
                    final Operation toCancel = match;
                    journal.cancelReservation(toCancel.id()).whenComplete((ignored, cancelErr) -> server.execute(() -> {
                        updating.remove(playerId);
                        if (closed) {
                            outcome.complete(false);
                            return;
                        }
                        if (cancelErr != null) {
                            failUnlessBusy(cancelErr);
                            outcome.complete(false);
                        } else {
                            reservationsCancelled++;
                            completeReservation(request, false, null);
                            pollDelay = 0;
                            outcome.complete(true);
                        }
                    }));
                    return;
                }
                // Player disconnected: use tri-state durability check so transient races or ambiguous witnesses NEVER cancel a debit.
                final Operation op = match;
                final long confirmedOp = account.confirmedOperation();
                CompletableFuture.supplyAsync(() -> {
                    try {
                        return PlayerCheckpoint.checkOperationDurability(
                                playerData, playerId, journal.identity(), confirmedOp, op.id());
                    } catch (IOException ioError) {
                        throw new UncheckedIOException(ioError);
                    }
                }, checkpointWorker).whenComplete((check, checkErr) -> server.execute(() -> {
                    if (closed) {
                        updating.remove(playerId);
                        outcome.complete(false);
                        return;
                    }
                    if (checkErr != null) {
                        updating.remove(playerId);
                        failUnlessBusy(checkErr);
                        outcome.complete(false);
                        return;
                    }
                    switch (check) {
                        case DURABLE_MATCH -> journal.confirm(op.id()).whenComplete((ignored, confErr) -> server.execute(() -> {
                            updating.remove(playerId);
                            if (closed) {
                                outcome.complete(false);
                            } else if (confErr != null) {
                                failUnlessBusy(confErr);
                                outcome.complete(false);
                            } else {
                                checkpointsConfirmed++;
                                completeReservation(request, true, null);
                                pollDelay = 0;
                                outcome.complete(true);
                            }
                        }));
                        case DEFINITELY_UNAPPLIED -> {
                            // Re-verify player is still offline on the server thread before cancelling.
                            if (server.getPlayerList().getPlayer(playerId) != null) {
                                updating.remove(playerId);
                                pollDelay = 0;
                                outcome.complete(false);
                                return;
                            }
                            journal.cancelReservation(op.id()).whenComplete((ignored, cancelErr) -> server.execute(() -> {
                                updating.remove(playerId);
                                if (closed) {
                                    outcome.complete(false);
                                } else if (cancelErr != null) {
                                    failUnlessBusy(cancelErr);
                                    outcome.complete(false);
                                } else {
                                    reservationsCancelled++;
                                    completeReservation(request, false, null);
                                    pollDelay = 0;
                                    outcome.complete(true);
                                }
                            }));
                        }
                        case AMBIGUOUS_OR_CONFLICT -> {
                            updating.remove(playerId);
                            fail(new IllegalStateException(
                                    "Offline player checkpoint witness conflicts with journal for " + playerId));
                            outcome.complete(false);
                        }
                        case RETRY -> {
                            updating.remove(playerId);
                            outcome.complete(false);
                        }
                    }
                }));
            });
            return outcome;
        }).thenCompose(f -> f);
    }

    private void submitRefund(UUID round, CompletableFuture<Void> result) {
        activeRefunds.add(round);
        journal.refund(round).whenComplete((ignored, error) -> {
            boolean retry = error != null && underlying(error) instanceof BusyException && !closed && !failed;
            server.execute(() -> {
                activeRefunds.remove(round);
                if (retry && !closed && !failed) {
                    return;
                }
                refunds.remove(round, result);
                if (retry) {
                    result.completeExceptionally(new IllegalStateException(
                            closed ? "Casinomon Royale economy is closing" : "Casinomon Royale economy is paused"));
                    return;
                }
                if (error != null) {
                    reportJournalFailure(error);
                    return;
                }
                // The journal owns all refunds, including a debit that becomes durable after closure.
                for (Map.Entry<UUID, Reservation> entry : new ArrayList<>(reservations.entrySet())) {
                    if (entry.getValue().round().equals(round)) {
                        completeReservation(entry.getKey(), false, null);
                    }
                }
                pollDelay = 0;
            });
            // Acknowledging the durable record must not depend on another Minecraft tick.
            if (!retry) {
                if (error == null) {
                    result.complete(null);
                } else {
                    result.completeExceptionally(error);
                }
            }
        });
    }

    public void onJoin(ServerPlayer player) {
        requireServerThread();
        joinVerificationPending.add(player.getUUID());
        pollDelay = 0;
    }

    public void onDisconnect(UUID player) {
        requireServerThread();
        joinVerificationPending.remove(player);
        instantResaveNeeded.remove(player);
    }

    public void tick() {
        requireServerThread();
        if (!closed && !failed && refunds.size() > activeRefunds.size()) {
            var queued = refunds.entrySet().stream()
                    .filter(entry -> !activeRefunds.contains(entry.getKey())).limit(8).toList();
            queued.forEach(entry -> submitRefund(entry.getKey(), entry.getValue()));
        }
        if (!isAvailable() || polling || updating.size() >= MAX_CHECKPOINTS_IN_FLIGHT) {
            return;
        }
        boolean hasWork = journal.hasPendingOperations() || !reservations.isEmpty();
        if (!hasWork && joinVerificationPending.isEmpty()) {
            pollDelay = 0;
            return;
        }
        if (pollDelay-- > 0) {
            return;
        }
        pollDelay = POLL_INTERVAL_TICKS - 1;
        var onlinePlayers = server.getPlayerList().getPlayers();
        if (onlinePlayers.isEmpty()) {
            pollStart = 0;
            joinVerificationPending.clear();
            return;
        }
        int capacity = Math.min(PLAYERS_PER_POLL, MAX_CHECKPOINTS_IN_FLIGHT - updating.size());
        var playerIds = new ArrayList<UUID>(Math.min(onlinePlayers.size(), capacity));
        if (!hasWork) {
            for (var iterator = joinVerificationPending.iterator(); iterator.hasNext() && playerIds.size() < capacity;) {
                UUID candidate = iterator.next();
                if (server.getPlayerList().getPlayer(candidate) == null) {
                    iterator.remove();
                } else if (!updating.contains(candidate)) {
                    playerIds.add(candidate);
                }
            }
            if (playerIds.isEmpty()) {
                return;
            }
        } else {
            int size = onlinePlayers.size();
            int count = Math.min(size, capacity);
            int position = pollStart % size;
            for (int i = 0; i < count; i++) {
                playerIds.add(onlinePlayers.get(position).getUUID());
                position = (position + 1) % size;
            }
            pollStart = position;
        }
        polling = true;
        journal.nextOperations(playerIds).whenComplete((snapshot, error) -> server.execute(() -> {
            polling = false;
            if (error != null) {
                failUnlessBusy(error);
            } else if (isAvailable()) {
                advance(snapshot);
            }
        }));
    }

    private void advance(Snapshot snapshot) {
        for (Map.Entry<UUID, Account> entry : snapshot.accounts().entrySet()) {
            if (updating.size() >= MAX_CHECKPOINTS_IN_FLIGHT) {
                return;
            }
            UUID id = entry.getKey();
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) {
                joinVerificationPending.remove(id);
                continue;
            }
            if (updating.contains(id)) {
                continue;
            }
            joinVerificationPending.remove(id);
            try {
                advancePlayer(player, entry.getValue(), snapshot);
            } catch (RuntimeException error) {
                fail(error);
                return;
            }
        }
    }

    private void advancePlayer(ServerPlayer player, Account account, Snapshot snapshot) {
        PlayerWitness witnessHolder = (PlayerWitness) player;
        Witness witness = witnessHolder.cobbleroyale$getWitness();
        Operation next = account.pending().isEmpty() ? null : account.pending().getFirst();
        boolean currentReservation = next != null && !snapshot.roundClosed(next.round())
                && !refunds.containsKey(next.round()) && reservations.containsKey(next.request());
        switch (recoveryAction(journal.identity(), player.getUUID(), witness, account.confirmedOperation(), next, currentReservation)) {
            case IDLE -> instantResaveNeeded.remove(player.getUUID());
            case CONFIRM -> {
                if (instantResaveNeeded.remove(player.getUUID()) && settlementMode == SettlementMode.INSTANT) {
                    savePlayerCheckpointWithTiming(player);
                }
                confirmAfterCheckpoint(player, next, witness);
            }
            case CANCEL -> {
                instantResaveNeeded.remove(player.getUUID());
                cancel(next);
            }
            case APPLY -> applyOperation(player, witnessHolder, next);
        }
    }

    static RecoveryAction recoveryAction(UUID journalId, UUID playerId, Witness witness, long confirmedOperation,
                                         Operation pending, boolean currentReservation) {
        if (witness.ambiguous() || witness.operation() < confirmedOperation
            || witness.operation() != 0 && !journalId.equals(witness.journal())) {
            throw new IllegalStateException("Player economy witness conflicts with the journal for " + playerId);
        }
        if (witness.operation() > confirmedOperation) {
            if (pending == null || witness.operation() != pending.id()) {
                throw new IllegalStateException("Player economy witness identifies an unknown operation for " + playerId);
            }
            return RecoveryAction.CONFIRM;
        }
        if (pending == null) {
            return RecoveryAction.IDLE;
        }
        if (pending.kind() == Kind.RESERVATION && !currentReservation) {
            return RecoveryAction.CANCEL;
        }
        return RecoveryAction.APPLY;
    }

    private void applyOperation(ServerPlayer player, PlayerWitness witnessHolder, Operation next) {
        BigInteger before = provider.balance(player);
        if (before.signum() < 0) {
            throw new IllegalStateException("CobbleDollars reported a negative balance for " + player.getUUID());
        }
        if (next.kind() == Kind.RESERVATION && before.compareTo(next.amount()) < 0) {
            cancel(next);
            return;
        }
        BigInteger after = next.kind() == Kind.RESERVATION ? before.subtract(next.amount()) : before.add(next.amount());
        if (after.signum() < 0 || after.bitLength() > PlayerCheckpoint.MAX_BALANCE_BITS) {
            throw new IllegalStateException("Authorized balance mutation is outside supported bounds for " + player.getUUID());
        }
        Witness applied = new Witness(journal.identity(), next.id(), false);
        // Vanilla saves on this thread, so it cannot capture only one of these two writes.
        witnessHolder.cobbleroyale$setWitness(new Witness(journal.identity(), next.id(), true));
        provider.writeBalance(player, after);
        if (!provider.balance(player).equals(after)) {
            throw new IllegalStateException("CobbleDollars reported an unexpected balance after authorized mutation");
        }
        witnessHolder.cobbleroyale$setWitness(applied);
        operationsApplied++;
        if (settlementMode == SettlementMode.INSTANT) {
            savePlayerCheckpointWithTiming(player);
        }
        confirmAfterCheckpoint(player, next, applied);
    }

    private void savePlayerCheckpointWithTiming(ServerPlayer player) {
        long start = System.nanoTime();
        try {
            savePlayerCheckpoint(player);
        } finally {
            long elapsed = System.nanoTime() - start;
            instantSaveCount++;
            instantSaveNanos += elapsed;
            instantSaveMaxNanos = Math.max(instantSaveMaxNanos, elapsed);
        }
    }

    private void savePlayerCheckpoint(ServerPlayer player) {
        ((PlayerListSaveMixin) server.getPlayerList()).cobbleroyale$savePlayer(player);
        if (server.isSingleplayerOwner(player.getGameProfile())) {
            var singleplayerData = server.getPlayerList().getSingleplayerData();
            if (singleplayerData != null) {
                ((MinecraftServerSaveMixin) server).cobbleroyale$storageSource().saveDataTag(
                    server.registryAccess(),
                    server.getWorldData(),
                    singleplayerData
                );
            }
        }
    }

    private CompletableFuture<Boolean> confirmAfterCheckpoint(ServerPlayer player, Operation operation, Witness witness) {
        boolean integratedOwner = server.isSingleplayerOwner(player.getGameProfile());
        Path worldDirectory = server.getWorldPath(LevelResource.ROOT);
        CompletableFuture<Boolean> finished = new CompletableFuture<>();
        updating.add(operation.player());
        CompletableFuture.supplyAsync(() -> {
            try {
                return PlayerCheckpoint.isDurable(playerData, operation.player(), witness)
                    && (!integratedOwner || PlayerCheckpoint.isOwnerDurable(worldDirectory, witness));
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }, checkpointWorker).thenCompose(durable -> durable
            ? journal.confirm(operation.id()).thenApply(ignored -> true)
            : CompletableFuture.completedFuture(false)
        ).whenComplete((confirmed, error) -> server.execute(() -> {
            updating.remove(operation.player());
            if (closed) {
                finished.complete(false);
                return;
            }
            if (error != null) {
                failUnlessBusy(error);
                finished.complete(false);
            } else if (Boolean.TRUE.equals(confirmed)) {
                instantResaveNeeded.remove(operation.player());
                checkpointsConfirmed++;
                completeReservation(operation.request(), true, null);
                pollDelay = 0;
                finished.complete(true);
            } else {
                if (isAvailable()) {
                    if (settlementMode == SettlementMode.INSTANT) {
                        ServerPlayer online = server.getPlayerList().getPlayer(operation.player());
                        if (online != null && witness.equals(((PlayerWitness) online).cobbleroyale$getWitness())) {
                            instantResaveNeeded.add(operation.player());
                        }
                    }
                    if (joinVerificationPending.contains(operation.player())) {
                        pollDelay = 0;
                    }
                }
                finished.complete(false);
            }
        }));
        return finished;
    }

    private void cancel(Operation operation) {
        updating.add(operation.player());
        journal.cancelReservation(operation.id()).whenComplete((ignored, error) -> server.execute(() -> {
            updating.remove(operation.player());
            if (closed) {
                return;
            }
            if (error != null) {
                failUnlessBusy(error);
            } else {
                reservationsCancelled++;
                completeReservation(operation.request(), false, null);
                pollDelay = 0;
            }
        }));
    }

    private void completeReservation(UUID request, boolean reserved, Throwable error) {
        if (request == null) {
            return;
        }
        Reservation reservation = reservations.remove(request);
        if (reservation != null) {
            if (error == null) {
                reservation.result().complete(reserved);
            } else {
                reservation.result().completeExceptionally(error);
            }
        }
    }

    private void reportJournalFailure(Throwable error) {
        Throwable cause = underlying(error);
        if (cause instanceof IOException) {
            fail(cause);
        }
    }

    private void failUnlessBusy(Throwable error) {
        Throwable cause = underlying(error);
        if (!(cause instanceof BusyException)) {
            fail(cause);
        }
    }

    private static Throwable underlying(Throwable error) {
        while (error instanceof CompletionException && error.getCause() != null) {
            error = error.getCause();
        }
        return error;
    }

    private void fail(Throwable error) {
        if (failed || closed) {
            return;
        }
        failed = true;
        instantResaveNeeded.clear();
        lastFailureReason = error == null ? "Unknown error" : error.getClass().getSimpleName() + ": " + error.getMessage();
        LOGGER.error("Casinomon Royale paused its economy because a durable settlement cannot be verified", error);
        Throwable pauseError = error != null ? error : new IllegalStateException("Casinomon Royale economy is paused");
        for (Map.Entry<UUID, CompletableFuture<Void>> entry : new ArrayList<>(refunds.entrySet())) {
            if (!activeRefunds.contains(entry.getKey())) {
                refunds.remove(entry.getKey(), entry.getValue());
                entry.getValue().completeExceptionally(pauseError);
            }
        }
        for (UUID request : new ArrayList<>(reservations.keySet())) {
            completeReservation(request, false, pauseError);
        }
    }

    private void requireServerThread() {
        if (!server.isSameThread()) {
            throw new IllegalStateException("Casino economy must be accessed from the server thread");
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        instantResaveNeeded.clear();
        List<CompletableFuture<Void>> pendingRefunds = new ArrayList<>(refunds.values());
        refunds.clear();
        for (var result : pendingRefunds) {
            result.completeExceptionally(new IllegalStateException("Casinomon Royale economy is closing"));
        }
        for (UUID request : new ArrayList<>(reservations.keySet())) {
            completeReservation(request, false, new IllegalStateException("Casino economy is closing"));
        }
        if (checkpointWorker != null) {
            CompletableFuture<Void> journalClosed = new CompletableFuture<>();
            // Already accepted checkpoint work may still enqueue its journal confirmation.
            checkpointWorker.execute(() -> journal.closeAsync().whenComplete((ignored, error) -> {
                if (error == null) {
                    journalClosed.complete(null);
                } else {
                    journalClosed.completeExceptionally(error);
                }
            }));
            checkpointWorker.shutdown();
            boolean interrupted = false;
            try {
                journalClosed.get(CLOSE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (InterruptedException error) {
                interrupted = true;
            } catch (Exception error) {
                LOGGER.warn("Casinomon Royale journal shutdown did not finish cleanly", error);
            } finally {
                if (interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }
}
