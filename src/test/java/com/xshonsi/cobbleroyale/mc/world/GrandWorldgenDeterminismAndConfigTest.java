package com.xshonsi.cobbleroyale.mc.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Deterministic multi-seed worldgen lab, cross-casino collision proof, datapack schema validation,
 * and CasinoConfig.WorldgenSettings compatibility & bounds verification (6E, 6F, 6J, 6K).
 */
final class GrandWorldgenDeterminismAndConfigTest {

    @Test
    void worldgenRemainsDisabledByDefaultAndConfigSupportsBackwardCompatibleAndPartialOverrides(@TempDir Path tempDir)
            throws IOException {
        CasinoConfig defaults = CasinoConfig.defaults();
        assertFalse(defaults.v3NaturalGenerationEnabled(), "Natural worldgen MUST remain disabled by default");
        assertNotNull(defaults.worldgen());
        assertEquals(96, defaults.worldgen().palaceSpacingChunks());
        assertEquals(64, defaults.worldgen().palaceSeparationChunks());
        assertEquals(72, defaults.worldgen().salonSpacingChunks());
        assertEquals(48, defaults.worldgen().salonSeparationChunks());
        assertEquals(24, defaults.worldgen().minInterCasinoChunks());
        assertEquals(5, defaults.worldgen().allowedBiomes().size());
        assertEquals(List.of("minecraft:overworld"), defaults.worldgen().allowedDimensions());

        // Legacy schema-6 config without "worldgen" section loads cleanly with defaults
        Path legacyPath = tempDir.resolve("legacy-v6.json");
        CasinoConfig created = CasinoConfig.load(legacyPath);
        JsonObject raw = JsonParser.parseString(Files.readString(legacyPath)).getAsJsonObject();
        raw.remove("worldgen");
        Files.writeString(legacyPath, raw.toString());
        CasinoConfig loadedLegacy = CasinoConfig.load(legacyPath);
        assertEquals(CasinoConfig.WorldgenSettings.defaults(), loadedLegacy.worldgen());
        assertFalse(loadedLegacy.v3NaturalGenerationEnabled());

        // Partial worldgen override merges cleanly over defaults
        JsonObject partial = new JsonObject();
        partial.addProperty("palaceEnabled", false);
        partial.addProperty("maxTerrainSlope", 2);
        raw.addProperty("v3NaturalGenerationEnabled", true);
        raw.add("worldgen", partial);
        Files.writeString(legacyPath, raw.toString());
        CasinoConfig loadedPartial = CasinoConfig.load(legacyPath);
        assertTrue(loadedPartial.v3NaturalGenerationEnabled());
        assertFalse(loadedPartial.worldgen().palaceEnabled());
        assertTrue(loadedPartial.worldgen().salonEnabled());
        assertEquals(2, loadedPartial.worldgen().maxTerrainSlope());
        assertEquals(96, loadedPartial.worldgen().palaceSpacingChunks());

        // Invalid values rejected
        assertThrows(IllegalArgumentException.class, () -> new CasinoConfig.WorldgenSettings(
                true, true, 12, 8, 72, 48, 24, 512, 62, 120, 3,
                CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_BIOMES,
                CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_DIMENSIONS));
        assertThrows(IllegalArgumentException.class, () -> new CasinoConfig.WorldgenSettings(
                true, true, 64, 64, 72, 48, 24, 512, 62, 120, 3,
                CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_BIOMES,
                CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_DIMENSIONS));
        assertThrows(IllegalArgumentException.class, () -> new CasinoConfig.WorldgenSettings(
                true, true, 96, 64, 72, 48, 4, 512, 62, 120, 3,
                CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_BIOMES,
                CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_DIMENSIONS));
        assertThrows(IllegalArgumentException.class, () -> new CasinoConfig.WorldgenSettings(
                true, true, 96, 64, 72, 48, 24, 512, 120, 120, 3,
                CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_BIOMES,
                CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_DIMENSIONS));
        assertThrows(IllegalArgumentException.class, () -> new CasinoConfig.WorldgenSettings(
                true, true, 96, 64, 72, 48, 24, 512, 62, 120, 12,
                CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_BIOMES,
                CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_DIMENSIONS));
        assertThrows(IllegalArgumentException.class, () -> new CasinoConfig.WorldgenSettings(
                true, true, 96, 64, 72, 48, 24, 512, 62, 120, 3,
                List.of("invalid_no_namespace"),
                CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_DIMENSIONS));
        assertNotNull(created);
    }

