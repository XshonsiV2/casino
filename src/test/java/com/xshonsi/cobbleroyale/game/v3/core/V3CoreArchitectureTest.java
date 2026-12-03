package com.xshonsi.cobbleroyale.game.v3.core;

import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.mc.block.GrandMinigameGeometry;
import com.xshonsi.cobbleroyale.mc.block.GrandRoulettePart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class V3CoreArchitectureTest {
    @Test
    void geometryMatchesGrandRouletteConventionAndRoundTripsAllTwelveFootprints() {
        BlockPos root = new BlockPos(100, 64, -50);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            // Exact match with GrandRoulettePart.localToWorld
            for (int lx = 0; lx < 5; lx++) {
                for (int lz = 0; lz < 2; lz++) {
                    assertEquals(
                            GrandRoulettePart.localToWorld(lx, lz, facing),
                            GrandMinigameGeometry.localToWorld(lx, 0, lz, facing),
                            "Must match GrandRoulettePart for " + facing
                    );
                }
            }
            // Bijectivity and O(1) controller recovery for every V3 game footprint
            for (MinigameId id : MinigameId.values()) {
                Set<BlockPos> occupied = new HashSet<>();
                for (int lx = 0; lx < id.width(); lx++) {
                    for (int ly = 0; ly < id.height(); ly++) {
                        for (int lz = 0; lz < id.depth(); lz++) {
                            BlockPos worldPos = root.offset(GrandMinigameGeometry.localToWorld(lx, ly, lz, facing));
                            assertTrue(occupied.add(worldPos), "Duplicate block cell for " + id + " facing " + facing);
                            assertEquals(root, GrandMinigameGeometry.controllerPos(worldPos, lx, ly, lz, facing));
                        }
                    }
                }
                assertEquals(id.width() * id.depth() * id.height(), occupied.size());
            }
        }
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
        // Orphaned structure template is rejected
        assertFalse(V3ManifestValidator.validateWorldgenManifest(
                validWorldgen, Set.of("cobbleroyale:structures/other")).valid());
        // Disallowed dimension is rejected
        String badDim = """
                {"structures":[
                  {"id":"cobbleroyale:grand_hall","dimension":"evilmod:void","template":"cobbleroyale:structures/grand_hall"}
                ]}
                """;
        assertFalse(V3ManifestValidator.validateWorldgenManifest(
                badDim, Set.of("cobbleroyale:structures/grand_hall")).valid());
    }

    @Test
    void configSupportsDisablingV3MinigamesWithoutBreakingLegacySchema() {
        CasinoConfig defaults = CasinoConfig.defaults();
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
                defaults.blackjack(), defaults.poker()
        );
        assertFalse(disabled.isMinigameEnabled(MinigameId.CRASH));
        assertFalse(disabled.isMinigameEnabled(MinigameId.OMAHA));
        assertFalse(disabled.isMinigameEnabled(MinigameId.MINES));
        assertTrue(disabled.isMinigameEnabled(MinigameId.COIN_FLIP));
    }
}
