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
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Server-authoritative runtime for all 8 Casinomon Royale merchants.
 *
 * Security & Durability Invariants:
 * - Never trusts client prices, quantities, items, or rewards.
 * - Server-generated operationId + single-use rotated purchaseToken prevents replay & double-click.
 * - Per-player in-flight lock + rate limiter (never blocks unrelated players).
 * - Uses ONLY CasinoEconomy's frozen public API (balance / reserve / commitResult / refund).
 * - Persists intent durably BEFORE external side effects in isolated MerchantOperationLedger.
 * - Pre-selects & persists Pokemon reward BEFORE debit so crash/replay can never reroll.
 * - Fail-closed on startup crash windows: AMBIGUOUS_DEBIT / AMBIGUOUS_DELIVERY freeze for admin review.
 */
public final class MerchantService {
    private static final SecureRandom RNG = new SecureRandom();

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
    private volatile PokemonRewardCatalog.ValidationReport pokemonValidationCache;
    private int tickCounter;

    public MerchantService(MinecraftServer server, Path configPath) throws IOException {
        this.server = server;
        this.configPath = configPath;
        this.config = loadConfigSafe(configPath);
        this.catalog = MerchantCatalog.get();
        Path ledgerDir = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("cobbleroyale_merchants");
        this.ledger = MerchantOperationLedger.open(ledgerDir);
        ReconciliationSummary summary = this.ledger.reconcileOnStartup();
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
        sendSnapshot(player, session);
    }

    public void closeSession(ServerPlayer player, int merchantEntityId) {
        ActiveSession s = sessions.get(player.getUUID());
        if (s != null && s.merchantEntityId() == merchantEntityId) {
            sessions.remove(player.getUUID());
        }
    }

    public void onPlayerLeave(UUID playerUuid) {
        sessions.remove(playerUuid);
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
            return reject(player, req.merchantEntityId(), resolved.status().translationKey(), offer.dependencyModId(), "");
        }
        if (remaining <= 0) {
            return reject(player, req.merchantEntityId(), "screen.cobbleroyale.merchant.err.out_of_stock", "", "");
        }

        // Rotate purchase token immediately so duplicate clicks cannot reuse it
        ActiveSession rotated = session.rotateToken();
        sessions.put(playerId, rotated);

