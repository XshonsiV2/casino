package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

public final class CasinoEffects {
    private static final SoundEvent REELS = register("slots_turn");
    private static final SoundEvent WHEEL = register("wheel_turn");
    private static final SoundEvent DEAL = register("cards_deal");
    private static final SoundEvent END = register("round_end");

    private CasinoEffects() {}

    public static void initialize() {}

    public static void play(ServerLevel level, BlockPos pos, GameKind game, int visualPhase) {
        if (visualPhase == 1) {
            SoundEvent sound = switch (game) {
                case SLOTS -> REELS;
                case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> WHEEL;
                case BLACKJACK, POKER -> DEAL;
            };
            level.playSound(null, pos, sound, SoundSource.BLOCKS, .5F, 1);
        } else if (visualPhase == 2) {
            level.playSound(null, pos, END, SoundSource.BLOCKS, .45F, 1);
            level.sendParticles(ParticleTypes.ENCHANT, pos.getX() + .5, pos.getY() + 1.04,
                    pos.getZ() + .5, 6, .22, .06, .22, .08);
        }
    }

    private static SoundEvent register(String path) {
        ResourceLocation id = CobbleRoyale.id(path);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createFixedRangeEvent(id, 10));
    }
}
