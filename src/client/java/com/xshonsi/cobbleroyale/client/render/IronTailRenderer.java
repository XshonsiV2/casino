package com.xshonsi.cobbleroyale.client.render;

import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.RenderContext;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.VaryingModelRepository;
import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.mc.block.IronTailDisplay;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/** Poses the installed Cobblemon rig only while drawing the Palace display. */
final class IronTailRenderer implements BlockEntityRenderer<IronTailDisplay.DisplayEntity> {
    private static final ResourceLocation PIKACHU = ResourceLocation.fromNamespaceAndPath("cobblemon", "pikachu");
    private static final Set<String> ORIGINAL_CAP = Set.of("cosmetic_item-rage_candy_bar", "male");
    private static final ResourceLocation METAL = CobbleRoyale.id("textures/block/iron_tail_metal.png");
    private static final ResourceLocation LIGHT = CobbleRoyale.id("textures/block/iron_tail_arc.png");
    private static final ResourceLocation HALO = CobbleRoyale.id("textures/block/iron_tail_halo.png");
    private static final ResourceLocation STITCH = CobbleRoyale.id("textures/block/iron_tail_stitch.png");
    private static final int WHITE = 0xFFFFFFFF;
    private static final PoseArt ART = PoseArt.load();
    private static final List<Vector3f> FACET_NORMALS = java.util.Arrays.stream(ART.facets())
            .map(IronTailRenderer::facetNormal).toList();
    private static final List<String> VISIBILITY_PARTS = List.of(
            "mouth_closed", "mouth_open", "mouth_open1", "tongue1", "mouth_open2", "tongue2", "acting_teeth", "ears"
    );

    private record Joint(String name, float x, float y, float z) {}

