package com.xshonsi.cobbleroyale.merchant;

import com.cobblemon.mod.common.api.tms.TechnicalMachine;
import com.cobblemon.mod.common.api.tms.TechnicalMachines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Uses Cobblemon's native TM data, including its move component and translations. */
public final class MerchantTechnicalMachines {
    public static final String ITEM_ID = "cobblemon:technical_machine";

    private MerchantTechnicalMachines() {}

    public static ItemStack stack(String id, int count) {
        TechnicalMachine machine = find(id);
        if (machine == null || count < 1) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = machine.createItemStack();
        stack.setCount(count);
        return stack;
    }

    static boolean registered(String id) {
        return find(id) != null;
    }

    public static Component moveName(String id) {
        TechnicalMachine machine = find(id);
        return machine == null ? Component.literal(id) : machine.translatedMoveName();
    }

    private static TechnicalMachine find(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null) {
            return null;
        }
        try {
            return TechnicalMachines.INSTANCE.getByResourceLocation(key);
        } catch (NoClassDefFoundError unavailable) {
            // Older supported Cobblemon versions may not have the native TM registry.
            return null;
        }
    }
}
