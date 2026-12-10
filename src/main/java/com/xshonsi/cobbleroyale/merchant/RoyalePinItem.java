package com.xshonsi.cobbleroyale.merchant;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Collectible Casinomon Royale enamel Pokemon medallion/pin (decorative prestige item, zero currency arbitrage). */
public final class RoyalePinItem extends Item {
    private final boolean foil;

    public RoyalePinItem(Rarity rarity, boolean foil) {
        super(new Properties().stacksTo(16).rarity(rarity));
        this.foil = foil;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return foil;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.cobbleroyale.royale_pin.lore").withStyle(ChatFormatting.GOLD));
    }
}
