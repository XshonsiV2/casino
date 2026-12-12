package com.xshonsi.cobbleroyale.merchant;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.pokemon.FormData;
import com.cobblemon.mod.common.pokemon.Species;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * F7 — Complete 270/270 Pokemon reward catalog loaded from bundled reference defaults.
 * Preserves all 6 pools (common 45, uncommon 41, rare 47, ultrarare 45, legendary 49, bonus 43;
 * never invents an 'event' pool).
 *
 * Validates every single row against Cobblemon 1.8.4's real PokemonSpecies and PokemonProperties
 * parser without inventing forms, aspects, or global probabilities.
 */
public final class PokemonRewardCatalog {
    public static final int EXPECTED_TOTAL_ROWS = 270;
    public static final Set<String> VALID_POOLS = Set.of("common", "uncommon", "rare", "ultrarare", "legendary", "bonus");
    public static final Set<String> VALID_SHINY_MODES = Set.of("default", "boosted", "yes");
    private static final String RESOURCE_PATH = "/data/cobbleroyale/merchants/pokemon_rewards_defaults.json";
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public record RawEntry(
            int rowIndex,
            String pool,
            String rawPokemonId,
            int level,
            int ivsPerStat,
            String shinyMode,
            int weight
    ) {}

    public record ValidatedEntry(
            RawEntry raw,
            String resolvedSpeciesName,
            String cobblemonProperties,
            boolean valid,
            String rejectionReason
    ) {}

    public record ValidationReport(
            int totalRows,
            int validCount,
            int rejectedCount,
            Map<String, Integer> countsByPool,
            Map<String, Integer> totalWeightByPool,
            List<ValidatedEntry> validEntries,
            List<ValidatedEntry> rejectedEntries
    ) {}

    private final List<RawEntry> rawEntries;
    private static volatile PokemonRewardCatalog INSTANCE;

    public static PokemonRewardCatalog get() {
        PokemonRewardCatalog current = INSTANCE;
        if (current == null) {
            synchronized (PokemonRewardCatalog.class) {
                current = INSTANCE;
                if (current == null) {
                    current = loadDefault();
                    INSTANCE = current;
                }
            }
        }
        return current;
    }

    public static PokemonRewardCatalog loadDefault() {
        List<RawEntry> list = new ArrayList<>();
        try (InputStream in = PokemonRewardCatalog.class.getResourceAsStream(RESOURCE_PATH)) {
            if (in == null) {
                throw new IllegalStateException("Missing bundled Pokemon rewards resource: " + RESOURCE_PATH);
            }
            JsonObject root = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
            JsonArray arr = root.getAsJsonArray("entries");
            for (JsonElement el : arr) {
                JsonObject obj = el.getAsJsonObject();
                list.add(new RawEntry(
                        obj.get("rowIndex").getAsInt(),
                        obj.get("pool").getAsString(),
                        obj.get("pokemonId").getAsString(),
                        obj.get("level").getAsInt(),
                        obj.get("ivsPerStat").getAsInt(),
                        obj.get("shinyMode").getAsString(),
                        obj.get("weight").getAsInt()));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load bundled Pokemon rewards catalog", e);
        }
        return new PokemonRewardCatalog(list);
    }

    public PokemonRewardCatalog(List<RawEntry> rawEntries) {
        this.rawEntries = List.copyOf(rawEntries);
    }

    public List<RawEntry> rawEntries() {
        return rawEntries;
    }

    public List<RawEntry> entriesInPool(String pool) {
        return rawEntries.stream().filter(e -> e.pool().equals(pool)).toList();
    }

    /**
     * Translates reference regional/gender naming (alolan_*, galarian_*, hisuian_*, paldean_*, *_m, *_f)
     * into explicit Cobblemon properties syntax WITHOUT inventing unknown custom forms (e.g. netherite_*).
     */
    public static String toExplicitPropertiesString(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return "";
        }
        String trimmed = rawId.trim().toLowerCase(Locale.ROOT);
        String aspect = null;
        String base = trimmed;
        if (base.startsWith("alolan_")) {
            base = base.substring("alolan_".length());
            aspect = "alolan";
        } else if (base.startsWith("galarian_")) {
            base = base.substring("galarian_".length());
            aspect = "galarian";
        } else if (base.startsWith("hisuian_")) {
            base = base.substring("hisuian_".length());
            aspect = "hisuian";
        } else if (base.startsWith("paldean_")) {
            base = base.substring("paldean_".length());
            aspect = "paldean";
        }
        String gender = null;
        if (base.endsWith("_m") && base.length() > 2) {
            base = base.substring(0, base.length() - 2);
            gender = "male";
        } else if (base.endsWith("_f") && base.length() > 2) {
            base = base.substring(0, base.length() - 2);
            gender = "female";
        }
        StringBuilder sb = new StringBuilder(base);
        if (aspect != null) {
            sb.append(' ').append(aspect);
        }
        if (gender != null) {
            sb.append(" gender=").append(gender);
        }
        return sb.toString();
    }

