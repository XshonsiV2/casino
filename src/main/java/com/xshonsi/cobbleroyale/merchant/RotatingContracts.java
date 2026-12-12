package com.xshonsi.cobbleroyale.merchant;

import com.google.gson.Gson;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class RotatingContracts {
    public static final String ITEM_ID = "cobbleroyale:royale_species_contract";
    private static final String RESOURCE = "/data/cobbleroyale/merchants/rotating_contracts.json";
    private static final Map<String, Contract> CONTRACTS = load();

    private RotatingContracts() {}

    public record Contract(String variant, int level, int ivsPerStat, String shinyMode) {
        public PokemonRewardCatalog.ValidatedEntry validate() {
            return PokemonRewardCatalog.validateDirect(variant, level, ivsPerStat, shinyMode);
        }
    }

    private record Entries(List<Contract> entries) {}

    public static Contract find(String variant) {
        return CONTRACTS.get(variant);
    }

    private static Map<String, Contract> load() {
        try (InputStream stream = RotatingContracts.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("Missing guaranteed species contracts");
            }
            Entries root = new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), Entries.class);
            Map<String, Contract> contracts = new LinkedHashMap<>();
            for (Contract contract : root.entries()) {
                if (contract.variant().isBlank() || contract.level() < 1 || contract.level() > 100
                        || contract.ivsPerStat() < 0 || contract.ivsPerStat() > 31
                        || !PokemonRewardCatalog.VALID_SHINY_MODES.contains(contract.shinyMode())
                        || contracts.put(contract.variant(), contract) != null) {
                    throw new IllegalStateException("Invalid or duplicate species contract " + contract.variant());
                }
            }
            return Map.copyOf(contracts);
        } catch (IOException failure) {
            throw new IllegalStateException("Unable to load guaranteed species contracts", failure);
        }
    }
}
