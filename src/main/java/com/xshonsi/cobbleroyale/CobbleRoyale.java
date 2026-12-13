package com.xshonsi.cobbleroyale;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.game.v3.core.V3MinigameBootstrap;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoTableProtection;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.IronTailDisplay;
import com.xshonsi.cobbleroyale.mc.block.CasinoEffects;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandMultiblockCleanupLedger;
import com.xshonsi.cobbleroyale.mc.net.CasinoNetworking;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameNetworking;
import com.xshonsi.cobbleroyale.merchant.MerchantModule;
import com.xshonsi.cobbleroyale.mc.world.GrandMerchantStations;
import com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog;
import com.xshonsi.cobbleroyale.mc.world.GrandStructurePlacer;
import com.xshonsi.cobbleroyale.mc.world.GrandWorldgen;
import com.xshonsi.cobbleroyale.mc.world.GrandWorldgenRuntime;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Rotation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

public final class CobbleRoyale implements ModInitializer {
    public static final String ID = "cobbleroyale";
    public static final Logger LOGGER = LoggerFactory.getLogger(ID);
    private static final Map<MinecraftServer, CasinoServer> SERVERS = new IdentityHashMap<>();

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    public static CasinoServer runtime(MinecraftServer server) {
        return SERVERS.get(server);
    }

    public static String modVersion() {
        return FabricLoader.getInstance().getModContainer(ID)
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }

