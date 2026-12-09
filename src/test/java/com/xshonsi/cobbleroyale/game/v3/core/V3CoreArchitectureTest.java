package com.xshonsi.cobbleroyale.game.v3.core;

import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class V3CoreArchitectureTest {
    @Test
    void manifestGeometryRoundTripsAllThirtyOneAssembliesAcrossFourDirections() {
        assertEquals(61, GrandAssemblyCatalog.all().size());
        BlockPos root = new BlockPos(100, 64, -50);
        int totalParts = 0;
        int totalMotionGroups = 0;
        int totalMotionPieces = 0;

        for (GrandAssemblySpec spec : GrandAssemblyCatalog.all()) {
            totalParts += spec.parts().size();
            totalMotionGroups += spec.motionGroups().size();
            totalMotionPieces += spec.motionGroups().stream().mapToInt(g -> g.pieces().size()).sum();

            for (Direction facing : Direction.Plane.HORIZONTAL) {
                Set<BlockPos> occupied = new HashSet<>();
                for (Map.Entry<GrandPart, BlockPos> entry : spec.offsets(facing).entrySet()) {
                    BlockPos worldPos = root.offset(entry.getValue());
                    assertTrue(occupied.add(worldPos),
                            "Duplicate cell in " + spec.blockId() + " facing " + facing);
                    assertEquals(root, spec.controllerPos(worldPos, facing, entry.getKey()),
                            "O(1) controller recovery failed for " + spec.blockId() + " " + entry.getKey());
                }
                assertEquals(spec.parts().size(), occupied.size());
            }
        }
        assertTrue(totalParts >= 900, "Expected >= 900 total multiblock parts across 61 assemblies, got " + totalParts);
        assertEquals(58, totalMotionGroups);
        assertEquals(175, totalMotionPieces);
    }

    @Test
    void manifestValidatorAcceptsPublishedCatalogAndRejectsCorruptOrOrphanWorldgen() throws IOException {
        Path catalogPath = Path.of("docs/v3/fixtures/catalog.json");
        assertTrue(Files.exists(catalogPath), "docs/v3/fixtures/catalog.json must exist");
        String catalogJson = Files.readString(catalogPath);
        V3ManifestValidator.ValidationResult result = V3ManifestValidator.validateMultiblockManifest(catalogJson);
        assertTrue(result.valid(), "Catalog validation errors: " + result.errors());

        String badManifest = """
                {"games":[{"game_id":"crash","footprint":[20,20,20],"rootBlock":"cobbleroyale:wrong"}]}
                """;
        assertFalse(V3ManifestValidator.validateMultiblockManifest(badManifest).valid());

        String validWorldgen = """
                {"structures":[
                  {"id":"cobbleroyale:grand_hall","dimension":"minecraft:overworld","template":"cobbleroyale:structures/grand_hall"}
                ]}
                """;
        assertTrue(V3ManifestValidator.validateWorldgenManifest(
                validWorldgen, Set.of("cobbleroyale:structures/grand_hall")).valid());
        assertFalse(V3ManifestValidator.validateWorldgenManifest(
                validWorldgen, Set.of("cobbleroyale:structures/other")).valid());
    }

    @Test
    void configSupportsDisablingV3MinigamesAndKeepsNaturalGenerationDisabledByDefault() {
        CasinoConfig defaults = CasinoConfig.defaults();
        assertFalse(defaults.v3NaturalGenerationEnabled(), "Natural structure generation must be disabled by default");
        for (MinigameId id : MinigameId.values()) {
            assertTrue(defaults.isMinigameEnabled(id));
        }
        CasinoConfig disabled = new CasinoConfig(
                defaults.schemaVersion(), defaults.economyEnabled(), defaults.settlementMode(),
                defaults.demoOnlyMode(), List.of("crash", "omaha", "mines"),
                defaults.maxRoundsPerSession(), defaults.defaultPokerAiProfile(),
                defaults.soundEnabled(), defaults.soundVolume(),
                defaults.minimumWager(), defaults.maximumWager(), defaults.maximumRoundTotal(),
                defaults.reservationTicks(), defaults.rouletteSeats(), defaults.rouletteBetsPerPlayer(),
                defaults.spectatorLimit(), defaults.bettingTicks(), defaults.actionTicks(),
                defaults.animationTicks(), defaults.resultTicks(),
                defaults.slots(), defaults.europeanRoulette(), defaults.americanRoulette(),
                defaults.blackjack(), defaults.poker(), false
        );
        assertFalse(disabled.isMinigameEnabled(MinigameId.CRASH));
        assertFalse(disabled.isMinigameEnabled(MinigameId.OMAHA));
        assertFalse(disabled.isMinigameEnabled(MinigameId.MINES));
        assertTrue(disabled.isMinigameEnabled(MinigameId.COIN_FLIP));
    }
}
