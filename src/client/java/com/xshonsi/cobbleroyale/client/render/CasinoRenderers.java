package com.xshonsi.cobbleroyale.client.render;

import com.xshonsi.cobbleroyale.mc.block.CasinoBlocks;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;

public final class CasinoRenderers {
    private CasinoRenderers() {}

    public static void register() {
        BlockEntityRenderers.register(CasinoBlocks.TABLE_ENTITY, CasinoTableRenderer::new);
        EntityRendererRegistry.register(CasinoBlocks.SEAT_ENTITY, NoopRenderer::new);
    }
}
