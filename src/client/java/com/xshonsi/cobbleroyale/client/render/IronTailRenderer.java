package com.xshonsi.cobbleroyale.client.render;

import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.RenderContext;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.VaryingModelRepository;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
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

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Poses the installed Cobblemon rig only while drawing the Palace display. */
final class IronTailRenderer implements BlockEntityRenderer<IronTailDisplay.DisplayEntity> {
    private static final ResourceLocation PIKACHU = ResourceLocation.fromNamespaceAndPath("cobblemon", "pikachu");
    private static final Set<String> ORIGINAL_CAP = Set.of("cosmetic_item-rage_candy_bar", "male");
    private static final ResourceLocation METAL = CobbleRoyale.id("textures/block/iron_tail_metal.png");
    private static final ResourceLocation LIGHT = CobbleRoyale.id("textures/block/iron_tail_arc.png");
    private static final ResourceLocation STITCH = CobbleRoyale.id("textures/block/iron_tail_stitch.png");
    private static final int WHITE = 0xFFFFFFFF;
    private static final PoseArt ART = PoseArt.load();
    private static final List<String> EXPRESSION_PARTS = List.of(
            "mouth_closed", "mouth_open", "mouth_open1", "tongue1", "mouth_open2", "tongue2", "acting_teeth"
    );

    private record Joint(String name, float x, float y, float z) {}

    private record PoseArt(float scale, float haloWidth, float coreWidth, List<Joint> joints, List<float[][]> arcs) {
        private static PoseArt load() {
            var resource = IronTailRenderer.class.getResourceAsStream("/assets/cobbleroyale/iron_tail/art.json");
            if (resource == null) {
                throw new IllegalStateException("Missing Iron Tail sculpture art");
            }
            try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
                var doc = JsonParser.parseReader(reader).getAsJsonObject();
                var joints = new ArrayList<Joint>();
                for (var item : doc.getAsJsonArray("joints")) {
                    var tuple = item.getAsJsonArray();
                    joints.add(new Joint(tuple.get(0).getAsString(), tuple.get(1).getAsFloat(),
                            tuple.get(2).getAsFloat(), tuple.get(3).getAsFloat()));
                }
                var arcs = new ArrayList<float[][]>();
                for (var item : doc.getAsJsonArray("arcs")) {
                    JsonArray points = item.getAsJsonArray();
                    float[][] arc = new float[points.size()][3];
                    for (int i = 0; i < points.size(); i++) {
                        for (int axis = 0; axis < 3; axis++) {
                            arc[i][axis] = points.get(i).getAsJsonArray().get(axis).getAsFloat();
                        }
                    }
                    arcs.add(arc);
                }
                return new PoseArt(doc.get("scale").getAsFloat(), doc.get("halo_width").getAsFloat(),
                        doc.get("core_width").getAsFloat(), List.copyOf(joints), List.copyOf(arcs));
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
        var visibility = new boolean[EXPRESSION_PARTS.size()];
        for (int i = 0; i < EXPRESSION_PARTS.size(); i++) {
            visibility[i] = model.getPart(EXPRESSION_PARTS.get(i)).visible;
        }
        boolean tailVisible = tail.visible;
        stack.pushPose();
        try {
            model.setDefault();
            model.setContext(context);
            poseIronTail(model);
            stack.translate(0.5, 0, 0.5);
            stack.mulPose(Axis.YP.rotationDegrees(-facing.getOpposite().toYRot() - 14));
            float scale = ART.scale();
            stack.translate(3 * scale / 16, 0, 1.5 * scale / 16);
            stack.scale(scale, -scale, scale);

            tail.visible = false;
            model.setLayerContext(buffers, state, repository.getLayers(PIKACHU, state));
            var body = buffers.getBuffer(RenderType.entityCutoutNoCull(repository.getTexture(PIKACHU, state)));
            int displayLight = LightTexture.pack(Math.max(LightTexture.block(light), 11), LightTexture.sky(light));
            model.render(context, stack, body, displayLight, overlay, WHITE);
            model.resetLayerContext();
            model.render(context, stack, buffers.getBuffer(RenderType.entityDecal(STITCH)), displayLight, overlay, WHITE);

            ModelPart root = model.getRelevantPartsByName().get("pikachu");
            if (root != null) {
                translate(root, stack);
            }
            translate(model.getPart("body"), stack);
            translate(model.getPart("torso"), stack);
            tail.visible = true;
            tail.render(stack, buffers.getBuffer(RenderType.entityCutoutNoCull(METAL)),
                    displayLight, overlay, WHITE);
            translate(tail, stack);
            translate(model.getPart("tail2"), stack);
            translate(model.getPart("tail3"), stack);
            float tick = (display.getLevel().getGameTime() % 1200L) + partialTick;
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
            for (int i = 0; i < EXPRESSION_PARTS.size(); i++) {
                model.getPart(EXPRESSION_PARTS.get(i)).visible = visibility[i];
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
        ModelPart tail = model.getPart("tail");
        tail.xScale *= 1.14f;
        tail.yScale *= 1.14f;
        tail.zScale *= 1.14f;
        ModelPart smile = model.getPart("mouth_open");
        smile.visible = true;
        smile.z -= 0.54f;
        smile.xScale *= 1.20f;
        smile.yScale *= 1.26f;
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
        quad(pose, buffer, a, b, width, 0, color, overlay);
        quad(pose, buffer, a, b, 0, width, color, overlay);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, float[] a, float[] b,
                             float x, float y, int color, int overlay) {
        point(pose, buffer, a, x, y, 0, 0, color, overlay);
        point(pose, buffer, b, x, y, 1, 0, color, overlay);
        point(pose, buffer, b, -x, -y, 1, 1, color, overlay);
        point(pose, buffer, a, -x, -y, 0, 1, color, overlay);
    }

    private static void point(PoseStack.Pose pose, VertexConsumer buffer, float[] p, float x, float y,
                              float u, float v, int color, int overlay) {
        buffer.addVertex(pose, p[0] + x, p[1] + y, p[2]).setColor(color).setUv(u, v)
                .setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
