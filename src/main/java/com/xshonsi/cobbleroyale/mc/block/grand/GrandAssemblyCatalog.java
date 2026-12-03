package com.xshonsi.cobbleroyale.mc.block.grand;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Classpath-backed catalog of all 31 Codex Grand V3 manifests (5 Grand Classics + 12 Grand V3 Minigames + 14 Grand Furniture).
 * Works identically in Minecraft runtime and pure headless JUnit tests.
 */
public final class GrandAssemblyCatalog {
    public static final List<String> CLASSIC_GAME_KEYS = List.of(
            "slots", "blackjack", "poker", "european_roulette", "american_roulette"
    );
    public static final List<String> EXPANSION_GAME_KEYS = List.of(
            "coin_flip", "hilo", "chuck_a_luck", "red_dog",
            "fan_tan", "andar_bahar", "boule", "stud",
            "mines", "limbo", "crash", "omaha"
    );
    public static final List<String> FURNITURE_KEYS = List.of(
            "royale_automaton_grand", "royale_carpet", "royale_chandelier", "royale_column",
            "royale_floor_lamp", "royale_reception", "royale_screen", "royale_settee",
            "royale_sign_cards", "royale_sign_classic", "royale_sign_mechanisms", "royale_sign_royale",
            "royale_table_perch", "royale_vitrine"
    );

    private static final Map<String, GrandAssemblySpec> BY_KEY;
    private static final Map<String, GrandAssemblySpec> BY_BLOCK_ID;

    static {
        Map<String, GrandAssemblySpec> byKey = new LinkedHashMap<>();
        Map<String, GrandAssemblySpec> byBlock = new LinkedHashMap<>();
        loadKeys(CLASSIC_GAME_KEYS, byKey, byBlock);
        loadKeys(EXPANSION_GAME_KEYS, byKey, byBlock);
        loadKeys(FURNITURE_KEYS, byKey, byBlock);
        BY_KEY = Collections.unmodifiableMap(byKey);
        BY_BLOCK_ID = Collections.unmodifiableMap(byBlock);
    }

    private static void loadKeys(List<String> keys, Map<String, GrandAssemblySpec> byKey,
                                 Map<String, GrandAssemblySpec> byBlock) {
        for (String key : keys) {
            String path = "/data/cobbleroyale/grand_v3/manifests/" + key + ".json";
            try (InputStream stream = GrandAssemblyCatalog.class.getResourceAsStream(path)) {
                if (stream == null) {
                    throw new IllegalStateException("Missing Grand V3 manifest resource: " + path);
                }
                JsonObject obj = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                GrandAssemblySpec spec = GrandAssemblySpec.parse(key, obj);
                byKey.put(key, spec);
                byBlock.put(spec.blockId(), spec);
            } catch (IOException e) {
                throw new IllegalStateException("Failed to read Grand V3 manifest: " + path, e);
            }
        }
    }

    private GrandAssemblyCatalog() {}

    public static GrandAssemblySpec byKey(String key) {
        GrandAssemblySpec spec = BY_KEY.get(key);
        if (spec == null) {
            throw new IllegalArgumentException("Unknown Grand V3 assembly key: " + key);
        }
        return spec;
    }

    public static GrandAssemblySpec byBlockId(String blockId) {
        return BY_BLOCK_ID.get(blockId);
    }

    public static GrandAssemblySpec forClassic(GameKind kind) {
        return byKey(kind.id());
    }

    public static GrandAssemblySpec forMinigame(MinigameId id) {
        return byKey(id.id());
    }

    public static Collection<GrandAssemblySpec> all() {
        return BY_KEY.values();
    }
}
