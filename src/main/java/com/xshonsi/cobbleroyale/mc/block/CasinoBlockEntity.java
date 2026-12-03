package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.game.roulette.Bet;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandClassicGameBlock;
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
import net.minecraft.world.phys.Vec3;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

public final class CasinoBlockEntity extends BlockEntity {
    public record WorldChip(String betId, int colorIndex, BigInteger amount) {}

    private static final double INTERACTION_RANGE_SQUARED = 100.0;
    private TableSession session;
    private int visualPhase;
    private int visualTicks;
    private int visualResult = -1;
    private int visualDuration;
    private List<WorldChip> rouletteChips = List.of();
    private List<Integer> rouletteHistory = List.of();
    private int[] cachedHistoryArray = new int[0];
    private boolean practiceMode;

    public CasinoBlockEntity(BlockPos pos, BlockState state) {
        super(CasinoBlocks.TABLE_ENTITY, pos, state);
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

    public int visualPhase() {
        return visualPhase;
    }

    public int visualTicks() {
        return visualTicks;
    }

    public int visualResult() {
        return visualResult;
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
        if (!(level instanceof ServerLevel serverLevel) || !inRange(player, worldPosition)) {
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
        if (session != null) {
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
        if (visualPhase == phase && visualResult == result) {
            return;
        }
        visualPhase = phase;
        visualTicks = 0;
        visualResult = result;
        visualDuration = duration;
        if (level instanceof ServerLevel serverLevel) {
            BlockState state = getBlockState();
            serverLevel.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
            CasinoEffects.play(serverLevel, worldPosition, kind(), phase);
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
            if (!serverLevel.getBlockState(headPos).getCollisionShape(serverLevel, headPos).isEmpty()) {
                return null;
            }
            boolean hasStoolBlock = serverLevel.getBlockState(stoolPos).getBlock() instanceof GrandRouletteBlock;
            Vec3 stoolCenter = Vec3.atCenterOf(stoolPos);
            seat.setPos(stoolCenter.x, stoolPos.getY() + (hasStoolBlock ? 0.42 : 0.02), stoolCenter.z);
            if (!serverLevel.addFreshEntity(seat) || !player.startRiding(seat, true)) {
                seat.discard();
                return null;
            }
            return seat;
        }
        Vec3 center = Vec3.atCenterOf(worldPosition);
        double angle = Math.toRadians(facing.toYRot()) + Math.PI * 2 * seatIndex / seatCount;
        seat.setPos(center.x - Math.sin(angle) * 1.32, worldPosition.getY() + 0.02,
                center.z + Math.cos(angle) * 1.32);
        if (!serverLevel.noCollision(player, player.getBoundingBox().move(seat.position().subtract(player.position())))
                || !serverLevel.addFreshEntity(seat) || !player.startRiding(seat, true)) {
            seat.discard();
            return null;
        }
        return seat;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("VisualPhase", visualPhase);
        tag.putInt("VisualTicks", visualTicks);
        tag.putInt("VisualResult", visualResult);
        tag.putInt("VisualDuration", visualDuration);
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
        visualPhase = Math.clamp(tag.getInt("VisualPhase"), 0, 2);
        visualTicks = Math.clamp(tag.getInt("VisualTicks"), 0, 20_000);
        visualResult = tag.contains("VisualResult") ? tag.getInt("VisualResult") : -1;
        visualDuration = Math.clamp(tag.getInt("VisualDuration"), 0, 12_000);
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
