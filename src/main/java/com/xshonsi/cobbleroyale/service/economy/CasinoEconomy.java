package com.xshonsi.cobbleroyale.service.economy;

import com.mojang.logging.LogUtils;
import com.xshonsi.cobbleroyale.service.economy.PlayerWitness.Witness;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal.Account;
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
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

/** World-scoped economy. The Minecraft state belongs to the server thread. */
public final class CasinoEconomy implements AutoCloseable {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int POLL_INTERVAL_TICKS = 20;

    private record Reservation(UUID round, UUID player, BigInteger amount, CompletableFuture<Boolean> result) {}

    private final MinecraftServer server;
    private final Path playerData;
    private final CobbleDollarsAdapter provider;
    private final CasinoJournal journal;
    private final ExecutorService checkpointWorker;
    private final Map<UUID, Reservation> reservations = new HashMap<>();
    private final Set<UUID> updating = new HashSet<>();
    private boolean polling;
    private int pollDelay;
    private volatile boolean failed;
    private volatile boolean closed;

    private CasinoEconomy(MinecraftServer server, Path playerData, CobbleDollarsAdapter provider, CasinoJournal journal) {
        this.server = server;
        this.playerData = playerData;
        this.provider = provider;
        this.journal = journal;
        this.checkpointWorker = journal == null ? null : Executors.newSingleThreadExecutor(task ->
            Thread.ofPlatform().name("Cobble Royale player checkpoints").unstarted(task));
    }