    @Test
    void multiSeedDeterministicLabProvesSeparationOrderIndependenceAndZeroCrossCasinoOverlap() {
        long[] seeds = {
                0L, 42L, 1337L, -1L, -987654321L, 20260403L,
                Long.MAX_VALUE / 3, Long.MIN_VALUE / 5, 7777777L, 0xCAFEBABEL
        };
        var palace = GrandWorldgenPlanner.WorldgenProfile.palaceDefaults();
        var salon = GrandWorldgenPlanner.WorldgenProfile.salonDefaults();
        int minInterCasino = GrandWorldgenPlanner.DEFAULT_MIN_INTER_CASINO_CHUNKS;

        int totalPalaceChecked = 0;
        int totalSalonChecked = 0;
        int salonBlockedByPalace = 0;
        Set<String> firstCellSignatures = new HashSet<>();

        for (long seed : seeds) {
            Map<String, int[]> palaceByCell = new HashMap<>();
            // Span negative and positive grid cells (-12..+12 -> 625 cells per seed = 6,250 Palace cells)
            for (int gx = -12; gx <= 12; gx++) {
                for (int gz = -12; gz <= 12; gz++) {
                    int[] cand = GrandWorldgenPlanner.candidateChunkForGridCell(seed, gx, gz, palace);
                    assertTrue(GrandWorldgenPlanner.isCandidateChunk(seed, cand[0], cand[1], palace));
                    assertFalse(GrandWorldgenPlanner.isCandidateChunk(seed, cand[0] + 1, cand[1], palace));
                    palaceByCell.put(gx + "," + gz, cand);
                    totalPalaceChecked++;

                    // Check minimum separation against immediate west and north neighbors
                    if (gx > -12) {
                        int[] west = palaceByCell.get((gx - 1) + "," + gz);
                        assertTrue(cand[0] - west[0] >= palace.separationChunks(),
                                "Palace X separation violated for seed " + seed);
                    }
                    if (gz > -12) {
                        int[] north = palaceByCell.get(gx + "," + (gz - 1));
                        assertTrue(cand[1] - north[1] >= palace.separationChunks(),
                                "Palace Z separation violated for seed " + seed);
                    }
                }
            }
            int[] c0 = palaceByCell.get("0,0");
            firstCellSignatures.add(c0[0] + "," + c0[1]);

            // Check 625 Salon cells per seed (= 6,250 Salon cells) against ALL nearby Palace cells
            for (int gx = -12; gx <= 12; gx++) {
                for (int gz = -12; gz <= 12; gz++) {
                    int[] sc = GrandWorldgenPlanner.candidateChunkForGridCell(seed, gx, gz, salon);
                    assertTrue(GrandWorldgenPlanner.isCandidateChunk(seed, sc[0], sc[1], salon));
                    totalSalonChecked++;

                    boolean conflicts = GrandWorldgenPlanner.conflictsWithPriorityProfile(
                            seed, sc[0], sc[1], palace, minInterCasino);
                    if (conflicts) {
                        salonBlockedByPalace++;
                    } else {
                        // Brute-force verify against every Palace candidate in the 3x3 surrounding Palace cells
                        int pCellX = Math.floorDiv(sc[0], palace.spacingChunks());
                        int pCellZ = Math.floorDiv(sc[1], palace.spacingChunks());
                        for (int dx = -1; dx <= 1; dx++) {
                            for (int dz = -1; dz <= 1; dz++) {
                                int[] pc = GrandWorldgenPlanner.candidateChunkForGridCell(
                                        seed, pCellX + dx, pCellZ + dz, palace);
                                int dist = Math.max(Math.abs(sc[0] - pc[0]), Math.abs(sc[1] - pc[1]));
                                assertTrue(dist >= minInterCasino,
                                        "Cross-casino collision! Salon " + sc[0] + "," + sc[1]
                                                + " within " + dist + " chunks of Palace " + pc[0] + "," + pc[1]);
                            }
                        }
                    }
                }
            }
        }

        assertEquals(6_250, totalPalaceChecked);
        assertEquals(6_250, totalSalonChecked);
        assertTrue(firstCellSignatures.size() >= 8, "Different seeds must produce varied candidate coordinates");
        assertTrue(salonBlockedByPalace > 0, "Conflict guard must actively resolve cross-grid near-collisions");

        // Verify near-world-border coordinates (+-1,800,000 chunks) and parallel execution determinism
        int[] farNeg = GrandWorldgenPlanner.candidateChunkForChunk(42L, -1_800_000, -1_800_000, palace);
        int[] farPos = GrandWorldgenPlanner.candidateChunkForChunk(42L, 1_800_000, 1_800_000, palace);
        assertTrue(GrandWorldgenPlanner.isCandidateChunk(42L, farNeg[0], farNeg[1], palace));
        assertTrue(GrandWorldgenPlanner.isCandidateChunk(42L, farPos[0], farPos[1], palace));

        Rotation expectedRot = GrandWorldgenPlanner.rotationForChunk(42L, farPos[0], farPos[1], palace.salt());
        long matches = IntStream.range(0, 64).parallel()
                .filter(i -> GrandWorldgenPlanner.rotationForChunk(42L, farPos[0], farPos[1], palace.salt()) == expectedRot)
                .count();
        assertEquals(64, matches, "Parallel chunk evaluation must be 100% deterministic");
    }

