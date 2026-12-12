package com.xshonsi.cobbleroyale.client.audio;

import com.xshonsi.cobbleroyale.mc.block.CasinoBlockEntity;
import com.xshonsi.cobbleroyale.mc.block.CasinoEffects;
import com.xshonsi.cobbleroyale.mc.block.MinigameBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;

/** One quiet streamed room loop per client. Only loaded chunks are inspected once a second. */
public final class RoyaleRoomAudio {
    private static final int RADIUS = 18;
    private RoomLoop loop;
    private int ticks;

    public void tick(Minecraft client) {
        if (client.level == null || client.player == null) {
            stop(client);
            return;
        }
        if (++ticks % 20 != 0) {
            return;
        }
        if (loop != null && !client.getSoundManager().isActive(loop)) {
            loop = null;
        }
        boolean audible = client.options.getSoundSourceVolume(SoundSource.AMBIENT) > 0
                && isInCasino(client.level, client.player.chunkPosition(), client.player.getX(),
                client.player.getY(), client.player.getZ());
        if (loop == null && audible) {
            loop = new RoomLoop();
            client.getSoundManager().play(loop);
        }
        if (loop != null) {
            loop.inside = audible;
        }
    }

    public void stop(Minecraft client) {
        if (loop != null) {
            client.getSoundManager().stop(loop);
            loop = null;
        }
        ticks = 0;
    }

    private static boolean isInCasino(ClientLevel level, ChunkPos center, double x, double y, double z) {
        int chunkRadius = Math.ceilDiv(RADIUS, 16);
        for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
            for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
                LevelChunk chunk = level.getChunkSource().getChunk(center.x + dx, center.z + dz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                for (var entry : chunk.getBlockEntities().entrySet()) {
                    var position = entry.getKey();
                    if (Math.abs(position.getY() + 0.5 - y) <= 5 && position.distToCenterSqr(x, y, z) <= RADIUS * RADIUS
                            && (entry.getValue() instanceof CasinoBlockEntity || entry.getValue() instanceof MinigameBlockEntity)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static final class RoomLoop extends AbstractTickableSoundInstance {
        private boolean inside = true;

        RoomLoop() {
            super(CasinoEffects.roomMusic(), SoundSource.AMBIENT, RandomSource.create());
            relative = true;
            looping = true;
            attenuation = Attenuation.NONE;
            volume = 0.01F;
        }

        @Override
        public void tick() {
            if (inside) {
                volume = Math.min(0.18F, volume + 0.007F);
            } else {
                volume = Math.max(0.0F, volume - 0.007F);
                if (volume == 0.0F) {
                    stop();
                }
            }
        }
    }
}
