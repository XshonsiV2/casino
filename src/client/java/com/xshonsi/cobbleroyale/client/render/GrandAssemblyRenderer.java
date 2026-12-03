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
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Draws rigid groups over the static chunk geometry using the public V2/V3 visual tags. */
public final class GrandAssemblyRenderer implements BlockEntityRenderer<MinigameBlockEntity> {
    private static final int MAX_ALTITUDE = CrashRound.altitudeBasisAtElapsed(CrashRound.MAX_CRASH_TICKS);
    private static final int[] EUROPEAN_POCKETS = wheelIndices(false);
    private static final int[] AMERICAN_POCKETS = wheelIndices(true);
    private static final Map<GrandAssemblySpec, Rig> RIGS = new HashMap<>();
    private static final Quaternionf ROTATION = new Quaternionf(); // Render thread only.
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
                        // The next render reads the new baked registry after the reload has applied.
                        RIGS.clear();
                    }
                });
    }

    @Override
    public void render(MinigameBlockEntity entity, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        renderAssembly(entity, entity.visualPhase(), entity.visualTicks() + partialTick,
                entity.visualDuration(), entity.visualResult(), entity.visualAux(), pose, buffers, light, overlay);
    }

    static void renderClassic(CasinoBlockEntity entity, float partialTick, PoseStack pose,
                              MultiBufferSource buffers, int light, int overlay) {
        renderAssembly(entity, entity.visualPhase(), entity.visualTicks() + partialTick,
                entity.visualDuration(), entity.visualResult(), 0, pose, buffers, light, overlay);
    }

    private static void renderAssembly(BlockEntity entity, int phase, float ticks, int duration, int result, int aux,
                                       PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!(entity.getBlockState().getBlock() instanceof AbstractGrandMultiblock block)) {
            return;
        }
        Rig rig = RIGS.computeIfAbsent(block.spec(), GrandAssemblyRenderer::bake);
        Direction facing = entity.getBlockState().getValue(AbstractGrandMultiblock.FACING);
        float progress = fraction(ticks, duration > 0 ? duration : 40);
        float settle = fraction(ticks, duration > 0 ? Math.min(duration, 18) : 14);
        float eased = 1.0F - (1.0F - settle) * (1.0F - settle);
        int pocket = pocketIndex(block.spec().key(), result, aux);
        var buffer = buffers.getBuffer(RenderType.cutout());

        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(rig.orientations.get(facing).rotation);
        pose.translate(-.5, 0, -.5);
        drawFaces(rig.resting, pose.last(), buffer, light, overlay);
        for (Group group : rig.groups) {
            pose.pushPose();
            pose.translate(group.pivotX, group.pivotY, group.pivotZ);
            if (applyMotion(pose, group, phase, result, pocket, aux, progress, settle, eased)) {
                pose.translate(-group.pivotX, -group.pivotY, -group.pivotZ);
                drawFaces(group.faces, pose.last(), buffer, light, overlay);
            }
            pose.popPose();
        }
        if ("slots".equals(block.spec().key()) && phase == 2) {
            CasinoTableRenderer.drawGrandReelSymbols(result, pose, buffers, light, overlay);
        }
        pose.popPose();
    }

    private static void drawFaces(Face[] faces, PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay) {
        for (Face quad : faces) {
            for (Vertex vertex : quad.vertices) {
                buffer.addVertex(pose, vertex.x, vertex.y, vertex.z).setColor(-1)
                        .setUv(vertex.u, vertex.v).setOverlay(overlay).setLight(light)
                        .setNormal(pose, quad.normal.getStepX(), quad.normal.getStepY(), quad.normal.getStepZ());
            }
        }
    }

    private static boolean applyMotion(PoseStack pose, Group group, int phase, int result, int pocket,
                                       int aux, float progress, float settle, float eased) {
        switch (group.mode) {
            case COVERED -> throw new IllegalStateException("Stationary group in motion pass");
            case RELIEF -> {
                if (phase == 3 && result >= 1 && result <= 4) {
                    applyTrack(pose, group.keys, eased, true);
                }
            }
            case REEL -> applyTrack(pose, group.keys, phase == 1 ? progress : phase == 2 ? 1 : 0, false);
            case LEVER -> applyTrack(pose, group.keys, phase == 1 ? progress : 0, false);
            case ROULETTE_ROTOR -> applyTrack(pose, group.keys, phase == 1 ? progress : 0, false);
            case ROULETTE_BALL -> {
                if (pocket < 0 || (phase != 1 && phase != 2)) return false;
                if (phase == 1) {
                    applyTrack(pose, group.keys, progress, false);
                } else {
                    landBall(pose, pocket, group.parameter, eased, 0);
                }
            }
            case BOULE_ROTOR -> applyTrack(pose, group.keys, phase == 3 && pocket >= 0 ? settle : 0, false);
            case BOULE_BALL -> {
                if (phase != 3 || pocket < 0) return false;
                float rotorYaw = group.drive.sampleY(settle);
                landBall(pose, pocket, group.parameter, eased, rotorYaw);
            }
            case COIN -> {
                float end = phase == 3 && (result == 0 || result == 1)
                        ? 360 + GrandVisualPose.coinYaw(result) : 90;
                rotate(pose, 0, Mth.lerp(eased, 90, end), 0);
            }
            case CAGE -> applyTrack(pose, group.keys, phase == 3 && validDice(result) ? settle : 0, false);
            case DIE -> {
                if (phase != 3 || !validDice(result)) return false;
                int face = result >> group.parameter & 15;
                applyTrack(pose, group.translation, settle, true);
                rotate(pose, eased * (360 + GrandVisualPose.diePitch(face)), eased * 360,
                        eased * (360 + GrandVisualPose.dieRoll(face)));
            }
            case POINTER -> {
                if (phase != 3 || result < LimboRound.MIN_RESULT_BASIS || result > LimboRound.MAX_TARGET_BASIS) {
                    return false;
                }
                rotate(pose, 0, 0, GrandVisualPose.limboDial(result));
            }
            case ROCKET -> {
                // V3.1 publishes live confirmed flight altitude during ACTIVE (phase 2) and
                // final confirmed altitude during SHOWING (phase 3) for both crash (aux=0) and
                // all-ejected (aux=1), while returning cleanly to the pad on lobby or cancel.
                if ((phase == 2 || phase == 3) && (aux == 0 || aux == 1)
                        && result >= 100 && result <= MAX_ALTITUDE) {
                    pose.translate(0, GrandVisualPose.altitudeTravel(result, MAX_ALTITUDE) / 16, 0);
                }
            }
        }
        return true;
    }

    private static void landBall(PoseStack pose, int pocket, int sectors, float eased, float rotorYaw) {
        float yaw = GrandVisualPose.pocketYaw(pocket, sectors);
        rotate(pose, 0, rotorYaw + eased * yaw, 0);
        pose.translate(0, -1.1F * eased / 16, 2.63F * eased / 16);
    }

    private static float fraction(float ticks, int duration) {
        return Mth.clamp(ticks / duration, 0, 1);
    }

    private static void applyTrack(PoseStack pose, Track track, float time, boolean position) {
        if (track.frames.length == 0) {
            return;
        }
        int end = track.endIndex(time);
        Keyframe a = track.frames[Math.max(0, end-1)];
        Keyframe b = track.frames[end];
        float alpha = track.fraction(time, a, b);
        float x = Mth.lerp(alpha, a.x(), b.x());
        float y = Mth.lerp(alpha, a.y(), b.y());
        float z = Mth.lerp(alpha, a.z(), b.z());
        if (position) {
            pose.translate(x/16, y/16, z/16);
        } else {
            rotate(pose, x, y, z);
        }
    }

    private static void rotate(PoseStack pose, float x, float y, float z) {
        if (y != 0) pose.mulPose(ROTATION.rotationY(y * Mth.DEG_TO_RAD));
        if (x != 0) pose.mulPose(ROTATION.rotationX(x * Mth.DEG_TO_RAD));
        if (z != 0) pose.mulPose(ROTATION.rotationZ(z * Mth.DEG_TO_RAD));
    }

    private static int[] wheelIndices(boolean american) {
        int[] indices = new int[38];
        java.util.Arrays.fill(indices, -1);
        List<Pocket> wheel = RouletteGame.wheelOrder(american);
        for (int index = 0; index < wheel.size(); index++) {
            indices[wheel.get(index).number()] = index;
        }
        return indices;
    }

    private static int pocketIndex(String key, int result, int aux) {
        if (result < 0 || result > 37) {
            return -1;
        }
        return switch (key) {
            case "european_roulette" -> EUROPEAN_POCKETS[result];
            case "american_roulette" -> AMERICAN_POCKETS[result];
            case "boule" -> aux >= 0 && aux < BouleSector.WHEEL_ORDER.size()
                    && BouleSector.WHEEL_ORDER.get(aux).number() == result ? aux : -1;
            default -> -1;
        };
    }

    private static boolean validDice(int packed) {
        return packed >= 0 && packed <= 0x666 && dieFace(packed >> 8)
                && dieFace(packed >> 4 & 15) && dieFace(packed & 15);
    }

    private static boolean dieFace(int number) {
        return number >= 1 && number <= 6;
    }

    private static Rig bake(GrandAssemblySpec spec) {
        var manager = Minecraft.getInstance().getModelManager();
        var root = spec.rootPart();
        var groups = new ArrayList<Group>();
        var resting = new ArrayList<Face>();
        var bounds = new Bounds();
        var random = RandomSource.create(42);
        var rotor = spec.motionGroups().stream().filter(g -> g.name().equals("rotor")).findFirst();
        var drive = new Track(rotor.map(GrandAssemblySpec.MotionGroupSpec::keyframes).orElse(List.of()));
        for (var source : spec.motionGroups()) {
            var mode = mode(spec.key(), source.name());
            if (mode == null) {
                continue;
            }
            Vec3 pivot = source.rotatedPivotsVoxels().get(Direction.NORTH);
            Bounds mesh = new Bounds();
            List<Face> faces = new ArrayList<>();
            for (var piece : source.pieces()) {
                bakePiece(manager, piece, piece.x()-root.x(), piece.y()-root.y(), piece.z()-root.z(),
                        random, mesh, faces);
            }
            if (!faces.isEmpty()) {
                int parameter = switch (mode) {
                    case ROULETTE_BALL -> spec.key().equals("american_roulette") ? 38 : 37;
                    case BOULE_BALL -> 9;
                    case DIE -> (3 - Character.digit(source.name().charAt(4), 10)) * 4;
                    default -> 0;
                };
                Group group = new Group(mode, parameter,
                        (float) pivot.x/16, (float) pivot.y/16, (float) pivot.z/16,
                        new Track(source.keyframes()), new Track(source.translationKeyframes()),
                        drive, faces.toArray(Face[]::new));
                if (mode == Mode.COVERED) {
                    // These authored parts start at identity and remain neutral with the V3 world tags.
                    resting.addAll(faces);
                } else {
                    groups.add(group);
                }
                addSweptBounds(group, mesh, bounds);
            }
        }
        if (groups.isEmpty() && resting.isEmpty()) {
            bounds.include(0, 0, 0);
        }
        return new Rig(resting.toArray(Face[]::new), groups.toArray(Group[]::new), orientations(bounds));
    }

    private static Mode mode(String key, String name) {
        if (name.startsWith("lid_")) return Mode.COVERED;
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
            // Public V3 does not specify individual cell reveals, bead counts or public card deal events.
            case "deal_card", "community_deal", "center_card", "range_card_1", "range_card_2",
                 "range_card_3", "andar_deal", "bahar_deal", "dealer_reveal" -> Mode.COVERED;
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
                float vx = Float.intBitsToFloat(packed[index+POSITION]) + x;
                float vy = Float.intBitsToFloat(packed[index+POSITION+1]) + y;
                float vz = Float.intBitsToFloat(packed[index+POSITION+2]) + z;
                vertices[i] = new Vertex(vx, vy, vz, Float.intBitsToFloat(packed[index+UV]),
                        Float.intBitsToFloat(packed[index+UV+1]));
                bounds.include(vx, vy, vz);
            }
            faces.add(new Face(vertices, quad.getDirection()));
        }
    }

    private static void addSweptBounds(Group group, Bounds mesh, Bounds out) {
        float px = group.pivotX;
        float py = group.pivotY;
        float pz = group.pivotZ;
        float x = Math.max(Math.abs(mesh.x0-px), Math.abs(mesh.x1-px));
        float y = Math.max(Math.abs(mesh.y0-py), Math.abs(mesh.y1-py));
        float z = Math.max(Math.abs(mesh.z0-pz), Math.abs(mesh.z1-pz));
        switch (group.mode) {
            case COIN, ROULETTE_BALL, ROULETTE_ROTOR, BOULE_ROTOR, BOULE_BALL -> {
                float radius = Mth.sqrt(x*x+z*z);
                float drop = group.mode == Mode.ROULETTE_BALL || group.mode == Mode.BOULE_BALL ? 1.1F/16 : 0;
                out.include(px-radius, mesh.y0-drop, pz-radius);
                out.include(px+radius, mesh.y1, pz+radius);
            }
            case REEL, LEVER, CAGE -> {
                float radius = Mth.sqrt(y*y+z*z);
                out.include(mesh.x0, py-radius, pz-radius);
                out.include(mesh.x1, py+radius, pz+radius);
            }
            case POINTER -> {
                float radius = Mth.sqrt(x*x+y*y);
                out.include(px-radius, py-radius, mesh.z0);
                out.include(px+radius, py+radius, mesh.z1);
            }
            case DIE -> {
                float radius = Mth.sqrt(x*x+y*y+z*z);
                out.include(px-radius, py-radius, pz-radius);
                for (Keyframe frame : group.translation.frames) {
                    out.include(px+radius, py+radius+frame.y()/16, pz+radius);
                }
            }
            case RELIEF, ROCKET -> {
                for (Keyframe frame : group.keys.frames) {
                    out.include(mesh.x0, mesh.y0+frame.y()/16, mesh.z0);
                    out.include(mesh.x1, mesh.y1+frame.y()/16, mesh.z1);
                }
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
            Quaternionf rotation = Axis.YP.rotationDegrees(180 - facing.toYRot());
            Bounds turned = new Bounds();
            for (float x : new float[]{bounds.x0, bounds.x1}) {
                for (float z : new float[]{bounds.z0, bounds.z1}) {
                    var corner = rotation.transform(x-.5F, 0.0F, z-.5F, new org.joml.Vector3f());
                    turned.include(corner.x+.5F, bounds.y0, corner.z+.5F);
                    turned.include(corner.x+.5F, bounds.y1, corner.z+.5F);
                }
            }
            orientations.put(facing, new Orientation(rotation,
                    new AABB(turned.x0, turned.y0, turned.z0, turned.x1, turned.y1, turned.z1).inflate(.015625)));
        }
        return orientations;
    }

    static boolean visible(BlockEntity entity, Vec3 camera, int distance) {
        if (!(entity.getBlockState().getBlock() instanceof AbstractGrandMultiblock block)) {
            return false;
        }
        Rig rig = RIGS.computeIfAbsent(block.spec(), GrandAssemblyRenderer::bake);
        if (rig.groups.length == 0 && rig.resting.length == 0) {
            return false;
        }
        Direction facing = entity.getBlockState().getValue(AbstractGrandMultiblock.FACING);
        BlockPos pos = entity.getBlockPos();
        AABB box = rig.orientations.get(facing).bounds.move(pos.getX(), pos.getY(), pos.getZ());
        return box.distanceToSqr(camera) <= distance * distance && CasinoRenderers.visible(box);
    }

    @Override
    public boolean shouldRender(MinigameBlockEntity entity, Vec3 camera) {
        return visible(entity, camera, getViewDistance());
    }

    @Override
    public boolean shouldRenderOffScreen(MinigameBlockEntity entity) {
        // The moving mesh can cross chunk boundaries, so vanilla must consider it beyond the root chunk.
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    private enum Mode {
        COVERED, RELIEF, REEL, LEVER, ROULETTE_ROTOR, ROULETTE_BALL, BOULE_ROTOR, BOULE_BALL,
        COIN, CAGE, DIE, POINTER, ROCKET
    }

    private record Rig(Face[] resting, Group[] groups, Map<Direction, Orientation> orientations) {}
    private record Orientation(Quaternionf rotation, AABB bounds) {}
    private record Group(Mode mode, int parameter, float pivotX, float pivotY, float pivotZ,
                         Track keys, Track translation, Track drive, Face[] faces) {}
    private record Face(Vertex[] vertices, Direction normal) {}
    private record Vertex(float x, float y, float z, float u, float v) {}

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
            return frames.length-1;
        }

        float fraction(float time, Keyframe a, Keyframe b) {
            return a == b ? 0 : Mth.clamp((time-a.time()) / (b.time()-a.time()), 0, 1);
        }

        float sampleY(float time) {
            if (frames.length == 0) return 0;
            int end = endIndex(time);
            Keyframe a = frames[Math.max(0, end-1)];
            Keyframe b = frames[end];
            return Mth.lerp(fraction(time, a, b), a.y(), b.y());
        }
    }
}
