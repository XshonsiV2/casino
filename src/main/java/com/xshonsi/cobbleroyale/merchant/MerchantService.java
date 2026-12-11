package com.xshonsi.cobbleroyale.merchant;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.merchant.MerchantCatalog.OfferDefinition;
import com.xshonsi.cobbleroyale.merchant.MerchantCatalog.OfferStatus;
import com.xshonsi.cobbleroyale.merchant.MerchantCatalog.ResolvedOffer;
import com.xshonsi.cobbleroyale.merchant.MerchantCatalog.TradeClass;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.NoticePayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.OfferView;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.PurchaseRequestPayload;
import com.xshonsi.cobbleroyale.merchant.MerchantNetworking.SnapshotPayload;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.AdminResolutionAction;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.OperationRecord;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.OperationState;
import com.xshonsi.cobbleroyale.merchant.MerchantOperationLedger.ReconciliationSummary;
import com.xshonsi.cobbleroyale.service.economy.CasinoEconomy;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import com.xshonsi.cobbleroyale.service.journal.CasinoJournal;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Server-authoritative offers, sessions and purchase recovery for Royale merchants. */
public final class MerchantService {
    private record ActiveSession(
            UUID sessionId,
            int merchantEntityId,
            UUID merchantUuid,
            MerchantRole role,
            String purchaseToken,
            int catalogVersion
    ) {
        ActiveSession rotateToken() {
            return new ActiveSession(sessionId, merchantEntityId, merchantUuid, role,
                    UUID.randomUUID().toString(), catalogVersion);
        }
    }

    public record PurchaseOutcome(boolean accepted, String operationId, String messageKey, String arg1, String arg2) {}

    private final MinecraftServer server;
    private final Path configPath;
    private volatile MerchantConfig config;
    private final MerchantCatalog catalog;
    private final MerchantOperationLedger ledger;
    private final Map<UUID, ActiveSession> sessions = new HashMap<>();
    private final Set<UUID> inFlightPlayers = new HashSet<>();
    private final Map<UUID, Integer> lastActionTick = new HashMap<>();
    private final Map<UUID, Map<String, Integer>> merchantStockUsed = new HashMap<>();
    private final Map<UUID, Long> merchantLastRestockTick = new HashMap<>();
    private final Set<String> compensationInFlight = new HashSet<>();
    private final Map<String, OperationRecord> pendingItemPurchases = new LinkedHashMap<>();
    private final Set<String> verifiedPayments = new HashSet<>();
    private final SecureRandom rewardRandom = new SecureRandom();
    private volatile PokemonRewardCatalog.ValidationReport cachedPokemonReport;
    private int tickCounter;

    public MerchantService(MinecraftServer server, Path configPath) throws IOException {
        this.server = server;
        this.configPath = configPath;
        this.config = loadConfigSafe(configPath);
        this.catalog = MerchantCatalog.get();
        Path ledgerDir = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("cobbleroyale_merchants");
        this.ledger = MerchantOperationLedger.open(ledgerDir);
        ReconciliationSummary summary = this.ledger.reconcileOnStartup();
        for (OperationRecord record : ledger.allRecords()) {
            if (record.state() == OperationState.ITEM_PAYMENT_PENDING
                    || record.state() == OperationState.ITEM_DELIVERY_PENDING) {
                pendingItemPurchases.put(record.operationId(), record);
            }
        }
        CobbleRoyale.LOGGER.info(
                "Casinomon Royale merchants ready: ledger={} (cancelled={}, compQueued={}, ambigDebit={}, ambigDelivery={}, finalized={}, corrupt={}) | cdPurchasesEnabled={} | pokemonRewardsEnabled={}",
                summary.totalLoaded(), summary.cancelledBeforeDebit(), summary.compensationQueued(),
                summary.frozenAmbiguousDebit(), summary.frozenAmbiguousDelivery(), summary.finalizedConfirmed(),
                summary.corruptLinesQuarantined(), config.cdPurchasesEnabled(), config.pokemonRewardsEnabled());
    }

    private static MerchantConfig loadConfigSafe(Path path) {
        try {
            return MerchantConfig.loadOrCreate(path);
        } catch (IOException e) {
            CobbleRoyale.LOGGER.error("Failed to load merchant config at {}; using fail-closed defaults", path, e);
            return MerchantConfig.defaults();
        }
    }

