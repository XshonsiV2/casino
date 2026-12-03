package com.xshonsi.cobbleroyale.service.table;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.game.common.RngService;
import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class CasinoServer {
    private final MinecraftServer server;
    private final Path configPath;
    private final RngService rng = RngService.secure();
    private final Map<UUID, TableSession> watchedTables = new HashMap<>();
    private final Map<UUID, Integer> sessionRounds = new HashMap<>();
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

    public RngService rng() {
        return rng;
    }

    public CasinoEconomy economy() {
        return economy;
    }

    public boolean canWager() {
        return !closing && !config.demoOnlyMode() && config.economyEnabled() && economy != null && economy.isAvailable();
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
            case STORAGE_FAILED, PAUSED -> "economy.storage_failed";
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

    void watch(UUID player, TableSession table) {
        TableSession previous = watchedTables.put(player, table);
        if (previous != null && previous != table) {
            previous.stopWatching(player);
        }
    }

    boolean isWatching(UUID player, TableSession table) {
        return watchedTables.get(player) == table;
    }

    void removeWatch(UUID player, TableSession table) {
        watchedTables.remove(player, table);
    }

    public void stopWatching(UUID player) {
        TableSession table = watchedTables.get(player);
        if (table != null) {
            table.stopWatching(player);
        }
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
            config = loaded;
            if (economy != null) {
                economy.setSettlementMode(loaded.settlementMode());
            }
            if (loaded.economyEnabled() && (economy == null || !economy.isAvailable())) {
                openEconomy(loaded);
            }
            source.sendSuccess(() -> CobbleRoyale.message("command.reload_success"), false);
        }));
    }

    public void close() {
        closing = true;
        watchedTables.clear();
        if (economy != null) {
            economy.close();
        }
    }
}
