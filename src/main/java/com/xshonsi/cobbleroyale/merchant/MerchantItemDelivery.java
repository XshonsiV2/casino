package com.xshonsi.cobbleroyale.merchant;

import com.xshonsi.cobbleroyale.mc.mixin.MinecraftServerSaveMixin;
import com.xshonsi.cobbleroyale.mc.mixin.PlayerListSaveMixin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.UUID;

/** Item delivery and receipt share the same vanilla player checkpoint. */
public final class MerchantItemDelivery {
    public interface Receipt {
        String NBT_KEY = "CobbleroyaleMerchantItemReceipt";

        UUID cobbleroyale$getMerchantItemReceipt();
        void cobbleroyale$setMerchantItemReceipt(UUID operation);
    }

    private MerchantItemDelivery() {}

    static boolean canFit(Inventory inventory, ItemStack reward) {
        int remaining = reward.getCount();
        for (ItemStack slot : inventory.items) {
            if (slot.isEmpty()) {
                remaining -= reward.getMaxStackSize();
            } else if (ItemStack.isSameItemSameComponents(slot, reward)) {
                remaining -= Math.max(0, slot.getMaxStackSize() - slot.getCount());
            }
            if (remaining <= 0) {
                return true;
            }
        }
        return reward.isEmpty();
    }

    /** Synchronous on the server thread, before inventory can be used or moved by the player. */
    static boolean deliver(MinecraftServer server, ServerPlayer player, UUID operation, ItemStack reward) throws IOException {
        Receipt receipt = (Receipt) player;
        Inventory inventory = player.getInventory();
        UUID previousReceipt = receipt.cobbleroyale$getMerchantItemReceipt();
        if (operation.equals(previousReceipt)) {
            checkpoint(server, player, operation);
            return true;
        }
        if (!canFit(inventory, reward)) {
            return false;
        }
        List<ItemStack> previous = inventory.items.stream().map(ItemStack::copy).toList();
        try {
            int remaining = reward.getCount();
            for (int slotIndex = 0; slotIndex < inventory.items.size() && remaining > 0; slotIndex++) {
                ItemStack slot = inventory.items.get(slotIndex);
                if (slot.isEmpty()) {
                    int added = Math.min(remaining, reward.getMaxStackSize());
                    inventory.setItem(slotIndex, reward.copyWithCount(added));
                    remaining -= added;
                } else if (ItemStack.isSameItemSameComponents(slot, reward)) {
                    int added = Math.min(remaining, Math.max(0, slot.getMaxStackSize() - slot.getCount()));
                    slot.grow(added);
                    remaining -= added;
                }
            }
            receipt.cobbleroyale$setMerchantItemReceipt(operation);
            checkpoint(server, player, operation);
            inventory.setChanged();
            return true;
        } catch (IOException | RuntimeException error) {
            // A later vanilla save writes back the old inventory and its old receipt together.
            for (int i = 0; i < previous.size(); i++) {
                inventory.setItem(i, previous.get(i));
            }
            receipt.cobbleroyale$setMerchantItemReceipt(previousReceipt);
            inventory.setChanged();
            throw error;
        }
    }

    private static void checkpoint(MinecraftServer server, ServerPlayer player, UUID operation) throws IOException {
        ((PlayerListSaveMixin) server.getPlayerList()).cobbleroyale$savePlayer(player);
        Path world = server.getWorldPath(LevelResource.ROOT);
        forceReceipt(world.resolve("playerdata").resolve(player.getUUID() + ".dat"), operation, false);
        if (server.isSingleplayerOwner(player.getGameProfile())) {
            CompoundTag owner = server.getPlayerList().getSingleplayerData();
            if (owner == null) {
                throw new IOException("Missing integrated server owner checkpoint");
            }
            ((MinecraftServerSaveMixin) server).cobbleroyale$storageSource()
                    .saveDataTag(server.registryAccess(), server.getWorldData(), owner);
            forceReceipt(world.resolve("level.dat"), operation, true);
        }
    }

    private static void forceReceipt(Path path, UUID operation, boolean owner) throws IOException {
        // Saves and this read run on the same server thread, so vanilla cannot replace the file between them.
        try (FileChannel file = FileChannel.open(path, StandardOpenOption.WRITE)) {
            CompoundTag tag = NbtIo.readCompressed(path, NbtAccounter.create(64L * 1024 * 1024));
            if (owner) {
                tag = tag.getCompound("Data").getCompound("Player");
            }
            if (!tag.hasUUID(Receipt.NBT_KEY) || !operation.equals(tag.getUUID(Receipt.NBT_KEY))) {
                throw new IOException("Merchant delivery receipt was not saved in " + path.getFileName());
            }
            file.force(true);
            try (FileChannel directory = FileChannel.open(path.getParent(), StandardOpenOption.READ)) {
                directory.force(true);
            }
        }
    }
}
