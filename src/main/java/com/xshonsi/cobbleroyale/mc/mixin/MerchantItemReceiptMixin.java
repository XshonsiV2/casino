package com.xshonsi.cobbleroyale.mc.mixin;

import com.xshonsi.cobbleroyale.merchant.MerchantItemDelivery.Receipt;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(ServerPlayer.class)
abstract class MerchantItemReceiptMixin implements Receipt {
    @Unique
    private UUID cobbleroyale$merchantItemReceipt;

    @Inject(method = "readAdditionalSaveData", at = @At("RETURN"))
    private void cobbleroyale$loadMerchantReceipt(CompoundTag tag, CallbackInfo callback) {
        cobbleroyale$merchantItemReceipt = tag.hasUUID(NBT_KEY) ? tag.getUUID(NBT_KEY) : null;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("RETURN"))
    private void cobbleroyale$saveMerchantReceipt(CompoundTag tag, CallbackInfo callback) {
        if (cobbleroyale$merchantItemReceipt != null) {
            tag.putUUID(NBT_KEY, cobbleroyale$merchantItemReceipt);
        }
    }

    @Inject(method = "restoreFrom", at = @At("RETURN"))
    private void cobbleroyale$copyMerchantReceipt(ServerPlayer previous, boolean keepEverything, CallbackInfo callback) {
        cobbleroyale$merchantItemReceipt = ((Receipt) previous).cobbleroyale$getMerchantItemReceipt();
    }

    @Override
    public UUID cobbleroyale$getMerchantItemReceipt() {
        return cobbleroyale$merchantItemReceipt;
    }

    @Override
    public void cobbleroyale$setMerchantItemReceipt(UUID operation) {
        cobbleroyale$merchantItemReceipt = operation;
    }
}