    public MerchantConfig config() {
        return config;
    }

    public void applyConfigForTest(MerchantConfig testConfig) {
        this.config = testConfig;
    }

    public void reloadConfig() {
        this.config = loadConfigSafe(configPath);
        sessions.replaceAll((playerId, session) -> session.rotateToken());
    }

    public String currentPurchaseToken(UUID playerUuid) {
        ActiveSession s = sessions.get(playerUuid);
        return s == null ? "" : s.purchaseToken();
    }

    public MerchantOperationLedger ledger() {
        return ledger;
    }

    public MerchantCatalog catalog() {
        return catalog;
    }

    public void tick() {
        tickCounter++;
        if (tickCounter % 40 == 0) {
            drainPendingCompensations();
            refreshOpenSessions();
            for (OperationRecord record : List.copyOf(pendingItemPurchases.values())) {
                recoverItemPurchase(record);
            }
        }
    }

    /** Drains proven-non-delivered COMPENSATION_PENDING operations via authorized CasinoEconomy.refund(opId). */
    public void drainPendingCompensations() {
        CasinoEconomy economy = economy();
        if (economy == null || !economy.isAvailable()) {
            return;
        }
        for (OperationRecord rec : ledger.pendingCompensation()) {
            if (!compensationInFlight.add(rec.operationId())) {
                continue;
            }
            UUID roundId;
            try {
                roundId = UUID.fromString(rec.operationId());
            } catch (IllegalArgumentException e) {
                compensationInFlight.remove(rec.operationId());
                continue;
            }
            economy.refund(roundId).whenComplete((ignored, err) -> server.execute(() -> {
                compensationInFlight.remove(rec.operationId());
                if (err == null) {
                    try {
                        ledger.recordDurable(rec.transition(OperationState.COMPENSATED, null,
                                "Compensated once via authorized CasinoEconomy.refund(" + roundId + ")"));
                    } catch (IOException io) {
                        CobbleRoyale.LOGGER.error("Failed to record COMPENSATED state for {}", rec.operationId(), io);
                    }
                } else {
                    CobbleRoyale.LOGGER.warn("Pending refund retry deferred for merchant op {}: {}",
                            rec.operationId(), err.getMessage());
                }
            }));
        }
    }

    public void openSession(ServerPlayer player, Villager villager, MerchantRole role) {
        if (!isPlayerEligible(player) || !isMerchantEligible(player, villager, role)) {
            sendNoticeSafe(player, villager.getId(), false, "screen.cobbleroyale.merchant.err.invalid", "", "");
            return;
        }
        maybeRestock(villager.getUUID());
        ActiveSession session = new ActiveSession(
                UUID.randomUUID(),
                villager.getId(),
                villager.getUUID(),
                role,
                UUID.randomUUID().toString(),
                MerchantCatalog.CATALOG_VERSION);
        sessions.put(player.getUUID(), session);
        sendSnapshot(player, session, true);
    }

    public void closeSession(ServerPlayer player, int merchantEntityId) {
        ActiveSession s = sessions.get(player.getUUID());
        if (s != null && s.merchantEntityId() == merchantEntityId) {
            sessions.remove(player.getUUID());
        }
    }

    public void onPlayerLeave(UUID playerUuid) {
        sessions.remove(playerUuid);
        lastActionTick.remove(playerUuid);
    }

