package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.v3.core.MinigameId;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/**
 * Root BlockEntity for Grand V3 free-points minigame multiblocks.
 * Allocates its {@link MinigameSession} lazily so idle tables have zero tick and zero memory overhead.
 * Synchronizes typed {@link GrandVisualState} (V3.1 contract v2) additively alongside legacy visual fields.
 */
public final class MinigameBlockEntity extends BlockEntity {
    private static final double INTERACTION_RANGE_SQUARED = 144.0; // 12 blocks covers 7x5 grand tables cleanly
    private static final int NBT_VERSION = 2;

    private MinigameSession session;
    private GrandVisualState visualState;
    private long visualSequence;
    private int visualPhase;
    private int visualTicks;
    private int visualResult = -1;
    private int visualAux;
    private int visualDuration;

    public MinigameBlockEntity(BlockPos pos, BlockState state) {
        super(MinigameBlocks.MINIGAME_TABLE_ENTITY, pos, state);
        this.visualState = GrandVisualState.idle(resolveGameId(state), "", 0L, 0L);
    }

    private static String resolveGameId(BlockState state) {
        if (state != null && state.getBlock() instanceof GrandMinigameBlock block) {
            return block.minigameId().id();
        }
        return "coin_flip";
    }

    public MinigameId minigameId() {
        return ((GrandMinigameBlock) getBlockState().getBlock()).minigameId();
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

    public static boolean inRange(ServerPlayer player, BlockPos rootPos) {
        return player != null && !player.isRemoved() && player.isAlive()
                && player.distanceToSqr(Vec3.atCenterOf(rootPos)) <= INTERACTION_RANGE_SQUARED;
    }

    public void interact(ServerPlayer player, int preferredSeat) {
        if (!(level instanceof ServerLevel serverLevel) || player.serverLevel() != serverLevel
                || player.isSpectator() || !inRange(player, worldPosition)) {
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
        if (session != null && level instanceof ServerLevel serverLevel && player.serverLevel() == serverLevel) {
            session.onAction(player, action);
        }
    }

    public MinigameSnapshotPayload snapshotFor(ServerPlayer player) {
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
            visualTicks = Math.min(visualTicks + 1, GrandVisualState.MAX_VISUAL_TICKS);
        }
    }

    public void updateVisual(int phase, int result, int aux, int duration) {
        int clampedPhase = Math.clamp(phase, 0, 3);
        int clampedDuration = Math.clamp(duration, 0, GrandVisualState.MAX_VISUAL_DURATION);
        String state = switch (clampedPhase) {
            case 0 -> GrandVisualState.STATE_IDLE;
            case 1 -> GrandVisualState.STATE_PLAYING;
            case 2 -> GrandVisualState.STATE_ANIMATING;
            default -> GrandVisualState.STATE_SHOWING;
        };
        String event = clampedPhase == 0 ? GrandVisualState.EVENT_IDLE : GrandVisualState.EVENT_ROUND_START;
        GrandVisualState next = new GrandVisualState(
                GrandVisualState.CONTRACT_VERSION,
                minigameId().id(),
                session == null ? "" : session.sessionId().toString(),
                session == null || session.roundId() == null ? "" : session.roundId().toString(),
                session == null ? 0L : session.revision(),
                visualSequence + 1L,
                state,
                event,
                clampedPhase,
                0,
                clampedDuration,
                result,
                aux,
                List.of(),
                Map.of(),
                Map.of()
        );
        updateVisual(next);
    }

    public void updateVisual(GrandVisualState state) {
        if (state == null) {
            return;
        }
        // Avoid redundant packets when already idle and transitioning to idle again
        if (GrandVisualState.STATE_IDLE.equals(state.state()) && GrandVisualState.STATE_IDLE.equals(visualState.state())
                && visualPhase == 0 && state.visualPhase() == 0) {
            return;
        }
        visualSequence++;
        int resolvedTicks = Math.clamp(state.visualTicks(), 0, GrandVisualState.MAX_VISUAL_TICKS);
        GrandVisualState stamped = new GrandVisualState(
                GrandVisualState.CONTRACT_VERSION,
                minigameId().id(),
                state.sessionId().isEmpty() && session != null ? session.sessionId().toString() : state.sessionId(),
                state.roundId().isEmpty() && session != null && session.roundId() != null
                        ? session.roundId().toString() : state.roundId(),
                state.revision() == 0L && session != null ? session.revision() : state.revision(),
                visualSequence,
                state.state(),
                state.event(),
                state.visualPhase(),
                resolvedTicks,
                state.visualDuration(),
                state.visualResult(),
                state.visualAux(),
                state.publicCards(),
                state.ints(),
                state.strings()
        );
        GrandVisualState previousState = visualState;
        visualState = stamped;
        visualPhase = stamped.visualPhase();
        visualTicks = resolvedTicks;
        visualResult = stamped.visualResult();
        visualAux = stamped.visualAux();
        visualDuration = stamped.visualDuration();
        if (level instanceof ServerLevel serverLevel) {
            CasinoEffects.playGrandTransition(serverLevel, worldPosition, previousState, stamped);
            BlockState blockState = getBlockState();
            serverLevel.sendBlockUpdated(worldPosition, blockState, blockState, Block.UPDATE_CLIENTS);
        }
    }

    public CasinoSeat mount(ServerPlayer player, int seatIndex) {
        if (!(level instanceof ServerLevel serverLevel) || player.serverLevel() != serverLevel
                || player.isPassenger() || player.isSpectator()) {
            return null;
        }
        GrandMinigameBlock block = (GrandMinigameBlock) getBlockState().getBlock();
        Direction facing = getBlockState().getValue(GrandMinigameBlock.FACING);
        Vec3 seatPos = block.spec().seatWorldPos(worldPosition, facing, seatIndex);
        boolean fallbackSeat = false;
        if (seatPos == null) {
            seatPos = findPerimeterSeatPos(serverLevel, block, facing, seatIndex);
            if (seatPos == null) {
                return null;
            }
            fallbackSeat = true;
        }
        if (!isSeatPosAvailable(serverLevel, seatPos, fallbackSeat)) {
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

    private Vec3 findPerimeterSeatPos(ServerLevel level, GrandMinigameBlock block, Direction facing, int seatIndex) {
        int minX = 0, maxX = 0, minZ = 0, maxZ = 0;
        for (BlockPos off : block.spec().offsets(facing).values()) {
            if (off.getX() < minX) minX = off.getX();
            if (off.getX() > maxX) maxX = off.getX();
            if (off.getZ() < minZ) minZ = off.getZ();
            if (off.getZ() > maxZ) maxZ = off.getZ();
        }
        java.util.List<BlockPos> candidates = new java.util.ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            candidates.add(worldPosition.offset(x, 0, minZ - 1));
        }
        for (int x = minX; x <= maxX; x++) {
            candidates.add(worldPosition.offset(x, 0, maxZ + 1));
        }
        for (int z = minZ; z <= maxZ; z++) {
            candidates.add(worldPosition.offset(minX - 1, 0, z));
            candidates.add(worldPosition.offset(maxX + 1, 0, z));
        }
        if (candidates.isEmpty()) {
            return null;
        }
        int start = Math.floorMod(seatIndex, candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            BlockPos cell = candidates.get((start + i) % candidates.size());
            Vec3 pos = new Vec3(cell.getX() + 0.5, worldPosition.getY() + 0.02, cell.getZ() + 0.5);
            if (isSeatPosAvailable(level, pos, true)) {
                return pos;
            }
        }
        return null;
    }

    private static boolean isSeatPosAvailable(ServerLevel serverLevel, Vec3 seatPos, boolean requireEmptyFeet) {
        BlockPos feetPos = BlockPos.containing(seatPos.x, seatPos.y, seatPos.z);
        BlockPos headPos = BlockPos.containing(seatPos.x, seatPos.y + 1.0, seatPos.z);
        if (!serverLevel.isLoaded(feetPos) || !serverLevel.isLoaded(headPos)
                || (requireEmptyFeet && !serverLevel.getBlockState(feetPos).getCollisionShape(serverLevel, feetPos).isEmpty())
                || !serverLevel.getBlockState(headPos).getCollisionShape(serverLevel, headPos).isEmpty()) {
            return false;
        }
        AABB seatBox = new AABB(seatPos.x - 0.35, seatPos.y - 0.25, seatPos.z - 0.35,
                seatPos.x + 0.35, seatPos.y + 0.5, seatPos.z + 0.35);
        for (CasinoSeat existing : serverLevel.getEntitiesOfClass(CasinoSeat.class, seatBox)) {
            if (existing.isVehicle()) {
                return false;
            }
            existing.discard();
        }
        return true;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("V3Version", NBT_VERSION);
        visualState.withTicks(visualTicks).writeToTag(tag);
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
        String gameId = resolveGameId(getBlockState());
        if (version < 1 || version > NBT_VERSION) {
            resetVisualLocal(gameId);
            return;
        }
        GrandVisualState decoded = GrandVisualState.readFromTag(tag, gameId);
        visualState = decoded;
        visualSequence = decoded.sequence();
        visualPhase = decoded.visualPhase();
        visualTicks = decoded.visualTicks();
        visualResult = decoded.visualResult();
        visualAux = decoded.visualAux();
        visualDuration = decoded.visualDuration();
    }

    private void resetVisualLocal(String gameId) {
        visualState = GrandVisualState.idle(gameId, "", 0L, 0L);
        visualSequence = 0L;
        visualPhase = 0;
        visualTicks = 0;
        visualResult = -1;
        visualAux = 0;
        visualDuration = 0;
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