        if (offer.tradeClass() == TradeClass.ITEM_FOR_ITEM) {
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
        if (!canFitItemStack(player, rewardStack)) {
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
            sendSnapshot(player, session);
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

    private PurchaseOutcome executeCobbleDollarsPurchase(
            ServerPlayer player,
            Villager villager,
            ActiveSession session,
            ResolvedOffer resolved,
            String clientNonce
    ) {
        OfferDefinition offer = resolved.definition();
        CasinoEconomy economy = economy();
        if (economy == null || !economy.isAvailable()) {
            sendSnapshot(player, session);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.invalid", "", "");
        }

        BigInteger price = BigInteger.valueOf(resolved.effectivePriceCd());
        if (price.signum() <= 0 || economy.balance(player).compareTo(price) < 0) {
            sendSnapshot(player, session);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.insufficient", "", "");
        }

        // Pre-delivery capacity check BEFORE debit
        PokemonRewardCatalog.ValidatedEntry chosenPokemon = null;
        boolean chosenShiny = false;
        String rewardSpec;
        if (offer.tradeClass() == TradeClass.GACHA_POKEMON) {
            if (!PokemonRewardDelivery.hasStorageCapacity(player)) {
                sendSnapshot(player, session);
                return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.storage_full", "", "");
            }
            List<PokemonRewardCatalog.ValidatedEntry> poolEntries = validatedPokemonPool(offer.pokemonPoolId());
            Optional<PokemonRewardCatalog.ValidatedEntry> picked = PokemonRewardCatalog.selectWeighted(poolEntries, RNG);
            if (picked.isEmpty()) {
                return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.invalid", "", "");
            }
            chosenPokemon = picked.get();
            chosenShiny = PokemonRewardCatalog.rollShiny(chosenPokemon.raw().shinyMode(), RNG);
            // Persisted BEFORE debit to prevent crash/replay rerolling
            rewardSpec = "POKEMON:" + chosenPokemon.raw().pool() + ":" + chosenPokemon.cobblemonProperties()
                    + ":lv" + chosenPokemon.raw().level() + ":iv" + chosenPokemon.raw().ivsPerStat()
                    + ":shiny=" + chosenShiny;
        } else {
            Item rewardItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse(offer.rewardItemId()));
            if (!canFitItemStack(player, new ItemStack(rewardItem, offer.rewardQuantity()))) {
                sendSnapshot(player, session);
                return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.inventory_full", "", "");
            }
            rewardSpec = "ITEM:" + offer.rewardItemId() + "x" + offer.rewardQuantity();
        }

        UUID opUuid = UUID.randomUUID();
        UUID reqUuid = UUID.nameUUIDFromBytes(("merchant-req:" + opUuid).getBytes());
        String opId = opUuid.toString();
        inFlightPlayers.add(player.getUUID());

        OperationRecord prepared;
        try {
            OperationRecord initial = new OperationRecord(
                    opId, player.getUUID().toString(), session.sessionId().toString(),
                    villager.getUUID().toString(), offer.role().key(), offer.offerId(),
                    session.catalogVersion(), offer.tradeClass().name(), resolved.effectivePriceCd(),
                    clientNonce == null ? "" : clientNonce,
                    rewardSpec, "",
                    OperationState.ECONOMY_PREPARED, Instant.now().toEpochMilli(),
                    "Persisted prior to CasinoEconomy.reserve");
            prepared = ledger.recordDurable(initial);
        } catch (IOException io) {
            inFlightPlayers.remove(player.getUUID());
            CobbleRoyale.LOGGER.error("Merchant ledger write failed before economy debit for {}", opId, io);
            return reject(player, villager.getId(), "screen.cobbleroyale.merchant.err.ambiguous", "", "");
        }

        final PokemonRewardCatalog.ValidatedEntry finalPokemon = chosenPokemon;
        final boolean finalShiny = chosenShiny;
        final OperationRecord preparedRec = prepared;
        final UUID playerId = player.getUUID();
        final UUID merchantUuid = villager.getUUID();
        final int merchantEntityId = villager.getId();

        economy.reserve(opUuid, reqUuid, player, price).whenComplete((debited, error) -> server.execute(() -> {
            try {
                if (error != null) {
                    // Fail-closed: unknown if debit completed -> freeze for review
                    safeTransition(preparedRec, OperationState.MANUAL_REVIEW_REQUIRED, null,
                            "AMBIGUOUS_DEBIT after reserve exception: " + error.getMessage());
                    ServerPlayer online = server.getPlayerList().getPlayer(playerId);
                    if (online != null) {
                        sendNoticeSafe(online, merchantEntityId, false, "screen.cobbleroyale.merchant.err.ambiguous", "", "");
                    }
                    return;
                }
                if (!Boolean.TRUE.equals(debited)) {
                    safeTransition(preparedRec, OperationState.CANCELLED, null, "Reserve declined (insufficient funds or unavailable)");
                    ServerPlayer online = server.getPlayerList().getPlayer(playerId);
                    if (online != null) {
                        sendNoticeSafe(online, merchantEntityId, false, "screen.cobbleroyale.merchant.err.insufficient", "", "");
                        refreshIfOpen(online);
                    }
                    return;
                }

                // Debit is now DURABLY CONFIRMED on disk by CasinoEconomy!
                OperationRecord debitConfirmed = ledger.recordDurable(preparedRec.transition(
                        OperationState.DEBIT_CONFIRMED, null, "CasinoEconomy.reserve confirmed durable debit"));

                // Re-verify online/alive/dimension/capacity right before delivery
                ServerPlayer online = server.getPlayerList().getPlayer(playerId);
                if (online == null || !isPlayerEligible(online)) {
                    queueCompensation(debitConfirmed, opUuid, "Player disconnected or died before delivery; proven non-delivery");
                    return;
                }

                if (offer.tradeClass() == TradeClass.GACHA_POKEMON) {
                    if (!PokemonRewardDelivery.hasStorageCapacity(online)) {
                        queueCompensation(debitConfirmed, opUuid, "Party & PC full before delivery; proven non-delivery");
                        sendNoticeSafe(online, merchantEntityId, false, "screen.cobbleroyale.merchant.err.storage_full", "", "");
                        refreshIfOpen(online);
                        return;
                    }
                    OperationRecord attempting = ledger.recordDurable(debitConfirmed.transition(
                            OperationState.DELIVERY_ATTEMPTED, null, "Delivering pre-selected Pokemon to Party/PC"));
                    PokemonRewardDelivery.DeliveryResult res = PokemonRewardDelivery.deliverIdempotent(
                            online, opId, finalPokemon, finalShiny);
                    if (!res.delivered()) {
                        queueCompensation(attempting, opUuid, "Pokemon delivery returned false (" + res.destination() + ")");
                        sendNoticeSafe(online, merchantEntityId, false, "screen.cobbleroyale.merchant.err.storage_full", "", "");
                        refreshIfOpen(online);
                        return;
                    }
                    String evidence = "POKEMON_UUID:" + res.pokemonUuid() + ":" + res.destination();
                    OperationRecord delivered = ledger.recordDurable(attempting.transition(
                            OperationState.DELIVERY_CONFIRMED, evidence, "Pokemon persisted with NBT opId in " + res.destination()));
                    consumeStock(merchantUuid, offer.offerId());
                    economy.commitResult(opUuid, "MERCHANT:" + offer.offerId(), Map.of());
                    ledger.recordDurable(delivered.transition(OperationState.COMPLETED, evidence, "Purchase completed"));
                    sendNoticeSafe(online, merchantEntityId, true, "screen.cobbleroyale.merchant.ok.pokemon",
                            finalPokemon.resolvedSpeciesName(), Integer.toString(finalPokemon.raw().level()));
                    refreshIfOpen(online);
                } else {
                    Item rewardItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse(offer.rewardItemId()));
                    ItemStack stack = new ItemStack(rewardItem, offer.rewardQuantity());
                    if (!canFitItemStack(online, stack)) {
                        queueCompensation(debitConfirmed, opUuid, "Inventory became full before delivery; proven non-delivery");
                        sendNoticeSafe(online, merchantEntityId, false, "screen.cobbleroyale.merchant.err.inventory_full", "", "");
                        refreshIfOpen(online);
                        return;
                    }
                    OperationRecord attempting = ledger.recordDurable(debitConfirmed.transition(
                            OperationState.DELIVERY_ATTEMPTED, null, "Delivering CD_FOR_ITEM stack"));
                    boolean added = online.getInventory().add(stack.copy());
                    if (!added) {
                        queueCompensation(attempting, opUuid, "Inventory.add returned false; proven non-delivery");
                        sendNoticeSafe(online, merchantEntityId, false, "screen.cobbleroyale.merchant.err.inventory_full", "", "");
                        refreshIfOpen(online);
                        return;
                    }
                    String evidence = "ITEM:" + offer.rewardItemId() + "x" + offer.rewardQuantity();
                    OperationRecord delivered = ledger.recordDurable(attempting.transition(
                            OperationState.DELIVERY_CONFIRMED, evidence, "Item delivered to player inventory"));
                    consumeStock(merchantUuid, offer.offerId());
                    economy.commitResult(opUuid, "MERCHANT:" + offer.offerId(), Map.of());
                    ledger.recordDurable(delivered.transition(OperationState.COMPLETED, evidence, "Purchase completed"));
                    sendNoticeSafe(online, merchantEntityId, true, "screen.cobbleroyale.merchant.ok.purchased",
                            stack.getHoverName().getString(), "");
                    refreshIfOpen(online);
                }
            } catch (IOException io) {
                CobbleRoyale.LOGGER.error("Merchant ledger IO error during callback for op {}", opId, io);
            } finally {
                inFlightPlayers.remove(playerId);
            }
        }));

        return new PurchaseOutcome(true, opId, "PENDING", "", "");
    }

