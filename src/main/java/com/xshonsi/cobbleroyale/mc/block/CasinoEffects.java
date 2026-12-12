package com.xshonsi.cobbleroyale.mc.block;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import com.xshonsi.cobbleroyale.config.CasinoConfig;
import com.xshonsi.cobbleroyale.game.common.GameKind;
import com.xshonsi.cobbleroyale.mc.block.grand.GrandVisualState;
import com.xshonsi.cobbleroyale.service.table.CasinoServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

public final class CasinoEffects {
    private static final SoundEvent ROOM_MUSIC = register("royale_room");
    private static final SoundEvent REELS = register("slots_turn");
    private static final SoundEvent WHEEL = register("wheel_turn");
    private static final SoundEvent DEAL = register("cards_deal");
    private static final SoundEvent END = register("round_end");
    private static final SoundEvent UI_CLICK = register("ui_click");
    private static final SoundEvent CHIP_PLACE = register("chip_place");
    private static final SoundEvent CARD_FLIP = register("card_flip");
    private static final SoundEvent DICE_ROLL = register("dice_roll");
    private static final SoundEvent COIN_FLIP = register("coin_flip");
    private static final SoundEvent MINE_GEM = register("mine_gem");
    private static final SoundEvent MINE_HAZARD = register("mine_hazard");
    private static final SoundEvent CRASH_LAUNCH = register("crash_launch");
    private static final SoundEvent CRASH_CASHOUT = register("crash_cashout");
    private static final SoundEvent LIMBO_PULSE = register("limbo_pulse");
    private static final SoundEvent WIN_FANFARE = register("win_fanfare");

    private CasinoEffects() {}

    public static void initialize() {}

    public static SoundEvent roomMusic() {
        return ROOM_MUSIC;
    }

    public static void play(ServerLevel level, BlockPos pos, GameKind game, int visualPhase) {
        float volume = resolvedVolume(level);
        if (visualPhase == 1) {
            if (volume > 0.0F) {
                SoundEvent sound = switch (game) {
                    case SLOTS -> REELS;
                    case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> WHEEL;
                    case BLACKJACK, POKER -> DEAL;
                };
                level.playSound(null, pos, sound, SoundSource.BLOCKS, volume, 1.0F);
            }
            ParticleOptions startFx = switch (game) {
                case SLOTS -> ParticleTypes.ELECTRIC_SPARK;
                case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> ParticleTypes.GLOW;
                case BLACKJACK, POKER -> ParticleTypes.WAX_ON;
            };
            level.sendParticles(startFx, pos.getX() + .5, pos.getY() + 1.08,
                    pos.getZ() + .5, 5, .24, .08, .24, .04);
        } else if (visualPhase == 2) {
            if (volume > 0.0F) {
                SoundEvent sound = (game == GameKind.BLACKJACK || game == GameKind.POKER) ? CARD_FLIP : END;
                level.playSound(null, pos, sound, SoundSource.BLOCKS, volume * 0.9F, 1.0F);
            }
            ParticleOptions endFx = switch (game) {
                case SLOTS -> ParticleTypes.WAX_ON;
                case EUROPEAN_ROULETTE, AMERICAN_ROULETTE -> ParticleTypes.END_ROD;
                case BLACKJACK, POKER -> ParticleTypes.ENCHANT;
            };
            level.sendParticles(endFx, pos.getX() + .5, pos.getY() + 1.08,
                    pos.getZ() + .5, 6, .24, .08, .24, .06);
        }
    }