    /** Handles C2S purchase request strictly on server thread. */
    public PurchaseOutcome handlePurchase(ServerPlayer player, PurchaseRequestPayload req) {
        UUID playerId = player.getUUID();
        if (!isPlayerEligible(player)) {
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.invalid", "", "");
        }

        // Rate limit per player
        int nowTick = server.getTickCount();
        Integer prevTick = lastActionTick.get(playerId);
        if (prevTick != null && (nowTick - prevTick) < config.minRequestIntervalTicks()) {
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.in_flight", "", "");
        }
        lastActionTick.put(playerId, nowTick);

        // Single in-flight operation per player (never blocks other players)
        if (inFlightPlayers.contains(playerId)) {
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.in_flight", "", "");
        }

        // Check if this player has a frozen ambiguous operation waiting for review
        if (ledger.hasUnresolvedForPlayer(playerId)) {
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.ambiguous", "", "");
        }

        ActiveSession session = sessions.get(playerId);
        if (session == null || session.merchantEntityId() != req.merchantEntityId()) {
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.invalid", "", "");
        }
        if (req.offerVersion() != session.catalogVersion()) {
            sendSnapshot(player, session);
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.replay", "", "");
        }

        // Single-use server-issued purchase token prevents double-click and replay
        if (req.purchaseToken() == null || !req.purchaseToken().equals(session.purchaseToken())) {
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.replay", "", "");
        }

        // Client nonce replay guard (correlation + deduplication inside ledger)
        if (req.clientNonce() != null && !req.clientNonce().isBlank()
                && ledger.findByIntent(playerId.toString(), session.sessionId().toString(), req.offerId(), req.clientNonce()).isPresent()) {
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.replay", "", "");
        }

        Entity entity = player.serverLevel().getEntity(req.merchantEntityId());
        if (!(entity instanceof Villager villager) || !villager.getUUID().equals(session.merchantUuid())
                || !isMerchantEligible(player, villager, session.role())) {
            sessions.remove(playerId);
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.invalid", "", "");
        }

        Optional<OfferDefinition> optOffer = catalog.byId(req.offerId());
        if (optOffer.isEmpty() || optOffer.get().role() != session.role()) {
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.invalid", "", "");
        }
        OfferDefinition offer = optOffer.get();
        maybeRestock(villager.getUUID());
        int remaining = remainingStock(villager.getUUID(), offer);
        ResolvedOffer resolved = catalog.resolveLive(offer, config, remaining);
        if (!resolved.status().purchasable()) {
            return reject(player, req.merchantEntityId(), resolved.status().translationKey(),
                    resolved.definition().dependencyModId(), "");
        }
        if (remaining <= 0) {
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.out_of_stock", "", "");
        }

        // Rotate purchase token immediately so duplicate clicks cannot reuse it
        ActiveSession rotated = session.rotateToken();
        sessions.put(playerId, rotated);

        if (resolved.definition().tradeClass() == TradeClass.ITEM_FOR_ITEM) {
            return executeItemForItem(player, villager, rotated, resolved, req.clientNonce());
        }
        return executeCobbleDollarsPurchase(player, villager, rotated, resolved, req.clientNonce());
    }

