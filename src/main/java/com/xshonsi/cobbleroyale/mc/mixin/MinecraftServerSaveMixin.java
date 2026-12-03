package com.xshonsi.cobbleroyale.mc.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftServer.class)
public interface MinecraftServerSaveMixin {
    @Accessor("storageSource")
    LevelStorageSource.LevelStorageAccess cobbleroyale$storageSource();
}
