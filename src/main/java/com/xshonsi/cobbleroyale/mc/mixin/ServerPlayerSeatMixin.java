package com.xshonsi.cobbleroyale.mc.mixin;

import com.xshonsi.cobbleroyale.mc.entity.CasinoSeat;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerSeatMixin {
    @Inject(method = "addAdditionalSaveData", at = @At("RETURN"))
    private void cobbleroyale$omitTemporarySeat(CompoundTag tag, CallbackInfo callback) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (player.getVehicle() instanceof CasinoSeat) {
            tag.remove("RootVehicle");
        }
    }
}
