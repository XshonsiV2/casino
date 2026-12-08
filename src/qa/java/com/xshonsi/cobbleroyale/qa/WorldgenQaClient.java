package com.xshonsi.cobbleroyale.qa;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.blaze3d.platform.NativeImage;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandPart;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.mc.world.GrandCasinoStructurePiece;
import com.xshonsi.cobbleroyale.mc.world.GrandStructureCatalog;
import com.xshonsi.cobbleroyale.mc.world.GrandWorldgen;
import com.xshonsi.cobbleroyale.mc.world.GrandWorldgenRuntime;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dev-only RTX 5060 live Minecraft 1.21.1 client QA harness for Phase 6L (Natural World Generation).
 *
 * <p>Creates a disposable NORMAL Overworld world, locates naturally generated Grand Royale Palace and
 * Salon Royale via Minecraft's native structure locator + /locate command, teleports to each naturally
 * generated building, verifies anchors, entrance, collisions, seating, and gameplay, captures real
 * 1920x1080 screenshots, saves/closes/reopens the world, and re-verifies full persistence.
 */
final class WorldgenQaClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("CobbleRoyaleWorldgenQA");
    private static final long WORLD_SEED = 20260403L;

    private final Path outDir = Path.of(System.getProperty("cobbleroyale.qa.out", "build/v43-6/worldgen-client"));
    private final int width = Integer.getInteger("cobbleroyale.qa.width", 1920);
    private final int height = Integer.getInteger("cobbleroyale.qa.height", 1080);

    private final Map<String, Object> summary = new LinkedHashMap<>();
    private final List<String> screenshots = new ArrayList<>();

    private String worldName;
    private boolean launched;
    private boolean reopened;
    private boolean done;
    private int phase;
    private int waitTicks;
    private int renderWaits;

    private LocatedVenue palaceVenue;
    private LocatedVenue salonVenue;

    private record LocatedVenue(
            String structureId,
            BlockPos locatePos,
            BlockPos buildingOrigin,
            Rotation rotation,
            int piecesCount,
            String biomeId,
            int locateCommandResult,
            long locateMillis
    ) {}

    void initialize() {
        LOGGER.info("Phase 6L Real-Client Natural Worldgen QA initialized (out={}, {}x{})", outDir, width, height);
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void onClientTick(Minecraft mc) {
        if (done) {
            return;
        }
        try {
            if (!launched) {
                if (mc.screen instanceof TitleScreen) {
                    launched = true;
                    configureGraphics(mc);
                    worldName = "v43_p6_worldgen_qa_" + System.currentTimeMillis();
                    GameRules rules = new GameRules();
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                    rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
                    rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                    LevelSettings settings = new LevelSettings(
                            worldName, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                            net.minecraft.world.level.WorldDataConfiguration.DEFAULT
                    );
                    WorldOptions opts = new WorldOptions(WORLD_SEED, true, false);
                    LOGGER.info("Creating disposable NORMAL Overworld QA world '{}' (seed={})", worldName, WORLD_SEED);
                    mc.createWorldOpenFlows().createFreshLevel(
                            worldName, settings, opts,
                            registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                                    .getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),
                            mc.screen
                    );
                }
                return;
            }

            // Reopen phase runs while on TitleScreen
            if (phase == 50) {
                if (mc.screen instanceof TitleScreen && !reopened) {
                    reopened = true;
                    LOGGER.info("Reopening saved disposable world '{}' to verify persistence", worldName);
                    mc.createWorldOpenFlows().openWorld(worldName, () -> mc.setScreen(new TitleScreen()));
                    phase = 51;
                    waitTicks = 60;
                }
                return;
            }

            if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) {
                return;
            }
            mc.getToasts().clear();

            if (waitTicks > 0) {
                waitTicks--;
                return;
            }

            runStep(mc, mc.getSingleplayerServer());
        } catch (Throwable t) {
            LOGGER.error("Worldgen QA client failed at phase {}", phase, t);
            summary.put("error", t.toString());
            finish(mc);
        }
    }

    private void configureGraphics(Minecraft mc) {
        mc.options.fullscreen().set(false);
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(240);
        mc.options.renderDistance().set(12);
        mc.smartCull = false;
        mc.options.guiScale().set(2);
        mc.options.fov().set(70);
        mc.options.hideGui = true;
        mc.getWindow().setWindowed(width, height);
    }

    private void runStep(Minecraft mc, IntegratedServer server) {
        switch (phase) {
            case 0 -> {
                // Locate naturally generated Palace & Salon on the server thread
                summary.put("seed", WORLD_SEED);
                summary.put("natural_gen_config_enabled", GrandWorldgenRuntime.activeConfig().v3NaturalGenerationEnabled());
                LOGGER.info("Locating naturally generated Grand Royale Palace and Salon Royale...");
                server.execute(() -> {
                    ServerLevel overworld = server.overworld();
                    overworld.setDayTime(6000L);
                    palaceVenue = locateVenue(server, overworld, "grand_royale_palace", GrandWorldgen.PALACE_STRUCTURE_ID);
                    salonVenue = locateVenue(server, overworld, "salon_royale", GrandWorldgen.SALON_STRUCTURE_ID);
                });
                waitTicks = 40;
                phase = 1;
            }
            case 1 -> {
                if (palaceVenue == null || salonVenue == null) {
                    if (++renderWaits > 300) {
                        throw new IllegalStateException("Timed out waiting for natural Palace/Salon locate");
                    }
                    waitTicks = 10;
                    return;
                }
                renderWaits = 0;
                LOGGER.info("Located natural Palace @ {} (rot={}, biome={}) and Salon @ {} (rot={}, biome={})",
                        palaceVenue.buildingOrigin().toShortString(), palaceVenue.rotation(), palaceVenue.biomeId(),
                        salonVenue.buildingOrigin().toShortString(), salonVenue.rotation(), salonVenue.biomeId());
                teleportToVenueCenter(mc, server, palaceVenue);
                waitTicks = 100;
                phase = 2;
            }
            case 2 -> {
                if (waitingForVenue(mc, palaceVenue)) return;
                Map<String, Object> palaceCheck = verifyVenueOnServer(server, palaceVenue, true);
                summary.put("palace_initial", palaceCheck);
                waitTicks = 10;
                phase = 21;
            }
            case 21 -> {
                // Capture live gameplay UI opened from the naturally generated Palace table, then dismiss screen
                capture(mc, "palace_natural_gameplay_ui.png");
                mc.setScreen(null);
                aimExterior(mc, server, palaceVenue, 48.0, 26.0, -34.0);
                phase = 3;
            }
            case 3 -> {
                if (waitingForSections(mc)) return;
                mc.setScreen(null);
                capture(mc, "palace_natural_exterior.png");
                aimEntrance(mc, server, palaceVenue, 18.0, 6.0);
                phase = 4;
            }
            case 4 -> {
                if (waitingForSections(mc)) return;
                mc.setScreen(null);
                capture(mc, "palace_natural_entrance.png");
                aimInterior(mc, server, palaceVenue, 48, 3, 18, 48, 3, 44);
                phase = 5;
            }
            case 5 -> {
                if (waitingForSections(mc)) return;
                mc.setScreen(null);
                capture(mc, "palace_natural_interior.png");
                mc.setCameraEntity(mc.player);
                // Now visit naturally generated Salon Royale
                teleportToVenueCenter(mc, server, salonVenue);
                waitTicks = 100;
                phase = 10;
            }
            case 10 -> {
                if (waitingForVenue(mc, salonVenue)) return;
                Map<String, Object> salonCheck = verifyVenueOnServer(server, salonVenue, true);
                summary.put("salon_initial", salonCheck);
                waitTicks = 10;
                phase = 101;
            }
            case 101 -> {
                mc.setScreen(null);
                aimExterior(mc, server, salonVenue, 32.0, 18.0, -24.0);
                phase = 11;
            }
            case 11 -> {
                if (waitingForSections(mc)) return;
                mc.setScreen(null);
                capture(mc, "salon_natural_exterior.png");
                aimInterior(mc, server, salonVenue, 24, 3, 12, 24, 3, 34);
                phase = 12;
            }
            case 12 -> {
                if (waitingForSections(mc)) return;
                mc.setScreen(null);
                capture(mc, "salon_natural_interior.png");
                mc.setCameraEntity(mc.player);
                // Save, close, and reopen the world to prove full persistence!
                LOGGER.info("Disconnecting and saving world '{}' for reopen persistence check", worldName);
                mc.level.disconnect();
                mc.disconnect(new TitleScreen());
                phase = 50;
                waitTicks = 40;
            }
            case 51 -> {
                // Reopened! Re-verify Palace
                LOGGER.info("World '{}' reopened cleanly; re-verifying Palace and Salon persistence", worldName);
                teleportToVenueCenter(mc, server, palaceVenue);
                waitTicks = 80;
                phase = 52;
            }
            case 52 -> {
                if (waitingForVenue(mc, palaceVenue)) return;
                Map<String, Object> palaceAfter = verifyVenueOnServer(server, palaceVenue, false);
                summary.put("palace_after_reopen", palaceAfter);
                aimExterior(mc, server, palaceVenue, 48.0, 26.0, -34.0);
                phase = 53;
            }
            case 53 -> {
                if (waitingForSections(mc)) return;
                capture(mc, "palace_natural_after_reopen.png");
                mc.setCameraEntity(mc.player);
                teleportToVenueCenter(mc, server, salonVenue);
                waitTicks = 80;
                phase = 54;
            }
            case 54 -> {
                if (waitingForVenue(mc, salonVenue)) return;
                Map<String, Object> salonAfter = verifyVenueOnServer(server, salonVenue, false);
                summary.put("salon_after_reopen", salonAfter);
                aimExterior(mc, server, salonVenue, 32.0, 18.0, -24.0);
                phase = 55;
            }
            case 55 -> {
                if (waitingForSections(mc)) return;
                capture(mc, "salon_natural_after_reopen.png");
                mc.setCameraEntity(mc.player);
                finish(mc);
            }
            default -> finish(mc);
        }
    }

    private static LocatedVenue locateVenue(IntegratedServer server, ServerLevel level,
                                            String structureId, net.minecraft.resources.ResourceLocation resId) {
        long start = System.nanoTime();
        var structReg = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        ResourceKey<Structure> key = ResourceKey.create(Registries.STRUCTURE, resId);
        Holder<Structure> holder = structReg.getHolderOrThrow(key);
        var pair = level.getChunkSource().getGenerator().findNearestMapStructure(
                level, HolderSet.direct(holder), BlockPos.ZERO, 20, false);
        long locateMs = (System.nanoTime() - start) / 1_000_000L;
        if (pair == null) {
            throw new IllegalStateException("Could not naturally locate " + resId + " within 20 spacing rings!");
        }
        BlockPos locatePos = pair.getFirst();
        // Also verify real /locate structure command from 32 blocks away returns exact distance!
        int cmdRes = -1;
        try {
            cmdRes = server.getCommands().getDispatcher().execute(
                    "locate structure " + resId,
                    server.createCommandSourceStack().withPosition(locatePos.offset(32, 0, 0).getCenter()));
        } catch (Exception e) {
            LOGGER.warn("Locate command check threw for {}", resId, e);
        }

        // Force-load all chunks in the located structure start so StructureStart pieces are readable
        ChunkPos startChunk = new ChunkPos(locatePos);
        level.getChunk(startChunk.x, startChunk.z);
        StructureStart startObj = level.structureManager().getStartForStructure(
                net.minecraft.core.SectionPos.of(startChunk, level.getMinSection()), holder.value(),
                level.getChunk(startChunk.x, startChunk.z));
        if (startObj == null || !startObj.isValid()) {
            throw new IllegalStateException("Located " + resId + " at " + locatePos + " had invalid StructureStart");
        }
        BlockPos buildingOrigin = locatePos;
        Rotation rotation = Rotation.NONE;
        for (StructurePiece p : startObj.getPieces()) {
            if (p instanceof GrandCasinoStructurePiece gp) {
                buildingOrigin = gp.buildingOrigin();
                rotation = gp.pieceRotation();
                break;
            }
        }
        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(structureId);
        int rotX = spec.rotatedSizeX(rotation);
        int rotZ = spec.rotatedSizeZ(rotation);
        // Generate/load the full structure footprint + 1-chunk border naturally through Minecraft's chunk source
        for (int cx = (buildingOrigin.getX() >> 4) - 1; cx <= ((buildingOrigin.getX() + rotX - 1) >> 4) + 1; cx++) {
            for (int cz = (buildingOrigin.getZ() >> 4) - 1; cz <= ((buildingOrigin.getZ() + rotZ - 1) >> 4) + 1; cz++) {
                level.getChunk(cx, cz);
            }
        }
        String biomeId = level.getBiome(buildingOrigin.offset(rotX / 2, 2, rotZ / 2))
                .unwrapKey().map(k -> k.location().toString()).orElse("unknown");
        return new LocatedVenue(structureId, locatePos, buildingOrigin, rotation,
                startObj.getPieces().size(), biomeId, cmdRes, locateMs);
    }

    private Map<String, Object> verifyVenueOnServer(IntegratedServer server, LocatedVenue venue, boolean testGameplay) {
        Map<String, Object> out = new LinkedHashMap<>();
        var future = server.submit(() -> {
            ServerLevel level = server.overworld();
            GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(venue.structureId());
            BlockPos origin = venue.buildingOrigin();
            Rotation rot = venue.rotation();

            int anchorsChecked = 0;
            int anchorsIntact = 0;
            int gameTablesWithBe = 0;
            int collisionNonEmpty = 0;
            BlockPos firstClassicRoot = null;

            for (GrandStructureCatalog.AnchorPlacement anchor : spec.placements()) {
                anchorsChecked++;
                GrandAssemblySpec asm = GrandAssemblyCatalog.byKey(anchor.assemblyKey());
                Block expectedBlock = BuiltInRegistries.BLOCK.get(CobbleRoyale.id(asm.blockId()));
                AbstractGrandMultiblock grand = (AbstractGrandMultiblock) expectedBlock;
                Direction expectedFacing = rot.rotate(anchor.facing());
                BlockPos rootPos = origin.offset(spec.rotateOffset(anchor.rootOffset(), rot));
                BlockState rootState = level.getBlockState(rootPos);
                boolean ok = rootState.is(grand) && grand.isRoot(rootState)
                        && rootState.getValue(AbstractGrandMultiblock.FACING) == expectedFacing;
                if (ok) {
                    for (Map.Entry<String, BlockPos> pe : anchor.partOffsets().entrySet()) {
                        GrandPart part = grand.spec().partByName(pe.getKey());
                        BlockPos partPos = origin.offset(spec.rotateOffset(pe.getValue(), rot));
                        BlockState partState = level.getBlockState(partPos);
                        if (!partState.is(grand)
                                || partState.getValue(AbstractGrandMultiblock.FACING) != expectedFacing
                                || !partState.getValue(grand.partProperty()).equals(part)) {
                            ok = false;
                            break;
                        }
                    }
                }
                if (ok) {
                    anchorsIntact++;
                    if (!rootState.getCollisionShape(level, rootPos).isEmpty()) {
                        collisionNonEmpty++;
                    }
                }
                if (asm.isGame()) {
                    BlockEntity be = level.getBlockEntity(rootPos);
                    if (be instanceof CasinoBlockEntity || be instanceof MinigameBlockEntity) {
                        gameTablesWithBe++;
                        if (firstClassicRoot == null && be instanceof CasinoBlockEntity) {
                            firstClassicRoot = rootPos;
                        }
                    }
                }
            }

            // Entrance accessibility check
            BlockPos entryWorld = origin.offset(spec.rotateOffset(spec.entryOffset(), rot));
            boolean entranceClear = level.getBlockState(entryWorld).isAir()
                    && level.getBlockState(entryWorld.above()).isAir()
                    && !level.getBlockState(entryWorld.below()).isAir();

            // Functional seating + gameplay test on a naturally generated game table
            boolean seatedOk = false;
            boolean sessionOk = false;
            if (testGameplay && firstClassicRoot != null) {
                ServerPlayer player = singlePlayer(server);
                if (player != null && level.getBlockEntity(firstClassicRoot) instanceof CasinoBlockEntity table) {
                    BlockPos savedPos = player.blockPosition();
                    player.teleportTo(level, firstClassicRoot.getX() + 0.5, firstClassicRoot.getY(),
                            firstClassicRoot.getZ() + 1.5, 0f, 0f);
                    table.interact(player);
                    TableVisualSnapshot snap = table.snapshotFor(player);
                    if (snap != null) {
                        sessionOk = true;
                        table.onAction(player, new TableAction(snap.table().pos(), snap.table().revision(), "join", "", ""));
                        seatedOk = player.isPassenger();
                        if (seatedOk) {
                            player.stopRiding();
                        }
                        CasinoServer runtime = CobbleRoyale.runtime(server);
                        if (runtime != null) {
                            runtime.onPlayerLeave(player.getUUID());
                        }
                    }
                    player.teleportTo(level, savedPos.getX() + 0.5, savedPos.getY(), savedPos.getZ() + 0.5, 0f, 0f);
                }
            }

            out.put("origin", origin.toShortString());
            out.put("rotation", rot.name());
            out.put("biome", venue.biomeId());
            out.put("pieces", venue.piecesCount());
            out.put("locate_ms", venue.locateMillis());
            out.put("locate_command_result", venue.locateCommandResult());
            out.put("anchors_checked", anchorsChecked);
            out.put("anchors_intact", anchorsIntact);
            out.put("game_tables_with_be", gameTablesWithBe);
            out.put("non_empty_collisions", collisionNonEmpty);
            out.put("entrance_clear", entranceClear);
            if (testGameplay) {
                out.put("table_session_functional", sessionOk);
                out.put("seat_mount_functional", seatedOk);
            }
            return out;
        });
        return future.join();
    }

    private void teleportToVenueCenter(Minecraft mc, IntegratedServer server, LocatedVenue venue) {
        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(venue.structureId());
        int rotX = spec.rotatedSizeX(venue.rotation());
        int rotZ = spec.rotatedSizeZ(venue.rotation());
        BlockPos o = venue.buildingOrigin();
        teleport(mc, server, o.getX() + rotX / 2.0, o.getY() + spec.sizeY() + 10.0, o.getZ() + rotZ / 2.0, 0f, 25f);
        renderWaits = 0;
    }

    private boolean waitingForVenue(Minecraft mc, LocatedVenue venue) {
        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(venue.structureId());
        int rotX = spec.rotatedSizeX(venue.rotation());
        int rotZ = spec.rotatedSizeZ(venue.rotation());
        BlockPos o = venue.buildingOrigin();
        for (int cx = o.getX() >> 4; cx <= (o.getX() + rotX - 1) >> 4; cx++) {
            for (int cz = o.getZ() >> 4; cz <= (o.getZ() + rotZ - 1) >> 4; cz++) {
                if (!mc.level.hasChunk(cx, cz)) {
                    if (++renderWaits > 60) {
                        throw new IllegalStateException("Client never received chunks for " + venue.structureId());
                    }
                    waitTicks = 10;
                    return true;
                }
            }
        }
        renderWaits = 0;
        return false;
    }

    private boolean waitingForSections(Minecraft mc) {
        if (mc.levelRenderer.hasRenderedAllSections()) {
            renderWaits = 0;
            return false;
        }
        if (++renderWaits >= 16) {
            renderWaits = 0;
            return false;
        }
        waitTicks = 10;
        return true;
    }

    private void aimExterior(Minecraft mc, IntegratedServer server, LocatedVenue venue,
                             double offRight, double offUp, double offFront) {
        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(venue.structureId());
        BlockPos o = venue.buildingOrigin();
        Rotation rot = venue.rotation();
        int rotX = spec.rotatedSizeX(rot);
        int rotZ = spec.rotatedSizeZ(rot);
        double targetX = o.getX() + rotX / 2.0;
        double targetY = o.getY() + spec.sizeY() * 0.38;
        double targetZ = o.getZ() + rotZ / 2.0;

        BlockPos entryWorld = o.offset(spec.rotateOffset(spec.entryOffset(), rot));
        double outDx = switch (rot) {
            case NONE -> 0;
            case CLOCKWISE_90 -> 1;
            case CLOCKWISE_180 -> 0;
            case COUNTERCLOCKWISE_90 -> -1;
        };
        double outDz = switch (rot) {
            case NONE -> -1;
            case CLOCKWISE_90 -> 0;
            case CLOCKWISE_180 -> 1;
            case COUNTERCLOCKWISE_90 -> 0;
        };
        double rightDx = -outDz;
        double rightDz = outDx;
        double distFront = Math.abs(offFront);
        double camX = entryWorld.getX() + 0.5 + outDx * distFront + rightDx * (offRight * 0.55);
        double camY = o.getY() + offUp;
        double camZ = entryWorld.getZ() + 0.5 + outDz * distFront + rightDz * (offRight * 0.55);
        placeCamera(mc, server, venue, camX, camY, camZ, targetX, targetY, targetZ);
    }

    private void aimEntrance(Minecraft mc, IntegratedServer server, LocatedVenue venue, double dist, double height) {
        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(venue.structureId());
        BlockPos o = venue.buildingOrigin();
        Rotation rot = venue.rotation();
        BlockPos entryWorld = o.offset(spec.rotateOffset(spec.entryOffset(), rot));
        double outDx = switch (rot) {
            case NONE -> 0;
            case CLOCKWISE_90 -> 1;
            case CLOCKWISE_180 -> 0;
            case COUNTERCLOCKWISE_90 -> -1;
        };
        double outDz = switch (rot) {
            case NONE -> -1;
            case CLOCKWISE_90 -> 0;
            case CLOCKWISE_180 -> 1;
            case COUNTERCLOCKWISE_90 -> 0;
        };
        double camX = entryWorld.getX() + 0.5 + outDx * dist;
        double camY = entryWorld.getY() + height;
        double camZ = entryWorld.getZ() + 0.5 + outDz * dist;
        placeCamera(mc, server, venue, camX, camY, camZ,
                entryWorld.getX() + 0.5 - outDx * 8.0, entryWorld.getY() + 3.5, entryWorld.getZ() + 0.5 - outDz * 8.0);
    }

    private void aimInterior(Minecraft mc, IntegratedServer server, LocatedVenue venue,
                             int lx, int ly, int lz, int tx, int ty, int tz) {
        GrandStructureCatalog.StructureSpec spec = GrandStructureCatalog.byId(venue.structureId());
        BlockPos o = venue.buildingOrigin();
        Rotation rot = venue.rotation();
        BlockPos camWorld = o.offset(spec.rotateOffset(new BlockPos(lx, ly, lz), rot));
        BlockPos targetWorld = o.offset(spec.rotateOffset(new BlockPos(tx, ty, tz), rot));
        placeCamera(mc, server, venue,
                camWorld.getX() + 0.5, camWorld.getY() + 0.5, camWorld.getZ() + 0.5,
                targetWorld.getX() + 0.5, targetWorld.getY() + 0.5, targetWorld.getZ() + 0.5);
    }

    private void placeCamera(Minecraft mc, IntegratedServer server, LocatedVenue venue,
                             double cx, double cy, double cz, double tx, double ty, double tz) {
        double dx = tx - cx;
        double dz = tz - cz;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        ArmorStand camera = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
        camera.setPos(cx, cy, cz);
        float pitch = (float) Math.toDegrees(Math.atan2(camera.getEyeY() - ty, Math.hypot(dx, dz)));
        camera.setYRot(yaw);
        camera.setXRot(pitch);
        camera.setYHeadRot(yaw);
        camera.setOldPosAndRot();
        mc.setCameraEntity(camera);
        waitTicks = 60;
        renderWaits = 0;
    }

    private void teleport(Minecraft mc, IntegratedServer server, double x, double y, double z, float yaw, float pitch) {
        server.execute(() -> {
            ServerLevel level = server.overworld();
            level.setDayTime(6000L);
            ServerPlayer sp = singlePlayer(server);
            if (sp != null) {
                sp.getAbilities().mayfly = true;
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                sp.teleportTo(level, x, y, z, yaw, pitch);
            }
        });
        if (mc.player != null) {
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.setYHeadRot(yaw);
        }
    }

    private static ServerPlayer singlePlayer(IntegratedServer server) {
        var players = server.getPlayerList().getPlayers();
        return players.isEmpty() ? null : players.get(0);
    }

    private void capture(Minecraft mc, String file) {
        try {
            Files.createDirectories(outDir);
            Path target = outDir.resolve(file);
            try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                img.writeToFile(target);
            }
            screenshots.add(file);
            LOGGER.info("Captured real naturally-generated casino screenshot: {}", target);
        } catch (IOException e) {
            LOGGER.error("Failed writing screenshot {}", file, e);
        }
    }

    private void finish(Minecraft mc) {
        if (done) return;
        done = true;
        try {
            Files.createDirectories(outDir);
            summary.put("minecraft_version", "1.21.1");
            summary.put("renderer", GlUtil.getRenderer());
            summary.put("framebuffer", mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
            summary.put("screenshots", screenshots);
            summary.put("worldgen_metrics", Map.of(
                    "candidates_evaluated", GrandWorldgenRuntime.metrics().candidatesEvaluated(),
                    "sites_accepted", GrandWorldgenRuntime.metrics().sitesAccepted(),
                    "sites_rejected", GrandWorldgenRuntime.metrics().sitesRejected(),
                    "pieces_post_processed", GrandWorldgenRuntime.metrics().piecesPostProcessed(),
                    "rejects", GrandWorldgenRuntime.rejectionBreakdown()
            ));
            var gson = new GsonBuilder().setPrettyPrinting().create();
            Files.writeString(outDir.resolve("worldgen_client_qa_v43.json"), gson.toJson(summary) + "\n");
            LOGGER.info("Phase 6L worldgen QA summary written to {}", outDir.resolve("worldgen_client_qa_v43.json"));
        } catch (IOException e) {
            LOGGER.error("Failed writing worldgen QA summary", e);
        }
        mc.stop();
    }
}