    private void queueCompensation(OperationRecord current, UUID opUuid, String reason) throws IOException {
        OperationRecord comp = ledger.recordDurable(current.transition(OperationState.COMPENSATION_PENDING, null, reason));
        CasinoEconomy eco = economy();
        if (eco != null && eco.isAvailable() && compensationInFlight.add(comp.operationId())) {
            eco.refund(opUuid).whenComplete((ignored, err) -> server.execute(() -> {
                compensationInFlight.remove(comp.operationId());
                if (err == null) {
                    safeTransition(comp, OperationState.COMPENSATED, null, "Refunded once via CasinoEconomy.refund");
                }
            }));
        }
    }

    private void safeTransition(OperationRecord rec, OperationState next, String evidence, String note) {
        try {
            ledger.recordDurable(rec.transition(next, evidence, note));
        } catch (IOException e) {
            CobbleRoyale.LOGGER.error("Failed durable transition {} -> {}", rec.operationId(), next, e);
        }
    }

    public OperationRecord adminResolve(String opId, String actor, AdminResolutionAction action, String reason) throws IOException {
        OperationRecord updated = ledger.resolveManualReview(opId, actor, action, reason);
        if (action == AdminResolutionAction.REQUEST_REFUND) {
            drainPendingCompensations();
        }
        return updated;
    }

