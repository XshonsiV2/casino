package com.xshonsi.cobbleroyale.client.screen.merchant;

import com.cobblemon.mod.common.client.gui.PokemonGuiUtilsKt;
import com.cobblemon.mod.common.client.gui.ProfileTransformType;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.RenderContext;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.VaryingModelRepository;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.RenderablePokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Set;

/** Cobblemon profile renderer with a GUI frame fitted to the selected form's native geometry. */
final class MerchantPokemonPortrait {
    private static final float FRAME_FILL = 0.73F;
    private static final float DEFAULT_YAW = -24.0F;
    private static final float DEFAULT_PITCH = 12.0F;

    private RenderablePokemon pokemon;
    private FloatingState state;
    private Bounds bounds;
    private Bounds projected;
    private final Quaternionf camera = new Quaternionf();
    private float yaw = DEFAULT_YAW;
    private float pitch = DEFAULT_PITCH;
    private float zoom = 1.0F;
    private int ticks;

    void resetView() {
        yaw = DEFAULT_YAW;
        pitch = DEFAULT_PITCH;
        zoom = 1.0F;
        projected = null;
    }

    void tick() {
        ticks++;
        if (state != null) {
            state.updateAge(ticks);
        }
    }

    void rotate(double dx, double dy) {
        yaw = (yaw + (float) dx * 2.1F) % 360.0F;
        pitch = Math.clamp(pitch + (float) dy * 1.1F, -30.0F, 35.0F);
        projected = null;
    }

    void zoom(double wheel) {
        zoom = Math.clamp(zoom + (float) wheel * 0.09F, 0.72F, 1.22F);
    }

    void draw(GuiGraphics graphics, Species species, Set<String> aspects, int x, int y, int right, int bottom,
              float partialTick, boolean reducedMotion) {
        if (pokemon == null || !pokemon.getSpecies().equals(species) || !pokemon.getAspects().equals(aspects)) {
            pokemon = new RenderablePokemon(species, aspects, ItemStack.EMPTY);
            state = new FloatingState();
            state.setCurrentAspects(aspects);
            state.updateAge(ticks);
            bounds = geometry(species, aspects, state);
            projected = null;
        }

        // Cobblemon's Pokedex supplies pitch and yaw with zero roll. Its helper already flips the
        // depth axis for GUI rendering, so another 180-degree Z turn inverts the model.
        if (projected == null) {
            camera.rotationXYZ((float) Math.toRadians(pitch), (float) Math.toRadians(yaw), 0.0F);
            projected = bounds.project(camera);
        }
        float scale = FRAME_FILL * zoom * Math.min((right - x) / projected.width(), (bottom - y) / projected.height());
        float centerX = (x + right) * 0.5F - scale * projected.centerX();
        float centerY = (y + bottom) * 0.5F - scale * projected.centerY();
        if (reducedMotion) {
            state.updateAge(0);
        }

        graphics.enableScissor(x, y, right, bottom);
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(centerX, centerY, 200.0F - scale * (4.0F - projected.centerZ()));
            PokemonGuiUtilsKt.drawProfilePokemon(pokemon, graphics.pose(), new Quaternionf(camera), PoseType.PROFILE, state,
                    reducedMotion ? 0.0F : partialTick, scale, ProfileTransformType.NONE,
                    false, 1f, 1f, 1f, 1f, 0f, 0f, 15);
        } finally {
            graphics.pose().popPose();
            graphics.disableScissor();
        }
    }

    private static Bounds geometry(Species species, Set<String> aspects, FloatingState state) {
        var form = species.getForm(aspects);
        var repository = VaryingModelRepository.INSTANCE;
        var id = species.getResourceIdentifier();
        var model = repository.getPoser(id, state);
        var bounds = new Bounds();
        if (model != null && model.getRootPart() != null) {
            var context = new RenderContext();
            context.put(RenderContext.Companion.getSPECIES(), id);
            context.put(RenderContext.Companion.getASPECTS(), aspects);
            context.put(RenderContext.Companion.getSCALE(), form.getBaseScale());
            context.put(RenderContext.Companion.getRENDER_STATE(), RenderContext.RenderState.PROFILE);
            context.put(RenderContext.Companion.getPOSABLE_STATE(), state);
            context.put(RenderContext.Companion.getDO_QUIRKS(), false);
            model.getRootPart().render(context, new PoseStack(), bounds, 0, 0, -1);
        }
        if (!bounds.valid()) {
            float halfWidth = Math.max(0.12F, form.getHitbox().width() * 0.5F);
            float height = Math.max(0.24F, form.getHitbox().height());
            bounds.addVertex(-halfWidth, -height, -halfWidth);
            bounds.addVertex(halfWidth, 0, halfWidth);
        }
        return bounds;
    }

    /** Collects the same transformed vertices Cobblemon would submit to the renderer. */
    private static final class Bounds implements VertexConsumer {
        private float left = Float.POSITIVE_INFINITY;
        private float top = Float.POSITIVE_INFINITY;
        private float back = Float.POSITIVE_INFINITY;
        private float right = Float.NEGATIVE_INFINITY;
        private float bottom = Float.NEGATIVE_INFINITY;
        private float front = Float.NEGATIVE_INFINITY;

        boolean valid() {
            return Float.isFinite(left) && Float.isFinite(top) && Float.isFinite(back)
                    && Float.isFinite(right) && Float.isFinite(bottom) && Float.isFinite(front);
        }

        float width() { return Math.max(0.15F, right - left); }

        float height() { return Math.max(0.15F, bottom - top); }

        float centerX() { return (left + right) * 0.5F; }

        float centerY() { return (top + bottom) * 0.5F; }

        float centerZ() { return (back + front) * 0.5F; }

        Bounds project(Quaternionf camera) {
            var view = new Bounds();
            var point = new Vector3f();
            for (int corner = 0; corner < 8; corner++) {
                point.set((corner & 1) == 0 ? left : right, (corner & 2) == 0 ? top : bottom,
                        (corner & 4) == 0 ? back : front);
                camera.transform(point);
                view.addVertex(point.x, point.y, point.z);
            }
            return view;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
                return this;
            }
            left = Math.min(left, x);
            right = Math.max(right, x);
            top = Math.min(top, y);
            bottom = Math.max(bottom, y);
            back = Math.min(back, z);
            front = Math.max(front, z);
            return this;
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
