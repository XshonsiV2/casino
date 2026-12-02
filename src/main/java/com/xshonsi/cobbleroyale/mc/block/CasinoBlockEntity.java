package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import com.xshonsi.cobbleroyale.mc.net.TableAction;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import com.xshonsi.cobbleroyale.service.table.TableSession;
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

public final class CasinoBlockEntity extends BlockEntity {
    private static final double INTERACTION_RANGE_SQUARED = 64.0;
    private TableSession session;
    private int visualPhase;
    private int visualTicks;
    private int visualResult = -1;
    private int visualDuration;

    public CasinoBlockEntity(BlockPos pos, BlockState state) {
        super(CasinoBlocks.TABLE_ENTITY, pos, state);
    }

    public GameKind kind() {
        return ((CasinoBlock) getBlockState().getBlock()).kind();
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

    public static boolean inRange(ServerPlayer player, BlockPos pos) {
        return !player.isRemoved() && player.isAlive() && player.distanceToSqr(Vec3.atCenterOf(pos))
                <= INTERACTION_RANGE_SQUARED;
    }

    public void interact(ServerPlayer player) {
        if (!(level instanceof ServerLevel serverLevel) || !inRange(player, worldPosition)) {
            return;
        }
        CasinoServer runtime = CobbleRoyale.runtime(serverLevel.getServer());
        if (runtime != null) {
            if (session == null) {
                session = new TableSession(this, serverLevel, runtime);
            }
            session.interact(player);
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
        Vec3 center = Vec3.atCenterOf(worldPosition);
        double angle = Math.toRadians(facing.toYRot()) + Math.PI * 2 * seatIndex / seatCount;
        CasinoSeat seat = new CasinoSeat(CasinoBlocks.SEAT_ENTITY, serverLevel);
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
        return tag;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        visualPhase = tag.getInt("VisualPhase");
        visualTicks = tag.getInt("VisualTicks");
        visualResult = tag.contains("VisualResult") ? tag.getInt("VisualResult") : -1;
        visualDuration = tag.getInt("VisualDuration");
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