    @Override
    public void onInitialize() {
        LOGGER.info("Initializing Casinomon Royale v{}", modVersion());
        Path configPath = FabricLoader.getInstance().getConfigDir().resolve(ID + ".json");
        CasinoBlocks.initialize();
        IronTailDisplay.initialize();
        V3MinigameBootstrap.initialize();
        CasinoEffects.initialize();
        MerchantModule.initialize();
        GrandWorldgen.initialize();
        GrandWorldgenRuntime.setActiveConfig(readConfig(configPath));
        CasinoNetworking.registerServer(CobbleRoyale::onAction);
        MinigameNetworking.registerServer(CobbleRoyale::onMinigameAction);
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            CasinoConfig config = readConfig(configPath);
            GrandWorldgenRuntime.setActiveConfig(config);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            CasinoConfig config = readConfig(configPath);
            GrandWorldgenRuntime.setActiveConfig(config);
            SERVERS.put(server, new CasinoServer(server, config, configPath));
            GrandStructurePlacer.inspectStartupInFlightMarker(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            CasinoServer runtime = runtime(server);
            if (runtime != null) {
                runtime.close();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            SERVERS.remove(server);
            GrandWorldgenRuntime.setActiveConfig(CasinoConfig.defaults());
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            CasinoServer runtime = runtime(server);
            if (runtime != null) {
                runtime.tick();
            }
        });
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> {
            CasinoServer runtime = runtime(server);
            if (runtime != null) {
                runtime.onJoin(listener.player);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
            CasinoServer runtime = runtime(server);
            if (runtime != null) {
                runtime.onDisconnect(listener.player);
            }
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> onPlayerLeave(player));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity instanceof ServerPlayer player) {
                onPlayerLeave(player);
            }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> onPlayerLeave(oldPlayer));
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (CasinoTableProtection.canRemove(world, pos, state)) {
                return true;
            }
            player.displayClientMessage(Component.translatable("casino.cobbleroyale.wager.pending"), true);
            return false;
        });
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> GrandMultiblockCleanupLedger.onChunkLoad(world, chunk.getPos()));
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, world) -> {
            if (blockEntity instanceof CasinoBlockEntity table) {
                CasinoServer runtime = runtime(world.getServer());
                if (runtime != null) {
                    runtime.trackClassicTable(table);
                }
            }
        });
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, world) -> {
            if (blockEntity instanceof CasinoBlockEntity table) {
                CasinoServer runtime = runtime(world.getServer());
                if (runtime != null) {
                    runtime.untrackClassicTable(table);
                }
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            dispatcher.register(Commands.literal("casino")
                    .executes(context -> {
                        context.getSource().sendSuccess(() -> message("command.help"), false);
                        return Command.SINGLE_SUCCESS;
                    })
                    .then(Commands.literal("balance").executes(context -> {
                        ServerPlayer player = context.getSource().getPlayerOrException();
                        MinecraftServer server = context.getSource().getServer();
                        CasinoServer runtime = runtime(server);
                        if (runtime == null || !runtime.canWager()) {
                            context.getSource().sendFailure(message(
                                    runtime == null ? "economy.unavailable" : runtime.unavailableReasonKey()));
                            return 0;
                        }
                        if (!runtime.allowPlayerAction(player.getUUID(), server.getTickCount())) {
                            context.getSource().sendFailure(message("action.invalid"));
                            return 0;
                        }
                        context.getSource().sendSuccess(
                                () -> message("balance", runtime.economy().balance(player).toString()), false);
                        return Command.SINGLE_SUCCESS;
                    }))
                    .then(Commands.literal("stats").executes(context -> {
                        ServerPlayer player = context.getSource().getPlayerOrException();
                        MinecraftServer server = context.getSource().getServer();
                        CasinoServer runtime = runtime(server);
                        if (runtime == null || runtime.economy() == null) {
                            context.getSource().sendFailure(message("economy.unavailable"));
                            return 0;
                        }
                        if (!runtime.allowPlayerAction(player.getUUID(), server.getTickCount())) {
                            context.getSource().sendFailure(message("action.invalid"));
                            return 0;
                        }
                        runtime.economy().statistics(player.getUUID()).whenComplete((stats, failure) ->
                                server.execute(() -> {
                                    if (failure != null) {
                                        context.getSource().sendFailure(message("economy.unavailable"));
                                    } else {
                                        context.getSource().sendSuccess(() -> message("stats.summary",
                                                Long.toString(stats.rounds()), stats.wagered().toString(),
                                                stats.paid().toString()), false);
                                    }
                                }));
                        return Command.SINGLE_SUCCESS;
                    }))
                    .then(Commands.literal("admin").requires(CobbleRoyale::hasAdminPermission)
                            .then(Commands.literal("reload").executes(context -> {
                                CasinoServer runtime = runtime(context.getSource().getServer());
                                if (runtime == null) {
                                    return 0;
                                }
                                runtime.reload(context.getSource());
                                return Command.SINGLE_SUCCESS;
                            }))
                            .then(Commands.literal("status").executes(context -> {
                                CasinoServer runtime = runtime(context.getSource().getServer());
                                if (runtime == null) {
                                    return 0;
                                }
                                CasinoConfig cfg = runtime.config();
                                String disabled = cfg.disabledGames().isEmpty()
                                        ? "-" : String.join(", ", cfg.disabledGames());
                                context.getSource().sendSuccess(() -> message("command.status",
                                        Boolean.toString(runtime.canWager()),
                                        cfg.settlementMode().name(),
                                        Boolean.toString(cfg.demoOnlyMode()),
                                        cfg.defaultPokerAiProfile().id(),
                                        disabled), false);
                                return Command.SINGLE_SUCCESS;
                            }))
                            .then(Commands.literal("diagnostics").executes(context -> {
                                MinecraftServer server = context.getSource().getServer();
                                CasinoServer runtime = runtime(server);
                                if (runtime == null) {
                                    return 0;
                                }
                                runtime.diagnostics().whenComplete((diag, failure) -> server.execute(() -> {
                                    if (failure != null) {
                                        context.getSource().sendFailure(message("economy.unavailable"));
                                        return;
                                    }
                                    var eco = diag.economy();
                                    String ecoState = eco == null ? "NONE" : eco.availability().name();
                                    int pendingOps = eco != null && eco.journal() != null ? eco.journal().pendingOperations() : 0;
                                    int committed = eco != null && eco.journal() != null ? eco.journal().committedRounds() : 0;
                                    int refunded = eco != null && eco.journal() != null ? eco.journal().refundedRounds() : 0;
                                    Component lastErr = eco == null || eco.lastFailure() == null
                                            ? Component.literal("-") : message("command.diagnostics_log");
                                    context.getSource().sendSuccess(() -> message("command.diagnostics",
                                            Integer.toString(diag.registeredTables()),
                                            Integer.toString(diag.activeTables()),
                                            Integer.toString(diag.stuckTables()),
                                            Integer.toString(diag.totalSeated()),
                                            Integer.toString(diag.totalViewers()),
                                            ecoState,
                                            Integer.toString(pendingOps),
                                            Integer.toString(committed),
                                            Integer.toString(refunded),
                                            lastErr), false);
                                    if (eco != null) {
                                        var timing = eco.instantSaves();
                                        long meanMicros = timing.count() == 0 ? 0 : timing.totalNanos() / timing.count() / 1000;
                                        context.getSource().sendSuccess(() -> message("command.economy_metrics",
                                                eco.admittedJournalActions(), eco.pendingRefunds(), eco.updatingPlayers(),
                                                timing.count(), meanMicros, timing.maxNanos() / 1000), false);
                                    }
                                }));
                                return Command.SINGLE_SUCCESS;
                            }))
                            .then(Commands.literal("recover").executes(context -> {
                                CasinoServer runtime = runtime(context.getSource().getServer());
                                if (runtime == null) {
                                    return 0;
                                }
                                int recovered = runtime.recoverStuckTables();
                                context.getSource().sendSuccess(
                                        () -> message("command.recover", Integer.toString(recovered)), true);
                                return Command.SINGLE_SUCCESS;
                            }))
                            .then(Commands.literal("compact").executes(context -> {
                                MinecraftServer server = context.getSource().getServer();
                                CasinoServer runtime = runtime(server);
                                if (runtime == null || runtime.economy() == null) {
                                    context.getSource().sendFailure(message("economy.unavailable"));
                                    return 0;
                                }
                                runtime.economy().compactJournal().whenComplete((res, failure) -> server.execute(() -> {
                                    if (failure != null) {
                                        LOGGER.error("Admin journal compaction failed", failure);
                                        context.getSource().sendFailure(message("economy.failed"));
                                    } else if (!res.compacted()) {
                                        context.getSource().sendFailure(Component.literal("Journal compaction skipped: " + res.reason()));
                                    } else {
                                        LOGGER.info("Admin compacted casino journal: {} -> {} bytes",
                                                res.bytesBefore(), res.bytesAfter());
                                        context.getSource().sendSuccess(() -> Component.literal(
                                                "Compacted casino journal (" + res.bytesBefore() + " -> " + res.bytesAfter() + " bytes)"), true);
                                    }
                                }));
                                return Command.SINGLE_SUCCESS;
                            }))
                            .then(Commands.literal("economy")
                                    .then(Commands.literal("migrate-default-wagers")
                                            .then(Commands.literal("inspect").executes(context ->
                                                    inspectDefaultWagersMigration(context.getSource())))
                                            .then(Commands.literal("confirm")
                                                    .then(Commands.argument("token", StringArgumentType.word())
                                                            .executes(context -> confirmDefaultWagersMigration(
                                                                    context.getSource(),
                                                                    StringArgumentType.getString(context, "token"))))))
                                    .then(Commands.literal("tables").executes(context ->
                                            auditClassicTablesCommand(context.getSource()))))
                            .then(Commands.literal("structure")
                                    .then(Commands.literal("list").executes(context -> {
                                        String ids = String.join(", ", GrandStructureCatalog.STRUCTURE_IDS);
                                        context.getSource().sendSuccess(() -> Component.literal("Casinomon Royale structures: " + ids), false);
                                        return Command.SINGLE_SUCCESS;
                                    }))
                                    .then(Commands.literal("status").executes(context -> {
                                        CasinoServer runtime = runtime(context.getSource().getServer());
                                        boolean natGen = runtime != null && GrandStructurePlacer.isNaturalGenerationEnabled(runtime.config());
                                        var incidents = GrandStructurePlacer.recentIncidents();
                                        StringBuilder msg = new StringBuilder();
                                        msg.append("Structure engine: naturalGen=").append(natGen)
                                                .append(", incidents=").append(incidents.size());
                                        if (!incidents.isEmpty()) {
                                            var latest = incidents.get(incidents.size() - 1);
                                            msg.append(" | latest=").append(latest.outcome())
                                                    .append(" ").append(latest.operation())
                                                    .append(" ").append(latest.structureId())
                                                    .append(" @ ").append(latest.origin().toShortString())
                                                    .append(" (").append(latest.incidentId()).append(")");
                                        }
                                        String text = msg.toString();
                                        context.getSource().sendSuccess(() -> Component.literal(text), false);
                                        return Command.SINGLE_SUCCESS;
                                    }))
                                    .then(Commands.literal("inspect")
                                            .then(Commands.literal("salon_royale")
                                                    .executes(ctx -> inspectGrandStructure(ctx.getSource(), "salon_royale",
                                                            BlockPos.containing(ctx.getSource().getPosition())))
                                                    .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                                            .executes(ctx -> inspectGrandStructure(ctx.getSource(), "salon_royale",
                                                                    BlockPosArgument.getLoadedBlockPos(ctx, "origin")))))
                                            .then(Commands.literal("grand_royale_palace")
                                                    .executes(ctx -> inspectGrandStructure(ctx.getSource(), "grand_royale_palace",
                                                            BlockPos.containing(ctx.getSource().getPosition())))
                                                    .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                                            .executes(ctx -> inspectGrandStructure(ctx.getSource(), "grand_royale_palace",
                                                                    BlockPosArgument.getLoadedBlockPos(ctx, "origin"))))))
                                    .then(Commands.literal("place").requires(CobbleRoyale::hasStructureAdminPermission)
                                            .then(Commands.literal("salon_royale")
                                                    .executes(ctx -> placeGrandStructure(ctx.getSource(), "salon_royale",
                                                            BlockPos.containing(ctx.getSource().getPosition())))
                                                    .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                                            .executes(ctx -> placeGrandStructure(ctx.getSource(), "salon_royale",
                                                                    BlockPosArgument.getLoadedBlockPos(ctx, "origin")))))
                                            .then(Commands.literal("grand_royale_palace")
                                                    .executes(ctx -> placeGrandStructure(ctx.getSource(), "grand_royale_palace",
                                                            BlockPos.containing(ctx.getSource().getPosition())))
                                                    .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                                            .executes(ctx -> placeGrandStructure(ctx.getSource(), "grand_royale_palace",
                                                                    BlockPosArgument.getLoadedBlockPos(ctx, "origin"))))))
                                    .then(Commands.literal("remove").requires(CobbleRoyale::hasStructureAdminPermission)
                                            .then(Commands.literal("salon_royale")
                                                    .executes(ctx -> removeGrandStructure(ctx.getSource(), "salon_royale",
                                                            BlockPos.containing(ctx.getSource().getPosition())))
                                                    .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                                            .executes(ctx -> removeGrandStructure(ctx.getSource(), "salon_royale",
                                                                    BlockPosArgument.getLoadedBlockPos(ctx, "origin")))))
                                            .then(Commands.literal("grand_royale_palace")
                                                    .executes(ctx -> removeGrandStructure(ctx.getSource(), "grand_royale_palace",
                                                            BlockPos.containing(ctx.getSource().getPosition())))
                                                    .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                                            .executes(ctx -> removeGrandStructure(ctx.getSource(), "grand_royale_palace",
                                                                    BlockPosArgument.getLoadedBlockPos(ctx, "origin"))))))
                                    .then(Commands.literal("merchants").requires(CobbleRoyale::hasStructureAdminPermission)
                                            .then(Commands.argument("casino", StringArgumentType.word())
                                                    .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                                            .then(Commands.argument("rotation", StringArgumentType.word())
                                                                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                                            Arrays.stream(Rotation.values())
                                                                                    .map(Enum::name), builder))
                                                                    .executes(CobbleRoyale::retrofitGrandMerchants)))))
                                    .then(Commands.literal("confirm").requires(CobbleRoyale::hasStructureAdminPermission)
                                            .then(Commands.argument("token", StringArgumentType.word())
                                                    .executes(ctx -> confirmGrandStructure(ctx.getSource(),
                                                            StringArgumentType.getString(ctx, "token"))))))));
        });
    }

    private static boolean hasAdminPermission(net.minecraft.commands.CommandSourceStack source) {
        CasinoServer runtime = runtime(source.getServer());
        int required = runtime == null ? CasinoConfig.DEFAULT_ADMIN_PERMISSION_LEVEL
                : runtime.config().adminPermissionLevel();
        return source.hasPermission(required);
    }

    private static boolean hasStructureAdminPermission(net.minecraft.commands.CommandSourceStack source) {
        CasinoServer runtime = runtime(source.getServer());
        int required = runtime == null ? CasinoConfig.DEFAULT_STRUCTURE_ADMIN_PERMISSION_LEVEL
                : runtime.config().structureAdminPermissionLevel();
        return source.hasPermission(required);
    }

    private static int retrofitGrandMerchants(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        var source = context.getSource();
        var spec = GrandStructureCatalog.byId(StringArgumentType.getString(context, "casino"));
        if (spec == null) {
            source.sendFailure(Component.literal("Unknown casino structure."));
            return 0;
        }
        Rotation rotation;
        try {
            rotation = Rotation.valueOf(StringArgumentType.getString(context, "rotation"));
        } catch (IllegalArgumentException invalid) {
            source.sendFailure(Component.literal("Unknown rotation. Use command suggestions to select one."));
            return 0;
        }
        var stations = GrandMerchantStations.retrofit(source.getLevel(), spec,
                BlockPosArgument.getLoadedBlockPos(context, "origin"), rotation);
        if (stations.isEmpty()) {
            source.sendFailure(Component.literal("Casino reception not found. Check the origin, rotation and loaded chunks."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Royale merchant stations " + stations), true);
        return (int) stations.values().stream().filter(result -> result == GrandMerchantStations.Result.PLACED).count();
    }

    private static GrandStructurePlacer.ConfirmationActor confirmationActorOf(
            net.minecraft.commands.CommandSourceStack source) {
        return GrandStructurePlacer.ConfirmationActor.from(source);
    }

    private static long maxStructureVolume(net.minecraft.commands.CommandSourceStack source) {
        CasinoServer runtime = runtime(source.getServer());
        return runtime == null ? CasinoConfig.DEFAULT_MAX_STRUCTURE_PLACEMENT_VOLUME
                : runtime.config().maxStructurePlacementVolume();
    }

    private static int inspectDefaultWagersMigration(net.minecraft.commands.CommandSourceStack source) {
        CasinoServer runtime = runtime(source.getServer());
        if (runtime == null) {
            return 0;
        }
        try {
            var report = runtime.economyConfigMigrator().inspect(
                    runtime.configPath(), confirmationActorOf(source), System.currentTimeMillis());
            source.sendSuccess(() -> Component.literal(report.summaryText()), false);
            return Command.SINGLE_SUCCESS;
        } catch (IOException | RuntimeException error) {
            LOGGER.warn("Admin economy migration inspect failed", error);
            source.sendFailure(Component.literal("Failed to inspect casino config for default-wager migration: " + error.getMessage()));
            return 0;
        }
    }

    private static int confirmDefaultWagersMigration(net.minecraft.commands.CommandSourceStack source, String token) {
        CasinoServer runtime = runtime(source.getServer());
        if (runtime == null) {
            return 0;
        }
        try {
            var result = runtime.economyConfigMigrator().confirm(
                    runtime.configPath(), confirmationActorOf(source), token, System.currentTimeMillis());
            if (!result.success()) {
                source.sendFailure(Component.literal(result.message()));
                return 0;
            }
            runtime.applyLoadedConfig(result.migratedConfig());
            LOGGER.info("Admin confirmed default-wagers migration: {}", result.message());
            source.sendSuccess(() -> Component.literal(result.message()), true);
            return Command.SINGLE_SUCCESS;
        } catch (IOException | RuntimeException error) {
            LOGGER.error("Admin economy migration confirm failed", error);
            source.sendFailure(Component.literal("Failed to apply default-wager migration: " + error.getMessage()));
            return 0;
        }
    }

    private static int auditClassicTablesCommand(net.minecraft.commands.CommandSourceStack source) {
        CasinoServer runtime = runtime(source.getServer());
        if (runtime == null) {
            return 0;
        }
        var entries = runtime.auditClassicTables();
        var cfg = runtime.config();
        source.sendSuccess(() -> Component.literal(
                "Classic tables audit (read-only): count=" + entries.size()
                        + " | provider=" + runtime.providerStateLabel()
                        + " | economyEnabled=" + cfg.economyEnabled()
                        + " | demoOnlyMode=" + cfg.demoOnlyMode()
                        + " | minigameFundingPolicy=" + cfg.minigameFundingPolicy()), false);
        for (var entry : entries) {
            String line = String.format(" - %s @ (%d, %d, %d) | kind=%s | variant=%s | PracticeMode=%s | provider=%s | effective=%s",
                    entry.dimensionId(), entry.pos().getX(), entry.pos().getY(), entry.pos().getZ(),
                    entry.kind().id(), entry.variant(), entry.practiceMode(),
                    entry.providerState(), entry.effectiveEconomicState());
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int inspectGrandStructure(net.minecraft.commands.CommandSourceStack source,
                                             String structureId, BlockPos origin) {
        GrandStructurePlacer.InspectionReport report = GrandStructurePlacer.inspect(
                source.getLevel(), origin, structureId, confirmationActorOf(source), maxStructureVolume(source));
        if (!report.valid()) {
            source.sendFailure(Component.literal(report.summaryText()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(report.summaryText()), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int placeGrandStructure(net.minecraft.commands.CommandSourceStack source,
                                           String structureId, BlockPos origin) {
        GrandStructurePlacer.PlacementResult result = GrandStructurePlacer.place(
                source.getLevel(), origin, structureId, confirmationActorOf(source), maxStructureVolume(source), false);
        if (!result.success()) {
            source.sendFailure(Component.literal(result.message()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(result.message()), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int removeGrandStructure(net.minecraft.commands.CommandSourceStack source,
                                            String structureId, BlockPos origin) {
        GrandStructurePlacer.PlacementResult result = GrandStructurePlacer.remove(
                source.getLevel(), origin, structureId, confirmationActorOf(source), maxStructureVolume(source), false);
        if (!result.success()) {
            source.sendFailure(Component.literal(result.message()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(result.message()), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int confirmGrandStructure(net.minecraft.commands.CommandSourceStack source, String token) {
        GrandStructurePlacer.PlacementResult result = GrandStructurePlacer.confirmAndExecute(
                source.getLevel(), confirmationActorOf(source), token, maxStructureVolume(source));
        if (!result.success()) {
            source.sendFailure(Component.literal(result.message()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(result.message()), true);
        return Command.SINGLE_SUCCESS;
    }

    private static void onPlayerLeave(ServerPlayer player) {
        CasinoServer runtime = runtime(player.serverLevel().getServer());
        if (runtime != null) {
            runtime.onPlayerLeave(player.getUUID());
        }
    }

    private static void onAction(ServerPlayer player, TableAction action) {
        if (!canAct(player)) {
            return;
        }
        var level = player.serverLevel();
        if (!level.isLoaded(action.pos()) || !CasinoBlockEntity.inRange(player, action.pos())) {
            return;
        }
        if (level.getBlockEntity(action.pos()) instanceof CasinoBlockEntity table) {
            table.onAction(player, action);
        }
    }

    private static void onMinigameAction(ServerPlayer player, MinigameActionPayload action) {
        if (!canAct(player)) {
            return;
        }
        var level = player.serverLevel();
        if (!level.isLoaded(action.pos()) || !MinigameBlockEntity.inRange(player, action.pos())) {
            return;
        }
        if (level.getBlockEntity(action.pos()) instanceof MinigameBlockEntity table) {
            table.onAction(player, action);
        }
    }

    private static boolean canAct(ServerPlayer player) {
        if (!player.isAlive() || player.isRemoved() || player.isSpectator()) {
            return false;
        }
        MinecraftServer server = player.serverLevel().getServer();
        CasinoServer runtime = runtime(server);
        return runtime != null && server.getPlayerList().getPlayer(player.getUUID()) == player
                && runtime.allowPlayerAction(player.getUUID(), server.getTickCount());
    }

    private static CasinoConfig readConfig(Path path) {
        try {
            return CasinoConfig.load(path);
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Cannot load casino configuration at {}. Using defaults with the economy disabled.", path, e);
            return CasinoConfig.disabledDefaults();
        }
    }

    public static Component message(String key, Object... args) {
        return Component.translatable("casino.cobbleroyale." + key, args);
    }
}
