package com.xshonsi.cobbleroyale.client.render;

import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlocks;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblyCatalog;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandAssemblySpec;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.phys.AABB;

public final class CasinoRenderers {
    private static Frustum frustum;

    private CasinoRenderers() {}

    public static void register() {
        BlockEntityRenderers.register(CasinoBlocks.TABLE_ENTITY, CasinoTableRenderer::new);
        BlockEntityRenderers.register(MinigameBlocks.MINIGAME_TABLE_ENTITY, GrandAssemblyRenderer::new);
        EntityRendererRegistry.register(CasinoBlocks.SEAT_ENTITY, NoopRenderer::new);
        ModelLoadingPlugin.register(GrandAssemblyRenderer::registerModels);
        GrandAssemblyRenderer.registerReload();
        for (GrandAssemblySpec spec : GrandAssemblyCatalog.all()) {
            if (spec.isCutout() && spec.isFurniture()) {
                var block = MinigameBlocks.furnitureBlock(spec.key());
                if (block != null) {
                    BlockRenderLayerMap.INSTANCE.putBlock(block, RenderType.cutout());
                }
            }
        }
        WorldRenderEvents.AFTER_SETUP.register(context -> frustum = context.frustum());
        WorldRenderEvents.END.register(context -> frustum = null);
    }

    static boolean visible(AABB bounds) {
        return frustum == null || frustum.isVisible(bounds);
    }
}
