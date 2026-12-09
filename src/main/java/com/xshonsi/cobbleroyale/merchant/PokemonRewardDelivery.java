package com.xshonsi.cobbleroyale.merchant;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.api.storage.party.PlayerPartyStore;
import com.cobblemon.mod.common.api.storage.pc.PCStore;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.UUID;

/**
 * F7 — Safe Cobblemon 1.8.4 Pokemon reward delivery using real Party & PC storage APIs.
 * Stamps a durable operationId in Pokemon.getPersistentData() and records the persistent
 * Pokemon UUID so delivery evidence survives slot moves and server restarts across Party & PC.
 *
 * Only invoked when BOTH pokemonRewardsEnabled=true AND cdPurchasesEnabled=true (both false by default).
 */
public final class PokemonRewardDelivery {
    public static final String NBT_OPERATION_ID_KEY = "cobbleroyale_merchant_op_id";

    public record DeliveryResult(boolean delivered, String destination, UUID pokemonUuid, String summary) {}

    private PokemonRewardDelivery() {}

    /** Checks whether the player has at least one open slot in Party or PC BEFORE debiting. */
    public static boolean hasStorageCapacity(ServerPlayer player) {
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
        if (party.getFirstAvailablePosition() != null) {
            return true;
        }
        PCStore pc = Cobblemon.INSTANCE.getStorage().getPC(player);
        return pc.getFirstAvailablePosition() != null;
    }

    /**
     * Scans BOTH Party and PC (independent of slot position) for an already-delivered Pokemon
     * bearing this exact operationId in its persistent NBT data.
     */
    public static Optional<UUID> findDeliveredPokemonUuid(ServerPlayer player, String operationId) {
        if (operationId == null || operationId.isBlank()) {
            return Optional.empty();
        }
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
        for (Pokemon p : party) {
            if (p != null && operationId.equals(p.getPersistentData().getString(NBT_OPERATION_ID_KEY))) {
                return Optional.of(p.getUuid());
            }
        }
        PCStore pc = Cobblemon.INSTANCE.getStorage().getPC(player);
        for (Pokemon p : pc) {
            if (p != null && operationId.equals(p.getPersistentData().getString(NBT_OPERATION_ID_KEY))) {
                return Optional.of(p.getUuid());
            }
        }
        return Optional.empty();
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
        // Idempotency guard: if this operationId is already present anywhere in Party or PC, do not duplicate!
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

        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
        if (party.getFirstAvailablePosition() != null && party.add(pokemon)) {
            return new DeliveryResult(true, "PARTY", pokemon.getUuid(),
                    entry.resolvedSpeciesName() + " Lv." + entry.raw().level() + (shiny ? " [Shiny]" : ""));
        }
        PCStore pc = Cobblemon.INSTANCE.getStorage().getPC(player);
        if (pc.getFirstAvailablePosition() != null && pc.add(pokemon)) {
            return new DeliveryResult(true, "PC", pokemon.getUuid(),
                    entry.resolvedSpeciesName() + " Lv." + entry.raw().level() + (shiny ? " [Shiny]" : ""));
        }
        return new DeliveryResult(false, "FULL", null, "Party and PC storage became full before delivery");
    }
}
