package com.xshonsi.cobbleroyale.config;

import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameRegistry;
import com.xshonsi.cobbleroyale.game.v3.core.V3MinigameBootstrap;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase D & Phase E invariant guard:
 * - Verifies exact 12 canonical MinigameId economic keys (never *_grand).
 * - Fails if any manifest, registry, default config, or structure NBT uses a non-canonical economic ID.
 * - Inspects all 13 Grand structure NBT templates to guarantee zero accidental PracticeMode=true flags.
 */
final class CanonicalEconomicIdsAndNbtAuditTest {
    private static final List<String> CANONICAL_TWELVE = List.of(
            "coin_flip", "hilo", "chuck_a_luck", "red_dog",
            "fan_tan", "andar_bahar", "boule", "stud",
            "mines", "limbo", "crash", "omaha"
    );

    private static final List<String> ALL_THIRTEEN_STRUCTURE_TEMPLATES = List.of(
            "grand_royale_palace/segment_0_0", "grand_royale_palace/segment_0_1", "grand_royale_palace/segment_0_2",
            "grand_royale_palace/segment_1_0", "grand_royale_palace/segment_1_1", "grand_royale_palace/segment_1_2",
            "grand_royale_palace/segment_2_0", "grand_royale_palace/segment_2_1", "grand_royale_palace/segment_2_2",
            "salon_royale/segment_0_0", "salon_royale/segment_0_1",
            "salon_royale/segment_1_0", "salon_royale/segment_1_1"
    );

    @Test
    void canonicalEconomicIdsMatchExactTwelveAndNeverUseGrandSuffix() {
        List<String> actualIds = java.util.Arrays.stream(MinigameId.values()).map(MinigameId::id).toList();
        assertEquals(CANONICAL_TWELVE, actualIds, "MinigameId enum must define exact 12 canonical IDs");

        for (MinigameId id : MinigameId.values()) {
            assertFalse(id.id().endsWith("_grand"), "Economic ID must never end with _grand: " + id.id());
            assertTrue(id.rootBlockId().equals(id.id() + "_grand"), "Block ID must remain separate from economic ID");
            assertFalse(MinigameId.isKnown(id.rootBlockId()), "_grand block ID must NOT resolve as an economic MinigameId");
        }

        // Default config map keys must match canonical 12 exactly
        assertEquals(new LinkedHashSet<>(CANONICAL_TWELVE), CasinoConfig.DEFAULT_MINIGAME_WAGERS.keySet());
        assertEquals(new LinkedHashSet<>(CANONICAL_TWELVE), CasinoConfig.defaults().minigameWagers().keySet());

        // Reject any *_grand key in CasinoConfig runtime constructor
        CasinoConfig base = CasinoConfig.defaults();
        for (MinigameId id : MinigameId.values()) {
            assertThrows(IllegalArgumentException.class, () -> new CasinoConfig(
                    base.schemaVersion(), base.economyEnabled(), base.settlementMode(), base.demoOnlyMode(),
                    base.disabledGames(), base.maxRoundsPerSession(), base.defaultPokerAiProfile(),
                    base.soundEnabled(), base.soundVolume(), base.minimumWager(), base.maximumWager(),
                    base.maximumRoundTotal(), base.reservationTicks(), base.rouletteSeats(),
                    base.rouletteBetsPerPlayer(), base.spectatorLimit(), base.bettingTicks(),
                    base.actionTicks(), base.animationTicks(), base.resultTicks(), base.slots(),
                    base.europeanRoulette(), base.americanRoulette(), base.blackjack(), base.poker(),
                    base.v3NaturalGenerationEnabled(), base.adminPermissionLevel(),
                    base.structureAdminPermissionLevel(), base.maxStructurePlacementVolume(),
                    MinigameFundingPolicy.CUSTOM, Map.of(id.rootBlockId(), BigInteger.valueOf(100)),
                    base.worldgen()),
                    "CasinoConfig must reject _grand economic key: " + id.rootBlockId());
        }
    }

    @Test
    void registriesAndGrandManifestsUseOnlyCanonicalEconomicIds() {
        V3MinigameBootstrap.initialize();
        for (MinigameId id : MinigameId.values()) {
            assertTrue(MinigameRegistry.isRegistered(id), "Handler registered for " + id.id());
            assertEquals(id, MinigameRegistry.create(id).id(), "Handler reports canonical MinigameId");
            GrandAssemblySpec spec = GrandAssemblyCatalog.forMinigame(id);
            assertEquals(id.id(), spec.key(), "Manifest key must be canonical MinigameId, never _grand");
            assertEquals(id.rootBlockId(), spec.blockId(), "Manifest blockId must be <id>_grand");
        }
        assertEquals(CANONICAL_TWELVE, GrandAssemblyCatalog.EXPANSION_GAME_KEYS);

        Set<String> classicIds = Set.of("slots", "blackjack", "european_roulette", "american_roulette", "poker");
        for (GameKind kind : GameKind.values()) {
            assertTrue(classicIds.contains(kind.id()), "Canonical classic GameKind: " + kind.id());
            assertFalse(kind.id().endsWith("_grand"));
            GrandAssemblySpec spec = GrandAssemblyCatalog.forClassic(kind);
            assertEquals(kind.id(), spec.key(), "Classic manifest key must be canonical GameKind");
        }
    }

    @Test
    void allThirteenStructureNbtTemplatesContainZeroPracticeModeTrueAndZeroGrandEconomicIds() throws IOException {
        assertEquals(13, ALL_THIRTEEN_STRUCTURE_TEMPLATES.size());
        assertEquals(2, GrandStructureCatalog.STRUCTURE_IDS.size());

        for (String template : ALL_THIRTEEN_STRUCTURE_TEMPLATES.stream()
                .flatMap(id -> java.util.stream.Stream.of(id, "venue_v2/" + id)).toList()) {
            String resourcePath = "/data/cobbleroyale/structure/grand_v3/" + template + ".nbt";
            try (InputStream stream = getClass().getResourceAsStream(resourcePath)) {
                assertNotNull(stream, "Missing structure template: " + resourcePath);
                CompoundTag root = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
                ListTag blocks = root.getList("blocks", Tag.TAG_COMPOUND);
                for (int i = 0; i < blocks.size(); i++) {
                    CompoundTag block = blocks.getCompound(i);
                    if (!block.contains("nbt", Tag.TAG_COMPOUND)) {
                        continue;
                    }
                    CompoundTag beNbt = block.getCompound("nbt");
                    assertFalse(beNbt.getBoolean("PracticeMode"),
                            "Structure template " + template + " contains accidental PracticeMode=true!");
                    for (String key : List.of("GameId", "gameId", "game_id")) {
                        if (beNbt.contains(key, Tag.TAG_STRING)) {
                            String gid = beNbt.getString(key);
                            assertFalse(gid.endsWith("_grand"),
                                    "Structure template " + template + " contains non-canonical _grand game id: " + gid);
                        }
                    }
                }
            }
        }
    }
}
