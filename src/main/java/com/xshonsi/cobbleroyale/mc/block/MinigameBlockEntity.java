package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameActionPayload;
import com.xshonsi.cobbleroyale.mc.net.v3.MinigameSnapshotPayload;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import com.xshonsi.cobbleroyale.service.table.MinigameSession;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Root BlockEntity for Grand V3 free-points minigame multiblocks.
 * Allocates its {@link MinigameSession} lazily so idle tables have zero tick and zero memory overhead.
 */
public final class MinigameBlockEntity extends BlockEntity {
    private static final double INTERACTION_RANGE_SQUARED = 144.0; // 12 blocks covers 7x5 grand tables cleanly
    private static final int NBT_VERSION = 1;

    private MinigameSession session;
    private int visualPhase;
    private int visualTicks;
    private int visualResult = -1;
    private int visualAux;
    private int visualDuration;

    public MinigameBlockEntity(BlockPos pos, BlockState state) {
        super(MinigameBlocks.MINIGAME_TABLE_ENTITY, pos, state);
    }

    public MinigameId minigameId() {
        return ((GrandMinigameBlock) getBlockState().getBlock()).minigameId();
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

    public static boolean inRange(ServerPlayer player, BlockPos rootPos) {
        return player != null && !player.isRemoved() && player.isAlive()
                && player.distanceToSqr(Vec3.atCenterOf(rootPos)) <= INTERACTION_RANGE_SQUARED;
    }

    public void interact(ServerPlayer player, int preferredSeat) {
        if (!(level instanceof ServerLevel serverLevel) || !inRange(player, worldPosition)) {
            return;
        }
        CasinoServer runtime = CobbleRoyale.runtime(serverLevel.getServer());
        if (runtime != null) {
            if (session == null) {
                session = new MinigameSession(this, serverLevel, runtime);
            }
            session.interact(player, preferredSeat);
        }
    }

    public void onAction(ServerPlayer player, MinigameActionPayload action) {
        if (session != null) {
            session.onAction(player, action);
        }
    }

    public MinigameSnapshotPayload snapshotFor(ServerPlayer player) {
        return session == null ? null : session.snapshotFor(player, false);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MinigameBlockEntity table) {
        table.advanceVisualClock();
        if (table.session != null) {
            table.session.tick();
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, MinigameBlockEntity table) {
        table.advanceVisualClock();
    }

    private void advanceVisualClock() {
        if (visualPhase != 0) {
            visualTicks = Math.min(visualTicks + 1, 20_000);
        }
    }

    public void updateVisual(int phase, int result, int aux, int duration) {
        int clampedPhase = Math.clamp(phase, 0, 3);
        int clampedDuration = Math.clamp(duration, 0, 12_000);
        if (visualPhase == clampedPhase && visualResult == result && visualAux == aux
                && visualDuration == clampedDuration) {
            return;
        }
        visualPhase = clampedPhase;
        visualTicks = 0;
        visualResult = result;
        visualAux = aux;
        visualDuration = clampedDuration;
        if (level instanceof ServerLevel serverLevel) {
            BlockState state = getBlockState();
            serverLevel.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    public CasinoSeat mount(ServerPlayer player, int seatIndex) {
        if (!(level instanceof ServerLevel serverLevel) || player.isPassenger() || player.isSpectator()) {
            return null;
        }
        GrandMinigameBlock block = (GrandMinigameBlock) getBlockState().getBlock();
        Direction facing = getBlockState().getValue(GrandMinigameBlock.FACING);
        Vec3 seatPos = block.spec().seatWorldPos(worldPosition, facing, seatIndex);
        if (seatPos == null) {
            Vec3 center = Vec3.atCenterOf(worldPosition);
            double angle = Math.toRadians(facing.toYRot()) + Math.PI * 2 * seatIndex / Math.max(1, minigameId().maxSeats());
            seatPos = new Vec3(center.x - Math.sin(angle) * 2.2, worldPosition.getY() + 0.02,
                    center.z + Math.cos(angle) * 2.2);
        }
        BlockPos headPos = BlockPos.containing(seatPos.x, seatPos.y + 1.0, seatPos.z);
        if (!serverLevel.isLoaded(headPos)
                || !serverLevel.getBlockState(headPos).getCollisionShape(serverLevel, headPos).isEmpty()) {
            return null;
        }
        CasinoSeat seat = new CasinoSeat(CasinoBlocks.SEAT_ENTITY, serverLevel);
        seat.setPos(seatPos.x, seatPos.y, seatPos.z);
        if (!serverLevel.addFreshEntity(seat) || !player.startRiding(seat, true)) {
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
        tag.putInt("V3Version", NBT_VERSION);
        tag.putString("GameId", minigameId().id());
        tag.putInt("VisualPhase", visualPhase);
        tag.putInt("VisualTicks", visualTicks);
        tag.putInt("VisualResult", visualResult);
        tag.putInt("VisualAux", visualAux);
        tag.putInt("VisualDuration", visualDuration);
        return tag;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        // Active free V3 rounds cancel cleanly on restart/unload; only version marker is persisted.
        tag.putInt("V3Version", NBT_VERSION);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int version = tag.contains("V3Version") ? tag.getInt("V3Version") : NBT_VERSION;
        if (version < 1 || version > NBT_VERSION) {
            visualPhase = 0;
            visualTicks = 0;
            visualResult = -1;
            visualAux = 0;
            visualDuration = 0;
            return;
        }
        visualPhase = Math.clamp(tag.getInt("VisualPhase"), 0, 3);
        visualTicks = Math.clamp(tag.getInt("VisualTicks"), 0, 20_000);
        visualResult = tag.contains("VisualResult") ? Math.clamp(tag.getInt("VisualResult"), -1, 100_000_000) : -1;
        visualAux = Math.clamp(tag.getInt("VisualAux"), -100_000, 100_000);
        visualDuration = Math.clamp(tag.getInt("VisualDuration"), 0, 12_000);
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
