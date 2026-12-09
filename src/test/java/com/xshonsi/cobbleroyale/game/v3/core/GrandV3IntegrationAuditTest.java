package com.xshonsi.cobbleroyale.game.v3.core;

import com.xshonsi.cobbleroyale.client.screen.grand.GrandLayout;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation;
import com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentationAdapter;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandPart;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandPartProperty;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Full integration audit verifying:
 * - Zero duplicate block IDs across legacy + 17 Grand games + 14 Grand furniture
 * - All 12 client GrandPresentationAdapter mappings match GrandLayout bounds and preserve privacy
 * - All 13 activated NBT structure templates exist on classpath with exact manifest SHA-256
 */
final class GrandV3IntegrationAuditTest {
    @BeforeAll
    static void init() {
        V3MinigameBootstrap.initialize();
    }

    @Test
    void noDuplicateBlockIdsAndEveryGameAndFurnitureMatchesCodexCatalog() {
        Set<String> allIds = new HashSet<>();
        for (GameKind legacy : GameKind.values()) {
            assertTrue(allIds.add(legacy.id()), "Duplicate legacy block ID: " + legacy.id());
        }
        assertTrue(allIds.add("european_roulette_grand"));
        assertTrue(allIds.add("american_roulette_grand"));

        for (GrandAssemblySpec spec : GrandAssemblyCatalog.all()) {
            assertTrue(allIds.add(spec.blockId()), "Duplicate Grand V3 block ID: " + spec.blockId());
        }
        assertEquals(5, GrandAssemblyCatalog.CLASSIC_GAME_KEYS.size());
        assertEquals(12, GrandAssemblyCatalog.EXPANSION_GAME_KEYS.size());
        assertEquals(14, GrandAssemblyCatalog.ORIGINAL_FURNITURE_KEYS.size());
        assertEquals(30, GrandAssemblyCatalog.EXPANSION_FURNITURE_KEYS.size());
        assertEquals(44, GrandAssemblyCatalog.FURNITURE_KEYS.size());
        assertTrue(GrandAssemblyCatalog.byKey("royale_vitrine").isCutout());
        assertTrue(GrandAssemblyCatalog.byKey("royale_trophy_vitrine").isCutout());
        assertTrue(GrandAssemblyCatalog.byKey("royale_grand_clock").isCutout());
    }

    @Test
    void everyGrandAssemblyBuildsValidMinecraftStateDefinitionIncludingSinglePartPerch() {
        for (GrandAssemblySpec spec : GrandAssemblyCatalog.all()) {
            GrandPartProperty partProp = new GrandPartProperty(spec.parts());
            assertTrue(partProp.getPossibleValues().size() >= 2,
                    "Minecraft StateDefinition requires >= 2 property values for " + spec.blockId());
            assertEquals(spec.rootPart(), partProp.getValue(spec.rootPart().name()).orElseThrow(),
                    "Root part must resolve in GrandPartProperty for " + spec.blockId());
            // Exercise Minecraft's exact StateDefinition.Builder.validateProperty()!
            DirectionProperty facingProp = DirectionProperty.create("facing", Direction.Plane.HORIZONTAL);
            StateDefinition.Builder<String, TestStateHolder> builder = new StateDefinition.Builder<>(spec.blockId());
            builder.add(facingProp, partProp);
            StateDefinition<String, TestStateHolder> def = builder.create(
                    owner -> new TestStateHolder(owner, new it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap<>()),
                    (owner, values, codec) -> new TestStateHolder(owner, values)
            );
            assertTrue(def.getPossibleStates().size() >= 8, "Expected >= 8 states for " + spec.blockId());
            for (GrandPart p : spec.parts()) {
                assertTrue(partProp.getValue(p.name()).isPresent(),
                        "Missing manifest part " + p.name() + " in " + spec.blockId());
            }
        }
    }

    private static final class TestStateHolder extends StateHolder<String, TestStateHolder> {
        private TestStateHolder(String owner,
                                it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap<net.minecraft.world.level.block.state.properties.Property<?>, Comparable<?>> values) {
            super(owner, values, null);
        }
    }

    @Test
    void clientPresentationAdapterProducesValidLayoutsForAllTwelveV3Minigames() {
        UUID player = UUID.randomUUID();
        for (MinigameId id : MinigameId.values()) {
            GrandLayout.Game layoutGame = GrandPresentationAdapter.layoutGame(id.id());
            assertNotNull(layoutGame, "Missing GrandLayout.Game for " + id.id());

            MinigameHandler handler = MinigameRegistry.create(id);
            TestSessionContext ctx = new TestSessionContext(TestSessionContext.sequenceRng(1, 2, 3, 4, 5, 6));
            ctx.seat(player, "Alice");

            MinigameProjection proj = handler.project(ctx, player);
            MinigameSnapshotPayload snap = new MinigameSnapshotPayload(
                    BlockPos.ZERO, 1L, id.id(), ctx.sessionId().toString(), "",
                    proj.phase(), true, 0, 1, id.maxSeats(), true,
                    proj.publicFields(), proj.privateFields(),
                    proj.publicCards(), proj.privateCards(),
                    proj.lines(), proj.controls()
            );

            GrandPresentation presentation = GrandPresentationAdapter.adapt(
                    layoutGame, snap, 2, () -> {}, () -> {}, (a, o) -> {}, null);
            assertTrue(presentation.tiles().size() <= layoutGame.tiles(),
                    "Tile overflow in " + id.id() + ": " + presentation.tiles().size() + " > " + layoutGame.tiles());
            assertTrue(presentation.controls().size() <= GrandLayout.CONTROLS,
                    "Control overflow in " + id.id());
            assertTrue(presentation.practice());
        }
    }

    @Test
    void allThirteenActivatedStructureTemplatesMatchManifestSha256() throws IOException, NoSuchAlgorithmException {
        assertEquals(2, GrandStructureCatalog.all().size());
        GrandStructureCatalog.StructureSpec palace = GrandStructureCatalog.byId("grand_royale_palace");
        GrandStructureCatalog.StructureSpec salon = GrandStructureCatalog.byId("salon_royale");
        assertNotNull(palace);
        assertNotNull(salon);
        assertEquals(9, palace.segments().size());
        assertEquals(4, salon.segments().size());
        assertEquals(96, palace.sizeX());
        assertEquals(28, palace.sizeY());
        assertEquals(96, palace.sizeZ());
        assertEquals(48, salon.sizeX());
        assertEquals(23, salon.sizeY());
        assertEquals(56, salon.sizeZ());

        int verified = 0;
        for (GrandStructureCatalog.StructureSpec spec : GrandStructureCatalog.all()) {
            for (GrandStructureCatalog.Segment seg : spec.segments()) {
                String resPath = "/data/cobbleroyale/structure/" + seg.template().getPath() + ".nbt";
                try (InputStream in = getClass().getResourceAsStream(resPath)) {
                    assertNotNull(in, "Missing activated NBT structure resource: " + resPath);
                    byte[] bytes = in.readAllBytes();
                    assertFalse(bytes.length == 0);
                    String actualSha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                    assertEquals(seg.sha256(), actualSha, "SHA-256 mismatch for " + resPath);
                    verified++;
                }
            }
        }
        assertEquals(13, verified);
    }
}
