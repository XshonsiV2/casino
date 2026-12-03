package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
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
    private static final SoundEvent UI_CLICK = register("ui_click");
    private static final SoundEvent CHIP_PLACE = register("chip_place");
    private static final SoundEvent CARD_FLIP = register("card_flip");

    private CasinoEffects() {}

    public static void initialize() {}

    public static void play(ServerLevel level, BlockPos pos, GameKind game, int visualPhase) {
        float volume = resolvedVolume(level);
        if (visualPhase == 1 && volume > 0.0F) {
            SoundEvent sound = switch (game) {
                case SLOTS -> REELS;
                case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> WHEEL;
                case BLACKJACK, POKER -> DEAL;
            };
            level.playSound(null, pos, sound, SoundSource.BLOCKS, volume, 1.0F);
        } else if (visualPhase == 2) {
            if (volume > 0.0F) {
                SoundEvent sound = (game == GameKind.BLACKJACK || game == GameKind.POKER) ? CARD_FLIP : END;
                level.playSound(null, pos, sound, SoundSource.BLOCKS, volume * 0.9F, 1.0F);
            }
            level.sendParticles(ParticleTypes.ENCHANT, pos.getX() + .5, pos.getY() + 1.04,
                    pos.getZ() + .5, 6, .22, .06, .22, .08);
        }
    }

    public static void playChipPlace(ServerLevel level, BlockPos pos) {
        float volume = resolvedVolume(level);
        if (volume > 0.0F) {
            level.playSound(null, pos, CHIP_PLACE, SoundSource.BLOCKS, volume * 0.75F, 1.0F);
        }
    }

    public static SoundEvent uiClick() {
        return UI_CLICK;
    }

    private static float resolvedVolume(ServerLevel level) {
        CasinoServer runtime = CobbleRoyale.runtime(level.getServer());
        if (runtime == null) {
            return 0.5F;
        }
        CasinoConfig config = runtime.config();
        return config.soundEnabled() ? config.soundVolume() : 0.0F;
    }

    private static SoundEvent register(String path) {
        ResourceLocation id = CobbleRoyale.id(path);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createFixedRangeEvent(id, 10));
    }
}
