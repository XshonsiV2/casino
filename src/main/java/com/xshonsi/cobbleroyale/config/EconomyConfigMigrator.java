package com.xshonsi.cobbleroyale.config;

import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Explicit, confirmable administrative migration workflow converting a {@link MinigameFundingPolicy#PRACTICE}
 * or {@link MinigameFundingPolicy#CUSTOM} configuration to {@link MinigameFundingPolicy#DEFAULT_FUNDED}.
 *
 * <p>Guarantees:
 * <ul>
 *   <li>Requires explicit {@code inspect -> confirm <token>} bound to the requesting admin actor with expiration.</li>
 *   <li>Writes and SHA-256-verifies an atomic backup copy before updating {@code config/cobbleroyale.json}.</li>
 *   <li>Rejects confirmation fail-closed if the config file changed on disk between {@code inspect} and {@code confirm}.</li>
 *   <li>Never modifies balances, economy journal, world files, playerdata, statistics, {@code economyEnabled}, or {@code demoOnlyMode}.</li>
 * </ul>
 */
public final class EconomyConfigMigrator {
    public static final long CONFIRMATION_TTL_MILLIS = 60_000L;
    private static final int MAX_PENDING_TOKENS = 32;
    private static final DateTimeFormatter BACKUP_TS =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    public enum ChangeKind {
        UNCHANGED,
        ADDED,
        CHANGED,
        UNCONFIGURABLE
    }

    public record GameChange(
            MinigameId game,
            BigInteger beforeWager,
            BigInteger afterWager,
            ChangeKind kind
    ) {}

    public record InspectResult(
            boolean migrationNeeded,
            MinigameFundingPolicy currentPolicy,
            MinigameFundingPolicy targetPolicy,
            List<GameChange> changes,
            String token,
            long expiresAtMillis,
            boolean economyEnabled,
            boolean demoOnlyMode,
            String summaryText
    ) {
        public InspectResult {
            changes = List.copyOf(changes);
        }
    }

    public record ConfirmResult(
            boolean success,
            Path backupPath,
            CasinoConfig migratedConfig,
            List<GameChange> changes,
            String message
    ) {
        public ConfirmResult {
            changes = changes == null ? List.of() : List.copyOf(changes);
        }
    }

    private record PendingMigration(
            String token,
            String actorScopeKey,
            String originalConfigSha256,
            long expiresAtMillis
    ) {}

    private final SecureRandom rng = new SecureRandom();
    private final Map<String, PendingMigration> pending = new LinkedHashMap<>(16, 0.75F, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, PendingMigration> eldest) {
            return size() > MAX_PENDING_TOKENS;
        }
    };

    public synchronized InspectResult inspect(
            Path configPath, GrandStructurePlacer.ConfirmationActor actor, long nowMillis) throws IOException {
        Objects.requireNonNull(configPath, "configPath");
        Objects.requireNonNull(actor, "actor");
        pruneExpired(nowMillis);

        CasinoConfig current = CasinoConfig.load(configPath);
        CasinoConfig target = current.withDefaultFundedWagers();
        List<GameChange> changes = diff(current, target);

        boolean policyDiffers = current.minigameFundingPolicy() != MinigameFundingPolicy.DEFAULT_FUNDED;
        boolean wagersDiffer = !current.minigameWagers().equals(target.minigameWagers());
        boolean needed = policyDiffers || wagersDiffer;

        if (!needed) {
            String msg = "Casinomon Royale config is already in DEFAULT_FUNDED mode with canonical default wagers; no migration needed.";
            return new InspectResult(false, current.minigameFundingPolicy(), MinigameFundingPolicy.DEFAULT_FUNDED,
                    changes, null, 0L, current.economyEnabled(), current.demoOnlyMode(), msg);
        }

        String sha = sha256Hex(Files.readAllBytes(configPath));
        String token = generateToken();
        long expiresAt = nowMillis + CONFIRMATION_TTL_MILLIS;
        pending.put(token, new PendingMigration(token, actor.scopeKey(), sha, expiresAt));

        StringBuilder sb = new StringBuilder();
        sb.append("Migration preview: ")
                .append(current.minigameFundingPolicy()).append(" -> ").append(MinigameFundingPolicy.DEFAULT_FUNDED)
                .append(" (schema ").append(current.schemaVersion()).append(" -> ").append(CasinoConfig.SCHEMA).append(").");
        List<String> changedLabels = new ArrayList<>();
        List<String> unconfigurable = new ArrayList<>();
        for (GameChange c : changes) {
            switch (c.kind()) {
                case ADDED -> changedLabels.add(c.game().id() + ": practice -> " + c.afterWager() + " CD");
                case CHANGED -> changedLabels.add(c.game().id() + ": " + c.beforeWager() + " CD -> " + c.afterWager() + " CD");
                case UNCONFIGURABLE -> unconfigurable.add(c.game().id());
                case UNCHANGED -> { }
            }
        }
        if (!changedLabels.isEmpty()) {
            sb.append(" Games changing (").append(changedLabels.size()).append("): ")
                    .append(String.join(", ", changedLabels)).append(".");
        } else {
            sb.append(" All configured wagers already match defaults; only policy changes to DEFAULT_FUNDED.");
        }
        if (!unconfigurable.isEmpty()) {
            sb.append(" WARNING: cannot compute default wager under current limits for ")
                    .append(String.join(", ", unconfigurable))
                    .append(" (will report config_error until limits allow it).");
        }
        if (!current.economyEnabled()) {
            sb.append(" Note: economyEnabled=false will NOT be modified automatically.");
        }
        if (current.demoOnlyMode()) {
            sb.append(" Note: demoOnlyMode=true will NOT be modified automatically.");
        }
        sb.append(" Atomic config backup will be created; balances, journal, worlds, and statistics are untouched.")
                .append(" Run '/casino admin economy migrate-default-wagers confirm ")
                .append(token)
                .append("' within ").append(CONFIRMATION_TTL_MILLIS / 1000L).append("s to apply.");

        return new InspectResult(true, current.minigameFundingPolicy(), MinigameFundingPolicy.DEFAULT_FUNDED,
                changes, token, expiresAt, current.economyEnabled(), current.demoOnlyMode(), sb.toString());
    }

    public synchronized ConfirmResult confirm(
            Path configPath, GrandStructurePlacer.ConfirmationActor actor, String token, long nowMillis)
            throws IOException {
        Objects.requireNonNull(configPath, "configPath");
        Objects.requireNonNull(actor, "actor");
        pruneExpired(nowMillis);

        if (token == null || token.isBlank()) {
            return new ConfirmResult(false, null, null, List.of(),
                    "Missing migration confirmation token. Run '/casino admin economy migrate-default-wagers inspect' first.");
        }
        PendingMigration entry = pending.get(token);
        if (entry == null) {
            return new ConfirmResult(false, null, null, List.of(),
                    "Invalid or expired migration confirmation token. Run '/casino admin economy migrate-default-wagers inspect' again.");
        }
        if (!entry.actorScopeKey().equals(actor.scopeKey())) {
            return new ConfirmResult(false, null, null, List.of(),
                    "Confirmation token belongs to a different admin source. Run inspect from your own command source.");
        }
        if (nowMillis > entry.expiresAtMillis()) {
            pending.remove(token);
            return new ConfirmResult(false, null, null, List.of(),
                    "Migration confirmation token expired. Run '/casino admin economy migrate-default-wagers inspect' again.");
        }
        if (!Files.isRegularFile(configPath)) {
            pending.remove(token);
            return new ConfirmResult(false, null, null, List.of(),
                    "Configuration file no longer exists at " + configPath + ". Run inspect again.");
        }

        byte[] currentBytes = Files.readAllBytes(configPath);
        String currentSha = sha256Hex(currentBytes);
        if (!currentSha.equals(entry.originalConfigSha256())) {
            pending.remove(token);
            return new ConfirmResult(false, null, null, List.of(),
                    "Configuration file changed on disk since inspect. Migration aborted; run inspect again.");
        }

        CasinoConfig current = CasinoConfig.load(configPath);
        CasinoConfig target = current.withDefaultFundedWagers();
        List<GameChange> changes = diff(current, target);

        Path backupPath = createAtomicBackup(configPath, currentBytes, currentSha, nowMillis);
        CasinoConfig.write(configPath, target);
        pending.remove(token);

        long modifiedCount = changes.stream()
                .filter(c -> c.kind() == ChangeKind.ADDED || c.kind() == ChangeKind.CHANGED)
                .count();
        String msg = "Migrated minigameFundingPolicy to DEFAULT_FUNDED (" + modifiedCount
                + " games updated). Atomic backup saved at " + backupPath.getFileName()
                + " (reversible by restoring this backup and running /casino admin reload). "
                + "Balances, journal, worlds, and statistics were not modified.";
        return new ConfirmResult(true, backupPath, target, changes, msg);
    }

    private static List<GameChange> diff(CasinoConfig current, CasinoConfig target) {
        List<GameChange> changes = new ArrayList<>();
        for (MinigameId id : MinigameId.values()) {
            BigInteger before = current.minigameFundingPolicy() == MinigameFundingPolicy.PRACTICE
                    ? null : current.minigameWagers().get(id.id());
            BigInteger after = target.minigameWagers().get(id.id());
            ChangeKind kind;
            if (after == null) {
                kind = ChangeKind.UNCONFIGURABLE;
            } else if (before == null) {
                kind = ChangeKind.ADDED;
            } else if (!before.equals(after)) {
                kind = ChangeKind.CHANGED;
            } else {
                kind = ChangeKind.UNCHANGED;
            }
            changes.add(new GameChange(id, before, after, kind));
        }
        return changes;
    }

    private Path createAtomicBackup(Path configPath, byte[] originalBytes, String expectedSha, long nowMillis)
            throws IOException {
        Path parent = configPath.getParent();
        Files.createDirectories(parent);
        String stamp = BACKUP_TS.format(Instant.ofEpochMilli(nowMillis));
        String suffix = generateShortHex(4);
        Path backupPath = parent.resolve(configPath.getFileName() + ".bak-" + stamp + "-" + suffix);
        Path temp = Files.createTempFile(parent, "cobbleroyale-backup-", ".tmp");
        try {
            Files.write(temp, originalBytes);
            try {
                Files.move(temp, backupPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, backupPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        String verifiedSha = sha256Hex(Files.readAllBytes(backupPath));
        if (!expectedSha.equals(verifiedSha)) {
            throw new IOException("Atomic backup integrity verification failed for " + backupPath);
        }
        return backupPath;
    }

    private void pruneExpired(long nowMillis) {
        pending.values().removeIf(entry -> nowMillis > entry.expiresAtMillis());
    }

    private String generateToken() {
        return generateShortHex(12);
    }

    private String generateShortHex(int chars) {
        byte[] bytes = new byte[(chars + 1) / 2];
        rng.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes).substring(0, chars);
    }

    private static String sha256Hex(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