    @Test
    void evaluateSiteEnforcesCrossCasinoCollisionAndPerStructureToggles() {
        CasinoConfig base = CasinoConfig.defaults();
        CasinoConfig enabledBoth = new CasinoConfig(
                base.schemaVersion(), base.economyEnabled(), base.settlementMode(), base.demoOnlyMode(),
                base.disabledGames(), base.maxRoundsPerSession(), base.defaultPokerAiProfile(),
                base.soundEnabled(), base.soundVolume(), base.minimumWager(), base.maximumWager(),
                base.maximumRoundTotal(), base.reservationTicks(), base.rouletteSeats(),
                base.rouletteBetsPerPlayer(), base.spectatorLimit(), base.bettingTicks(),
                base.actionTicks(), base.animationTicks(), base.resultTicks(), base.slots(),
                base.europeanRoulette(), base.americanRoulette(), base.blackjack(), base.poker(),
                true, base.adminPermissionLevel(), base.structureAdminPermissionLevel(),
                base.maxStructurePlacementVolume(), base.minigameWagers(),
                CasinoConfig.WorldgenSettings.defaults()
        );

        var palace = GrandWorldgenPlanner.WorldgenProfile.fromConfig(enabledBoth, "grand_royale_palace");
        var salon = GrandWorldgenPlanner.WorldgenProfile.fromConfig(enabledBoth, "salon_royale");

        // Find a real seed/cell where Salon candidate collides with a Palace candidate
        boolean testedConflict = false;
        for (long seed = 1L; seed <= 500L && !testedConflict; seed++) {
            for (int gx = 1; gx <= 6 && !testedConflict; gx++) {
                int[] sc = GrandWorldgenPlanner.candidateChunkForGridCell(seed, gx, 1, salon);
                if (GrandWorldgenPlanner.conflictsWithPriorityProfile(seed, sc[0], sc[1], palace, 24)) {
                    var sample = new GrandWorldgenPlanner.SiteSample(
                            "minecraft:overworld", "minecraft:plains", BlockPos.ZERO, 66, 68, 0.98, false);
                    var decision = GrandWorldgenPlanner.evaluateSite(enabledBoth, seed, sc[0], sc[1], salon, sample);
                    assertFalse(decision.eligible(), "Salon must be rejected when within 24 chunks of Palace");
                    assertTrue(decision.reason().contains("Palace"));
                    testedConflict = true;
                }
            }
        }
        assertTrue(testedConflict, "Must locate and verify at least one cross-grid conflict resolution");

        // Per-structure toggle: disable palace while keeping salon enabled
        CasinoConfig salonOnly = new CasinoConfig(
                base.schemaVersion(), base.economyEnabled(), base.settlementMode(), base.demoOnlyMode(),
                base.disabledGames(), base.maxRoundsPerSession(), base.defaultPokerAiProfile(),
                base.soundEnabled(), base.soundVolume(), base.minimumWager(), base.maximumWager(),
                base.maximumRoundTotal(), base.reservationTicks(), base.rouletteSeats(),
                base.rouletteBetsPerPlayer(), base.spectatorLimit(), base.bettingTicks(),
                base.actionTicks(), base.animationTicks(), base.resultTicks(), base.slots(),
                base.europeanRoulette(), base.americanRoulette(), base.blackjack(), base.poker(),
                true, base.adminPermissionLevel(), base.structureAdminPermissionLevel(),
                base.maxStructurePlacementVolume(), base.minigameWagers(),
                new CasinoConfig.WorldgenSettings(
                        false, true, 96, 64, 72, 48, 24, 512, 62, 120, 3,
                        CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_BIOMES,
                        CasinoConfig.WorldgenSettings.DEFAULT_ALLOWED_DIMENSIONS
                )
        );
        GrandWorldgenRuntime.withConfig(salonOnly, () -> {
            assertFalse(GrandWorldgenRuntime.isStructureEnabled("grand_royale_palace"));
            assertTrue(GrandWorldgenRuntime.isStructureEnabled("salon_royale"));
            return null;
        });
        assertFalse(GrandWorldgenRuntime.isStructureEnabled("salon_royale"),
                "Runtime config must restore cleanly to disabled default");
    }