    private PurchaseOutcome executeItemForItem(
            ServerPlayer player,
            Villager villager,
            ActiveSession session,
            ResolvedOffer resolved,
            String clientNonce
    ) {
        OfferDefinition offer = resolved.definition();
        Item costItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse(offer.costItemId()));
        Item rewardItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse(offer.rewardItemId()));
        if (countItem(player, costItem) < offer.costQuantity()) {
            sendSnapshot(player, session);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.insufficient", "", "");
        }
        ItemStack rewardStack = new ItemStack(rewardItem, offer.rewardQuantity());
        if (!MerchantItemDelivery.canFit(player.getInventory(), rewardStack)) {
            sendSnapshot(player, session);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.inventory_full", "", "");
        }

        String opId = UUID.randomUUID().toString();
        inFlightPlayers.add(player.getUUID());
        try {
            OperationRecord rec = new OperationRecord(
                    opId, player.getUUID().toString(), session.sessionId().toString(),
                    villager.getUUID().toString(), offer.role().key(), offer.offerId(),
                    session.catalogVersion(), offer.tradeClass().name(), 0L,
                    clientNonce == null ? "" : clientNonce,
                    offer.rewardItemId() + "x" + offer.rewardQuantity(), "",
                    OperationState.VALIDATED, Instant.now().toEpochMilli(), "ITEM_FOR_ITEM validated");
            ledger.recordDurable(rec);

            if (!consumeItem(player, costItem, offer.costQuantity())) {
                ledger.recordDurable(rec.transition(OperationState.CANCELLED, null, "Cost items unavailable at consume"));
                sendSnapshot(player, session);
                return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.insufficient", "", "");
            }

            rec = ledger.recordDurable(rec.transition(OperationState.DELIVERY_ATTEMPTED, null, "Delivering ITEM_FOR_ITEM"));
            boolean added = player.getInventory().add(rewardStack.copy());
            if (!added) {
                // Roll back cost items if inventory filled unexpectedly
                player.getInventory().add(new ItemStack(costItem, offer.costQuantity()));
                ledger.recordDurable(rec.transition(OperationState.CANCELLED, null, "Inventory add returned false; cost restored"));
                sendSnapshot(player, session);
                return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.inventory_full", "", "");
            }
            consumeStock(villager.getUUID(), offer.offerId());
            ledger.recordDurable(rec.transition(OperationState.COMPLETED,
                    "ITEM:" + offer.rewardItemId() + "x" + offer.rewardQuantity(),
                    "ITEM_FOR_ITEM completed"));
            refreshMerchantSessions(villager.getUUID());
            sendNoticeSafe(player, villager.getId(), true, "screen.cobbleroyale.merchant.ok.purchased",
                    rewardStack.getHoverName().getString(), "");
            return new PurchaseOutcome(true, opId, "screen.cobbleroyale.merchant.ok.purchased",
                    rewardStack.getHoverName().getString(), "");
        } catch (IOException io) {
            CobbleRoyale.LOGGER.error("Merchant ledger IO error during ITEM_FOR_ITEM op {}", opId, io);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.ambiguous", "", "");
        } finally {
            inFlightPlayers.remove(player.getUUID());
        }
    }

    private PurchaseOutcome executeCobbleDollarsPurchase(ServerPlayer player, Villager villager,
                                                         ActiveSession session, ResolvedOffer resolved,
                                                         String clientNonce) {
        OfferDefinition offer = resolved.definition();
        CasinoEconomy economy = economy();
        boolean supported = offer.tradeClass() == TradeClass.CD_FOR_ITEM
                || offer.tradeClass() == TradeClass.CD_FOR_TM
                || offer.tradeClass() == TradeClass.GACHA_POKEMON
                || offer.tradeClass() == TradeClass.DIRECT_TRADE_POKEMON;
        if (!supported || economy == null || !economy.isAvailable()) {
            sendSnapshot(player, session);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.invalid", "", "");
        }
        BigInteger price = BigInteger.valueOf(resolved.effectivePriceCd());
        if (price.signum() <= 0 || economy.balance(player).compareTo(price) < 0) {
            sendSnapshot(player, session);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.insufficient", "", "");
        }

        UUID operation = UUID.randomUUID();
        UUID playerId = player.getUUID();
        String opId = operation.toString();
        String rewardSpec = prepareRewardSpec(offer);
        if (rewardSpec == null) {
            sendSnapshot(player, session);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.invalid", "", "");
        }
        ItemStack reward = rewardStackFromSpec(opId, rewardSpec);
        if (reward.isEmpty()) {
            sendSnapshot(player, session);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.invalid", "", "");
        }
        if (!MerchantItemDelivery.canFit(player.getInventory(), reward)) {
            sendSnapshot(player, session);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.inventory_full", "", "");
        }

        OperationRecord order = new OperationRecord(opId, playerId.toString(), session.sessionId().toString(),
                villager.getUUID().toString(), offer.role().key(), offer.offerId(), session.catalogVersion(),
                offer.tradeClass().name(), price.longValueExact(), clientNonce == null ? "" : clientNonce,
                rewardSpec, "", OperationState.ITEM_PAYMENT_PENDING,
                Instant.now().toEpochMilli(), "Order recorded before payment");
        try {
            ledger.recordDurable(order);
        } catch (IOException error) {
            CobbleRoyale.LOGGER.error("Unable to prepare merchant item order {}", opId, error);
            sendSnapshot(player, session);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.ambiguous", "", "");
        }
        pendingItemPurchases.put(opId, order);
        inFlightPlayers.add(playerId);
        economy.reserve(operation, requestId(operation), player, price)
                .whenComplete((debited, error) -> server.execute(() -> {
                    ServerPlayer online = server.getPlayerList().getPlayer(playerId);
                    if (error != null || !Boolean.TRUE.equals(debited) || !isPlayerEligible(online)
                            || !isMerchantEligible(online, villager, session.role())
                            || !MerchantItemDelivery.canFit(online.getInventory(), reward)) {
                        inFlightPlayers.remove(playerId);
                        // Any open round is refunded. Only the journal can say whether it committed.
                        recoverItemPurchase(order);
                        return;
                    }
                    economy.commitResult(operation, paymentOutcome(order), Map.of())
                            .whenComplete((ignored, failure) -> server.execute(() -> {
                                inFlightPlayers.remove(playerId);
                                recoverItemPurchase(order);
                            }));
                }));
        refreshMerchantSessions(villager.getUUID());
        return new PurchaseOutcome(true, opId, "PENDING", "", "");
    }

    private void recoverItemPurchase(OperationRecord order) {
        UUID playerId = UUID.fromString(order.playerUuid());
        UUID operation = UUID.fromString(order.operationId());
        if (!inFlightPlayers.add(playerId)) {
            return;
        }
        if (verifiedPayments.contains(order.operationId())) {
            try {
                deliverPaidItem(order, playerId, operation);
            } finally {
                inFlightPlayers.remove(playerId);
            }
            return;
        }
        CasinoEconomy economy = economy();
        if (economy == null || !economy.isAvailable()) {
            inFlightPlayers.remove(playerId);
            return;
        }
        economy.merchantPayment(operation, requestId(operation), playerId, BigInteger.valueOf(order.priceCd()),
                        paymentOutcome(order))
                .whenComplete((payment, error) -> server.execute(() -> {
                    if (error != null) {
                        inFlightPlayers.remove(playerId);
                        return;
                    }
                    if (payment == CasinoJournal.MerchantPayment.OPEN
                            && order.state() == OperationState.ITEM_PAYMENT_PENDING) {
                        economy.refund(operation).whenComplete((ignored, refundError) ->
                                server.execute(() -> inFlightPlayers.remove(playerId)));
                        return;
                    }
                    try {
                        reconcileItemPayment(order, payment, playerId, operation);
                    } catch (IOException | RuntimeException failure) {
                        CobbleRoyale.LOGGER.error("Unable to reconcile merchant item order {}", operation, failure);
                    } finally {
                        inFlightPlayers.remove(playerId);
                    }
                }));
    }

    private void reconcileItemPayment(OperationRecord order, CasinoJournal.MerchantPayment payment,
                                      UUID playerId, UUID operation) throws IOException {
        if (payment == CasinoJournal.MerchantPayment.PAID) {
            if (order.state() == OperationState.ITEM_PAYMENT_PENDING) {
                order = ledger.recordDurable(order.transition(OperationState.ITEM_DELIVERY_PENDING, null,
                        "Exact CobbleDollars payment committed in CasinoJournal"));
                pendingItemPurchases.put(order.operationId(), order);
                consumeStock(UUID.fromString(order.merchantUuid()), order.offerId());
            }
            verifiedPayments.add(order.operationId());
            deliverPaidItem(order, playerId, operation);
            return;
        }
        boolean cancelled = order.state() == OperationState.ITEM_PAYMENT_PENDING
                && (payment == CasinoJournal.MerchantPayment.ABSENT || payment == CasinoJournal.MerchantPayment.REFUNDED);
        ledger.recordDurable(order.transition(cancelled ? OperationState.CANCELLED : OperationState.MANUAL_REVIEW_REQUIRED,
                null, "CasinoJournal payment: " + payment));
        pendingItemPurchases.remove(order.operationId());
        notifyItemOrder(playerId, order, false, cancelled ? "screen.cobbleroyale.merchant.err.payment_cancelled"
                : "screen.cobbleroyale.merchant.err.ambiguous", "");
        refreshMerchantSessions(UUID.fromString(order.merchantUuid()));
    }

    private void deliverPaidItem(OperationRecord order, UUID playerId, UUID operation) {
        ServerPlayer online = server.getPlayerList().getPlayer(playerId);
        if (!isPlayerEligible(online)) {
            return;
        }
        try {
            ItemStack reward = rewardStackFromSpec(order.operationId(), order.rewardSpec());
            if (reward.isEmpty() || !MerchantItemDelivery.deliver(server, online, operation, reward)) {
                return;
            }
            ledger.recordDurable(order.transition(OperationState.COMPLETED, "PLAYER_CHECKPOINT:" + operation,
                    "Item and receipt verified in the durable player checkpoint"));
            pendingItemPurchases.remove(order.operationId());
            verifiedPayments.remove(order.operationId());
            notifyItemOrder(playerId, order, true, "screen.cobbleroyale.merchant.ok.purchased",
                    reward.getHoverName().getString());
            refreshMerchantSessions(UUID.fromString(order.merchantUuid()));
        } catch (IOException | RuntimeException failure) {
            CobbleRoyale.LOGGER.error("Merchant payment {} is retained for delivery retry", operation, failure);
        }
    }

    private PokemonRewardCatalog.ValidationReport pokemonReport() {
        PokemonRewardCatalog.ValidationReport report = cachedPokemonReport;
        if (report == null) {
            report = PokemonRewardCatalog.get().validateAgainstCobblemon();
            cachedPokemonReport = report;
        }
        return report;
    }

    /** Pre-rolls server-authoritative Pokemon specs BEFORE debit so crashes/replays can never reroll rewards. */
    private String prepareRewardSpec(OfferDefinition offer) {
        if (offer.tradeClass() == TradeClass.CD_FOR_TM) {
            return offer.rewardItemId() + "|" + offer.rewardQuantity() + "|tm|" + offer.rewardVariant();
        }
        if (offer.tradeClass() == TradeClass.CD_FOR_ITEM) {
            return offer.rewardItemId() + "|" + offer.rewardQuantity();
        }
        if (offer.tradeClass() == TradeClass.GACHA_POKEMON) {
            String pool = offer.pokemonPoolId();
            List<PokemonRewardCatalog.ValidatedEntry> entries = pokemonReport().validEntries().stream()
                    .filter(e -> pool.equals(e.raw().pool()))
                    .toList();
            Optional<PokemonRewardCatalog.ValidatedEntry> rolled = PokemonRewardCatalog.selectWeighted(entries, rewardRandom);
            if (rolled.isEmpty()) {
                return null;
            }
            PokemonRewardCatalog.ValidatedEntry entry = rolled.get();
            boolean shiny = PokemonRewardCatalog.rollShiny(entry.raw().shinyMode(), rewardRandom);
            return encodeCapsuleSpec(offer.rewardItemId(), pool, entry, shiny, false);
        }
        if (offer.tradeClass() == TradeClass.DIRECT_TRADE_POKEMON) {
            String species = offer.pokemonPoolId();
            int level = switch (species) {
                case "eevee" -> 15;
                case "scyther", "dratini" -> 20;
                default -> 25;
            };
            int iv = switch (species) {
                case "eevee", "scyther" -> 20;
                case "dratini", "rotom" -> 22;
                default -> 24;
            };
            PokemonRewardCatalog.ValidatedEntry entry = PokemonRewardCatalog.validateDirect(
                    species, level, iv, "boosted");
            if (!entry.valid()) {
                return null;
            }
            boolean shiny = PokemonRewardCatalog.rollShiny("boosted", rewardRandom);
            return encodeCapsuleSpec(offer.rewardItemId(), "direct", entry, shiny, true);
        }
        return null;
    }

    private static String encodeCapsuleSpec(
            String itemId,
            String pool,
            PokemonRewardCatalog.ValidatedEntry entry,
            boolean shiny,
            boolean direct
    ) {
        return itemId + "|1|" + pool + "|" + entry.cobblemonProperties() + "|"
                + entry.resolvedSpeciesName() + "|" + entry.raw().level() + "|"
                + entry.raw().ivsPerStat() + "|" + shiny + "|" + direct;
    }

    private static ItemStack rewardStackFromSpec(String opId, String spec) {
        if (spec == null || spec.isBlank()) {
            return ItemStack.EMPTY;
        }
        String[] parts = spec.split("\\|", -1);
        if (parts.length == 2) {
            return rewardStack(parts[0], Integer.parseInt(parts[1]));
        }
        if (parts.length == 4 && "tm".equals(parts[2]) && MerchantTechnicalMachines.ITEM_ID.equals(parts[0])) {
            return MerchantTechnicalMachines.stack(parts[3], Integer.parseInt(parts[1]));
        }
        if (parts.length >= 9) {
            ResourceLocation id = ResourceLocation.tryParse(parts[0]);
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
                return ItemStack.EMPTY;
            }
            Item item = BuiltInRegistries.ITEM.get(id);
            String pool = parts[2];
            String props = parts[3];
            String speciesName = parts[4];
            int level = Integer.parseInt(parts[5]);
            int iv = Integer.parseInt(parts[6]);
            boolean shiny = Boolean.parseBoolean(parts[7]);
            boolean direct = Boolean.parseBoolean(parts[8]);
            PokemonRewardCatalog.RawEntry raw = new PokemonRewardCatalog.RawEntry(
                    0, pool, props, level, iv, shiny ? "yes" : "default", 1);
            PokemonRewardCatalog.ValidatedEntry entry = new PokemonRewardCatalog.ValidatedEntry(
                    raw, speciesName, props, true, "");
            return RoyalePokemonCapsuleItem.stampReward(item, opId, pool, entry, shiny, direct);
        }
        return ItemStack.EMPTY;
    }

    private void notifyItemOrder(UUID playerId, OperationRecord order, boolean success, String key, String arg) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        ActiveSession session = sessions.get(playerId);
        if (player != null && session != null && session.merchantUuid().toString().equals(order.merchantUuid())) {
            sendNoticeSafe(player, session.merchantEntityId(), success, key, arg, "");
        }
    }

    private static ItemStack rewardStack(String itemId, int count) {
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        return id == null || !BuiltInRegistries.ITEM.containsKey(id) || count < 1
                ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(id), count);
    }

    private static UUID requestId(UUID operation) {
        return UUID.nameUUIDFromBytes(("merchant-item:" + operation).getBytes(StandardCharsets.UTF_8));
    }

    private static String paymentOutcome(OperationRecord order) {
        return CasinoJournal.MERCHANT_ITEM_RESULT_PREFIX + order.offerId() + "|" + order.rewardSpec();
    }

    public OperationRecord adminResolve(String opId, String actor, AdminResolutionAction action, String reason) throws IOException {
        OperationRecord updated = ledger.resolveManualReview(opId, actor, action, reason);
        if (action == AdminResolutionAction.REQUEST_REFUND) {
            drainPendingCompensations();
        }
        return updated;
    }

    private void refreshOpenSessions() {
        var open = sessions.entrySet().iterator();
        while (open.hasNext()) {
            var entry = open.next();
            ActiveSession session = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (!isPlayerEligible(player) || !(player.serverLevel().getEntity(session.merchantEntityId()) instanceof Villager villager)
                    || !villager.getUUID().equals(session.merchantUuid()) || !isMerchantEligible(player, villager, session.role())) {
                open.remove();
                continue;
            }
            maybeRestock(session.merchantUuid());
            sendSnapshot(player, session);
        }
    }

    private void refreshMerchantSessions(UUID merchantUuid) {
        for (var entry : sessions.entrySet()) {
            if (merchantUuid.equals(entry.getValue().merchantUuid())) {
                ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
                if (player != null) {
                    sendSnapshot(player, entry.getValue());
                }
            }
        }
    }

    private void sendSnapshot(ServerPlayer player, ActiveSession session) {
        sendSnapshot(player, session, false);
    }

    private void sendSnapshot(ServerPlayer player, ActiveSession session, boolean open) {
        String balanceStr = readBalanceText(player);
        List<OfferView> views = new ArrayList<>();
        for (OfferDefinition reference : catalog.offersFor(session.role())) {
            int rem = remainingStock(session.merchantUuid(), reference);
            ResolvedOffer ro = catalog.resolveLive(reference, config, rem);
            OfferDefinition def = ro.definition();
            if (ro.status() == OfferStatus.LOCKED_NOT_COPIED || ro.status() == OfferStatus.LOCKED_DISABLED_REF
                    || ro.status() == OfferStatus.LOCKED_MISSING_DEP) {
                continue;
            }
            String preview = buildPreviewSummary(def);
            views.add(new OfferView(
                    def.offerId(),
                    def.category(),
                    def.tradeClass().name(),
                    def.rewardItemId(),
                    def.rewardQuantity(),
                    ro.effectivePriceCd(),
                    def.costItemId(),
                    def.costQuantity(),
                    ro.remainingStock(),
                    def.maxStock(),
                    ro.status().name(),
                    ro.status().translationKey(),
                    ro.statusReason(),
                    preview));
        }
        MerchantNetworking.sendSnapshot(player, new SnapshotPayload(
                session.merchantEntityId(),
                session.role().key(),
                session.role().villagerTranslationKey(),
                session.role().accentColor(),
                balanceStr,
                session.purchaseToken(),
                session.catalogVersion(),
                open,
                views));
    }

    private void refreshIfOpen(ServerPlayer player) {
        ActiveSession s = sessions.get(player.getUUID());
        if (s != null) {
            sendSnapshot(player, s);
        }
    }

    private String buildPreviewSummary(OfferDefinition def) {
        return switch (def.tradeClass()) {
            case GACHA_POKEMON, DIRECT_TRADE_POKEMON, CD_FOR_TM -> def.rewardVariant();
            default -> def.dependencyModId();
        };
    }

    private String readBalanceText(ServerPlayer player) {
        CasinoEconomy eco = economy();
        if (eco == null || !eco.isAvailable()) {
            return "N/A";
        }
        try {
            String balance = eco.balance(player).toString();
            return balance.length() <= 64 ? balance : balance.substring(0, 16) + "…";
        } catch (RuntimeException e) {
            return "N/A";
        }
    }

    private CasinoEconomy economy() {
        CasinoServer runtime = CobbleRoyale.runtime(server);
        return runtime == null ? null : runtime.economy();
    }

    private void maybeRestock(UUID merchantUuid) {
        long now = server.overworld().getGameTime();
        Long last = merchantLastRestockTick.get(merchantUuid);
        if (last == null || (now - last) >= config.restockIntervalTicks()) {
            merchantStockUsed.remove(merchantUuid);
            merchantLastRestockTick.put(merchantUuid, now);
        }
    }

    public int remainingStock(UUID merchantUuid, OfferDefinition offer) {
        Map<String, Integer> used = merchantStockUsed.get(merchantUuid);
        int u = used == null ? 0 : used.getOrDefault(offer.offerId(), 0);
        int pending = 0;
        for (OperationRecord order : pendingItemPurchases.values()) {
            if (order.state() == OperationState.ITEM_PAYMENT_PENDING && order.offerId().equals(offer.offerId())
                    && order.merchantUuid().equals(merchantUuid.toString())) {
                pending++;
            }
        }
        return Math.max(0, offer.maxStock() - u - pending);
    }

    private void consumeStock(UUID merchantUuid, String offerId) {
        merchantStockUsed.computeIfAbsent(merchantUuid, k -> new HashMap<>()).merge(offerId, 1, Integer::sum);
    }

    private boolean isPlayerEligible(ServerPlayer player) {
        return player != null && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && server.getPlayerList().getPlayer(player.getUUID()) == player;
    }

    private boolean isMerchantEligible(ServerPlayer player, Villager villager, MerchantRole expectedRole) {
        if (villager == null || !villager.isAlive() || villager.isRemoved() || villager.isBaby()) {
            return false;
        }
        if (villager.level() != player.level()) {
            return false;
        }
        double maxDist = config.maxDistanceBlocks();
        if (villager.distanceToSqr(player) > maxDist * maxDist) {
            return false;
        }
        return MerchantRegistry.roleOf(villager.getVillagerData().getProfession())
                .map(r -> r == expectedRole)
                .orElse(false);
    }

    private PurchaseOutcome reject(ServerPlayer player, int entityId, String key, String a1, String a2) {
        sendNoticeSafe(player, entityId, false, key, a1, a2);
        return new PurchaseOutcome(false, "", key, a1, a2);
    }

    private static void sendNoticeSafe(ServerPlayer player, int entityId, boolean ok, String key, String a1, String a2) {
        if (player != null && player.connection != null) {
            MerchantNetworking.sendNotice(player, new NoticePayload(entityId, ok, key, a1 == null ? "" : a1, a2 == null ? "" : a2));
        }
    }

    private static int countItem(ServerPlayer player, Item item) {
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                total += st.getCount();
            }
        }
        return total;
    }

    private static boolean consumeItem(ServerPlayer player, Item item, int qty) {
        if (countItem(player, item) < qty) {
            return false;
        }
        int remaining = qty;
        for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                int take = Math.min(remaining, st.getCount());
                st.shrink(take);
                remaining -= take;
            }
        }
        return remaining == 0;
    }

}
