package com.xshonsi.cobbleroyale.merchant;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * F7 — Safe Cobblemon 1.8.4 Pokemon reward delivery using real Party & PC storage APIs.
 * Stamps a durable operationId in Pokemon.getPersistentData() and records the persistent
 * Pokemon UUID so delivery evidence survives slot moves and server restarts across Party & PC.
 *
 * Uses dynamic dispatch on Cobblemon's storage objects so Java compilation does not require
 * kotlin-stdlib KMappedMarker on compileClasspath (kotlin.stdlib.default.dependency=false).
 */
public final class PokemonRewardDelivery {
    public static final String NBT_OPERATION_ID_KEY = "cobbleroyale_merchant_op_id";

    public record Appearance(ResourceLocation speciesId, Set<String> aspects) {
        public Appearance {
            aspects = Set.copyOf(aspects);
        }
    }

    public record DeliveryResult(boolean delivered, String destination, UUID pokemonUuid, String summary,
                                 Appearance appearance) {
        public DeliveryResult(boolean delivered, String destination, UUID pokemonUuid, String summary) {
            this(delivered, destination, pokemonUuid, summary, null);
        }
    }

    private PokemonRewardDelivery() {}

    /** Checks whether the player has at least one open slot in Party or PC BEFORE debiting. */
    public static boolean hasStorageCapacity(ServerPlayer player) {
        Object party = getPartyStore(player);
        if (invokeInt(party, "occupied") < invokeInt(party, "size")) {
            return true;
        }
        Object pc = getPcStore(player);
        return invokeNoArg(pc, "getFirstAvailablePosition") != null;
    }

    public static int partyOccupiedCount(ServerPlayer player) {
        return invokeInt(getPartyStore(player), "occupied");
    }

    /**
     * Scans BOTH Party and PC (independent of slot position) for an already-delivered Pokemon
     * bearing this exact operationId in its persistent NBT data.
     */
    public static Optional<UUID> findDeliveredPokemonUuid(ServerPlayer player, String operationId) {
        if (operationId == null || operationId.isBlank()) {
            return Optional.empty();
        }
        Object party = getPartyStore(player);
        int partySize = invokeInt(party, "size");
        for (int i = 0; i < partySize; i++) {
            Pokemon p = invokeGetByIndex(party, i);
            if (p != null && operationId.equals(p.getPersistentData().getString(NBT_OPERATION_ID_KEY))) {
                return Optional.of(p.getUuid());
            }
        }
        Object pc = getPcStore(player);
        @SuppressWarnings("unchecked")
        List<Object> boxes = (List<Object>) invokeNoArg(pc, "getBoxes");
        if (boxes != null) {
            for (Object box : boxes) {
                for (int slot = 0; slot < 30; slot++) {
                    Pokemon p = invokeGetByIndex(box, slot);
                    if (p != null && operationId.equals(p.getPersistentData().getString(NBT_OPERATION_ID_KEY))) {
                        return Optional.of(p.getUuid());
                    }
                }
            }
        }
        return Optional.empty();
    }

    static DeliveryResult claimPurchased(ServerPlayer player, UUID operation,
                                         PokemonRewardCatalog.ValidatedEntry entry, boolean shiny) throws IOException {
        var receipt = PokemonClaimReceipts.pathFor(player, operation);
        Optional<UUID> legacy = findDeliveredPokemonUuid(player, operation.toString());
        if (legacy.isEmpty() && !hasStorageCapacity(player)) {
            return new DeliveryResult(false, "FULL", null, "Party and PC storage are full");
        }
        if (!PokemonClaimReceipts.reserve(receipt, player.getUUID())) {
            return new DeliveryResult(false, "CLAIM_RECORDED", null, "This operation already has a durable claim receipt");
        }
        if (legacy.isPresent()) {
            return new DeliveryResult(true, "ALREADY_PRESENT", legacy.get(), "Recorded an existing V4.1 reward");
        }

        // An exception may follow a successful native write. Keep the receipt in that case.
        DeliveryResult result = deliverIdempotent(player, operation.toString(), entry, shiny);
        if (!result.delivered()) {
            PokemonClaimReceipts.releaseUndelivered(receipt);
        }
        return result;
    }

