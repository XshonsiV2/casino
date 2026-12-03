package com.xshonsi.cobbleroyale.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.GrandMinigameBlock;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.grand.AbstractGrandMultiblock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandClassicGameBlock;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Manifest-driven 3D BlockEntityRenderer for all 58 Codex motion groups across the 17 Grand V3 games
 * (12 V3 MinigameBlockEntity assemblies + 5 Grand Classic CasinoBlockEntity assemblies).
 * Pre-registers all 174 motion piece models via {@link ModelLoadingPlugin} and animates around exact
 * manifest rotated pivots using server-synced visualPhase/visualTicks/visualDuration/visualResult.
 */
public final class GrandAssemblyRenderer implements BlockEntityRenderer<MinigameBlockEntity> {
    public GrandAssemblyRenderer(BlockEntityRendererProvider.Context context) {}

    /** Registers all 174 motion piece models from the 31 Codex manifests so Minecraft bakes them once. */
    public static void registerModels(ModelLoadingPlugin.Context pluginContext) {
        for (GrandAssemblySpec spec : GrandAssemblyCatalog.all()) {
            for (GrandAssemblySpec.MotionGroupSpec group : spec.motionGroups()) {
                for (GrandAssemblySpec.MotionPiece piece : group.pieces()) {
                    pluginContext.addModels(piece.model());
                }
            }
        }
    }

    @Override
    public void render(MinigameBlockEntity entity, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        if (!(entity.getBlockState().getBlock() instanceof GrandMinigameBlock block)) {
            return;
        }
        Direction facing = entity.getBlockState().getValue(AbstractGrandMultiblock.FACING);
        renderAssembly(block.spec(), entity.getBlockPos(), facing,
                entity.visualPhase(), entity.visualTicks() + partialTick, entity.visualDuration(),
                entity.visualResult(), entity.visualAux(), pose, buffers, light, overlay);
    }

    /** Shared entry point used by {@link CasinoTableRenderer} for the 5 Grand Classic V3 assemblies. */
    public static void renderClassic(CasinoBlockEntity entity, float partialTick, PoseStack pose,
                                     MultiBufferSource buffers, int light, int overlay) {
        if (!(entity.getBlockState().getBlock() instanceof GrandClassicGameBlock block)) {
            return;
        }
        Direction facing = entity.getBlockState().getValue(AbstractGrandMultiblock.FACING);
        renderAssembly(block.spec(), entity.getBlockPos(), facing,
                entity.visualPhase(), entity.visualTicks() + partialTick, entity.visualDuration(),
                entity.visualResult(), 0, pose, buffers, light, overlay);
    }