    /**
     * Validates all 270 entries against the live Cobblemon 1.8.4 species registry & PokemonProperties parser.
     * Accounts for 270/270 rows (valid + rejected = 270) with explicit rejection reasons.
     */
    public ValidationReport validateAgainstCobblemon() {
        List<ValidatedEntry> valid = new ArrayList<>();
        List<ValidatedEntry> rejected = new ArrayList<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, Integer> weights = new LinkedHashMap<>();
        for (String p : List.of("common", "uncommon", "rare", "ultrarare", "legendary", "bonus")) {
            counts.put(p, 0);
            weights.put(p, 0);
        }

        for (RawEntry entry : rawEntries) {
            counts.merge(entry.pool(), 1, Integer::sum);
            ValidatedEntry result = validateSingle(entry);
            if (result.valid()) {
                valid.add(result);
                weights.merge(entry.pool(), entry.weight(), Integer::sum);
            } else {
                rejected.add(result);
            }
        }
        return new ValidationReport(
                rawEntries.size(),
                valid.size(),
                rejected.size(),
                Collections.unmodifiableMap(counts),
                Collections.unmodifiableMap(weights),
                List.copyOf(valid),
                List.copyOf(rejected));
    }

    /** Validates a direct featured Pokemon contract against live Cobblemon 1.8.4 without modifying the 6 gacha pools. */
    public static ValidatedEntry validateDirect(String speciesId, int level, int ivsPerStat, String shinyMode) {
        RawEntry proxy = new RawEntry(0, "bonus", speciesId, level, ivsPerStat, shinyMode, 1);
        ValidatedEntry checked = validateSingle(proxy);
        RawEntry directRaw = new RawEntry(0, "direct", speciesId, level, ivsPerStat, shinyMode, 1);
        return new ValidatedEntry(directRaw, checked.resolvedSpeciesName(), checked.cobblemonProperties(),
                checked.valid(), checked.rejectionReason());
    }

