package com.xshonsi.cobbleroyale.merchant;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.xshonsi.cobbleroyale.CobbleRoyale;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Isolated durable operation ledger stored in <world>/data/cobbleroyale_merchants/operations.ndjson.
 * Never touches frozen CasinoJournal or player balance checkpoints.
 *
 * Implements the V3 fail-closed state machine:
 *   REQUESTED -> VALIDATED -> ECONOMY_PREPARED -> DEBIT_CONFIRMED -> DELIVERY_ATTEMPTED
 *   -> DELIVERY_CONFIRMED -> COMPLETED
 * Failure / recovery / freeze states:
 *   CANCELLED, COMPENSATION_PENDING, COMPENSATED, AMBIGUOUS_DEBIT, AMBIGUOUS_DELIVERY,
 *   MANUAL_REVIEW_REQUIRED
 */
public final class MerchantOperationLedger {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    public enum OperationState {
        REQUESTED(false),
        VALIDATED(false),
        ECONOMY_PREPARED(false),
        ITEM_PAYMENT_PENDING(false),
        ITEM_DELIVERY_PENDING(false),
        DEBIT_CONFIRMED(false),
        DELIVERY_ATTEMPTED(false),
        DELIVERY_CONFIRMED(false),
        COMPLETED(true),
        CANCELLED(true),
        COMPENSATION_PENDING(false),
        COMPENSATED(true),
        AMBIGUOUS_DEBIT(false),
        AMBIGUOUS_DELIVERY(false),
        MANUAL_REVIEW_REQUIRED(false);

        private final boolean terminal;

        OperationState(boolean terminal) {
            this.terminal = terminal;
        }

        public boolean terminal() {
            return terminal;
        }

        public boolean frozenForReview() {
            return this == AMBIGUOUS_DEBIT || this == AMBIGUOUS_DELIVERY || this == MANUAL_REVIEW_REQUIRED;
        }
    }

    public enum AdminResolutionAction {
        MARK_COMPLETED,
        REQUEST_REFUND,
        MARK_CANCELLED
    }

    public record OperationRecord(
            String operationId,
            String playerUuid,
            String sessionId,
            String merchantUuid,
            String roleKey,
            String offerId,
            int offerVersion,
            String tradeClass,
            long priceCd,
            String clientNonce,
            String rewardSpec,
            String deliveredEvidence,
            OperationState state,
            long updatedAtEpochMs,
            String note,
            long marketCycleId
    ) {
        public OperationRecord(String operationId, String playerUuid, String sessionId, String merchantUuid,
                               String roleKey, String offerId, int offerVersion, String tradeClass, long priceCd,
                               String clientNonce, String rewardSpec, String deliveredEvidence,
                               OperationState state, long updatedAtEpochMs, String note) {
            this(operationId, playerUuid, sessionId, merchantUuid, roleKey, offerId, offerVersion, tradeClass,
                    priceCd, clientNonce, rewardSpec, deliveredEvidence, state, updatedAtEpochMs, note, 0L);
        }

        public OperationRecord transition(OperationState next, String evidence, String nextNote) {
            return new OperationRecord(
                    operationId, playerUuid, sessionId, merchantUuid, roleKey, offerId, offerVersion,
                    tradeClass, priceCd, clientNonce, rewardSpec,
                    evidence != null ? evidence : deliveredEvidence,
                    next,
                    Instant.now().toEpochMilli(),
                    nextNote != null ? nextNote : note, marketCycleId);
        }
    }

    public record ReconciliationSummary(
            int totalLoaded,
            int cancelledBeforeDebit,
            int compensationQueued,
            int frozenAmbiguousDebit,
            int frozenAmbiguousDelivery,
            int finalizedConfirmed,
            int corruptLinesQuarantined
    ) {}

