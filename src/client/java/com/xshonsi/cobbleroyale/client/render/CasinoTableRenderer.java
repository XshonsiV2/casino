package com.xshonsi.cobbleroyale.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.ai.CasinoCharacterFsm;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.common.MoneyFormat;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.game.roulette.Pocket;
import com.xshonsi.cobbleroyale.game.roulette.RouletteBoardGeometry;
import com.xshonsi.cobbleroyale.game.roulette.RouletteGame;
import com.xshonsi.cobbleroyale.game.roulette.RouletteLayout;
import com.xshonsi.cobbleroyale.game.slots.SlotSymbol;
import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;

final class CasinoTableRenderer implements BlockEntityRenderer<CasinoBlockEntity> {
    private static final int RENDER_DISTANCE_BLOCKS = 48;
    private static final int LEGACY_SPIN_TICKS = 40;
    private static final RenderType DETAILS = RenderType.entityCutoutNoCull(texture("casino_details"));
    private static final RenderType EUROPEAN_WHEEL = RenderType.entityCutoutNoCull(texture("european_roulette_wheel"));
    private static final RenderType AMERICAN_WHEEL = RenderType.entityCutoutNoCull(texture("american_roulette_wheel"));
    private static final RenderType REEL_ART = RenderType.entityCutoutNoCull(ReelAnimation.TEXTURE);
    private static final int WHITE = 0xffffffff;
    private static final int DARK = 0xff211a26;
    private static final int GOLD = 0xffc59456;
    private static final int BRIGHT_GOLD = 0xffffdf7a;
    private static final int RED_FELT = 0xffa6344a;
    private static final int BLACK_FELT = 0xff232536;
    private static final int GREEN_FELT = 0xff1f7554;
    private static final int OUTSIDE_FELT = 0xff1a4e47;
    private static final Sprite SOLID = Sprite.tile(121, 57, 127, 63);
    private static final Sprite CARD = Sprite.tile(0, 16, 12, 32);
    private static final Sprite FACE = Sprite.tile(16, 16, 32, 32);
    private static final Sprite WHEEL = new Sprite(0, 0, 1, 1);
    private static final Sprite[] SYMBOLS = new Sprite[SlotSymbol.values().length];
    private static final RimSegment[] COMPACT_RIM = makeRim(.5F, .48F, .328F);
    private static final RimSegment[] GRAND_RIM = makeRim(0.0F, 1.0F, .91F);
    private static final RouletteBoardGeometry EURO_BOARD = RouletteBoardGeometry.normalized(false);
    private static final RouletteBoardGeometry AMER_BOARD = RouletteBoardGeometry.normalized(true);
    private static final Pocket[] POCKET_CACHE = new Pocket[38];
    private static final int[] EURO_WHEEL_INDEX = new int[38];
    private static final int[] AMER_WHEEL_INDEX = new int[38];
    private static final RouletteBoardGeometry.Anchor[] EURO_STRAIGHT_ANCHORS = new RouletteBoardGeometry.Anchor[38];
    private static final RouletteBoardGeometry.Anchor[] AMER_STRAIGHT_ANCHORS = new RouletteBoardGeometry.Anchor[38];
    private static final double CHARACTER_WAKE_DIST_SQ = 144.0; // 12 blocks

    private static final int[] CHIP_FILLS = {
            0xffeae4d5, 0xffc93b4b, 0xff3272b8, 0xff2d8b57, 0xff2e283b, 0xff7b46b8, 0xffe3a83b
    };
    private static final int[] PLAYER_RINGS = {
            0xffffd56b, 0xff5ce1e6, 0xffff7a9a, 0xff8cff7a, 0xffc792ff, 0xffffa654, 0xffffffff, 0xff7aa8ff
    };
    private static final String[] PIXEL_DIGITS = {
            "111101101101111", "010110010010111", "111001111100111", "111001111001111",
            "101101111001001", "111100111001111", "111100111101111", "111001001001001",
            "111101111101111", "111101111001111"
    };

    private static final float GRAND_FELT_Y = 0.785F;
    private static final float GRAND_FELT_LEFT_X = -1.12F;
    private static final float GRAND_FELT_RIGHT_X = -3.88F;
    private static final float GRAND_FELT_TOP_Z = 1.84F;
    private static final float GRAND_FELT_BOTTOM_Z = 0.16F;

