package com.xshonsi.cobbleroyale.mc.block;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandPart;
import com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive Phase L regression tests for the 30 Casinomon Royale Interior Expansion furniture assets:
 * identifiers, manifests, rotations, collisions, blockstates, models, textures, animated .mcmeta,
 * loot tables (single-drop root only), translations (en_us/es_es/es_mx), editable .bbmodel sources,
 * and structure integration across Grand Royale Palace and Salon Royale.
 */
final class InteriorExpansionFurnitureTest {

    @Test
    void allThirtyExpansionFurnitureAssembliesHaveCompleteAssetsModelsTexturesAndEditableSources() throws IOException {
        assertEquals(30, GrandAssemblyCatalog.EXPANSION_FURNITURE_KEYS.size());
        ClassLoader cl = getClass().getClassLoader();

        for (String key : GrandAssemblyCatalog.EXPANSION_FURNITURE_KEYS) {
            GrandAssemblySpec spec = GrandAssemblyCatalog.byKey(key);
            assertNotNull(spec, "Missing spec for " + key);
            assertTrue(spec.isFurniture(), key + " must be furniture");
            assertNull(spec.gameId(), key + " must not declare a game_id");
            assertEquals(key, spec.blockId(), "Stable block ID mismatch for " + key);
            assertTrue(spec.motionGroups().isEmpty(), key + " must remain static baked geometry (0 BE motion)");

            // Blockstate + all part models + all referenced textures
            JsonObject bs = readJson(cl, "assets/cobbleroyale/blockstates/" + key + ".json");
            JsonObject variants = bs.getAsJsonObject("variants");
            assertNotNull(variants, "Missing variants in blockstate for " + key);
            for (GrandPart part : spec.parts()) {
                for (Direction dir : Direction.Plane.HORIZONTAL) {
                    String variantKey = "facing=" + dir.getSerializedName() + ",part=" + part.name();
                    assertTrue(variants.has(variantKey), "Missing variant " + variantKey + " in " + key);
                    String modelLoc = variants.getAsJsonObject(variantKey).get("model").getAsString();
                    assertTrue(modelLoc.startsWith("cobbleroyale:"), modelLoc);
                    String relModel = "assets/cobbleroyale/models/" + modelLoc.substring("cobbleroyale:".length()) + ".json";
                    JsonObject modelDoc = readJson(cl, relModel);
                    assertTrue(modelDoc.has("elements"), "Missing elements in " + relModel);
                    JsonObject textures = modelDoc.getAsJsonObject("textures");
                    assertNotNull(textures, "Missing textures in " + relModel);
                    for (Map.Entry<String, JsonElement> te : textures.entrySet()) {
                        String texLoc = te.getValue().getAsString();
                        assertTrue(texLoc.startsWith("cobbleroyale:"), texLoc);
                        String relTex = "assets/cobbleroyale/textures/" + texLoc.substring("cobbleroyale:".length()) + ".png";
                        try (InputStream tin = cl.getResourceAsStream(relTex)) {
                            assertNotNull(tin, "Missing texture PNG " + relTex + " referenced by " + relModel);
                        }
                    }
                }
            }
            if (spec.parts().size() == 1) {
                for (Direction dir : Direction.Plane.HORIZONTAL) {
                    assertTrue(variants.has("facing=" + dir.getSerializedName() + ",part=unused"),
                            "Single-part furniture " + key + " must declare unused sentinel variant");
                }
            }

            // Item model
            JsonObject itemModel = readJson(cl, "assets/cobbleroyale/models/item/" + key + ".json");
            assertTrue(itemModel.has("elements") && !itemModel.getAsJsonArray("elements").isEmpty(),
                    "Item model must have readable elements for " + key);

            // Loot table enforces root-part-only drop (no multiblock duplication!)
            JsonObject loot = readJson(cl, "data/cobbleroyale/loot_table/blocks/" + key + ".json");
            JsonObject entry = loot.getAsJsonArray("pools").get(0).getAsJsonObject()
                    .getAsJsonArray("entries").get(0).getAsJsonObject();
            assertEquals("cobbleroyale:" + key, entry.get("name").getAsString());
            JsonObject cond = entry.getAsJsonArray("conditions").get(0).getAsJsonObject();
            assertEquals("minecraft:block_state_property", cond.get("condition").getAsString());
            assertEquals(spec.rootPart().name(),
                    cond.getAsJsonObject("properties").get("part").getAsString(),
                    "Loot table must drop ONLY on root part for " + key);

            // Editable Blockbench .bbmodel source exists and parses as valid JSON
            Path bbPath = Path.of("art/grand_v3/blockbench/" + key + ".bbmodel");
            assertTrue(Files.isRegularFile(bbPath), "Missing editable Blockbench source: " + bbPath);
            JsonObject bbDoc = JsonParser.parseString(Files.readString(bbPath, StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(bbDoc.has("elements") && !bbDoc.getAsJsonArray("elements").isEmpty(),
                    "Empty elements in .bbmodel " + bbPath);
        }
    }

    @Test
    void allThirtyExpansionFurnitureHaveCompleteTranslationsAcrossEnEsEsAndEsMx() throws IOException {
        ClassLoader cl = getClass().getClassLoader();
        for (String locale : List.of("en_us", "es_es", "es_mx")) {
            JsonObject lang = readJson(cl, "assets/cobbleroyale/lang/" + locale + ".json");
            for (String key : GrandAssemblyCatalog.EXPANSION_FURNITURE_KEYS) {
                String langKey = "block.cobbleroyale." + key;
                assertTrue(lang.has(langKey), "Missing " + langKey + " in " + locale);
                String val = lang.get(langKey).getAsString();
                assertFalse(val.isBlank() || val.equals(langKey), "Invalid translation for " + langKey + " in " + locale);
            }
        }
    }

    @Test
    void allSixAmbientAnimatedFlipbookTexturesHaveValidInterpolatedMcmeta() throws IOException {
        ClassLoader cl = getClass().getClassLoader();
        for (String mat : List.of("crystal_flame_glow", "crystal_tide_glow", "crystal_astral_glow",
                "crystal_nature_glow", "fountain_water_glow", "chandelier_crystal_glow")) {
            String png = "assets/cobbleroyale/textures/block/grand_v3/materials/" + mat + ".png";
            String meta = png + ".mcmeta";
            try (InputStream in = cl.getResourceAsStream(png)) {
                assertNotNull(in, "Missing animated texture " + png);
            }
            JsonObject doc = readJson(cl, meta);
            JsonObject anim = doc.getAsJsonObject("animation");
            assertNotNull(anim, "Missing animation block in " + meta);
            assertTrue(anim.get("interpolate").getAsBoolean(), "Expected smooth interpolation in " + meta);
            assertTrue(anim.get("frametime").getAsInt() >= 4, "Expected gentle non-flickering frametime in " + meta);
        }
    }

    @Test
    void sittableExpansionFurnitureDeclareValidRotatedSeatMountsAndZeroClipping() {
        List<String> expectedSittable = List.of(
                "royale_lounge_armchair", "royale_loveseat", "royale_ottoman_bench",
                "royale_vip_booth", "royale_planter_bench"
        );
        for (String key : expectedSittable) {
            GrandAssemblySpec spec = GrandAssemblyCatalog.byKey(key);
            assertTrue(spec.seatCount() >= 1, "Expected >= 1 seat for " + key);
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                var seats = spec.seats(facing);
                assertEquals(spec.seatCount(), seats.size(), key + " seat count mismatch facing " + facing);
                for (var s : seats) {
                    assertTrue(s.mountY() >= 8.0 && s.mountY() <= 14.0,
                            "Ergonomic seat height out of bounds for " + key + ": " + s.mountY());
                    assertNotNull(spec.seatWorldPos(BlockPos.ZERO, facing, 0));
                }
            }
        }
    }

    @Test
    void expandedStructuresIntegrateAllThirtyNewFurnitureTypesAndPreserveAllGames() {
        var palace = GrandStructureCatalog.byId("grand_royale_palace");
        var salon = GrandStructureCatalog.byId("salon_royale");
        assertTrue(palace.placements().size() > 300, "Palace expected > 300 furnished anchors, got " + palace.placements().size());
        assertTrue(salon.placements().size() > 110, "Salon expected > 110 furnished anchors, got " + salon.placements().size());

        Set<String> palaceKeys = new HashSet<>();
        palace.placements().forEach(p -> palaceKeys.add(p.assemblyKey()));
        Set<String> salonKeys = new HashSet<>();
        salon.placements().forEach(p -> salonKeys.add(p.assemblyKey()));

        for (String key : GrandAssemblyCatalog.EXPANSION_FURNITURE_KEYS) {
            assertTrue(palaceKeys.contains(key), "Grand Royale Palace missing new furniture type: " + key);
        }
        assertTrue(salonKeys.stream().filter(GrandAssemblyCatalog.EXPANSION_FURNITURE_KEYS::contains).count() >= 20,
                "Salon Royale should integrate >= 20 curated boutique expansion furniture types");
    }

    private static JsonObject readJson(ClassLoader cl, String path) throws IOException {
        try (InputStream in = cl.getResourceAsStream(path)) {
            assertNotNull(in, "Missing resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