    public static ValidatedEntry validateSingle(RawEntry entry) {
        if (entry == null) {
            return new ValidatedEntry(null, "", "", false, "Null entry");
        }
        if (!VALID_POOLS.contains(entry.pool())) {
            return new ValidatedEntry(entry, "", "", false, "Unsupported pool '" + entry.pool() + "'");
        }
        if (entry.level() < 1 || entry.level() > 100) {
            return new ValidatedEntry(entry, "", "", false, "Level out of bounds (1..100): " + entry.level());
        }
        if (entry.ivsPerStat() < 0 || entry.ivsPerStat() > 31) {
            return new ValidatedEntry(entry, "", "", false, "IVs per stat out of bounds (0..31): " + entry.ivsPerStat());
        }
        if (!VALID_SHINY_MODES.contains(entry.shinyMode())) {
            return new ValidatedEntry(entry, "", "", false, "Unrecognized shiny mode: '" + entry.shinyMode() + "'");
        }
        if (entry.weight() <= 0) {
            return new ValidatedEntry(entry, "", "", false, "Weight must be > 0: " + entry.weight());
        }

        String propsText = toExplicitPropertiesString(entry.rawPokemonId());
        if (propsText.isBlank()) {
            return new ValidatedEntry(entry, "", "", false, "Blank pokemonId");
        }
        String speciesToken = propsText.split("\\s+")[0];
        Species species = PokemonSpecies.INSTANCE.getByName(speciesToken);
        if (species == null) {
            return new ValidatedEntry(entry, "", propsText, false,
                    "Species '" + speciesToken + "' (raw='" + entry.rawPokemonId() + "') not registered in Cobblemon");
        }

        PokemonProperties parsed;
        try {
            parsed = PokemonProperties.Companion.parse(propsText);
        } catch (RuntimeException e) {
            return new ValidatedEntry(entry, species.getName(), propsText, false,
                    "PokemonProperties.parse failed: " + e.getMessage());
        }
        if (parsed.getSpecies() == null || !parsed.getSpecies().equalsIgnoreCase(species.getResourceIdentifier().getPath())) {
            return new ValidatedEntry(entry, species.getName(), propsText, false,
                    "Parsed species mismatch for '" + propsText + "'");
        }

        // Verify any requested regional aspect actually corresponds to a registered Cobblemon form of this species
        for (String aspect : parsed.getAspects()) {
            if (List.of("alolan", "galarian", "hisuian", "paldean").contains(aspect)) {
                boolean hasForm = false;
                for (FormData form : species.getForms()) {
                    if (form.getAspects().contains(aspect)
                            || form.getName().toLowerCase(Locale.ROOT).contains(aspect)) {
                        hasForm = true;
                        break;
                    }
                }
                if (!hasForm) {
                    return new ValidatedEntry(entry, species.getName(), propsText, false,
                            "Species '" + species.getName() + "' has no registered Cobblemon form for aspect '" + aspect + "'");
                }
            }
        }
        return new ValidatedEntry(entry, species.getName(), propsText, true, "");
    }

    static Map<String, List<MerchantNetworking.SpeciesOdds>> speciesOdds(List<ValidatedEntry> entries) {
        Map<String, Map<String, Integer>> pools = new LinkedHashMap<>();
        for (ValidatedEntry entry : entries) {
            if (entry.valid() && entry.raw().weight() > 0) {
                pools.computeIfAbsent(entry.raw().pool(), ignored -> new LinkedHashMap<>())
                        .merge(entry.raw().rawPokemonId(), entry.raw().weight(), Math::addExact);
            }
        }
        Map<String, List<MerchantNetworking.SpeciesOdds>> result = new LinkedHashMap<>();
        for (var pool : pools.entrySet()) {
            int total = pool.getValue().values().stream().reduce(0, Math::addExact);
            List<MerchantNetworking.SpeciesOdds> probabilities = pool.getValue().entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
                    .map(entry -> new MerchantNetworking.SpeciesOdds(entry.getKey(), entry.getValue(), total))
                    .toList();
            result.put(pool.getKey(), probabilities);
        }
        return Map.copyOf(result);
    }

    /** Server-authoritative weighted selection within a validated pool (weights kept raw, never invented). */
    public static Optional<ValidatedEntry> selectWeighted(List<ValidatedEntry> validatedPool, Random random) {
        if (validatedPool == null || validatedPool.isEmpty()) {
            return Optional.empty();
        }
        int totalWeight = 0;
        for (ValidatedEntry e : validatedPool) {
            if (e.valid() && e.raw().weight() > 0) {
                totalWeight += e.raw().weight();
            }
        }
        if (totalWeight <= 0) {
            return Optional.empty();
        }
        int roll = random.nextInt(totalWeight);
        int acc = 0;
        for (ValidatedEntry e : validatedPool) {
            if (!e.valid() || e.raw().weight() <= 0) {
                continue;
            }
            acc += e.raw().weight();
            if (roll < acc) {
                return Optional.of(e);
            }
        }
        return Optional.of(validatedPool.get(validatedPool.size() - 1));
    }

