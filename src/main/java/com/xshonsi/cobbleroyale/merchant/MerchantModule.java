package com.xshonsi.cobbleroyale.merchant;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.AdminResolutionAction;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.OperationRecord;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.trade.TradeOfferHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Isolated top-level bootstrap for Casinomon Royale Merchant Expansion V3.
 * Connects to CobbleRoyale via a single initialize() call without modifying any frozen systems.
 */
public final class MerchantModule {
    private static final Map<MinecraftServer, MerchantService> SERVICES = new IdentityHashMap<>();
    private static boolean initialized;

    private MerchantModule() {}

    public static MerchantService service(MinecraftServer server) {
        return SERVICES.get(server);
    }

    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;

        MerchantRegistry.initialize();
        registerVanillaItemForItemOffers();
        MerchantNetworking.registerServerReceivers(
                (player, req) -> {
                    MerchantService svc = service(player.serverLevel().getServer());
                    if (svc != null) {
                        svc.handlePurchase(player, req);
                    }
                },
                (player, close) -> {
                    MerchantService svc = service(player.serverLevel().getServer());
                    if (svc != null) {
                        svc.closeSession(player, close.merchantEntityId());
                    }
                });

        // Open RoyaleMerchantScreen when right-clicking any of the 8 Casinomon Royale merchant villagers
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (hand != InteractionHand.MAIN_HAND || !(entity instanceof Villager villager) || villager.isBaby()) {
                return InteractionResult.PASS;
            }
            Optional<MerchantRole> role = MerchantRegistry.roleOf(villager.getVillagerData().getProfession());
            if (role.isEmpty()) {
                return InteractionResult.PASS;
            }
            if (!world.isClientSide() && player instanceof ServerPlayer sp) {
                MerchantService svc = service(sp.serverLevel().getServer());
                if (svc != null) {
                    svc.openSession(sp, villager, role.get());
                }
            }
            return InteractionResult.sidedSuccess(world.isClientSide());
        });

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Path configPath = FabricLoader.getInstance().getConfigDir().resolve("cobbleroyale_merchants.json");
            try {
                SERVICES.put(server, new MerchantService(server, configPath));
            } catch (IOException e) {
                CobbleRoyale.LOGGER.error("Failed to open Casinomon Royale merchant service", e);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(SERVICES::remove);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            MerchantService svc = service(server);
            if (svc != null) {
                svc.tick();
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
            MerchantService svc = service(server);
            if (svc != null) {
                svc.onPlayerLeave(listener.player.getUUID());
            }
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> {
            MerchantService svc = service(player.serverLevel().getServer());
            if (svc != null) {
                svc.onPlayerLeave(player.getUUID());
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer sp) {
                MerchantService svc = service(sp.serverLevel().getServer());
                if (svc != null) {
                    svc.onPlayerLeave(sp.getUUID());
                }
            }
        });

        registerAdminCommands();
    }

    /**
     * Registers safe 1-way ITEM_FOR_ITEM vanilla MerchantOffers for our professions so vanilla villager
     * leveling, restock, and trade tables work seamlessly alongside RoyaleMerchantScreen.
     */
    private static void registerVanillaItemForItemOffers() {
        MerchantCatalog catalog = MerchantCatalog.get();
        for (MerchantRole role : MerchantRole.values()) {
            var profession = MerchantRegistry.profession(role);
            for (MerchantCatalog.OfferDefinition offer : catalog.offersFor(role)) {
                if (offer.tradeClass() != MerchantCatalog.TradeClass.ITEM_FOR_ITEM
                        || offer.costItemId().isBlank() || offer.costQuantity() <= 0
                        || CobbleverseMerchantOverlap.hidesOffer(offer)) {
                    continue;
                }
                for (int tradeLevel = 1; tradeLevel <= 2; tradeLevel++) {
                    TradeOfferHelper.registerVillagerOffers(profession, tradeLevel, factories -> factories.add((entity, random) -> {
                        ResourceLocation costId = ResourceLocation.tryParse(offer.costItemId());
                        ResourceLocation rewardId = ResourceLocation.tryParse(offer.rewardItemId());
                        if (costId == null || rewardId == null
                                || !BuiltInRegistries.ITEM.containsKey(costId)
                                || !BuiltInRegistries.ITEM.containsKey(rewardId)) {
                            return null;
                        }
                        Item costItem = BuiltInRegistries.ITEM.get(costId);
                        Item rewardItem = BuiltInRegistries.ITEM.get(rewardId);
                        return new MerchantOffer(
                                new ItemCost(costItem, offer.costQuantity()),
                                new ItemStack(rewardItem, offer.rewardQuantity()),
                                offer.maxStock(),
                                2,
                                0.05F);
                    }));
                }
            }
        }
    }

    private static void registerAdminCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            var roleArg = Commands.argument("role", StringArgumentType.word());
            dispatcher.register(Commands.literal("casinomerchant")
                    .requires(src -> src.hasPermission(2))
                    .then(Commands.literal("status").executes(ctx -> {
                        MerchantService svc = service(ctx.getSource().getServer());
                        if (svc == null) return 0;
                        MerchantConfig cfg = svc.config();
                        int reviewCount = svc.ledger().requiringManualReview().size();
                        int compCount = svc.ledger().pendingCompensation().size();
                        ctx.getSource().sendSuccess(() -> Component.literal(
                                "Casinomon Royale Merchants: roles=8 | catalog=" + svc.catalog().allOffers().size()
                                        + " | cdPurchasesEnabled=" + cfg.cdPurchasesEnabled()
                                        + " | pokemonRewardsEnabled=" + cfg.pokemonRewardsEnabled()
                                        + " | manualReview=" + reviewCount + " | pendingComp=" + compCount), false);
                        return Command.SINGLE_SUCCESS;
                    }))
                    .then(Commands.literal("reload").executes(ctx -> {
                        MerchantService svc = service(ctx.getSource().getServer());
                        if (svc == null) return 0;
                        svc.reloadConfig();
                        ctx.getSource().sendSuccess(() -> Component.literal("Reloaded cobbleroyale_merchants.json"), true);
                        return Command.SINGLE_SUCCESS;
                    }))
                    .then(Commands.literal("spawn").then(roleArg.executes(ctx -> {
                        String key = StringArgumentType.getString(ctx, "role");
                        Optional<MerchantRole> role = MerchantRole.byKey(key);
                        if (role.isEmpty()) {
                            ctx.getSource().sendFailure(Component.literal("Unknown merchant role: " + key));
                            return 0;
                        }
                        ServerLevel level = ctx.getSource().getLevel();
                        Villager v = EntityType.VILLAGER.create(level);
                        if (v == null) return 0;
                        var pos = ctx.getSource().getPosition();
                        v.moveTo(pos.x, pos.y, pos.z, ctx.getSource().getRotation().y, 0.0F);
                        VillagerData data = v.getVillagerData()
                                .setProfession(MerchantRegistry.profession(role.get()))
                                .setLevel(2);
                        v.setVillagerData(data);
                        v.setPersistenceRequired();
                        level.addFreshEntity(v);
                        ctx.getSource().sendSuccess(() -> Component.literal(
                                "Spawned Casinomon Royale merchant: " + role.get().professionId()), true);
                        return Command.SINGLE_SUCCESS;
                    })))
                    .then(Commands.literal("ops")
                            .then(Commands.literal("list").executes(ctx -> {
                                MerchantService svc = service(ctx.getSource().getServer());
                                if (svc == null) return 0;
                                var frozen = svc.ledger().requiringManualReview();
                                ctx.getSource().sendSuccess(() -> Component.literal(
                                        "Merchant ledger total=" + svc.ledger().allRecords().size()
                                                + " | frozenForReview=" + frozen.size()
                                                + " | pendingComp=" + svc.ledger().pendingCompensation().size()), false);
                                for (OperationRecord rec : frozen) {
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            " - " + rec.operationId() + " | " + rec.state() + " | player=" + rec.playerUuid()
                                                    + " | offer=" + rec.offerId() + " | " + rec.note()), false);
                                }
                                return Command.SINGLE_SUCCESS;
                            }))
                            .then(Commands.literal("resolve")
                                    .then(Commands.argument("opId", StringArgumentType.word())
                                            .then(Commands.argument("action", StringArgumentType.word())
                                                    .then(Commands.argument("reason", StringArgumentType.greedyString())
                                                            .executes(ctx -> {
                                                                MerchantService svc = service(ctx.getSource().getServer());
                                                                if (svc == null) return 0;
                                                                String opId = StringArgumentType.getString(ctx, "opId");
                                                                String act = StringArgumentType.getString(ctx, "action");
                                                                String reason = StringArgumentType.getString(ctx, "reason");
                                                                try {
                                                                    AdminResolutionAction action = AdminResolutionAction.valueOf(act.toUpperCase());
                                                                    OperationRecord updated = svc.adminResolve(
                                                                            opId, ctx.getSource().getTextName(), action, reason);
                                                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                                                            "Resolved " + updated.operationId() + " -> " + updated.state()), true);
                                                                    return Command.SINGLE_SUCCESS;
                                                                } catch (Exception e) {
                                                                    ctx.getSource().sendFailure(Component.literal("Resolve failed: " + e.getMessage()));
                                                                    return 0;
                                                                }
                                                            })))))));
        });
    }
}
