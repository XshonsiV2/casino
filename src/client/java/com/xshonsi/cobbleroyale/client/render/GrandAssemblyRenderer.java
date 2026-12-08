package com.xshonsi.cobbleroyale.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.math.Axis;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.v3.boule.BouleSector;
import com.xshonsi.cobbleroyale.game.v3.crash.CrashRound;
import com.xshonsi.cobbleroyale.game.v3.limbo.LimboRound;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec.Keyframe;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws animated rigid groups over static chunk geometry using typed {@link GrandVisualState} (V3.1/V3.2)
 * across all 17 Grand casino games and 58 motion groups.
 *
 * <p>Rendering invariants:
 * <ul>
 *   <li>Uses {@link Sheets#cutoutBlockSheet()} (entity cutout on the block atlas) for the animated groups.</li>
 *   <li>Never invents future outcomes: Crash rocket interpolates strictly within {@code [prevConfirmed, confirmed]}.</li>
 *   <li>Mines enforces privacy in the renderer too: hazards are never opened unless {@code state.isShowing()}.</li>
 *   <li>Caches baked vertex arrays per {@link GrandAssemblySpec} and clears cleanly on resource reload.</li>
 * </ul>
 */
public final class GrandAssemblyRenderer implements BlockEntityRenderer<MinigameBlockEntity> {
    private static final int MAX_ALTITUDE = CrashRound.altitudeBasisAtElapsed(CrashRound.MAX_CRASH_TICKS);
    private static final float ROCKET_INTERP_NS = 105_000_000.0F; // ~2 server ticks (100ms) smooth sub-checkpoint glide
    private static final float LID_OPEN_NS = 240_000_000.0F;
    private static final float TRANSITION_NS = 650_000_000.0F;
    private static final float CARD_DEAL_NS = 380_000_000.0F;
    private static final int[] EUROPEAN_POCKETS = wheelIndices(false);
    private static final int[] AMERICAN_POCKETS = wheelIndices(true);
    private static final Map<GrandAssemblySpec, Rig> RIGS = new HashMap<>();
    private static final Map<BlockEntity, MotionTracker> TRACKERS = new WeakHashMap<>();
    private static final Quaternionf ROTATION = new Quaternionf(); // Render thread only.
    private static final Vector3f TRANSFORMED_VERTEX = new Vector3f(); // Render thread only.
    private static final Direction[] FACES = Direction.values();
    private static final int VERTEX_STRIDE = DefaultVertexFormat.BLOCK.getVertexSize() / Integer.BYTES;
    private static final int POSITION = DefaultVertexFormat.BLOCK.getOffset(VertexFormatElement.POSITION) / Integer.BYTES;
    private static final int UV = DefaultVertexFormat.BLOCK.getOffset(VertexFormatElement.UV0) / Integer.BYTES;

    public GrandAssemblyRenderer(BlockEntityRendererProvider.Context context) {}

    public static void registerModels(ModelLoadingPlugin.Context context) {
        for (GrandAssemblySpec spec : GrandAssemblyCatalog.all()) {
            for (var group : spec.motionGroups()) {
                for (var piece : group.pieces()) {
                    context.addModels(piece.model());
                }
            }
        }
    }

    static void registerReload() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public ResourceLocation getFabricId() {
                        return CobbleRoyale.id("grand_motion_meshes");
                    }

                    @Override
                    public void onResourceManagerReload(ResourceManager manager) {
                        RIGS.clear();
                        TRACKERS.clear();
                    }
                });
    }

    @Override
    public void render(MinigameBlockEntity entity, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        renderAssembly(entity, entity.visualEventState(), entity.visualTicks() + partialTick,
                pose, buffers, effectiveLight(entity, light), overlay);
    }

    static void renderClassic(CasinoBlockEntity entity, float partialTick, PoseStack pose,
                              MultiBufferSource buffers, int light, int overlay) {
        renderAssembly(entity, entity.visualEventState(), entity.visualTicks() + partialTick,
                pose, buffers, effectiveLight(entity, light), overlay);
    }

    private static int effectiveLight(BlockEntity entity, int rootLight) {
        Level level = entity.getLevel();
        if (level == null) {
            return rootLight;
        }
        int aboveLight = LevelRenderer.getLightColor(level, entity.getBlockPos().above());
        int block = Math.max(LightTexture.block(rootLight), LightTexture.block(aboveLight));
        int sky = Math.max(LightTexture.sky(rootLight), LightTexture.sky(aboveLight));
        return LightTexture.pack(block, sky);
    }

    private static void renderAssembly(BlockEntity entity, GrandVisualState state, float ticks,
                                       PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!(entity.getBlockState().getBlock() instanceof AbstractGrandMultiblock block)) {
            return;
        }
        Rig rig = RIGS.computeIfAbsent(block.spec(), GrandAssemblyRenderer::bake);
        if (rig.groups.length == 0 && rig.resting.length == 0 && rig.gemMesh == null) {
            return;
        }
        long nowNanos = System.nanoTime();
        MotionTracker tracker = TRACKERS.computeIfAbsent(entity, ignored -> new MotionTracker());
        tracker.observe(state, nowNanos);

        Direction facing = entity.getBlockState().getValue(AbstractGrandMultiblock.FACING);
        int phase = state.visualPhase();
        int duration = state.visualDuration();
        int result = state.visualResult();
        int aux = state.visualAux();
        float progress = fraction(ticks, duration > 0 ? duration : 40);
        float settle = tracker.sequenceProgress(nowNanos, TRANSITION_NS,
                fraction(ticks, duration > 0 ? Math.min(duration, 18) : 14));
        float eased = easeOutCubic(settle);
        float cardEased = easeOutCubic(tracker.sequenceProgress(nowNanos, CARD_DEAL_NS, settle));
        int pocket = pocketIndex(block.spec().key(), state, result, aux);
        VertexConsumer buffer = buffers.getBuffer(Sheets.cutoutBlockSheet());

        pose.pushPose();
        pose.translate(0.5, 0.0, 0.5);
        pose.mulPose(rig.orientations.get(facing).rotation);
        pose.translate(-0.5, 0.0, -0.5);

        if (rig.resting.length > 0) {
            drawFaces(rig.resting, pose.last(), buffer, light, overlay);
        }
        for (Group group : rig.groups) {
            pose.pushPose();
            pose.translate(group.pivotX, group.pivotY, group.pivotZ);
            if (applyMotion(pose, group, state, tracker, nowNanos, phase, result, pocket, progress, settle, eased, cardEased)) {
                pose.translate(-group.pivotX, -group.pivotY, -group.pivotZ);
                drawFaces(group.faces, pose.last(), buffer, light, overlay);
            }
            pose.popPose();
        }
        // Mines: instance-render revealed emerald gems inside safely revealed vault compartments (strictly privacy-safe!)
        if (rig.gemMesh != null && "mines".equals(state.gameId()) && !state.isIdleOrCancelled()) {
            int safeMask = state.intField("revealed_safe_mask", 0) & GrandVisualState.MINES_ALL_CELLS_MASK;
            if (safeMask != 0) {
                for (int cell = 0; cell < 25; cell++) {
                    if ((safeMask & (1 << cell)) == 0 || rig.mineCellCenters[cell] == null) {
                        continue;
                    }
                    float openT = easeOutCubic(tracker.mineCellOpenProgress(cell, nowNanos));
                    float[] center = rig.mineCellCenters[cell];
                    pose.pushPose();
                    pose.translate(center[0], center[1] - 0.04F * (1.0F - openT), center[2]);
                    drawFaces(rig.gemMesh, pose.last(), buffer, light, overlay);
                    pose.popPose();
                }
            }
        }
        if ("slots".equals(block.spec().key()) && (phase == 2 || state.isShowing())) {
            int packed = state.intField("grid_packed", result);
            CasinoTableRenderer.drawGrandReelSymbols(packed, pose, buffers, light, overlay);
        }
        pose.popPose();
    }

    private static void drawFaces(Face[] faces, PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay) {
        var matrix = pose.pose();
        for (Face quad : faces) {
            Direction normal = quad.normal;
            pose.transformNormal(normal.getStepX(), normal.getStepY(), normal.getStepZ(), TRANSFORMED_VERTEX);
            float nx = TRANSFORMED_VERTEX.x, ny = TRANSFORMED_VERTEX.y, nz = TRANSFORMED_VERTEX.z;
            for (Vertex vertex : quad.vertices) {
                matrix.transformPosition(vertex.x, vertex.y, vertex.z, TRANSFORMED_VERTEX);
                buffer.addVertex(TRANSFORMED_VERTEX.x, TRANSFORMED_VERTEX.y, TRANSFORMED_VERTEX.z).setColor(-1)
                        .setUv(vertex.u, vertex.v).setOverlay(overlay).setLight(light)
                        .setNormal(nx, ny, nz);
            }
        }
    }

    private static boolean applyMotion(PoseStack pose, Group group, GrandVisualState state, MotionTracker tracker,
                                       long nowNanos, int phase, int result, int pocket,
                                       float progress, float settle, float eased, float cardEased) {
        switch (group.mode) {
            case COVERED -> throw new IllegalStateException("Stationary group in motion pass");
            case RELIEF -> {
                int sector = state.intField("winning_sector", result);
                if (state.isShowing() && sector >= 1 && sector <= 4) {
                    applyTrack(pose, group.keys, eased, true);
                }
            }
            case FAN_TAN_COUNTER -> {
                int sector = state.intField("winning_sector", result);
                if (!state.isShowing() || sector < 1 || sector > 4 || group.parameter > sector) {
                    return false;
                }
                applyTrack(pose, group.keys, eased, true);
            }
            case REEL -> {
                boolean spinning = GrandVisualState.STATE_ANIMATING.equals(state.state()) || phase == 1;
                boolean settled = state.isShowing() || phase == 2;
                float staggered = spinning ? easeOutCubic(Mth.clamp(progress / (0.76F + Math.max(0, group.parameter) * 0.12F), 0.0F, 1.0F))
                        : settled ? 1.0F : 0.0F;
                applyTrack(pose, group.keys, staggered, false);
            }
            case LEVER -> {
                boolean spinning = GrandVisualState.STATE_ANIMATING.equals(state.state()) || phase == 1;
                applyTrack(pose, group.keys, spinning ? easeOutBackDamped(progress) : 0.0F, false);
            }
            case ROULETTE_ROTOR -> {
                boolean spinning = GrandVisualState.STATE_ANIMATING.equals(state.state()) || phase == 1;
                applyTrack(pose, group.keys, spinning ? easeOutCubic(progress) : 0.0F, false);
            }
            case ROULETTE_BALL -> {
                boolean spinning = GrandVisualState.STATE_ANIMATING.equals(state.state()) || phase == 1;
                boolean showing = state.isShowing() || phase == 2;
                if (pocket < 0 || (!spinning && !showing)) {
                    return false;
                }
                if (spinning) {
                    applyTrack(pose, group.keys, progress, false);
                } else {
                    landBall(pose, pocket, group.parameter, eased, 0.0F);
                }
            }
            case BOULE_ROTOR -> applyTrack(pose, group.keys, state.isShowing() && pocket >= 0 ? easeOutCubic(settle) : 0.0F, false);
            case BOULE_BALL -> {
                if (!state.isShowing() || pocket < 0) {
                    return false;
                }
                float rotorYaw = group.drive.sampleY(easeOutCubic(settle));
                landBall(pose, pocket, group.parameter, eased, rotorYaw);
            }
            case COIN -> {
                int side = state.intField("side_code", result);
                boolean showing = state.isShowing() && (side == 0 || side == 1);
                if (showing) {
                    float hop = anticipationArc(settle) * 0.24F;
                    pose.translate(0.0F, hop, 0.0F);
                }
                float end = showing ? 720.0F + GrandVisualPose.coinYaw(side) : 90.0F;
                rotate(pose, 0.0F, showing ? Mth.lerp(easeOutBackDamped(settle), 90.0F, end) : 90.0F, 0.0F);
            }
            case CAGE -> applyTrack(pose, group.keys, state.isShowing() && validDice(state, result) ? easeOutCubic(settle) : 0.0F, false);
            case DIE -> {
                if (!state.isShowing() || !validDice(state, result)) {
                    return false;
                }
                int face = extractDieFace(state, result, group.parameter);
                if (!dieFace(face)) {
                    return false;
                }
                float stagger = Mth.clamp((settle - Math.max(0, group.parameter - 1) * 0.09F) / 0.82F, 0.0F, 1.0F);
                float dieEased = easeOutBackDamped(stagger);
                applyTrack(pose, group.translation, stagger, true);
                pose.translate(0.0F, anticipationArc(stagger) * 0.07F, 0.0F);
                rotate(pose, dieEased * (360.0F + GrandVisualPose.diePitch(face)), dieEased * 360.0F,
                        dieEased * (360.0F + GrandVisualPose.dieRoll(face)));
            }
            case POINTER -> {
                int limboResult = state.intField("result_basis", result);
                if (!state.isShowing() || limboResult < LimboRound.MIN_RESULT_BASIS
                        || limboResult > LimboRound.MAX_TARGET_BASIS) {
                    rotate(pose, 0.0F, 0.0F, 120.0F);
                    return true;
                }
                rotate(pose, 0.0F, 0.0F, GrandVisualPose.limboSweep(easeOutBackDamped(settle), limboResult));
            }
            case ROCKET -> {
                // Strictly bounded to confirmed server altitude (never extrapolates future ticks!).
                // Works for any rider count (1..6) in STATE_PLAYING and locks cleanly in STATE_SHOWING.
                if (GrandVisualState.STATE_PLAYING.equals(state.state()) || state.isShowing()) {
                    float smoothBasis = tracker.rocketDisplayAltitude(nowNanos);
                    if (smoothBasis >= 100.0F) {
                        float travelBlocks = GrandVisualPose.rocketTravelVoxels(smoothBasis, MAX_ALTITUDE) / 16.0F;
                        pose.translate(0.0F, travelBlocks, 0.0F);
                        if (GrandVisualState.STATE_PLAYING.equals(state.state())) {
                            float sway = Mth.sin((nowNanos * 1e-9F) * 6.5F) * 2.2F;
                            rotate(pose, sway * 0.5F, 0.0F, sway);
                        }
                    }
                }
            }
            case MINE_LID -> {
                int cell = group.parameter;
                int safeMask = state.intField("revealed_safe_mask", 0) & GrandVisualState.MINES_ALL_CELLS_MASK;
                // Double-enforced privacy guard: hazard lids NEVER open unless state is explicitly SHOWING.
                int hazardMask = state.isShowing()
                        ? (state.intField("revealed_hazard_mask", 0) & GrandVisualState.MINES_ALL_CELLS_MASK)
                        : 0;
                int visibleOpenMask = state.isIdleOrCancelled() ? 0 : (safeMask | hazardMask);
                if ((visibleOpenMask & (1 << cell)) != 0) {
                    float openT = easeOutCubic(tracker.mineCellOpenProgress(cell, nowNanos));
                    applyTrack(pose, group.keys, openT, false);
                }
            }
            case CARD_DEAL -> {
                return applyCardMotion(pose, group, state, cardEased);
            }
        }
        return true;
    }

    private static boolean applyCardMotion(PoseStack pose, Group group, GrandVisualState state, float cardEased) {
        if (state.isIdleOrCancelled() || GrandVisualState.STATE_STAGING.equals(state.state())) {
            return true;
        }
        String name = group.name;
        int publicCount = state.publicCards().size();
        switch (name) {
            case "range_card_1", "range_card_2" -> {
                if (publicCount >= 2) {
                    applyTrack(pose, group.keys, cardEased, false);
                }
            }
            case "range_card_3" -> {
                if (!state.isShowing() || publicCount < 3) {
                    return false;
                }
                applyTrack(pose, group.keys, cardEased, false);
            }
            case "andar_deal" -> {
                String lastSide = state.stringField("last_dealt_side", "");
                if ("andar".equals(lastSide) || state.isShowing()) {
                    applyTrack(pose, group.keys, cardEased, false);
                }
            }
            case "bahar_deal" -> {
                String lastSide = state.stringField("last_dealt_side", "");
                if ("bahar".equals(lastSide) || state.isShowing()) {
                    applyTrack(pose, group.keys, cardEased, false);
                }
            }
            case "dealer_reveal" -> {
                // Stud privacy: hidden dealer cards stay face-down during PLAYING and flip ONLY in SHOWING!
                if (state.isShowing()) {
                    applyTrack(pose, group.keys, cardEased, false);
                }
            }
            case "center_card" -> {
                if (publicCount >= 1) {
                    applyTrack(pose, group.keys, cardEased, false);
                }
            }
            case "deal_card", "community_deal" -> {
                if (GrandVisualState.EVENT_CARD_DEAL.equals(state.event())
                        || GrandVisualState.EVENT_SHOWDOWN.equals(state.event())
                        || publicCount > 0) {
                    applyTrack(pose, group.keys, cardEased, false);
                }
            }
        }
        return true;
    }

    private static void landBall(PoseStack pose, int pocket, int sectors, float eased, float rotorYaw) {
        float yaw = GrandVisualPose.pocketYaw(pocket, sectors);
        rotate(pose, 0.0F, rotorYaw + eased * yaw, 0.0F);
        float settleBounce = Mth.sin(eased * Mth.PI) * (1.0F - eased) * 0.42F;
        pose.translate(0.0F, (-1.1F * eased + settleBounce) / 16.0F, 2.63F * eased / 16.0F);
    }

    private static float fraction(float ticks, int duration) {
        return Mth.clamp(ticks / Math.max(1, duration), 0.0F, 1.0F);
    }

    public static float easeOutCubic(float t) {
        float inv = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - inv * inv * inv;
    }

    /** Crisp damped settle curve: returns exact 0 at t=0 and exact 1 at t=1 with subtle physical micro-settle. */
    public static float easeOutBackDamped(float t) {
        float clamped = Mth.clamp(t, 0.0F, 1.0F);
        if (clamped >= 1.0F) {
            return 1.0F;
        }
        float inv = 1.0F - clamped;
        float cubic = 1.0F - inv * inv * inv;
        float settleWave = Mth.sin(clamped * Mth.PI) * inv * 0.045F;
        return Mth.clamp(cubic + settleWave, 0.0F, 1.028F);
    }

    /** Smooth vertical launch & damped bounce arc returning exact 0 at t=0 and t=1. */
    public static float anticipationArc(float t) {
        float clamped = Mth.clamp(t, 0.0F, 1.0F);
        if (clamped <= 0.0F || clamped >= 1.0F) {
            return 0.0F;
        }
        return Mth.sin(clamped * Mth.PI) * (1.0F - 0.35F * clamped);
    }

    private static void applyTrack(PoseStack pose, Track track, float time, boolean position) {
        if (track.frames.length == 0) {
            return;
        }
        int end = track.endIndex(time);
        Keyframe a = track.frames[Math.max(0, end - 1)];
        Keyframe b = track.frames[end];
        float alpha = track.fraction(time, a, b);
        float x = Mth.lerp(alpha, a.x(), b.x());
        float y = Mth.lerp(alpha, a.y(), b.y());
        float z = Mth.lerp(alpha, a.z(), b.z());
        if (position) {
            pose.translate(x / 16.0F, y / 16.0F, z / 16.0F);
        } else {
            rotate(pose, x, y, z);
        }
    }

    private static void rotate(PoseStack pose, float x, float y, float z) {
        if (y != 0.0F) pose.mulPose(ROTATION.rotationY(y * Mth.DEG_TO_RAD));
        if (x != 0.0F) pose.mulPose(ROTATION.rotationX(x * Mth.DEG_TO_RAD));
        if (z != 0.0F) pose.mulPose(ROTATION.rotationZ(z * Mth.DEG_TO_RAD));
    }

    private static int[] wheelIndices(boolean american) {
        int[] indices = new int[38];
        Arrays.fill(indices, -1);
        List<Pocket> wheel = RouletteGame.wheelOrder(american);
        for (int index = 0; index < wheel.size(); index++) {
            indices[wheel.get(index).number()] = index;
        }
        return indices;
    }

    private static int pocketIndex(String key, GrandVisualState state, int result, int aux) {
        return switch (key) {
            case "european_roulette" -> {
                int num = state.intField("pocket_number", result);
                yield num >= 0 && num < EUROPEAN_POCKETS.length ? EUROPEAN_POCKETS[num] : -1;
            }
            case "american_roulette" -> {
                int num = state.intField("pocket_number", result);
                yield num >= 0 && num < AMERICAN_POCKETS.length ? AMERICAN_POCKETS[num] : -1;
            }
            case "boule" -> {
                int sector = state.intField("winning_sector", result);
                int idx = state.intField("winning_index", aux);
                yield idx >= 0 && idx < BouleSector.WHEEL_ORDER.size()
                        && BouleSector.WHEEL_ORDER.get(idx).number() == sector ? idx : -1;
            }
            default -> -1;
        };
    }

    private static boolean validDice(GrandVisualState state, int packed) {
        int d1 = state.intField("die_1", -1);
        int d2 = state.intField("die_2", -1);
        int d3 = state.intField("die_3", -1);
        if (dieFace(d1) && dieFace(d2) && dieFace(d3)) {
            return true;
        }
        return packed >= 0 && packed <= 0x666 && dieFace(packed >> 8)
                && dieFace((packed >> 4) & 15) && dieFace(packed & 15);
    }

    private static int extractDieFace(GrandVisualState state, int packed, int dieIndexOneBased) {
        int typed = state.intField("die_" + dieIndexOneBased, -1);
        if (dieFace(typed)) {
            return typed;
        }
        int shift = (3 - dieIndexOneBased) * 4;
        return (packed >> shift) & 15;
    }

    private static boolean dieFace(int number) {
        return number >= 1 && number <= 6;
    }

    private static Rig bake(GrandAssemblySpec spec) {
        ModelManager manager = Minecraft.getInstance().getModelManager();
        var root = spec.rootPart();
        List<Group> groups = new ArrayList<>();
        List<Face> resting = new ArrayList<>();
        Bounds bounds = new Bounds();
        RandomSource random = RandomSource.create(42);
        var rotor = spec.motionGroups().stream().filter(g -> g.name().equals("rotor")).findFirst();
        Track drive = new Track(rotor.map(GrandAssemblySpec.MotionGroupSpec::keyframes).orElse(List.of()));

        Face[] centeredGemMesh = null;
        float[][] mineCellCenters = new float[25][];

        for (var source : spec.motionGroups()) {
            if ("revealed_gem".equals(source.name())) {
                Bounds gemBounds = new Bounds();
                List<Face> rawGemFaces = new ArrayList<>();
                for (var piece : source.pieces()) {
                    bakePiece(manager, piece, piece.x() - root.x(), piece.y() - root.y(), piece.z() - root.z(),
                            random, gemBounds, rawGemFaces);
                }
                if (!rawGemFaces.isEmpty()) {
                    float cx = 0.5F * (gemBounds.x0 + gemBounds.x1);
                    float cy = gemBounds.y0;
                    float cz = 0.5F * (gemBounds.z0 + gemBounds.z1);
                    centeredGemMesh = recenterFaces(rawGemFaces, cx, cy, cz);
                }
                continue;
            }
            Mode mode = mode(spec.key(), source.name());
            if (mode == null) {
                continue;
            }
            Vec3 pivot = source.rotatedPivotsVoxels().get(Direction.NORTH);
            Bounds mesh = new Bounds();
            List<Face> faces = new ArrayList<>();
            for (var piece : source.pieces()) {
                bakePiece(manager, piece, piece.x() - root.x(), piece.y() - root.y(), piece.z() - root.z(),
                        random, mesh, faces);
            }
            if (!faces.isEmpty()) {
                int parameter = switch (mode) {
                    case ROULETTE_BALL -> spec.key().equals("american_roulette") ? 38 : 37;
                    case BOULE_BALL -> 9;
                    case DIE -> Character.digit(source.name().charAt(4), 10);
                    case MINE_LID -> Integer.parseInt(source.name().substring(4)) - 1;
                    case FAN_TAN_COUNTER -> Integer.parseInt(source.name().substring("counter_group_".length()));
                    default -> 0;
                };
                if (mode == Mode.MINE_LID && parameter >= 0 && parameter < 25) {
                    mineCellCenters[parameter] = new float[]{
                            0.5F * (mesh.x0 + mesh.x1),
                            Math.max(mesh.y0 - 0.03F, 17.6F / 16.0F),
                            0.5F * (mesh.z0 + mesh.z1)
                    };
                }
                Group group = new Group(source.name(), mode, parameter,
                        (float) pivot.x / 16.0F, (float) pivot.y / 16.0F, (float) pivot.z / 16.0F,
                        new Track(source.keyframes()), new Track(source.translationKeyframes()),
                        drive, faces.toArray(Face[]::new));
                if (mode == Mode.COVERED) {
                    resting.addAll(faces);
                } else {
                    groups.add(group);
                }
                addSweptBounds(group, mesh, bounds);
            }
        }
        if (groups.isEmpty() && resting.isEmpty() && centeredGemMesh == null) {
            bounds.include(0, 0, 0);
        }
        return new Rig(resting.toArray(Face[]::new), groups.toArray(Group[]::new),
                centeredGemMesh, mineCellCenters, orientations(bounds));
    }

    private static Face[] recenterFaces(List<Face> raw, float cx, float cy, float cz) {
        Face[] out = new Face[raw.size()];
        for (int i = 0; i < raw.size(); i++) {
            Face f = raw.get(i);
            Vertex[] verts = new Vertex[f.vertices.length];
            for (int v = 0; v < verts.length; v++) {
                Vertex orig = f.vertices[v];
                verts[v] = new Vertex(orig.x - cx, orig.y - cy, orig.z - cz, orig.u, orig.v);
            }
            out[i] = new Face(verts, f.normal);
        }
        return out;
    }

    private static Mode mode(String key, String name) {
        if (name.startsWith("lid_")) return Mode.MINE_LID;
        if (name.startsWith("counter_group_")) return Mode.FAN_TAN_COUNTER;
        if (name.startsWith("die_")) return Mode.DIE;
        if (name.startsWith("reel_")) return Mode.REEL;
        return switch (name) {
            case "lever" -> Mode.LEVER;
            case "rotor" -> key.equals("boule") ? Mode.BOULE_ROTOR : Mode.ROULETTE_ROTOR;
            case "ball" -> key.equals("boule") ? Mode.BOULE_BALL : Mode.ROULETTE_BALL;
            case "coin" -> Mode.COIN;
            case "cage" -> Mode.CAGE;
            case "bowl_cover" -> Mode.RELIEF;
            case "pointer" -> Mode.POINTER;
            case "rocket" -> Mode.ROCKET;
            case "deal_card", "community_deal", "center_card", "range_card_1", "range_card_2",
                 "range_card_3", "andar_deal", "bahar_deal", "dealer_reveal" -> Mode.CARD_DEAL;
            default -> null;
        };
    }

    private static void bakePiece(ModelManager manager, GrandAssemblySpec.MotionPiece piece, int x, int y, int z,
                                  RandomSource random, Bounds bounds, List<Face> faces) {
        var model = manager.getModel(piece.model());
        if (model == manager.getMissingModel()) {
            return;
        }
        for (Direction face : FACES) {
            random.setSeed(42);
            appendFaces(model.getQuads(null, face, random), x, y, z, bounds, faces);
        }
        random.setSeed(42);
        appendFaces(model.getQuads(null, null, random), x, y, z, bounds, faces);
    }

    private static void appendFaces(List<BakedQuad> quads, int x, int y, int z, Bounds bounds, List<Face> faces) {
        for (BakedQuad quad : quads) {
            int[] packed = quad.getVertices();
            Vertex[] vertices = new Vertex[4];
            for (int i = 0; i < vertices.length; i++) {
                int index = i * VERTEX_STRIDE;
                float vx = Float.intBitsToFloat(packed[index + POSITION]) + x;
                float vy = Float.intBitsToFloat(packed[index + POSITION + 1]) + y;
                float vz = Float.intBitsToFloat(packed[index + POSITION + 2]) + z;
                vertices[i] = new Vertex(vx, vy, vz, Float.intBitsToFloat(packed[index + UV]),
                        Float.intBitsToFloat(packed[index + UV + 1]));
                bounds.include(vx, vy, vz);
            }
            faces.add(new Face(vertices, quad.getDirection()));
        }
    }

    private static void addSweptBounds(Group group, Bounds mesh, Bounds out) {
        float px = group.pivotX;
        float py = group.pivotY;
        float pz = group.pivotZ;
        float x = Math.max(Math.abs(mesh.x0 - px), Math.abs(mesh.x1 - px));
        float y = Math.max(Math.abs(mesh.y0 - py), Math.abs(mesh.y1 - py));
        float z = Math.max(Math.abs(mesh.z0 - pz), Math.abs(mesh.z1 - pz));
        switch (group.mode) {
            case COIN, ROULETTE_BALL, ROULETTE_ROTOR, BOULE_ROTOR, BOULE_BALL -> {
                float radius = Mth.sqrt(x * x + z * z);
                float drop = group.mode == Mode.ROULETTE_BALL || group.mode == Mode.BOULE_BALL ? 1.1F / 16.0F : 0.0F;
                out.include(px - radius, mesh.y0 - drop, pz - radius);
                out.include(px + radius, mesh.y1, pz + radius);
            }
            case REEL, LEVER, CAGE, MINE_LID -> {
                float radius = Mth.sqrt(y * y + z * z);
                out.include(mesh.x0, py - radius, pz - radius);
                out.include(mesh.x1, py + radius, pz + radius);
            }
            case POINTER -> {
                float radius = Mth.sqrt(x * x + y * y);
                out.include(px - radius, py - radius, mesh.z0);
                out.include(px + radius, py + radius, mesh.z1);
            }
            case DIE -> {
                float radius = Mth.sqrt(x * x + y * y + z * z);
                out.include(px - radius, py - radius, pz - radius);
                for (Keyframe frame : group.translation.frames) {
                    out.include(px + radius, py + radius + frame.y() / 16.0F, pz + radius);
                }
            }
            case RELIEF, FAN_TAN_COUNTER -> {
                out.include(mesh.x0, mesh.y0, mesh.z0);
                out.include(mesh.x1, mesh.y1, mesh.z1);
                for (Keyframe frame : group.keys.frames) {
                    out.include(mesh.x0 + frame.x() / 16.0F, mesh.y0 + frame.y() / 16.0F, mesh.z0 + frame.z() / 16.0F);
                    out.include(mesh.x1 + frame.x() / 16.0F, mesh.y1 + frame.y() / 16.0F, mesh.z1 + frame.z() / 16.0F);
                }
            }
            case ROCKET -> {
                out.include(mesh.x0, mesh.y0, mesh.z0);
                out.include(mesh.x1, mesh.y1 + 28.0F / 16.0F, mesh.z1);
                for (Keyframe frame : group.keys.frames) {
                    out.include(mesh.x0, mesh.y0 + frame.y() / 16.0F, mesh.z0);
                    out.include(mesh.x1, mesh.y1 + frame.y() / 16.0F, mesh.z1);
                }
            }
            case CARD_DEAL -> {
                float radius = Mth.sqrt(x * x + y * y + z * z);
                out.include(px - radius, py - radius, pz - radius);
                out.include(px + radius, py + radius, pz + radius);
            }
            case COVERED -> {
                out.include(mesh.x0, mesh.y0, mesh.z0);
                out.include(mesh.x1, mesh.y1, mesh.z1);
            }
        }
    }

    private static Map<Direction, Orientation> orientations(Bounds bounds) {
        Map<Direction, Orientation> orientations = new EnumMap<>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Quaternionf rotation = Axis.YP.rotationDegrees(180.0F - facing.toYRot());
            Bounds turned = new Bounds();
            for (float x : new float[]{bounds.x0, bounds.x1}) {
                for (float z : new float[]{bounds.z0, bounds.z1}) {
                    var corner = rotation.transform(x - 0.5F, 0.0F, z - 0.5F, new org.joml.Vector3f());
                    turned.include(corner.x + 0.5F, bounds.y0, corner.z + 0.5F);
                    turned.include(corner.x + 0.5F, bounds.y1, corner.z + 0.5F);
                }
            }
            orientations.put(facing, new Orientation(rotation,
                    new AABB(turned.x0, turned.y0, turned.z0, turned.x1, turned.y1, turned.z1).inflate(0.015625)));
        }
        return orientations;
    }

    static boolean visible(BlockEntity entity, Vec3 camera, int distance) {
        if (!(entity.getBlockState().getBlock() instanceof AbstractGrandMultiblock block)) {
            return false;
        }
        Rig rig = RIGS.computeIfAbsent(block.spec(), GrandAssemblyRenderer::bake);
        if (rig.groups.length == 0 && rig.resting.length == 0 && rig.gemMesh == null) {
            return false;
        }
        Direction facing = entity.getBlockState().getValue(AbstractGrandMultiblock.FACING);
        BlockPos pos = entity.getBlockPos();
        AABB box = rig.orientations.get(facing).bounds.move(pos.getX(), pos.getY(), pos.getZ());
        return box.distanceToSqr(camera) <= (double) distance * distance && CasinoRenderers.visible(box);
    }

    @Override
    public boolean shouldRender(MinigameBlockEntity entity, Vec3 camera) {
        return visible(entity, camera, getViewDistance());
    }

    @Override
    public boolean shouldRenderOffScreen(MinigameBlockEntity entity) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    private enum Mode {
        COVERED, RELIEF, FAN_TAN_COUNTER, REEL, LEVER, ROULETTE_ROTOR, ROULETTE_BALL,
        BOULE_ROTOR, BOULE_BALL, COIN, CAGE, DIE, POINTER, ROCKET, MINE_LID, CARD_DEAL
    }

    private record Rig(Face[] resting, Group[] groups, Face[] gemMesh, float[][] mineCellCenters,
                       Map<Direction, Orientation> orientations) {}

    private record Orientation(Quaternionf rotation, AABB bounds) {}

    private record Group(String name, Mode mode, int parameter, float pivotX, float pivotY, float pivotZ,
                         Track keys, Track translation, Track drive, Face[] faces) {}

    private record Face(Vertex[] vertices, Direction normal) {}

    private record Vertex(float x, float y, float z, float u, float v) {}

    private static final class MotionTracker {
        private long lastSequence = -1L;
        private String lastRoundId = "";
        private long sequenceChangedNanos;
        private float prevRocketAlt = 100.0F;
        private float targetRocketAlt = 100.0F;
        private long rocketChangedNanos;
        private int lastMineOpenMask;
        private final long[] mineOpenNanos = new long[25];

        void observe(GrandVisualState state, long nowNanos) {
            boolean roundReset = !state.roundId().equals(lastRoundId) || state.isIdleOrCancelled();
            if (roundReset) {
                lastRoundId = state.roundId();
                prevRocketAlt = 100.0F;
                targetRocketAlt = 100.0F;
                rocketChangedNanos = nowNanos;
                lastMineOpenMask = 0;
                Arrays.fill(mineOpenNanos, 0L);
            }
            if (state.sequence() != lastSequence) {
                lastSequence = state.sequence();
                sequenceChangedNanos = nowNanos;

                if ("crash".equals(state.gameId())) {
                    if (GrandVisualState.STATE_PLAYING.equals(state.state()) || state.isShowing()) {
                        int confirmed = state.intField("current_altitude_basis", state.visualResult());
                        if (confirmed >= 100 && confirmed <= MAX_ALTITUDE) {
                            float currentDisplay = rocketDisplayAltitude(nowNanos);
                            prevRocketAlt = Math.min(currentDisplay, confirmed);
                            targetRocketAlt = confirmed;
                            rocketChangedNanos = nowNanos;
                        }
                    } else {
                        prevRocketAlt = 100.0F;
                        targetRocketAlt = 100.0F;
                        rocketChangedNanos = nowNanos;
                    }
                }
                if ("mines".equals(state.gameId())) {
                    int safe = state.intField("revealed_safe_mask", 0) & GrandVisualState.MINES_ALL_CELLS_MASK;
                    int hazard = state.isShowing()
                            ? (state.intField("revealed_hazard_mask", 0) & GrandVisualState.MINES_ALL_CELLS_MASK)
                            : 0;
                    int mask = state.isIdleOrCancelled() ? 0 : (safe | hazard);
                    int newlyOpened = mask & ~lastMineOpenMask;
                    for (int i = 0; i < 25; i++) {
                        if ((newlyOpened & (1 << i)) != 0) {
                            mineOpenNanos[i] = nowNanos;
                        } else if ((mask & (1 << i)) == 0) {
                            mineOpenNanos[i] = 0L;
                        }
                    }
                    lastMineOpenMask = mask;
                }
            }
        }

        float sequenceProgress(long nowNanos, float durationNanos, float fallback) {
            if (sequenceChangedNanos <= 0L) {
                return fallback;
            }
            return Mth.clamp((nowNanos - sequenceChangedNanos) / durationNanos, 0.0F, 1.0F);
        }

        /** Smoothly eases between previous confirmed altitude and latest confirmed altitude (never exceeds confirmed!). */
        float rocketDisplayAltitude(long nowNanos) {
            if (targetRocketAlt <= prevRocketAlt) {
                return targetRocketAlt;
            }
            float t = Mth.clamp((nowNanos - rocketChangedNanos) / ROCKET_INTERP_NS, 0.0F, 1.0F);
            return Mth.lerp(t, prevRocketAlt, targetRocketAlt);
        }

        float mineCellOpenProgress(int cell, long nowNanos) {
            long start = mineOpenNanos[cell];
            if (start <= 0L) {
                return 1.0F;
            }
            return Mth.clamp((nowNanos - start) / LID_OPEN_NS, 0.0F, 1.0F);
        }
    }

    private static final class Bounds {
        private float x0 = Float.POSITIVE_INFINITY;
        private float y0 = Float.POSITIVE_INFINITY;
        private float z0 = Float.POSITIVE_INFINITY;
        private float x1 = Float.NEGATIVE_INFINITY;
        private float y1 = Float.NEGATIVE_INFINITY;
        private float z1 = Float.NEGATIVE_INFINITY;

        void include(float x, float y, float z) {
            x0 = Math.min(x0, x);
            y0 = Math.min(y0, y);
            z0 = Math.min(z0, z);
            x1 = Math.max(x1, x);
            y1 = Math.max(y1, y);
            z1 = Math.max(z1, z);
        }
    }

    private record Track(Keyframe[] frames) {
        Track(List<Keyframe> frames) {
            this(frames.toArray(Keyframe[]::new));
        }

        int endIndex(float time) {
            for (int i = 0; i < frames.length; i++) {
                if (time <= frames[i].time()) return i;
            }
            return frames.length - 1;
        }

        float fraction(float time, Keyframe a, Keyframe b) {
            return a == b ? 0.0F : Mth.clamp((time - a.time()) / (b.time() - a.time()), 0.0F, 1.0F);
        }

        float sampleY(float time) {
            if (frames.length == 0) return 0.0F;
            int end = endIndex(time);
            Keyframe a = frames[Math.max(0, end - 1)];
            Keyframe b = frames[end];
            return Mth.lerp(fraction(time, a, b), a.y(), b.y());
        }
    }
}