    public void sendSnapshot(ServerPlayer player, ActiveSession session) {
        String balanceStr = readBalanceText(player);
        List<OfferView> views = new ArrayList<>();
        for (OfferDefinition def : catalog.offersFor(session.role())) {
            int rem = remainingStock(session.merchantUuid(), def);
            ResolvedOffer ro = catalog.resolveLive(def, config, rem);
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
                true,
                views));
    }

    private void refreshIfOpen(ServerPlayer player) {
        ActiveSession s = sessions.get(player.getUUID());
        if (s != null) {
            sendSnapshot(player, s);
        }
    }

    private String buildPreviewSummary(OfferDefinition def) {
        if (def.tradeClass() == TradeClass.GACHA_POKEMON && !def.pokemonPoolId().isBlank()) {
            List<PokemonRewardCatalog.RawEntry> pool = PokemonRewardCatalog.get().entriesInPool(def.pokemonPoolId());
            int totalW = pool.stream().mapToInt(PokemonRewardCatalog.RawEntry::weight).sum();
            return "Pool '" + def.pokemonPoolId() + "': " + pool.size() + " species | total weight=" + totalW
                    + " | shiny default=1/2048, boosted=1/512, yes=100%";
        }
        if (def.tradeClass() == TradeClass.ITEM_FOR_ITEM) {
            return def.costQuantity() + "x " + def.costItemId() + " -> " + def.rewardQuantity() + "x " + def.rewardItemId();
        }
        return def.notes();
    }

    private List<PokemonRewardCatalog.ValidatedEntry> validatedPokemonPool(String poolId) {
        PokemonRewardCatalog.ValidationReport report = pokemonValidationCache;
        if (report == null) {
            report = PokemonRewardCatalog.get().validateAgainstCobblemon();
            pokemonValidationCache = report;
        }
        return report.validEntries().stream().filter(e -> e.raw().pool().equals(poolId)).toList();
    }

    private String readBalanceText(ServerPlayer player) {
        CasinoEconomy eco = economy();
        if (eco == null || !eco.isAvailable()) {
            return "N/A";
        }
        try {
            return eco.balance(player).toString();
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
        return Math.max(0, offer.maxStock() - u);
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

    private static boolean canFitItemStack(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return true;
        int remaining = stack.getCount();
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            ItemStack slot = player.getInventory().items.get(i);
            if (slot.isEmpty()) {
                return true;
            }
            if (ItemStack.isSameItemSameComponents(slot, stack)) {
                int space = slot.getMaxStackSize() - slot.getCount();
                if (space > 0) {
                    remaining -= space;
                    if (remaining <= 0) return true;
                }
            }
        }
        return false;
    }
}
