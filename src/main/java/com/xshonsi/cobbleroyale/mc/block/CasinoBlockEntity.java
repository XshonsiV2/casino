package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandClassicGameBlock;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import com.xshonsi.cobbleroyale.service.table.TableSession;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class CasinoBlockEntity extends BlockEntity {
    public record WorldChip(String betId, int colorIndex, BigInteger amount) {}

    private static final double INTERACTION_RANGE_SQUARED = 100.0;
    private TableSession session;
    private GrandVisualState visualState;
    private long visualSequence;
    private int visualPhase;
    private int visualTicks;
    private int visualResult = -1;
    private int visualAux;
    private int visualDuration;
    private List<WorldChip> rouletteChips = List.of();
    private List<Integer> rouletteHistory = List.of();
    private int[] cachedHistoryArray = new int[0];
    private boolean practiceMode;

    public CasinoBlockEntity(BlockPos pos, BlockState state) {
        super(CasinoBlocks.TABLE_ENTITY, pos, state);
        this.visualState = GrandVisualState.idle(resolveGameId(state), "", 0L, 0L);
    }

    private static String resolveGameId(BlockState state) {
        if (state == null) {
            return GameKind.SLOTS.id();
        }
        Block block = state.getBlock();
        if (block instanceof GrandRouletteBlock grand) {
            return grand.kind().id();
        }
        if (block instanceof GrandClassicGameBlock grandClassic) {
            return grandClassic.kind().id();
        }
        if (block instanceof CasinoBlock classic) {
            return classic.kind().id();
        }
        return GameKind.SLOTS.id();
    }

    public GameKind kind() {
        Block block = getBlockState().getBlock();
        if (block instanceof GrandRouletteBlock grand) {
            return grand.kind();
        }
        if (block instanceof GrandClassicGameBlock grandClassic) {
            return grandClassic.kind();
        }
        return ((CasinoBlock) block).kind();
    }

    public boolean isGrand() {
        return getBlockState().getBlock() instanceof GrandRouletteBlock;
    }

    public boolean isGrandClassicV3() {
        return getBlockState().getBlock() instanceof GrandClassicGameBlock;
    }

    public GrandVisualState visualState() {
        return visualState.withTicks(visualTicks);
    }

    /** Last published event. Read the advancing clock separately through {@link #visualTicks()}. */
    public GrandVisualState visualEventState() {
        return visualState;
    }

    public long visualSequence() {
        return visualSequence;
    }

    public int visualPhase() {
        return visualPhase;
    }

    public int visualTicks() {
        return visualTicks;
    }

    public int visualResult() {
        return visualResult;
    }

    public int visualAux() {
        return visualAux;
    }

    public int visualDuration() {
        return visualDuration;
    }

    public List<WorldChip> rouletteChips() {
        return rouletteChips;
    }

    public List<Integer> rouletteHistory() {
        return rouletteHistory;
    }

    public boolean practiceMode() {
        return practiceMode;
    }

    public void setPracticeMode(boolean practiceMode) {
        if (this.practiceMode != practiceMode) {
            this.practiceMode = practiceMode;
            setChanged();
        }
    }

    public com.xshonsi.cobbleroyale.mc.net.TableVisualSnapshot snapshotFor(ServerPlayer player) {
        return session == null ? null : session.snapshotFor(player, false);
    }

    public boolean hasActiveSession() {
        return session != null && session.isActiveForDiagnostics();
    }

    public boolean hasPendingEconomicSettlement() {
        return session != null && session.hasPendingEconomicSettlement();
    }

    public int seatedOccupantCount() {
        return session == null ? 0 : session.seatedCount();
    }

    public void updateRouletteVisual(List<WorldChip> chips, List<Integer> history) {
        List<WorldChip> nextChips = List.copyOf(chips);
        List<Integer> nextHistory = List.copyOf(history);
        if (rouletteChips.equals(nextChips) && rouletteHistory.equals(nextHistory)) {
            return;
        }
        boolean chipsAdded = nextChips.size() > rouletteChips.size();
        boolean historyChanged = !rouletteHistory.equals(nextHistory);
        rouletteChips = nextChips;
        rouletteHistory = nextHistory;
        cachedHistoryArray = toIntArray(nextHistory);
        if (historyChanged) {
            setChanged();
        }
        if (level instanceof ServerLevel serverLevel) {
            BlockState state = getBlockState();
            serverLevel.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
            if (chipsAdded) {
                CasinoEffects.playChipPlace(serverLevel, worldPosition);
            }
        }
    }

    private static int[] toIntArray(List<Integer> list) {
        if (list.isEmpty()) return new int[0];
        int[] out = new int[list.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = list.get(i);
        }
        return out;
    }

    public static boolean inRange(ServerPlayer player, BlockPos pos) {
        return !player.isRemoved() && player.isAlive() && player.distanceToSqr(Vec3.atCenterOf(pos))
                <= INTERACTION_RANGE_SQUARED;
    }

    public void interact(ServerPlayer player) {
        interact(player, -1);
    }

    public void interact(ServerPlayer player, int preferredSeat) {
        if (!(level instanceof ServerLevel serverLevel) || player.serverLevel() != serverLevel
                || player.isSpectator() || !inRange(player, worldPosition)) {
            return;
        }
        CasinoServer runtime = CobbleRoyale.runtime(serverLevel.getServer());
        if (runtime != null) {
            if (session == null) {
                session = new TableSession(this, serverLevel, runtime);
            }
            session.interact(player, preferredSeat);
        }
    }

    public void onAction(ServerPlayer player, TableAction action) {
        if (session != null && level instanceof ServerLevel serverLevel && player.serverLevel() == serverLevel) {
            session.onAction(player, action);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CasinoBlockEntity table) {
        table.advanceVisualClock();
        if (table.session != null) {
            table.session.tick();
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, CasinoBlockEntity table) {
        table.advanceVisualClock();
    }

    private void advanceVisualClock() {
        if (visualPhase != 0) {
            visualTicks = Math.min(visualTicks + 1, 20_000);
        }
    }

    public void visual(int phase, int result) {
        visual(phase, result, 0);
    }

    public void visual(int phase, int result, int duration) {
        if (visualPhase == 0 && phase == 0 && visualResult == result) {
            return;
        }
        String state = switch (phase) {
            case 0 -> GrandVisualState.STATE_IDLE;
            case 1 -> (kind() == GameKind.BLACKJACK || kind() == GameKind.POKER)
                    ? GrandVisualState.STATE_PLAYING : GrandVisualState.STATE_ANIMATING;
            default -> GrandVisualState.STATE_SHOWING;
        };
        String event = switch (phase) {
            case 0 -> GrandVisualState.EVENT_IDLE;
            case 1 -> (kind() == GameKind.BLACKJACK || kind() == GameKind.POKER)
                    ? GrandVisualState.EVENT_CARD_DEAL : GrandVisualState.EVENT_SPIN_START;
            default -> (kind() == GameKind.BLACKJACK || kind() == GameKind.POKER)
                    ? GrandVisualState.EVENT_SHOWDOWN : GrandVisualState.EVENT_SPIN_RESULT;
        };
        updateVisual(new GrandVisualState(
                GrandVisualState.CONTRACT_VERSION,
                kind().id(),
                "",
                "",
                0L,
                visualSequence + 1L,
                state,
                event,
                phase,
                0,
                duration,
                result,
                0,
                List.of(),
                Map.of(),
                Map.of()
        ));
    }

    public void updateVisual(GrandVisualState state) {
        if (state == null) {
            return;
        }
        if (GrandVisualState.STATE_IDLE.equals(state.state()) && GrandVisualState.STATE_IDLE.equals(visualState.state())
                && visualPhase == 0 && state.visualPhase() == 0) {
            return;
        }
        visualSequence++;
        int clampedPhase = Math.clamp(state.visualPhase(), 0, 2);
        int resolvedTicks = Math.clamp(state.visualTicks(), 0, GrandVisualState.MAX_VISUAL_TICKS);
        GrandVisualState stamped = new GrandVisualState(
                GrandVisualState.CONTRACT_VERSION,
                kind().id(),
                state.sessionId(),
                state.roundId(),
                state.revision(),
                visualSequence,
                state.state(),
                state.event(),
                clampedPhase,
                resolvedTicks,
                state.visualDuration(),
                state.visualResult(),
                state.visualAux(),
                state.publicCards(),
                state.ints(),
                state.strings()
        );
        visualState = stamped;
        visualPhase = stamped.visualPhase();
        visualTicks = resolvedTicks;
        visualResult = stamped.visualResult();
        visualAux = stamped.visualAux();
        visualDuration = stamped.visualDuration();
        if (level instanceof ServerLevel serverLevel) {
            BlockState blockState = getBlockState();
            serverLevel.sendBlockUpdated(worldPosition, blockState, blockState, Block.UPDATE_CLIENTS);
            CasinoEffects.play(serverLevel, worldPosition, kind(), visualPhase);
        }
    }

    public CasinoSeat mount(ServerPlayer player, int seatIndex, int seatCount) {
        if (!(level instanceof ServerLevel serverLevel) || player.isPassenger() || player.isSpectator()) {
            return null;
        }
        Direction facing = getBlockState().getValue(CasinoBlock.FACING);
        CasinoSeat seat = new CasinoSeat(CasinoBlocks.SEAT_ENTITY, serverLevel);
        if (getBlockState().getBlock() instanceof GrandClassicGameBlock grandClassic) {
            Vec3 mountPos = grandClassic.spec().seatWorldPos(worldPosition, facing, seatIndex);
            if (mountPos != null) {
                BlockPos headPos = BlockPos.containing(mountPos.x, mountPos.y + 1.0, mountPos.z);
                if (!serverLevel.isLoaded(headPos)
                        || !serverLevel.getBlockState(headPos).getCollisionShape(serverLevel, headPos).isEmpty()) {
                    return null;
                }
                if (hasOccupiedSeatAt(serverLevel, mountPos)) {
                    return null;
                }
                seat.setPos(mountPos.x, mountPos.y, mountPos.z);
                if (!serverLevel.addFreshEntity(seat) || !player.startRiding(seat, true)) {
                    seat.discard();
                    return null;
                }
                return seat;
            }
        }
        if (isGrand()) {
            GrandRoulettePart stool = GrandRoulettePart.stoolForSeat(seatIndex);
            BlockPos stoolPos = worldPosition.offset(stool.offset(facing));
            BlockPos headPos = stoolPos.above();
            if (!serverLevel.isLoaded(stoolPos) || !serverLevel.isLoaded(headPos)
                    || !serverLevel.getBlockState(headPos).getCollisionShape(serverLevel, headPos).isEmpty()) {
                return null;
            }
            boolean hasStoolBlock = serverLevel.getBlockState(stoolPos).getBlock() instanceof GrandRouletteBlock;
            Vec3 stoolCenter = Vec3.atCenterOf(stoolPos);
            Vec3 mountPos = new Vec3(stoolCenter.x, stoolPos.getY() + (hasStoolBlock ? 0.42 : 0.02), stoolCenter.z);
            if (hasOccupiedSeatAt(serverLevel, mountPos)) {
                return null;
            }
            seat.setPos(mountPos.x, mountPos.y, mountPos.z);
            if (!serverLevel.addFreshEntity(seat) || !player.startRiding(seat, true)) {
                seat.discard();
                return null;
            }
            return seat;
        }
        Vec3 center = Vec3.atCenterOf(worldPosition);
        double angle = Math.toRadians(facing.toYRot()) + Math.PI * 2 * seatIndex / seatCount;
        Vec3 compactPos = new Vec3(center.x - Math.sin(angle) * 1.32, worldPosition.getY() + 0.02,
                center.z + Math.cos(angle) * 1.32);
        BlockPos compactBlock = BlockPos.containing(compactPos);
        if (!serverLevel.isLoaded(compactBlock) || hasOccupiedSeatAt(serverLevel, compactPos)) {
            return null;
        }
        seat.setPos(compactPos.x, compactPos.y, compactPos.z);
        if (!serverLevel.noCollision(player, player.getBoundingBox().move(seat.position().subtract(player.position())))
                || !serverLevel.addFreshEntity(seat) || !player.startRiding(seat, true)) {
            seat.discard();
            return null;
        }
        return seat;
    }

    private static boolean hasOccupiedSeatAt(ServerLevel level, Vec3 pos) {
        AABB box = new AABB(pos.x - 0.35, pos.y - 0.25, pos.z - 0.35,
                pos.x + 0.35, pos.y + 0.5, pos.z + 0.35);
        for (CasinoSeat existing : level.getEntitiesOfClass(CasinoSeat.class, box)) {
            if (existing.isVehicle()) {
                return true;
            }
            existing.discard();
        }
        return false;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        visualState.withTicks(visualTicks).writeToTag(tag);
        if (!rouletteChips.isEmpty()) {
            ListTag chipsTag = new ListTag();
            for (WorldChip chip : rouletteChips) {
                CompoundTag entry = new CompoundTag();
                entry.putString("Id", chip.betId());
                entry.putInt("Color", chip.colorIndex());
                entry.putString("Amount", chip.amount().toString());
                chipsTag.add(entry);
            }
            tag.put("RouletteChips", chipsTag);
        }
        if (cachedHistoryArray.length > 0) {
            tag.putIntArray("RouletteHistory", cachedHistoryArray);
        }
        return tag;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (practiceMode) {
            tag.putBoolean("PracticeMode", true);
        }
        if (cachedHistoryArray.length > 0) {
            tag.putIntArray("RouletteHistory", cachedHistoryArray);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        practiceMode = tag.getBoolean("PracticeMode");
        GrandVisualState decoded = GrandVisualState.readFromTag(tag, resolveGameId(getBlockState()));
        int clampedPhase = Math.clamp(decoded.visualPhase(), 0, 2);
        if (clampedPhase != decoded.visualPhase()) {
            decoded = new GrandVisualState(
                    decoded.contractVersion(), decoded.gameId(), decoded.sessionId(), decoded.roundId(),
                    decoded.revision(), decoded.sequence(), decoded.state(), decoded.event(),
                    clampedPhase, decoded.visualTicks(), decoded.visualDuration(),
                    decoded.visualResult(), decoded.visualAux(),
                    decoded.publicCards(), decoded.ints(), decoded.strings()
            );
        }
        visualState = decoded;
        visualSequence = decoded.sequence();
        visualPhase = decoded.visualPhase();
        visualTicks = decoded.visualTicks();
        visualResult = decoded.visualResult();
        visualAux = decoded.visualAux();
        visualDuration = decoded.visualDuration();
        if (tag.contains("RouletteChips", Tag.TAG_LIST)) {
            ListTag chipsTag = tag.getList("RouletteChips", Tag.TAG_COMPOUND);
            int limit = Math.min(chipsTag.size(), TableVisualSnapshot.MAX_ROULETTE_CHIPS);
            List<WorldChip> loaded = new ArrayList<>(limit);
            for (int i = 0; i < limit; i++) {
                CompoundTag entry = chipsTag.getCompound(i);
                String id = entry.getString("Id");
                String amt = entry.getString("Amount");
                if (!id.isEmpty() && TableAction.isPositiveAmount(amt) && isValidBetId(id)) {
                    loaded.add(new WorldChip(id, Math.max(0, Math.min(15, entry.getInt("Color"))), new BigInteger(amt)));
                }
            }
            rouletteChips = List.copyOf(loaded);
        } else {
            rouletteChips = List.of();
        }
        if (tag.contains("RouletteHistory", Tag.TAG_INT_ARRAY)) {
            int[] raw = tag.getIntArray("RouletteHistory");
            int maxPocket = kind() == GameKind.AMERICAN_ROULETTE ? 37 : 36;
            List<Integer> hist = new ArrayList<>(Math.min(raw.length, TableVisualSnapshot.MAX_ROULETTE_HISTORY));
            for (int value : raw) {
                if (hist.size() >= TableVisualSnapshot.MAX_ROULETTE_HISTORY) {
                    break;
                }
                if (value >= 0 && value <= maxPocket) {
                    hist.add(value);
                }
            }
            rouletteHistory = List.copyOf(hist);
            cachedHistoryArray = toIntArray(rouletteHistory);
        } else {
            rouletteHistory = List.of();
            cachedHistoryArray = new int[0];
        }
    }

    private static boolean isValidBetId(String id) {
        try {
            Bet.fromId(id);
            return true;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (session != null) {
            session.close();
            session = null;
        }
    }
}
