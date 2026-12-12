package com.xshonsi.cobbleroyale.merchant;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.joml.Vector3f;

import java.util.Locale;

/** Visual-only properties. Purchase prices and Pokémon selection never read this class. */
public enum CapsulePresentation {
    COMMON(0xff7866, 12, SoundEvents.AMETHYST_BLOCK_CHIME, 1.32f),
    UNCOMMON(0x78f0bb, 14, SoundEvents.AMETHYST_BLOCK_CHIME, 1.09f),
    RARE(0x62c5ff, 16, SoundEvents.AMETHYST_BLOCK_CHIME, 0.89f),
    BONUS(0xffafd5, 15, SoundEvents.AMETHYST_BLOCK_CHIME, 1.55f),
    ULTRARARE(0xc09bff, 18, SoundEvents.BEACON_POWER_SELECT, 1.1f),
    LEGENDARY(0xffd479, 22, SoundEvents.PLAYER_LEVELUP, 0.91f);

    private final int color;
    private final int particles;
    private final SoundEvent sound;
    private final float pitch;

    CapsulePresentation(int color, int particles, SoundEvent sound, float pitch) {
        this.color = color;
        this.particles = particles;
        this.sound = sound;
        this.pitch = pitch;
    }

    public int color() {
        return color;
    }

    public String poolId() {
        return name().toLowerCase(Locale.ROOT);
    }

    static CapsulePresentation ofPool(String pool) {
        for (CapsulePresentation tier : values()) {
            if (tier.poolId().equals(pool)) {
                return tier;
            }
        }
        return null;
    }

    void play(ServerLevel level, ServerPlayer player, boolean shiny) {
        var tint = new DustParticleOptions(new Vector3f(
                ((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f), 0.62f);
        var direction = player.getLookAngle();
        double x = player.getX() + direction.x * 1.2;
        double y = player.getEyeY() - 0.25;
        double z = player.getZ() + direction.z * 1.2;
        level.sendParticles(tint, x, y, z, particles, 0.32, 0.24, 0.32, 0.06);
        level.sendParticles(shiny ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.END_ROD,
                x, y, z, shiny ? 8 : 4, 0.24, 0.34, 0.24, 0.05);
        level.playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 0.66f, pitch);
    }
}