    private final Path directory;
    private final Path ledgerFile;
    private final Path quarantineFile;
    private final Map<String, OperationRecord> records = new LinkedHashMap<>();
    private final Map<String, String> intentKeyToOperationId = new LinkedHashMap<>();
    private final Map<Long, Map<String, Integer>> stockReservations = new HashMap<>();
    private int corruptLinesQuarantined;
    private boolean writeFailed;


    private MerchantOperationLedger(Path directory) {
        this.directory = directory;
        this.ledgerFile = directory.resolve("operations.ndjson");
        this.quarantineFile = directory.resolve("corrupt-lines.quarantine.log");
    }

    public static MerchantOperationLedger open(Path directory) throws IOException {
        Files.createDirectories(directory);
        MerchantOperationLedger ledger = new MerchantOperationLedger(directory);
        ledger.loadExisting();
        ledger.rebuildReservations();
        return ledger;
    }

    private void loadExisting() throws IOException {
        if (!Files.exists(ledgerFile)) {
            return;
        }
        List<String> lines = Files.readAllLines(ledgerFile, StandardCharsets.UTF_8);
        List<String> corrupt = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            if (line.isEmpty()) {
                continue;
            }
            try {
                OperationRecord rec = GSON.fromJson(line, OperationRecord.class);
                if (rec == null || rec.operationId() == null || rec.state() == null || rec.playerUuid() == null) {
                    corrupt.add("line " + (i + 1) + ": missing required fields -> " + line);
                    continue;
                }
                records.put(rec.operationId(), rec);
                intentKeyToOperationId.put(intentKey(rec.playerUuid(), rec.sessionId(), rec.offerId(), rec.clientNonce()), rec.operationId());
            } catch (JsonSyntaxException e) {
                corrupt.add("line " + (i + 1) + ": malformed JSON (" + e.getMessage() + ") -> " + line);
            }
        }
        if (!corrupt.isEmpty()) {
            corruptLinesQuarantined = corrupt.size();
            Files.writeString(quarantineFile,
                    String.join("\n", corrupt) + "\n",
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            CobbleRoyale.LOGGER.warn("Quarantined {} partial/corrupt merchant ledger line(s) into {}",
                    corrupt.size(), quarantineFile);
        }
    }

    public static String intentKey(String playerUuid, String sessionId, String offerId, String clientNonce) {
        return playerUuid + "|" + sessionId + "|" + offerId + "|" + (clientNonce == null ? "" : clientNonce);
    }

    public synchronized Optional<OperationRecord> findByIntent(String playerUuid, String sessionId, String offerId, String clientNonce) {
        if (clientNonce == null || clientNonce.isBlank()) {
            return Optional.empty();
        }
        String opId = intentKeyToOperationId.get(intentKey(playerUuid, sessionId, offerId, clientNonce));
        return opId == null ? Optional.empty() : Optional.ofNullable(records.get(opId));
    }

    public synchronized Optional<OperationRecord> find(String operationId) {
        return Optional.ofNullable(records.get(operationId));
    }

    public synchronized List<OperationRecord> allRecords() {
        return List.copyOf(records.values());
    }

    public synchronized List<OperationRecord> pendingCompensation() {
        return records.values().stream()
                .filter(r -> r.state() == OperationState.COMPENSATION_PENDING)
                .toList();
    }

    public synchronized List<OperationRecord> requiringManualReview() {
        return records.values().stream()
                .filter(r -> r.state().frozenForReview())
                .toList();
    }

    public synchronized boolean hasUnresolvedForPlayer(UUID playerUuid) {
        String key = playerUuid.toString();
        for (OperationRecord rec : records.values()) {
            if (key.equals(rec.playerUuid()) && !rec.state().terminal()) {
                return true;
            }
        }
        return false;
    }

    boolean hasQuarantinedRecords() {
        return corruptLinesQuarantined != 0;
    }

    public synchronized int reservedStock(long cycleId, String offerId) {
        return stockReservations.getOrDefault(cycleId, Map.of()).getOrDefault(offerId, 0);
    }

    private void rebuildReservations() {
        stockReservations.clear();
        records.values().forEach(record -> adjustReservation(record, 1));
    }