    public static CompletableFuture<CasinoEconomy> open(MinecraftServer server, boolean enabled) {
        Path playerData = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        CasinoEconomy unavailable = new CasinoEconomy(server, playerData, null, null);
        if (!enabled) {
            return CompletableFuture.completedFuture(unavailable);
        }
        CobbleDollarsAdapter adapter;
        try {
            adapter = CobbleDollarsAdapter.link(server);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            LOGGER.error("Cobble Royale cannot enable CobbleDollars operations", error);
            return CompletableFuture.completedFuture(unavailable);
        }
        Path journalFile = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("cobbleroyale-economy.journal");
        return CompletableFuture.runAsync(() -> {
            try {
                PlayerCheckpoint.requireSupportedDirectory(playerData);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }).thenCompose(ignored -> CasinoJournal.open(journalFile))
            .thenApply(journal -> new CasinoEconomy(server, playerData, adapter, journal))
            .exceptionally(error -> {
                LOGGER.error("Cobble Royale cannot verify its journal or player checkpoint directory", error);
                return unavailable;
            });
    }

    public boolean isAvailable() {
        return provider != null && !failed && !closed;
    }

    public BigInteger balance(ServerPlayer player) {
        requireServerThread();
        if (!isAvailable()) {
            throw new IllegalStateException("Cobble Royale economy is unavailable");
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

    public CompletableFuture<Boolean> reserve(UUID round, UUID request, ServerPlayer player, BigInteger amount) {
        requireServerThread();
        Objects.requireNonNull(round);
        Objects.requireNonNull(request);
        Objects.requireNonNull(amount);
        if (!isAvailable() || amount.signum() <= 0 || server.getPlayerList().getPlayer(player.getUUID()) != player) {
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
            return CompletableFuture.failedFuture(new IllegalStateException("Cobble Royale economy is unavailable"));
        }
        return journal.commitResult(round, encodedOutcome, payouts).whenComplete((ignored, error) -> {
            if (error != null) {
                server.execute(() -> reportJournalFailure(error));
            }
        });
    }

    public CompletableFuture<Void> refund(UUID round) {
        requireServerThread();
        if (journal == null) {
            return CompletableFuture.completedFuture(null);
        }
        return journal.refund(round).whenComplete((ignored, error) -> server.execute(() -> {
            if (error != null) {
                reportJournalFailure(error);
                return;
            }
            // The journal owns all refunds, including a debit that first becomes durable after closure.
            for (Map.Entry<UUID, Reservation> entry : new ArrayList<>(reservations.entrySet())) {
                if (entry.getValue().round().equals(round)) {
                    completeReservation(entry.getKey(), false, null);
                }
            }
            pollDelay = 0;
        }));
    }

    public void onJoin(ServerPlayer player) {
        requireServerThread();
        pollDelay = 0;
    }

    public void tick() {
        requireServerThread();
        if (!isAvailable() || polling || pollDelay-- > 0) {
            return;
        }
        pollDelay = POLL_INTERVAL_TICKS - 1;
        var onlinePlayers = server.getPlayerList().getPlayers().stream().map(ServerPlayer::getUUID).toList();
        if (onlinePlayers.isEmpty()) {
            return;
        }
        polling = true;
        journal.snapshot(onlinePlayers).whenComplete((snapshot, error) -> server.execute(() -> {
            polling = false;
            if (error != null) {
                fail(error);
            } else if (isAvailable()) {
                advance(snapshot);
            }
        }));
    }

    private void advance(Snapshot snapshot) {
        for (Map.Entry<UUID, Account> entry : snapshot.accounts().entrySet()) {
            UUID id = entry.getKey();
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null || updating.contains(id)) {
                continue;
            }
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
        if (witness.ambiguous() || witness.operation() < account.confirmedOperation()
            || witness.operation() != 0 && !journal.identity().equals(witness.journal())) {
            throw new IllegalStateException("Player economy witness conflicts with the journal for " + player.getUUID());
        }
        Operation next = account.pending().isEmpty() ? null : account.pending().getFirst();
        if (witness.operation() > account.confirmedOperation()) {
            if (next == null || witness.operation() != next.id()) {
                throw new IllegalStateException("Player economy witness identifies an unknown operation for " + player.getUUID());
            }
            confirmAfterCheckpoint(next, witness);
            return;
        }
        if (next == null) {
            return;
        }
        if (next.kind() == Kind.RESERVATION && (snapshot.roundClosed(next.round()) || !reservations.containsKey(next.request()))) {
            cancel(next);
            return;
        }

        BigInteger before = provider.balance(player);
        if (next.kind() == Kind.RESERVATION && before.compareTo(next.amount()) < 0) {
            cancel(next);
            return;
        }
        BigInteger after = next.kind() == Kind.RESERVATION ? before.subtract(next.amount()) : before.add(next.amount());
        Witness applied = new Witness(journal.identity(), next.id(), false);
        // Vanilla saves on this thread, so it cannot capture only one of these two writes.
        witnessHolder.cobbleroyale$setWitness(new Witness(journal.identity(), next.id(), true));
        provider.writeBalance(player, after);
        if (!provider.balance(player).equals(after)) {
            throw new IllegalStateException("CobbleDollars reported an unexpected balance after authorized mutation");
        }
        witnessHolder.cobbleroyale$setWitness(applied);
        confirmAfterCheckpoint(next, applied);
    }

    private void confirmAfterCheckpoint(Operation operation, Witness witness) {
        updating.add(operation.player());
        CompletableFuture.supplyAsync(() -> {
            try {
                return PlayerCheckpoint.isDurable(playerData, operation.player(), witness);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }, checkpointWorker).thenCompose(durable -> durable
            ? journal.confirm(operation.id()).thenApply(ignored -> true)
            : CompletableFuture.completedFuture(false)
        ).whenComplete((confirmed, error) -> server.execute(() -> {
            updating.remove(operation.player());
            if (closed) {
                return;
            }
            if (error != null) {
                fail(error);
            } else if (Boolean.TRUE.equals(confirmed)) {
                completeReservation(operation.request(), true, null);
                pollDelay = 0;
            }
        }));
    }

    private void cancel(Operation operation) {
        updating.add(operation.player());
        journal.cancelReservation(operation.id()).whenComplete((ignored, error) -> server.execute(() -> {
            updating.remove(operation.player());
            if (closed) {
                return;
            }
            if (error != null) {
                fail(error);
            } else {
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
        Throwable cause = error instanceof CompletionException ? error.getCause() : error;
        if (cause instanceof IOException) {
            fail(cause);
        }
    }

    private void fail(Throwable error) {
        if (failed || closed) {
            return;
        }
        failed = true;
        LOGGER.error("Cobble Royale paused its economy because a durable settlement cannot be verified", error);
        for (UUID request : new ArrayList<>(reservations.keySet())) {
            completeReservation(request, false, error);
        }
    }

    private void requireServerThread() {
        if (!server.isSameThread()) {
            throw new IllegalStateException("Casino economy must be accessed from the server thread");
        }
    }

    @Override
    public void close() {
        closed = true;
        for (UUID request : new ArrayList<>(reservations.keySet())) {
            completeReservation(request, false, new IllegalStateException("Casino economy is closing"));
        }
        if (checkpointWorker != null) {
            checkpointWorker.shutdown();
            journal.close();
        }
    }
}
