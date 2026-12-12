package com.xshonsi.cobbleroyale.merchant;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CapsuleArtAssetsTest {
    private static final String MODELS = "/assets/cobbleroyale/models/item/";
    private static final Set<String> VIEWS = Set.of("gui", "ground", "fixed", "head",
            "firstperson_righthand", "firstperson_lefthand", "thirdperson_righthand", "thirdperson_lefthand");

    @Test
    void everyCapsuleHasAnAtlasAndTwoGeometryPreservingOpeningParts() throws IOException {
        for (String tier : List.of("common", "uncommon", "rare", "bonus", "ultrarare", "legendary")) {
            String id = "royale_capsule_" + tier;
            var closed = json(MODELS + id + ".json");
            assertEquals(VIEWS, closed.getAsJsonObject("display").keySet());
            assertEquals("cobbleroyale:item/" + id, closed.getAsJsonObject("textures").get("shell").getAsString());
            try (var stream = getClass().getResourceAsStream("/assets/cobbleroyale/textures/item/" + id + ".png")) {
                assertNotNull(stream, id);
                var atlas = ImageIO.read(stream);
                assertEquals(64, atlas.getWidth(), id);
                assertEquals(64, atlas.getHeight(), id);
            }

            var complete = closed.getAsJsonArray("elements");
            var parts = new JsonArray();
            var overrides = closed.getAsJsonArray("overrides");
            for (String part : List.of("base", "lid")) {
                int index = "base".equals(part) ? 0 : 1;
                var override = overrides.get(index).getAsJsonObject();
                assertEquals(6101 + index, override.getAsJsonObject("predicate").get("custom_model_data").getAsInt());
                assertEquals("cobbleroyale:item/capsule/" + tier + "_" + part, override.get("model").getAsString());
                parts.addAll(json(MODELS + "capsule/" + tier + "_" + part + ".json").getAsJsonArray("elements"));
            }
            assertEquals(complete, parts, id);
            assertTrue(complete.size() >= 20 && complete.size() <= 36, id);
            int quads = 0;
            for (var cube : complete) {
                var element = cube.getAsJsonObject();
                for (int i = 0; i < 3; i++) {
                    assertTrue(element.getAsJsonArray("from").get(i).getAsFloat()
                            < element.getAsJsonArray("to").get(i).getAsFloat(), id);
                }
                for (var face : element.getAsJsonObject("faces").asMap().values()) {
                    var surface = face.getAsJsonObject();
                    assertEquals("#shell", surface.get("texture").getAsString(), id);
                    for (var uv : surface.getAsJsonArray("uv")) {
                        assertTrue(uv.getAsFloat() > 0 && uv.getAsFloat() < 16, id);
                    }
                    ++quads;
                }
            }
            assertTrue(quads <= 196, id);
        }
    }

    private JsonObject json(String path) throws IOException {
        try (var stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