    private void adjustReservation(OperationRecord record, int change) {
        if (record == null || record.marketCycleId() == 0L || record.state() == OperationState.REQUESTED
                || record.state() == OperationState.CANCELLED || record.state() == OperationState.COMPENSATED) {
            return;
        }
        Map<String, Integer> counts = stockReservations.computeIfAbsent(record.marketCycleId(),
                ignored -> new HashMap<>());
        int count = counts.getOrDefault(record.offerId(), 0) + change;
        if (count == 0) {
            counts.remove(record.offerId());
            if (counts.isEmpty()) {
                stockReservations.remove(record.marketCycleId());
            }
        } else {
            counts.put(record.offerId(), count);
        }
    }

    /** Records a new durable state transition using fsynced atomic persistence. */
    public synchronized OperationRecord recordDurable(OperationRecord rec) throws IOException {
        if (writeFailed) {
            throw new IOException("Merchant ledger is unavailable after an unsuccessful durable write");
        }
        OperationRecord previous = records.put(rec.operationId(), rec);
        try {
            persistAtomicSnapshot();
        } catch (IOException error) {
            if (previous == null) {
                records.remove(rec.operationId());
            } else {
                records.put(rec.operationId(), previous);
            }
            throw error;
        }
        adjustReservation(previous, -1);
        adjustReservation(rec, 1);
        if (rec.clientNonce() != null && !rec.clientNonce().isBlank()) {
            intentKeyToOperationId.put(
                    intentKey(rec.playerUuid(), rec.sessionId(), rec.offerId(), rec.clientNonce()),
                    rec.operationId());
        }
        return rec;
    }

    /**
     * Fail-closed startup reconciliation after server restart or SIGKILL:
     * - REQUESTED / VALIDATED -> CANCELLED (no external debit attempted)
     * - ECONOMY_PREPARED -> AMBIGUOUS_DEBIT -> MANUAL_REVIEW_REQUIRED (frozen; never guesses debit outcome)
     * - DEBIT_CONFIRMED -> COMPENSATION_PENDING (debit proven durable, delivery never attempted -> safe single refund)
     * - DELIVERY_ATTEMPTED -> AMBIGUOUS_DELIVERY -> MANUAL_REVIEW_REQUIRED (frozen; never guesses delivery outcome)
     * - DELIVERY_CONFIRMED -> COMPLETED (delivery already proven; safe to finalize)
     * - COMPENSATION_PENDING / AMBIGUOUS_* / MANUAL_REVIEW_REQUIRED -> preserved untouched (never dropped or unlocked)
     */
    public synchronized ReconciliationSummary reconcileOnStartup() throws IOException {
        int cancelled = 0;
        int compQueued = 0;
        int ambigDebit = 0;
        int ambigDelivery = 0;
        int finalized = 0;
        boolean dirty = false;

        for (String opId : new ArrayList<>(records.keySet())) {
            OperationRecord rec = records.get(opId);
            switch (rec.state()) {
                case REQUESTED, VALIDATED -> {
                    records.put(opId, rec.transition(OperationState.CANCELLED, null,
                            "Startup reconciliation: interrupted prior to economy preparation"));
                    cancelled++;
                    dirty = true;
                }
                case ECONOMY_PREPARED -> {
                    records.put(opId, rec.transition(OperationState.AMBIGUOUS_DEBIT, null,
                            "Startup reconciliation: crash during economy debit window — frozen for manual review"));
                    records.put(opId, records.get(opId).transition(OperationState.MANUAL_REVIEW_REQUIRED, null,
                            "AMBIGUOUS_DEBIT: frozen fail-closed; do not auto-refund or auto-deliver"));
                    ambigDebit++;
                    dirty = true;
                }
                case DEBIT_CONFIRMED -> {
                    records.put(opId, rec.transition(OperationState.COMPENSATION_PENDING, null,
                            "Startup reconciliation: debit confirmed, delivery never attempted — queued for single refund"));
                    compQueued++;
                    dirty = true;
                }
                case DELIVERY_ATTEMPTED -> {
                    records.put(opId, rec.transition(OperationState.AMBIGUOUS_DELIVERY, null,
                            "Startup reconciliation: crash during delivery window — frozen for manual review"));
                    records.put(opId, records.get(opId).transition(OperationState.MANUAL_REVIEW_REQUIRED, null,
                            "AMBIGUOUS_DELIVERY: frozen fail-closed; do not auto-refund or auto-redeliver"));
                    ambigDelivery++;
                    dirty = true;
                }
                case DELIVERY_CONFIRMED -> {
                    records.put(opId, rec.transition(OperationState.COMPLETED, null,
                            "Startup reconciliation: delivery previously confirmed — finalized"));
                    finalized++;
                    dirty = true;
                }
                case COMPLETED, CANCELLED, COMPENSATED, COMPENSATION_PENDING,
                     AMBIGUOUS_DEBIT, AMBIGUOUS_DELIVERY, MANUAL_REVIEW_REQUIRED,
                     ITEM_PAYMENT_PENDING, ITEM_DELIVERY_PENDING -> {
                    // Preserved strictly intact; never delete pending or ambiguous records.
                }
            }
        }
        if (dirty) {
            persistAtomicSnapshot();
            rebuildReservations();
        }
        return new ReconciliationSummary(
                records.size(), cancelled, compQueued, ambigDebit, ambigDelivery, finalized, corruptLinesQuarantined);
    }

