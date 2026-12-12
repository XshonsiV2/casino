package com.xshonsi.cobbleroyale.client.screen.merchant;

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.pokemon.Species;
import com.mojang.math.Axis;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.merchant.CapsuleOpeningPayload;
import com.xshonsi.cobbleroyale.merchant.CapsulePresentation;
import com.xshonsi.cobbleroyale.merchant.MerchantRegistry;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

import java.util.Set;

/** A bounded client-side reveal. It does not spawn entities or hold a real reward ItemStack. */
final class CapsuleOpeningOverlay {
    private static final int OPEN_AT = 6;
    private static final int REVEAL_AT = 16;
    private static final int END = 43;
    private static final int BASE_MODEL = 6101;
    private static final int LID_MODEL = 6102;

    private final MerchantPokemonPortrait portrait = new MerchantPokemonPortrait();
    private Opening current;
    private int age;
    private boolean portraitUnavailable;

    private record Opening(CapsulePresentation tier, ItemStack closed, ItemStack base, ItemStack lid,
                           Species species, Set<String> aspects) {}

    static void register() {
        var overlay = new CapsuleOpeningOverlay();
        ClientPlayNetworking.registerGlobalReceiver(CapsuleOpeningPayload.TYPE, (payload, context) -> overlay.start(payload));
        ClientTickEvents.END_CLIENT_TICK.register(client -> overlay.tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> overlay.current = null);
        HudRenderCallback.EVENT.register((gui, delta) ->
                overlay.render(gui, delta.getGameTimeDeltaPartialTick(false)));
    }

    private void start(CapsuleOpeningPayload payload) {
        var item = MerchantRegistry.capsuleItem(payload.tier().poolId());
        if (item == null) {
            return;
        }
        Species species = PokemonSpecies.getByIdentifier(payload.speciesId());

        ItemStack closed = new ItemStack(item);
        ItemStack base = closed.copy();
        ItemStack lid = closed.copy();
        base.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(BASE_MODEL));
        lid.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(LID_MODEL));
        portrait.resetView();
        current = new Opening(payload.tier(), closed, base, lid, species, Set.copyOf(payload.aspects()));
        portraitUnavailable = false;
        age = 0;
    }

    private void tick() {
        if (current == null) {
            return;
        }
        if (++age >= END || Minecraft.getInstance().level == null) {
            current = null;
            return;
        }
        portrait.tick();
    }

    private void render(GuiGraphics gui, float partial) {
        Opening opening = current;
        if (opening == null) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        boolean reduced = client.options.screenEffectScale().get() <= 0.0;
        float time = age + partial;
        float opacity = Math.min(1f, time / 4f) * Math.min(1f, (END - time) / 9f);
        int cx = gui.guiWidth() / 2;
        int cy = gui.guiHeight() / 2 - 5;
        int width = Math.min(134, gui.guiWidth() - 12);
        int halfWidth = width / 2;
        int halfHeight = 49;
        int alpha = Math.clamp((int) (210 * opacity), 0, 210) << 24;
        int border = alpha | opening.tier().color();
        gui.fill(cx-halfWidth, cy-halfHeight, cx+halfWidth, cy+halfHeight, border);
        gui.fillGradient(cx-halfWidth+1, cy-halfHeight+1, cx+halfWidth-1, cy+halfHeight-1,
                alpha | 0x20162d, alpha | 0x100d1d);
        gui.fill(cx-halfWidth+13, cy+halfHeight-6, cx+halfWidth-13, cy+halfHeight-5, border);
        gui.fill(cx-21, cy+halfHeight-11, cx+21, cy+halfHeight-9, alpha | 0x514765);

        if (time < OPEN_AT) {
            float scale = reduced ? 2.5f : 2.5f + .2f * Mth.sin(time * .65f);
            renderPart(gui, opening.closed(), cx, cy, scale, 0.0f);
            return;
        }

        float motion = Mth.clamp((time - OPEN_AT) / (REVEAL_AT - OPEN_AT), 0f, 1f);
        motion = reduced ? 1.0f : 1.0f - (1.0f-motion)*(1.0f-motion);
        if (time < REVEAL_AT || opening.species() == null || portraitUnavailable) {
            renderPart(gui, opening.base(), cx, cy + motion * 17, 2.7f, -motion * 6);
            renderPart(gui, opening.lid(), cx, cy - motion * 24, 2.7f, motion * 17);
            return;
        }

        int top = cy - halfHeight + 3;
        int bottom = cy + halfHeight - 14;
        try {
            portrait.draw(gui, opening.species(), opening.aspects(), cx-halfWidth+8, top, cx+halfWidth-8, bottom,
                    partial, reduced);
        } catch (RuntimeException exception) {
            portraitUnavailable = true;
            CobbleRoyale.LOGGER.debug("Capsule portrait unavailable for {}", opening.species().getResourceIdentifier(), exception);
        }
        if (!reduced && time < REVEAL_AT + 8) {
            float radius = 16f + (time - REVEAL_AT) * 3.4f;
            int spark = (Math.max(0, (int) (170 * (1f - (time - REVEAL_AT) / 8f))) << 24) | opening.tier().color();
            for (int i = 0; i < 8; i++) {
                float angle = i * Mth.PI / 4;
                int x = cx + (int) (Mth.cos(angle) * radius);
                int y = cy + (int) (Mth.sin(angle) * radius * .65f);
                gui.fill(x, y, x+2, y+2, spark);
            }
        }
    }

    private static void renderPart(GuiGraphics gui, ItemStack item, float x, float y, float size, float rotation) {
        var pose = gui.pose();
        pose.pushPose();
        try {
            pose.translate(x, y, 120);
            pose.mulPose(Axis.ZP.rotationDegrees(rotation));
            pose.scale(size, size, 1.0f);
            gui.renderFakeItem(item, -8, -8);
        } finally {
            pose.popPose();
        }
    }
}