    /**
     * Bounded, event-driven elemental Pokémon VFX & original sound cues for all 12 Grand expansion tables.
     * Fires strictly on authoritative visual transitions (zero particles or audio on idle tables).
     */
    public static void playGrandTransition(ServerLevel level, BlockPos pos,
                                           GrandVisualState previous, GrandVisualState next) {
        if (next == null || next.isIdleOrCancelled()) {
            return;
        }
        String prevState = previous == null ? GrandVisualState.STATE_IDLE : previous.state();
        String nextState = next.state();
        String prevEvent = previous == null ? "" : previous.event();
        String nextEvent = next.event();
        boolean enteredPlaying = GrandVisualState.STATE_PLAYING.equals(nextState)
                && !GrandVisualState.STATE_PLAYING.equals(prevState);
        boolean enteredShowing = next.isShowing() && (previous == null || !previous.isShowing());
        boolean eventChanged = !nextEvent.equals(prevEvent);
        if (!enteredPlaying && !enteredShowing && !eventChanged) {
            return;
        }
        float volume = resolvedVolume(level);
        String game = next.gameId();
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 1.12;
        double cz = pos.getZ() + 0.5;

        if ("mines".equals(game)) {
            int prevSafe = previous == null ? 0 : previous.intField("revealed_safe_mask", 0);
            int nextSafe = next.intField("revealed_safe_mask", 0);
            int hazard = next.intField("revealed_hazard_mask", 0);
            if (enteredShowing && hazard != 0) {
                playIfAudible(level, pos, MINE_HAZARD, volume * 0.95F, 1.0F);
                level.sendParticles(ParticleTypes.SMOKE, cx, cy, cz, 7, 0.35, 0.12, 0.35, 0.03);
            } else if (nextSafe != prevSafe && nextSafe != 0) {
                playIfAudible(level, pos, MINE_GEM, volume * 0.85F, 1.05F);
                level.sendParticles(ParticleTypes.GLOW, cx, cy, cz, 6, 0.35, 0.12, 0.35, 0.04);
            }
            return;
        }
        if ("crash".equals(game)) {
            if (enteredPlaying) {
                playIfAudible(level, pos, CRASH_LAUNCH, volume * 0.9F, 1.0F);
                level.sendParticles(ParticleTypes.FLAME, cx, cy + 0.2, cz, 6, 0.25, 0.10, 0.25, 0.04);
            } else if (enteredShowing) {
                boolean busted = "crashed".equals(next.stringField("finish_reason", ""));
                playIfAudible(level, pos, busted ? MINE_HAZARD : CRASH_CASHOUT, volume * 0.9F, 1.0F);
                level.sendParticles(busted ? ParticleTypes.SMOKE : ParticleTypes.FIREWORK,
                        cx, cy + 0.3, cz, 6, 0.28, 0.14, 0.28, 0.05);
            }
            return;
        }
        if (enteredShowing) {
            SoundEvent cue = switch (game) {
                case "coin_flip" -> COIN_FLIP;
                case "chuck_a_luck" -> DICE_ROLL;
                case "limbo" -> LIMBO_PULSE;
                case "boule" -> WHEEL;
                case "hilo", "red_dog", "andar_bahar", "stud", "omaha" -> CARD_FLIP;
                default -> WIN_FANFARE;
            };
            playIfAudible(level, pos, cue, volume * 0.88F, 1.0F);
            ParticleOptions fx = switch (game) {
                case "chuck_a_luck" -> ParticleTypes.ELECTRIC_SPARK;
                case "red_dog", "fan_tan" -> ParticleTypes.FLAME;
                case "limbo", "omaha", "andar_bahar" -> ParticleTypes.WITCH;
                case "boule" -> ParticleTypes.GLOW;
                default -> ParticleTypes.WAX_ON;
            };
            level.sendParticles(fx, cx, cy, cz, 6, 0.30, 0.10, 0.30, 0.04);
        } else if (enteredPlaying) {
            SoundEvent cue = switch (game) {
                case "hilo", "red_dog", "andar_bahar", "stud", "omaha" -> DEAL;
                case "chuck_a_luck" -> DICE_ROLL;
                case "coin_flip" -> COIN_FLIP;
                case "limbo" -> LIMBO_PULSE;
                case "boule" -> WHEEL;
                default -> CHIP_PLACE;
            };
            playIfAudible(level, pos, cue, volume * 0.78F, 1.0F);
        }
    }

    private static void playIfAudible(ServerLevel level, BlockPos pos, SoundEvent sound, float volume, float pitch) {
        if (volume > 0.0F) {
            level.playSound(null, pos, sound, SoundSource.BLOCKS, volume, pitch);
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
