package com.xshonsi.cobbleroyale.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteBoardGeometry;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.slots.SlotGame;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlock;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.GrandRoulettePart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class CasinoTableRenderer implements BlockEntityRenderer<CasinoBlockEntity> {
    private static final int VIEW_DISTANCE = 48;
    private static final int LEGACY_SPIN_TICKS = 40;
    private static final RenderType DETAILS = details("casino_details");
    private static final RenderType EUROPEAN_WHEEL = details("european_roulette_wheel");
    private static final RenderType AMERICAN_WHEEL = details("american_roulette_wheel");
    private static final RenderType REEL_ART = RenderType.entityCutoutNoCull(ReelAnimation.TEXTURE);
    private static final int WHITE = 0xffffffff;
    private static final int BRASS = 0xffc49658;
    private static final int GOLD = 0xffe7be77;
    private static final int IVORY = 0xfff4e4c0;
    private static final Sprite SOLID = Sprite.tile(121, 57, 127, 63);
    private static final Sprite CARD = Sprite.tile(0, 16, 12, 32);
    private static final Sprite WHEEL = new Sprite(0, 0, 1, 1);
    private static final Sprite[] SYMBOLS = new Sprite[SlotSymbol.values().length];
    private static final Sprite[] POCKET_LABELS = new Sprite[Pocket.DOUBLE_ZERO.number() + 1];
    private static final Pocket[] POCKET_CACHE = new Pocket[Pocket.DOUBLE_ZERO.number() + 1];
    private static final int[] EUROPEAN_WHEEL_INDEX = new int[POCKET_CACHE.length];
    private static final int[] AMERICAN_WHEEL_INDEX = new int[POCKET_CACHE.length];
    private static final RouletteBoardGeometry EUROPEAN_BOARD = RouletteBoardGeometry.normalized(false);
    private static final RouletteBoardGeometry AMERICAN_BOARD = RouletteBoardGeometry.normalized(true);
    private static final RouletteBoardGeometry.Anchor[] EUROPEAN_STRAIGHT_ANCHORS =
            new RouletteBoardGeometry.Anchor[POCKET_CACHE.length];
    private static final RouletteBoardGeometry.Anchor[] AMERICAN_STRAIGHT_ANCHORS =
            new RouletteBoardGeometry.Anchor[POCKET_CACHE.length];
    // Heights and UV origin match tools/casino_world_art.py and the generated block models.
    private static final float FELT_Y = 12F / 16;
    private static final float GRAND_FELT_Y = 12.5F / 16;
    private static final float GRAND_BOARD_LEFT = -1.12F;
    private static final float GRAND_BOARD_RIGHT = -3.88F;
    private static final float GRAND_BOARD_TOP = 1.84F;
    private static final float GRAND_BOARD_BOTTOM = .16F;
    private static final Wheel COMPACT = new Wheel(.5F, 9.34F / 16, 5.26F / 16, 13.08F / 16, .02F, .02625F);
    private static final Wheel GRAND = new Wheel(0, 1, .9F, 13.58F / 16, .056875F, .065625F);
    private static final int[] CHIP_FILLS = {
            0xfff1e7d3, 0xffc43045, 0xff2e6bb8, 0xff2b8c59, 0xff2a2d36, 0xff6b3e9e, 0xffe8c77a
    };
    private static final int[] PLAYER_RINGS = {
            0xffe8c77a, 0xff5ce1e6, 0xffff7a9a, 0xff7be882, 0xffc792ff, 0xffffa654, 0xfff1e7d3, 0xff7aa8ff
    };

    static {
        for (int index = 0; index < SYMBOLS.length; index++) {
            int size = ReelAnimation.SYMBOL_SIZE;
            SYMBOLS[index] = Sprite.region(index * size, 0, (index + 1) * size, size,
                    ReelAnimation.ATLAS_WIDTH, ReelAnimation.ATLAS_HEIGHT);
        }
        List<Pocket> europeanOrder = RouletteGame.wheelOrder(false);
        List<Pocket> americanOrder = RouletteGame.wheelOrder(true);
        for (int index = 0; index < POCKET_LABELS.length; index++) {
            int x = index % 16 * 8;
            int y = 32 + index / 16 * 8;
            POCKET_LABELS[index] = Sprite.tile(x, y, x + 8, y + 8);
            Pocket pocket = new Pocket(index);
            POCKET_CACHE[index] = pocket;
            EUROPEAN_WHEEL_INDEX[index] = europeanOrder.indexOf(pocket);
            AMERICAN_WHEEL_INDEX[index] = americanOrder.indexOf(pocket);
            String straightId = Bet.straight(pocket).id();
            EUROPEAN_STRAIGHT_ANCHORS[index] = EUROPEAN_BOARD.anchor(straightId);
            AMERICAN_STRAIGHT_ANCHORS[index] = AMERICAN_BOARD.anchor(straightId);
        }
    }

    private final Map<CasinoBlockEntity, ChipMotion> chipMotion = new WeakHashMap<>();

    CasinoTableRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(CasinoBlockEntity table, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        if (table.isGrandClassicV3()) {
            GrandAssemblyRenderer.renderClassic(table, partialTick, pose, buffers, light, overlay);
            return;
        }
        int phase = table.visualPhase();
        GameKind kind = table.kind();
        if ((kind == GameKind.BLACKJACK || kind == GameKind.POKER) && phase == 0) {
            return;
        }
        float ticks = table.visualTicks() + partialTick;
        int result = table.visualResult();
        int duration = table.visualDuration() > 0 ? table.visualDuration() : LEGACY_SPIN_TICKS;
        float progress = ticks / duration;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - table.getBlockState().getValue(CasinoBlock.FACING).toYRot()));
        pose.translate(-.5, 0, -.5);

        switch (kind) {
            case SLOTS -> {
                lever(new Mesh(pose, buffers.getBuffer(DETAILS), light, overlay), phase, ticks);
                reels(new Mesh(pose, buffers.getBuffer(REEL_ART), light, overlay), phase, result, progress);
                slotLight(new Mesh(pose, buffers.getBuffer(DETAILS), LightTexture.FULL_BRIGHT, overlay),
                        phase, phase == 2 && ReelAnimation.jackpot(table.visualState()), progress);
            }
            case BLACKJACK, POKER -> cards(new Mesh(pose, buffers.getBuffer(DETAILS), light, overlay),
                    kind == GameKind.POKER, phase, ticks);
            case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> {
                boolean american = kind == GameKind.AMERICAN_ROULETTE;
                boolean grand = table.isGrand();
                Mesh details = roulette(pose, buffers, light, overlay, american,
                        grand ? GRAND : COMPACT, phase, result, progress);
                if (grand) {
                    double now = table.getLevel() == null ? 0 : table.getLevel().getGameTime() + (double) partialTick;
                    grandDetails(table, details, buffers, american, phase == 2 ? result : -1, now);
                }
            }
        }
        pose.popPose();
    }

    private static void lever(Mesh mesh, int phase, float ticks) {
        float pull = phase == 1 ? ReelAnimation.easeOut(ticks / 5) * (1 - ReelAnimation.easeOut((ticks - 5) / 8)) : 0;
        mesh.pose.pushPose();
        mesh.pose.translate(.065, .36, .58);
        mesh.pose.mulPose(Axis.XP.rotationDegrees(-62 * pull));
        mesh.box(-.021F, 0, -.021F, .021F, .24F, .021F, BRASS);
        mesh.box(-.045F, .216F, -.048F, .045F, .289F, .048F, 0xffc7514c);
        mesh.pose.popPose();
    }

    private static void slotLight(Mesh mesh, int phase, boolean jackpot, float progress) {
        int color = switch (phase) {
            case 1 -> 0xff9bf4bf;
            case 2 -> jackpot ? 0xffffdf8e : GOLD;
            default -> 0xff7b9d7f;
        };
        mesh.front(6.2F / 16, 13.965F / 16, 9.8F / 16, 14.09F / 16, 2.155F / 16, SOLID, color);
        if (phase == 1) {
            float width = 2.65F * Mth.clamp(progress, 0, 1);
            if (width > 0) {
                mesh.front((8 - width) / 16, 6.65F / 16, (8 + width) / 16, 6.79F / 16,
                        2.01F / 16, SOLID, color);
            }
        }
    }

    private static void reels(Mesh mesh, int phase, int result, float progress) {
        float slotBottom = 7.06F / 16;
        float slotTop = 11.36F / 16;
        float rowHeight = (slotTop - slotBottom) / 3;
        float face = 1.18F / 16;
        for (int reel = 0; reel < ReelAnimation.REELS; reel++) {
            float centerX = (4.32F + (2 - reel) * 3.64F) / 16;
            ReelAnimation.Frame frame = ReelAnimation.frame(reel, phase, result, progress);
            int lastRow = frame.rolling() ? 2 : 1;
            for (int row = -1; row <= lastRow; row++) {
                float y = .5F * (slotBottom + slotTop) + (frame.offset() - row) * rowHeight - face / 2;
                float bottom = Math.max(y, slotBottom);
                float top = Math.min(y + face, slotTop);
                if (top <= bottom) {
                    continue;
                }
                Sprite symbol = SYMBOLS[frame.symbol(row)];
                float v0 = Mth.lerp((y + face - top) / face, symbol.v0(), symbol.v1());
                float v1 = Mth.lerp((y + face - bottom) / face, symbol.v0(), symbol.v1());
                int tint = row != 0 && !frame.rolling() ? 0xffdfdbce : WHITE;
                mesh.front(centerX - face / 2, bottom, centerX + face / 2, top, 3.054F / 16,
                        symbol.u0(), v0, symbol.u1(), v1, tint);
            }
        }
    }

    private static Mesh roulette(PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                                 boolean american, Wheel shape, int phase, int result, float progress) {
        int wheelSize = american ? 38 : 37;
        int index = result >= 0 && result < POCKET_CACHE.length
                ? (american ? AMERICAN_WHEEL_INDEX : EUROPEAN_WHEEL_INDEX)[result] : -1;
        float eased = ReelAnimation.easeOut(progress);
        float target = phase == 0 || index < 0 ? 0 : (360F * index / wheelSize);
        float angle = phase == 1 ? (4 * 360F + target) * eased : target;
        pose.pushPose();
        pose.translate(shape.cx(), 0, shape.cz());
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        float r = shape.radius();
        float y = shape.y();
        Mesh surface = new Mesh(pose, buffers.getBuffer(american ? AMERICAN_WHEEL : EUROPEAN_WHEEL), light, overlay);
        surface.top(-r, -r, r, r, y, WHEEL, WHITE);
        Mesh mesh = new Mesh(pose, buffers.getBuffer(DETAILS), light, overlay);
        float shaft = shape.shaft();
        float cap = shape.cap();
        mesh.box(-shaft, y, -shaft, shaft, y + shaft, shaft, BRASS);
        mesh.box(-cap, y + shaft, -cap, cap, y + shaft + cap * .45F, cap, GOLD);
        pose.popPose();

        if (phase == 1 || (phase == 2 && index >= 0)) {
            float remaining = phase == 1 ? 1 - eased : 0;
            float orbit = -5 * Mth.TWO_PI * remaining;
            float radius = r * Mth.lerp(remaining, 95F / 128, .935F);
            float x = shape.cx() + Mth.sin(orbit) * radius;
            float z = shape.cz() - Mth.cos(orbit) * radius;
            float ball = r * .034F;
            float lift = r * .034F * remaining;
            mesh.box(x - ball, y + lift, z - ball, x + ball, y + lift + 2 * ball, z + ball, IVORY);
        }
        return mesh;
    }

    private static void cards(Mesh mesh, boolean poker, int phase, float ticks) {
        if (phase == 0) {
            return;
        }
        for (int index = 0; index < (poker ? 5 : 4); index++) {
            float t = phase == 2 ? 1 : ReelAnimation.easeOut((ticks - index * 3) / 10);
            if (t == 0) {
                continue;
            }
            float x = poker ? .253F + index * .104F : .398F + index % 2 * .120F;
            float z = poker ? .39F : .30F + index / 2 * .20F;
            x = Mth.lerp(t, 11.1F / 16, x);
            z = Mth.lerp(t, 12.1F / 16, z);
            float y = FELT_Y + .003F + .02F * (1 - t) + Mth.sin(t * Mth.PI) * .067F + index * .001F;
            mesh.top(x, z, x + .067F, z + .095F, y, CARD, WHITE);
        }
    }

    private void grandDetails(CasinoBlockEntity table, Mesh details, MultiBufferSource buffers,
                              boolean american, int winner, double time) {
        RouletteBoardGeometry board = american ? AMERICAN_BOARD : EUROPEAN_BOARD;
        Pocket pocket = winner >= 0 && winner <= (american ? 37 : 36) ? POCKET_CACHE[winner] : null;
        drawChips(table, details, board, pocket, time);
        if (pocket == null && table.rouletteHistory().isEmpty()) {
            return;
        }
        Mesh emissive = new Mesh(details.pose, buffers.getBuffer(DETAILS), LightTexture.FULL_BRIGHT, details.overlay);
        if (pocket != null) {
            RouletteBoardGeometry.Anchor anchor =
                    (american ? AMERICAN_STRAIGHT_ANCHORS : EUROPEAN_STRAIGHT_ANCHORS)[winner];
            if (anchor != null) {
                float x = boardX(anchor.nx());
                float z = boardZ(anchor.ny());
                emissive.box(x - .029F, GRAND_FELT_Y + .002F, z - .029F,
                        x + .029F, GRAND_FELT_Y + .112F, z + .029F, BRASS);
                emissive.box(x - .044F, GRAND_FELT_Y + .112F, z - .044F,
                        x + .044F, GRAND_FELT_Y + .148F, z + .044F, IVORY);
            }
        }
        history(emissive, table.rouletteHistory());
    }

    private void drawChips(CasinoBlockEntity table, Mesh mesh, RouletteBoardGeometry board, Pocket winner, double now) {
        List<CasinoBlockEntity.WorldChip> chips = table.rouletteChips();
        if (chips.isEmpty()) {
            chipMotion.remove(table);
            return;
        }
        ChipMotion motion = chipMotion.get(table);
        if (motion == null || !motion.snapshot().equals(chips)) {
            motion = ChipMotion.update(motion, chips, board, now);
            chipMotion.put(table, motion);
        }
        for (PlacedChip chip : motion.placed()) {
            if (winner != null && !chip.bet().covers(winner)) {
                continue;
            }
            float x = chip.x();
            float z = chip.z();
            float drop = chip.lift(now);
            List<Integer> layers = chip.layers();
            for (int layer = 0; layer < layers.size(); layer++) {
                int fill = CHIP_FILLS[layers.get(layers.size() - 1 - layer)];
                float y = GRAND_FELT_Y + .004F + drop + layer * .022F;
                mesh.box(x - .042F, y, z - .042F, x + .042F, y + .017F, z + .042F, chip.ring());
                mesh.top(x - .031F, z - .031F, x + .031F, z + .031F, y + .018F, SOLID, fill);
            }
        }
    }

    private static float boardX(double x) {
        return Mth.lerp((float) x, GRAND_BOARD_LEFT, GRAND_BOARD_RIGHT);
    }

    private static float boardZ(double z) {
        return Mth.lerp((float) z, GRAND_BOARD_TOP, GRAND_BOARD_BOTTOM);
    }

    private static void history(Mesh mesh, List<Integer> history) {
        float z = 29.53F / 16;
        for (int i = 0; i < Math.min(history.size(), 12); i++) {
            int number = history.get(i);
            if (number < 0 || number >= POCKET_LABELS.length) {
                continue;
            }
            float right = -.12F - (i % 6) * .232F;
            float left = right - .212F;
            float top = .974F - (i / 6) * .088F;
            float bottom = top - .075F;
            int color = switch (POCKET_CACHE[number].color()) {
                case RED -> 0xff934448;
                case BLACK -> 0xff36383b;
                case GREEN -> 0xff377259;
            };
            mesh.front(left, bottom, right, top, z, SOLID, i == 0 ? GOLD : BRASS);
            mesh.front(left + .005F, bottom + .004F, right - .005F, top - .004F, z - .0008F, SOLID, color);
            float cx = (left + right) / 2;
            mesh.front(cx - .039F, bottom + .001F, cx + .039F, top - .001F, z - .0016F,
                    POCKET_LABELS[number], WHITE);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(CasinoBlockEntity table) {
        return table.isGrand() || table.isGrandClassicV3();
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public boolean shouldRender(CasinoBlockEntity table, Vec3 camera) {
        if (table.isGrandClassicV3()) {
            return GrandAssemblyRenderer.visible(table, camera, VIEW_DISTANCE);
        }
        GameKind kind = table.kind();
        if ((kind == GameKind.BLACKJACK || kind == GameKind.POKER) && table.visualPhase() == 0) {
            return false;
        }
        if (!table.isGrand()) {
            return BlockEntityRenderer.super.shouldRender(table, camera);
        }
        BlockPos pos = table.getBlockPos();
        Direction facing = table.getBlockState().getValue(CasinoBlock.FACING);
        BlockPos opposite = pos.offset(GrandRoulettePart.FELT_B3.offset(facing));
        AABB bounds = new AABB(Math.min(pos.getX(), opposite.getX()), pos.getY(), Math.min(pos.getZ(), opposite.getZ()),
                Math.max(pos.getX(), opposite.getX()) + 1, pos.getY() + 1.15, Math.max(pos.getZ(), opposite.getZ()) + 1);
        return bounds.distanceToSqr(camera) <= VIEW_DISTANCE * VIEW_DISTANCE && CasinoRenderers.visible(bounds);
    }

    static void drawGrandReelSymbols(int encoded, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!SlotGame.isPackedGrid(encoded) || encoded >>> 28 != 0) {
            return;
        }
        for (int cell = 0; cell < 9; cell++) {
            if ((encoded >>> (3 * cell) & 7) >= SYMBOLS.length) return;
        }
        // Replace the decorative relief at the authored row centers with one opaque result face per cell.
        Mesh faces = new Mesh(pose, buffers.getBuffer(DETAILS), light, overlay);
        for (int reel = 0; reel < 3; reel++) {
            for (int row = 0; row < 3; row++) {
                float x = 20.7F - 5.4F * reel;
                float y = 27.65F - 2.5F * row;
                faces.front((x - 1.28F) / 16, (y - .71F) / 16, (x + 1.28F) / 16, (y + .71F) / 16,
                        9.81F / 16, SOLID, IVORY);
            }
        }

        Mesh symbols = new Mesh(pose, buffers.getBuffer(REEL_ART), light, overlay);
        for (int reel = 0; reel < 3; reel++) {
            for (int row = 0; row < 3; row++) {
                float x = 20.7F - 5.4F * reel;
                float y = 27.65F - 2.5F * row;
                int symbol = SlotGame.unpackCell(encoded, reel, row);
                symbols.front((x - .89F) / 16, (y - .68F) / 16, (x + .89F) / 16, (y + .68F) / 16,
                        9.78F / 16, SYMBOLS[symbol], WHITE);
            }
        }
    }

    private static RenderType details(String file) {
        return RenderType.entityCutoutNoCull(CobbleRoyale.id("textures/entity/" + file + ".png"));
    }

    private record Wheel(float cx, float cz, float radius, float y, float shaft, float cap) {}

    private record PlacedChip(CasinoBlockEntity.WorldChip state, Bet bet, float x, float z, int ring,
                              List<Integer> layers, double start) {
        float lift(double now) {
            return .21F * (1 - ReelAnimation.easeOut((float) (now - start) / 7));
        }
    }

    private record ChipMotion(List<CasinoBlockEntity.WorldChip> snapshot, List<PlacedChip> placed) {
        static ChipMotion update(ChipMotion before, List<CasinoBlockEntity.WorldChip> chips,
                                 RouletteBoardGeometry board, double now) {
            Map<CasinoBlockEntity.WorldChip, PlacedChip> previous = new HashMap<>();
            if (before != null) {
                for (PlacedChip chip : before.placed()) {
                    previous.put(chip.state(), chip);
                }
            }
            List<PlacedChip> placed = new ArrayList<>(chips.size());
            for (CasinoBlockEntity.WorldChip chip : chips) {
                PlacedChip existing = previous.get(chip);
                if (existing != null) {
                    placed.add(existing);
                    continue;
                }
                RouletteBoardGeometry.Anchor anchor = board.anchor(chip.betId());
                if (anchor == null) {
                    continue;
                }
                float spread = (chip.colorIndex() % 4 - 1.5F) * .018F;
                int ring = PLAYER_RINGS[Math.floorMod(chip.colorIndex(), PLAYER_RINGS.length)];
                List<Integer> layers = MoneyFormat.decomposeChips(chip.amount(), 6).denominations();
                placed.add(new PlacedChip(chip, anchor.bet(), boardX(anchor.nx()) + spread, boardZ(anchor.ny()),
                        ring, layers, before == null ? Double.NEGATIVE_INFINITY : now));
            }
            return new ChipMotion(chips, List.copyOf(placed));
        }
    }

    private record Sprite(float u0, float v0, float u1, float v1) {
        static Sprite tile(int x0, int y0, int x1, int y1) {
            return region(x0, y0, x1, y1, 128, 64);
        }

        static Sprite region(int x0, int y0, int x1, int y1, int width, int height) {
            return new Sprite((x0 + .01F) / width, (y0 + .01F) / height,
                    (x1 - .01F) / width, (y1 - .01F) / height);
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
            front(x0, y0, x1, y1, z, sprite.u0(), sprite.v0(), sprite.u1(), sprite.v1(), color);
        }

        private void front(float x0, float y0, float x1, float y1, float z,
                           float u0, float v0, float u1, float v1, int color) {
            vertex(x1, y0, z, u0, v1, 0, 0, -1, color);
            vertex(x0, y0, z, u1, v1, 0, 0, -1, color);
            vertex(x0, y1, z, u1, v0, 0, 0, -1, color);
            vertex(x1, y1, z, u0, v0, 0, 0, -1, color);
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