    private static void renderAssembly(
            GrandAssemblySpec spec,
            BlockPos rootPos,
            Direction facing,
            int visualPhase,
            float visualTicks,
            int visualDuration,
            int visualResult,
            int visualAux,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay
    ) {
        if (spec.motionGroups().isEmpty()) {
            return;
        }
        AABB cullBox = new AABB(rootPos).inflate(spec.width(), spec.height(), spec.depth());
        if (!CasinoRenderers.visible(cullBox)) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ModelBlockRenderer blockRenderer = mc.getBlockRenderer().getModelRenderer();
        var buffer = buffers.getBuffer(RenderType.cutout());
        float duration = visualDuration > 0 ? visualDuration : 60.0F;
        float progress = visualPhase == 0 ? 0.0F : Mth.clamp(visualTicks / duration, 0.0F, 1.0F);
        float yRotDeg = switch (facing) {
            case EAST -> -90.0F;
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            default -> 0.0F;
        };

        int rootX = spec.rootPart().x();
        int rootY = spec.rootPart().y();
        int rootZ = spec.rootPart().z();

        for (GrandAssemblySpec.MotionGroupSpec group : spec.motionGroups()) {
            float t = evaluateGroupTime(spec.key(), group.name(), visualPhase, progress, visualResult, visualAux);
            Vec3 pivotVoxels = group.rotatedPivotsVoxels().getOrDefault(facing, Vec3.ZERO);
            float px = (float) (pivotVoxels.x / 16.0);
            float py = (float) (pivotVoxels.y / 16.0);
            float pz = (float) (pivotVoxels.z / 16.0);

            float[] rot = sampleKeyframes(group.keyframes(), t);
            float[] trans = group.translationKeyframes().isEmpty()
                    ? new float[]{0, 0, 0} : sampleKeyframes(group.translationKeyframes(), t);

            pose.pushPose();
            pose.translate(px, py, pz);
            if ("position".equals(group.channel())) {
                pose.translate(rot[0] / 16.0F, rot[1] / 16.0F, rot[2] / 16.0F);
            } else {
                if (trans[0] != 0 || trans[1] != 0 || trans[2] != 0) {
                    pose.translate(trans[0] / 16.0F, trans[1] / 16.0F, trans[2] / 16.0F);
                }
                if (rot[1] != 0) pose.mulPose(Axis.YP.rotationDegrees(rot[1]));
                if (rot[0] != 0) pose.mulPose(Axis.XP.rotationDegrees(rot[0]));
                if (rot[2] != 0) pose.mulPose(Axis.ZP.rotationDegrees(rot[2]));
            }
            pose.translate(-px, -py, -pz);

            // Rotate assembly pieces cleanly around root block center (0.5, 0, 0.5) matching blockstate y-rotation
            pose.translate(0.5, 0.0, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(yRotDeg));
            pose.translate(-0.5, 0.0, -0.5);

            for (GrandAssemblySpec.MotionPiece piece : group.pieces()) {
                BakedModel baked = mc.getModelManager().getModel(piece.model());
                if (baked == null) {
                    continue;
                }
                pose.pushPose();
                pose.translate(piece.x() - rootX, piece.y() - rootY, piece.z() - rootZ);
                blockRenderer.renderModel(pose.last(), buffer, null, baked, 1.0F, 1.0F, 1.0F, light, overlay);
                pose.popPose();
            }
            pose.popPose();
        }
    }

    private static float evaluateGroupTime(String key, String bone, int phase, float progress,
                                           int visualResult, int visualAux) {
        if (phase == 0) {
            return 0.0F;
        }
        if ("mines".equals(key) && bone.startsWith("lid_")) {
            // Only animate lids corresponding to revealed safe tiles (never leak unrevealed mines)
            return phase == 3 ? 1.0F : 0.0F;
        }
        if ("coin_flip".equals(key) && phase == 3) {
            return visualResult == 1 ? 0.5F : 1.0F;
        }
        if (phase == 3) {
            return 1.0F;
        }
        return progress;
    }

    private static float[] sampleKeyframes(List<GrandAssemblySpec.Keyframe> frames, float t) {
        if (frames.isEmpty()) {
            return new float[]{0, 0, 0};
        }
        if (t <= frames.getFirst().time() || frames.size() == 1) {
            GrandAssemblySpec.Keyframe f = frames.getFirst();
            return new float[]{f.x(), f.y(), f.z()};
        }
        GrandAssemblySpec.Keyframe last = frames.getLast();
        if (t >= last.time()) {
            return new float[]{last.x(), last.y(), last.z()};
        }
        for (int i = 0; i < frames.size() - 1; i++) {
            GrandAssemblySpec.Keyframe a = frames.get(i);
            GrandAssemblySpec.Keyframe b = frames.get(i + 1);
            if (t >= a.time() && t <= b.time()) {
                float span = Math.max(1e-5F, b.time() - a.time());
                float alpha = (t - a.time()) / span;
                return new float[]{
                        Mth.lerp(alpha, a.x(), b.x()),
                        Mth.lerp(alpha, a.y(), b.y()),
                        Mth.lerp(alpha, a.z(), b.z())
                };
            }
        }
        return new float[]{last.x(), last.y(), last.z()};
    }

    @Override
    public boolean shouldRenderOffScreen(MinigameBlockEntity entity) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