    /**
     * Audited, idempotent admin resolution for frozen MANUAL_REVIEW_REQUIRED operations.
     * Never writes player balances directly: REQUEST_REFUND transitions to COMPENSATION_PENDING
     * so the authorized CasinoEconomy.refund(opId) path executes once.
     */
    public synchronized OperationRecord resolveManualReview(
            String operationId, String actor, AdminResolutionAction action, String reason
    ) throws IOException {
        OperationRecord current = records.get(operationId);
        if (current == null) {
            throw new IllegalArgumentException("Unknown merchant operationId: " + operationId);
        }
        OperationState target = switch (action) {
            case MARK_COMPLETED -> OperationState.COMPLETED;
            case REQUEST_REFUND -> OperationState.COMPENSATION_PENDING;
            case MARK_CANCELLED -> OperationState.CANCELLED;
        };
        if (current.state() == target || (action == AdminResolutionAction.REQUEST_REFUND && current.state() == OperationState.COMPENSATED)) {
            return current; // Strictly idempotent
        }
        if (!current.state().frozenForReview()) {
            throw new IllegalStateException("Operation " + operationId + " is in state " + current.state() + " (not frozen for manual review)");
        }
        String auditNote = "Admin[" + actor + "] " + action + ": " + (reason == null ? "" : reason);
        return recordDurable(current.transition(target, null, auditNote));
    }

    private void persistAtomicSnapshot() throws IOException {
        StringBuilder sb = new StringBuilder();
        for (OperationRecord rec : records.values()) {
            sb.append(GSON.toJson(rec)).append('\n');
        }
        byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        Path tmp = directory.resolve("operations.ndjson.tmp");
        try (FileChannel ch = FileChannel.open(tmp,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer buf = ByteBuffer.wrap(bytes);
            while (buf.hasRemaining()) {
                ch.write(buf);
            }
            ch.force(true);
        }
        Files.move(tmp, ledgerFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        try {
            syncDirectory(directory);
        } catch (IOException failure) {
            // Rename may have succeeded, so future transitions must reopen the persisted ledger.
            writeFailed = true;
            throw failure;
        }
    }

    private static void syncDirectory(Path dir) throws IOException {
        try (FileChannel dirChannel = FileChannel.open(dir, StandardOpenOption.READ)) {
            dirChannel.force(true);
        }
    }

    public Path ledgerFile() {
        return ledgerFile;
    }

    public Map<String, OperationRecord> snapshotMap() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(records));
    }
}
