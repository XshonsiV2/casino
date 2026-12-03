package com.xshonsi.cobbleroyale.game.v3.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates optional Codex multiblock manifests and worldgen definitions against V3 safety bounds.
 * Ensures valid cobbleroyale:* IDs, allowed dimensions, bounded footprints, and zero orphaned references.
 */
public final class V3ManifestValidator {
    public static final int MAX_FOOTPRINT_WIDTH = 9;
    public static final int MAX_FOOTPRINT_DEPTH = 9;
    public static final int MAX_FOOTPRINT_HEIGHT = 6;
    public static final int MAX_FOOTPRINT_VOLUME = 180;
    public static final int MAX_SEATS = 8;

    private static final Pattern NAMESPACED_ID = Pattern.compile("cobbleroyale:[a-z0-9_./-]+");
    private static final Set<String> ALLOWED_DIMENSIONS = Set.of(
            "minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"
    );

    public record ValidationResult(boolean valid, List<String> errors) {
        public ValidationResult {
            errors = List.copyOf(errors);
        }
    }

    private V3ManifestValidator() {}

    public static ValidationResult validateMultiblockManifest(String jsonText) {
        List<String> errors = new ArrayList<>();
        JsonObject root;
        try {
            root = JsonParser.parseString(jsonText).getAsJsonObject();
        } catch (RuntimeException e) {
            return new ValidationResult(false, List.of("Malformed multiblock manifest JSON: " + e.getMessage()));
        }
        if (!root.has("games") || !root.get("games").isJsonArray()) {
            return new ValidationResult(false, List.of("Manifest missing 'games' array"));
        }
        Set<String> seen = new HashSet<>();
        for (JsonElement elem : root.getAsJsonArray("games")) {
            if (!elem.isJsonObject()) {
                errors.add("Non-object entry in games array");
                continue;
            }
            JsonObject obj = elem.getAsJsonObject();
            String gameId = obj.has("game_id") ? obj.get("game_id").getAsString() : "";
            MinigameId parsed = MinigameId.byId(gameId);
            if (parsed == null) {
                errors.add("Unknown V3 game_id: " + gameId);
                continue;
            }
            if (!seen.add(gameId)) {
                errors.add("Duplicate game_id in manifest: " + gameId);
            }
            if (!obj.has("footprint") || !obj.get("footprint").isJsonArray()
                    || obj.getAsJsonArray("footprint").size() != 3) {
                errors.add(gameId + ": missing 3-element footprint [W,D,H]");
            } else {
                JsonArray fp = obj.getAsJsonArray("footprint");
                int w = fp.get(0).getAsInt();
                int d = fp.get(1).getAsInt();
                int h = fp.get(2).getAsInt();
                if (w < 1 || w > MAX_FOOTPRINT_WIDTH || d < 1 || d > MAX_FOOTPRINT_DEPTH
                        || h < 1 || h > MAX_FOOTPRINT_HEIGHT || (long) w * d * h > MAX_FOOTPRINT_VOLUME) {
                    errors.add(gameId + ": footprint out of bounds [" + w + "," + d + "," + h + "]");
                }
            }
            if (obj.has("seatAnchors") && obj.get("seatAnchors").isJsonArray()) {
                int seats = obj.getAsJsonArray("seatAnchors").size();
                if (seats < 1 || seats > MAX_SEATS) {
                    errors.add(gameId + ": seatAnchors count out of bounds: " + seats);
                }
            }
            if (obj.has("rootBlock")) {
                String rootBlock = obj.get("rootBlock").getAsString();
                if (!("cobbleroyale:" + parsed.rootBlockId()).equals(rootBlock)) {
                    errors.add(gameId + ": rootBlock mismatch: " + rootBlock);
                }
            }
            if (obj.has("partBlock")) {
                String partBlock = obj.get("partBlock").getAsString();
                if (!("cobbleroyale:" + parsed.partBlockId()).equals(partBlock)) {
                    errors.add(gameId + ": partBlock mismatch: " + partBlock);
                }
            }
        }
        return new ValidationResult(errors.isEmpty(), errors);
    }

    public static ValidationResult validateWorldgenManifest(String jsonText, Set<String> availableTemplates) {
        List<String> errors = new ArrayList<>();
        JsonObject root;
        try {
            root = JsonParser.parseString(jsonText).getAsJsonObject();
        } catch (RuntimeException e) {
            return new ValidationResult(false, List.of("Malformed worldgen manifest JSON: " + e.getMessage()));
        }
        if (!root.has("structures") || !root.get("structures").isJsonArray()) {
            return new ValidationResult(false, List.of("Worldgen manifest missing 'structures' array"));
        }
        Set<String> seenIds = new HashSet<>();
        for (JsonElement elem : root.getAsJsonArray("structures")) {
            if (!elem.isJsonObject()) {
                errors.add("Non-object structure entry");
                continue;
            }
            JsonObject obj = elem.getAsJsonObject();
            String id = obj.has("id") ? obj.get("id").getAsString() : "";
            if (!NAMESPACED_ID.matcher(id).matches()) {
                errors.add("Invalid structure ID: " + id);
            } else if (!seenIds.add(id)) {
                errors.add("Duplicate structure ID: " + id);
            }
            String dimension = obj.has("dimension") ? obj.get("dimension").getAsString() : "";
            if (!ALLOWED_DIMENSIONS.contains(dimension)) {
                errors.add(id + ": disallowed dimension '" + dimension + "'");
            }
            String template = obj.has("template") ? obj.get("template").getAsString() : "";
            if (!NAMESPACED_ID.matcher(template).matches()) {
                errors.add(id + ": invalid template ID '" + template + "'");
            } else if (availableTemplates != null && !availableTemplates.contains(template)) {
                errors.add(id + ": orphaned structure template reference '" + template + "'");
            }
        }
        return new ValidationResult(errors.isEmpty(), errors);
    }
}
