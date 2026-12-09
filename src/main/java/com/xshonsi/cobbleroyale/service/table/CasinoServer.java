package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.config.EconomyConfigMigrator;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.world.GrandWorldgenRuntime;
import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class CasinoServer {
    private static final int MAX_TRACKED_SESSION_PLAYERS = 4096;
    private static final int GLOBAL_RATE_WINDOW_TICKS = 20;
    private static final int GLOBAL_MAX_ACTIONS_PER_WINDOW = 20;

    private static final class RateWindow {
        long windowStartTick;
        int count;
    }

    public record ClassicTableAuditEntry(
            String dimensionId,
            BlockPos pos,
            String variant,
            GameKind kind,
            boolean practiceMode,
            String providerState,
            String effectiveEconomicState
    ) {}

    public record ServerDiagnostics(
            int registeredTables,
            int activeTables,
            int stuckTables,
            int totalViewers,
            int totalSeated,
            long totalSnapshotsSent,
            CasinoEconomy.Diagnostics economy
    ) {}

    private final MinecraftServer server;
    private final Path configPath;
    private final EconomyConfigMigrator economyConfigMigrator = new EconomyConfigMigrator();
    private final RngService rng = RngService.secure();
    private final Set<SessionHandle> registeredTables = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<CasinoBlockEntity> loadedClassicTables = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<UUID, SessionHandle> watchedTables = new HashMap<>();
    private final Map<UUID, SessionHandle> seatedTables = new HashMap<>();
    private final Map<UUID, Integer> sessionRounds = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Integer> eldest) {
            return size() > MAX_TRACKED_SESSION_PLAYERS;
        }
    };
    private final Map<UUID, RateWindow> actionRateWindows = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, RateWindow> eldest) {
            return size() > MAX_TRACKED_SESSION_PLAYERS;
        }
    };
    private CasinoConfig config;
    private CasinoEconomy economy;
    private boolean economyOpening;
    private boolean closing;
    private boolean reloading;

    public CasinoServer(MinecraftServer server, CasinoConfig config, Path configPath) {
        this.server = server;
        this.config = config;
        this.configPath = configPath;
        openEconomy(config);
    }

    private void openEconomy(CasinoConfig target) {
        if (economyOpening || closing) {
            return;
        }
        economyOpening = true;
        CasinoEconomy.open(server, target.economyEnabled(), target.settlementMode()).whenComplete((opened, failure) ->
                server.execute(() -> {
                    economyOpening = false;
                    if (failure != null) {
                        CobbleRoyale.LOGGER.error("Casino economy failed to start", failure);
                        return;
                    }
                    if (closing) {
                        opened.close();
                        return;
                    }
                    CasinoEconomy previous = economy;
                    economy = opened;
                    economy.setSettlementMode(config.settlementMode());
                    if (previous != null && previous != opened) {
                        previous.close();
                    }
                    for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                        onJoin(player);
                    }
                }));
    }

    public CasinoConfig config() {
        return config;
    }

    public Path configPath() {
        return configPath;
    }

    public EconomyConfigMigrator economyConfigMigrator() {
        return economyConfigMigrator;
    }

    public void trackClassicTable(CasinoBlockEntity table) {
        if (!closing && table != null) {
            loadedClassicTables.add(table);
        }
    }

    public void untrackClassicTable(CasinoBlockEntity table) {
        if (table != null) {
            loadedClassicTables.remove(table);
        }
    }

    public String providerStateLabel() {
        if (!config.economyEnabled()) {
            return CasinoEconomy.Availability.DISABLED.name();
        }
        if (economy == null || economyOpening) {
            return "STARTING";
        }
        return economy.availability().name();
    }

    /**
     * Read-only audit of all loaded classic casino tables (compact, Grand Roulette, Grand Classic).
     * Never mutates PracticeMode or table state.
     */
    public List<ClassicTableAuditEntry> auditClassicTables() {
        String provider = providerStateLabel();
        List<ClassicTableAuditEntry> entries = new ArrayList<>();
        for (CasinoBlockEntity table : List.copyOf(loadedClassicTables)) {
            if (table.isRemoved() || !(table.getLevel() instanceof ServerLevel level)) {
                loadedClassicTables.remove(table);
                continue;
            }
            String dim = level.dimension().location().toString();
            String variant = table.isGrandClassicV3() ? "grand_classic"
                    : table.isGrand() ? "grand_roulette" : "compact";
            boolean practiceFlag = table.practiceMode();
            String effective = resolveEffectiveClassicEconomicState(practiceFlag);
            entries.add(new ClassicTableAuditEntry(
                    dim, table.getBlockPos().immutable(), variant, table.kind(), practiceFlag, provider, effective));
        }
        entries.sort(Comparator.comparing(ClassicTableAuditEntry::dimensionId)
                .thenComparingInt(e -> e.pos().getX())
                .thenComparingInt(e -> e.pos().getY())
                .thenComparingInt(e -> e.pos().getZ()));
        return List.copyOf(entries);
    }

    public String resolveEffectiveClassicEconomicState(boolean tablePracticeMode) {
        if (config.demoOnlyMode()) {
            return "PRACTICE_DEMO_ONLY";
        }
        if (tablePracticeMode) {
            return "PRACTICE_TABLE_FLAG";
        }
        if (canWager()) {
            return "FUNDED_COBBLEDOLLARS";
        }
        return switch (unavailableReasonKey()) {
            case "economy.disabled" -> "BLOCKED_ECONOMY_DISABLED";
            case "economy.starting" -> "BLOCKED_STARTING";
            case "economy.provider_missing" -> "BLOCKED_PROVIDER_MISSING";
            case "economy.provider_incompatible" -> "BLOCKED_PROVIDER_INCOMPATIBLE";
            case "economy.storage_failed" -> "BLOCKED_STORAGE_FAILED";
            case "economy.paused" -> "BLOCKED_PAUSED";
            default -> "BLOCKED_UNAVAILABLE";
        };
    }

    public void applyLoadedConfig(CasinoConfig loaded) {
        config = loaded;
        GrandWorldgenRuntime.setActiveConfig(loaded);
        if (economy != null) {
            economy.setSettlementMode(loaded.settlementMode());
        }
        if (loaded.economyEnabled() && canReopenEconomy()) {
            openEconomy(loaded);
        }
    }

    public RngService rng() {
        return rng;
    }

    public CasinoEconomy economy() {
        return economy;
    }

    public boolean canWager() {
        return !closing && !config.demoOnlyMode() && config.economyEnabled() && economy != null && economy.isAvailable();
    }

    /** Global bounded per-player action rate limiter (20 actions / 20 ticks across all tables). */
    public boolean allowPlayerAction(UUID playerId, long serverTick) {
        if (playerId == null || closing) {
            return false;
        }
        RateWindow window = actionRateWindows.computeIfAbsent(playerId, ignored -> {
            RateWindow w = new RateWindow();
            w.windowStartTick = serverTick;
            return w;
        });
        if (serverTick - window.windowStartTick >= GLOBAL_RATE_WINDOW_TICKS || serverTick < window.windowStartTick) {
            window.windowStartTick = serverTick;
            window.count = 1;
            return true;
        }
        if (window.count >= GLOBAL_MAX_ACTIONS_PER_WINDOW) {
            return false;
        }
        window.count++;
        return true;
    }

    public boolean isSessionLimitReached(UUID player) {
        int limit = config.maxRoundsPerSession();
        return limit > 0 && sessionRounds.getOrDefault(player, 0) >= limit;
    }

    public void recordRealRound(UUID player) {
        if (config.maxRoundsPerSession() > 0) {
            sessionRounds.merge(player, 1, Integer::sum);
        }
    }

    public String unavailableReasonKey() {
        if (config.demoOnlyMode()) {
            return "practice.active";
        }
        if (!config.economyEnabled()) {
            return "economy.disabled";
        }
        if (economy == null || economyOpening) {
            return "economy.starting";
        }
        return switch (economy.availability()) {
            case DISABLED -> "economy.disabled";
            case PROVIDER_UNAVAILABLE -> "economy.provider_missing";
            case PROVIDER_INCOMPATIBLE -> "economy.provider_incompatible";
            case STORAGE_FAILED -> "economy.storage_failed";
            case PAUSED -> "economy.paused";
            case AVAILABLE, CLOSED -> "economy.unavailable";
        };
    }

    public void tick() {
        if (economy != null && !closing) {
            economy.tick();
        }
    }

    public void onJoin(ServerPlayer player) {
        if (economy != null && !closing) {
            economy.onJoin(player);
        }
    }

    public void onDisconnect(ServerPlayer player) {
        ServerPlayer current = server.getPlayerList().getPlayer(player.getUUID());
        if (current != null && current != player) {
            return;
        }
        onPlayerLeave(player.getUUID());
        if (economy != null) {
            economy.onDisconnect(player.getUUID());
        }
    }

    void registerTable(SessionHandle table) {
        registeredTables.add(table);
    }

    void unregisterTable(SessionHandle table) {
        registeredTables.remove(table);
    }

    void watch(UUID player, SessionHandle table) {
        SessionHandle previous = watchedTables.put(player, table);
        if (previous != null && previous != table) {
            previous.stopWatching(player);
        }
    }

    boolean isWatching(UUID player, SessionHandle table) {
        return watchedTables.get(player) == table;
    }

    void removeWatch(UUID player, SessionHandle table) {
        watchedTables.remove(player, table);
    }

    boolean prepareSeat(UUID player, SessionHandle target) {
        SessionHandle previous = seatedTables.get(player);
        if (previous != null && previous != target) {
            if (!previous.tryReleaseSeat(player)) {
                return false;
            }
        }
        return true;
    }

    void recordSeat(UUID player, SessionHandle table) {
        seatedTables.put(player, table);
    }

    void removeSeat(UUID player, SessionHandle table) {
        seatedTables.remove(player, table);
    }

    public void stopWatching(UUID player) {
        SessionHandle table = watchedTables.get(player);
        if (table != null) {
            table.stopWatching(player);
        }
    }

    /** Immediately detaches viewer and seat state when a player disconnects or changes dimension. */
    public void onPlayerLeave(UUID player) {
        stopWatching(player);
        SessionHandle seated = seatedTables.get(player);
        if (seated != null) {
            seated.onPlayerLeave(player);
        }
    }

    public CompletableFuture<ServerDiagnostics> diagnostics() {
        int registered = registeredTables.size();
        int active = 0;
        int stuck = 0;
        long snapshots = 0L;
        for (SessionHandle session : registeredTables) {
            if (session.isActiveForDiagnostics()) {
                active++;
            }
            if (session.isStuckForDiagnostics()) {
                stuck++;
            }
            snapshots += session.snapshotsSent();
        }
        int viewerCount = watchedTables.size();
        int seatedCount = seatedTables.size();
        final int finalActive = active;
        final int finalStuck = stuck;
        final long finalSnapshots = snapshots;
        if (economy == null) {
            return CompletableFuture.completedFuture(new ServerDiagnostics(
                    registered, finalActive, finalStuck, viewerCount, seatedCount, finalSnapshots, null));
        }
        return economy.diagnostics().thenApply(ecoDiag -> new ServerDiagnostics(
                registered, finalActive, finalStuck, viewerCount, seatedCount, finalSnapshots, ecoDiag));
    }

    /**
     * Safely recovers only tables confirmed to be stuck (e.g. funding/saving watchdog expired or
     * active round with zero online seated players). Refunds uncommitted rounds via the journal.
     */
    public int recoverStuckTables() {
        int recovered = 0;
        for (SessionHandle session : new ArrayList<>(registeredTables)) {
            if (session.recoverIfStuck()) {
                recovered++;
            }
        }
        return recovered;
    }

    public int registeredTableCount() {
        return registeredTables.size();
    }

    public long totalSnapshotsSent() {
        long total = 0L;
        for (SessionHandle session : registeredTables) {
            total += session.snapshotsSent();
        }
        return total;
    }

    public void reload(CommandSourceStack source) {
        if (reloading) {
            source.sendFailure(CobbleRoyale.message("command.reload_busy"));
            return;
        }
        reloading = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                return CasinoConfig.load(configPath);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }).whenComplete((loaded, failure) -> server.execute(() -> {
            reloading = false;
            if (failure != null) {
                CobbleRoyale.LOGGER.warn("Casino configuration reload failed", failure);
                source.sendFailure(CobbleRoyale.message("command.reload_failure"));
                return;
            }
            applyLoadedConfig(loaded);
            source.sendSuccess(() -> CobbleRoyale.message("command.reload_success"), false);
        }));
    }

    private boolean canReopenEconomy() {
        return economy == null || switch (economy.availability()) {
            case DISABLED, PROVIDER_UNAVAILABLE, STORAGE_FAILED -> true;
            case AVAILABLE, PROVIDER_INCOMPATIBLE, PAUSED, CLOSED -> false;
        };
    }

    public void close() {
        closing = true;
        for (SessionHandle session : List.copyOf(registeredTables)) {
            session.close();
        }
        registeredTables.clear();
        loadedClassicTables.clear();
        watchedTables.clear();
        seatedTables.clear();
        if (economy != null) {
            economy.close();
        }
    }
}
