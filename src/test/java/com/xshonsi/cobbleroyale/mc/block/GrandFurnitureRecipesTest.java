package com.xshonsi.cobbleroyale.mc.block;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GrandFurnitureRecipesTest {

    private static final List<String> GRAND_FURNITURE = List.of(
            "royale_reception", "royale_chandelier", "royale_automaton_grand",
            "royale_settee", "royale_screen", "royale_column",
            "royale_floor_lamp", "royale_vitrine", "royale_carpet",
            "royale_sign_royale", "royale_sign_classic", "royale_sign_cards",
            "royale_sign_mechanisms", "royale_table_perch"
    );

    @Test
    void allFourteenGrandDecorativeFurnishingsHaveUniqueValidShapedRecipes() throws IOException {
        Map<String, String> signatures = new HashMap<>();
        for (String id : com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog.FURNITURE_KEYS) {
            String path = "data/cobbleroyale/recipe/" + id + ".json";
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(path)) {
                assertNotNull(in, "Missing recipe JSON for decorative furnishing: " + path);
                JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                assertEquals("minecraft:crafting_shaped", root.get("type").getAsString(), id);
                JsonObject result = root.getAsJsonObject("result");
                assertEquals("cobbleroyale:" + id, result.get("id").getAsString(), id);
                int count = result.get("count").getAsInt();
                assertTrue(count >= 1 && count <= 4, "Balanced output count for " + id);

                JsonObject key = root.getAsJsonObject("key");
                StringBuilder sig = new StringBuilder();
                for (JsonElement rowEl : root.getAsJsonArray("pattern")) {
                    String row = rowEl.getAsString();
                    assertEquals(3, row.length(), "3-wide pattern row for " + id);
                    for (char c : row.toCharArray()) {
                        if (c == ' ') {
                            sig.append("_;");
                        } else {
                            assertTrue(key.has(String.valueOf(c)), "Missing key '" + c + "' in " + id);
                            String item = key.getAsJsonObject(String.valueOf(c)).get("item").getAsString();
                            assertFalse(item.equals("cobbleroyale:" + id), "Self-referencing dupe loop in " + id);
                            sig.append(item).append(';');
                        }
                    }
                    sig.append('|');
                }
                String previous = signatures.put(sig.toString(), id);
                assertNull(previous, "Duplicate recipe grid between " + id + " and " + previous);
            }
        }
    }
}