    /**
     * Idempotent server-side Pokemon creation & Party/PC delivery for a pre-selected validated entry.
     * Never rerolls species/shiny: caller must pass the pre-selected entry & shiny boolean persisted
     * before debiting.
     */
    public static DeliveryResult deliverIdempotent(
            ServerPlayer player,
            String operationId,
            PokemonRewardCatalog.ValidatedEntry entry,
            boolean shiny
    ) {
        Optional<UUID> existing = findDeliveredPokemonUuid(player, operationId);
        if (existing.isPresent()) {
            return new DeliveryResult(true, "ALREADY_PRESENT", existing.get(),
                    entry.resolvedSpeciesName() + " (existing uuid=" + existing.get() + ")");
        }
        if (!hasStorageCapacity(player)) {
            return new DeliveryResult(false, "FULL", null, "Party and PC storage are full");
        }

        Pokemon pokemon = PokemonProperties.Companion.parse(entry.cobblemonProperties()).create();
        pokemon.setLevel(entry.raw().level());
        int iv = entry.raw().ivsPerStat();
        pokemon.setIV(Stats.HP, iv);
        pokemon.setIV(Stats.ATTACK, iv);
        pokemon.setIV(Stats.DEFENCE, iv);
        pokemon.setIV(Stats.SPECIAL_ATTACK, iv);
        pokemon.setIV(Stats.SPECIAL_DEFENCE, iv);
        pokemon.setIV(Stats.SPEED, iv);
        pokemon.setShiny(shiny);
        pokemon.getPersistentData().putString(NBT_OPERATION_ID_KEY, operationId);

        Object party = getPartyStore(player);
        if (invokeInt(party, "occupied") < invokeInt(party, "size") && invokeAdd(party, pokemon)) {
            return deliveredPokemon("PARTY", pokemon, entry, shiny);
        }
        Object pc = getPcStore(player);
        if (invokeNoArg(pc, "getFirstAvailablePosition") != null && invokeAdd(pc, pokemon)) {
            return deliveredPokemon("PC", pokemon, entry, shiny);
        }
        return new DeliveryResult(false, "FULL", null, "Party and PC storage became full before delivery");
    }

    private static DeliveryResult deliveredPokemon(String destination, Pokemon pokemon,
                                                     PokemonRewardCatalog.ValidatedEntry entry, boolean shiny) {
        return new DeliveryResult(true, destination, pokemon.getUuid(),
                entry.resolvedSpeciesName() + " Lv." + entry.raw().level() + (shiny ? " [Shiny]" : ""),
                new Appearance(pokemon.getSpecies().getResourceIdentifier(), pokemon.getAspects()));
    }

    private static Object getPartyStore(ServerPlayer player) {
        try {
            Object storage = Cobblemon.INSTANCE.getStorage();
            Method m = storage.getClass().getMethod("getParty", ServerPlayer.class);
            return m.invoke(storage, player);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cobblemon StorageManager.getParty(ServerPlayer) unavailable", e);
        }
    }

    private static Object getPcStore(ServerPlayer player) {
        try {
            Object storage = Cobblemon.INSTANCE.getStorage();
            Method m = storage.getClass().getMethod("getPC", ServerPlayer.class);
            return m.invoke(storage, player);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cobblemon StorageManager.getPC(ServerPlayer) unavailable", e);
        }
    }

    private static Object invokeNoArg(Object target, String name) {
        try {
            return target.getClass().getMethod(name).invoke(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Missing Cobblemon method " + name, e);
        }
    }

    private static int invokeInt(Object target, String name) {
        Object res = invokeNoArg(target, name);
        return res instanceof Number n ? n.intValue() : 0;
    }

    private static Pokemon invokeGetByIndex(Object target, int idx) {
        try {
            Method m = target.getClass().getMethod("get", int.class);
            return (Pokemon) m.invoke(target, idx);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Missing Cobblemon method get(int)", e);
        }
    }

    private static boolean invokeAdd(Object store, Pokemon pokemon) {
        try {
            Method m = store.getClass().getMethod("add", Pokemon.class);
            return Boolean.TRUE.equals(m.invoke(store, pokemon));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cobblemon store missing add(Pokemon)", e);
        }
    }
}
