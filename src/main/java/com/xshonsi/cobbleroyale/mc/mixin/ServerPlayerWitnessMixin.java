package com.xshonsi.cobbleroyale.mc.mixin;

import com.xshonsi.cobbleroyale.service.economy.PlayerWitness;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerWitnessMixin implements PlayerWitness {
    @Unique
    private Witness cobbleroyale$witness = Witness.NONE;

    @Inject(method = "readAdditionalSaveData", at = @At("RETURN"))
    private void cobbleroyale$readWitness(CompoundTag tag, CallbackInfo callback) {
        cobbleroyale$witness = Witness.read(tag);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("RETURN"))
    private void cobbleroyale$writeWitness(CompoundTag tag, CallbackInfo callback) {
        cobbleroyale$witness.write(tag);
    }

    @Inject(method = "restoreFrom", at = @At("RETURN"))
    private void cobbleroyale$restoreWitness(ServerPlayer previous, boolean keepEverything, CallbackInfo callback) {
        cobbleroyale$witness = ((PlayerWitness) previous).cobbleroyale$getWitness();
    }

    @Override
    public Witness cobbleroyale$getWitness() {
        return cobbleroyale$witness;
    }

    @Override
    public void cobbleroyale$setWitness(Witness witness) {
        cobbleroyale$witness = witness;
    }
}