    static {
        for (int index = 0; index < SYMBOLS.length; index++) {
            int size = ReelAnimation.SYMBOL_SIZE;
            SYMBOLS[index] = Sprite.region(index * size, 0, (index + 1) * size, size,
                    ReelAnimation.ATLAS_WIDTH, ReelAnimation.ATLAS_HEIGHT);
        }
        List<Pocket> euroOrder = RouletteGame.wheelOrder(false);
        List<Pocket> amerOrder = RouletteGame.wheelOrder(true);
        for (int n = 0; n < POCKET_CACHE.length; n++) {
            Pocket p = new Pocket(n);
            POCKET_CACHE[n] = p;
            EURO_WHEEL_INDEX[n] = Math.max(0, euroOrder.indexOf(p));
            AMER_WHEEL_INDEX[n] = Math.max(0, amerOrder.indexOf(p));
            String straightId = Bet.straight(p).id();
            EURO_STRAIGHT_ANCHORS[n] = EURO_BOARD.anchor(straightId);
            AMER_STRAIGHT_ANCHORS[n] = AMER_BOARD.anchor(straightId);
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
        int duration = table.visualDuration() > 0 ? table.visualDuration() : LEGACY_SPIN_TICKS;
        float progress = ticks / duration;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        pose.translate(-.5, 0, -.5);

        var camPlayer = Minecraft.getInstance().player;
        boolean playerNearby = camPlayer != null
                && camPlayer.distanceToSqr(table.getBlockPos().getX() + 0.5,
                        table.getBlockPos().getY() + 0.5, table.getBlockPos().getZ() + 0.5) <= CHARACTER_WAKE_DIST_SQ;
        float ambient = !playerNearby || table.getLevel() == null ? 0
                : (table.getLevel().getGameTime() % 320 + partialTick) * Mth.TWO_PI / 80;
        CasinoCharacterFsm.State charState = phase == 1 ? CasinoCharacterFsm.State.DEAL_CARDS
                : phase == 2 ? (ticks < 18 ? CasinoCharacterFsm.State.REVEAL_CARD : CasinoCharacterFsm.State.COLLECT_CARDS)
                : playerNearby ? CasinoCharacterFsm.State.LOOK_AT_PLAYER : CasinoCharacterFsm.State.IDLE;
        float activity = switch (charState) {
            case DEAL_CARDS -> easeOut(ticks / Math.min(duration, 6));
            case REVEAL_CARD -> 0.85F;
            case COLLECT_CARDS -> 1 - easeOut((ticks - 18) / 12);
            case LOOK_AT_PLAYER -> 0.15F;
            default -> 0;
        };

        GameKind kind = table.kind();
        if (table.isGrand()) {
            renderGrandRoulette(table, pose, buffers, light, overlay, kind == GameKind.AMERICAN_ROULETTE,
                    phase, result, progress, activity, ambient);
            pose.popPose();
            return;
        }

        if (kind == GameKind.AMERICAN_ROULETTE || kind == GameKind.EUROPEAN_ROULETTE) {
            wheel(pose, buffers, light, overlay, kind == GameKind.AMERICAN_ROULETTE, phase, result, progress,
                    .5F, .48F, .34F, .786F);
        }
        Mesh details = new Mesh(pose, buffers.getBuffer(DETAILS), light, overlay);
        switch (kind) {
            case SLOTS -> reelWindows(details);
            case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> roulette(details, phase, result, progress);
            case BLACKJACK, POKER -> cards(details, kind == GameKind.POKER, phase, ticks);
        }
        mascot(details, kind, activity, ambient);
        if (kind == GameKind.SLOTS) {
            reels(new Mesh(pose, buffers.getBuffer(REEL_ART), light, overlay), phase, result, progress);
        }
        pose.popPose();
    }

    private static void renderGrandRoulette(CasinoBlockEntity table, PoseStack pose, MultiBufferSource buffers,
                                            int light, int overlay, boolean american, int phase, int result,
                                            float spinProgress, float activity, float ambient) {
        // 1. Large 1.80-block diameter wheel centered on the left 2x2 section (x=0.0, z=1.0)
        wheel(pose, buffers, light, overlay, american, phase, result, spinProgress,
                0.0F, 1.0F, 0.90F, 0.845F);

        Mesh details = new Mesh(pose, buffers.getBuffer(DETAILS), light, overlay);

        // 2. Differentiated EU (mahogany + brass) vs US (ebony/walnut + copper-gold) bowl rim, turret & ball
        int rimWood = american ? 0xff3b262c : 0xff6e4234;
        int turretMetal = american ? 0xffd98a4a : GOLD;
        details.wheelWall(GRAND_RIM, 0.78F, 0.89F, rimWood);
        details.box(-0.08F, 0.82F, 0.92F, 0.08F, 0.96F, 1.08F, turretMetal);
        details.box(-0.05F, 0.96F, 0.95F, 0.05F, 1.04F, 1.05F, BRIGHT_GOLD);
        details.box(-0.18F, 0.98F, 0.98F, 0.18F, 1.01F, 1.02F, turretMetal);
        details.box(-0.02F, 0.98F, 0.82F, 0.02F, 1.01F, 1.18F, turretMetal);
        if (phase == 1 || (phase == 2 && result >= 0)) {
            float remaining = phase == 1 ? 1 - easeOut(spinProgress) : 0;
            float radians = -5 * Mth.TWO_PI * remaining;
            float radius = 0.65F + 0.16F * remaining;
            float bx = Mth.sin(radians) * radius;
            float bz = 1.0F - Mth.cos(radians) * radius;
            details.box(bx - 0.035F, 0.85F, bz - 0.035F, bx + 0.035F, 0.92F, bz + 0.035F, 0xfffff6dc);
        }

        // 3. Detailed 3x2 felt layout on the right section (x in [-1.12, -3.88], z in [0.16, 1.84])
        RouletteBoardGeometry geometry = american ? AMER_BOARD : EURO_BOARD;
        drawGrandFelt(details, geometry, american);

        // 4. Stacked 3D chips mapped via RouletteBoardGeometry normalized coordinates
        drawGrandChips(details, geometry, table.rouletteChips(), phase == 2 ? result : -1);

        // 5. History display frame + dealer mascot behind the felt
        details.box(-1.52F, 0.78F, 1.87F, -0.52F, 1.72F, 1.98F, 0xff221a2d);
        details.box(-1.55F, 1.70F, 1.85F, -0.49F, 1.76F, 2.00F, turretMetal);
        details.box(-1.55F, 0.76F, 1.85F, -0.49F, 0.82F, 2.00F, turretMetal);
        grandMascot(details, american, activity, ambient);

        // 6. Emissive elements (fullbright winning dolly marker + emissive 12-result history board)
        Mesh emissive = new Mesh(pose, buffers.getBuffer(DETAILS), LightTexture.FULL_BRIGHT, overlay);
        if (phase == 2 && result >= 0 && result < POCKET_CACHE.length) {
            RouletteBoardGeometry.Anchor winAnchor = (american ? AMER_STRAIGHT_ANCHORS : EURO_STRAIGHT_ANCHORS)[result];
            if (winAnchor != null) {
                float wx = grandFeltX(winAnchor.nx());
                float wz = grandFeltZ(winAnchor.ny());
                emissive.box(wx - 0.045F, GRAND_FELT_Y + 0.01F, wz - 0.045F,
                        wx + 0.045F, GRAND_FELT_Y + 0.16F, wz + 0.045F, BRIGHT_GOLD);
                emissive.box(wx - 0.06F, GRAND_FELT_Y + 0.16F, wz - 0.06F,
                        wx + 0.06F, GRAND_FELT_Y + 0.21F, wz + 0.06F, 0xfffff8d6);
            }
        }
        drawEmissiveHistoryBoard(emissive, table.rouletteHistory());
    }

    private static float grandFeltX(double nx) {
        return Mth.lerp((float) nx, GRAND_FELT_LEFT_X, GRAND_FELT_RIGHT_X);
    }

    private static float grandFeltZ(double ny) {
        return Mth.lerp((float) ny, GRAND_FELT_TOP_Z, GRAND_FELT_BOTTOM_Z);
    }

    private static void drawGrandFelt(Mesh details, RouletteBoardGeometry geometry, boolean american) {
        int trimMetal = american ? 0xffd98a4a : GOLD;
        int baseFelt = american ? 0xff162e3d : 0xff163b36;
        int outsideBase = american ? 0xff223f54 : OUTSIDE_FELT;
        details.top(GRAND_FELT_RIGHT_X - 0.05F, GRAND_FELT_BOTTOM_Z - 0.05F,
                GRAND_FELT_LEFT_X + 0.05F, GRAND_FELT_TOP_Z + 0.05F, GRAND_FELT_Y - 0.004F, SOLID, trimMetal);
        details.top(GRAND_FELT_RIGHT_X - 0.02F, GRAND_FELT_BOTTOM_Z - 0.02F,
                GRAND_FELT_LEFT_X + 0.02F, GRAND_FELT_TOP_Z + 0.02F, GRAND_FELT_Y - 0.002F, SOLID, baseFelt);

        float pad = 0.014F;
        for (RouletteLayout.CellRect cell : geometry.layout().cells()) {
            float xA = grandFeltX(cell.x0() / RouletteBoardGeometry.GRID_COLS);
            float xB = grandFeltX(cell.x1() / RouletteBoardGeometry.GRID_COLS);
            float zA = grandFeltZ(cell.y0() / RouletteBoardGeometry.GRID_ROWS);
            float zB = grandFeltZ(cell.y1() / RouletteBoardGeometry.GRID_ROWS);
            int color = switch (cell.pocket().color()) {
                case RED -> RED_FELT;
                case BLACK -> BLACK_FELT;
                case GREEN -> GREEN_FELT;
            };
            details.top(Math.min(xA, xB) + pad, Math.min(zA, zB) + pad,
                    Math.max(xA, xB) - pad, Math.max(zA, zB) - pad, GRAND_FELT_Y, SOLID, color);
        }

        for (RouletteBoardGeometry.OutsideBox box : geometry.outsideBoxes()) {
            float xA = grandFeltX(box.x0() / RouletteBoardGeometry.GRID_COLS);
            float xB = grandFeltX(box.x1() / RouletteBoardGeometry.GRID_COLS);
            float zA = grandFeltZ(box.y0() / RouletteBoardGeometry.GRID_ROWS);
            float zB = grandFeltZ(box.y1() / RouletteBoardGeometry.GRID_ROWS);
            int color = switch (box.outside()) {
                case RED -> RED_FELT;
                case BLACK -> BLACK_FELT;
                default -> outsideBase;
            };
            details.top(Math.min(xA, xB) + pad, Math.min(zA, zB) + pad,
                    Math.max(xA, xB) - pad, Math.max(zA, zB) - pad, GRAND_FELT_Y, SOLID, color);
        }
    }

    private static void drawGrandChips(Mesh details, RouletteBoardGeometry geometry,
                                       List<CasinoBlockEntity.WorldChip> chips, int winningPocket) {
        if (chips.isEmpty()) {
            return;
        }
        Pocket winner = winningPocket >= 0 && winningPocket < POCKET_CACHE.length
                ? POCKET_CACHE[winningPocket] : null;
        for (CasinoBlockEntity.WorldChip chip : chips) {
            RouletteBoardGeometry.Anchor anchor = geometry.anchor(chip.betId());
            if (anchor == null) {
                continue;
            }
            if (winner != null && !anchor.bet().covers(winner)) {
                continue;
            }
            float cx = grandFeltX(anchor.nx());
            float cz = grandFeltZ(anchor.ny());
            // Slight deterministic offset per player color so shared-zone chips remain visible
            float spread = (chip.colorIndex() % 4 - 1.5F) * 0.018F;
            cx += spread;
            MoneyFormat.ChipStack stack = MoneyFormat.decomposeChips(chip.amount(), 6);
            int ring = PLAYER_RINGS[Math.floorMod(chip.colorIndex(), PLAYER_RINGS.length)];
            int visible = stack.denominations().size();
            for (int layer = 0; layer < visible; layer++) {
                int denomIdx = stack.denominations().get(visible - 1 - layer);
                int fill = CHIP_FILLS[Math.max(0, Math.min(CHIP_FILLS.length - 1, denomIdx))];
                float y0 = GRAND_FELT_Y + 0.004F + layer * 0.022F;
                float y1 = y0 + 0.018F;
                details.box(cx - 0.044F, y0, cz - 0.044F, cx + 0.044F, y1, cz + 0.044F, ring);
                details.top(cx - 0.032F, cz - 0.032F, cx + 0.032F, cz + 0.032F, y1 + 0.001F, SOLID, fill);
            }
        }
    }

    private static void drawEmissiveHistoryBoard(Mesh emissive, List<Integer> history) {
        float boardZ = 1.864F;
        // 3 columns x 4 rows of bright emissive pills (up to 12 results)
        int cols = 3;
        int rows = 4;
        float left = -1.46F;
        float top = 1.66F;
        float cellW = 0.30F;
        float cellH = 0.20F;
        for (int i = 0; i < Math.min(history.size(), cols * rows); i++) {
            int num = history.get(i);
            if (num < 0 || num > Pocket.DOUBLE_ZERO.number()) {
                continue;
            }
            Pocket pocket = POCKET_CACHE[num];
            int col = i % cols;
            int row = i / cols;
            float x0 = left + col * cellW;
            float x1 = x0 + cellW - 0.03F;
            float y1 = top - row * cellH;
            float y0 = y1 - cellH + 0.03F;
            int bg = switch (pocket.color()) {
                case RED -> 0xffcc3952;
                case BLACK -> 0xff282b3e;
                case GREEN -> 0xff259467;
            };
            int border = i == 0 ? BRIGHT_GOLD : GOLD;
            emissive.front(x0, y0, x1, y1, boardZ, SOLID, border);
            emissive.front(x0 + 0.012F, y0 + 0.012F, x1 - 0.012F, y1 - 0.012F, boardZ - 0.002F, SOLID, bg);
            drawEmissiveLabel(emissive, pocket.uiLabel(), (x0 + x1) * 0.5F, (y0 + y1) * 0.5F, boardZ - 0.005F);
        }
    }

    private static void drawEmissiveLabel(Mesh emissive, String digits, float centerX, float centerY, float z) {
        float px = 0.020F;
        int len = digits.length();
        float totalW = (len * 4 - 1) * px;
        float startX = centerX + totalW * 0.5F;
        float topY = centerY + 2.5F * px;
        for (int idx = 0; idx < len; idx++) {
            int d = digits.charAt(idx) - '0';
            if (d < 0 || d > 9) {
                continue;
            }
            String mask = PIXEL_DIGITS[d];
            float dx = startX - idx * 4 * px;
            for (int bit = 0; bit < 15; bit++) {
                if (mask.charAt(bit) == '1') {
                    int bx = bit % 3;
                    int by = bit / 3;
                    float x1 = dx - bx * px;
                    float x0 = x1 - px;
                    float y1 = topY - by * px;
                    float y0 = y1 - px;
                    emissive.front(x0, y0, x1, y1, z, SOLID, 0xfffff6dc);
                }
            }
        }
    }

    private static void grandMascot(Mesh mesh, boolean american, float activity, float time) {
        float base = 0.78F;
        float centerX = -2.35F;
        float z = 1.84F;
        float lift = Mth.lerp(activity, Mth.sin(time) * .012F, Mth.sin(time * 4) * .03F);
        int coat = american ? 0xff344e64 : 0xff5e3552;
        mesh.box(centerX - .13F, base, z, centerX + .13F, base + .04F, z + .18F, GOLD);
        mesh.box(centerX - .08F, base + .04F, z + .03F, centerX + .08F, base + .16F, z + .15F, coat);
        float arm = base + .09F + lift;
        mesh.box(centerX - .12F, arm, z + .03F, centerX - .08F, arm + .065F, z + .12F, coat);
        mesh.box(centerX + .08F, arm, z + .03F, centerX + .12F, arm + .065F, z + .12F, coat);
        float head = base + .15F + lift;
        mesh.box(centerX - .10F, head, z + .01F, centerX + .10F, head + .19F, z + .17F, DARK);
        mesh.front(centerX - .098F, head + .002F, centerX + .098F, head + .188F, z + .008F, FACE, WHITE);
        mesh.box(centerX - .09F, head + .188F, z + .02F, centerX - .04F, head + .23F, z + .095F, GOLD);
        mesh.box(centerX + .04F, head + .188F, z + .02F, centerX + .09F, head + .23F, z + .095F, GOLD);
    }

    @Override
    public boolean shouldRenderOffScreen(CasinoBlockEntity table) {
        return table.isGrand();
    }

    @Override
    public int getViewDistance() {
        return RENDER_DISTANCE_BLOCKS;
    }

    private static void reelWindows(Mesh details) {
        for (int reel = 0; reel < ReelAnimation.REELS; reel++) {
            float minX = reelX(reel);
            details.front(minX, .522F, minX + .174F, .713F, .157F, SOLID, 0xffe4caab);
        }
    }

    private static float reelX(int reel) {
        return .224F + .185F * (ReelAnimation.REELS - 1 - reel);
    }

    private static void reels(Mesh symbols, int phase, int result, float progress) {
        for (int reel = 0; reel < ReelAnimation.REELS; reel++) {
            float minX = reelX(reel);
            float maxX = minX + .174F;
            ReelAnimation.Frame frame = ReelAnimation.frame(reel, phase, result, progress);
            if (frame.rolling()) {
                for (int row = -1; row <= 1; row++) {
                    float y = .553F + (frame.offset() - row) * .15F;
                    reelSymbol(symbols, minX, maxX, y, SYMBOLS[frame.symbol(row)]);
                }
            } else {
                reelSymbol(symbols, minX, maxX, .553F, SYMBOLS[frame.symbol(0)]);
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
                              boolean american, int phase, int result, float spinProgress,
                              float cx, float cz, float radius, float y) {
        int wheelSize = american ? 38 : 37;
        int index = phase != 0 && result >= 0 && result < POCKET_CACHE.length
                ? (american ? AMER_WHEEL_INDEX : EURO_WHEEL_INDEX)[result] : 0;
        float target = 360F * index / wheelSize;
        float spin = phase == 1 ? (4 * 360F + target) * easeOut(spinProgress) : target;
        pose.pushPose();
        pose.translate(cx, 0, cz);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        Mesh wheel = new Mesh(pose, buffers.getBuffer(american ? AMERICAN_WHEEL : EUROPEAN_WHEEL), light, overlay);
        wheel.top(-radius, -radius, radius, radius, y, WHEEL, WHITE);
        pose.popPose();
    }

    private static void roulette(Mesh details, int phase, int result, float spinProgress) {
        details.wheelWall(COMPACT_RIM, .75F, .786F, 0xff764b3c);
        details.box(.478F, .768F, .458F, .522F, .821F, .502F, GOLD);
        details.box(.486F, .821F, .466F, .514F, .838F, .494F, 0xffeac886);
        if (phase == 1 || (phase == 2 && result >= 0)) {
            float remaining = phase == 1 ? 1 - easeOut(spinProgress) : 0;
            float radians = -5 * Mth.TWO_PI * remaining;
            float radius = .25F + .054F * remaining;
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

    private static void mascot(Mesh mesh, GameKind kind, float activity, float time) {
        float base = kind == GameKind.SLOTS ? .908F : .753F;
        float centerX = kind == GameKind.SLOTS ? .5F : .43F;
        float z = .715F;
        float lift = Mth.lerp(activity, Mth.sin(time) * .008F, Mth.sin(time * 4) * .02F);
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

    private static float easeOut(float progress) {
        float remaining = 1 - Mth.clamp(progress, 0, 1);
        return 1 - remaining * remaining * remaining;
    }

    private static RimSegment[] makeRim(float cx, float cz, float radius) {
        RimSegment[] rim = new RimSegment[32];
        for (int segment = 0; segment < rim.length; segment++) {
            float start = Mth.TWO_PI * segment / rim.length;
            float end = Mth.TWO_PI * (segment + 1) / rim.length;
            float middle = (start + end) / 2;
            rim[segment] = new RimSegment(cx + radius * Mth.sin(start), cz - radius * Mth.cos(start),
                    cx + radius * Mth.sin(end), cz - radius * Mth.cos(end), Mth.sin(middle), -Mth.cos(middle));
        }
        return rim;
    }

    private record RimSegment(float x0, float z0, float x1, float z1, float nx, float nz) {}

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

        private void wheelWall(RimSegment[] rim, float y0, float y1, int color) {
            for (RimSegment segment : rim) {
                solid(segment.x0(), y0, segment.z0(), segment.nx(), 0, segment.nz(), color);
                solid(segment.x1(), y0, segment.z1(), segment.nx(), 0, segment.nz(), color);
                solid(segment.x1(), y1, segment.z1(), segment.nx(), 0, segment.nz(), color);
                solid(segment.x0(), y1, segment.z0(), segment.nx(), 0, segment.nz(), color);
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