    private record PoseArt(float scale, float haloWidth, float coreWidth, List<Joint> joints, List<float[][]> arcs,
                           float[][] vertices, int[][] facets, List<float[][]> aura) {
        private static PoseArt load() {
            var resource = IronTailRenderer.class.getResourceAsStream("/assets/cobbleroyale/iron_tail/art.json");
            if (resource == null) {
                throw new IllegalStateException("Missing Iron Tail sculpture art");
            }
            try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
                return new Gson().fromJson(reader, PoseArt.class);
            } catch (IOException error) {
                throw new IllegalStateException("Unable to read Iron Tail sculpture art", error);
            }
        }
    }

    private final FloatingState state = new FloatingState();
    private final RenderContext context = new RenderContext();

    IronTailRenderer(BlockEntityRendererProvider.Context ignored) {
        state.setCurrentAspects(ORIGINAL_CAP);
        context.put(RenderContext.Companion.getRENDER_STATE(), RenderContext.RenderState.WORLD);
        context.put(RenderContext.Companion.getSPECIES(), PIKACHU);
        context.put(RenderContext.Companion.getASPECTS(), ORIGINAL_CAP);
        context.put(RenderContext.Companion.getPOSABLE_STATE(), state);
    }

    @Override
    public boolean shouldRenderOffScreen(IronTailDisplay.DisplayEntity display) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public void render(IronTailDisplay.DisplayEntity display, float partialTick, PoseStack stack,
                       MultiBufferSource buffers, int light, int overlay) {
        if (display.getLevel() == null) {
            return;
        }
        var repository = VaryingModelRepository.INSTANCE;
        PosableModel model = repository.getPoser(PIKACHU, state);
        if (!model.getRelevantPartsByName().containsKey("tail3")) {
            return;
        }
        var facing = display.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        var tail = model.getPart("tail");
        // Cobblemon shares the model with live Pokémon and item previews.
        var previousContext = model.context;
        var visibility = new boolean[VISIBILITY_PARTS.size()];
        for (int i = 0; i < VISIBILITY_PARTS.size(); i++) {
            visibility[i] = model.getPart(VISIBILITY_PARTS.get(i)).visible;
        }
        boolean tailVisible = tail.visible;
        stack.pushPose();
        try {
            model.setDefault();
            model.setContext(context);
            poseIronTail(model);
            stack.translate(0.5, 0, 0.5);
            stack.mulPose(Axis.YP.rotationDegrees(-facing.getOpposite().toYRot() - 8));
            float scale = ART.scale();
            stack.translate(-3 * scale / 16, 0, 1.5 * scale / 16);
            stack.scale(-scale, -scale, scale);

            tail.visible = false;
            model.setLayerContext(buffers, state, repository.getLayers(PIKACHU, state));
            var body = buffers.getBuffer(RenderType.entityCutoutNoCull(repository.getTexture(PIKACHU, state)));
            int displayLight = LightTexture.pack(Math.max(LightTexture.block(light), 11), LightTexture.sky(light));
            model.render(context, stack, body, displayLight, overlay, WHITE);
            model.resetLayerContext();
            model.render(context, stack, buffers.getBuffer(RenderType.entityDecal(STITCH)), displayLight, overlay, WHITE);

            float tick = (display.getLevel().getGameTime() % 1200L) + partialTick;
            drawAura(stack.last(), buffers, tick, overlay);

            ModelPart root = model.getRelevantPartsByName().get("pikachu");
            if (root != null) {
                translate(root, stack);
            }
            translate(model.getPart("body"), stack);
            translate(model.getPart("torso"), stack);
            translate(tail, stack);
            drawBlade(stack.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(METAL)), displayLight, overlay);
            var halo = buffers.getBuffer(RenderType.entityTranslucentEmissive(LIGHT));
            int offset = 0;
            for (float[][] arc : ART.arcs()) {
                drawArc(stack.last(), halo, arc, tick + offset, overlay, false);
                offset += 9;
            }
            var core = buffers.getBuffer(RenderType.entityCutoutNoCull(LIGHT));
            offset = 0;
            for (float[][] arc : ART.arcs()) {
                drawArc(stack.last(), core, arc, tick + offset, overlay, true);
                offset += 9;
            }
        } finally {
            model.resetLayerContext();
            model.setDefault();
            tail.visible = tailVisible;
            for (int i = 0; i < VISIBILITY_PARTS.size(); i++) {
                model.getPart(VISIBILITY_PARTS.get(i)).visible = visibility[i];
            }
            model.context = previousContext;
            stack.popPose();
        }
    }

    private static void poseIronTail(PosableModel model) {
        for (Joint joint : ART.joints()) {
            turn(model, joint.name(), joint.x(), joint.y(), joint.z());
        }
        model.getPart("mouth_closed").visible = false;
        model.getPart("ears").visible = false;
        ModelPart cap = model.getPart("cap");
        cap.xScale *= 1.09f;
        cap.zScale *= 1.05f;
        ModelPart head = model.getPart("head_angle");
        head.xScale *= 1.13f;
        head.zScale *= 1.06f;
        ModelPart torso = model.getPart("torso");
        torso.xScale *= 1.09f;
        torso.zScale *= 1.06f;
        ModelPart lifted = model.getPart("leg_left");
        lifted.z -= 1.6f;
        lifted.y -= 0.8f;
        ModelPart foot = model.getPart("foot_right");
        foot.xScale *= 1.2f;
        foot.zScale *= 1.18f;
        ModelPart smile = model.getPart("mouth_open");
        smile.visible = true;
        smile.z -= 0.54f;
        smile.xScale *= 1.09f;
        smile.yScale *= 0.89f;
        model.getPart("mouth_open1").visible = true;
        model.getPart("tongue1").visible = true;
        model.getPart("mouth_open2").visible = false;
        model.getPart("tongue2").visible = false;
        model.getPart("acting_teeth").visible = false;
    }

    private static void turn(PosableModel model, String part, float x, float y, float z) {
        ModelPart bone = model.getPart(part);
        bone.xRot += (float) Math.toRadians(x);
        bone.yRot += (float) Math.toRadians(y);
        bone.zRot += (float) Math.toRadians(z);
    }

    private static void translate(ModelPart part, PoseStack pose) {
        part.translateAndRotate(pose);
    }

    private static Vector3f facetNormal(int[] facet) {
        float[] a = ART.vertices()[facet[0]];
        float[] b = ART.vertices()[facet[1]];
        float[] c = ART.vertices()[facet[2]];
        return new Vector3f(b[0] - a[0], b[1] - a[1], b[2] - a[2])
                .cross(c[0] - a[0], c[1] - a[1], c[2] - a[2]).normalize();
    }

    private static void drawBlade(PoseStack.Pose pose, VertexConsumer sink, int light, int overlay) {
        for (int face = 0; face < ART.facets().length; face++) {
            int[] facet = ART.facets()[face];
            Vector3f normal = FACET_NORMALS.get(face);
            for (int i = 0; i < 4; i++) {
                float[] v = ART.vertices()[facet[i]];
                sink.addVertex(pose, v[0], v[1], v[2]).setColor(0xFF000000 | facet[4])
                        .setUv(i == 1 || i == 2 ? 1 : 0, i >= 2 ? 1 : 0).setOverlay(overlay)
                        .setLight(light).setNormal(pose, normal.x, normal.y, normal.z);
            }
        }
    }

    private static void drawAura(PoseStack.Pose pose, MultiBufferSource buffers, float tick, int overlay) {
        drawAuraPass(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(HALO)), tick, overlay, true);
        drawAuraPass(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(LIGHT)), tick, overlay, false);
    }

    private static void drawAuraPass(PoseStack.Pose pose, VertexConsumer buffer, float tick, int overlay, boolean halo) {
        for (int i = 0; i < ART.aura().size(); i++) {
            float[][] arc = ART.aura().get(i);
            for (int j = 1; j < arc.length; j++) {
                float phase = tick * ((float) Math.PI / 30) + i * 1.9f - j * 0.28f;
                float pulse = 0.5f + 0.5f * (float) Math.sin(phase);
                float taper = j == 1 || j == arc.length - 1 ? 0.72f : 1.0f;
                float width = taper * (halo ? 0.090f : 0.020f + 0.009f * pulse);
                int alpha = halo ? (int) (105 + 100 * pulse) : 255;
                int color = halo ? 0xFFAD10 : pulse > 0.72f ? 0xFFF3A0 : 0xFFE02A;
                strip(pose, buffer, arc[j - 1], arc[j], width, color, alpha, overlay);
            }
        }
    }

    private static void drawArc(PoseStack.Pose pose, VertexConsumer buffer, float[][] points, float time,
                                int overlay, boolean core) {
        float width = core ? ART.coreWidth() : ART.haloWidth();
        for (int i = 1; i < points.length; i++) {
            float pulse = 0.65f + 0.35f * (float) Math.sin(time * 0.21 + i * 1.25);
            float[] a = points[i - 1];
            float[] b = points[i];
            int alpha = core ? 255 : (int) (203 * pulse);
            int rgb = core && pulse >= 0.58f ? 0xFFFFEF : 0xFFD95C;
            strip(pose, buffer, a, b, width, rgb, alpha, overlay);
        }
    }

    private static void strip(PoseStack.Pose pose, VertexConsumer buffer, float[] a, float[] b,
                              float width, int rgb, int alpha, int overlay) {
        int color = alpha << 24 | rgb;
        Vector3f direction = new Vector3f(b[0] - a[0], b[1] - a[1], b[2] - a[2]).normalize();
        Vector3f side = new Vector3f(direction.y, -direction.x, 0);
        if (side.lengthSquared() < 0.001f) {
            side.set(1, 0, 0);
        }
        side.normalize();
        Vector3f up = direction.cross(side, new Vector3f()).mul(width);
        quad(pose, buffer, a, b, side.mul(width), color, overlay);
        quad(pose, buffer, a, b, up, color, overlay);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, float[] a, float[] b,
                             Vector3f offset, int color, int overlay) {
        point(pose, buffer, a, offset, 1, 0, 0, color, overlay);
        point(pose, buffer, b, offset, 1, 1, 0, color, overlay);
        point(pose, buffer, b, offset, -1, 1, 1, color, overlay);
        point(pose, buffer, a, offset, -1, 0, 1, color, overlay);
    }

    private static void point(PoseStack.Pose pose, VertexConsumer buffer, float[] p, Vector3f offset, float side,
                              float u, float v, int color, int overlay) {
        buffer.addVertex(pose, p[0] + side * offset.x, p[1] + side * offset.y, p[2] + side * offset.z).setColor(color).setUv(u, v)
                .setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