    @Test
    void datapackWorldgenJsonResourcesMatchMinecraft1211SchemaAndPlannerDefaults() throws IOException {
        JsonObject biomeTag = readJson("/data/cobbleroyale/tags/worldgen/biome/has_structure/grand_casino.json");
        JsonArray values = biomeTag.getAsJsonArray("values");
        assertEquals(5, values.size());

        for (String id : GrandStructureCatalog.STRUCTURE_IDS) {
            JsonObject struct = readJson("/data/cobbleroyale/worldgen/structure/" + id + ".json");
            assertEquals("cobbleroyale:grand_casino", struct.get("type").getAsString());
            assertEquals(id, struct.get("structure_id").getAsString());
            assertEquals("#cobbleroyale:has_structure/grand_casino", struct.get("biomes").getAsString());
            assertEquals("surface_structures", struct.get("step").getAsString());
            assertEquals("none", struct.get("terrain_adaptation").getAsString());

            JsonObject set = readJson("/data/cobbleroyale/worldgen/structure_set/" + id + ".json");
            JsonObject placement = set.getAsJsonObject("placement");
            assertEquals("cobbleroyale:grand_casino_spread", placement.get("type").getAsString());
            assertEquals(id, placement.get("structure_id").getAsString());
            if ("grand_royale_palace".equals(id)) {
                assertEquals(96, placement.get("spacing").getAsInt());
                assertEquals(64, placement.get("separation").getAsInt());
            } else {
                assertEquals(72, placement.get("spacing").getAsInt());
                assertEquals(48, placement.get("separation").getAsInt());
            }
        }
    }

    private static JsonObject readJson(String resourcePath) throws IOException {
        try (InputStream in = GrandWorldgenDeterminismAndConfigTest.class.getResourceAsStream(resourcePath)) {
            assertNotNull(in, "Missing worldgen datapack resource: " + resourcePath);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