    /** Evaluates shiny roll faithfully: default = 1/2048, boosted = 1/512, yes = guaranteed. */
    public static boolean rollShiny(String shinyMode, Random random) {
        return switch (shinyMode) {
            case "yes" -> true;
            case "boosted" -> random.nextInt(512) == 0;
            case "default" -> random.nextInt(2048) == 0;
            default -> false;
        };
    }

    /**
     * Writes the isolated non-autoloaded balance proposal JSON and pokemon_rejected.csv
     * (accounting for all 270/270 rows).
     */
    public static void writeProposalAndRejections(ValidationReport report, Path proposalJsonPath, Path rejectedCsvPath)
            throws IOException {
        if (proposalJsonPath.getParent() != null) {
            Files.createDirectories(proposalJsonPath.getParent());
        }
        if (rejectedCsvPath.getParent() != null) {
            Files.createDirectories(rejectedCsvPath.getParent());
        }

        JsonObject doc = new JsonObject();
        doc.addProperty("schema", 1);
        doc.addProperty("status", "PROPOSAL_ONLY_NOT_AUTOLOADED");
        doc.addProperty("pokemonRewardsEnabledDefault", false);
        doc.addProperty("note", "Validated against Cobblemon 1.8.4 PokemonSpecies & PokemonProperties. Raw reference weights preserved without inventing global probabilities or an event pool.");
        doc.addProperty("shinySemantics", "default=1/2048, boosted=1/512, yes=guaranteed");
        doc.addProperty("totalSourceRows", report.totalRows());
        doc.addProperty("validCount", report.validCount());
        doc.addProperty("rejectedCount", report.rejectedCount());

        JsonObject poolsObj = new JsonObject();
        for (String pool : List.of("common", "uncommon", "rare", "ultrarare", "legendary", "bonus")) {
            JsonObject pObj = new JsonObject();
            int poolWeight = report.totalWeightByPool().getOrDefault(pool, 0);
            pObj.addProperty("sourceRowCount", report.countsByPool().getOrDefault(pool, 0));
            pObj.addProperty("validTotalWeight", poolWeight);
            JsonArray arr = new JsonArray();
            for (ValidatedEntry ve : report.validEntries()) {
                if (!ve.raw().pool().equals(pool)) continue;
                JsonObject e = new JsonObject();
                e.addProperty("rowIndex", ve.raw().rowIndex());
                e.addProperty("rawPokemonId", ve.raw().rawPokemonId());
                e.addProperty("cobblemonProperties", ve.cobblemonProperties());
                e.addProperty("level", ve.raw().level());
                e.addProperty("ivsPerStat", ve.raw().ivsPerStat());
                e.addProperty("shinyMode", ve.raw().shinyMode());
                e.addProperty("weight", ve.raw().weight());
                if (poolWeight > 0) {
                    e.addProperty("relativeWeightInValidPoolPct",
                            Math.round((ve.raw().weight() * 1000000.0) / poolWeight) / 10000.0);
                }
                arr.add(e);
            }
            pObj.add("entries", arr);
            poolsObj.add(pool, pObj);
        }
        doc.add("pools", poolsObj);
        Files.writeString(proposalJsonPath, PRETTY_GSON.toJson(doc) + "\n", StandardCharsets.UTF_8);

        StringBuilder csv = new StringBuilder("row_index,pool,raw_pokemon_id,level,ivs_per_stat,shiny_mode,weight,rejection_reason\n");
        for (ValidatedEntry rej : report.rejectedEntries()) {
            RawEntry r = rej.raw();
            csv.append(r.rowIndex()).append(',')
               .append(r.pool()).append(',')
               .append(escapeCsv(r.rawPokemonId())).append(',')
               .append(r.level()).append(',')
               .append(r.ivsPerStat()).append(',')
               .append(r.shinyMode()).append(',')
               .append(r.weight()).append(',')
               .append(escapeCsv(rej.rejectionReason())).append('\n');
        }
        Files.writeString(rejectedCsvPath, csv.toString(), StandardCharsets.UTF_8);
    }

    private static String escapeCsv(String v) {
        if (v == null) return "";
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
