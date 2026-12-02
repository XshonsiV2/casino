package com.xshonsi.cobbleroyale.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class CasinoTableRenderer implements BlockEntityRenderer<CasinoBlockEntity> {
    private static final RenderType DETAILS = RenderType.entityCutoutNoCull(texture("casino_details"));
    private static final RenderType EUROPEAN_WHEEL = RenderType.entityCutoutNoCull(texture("european_roulette_wheel"));
    private static final RenderType AMERICAN_WHEEL = RenderType.entityCutoutNoCull(texture("american_roulette_wheel"));
    private static final int[] EUROPEAN_POCKETS = {0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11,
            30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26};
    private static final int[] AMERICAN_POCKETS = {0, 28, 9, 26, 30, 11, 7, 20, 32, 17, 5, 22, 34, 15, 3, 24, 36,
            13, 1, 37, 27, 10, 25, 29, 12, 8, 19, 31, 18, 6, 21, 33, 16, 4, 23, 35, 14, 2};
    private static final int WHITE = 0xffffffff;
    private static final int DARK = 0xff211a26;
    private static final int GOLD = 0xffc59456;
    private static final Sprite SOLID = Sprite.tile(121, 57, 127, 63);
    private static final Sprite CARD = Sprite.tile(0, 16, 12, 32);
    private static final Sprite FACE = Sprite.tile(16, 16, 32, 32);
    private static final Sprite WHEEL = new Sprite(0, 0, 1, 1);
    private static final Sprite[] SYMBOLS = new Sprite[SlotSymbol.values().length];

    static {
        for (int index = 0; index < SYMBOLS.length; index++) {
            SYMBOLS[index] = Sprite.tile(index * 8, 0, (index + 1) * 8, 8);
        }
    }

    CasinoTableRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(CasinoBlockEntity table, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        Direction facing = table.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        float ticks = table.visualTicks() + partialTick;
        int phase = table.visualPhase();
        int result = table.visualResult();
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        pose.translate(-.5, 0, -.5);

        GameKind kind = table.kind();
        if (kind == GameKind.AMERICAN_ROULETTE || kind == GameKind.EUROPEAN_ROULETTE) {
            wheel(pose, buffers, light, overlay, kind == GameKind.AMERICAN_ROULETTE, phase, result, ticks);
        }
        Mesh details = new Mesh(pose, buffers.getBuffer(DETAILS), light, overlay);
        switch (kind) {
            case SLOTS -> reels(details, phase, result, ticks);
            case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> roulette(details, phase, result, ticks);
            case BLACKJACK, POKER -> cards(details, kind == GameKind.POKER, phase, ticks);
        }
        float ambient = table.getLevel() == null ? 0
                : (table.getLevel().getGameTime() % 320 + partialTick) * Mth.TWO_PI / 80;
        mascot(details, kind, phase == 1, ambient);
        pose.popPose();
    }

    @Override
    public int getViewDistance() {
        return 32;
    }

    private static void reels(Mesh mesh, int phase, int result, float ticks) {
        for (int reel = 0; reel < 3; reel++) {
            float minX = .224F + .185F * reel;
            float maxX = minX + .174F;
            mesh.front(minX, .522F, maxX, .713F, .157F, SOLID, 0xffe4caab);
            if (phase == 1) {
                float position = ticks * (.38F - .065F * reel);
                int step = Mth.floor(position);
                float shift = (position - step) * .15F;
                for (int row = -1; row <= 1; row++) {
                    int symbol = Math.floorMod(step + row + reel * 2, SYMBOLS.length);
                    reelSymbol(mesh, minX, maxX, .553F + row * .15F - shift, SYMBOLS[symbol]);
                }
            } else {
                int ordinal = result < 0 ? reel : (result >>> (reel * Byte.SIZE)) & 0xff;
                reelSymbol(mesh, minX, maxX, .553F, SYMBOLS[Math.floorMod(ordinal, SYMBOLS.length)]);
            }
        }
    }

    private static void reelSymbol(Mesh mesh, float minX, float maxX, float y, Sprite symbol) {
        float bottom = Math.max(y, .524F);
        float top = Math.min(y + .134F, .711F);
        if (top > bottom) {
            Sprite cropped = new Sprite(symbol.u0(), Mth.lerp((y + .134F - top) / .134F, symbol.v0(), symbol.v1()),
                    symbol.u1(), Mth.lerp((y + .134F - bottom) / .134F, symbol.v0(), symbol.v1()));
            mesh.front(minX + .02F, bottom, maxX - .02F, top, .152F, cropped, WHITE);
        }
    }

    private static void wheel(PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                              boolean american, int phase, int result, float ticks) {
        int[] pockets = american ? AMERICAN_POCKETS : EUROPEAN_POCKETS;
        int index = 0;
        for (int i = 0; phase == 2 && i < pockets.length; i++) {
            if (pockets[i] == result) {
                index = i;
                break;
            }
        }
        float spin = phase == 1 ? -(ticks * 8.5F % 360) : 360F * index / pockets.length;
        pose.pushPose();
        pose.translate(.5, 0, .48);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        Mesh wheel = new Mesh(pose, buffers.getBuffer(american ? AMERICAN_WHEEL : EUROPEAN_WHEEL), light, overlay);
        wheel.top(-.34F, -.34F, .34F, .34F, .786F, WHEEL, WHITE);
        pose.popPose();
    }

    private static void roulette(Mesh details, int phase, int result, float ticks) {
        details.wheelWall();
        details.box(.478F, .768F, .458F, .522F, .821F, .502F, GOLD);
        details.box(.486F, .821F, .466F, .514F, .838F, .494F, 0xffeac886);
        if (phase == 1 || (phase == 2 && result >= 0)) {
            float radians = phase == 1 ? ticks * .27F : 0;
            float radius = phase == 1 ? .304F : .25F;
            float x = .5F + Mth.sin(radians) * radius;
            float z = .48F - Mth.cos(radians) * radius;
            details.box(x - .015F, .789F, z - .015F, x + .015F, .82F, z + .015F, 0xffffefd0);
        }
    }

    private static void cards(Mesh mesh, boolean poker, int phase, float ticks) {
        float deckX = .61F;
        float deckZ = .72F;
        mesh.box(deckX, .75F, deckZ, deckX + .075F, .779F, deckZ + .102F, 0xffe6c89a);
        mesh.top(deckX, deckZ, deckX + .075F, deckZ + .102F, .781F, CARD, WHITE);
        if (phase == 0) {
            return;
        }
        int cards = poker ? 5 : 4;
        for (int i = 0; i < cards; i++) {
            float elapsed = phase == 2 ? 1 : Mth.clamp((ticks - i * 3) / 8, 0, 1);
            if (elapsed == 0) {
                continue;
            }
            float progress = 1 - (1 - elapsed) * (1 - elapsed);
            float x = poker ? .253F + i * .104F : .395F + i % 2 * .12F;
            float z = poker ? .39F : .28F + i / 2 * .22F;
            x = Mth.lerp(progress, deckX, x);
            z = Mth.lerp(progress, deckZ, z);
            float y = .754F + Mth.sin(progress * Mth.PI) * .065F + i * .001F;
            mesh.top(x, z, x + .075F, z + .102F, y, CARD, WHITE);
        }
    }

    private static void mascot(Mesh mesh, GameKind kind, boolean active, float time) {
        float base = kind == GameKind.SLOTS ? .908F : .753F;
        float centerX = kind == GameKind.SLOTS ? .5F : .43F;
        float z = .715F;
        float lift = Mth.sin(time * (active ? 4 : 1)) * (active ? .02F : .008F);
        int coat = switch (kind) {
            case BLACKJACK -> 0xff904052;
            case POKER -> 0xff326969;
            case AMERICAN_ROULETTE -> 0xff344e64;
            case SLOTS, EUROPEAN_ROULETTE -> 0xff5e3552;
        };
        mesh.box(centerX - .092F, base, z, centerX + .092F, base + .027F, z + .146F, GOLD);
        mesh.box(centerX - .055F, base + .027F, z + .026F, centerX + .055F, base + .103F, z + .119F, coat);
        float arm = base + .06F + lift;
        mesh.box(centerX - .082F, arm, z + .028F, centerX - .054F, arm + .045F, z + .092F, coat);
        mesh.box(centerX + .054F, arm, z + .028F, centerX + .082F, arm + .045F, z + .092F, coat);
        float head = base + .098F + lift;
        mesh.box(centerX - .07F, head, z + .01F, centerX + .07F, head + .133F, z + .135F, DARK);
        mesh.front(centerX - .069F, head + .001F, centerX + .069F, head + .132F, z + .008F, FACE, WHITE);
        mesh.box(centerX - .062F, head + .131F, z + .015F, centerX - .028F, head + .158F, z + .075F, GOLD);
        mesh.box(centerX + .028F, head + .131F, z + .015F, centerX + .062F, head + .158F, z + .075F, GOLD);
    }

    private static ResourceLocation texture(String file) {
        return CobbleRoyale.id("textures/entity/" + file + ".png");
    }

    private record Sprite(float u0, float v0, float u1, float v1) {
        static Sprite tile(int x0, int y0, int x1, int y1) {
            return new Sprite((x0 + .01F) / 128, (y0 + .01F) / 64, (x1 - .01F) / 128, (y1 - .01F) / 64);
        }
    }

    private static final class Mesh {
        private final PoseStack pose;
        private final VertexConsumer vertices;
        private final int light;
        private final int overlay;

        private Mesh(PoseStack pose, VertexConsumer vertices, int light, int overlay) {
            this.pose = pose;
            this.vertices = vertices;
            this.light = light;
            this.overlay = overlay;
        }

        private void front(float x0, float y0, float x1, float y1, float z, Sprite sprite, int color) {
            vertex(x1, y0, z, sprite.u0(), sprite.v1(), 0, 0, -1, color);
            vertex(x0, y0, z, sprite.u1(), sprite.v1(), 0, 0, -1, color);
            vertex(x0, y1, z, sprite.u1(), sprite.v0(), 0, 0, -1, color);
            vertex(x1, y1, z, sprite.u0(), sprite.v0(), 0, 0, -1, color);
        }

        private void top(float x0, float z0, float x1, float z1, float y, Sprite sprite, int color) {
            vertex(x0, y, z1, sprite.u0(), sprite.v1(), 0, 1, 0, color);
            vertex(x1, y, z1, sprite.u1(), sprite.v1(), 0, 1, 0, color);
            vertex(x1, y, z0, sprite.u1(), sprite.v0(), 0, 1, 0, color);
            vertex(x0, y, z0, sprite.u0(), sprite.v0(), 0, 1, 0, color);
        }

        private void box(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
            front(x0, y0, x1, y1, z0, SOLID, color);
            top(x0, z0, x1, z1, y1, SOLID, color);
            solid(x0, y0, z1, 0, 0, 1, color);
            solid(x1, y0, z1, 0, 0, 1, color);
            solid(x1, y1, z1, 0, 0, 1, color);
            solid(x0, y1, z1, 0, 0, 1, color);
            solid(x0, y0, z0, -1, 0, 0, color);
            solid(x0, y0, z1, -1, 0, 0, color);
            solid(x0, y1, z1, -1, 0, 0, color);
            solid(x0, y1, z0, -1, 0, 0, color);
            solid(x1, y0, z1, 1, 0, 0, color);
            solid(x1, y0, z0, 1, 0, 0, color);
            solid(x1, y1, z0, 1, 0, 0, color);
            solid(x1, y1, z1, 1, 0, 0, color);
            solid(x0, y0, z0, 0, -1, 0, color);
            solid(x1, y0, z0, 0, -1, 0, color);
            solid(x1, y0, z1, 0, -1, 0, color);
            solid(x0, y0, z1, 0, -1, 0, color);
        }

        private void wheelWall() {
            int segments = 32;
            float radius = .328F;
            for (int segment = 0; segment < segments; segment++) {
                float start = Mth.TWO_PI * segment / segments;
                float end = Mth.TWO_PI * (segment + 1) / segments;
                float x0 = .5F + radius * Mth.sin(start);
                float x1 = .5F + radius * Mth.sin(end);
                float z0 = .48F - radius * Mth.cos(start);
                float z1 = .48F - radius * Mth.cos(end);
                float nx = Mth.sin((start + end) / 2);
                float nz = -Mth.cos((start + end) / 2);
                solid(x0, .75F, z0, nx, 0, nz, 0xff764b3c);
                solid(x1, .75F, z1, nx, 0, nz, 0xff764b3c);
                solid(x1, .786F, z1, nx, 0, nz, 0xff764b3c);
                solid(x0, .786F, z0, nx, 0, nz, 0xff764b3c);
            }
        }

        private void solid(float x, float y, float z, float nx, float ny, float nz, int color) {
            vertex(x, y, z, SOLID.u0(), SOLID.v0(), nx, ny, nz, color);
        }

        private void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz, int color) {
            PoseStack.Pose transform = pose.last();
            vertices.addVertex(transform, x, y, z).setColor(color).setUv(u, v)
                    .setOverlay(overlay).setLight(light).setNormal(transform, nx, ny, nz);
        }
    }
}
