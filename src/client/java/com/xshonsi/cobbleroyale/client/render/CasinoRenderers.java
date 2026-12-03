package com.xshonsi.cobbleroyale.client.render;

import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.phys.AABB;

public final class CasinoRenderers {
    private static Frustum frustum;

    private CasinoRenderers() {}

    public static void register() {
        BlockEntityRenderers.register(CasinoBlocks.TABLE_ENTITY, CasinoTableRenderer::new);
        EntityRendererRegistry.register(CasinoBlocks.SEAT_ENTITY, NoopRenderer::new);
        WorldRenderEvents.AFTER_SETUP.register(context -> frustum = context.frustum());
        WorldRenderEvents.END.register(context -> frustum = null);
    }

    static boolean visible(AABB bounds) {
        return frustum == null || frustum.isVisible(bounds);
    }
}
