package com.xshonsi.cobbleroyale.merchant;

import net.fabricmc.loader.api.FabricLoader;

import java.util.Set;

/** Exact shop products verified in Cobbleverse's Poké Marts and Department Stores. */
final class CobbleverseMerchantOverlap {
    private static final Set<String> SHOP_PRODUCTS = Set.of(
            "cobblemon:berry_juice",
            "cobblemon:black_belt",
            "cobblemon:black_glasses",
            "cobblemon:calcium",
            "cobblemon:carbos",
            "cobblemon:charcoal_stick",
            "cobblemon:dive_ball",
            "cobblemon:dragon_fang",
            "cobblemon:dream_ball",
            "cobblemon:dusk_stone",
            "cobblemon:eviolite",
            "cobblemon:exp_candy_l",
            "cobblemon:exp_candy_m",
            "cobblemon:exp_candy_s",
            "cobblemon:exp_candy_xl",
            "cobblemon:exp_candy_xs",
            "cobblemon:exp_share",
            "cobblemon:fairy_feather",
            "cobblemon:fast_ball",
            "cobblemon:fire_stone",
            "cobblemon:focus_band",
            "cobblemon:friend_ball",
            "cobblemon:great_ball",
            "cobblemon:hard_stone",
            "cobblemon:heal_ball",
            "cobblemon:heavy_ball",
            "cobblemon:hp_up",
            "cobblemon:hyper_potion",
            "cobblemon:iron",
            "cobblemon:lava_cookie",
            "cobblemon:leaf_stone",
            "cobblemon:level_ball",
            "cobblemon:love_ball",
            "cobblemon:lure_ball",
            "cobblemon:luxury_ball",
            "cobblemon:magnet",
            "cobblemon:max_potion",
            "cobblemon:max_revive",
            "cobblemon:metal_coat",
            "cobblemon:miracle_seed",
            "cobblemon:moomoo_milk",
            "cobblemon:moon_ball",
            "cobblemon:moon_stone",
            "cobblemon:muscle_band",
            "cobblemon:mystic_water",
            "cobblemon:nest_ball",
            "cobblemon:net_ball",
            "cobblemon:never_melt_ice",
            "cobblemon:oran_berry",
            "cobblemon:poison_barb",
            "cobblemon:poke_ball",
            "cobblemon:potion",
            "cobblemon:premier_ball",
            "cobblemon:protein",
            "cobblemon:quick_ball",
            "cobblemon:quick_claw",
            "cobblemon:rage_candy_bar",
            "cobblemon:rare_candy",
            "cobblemon:repeat_ball",
            "cobblemon:revive",
            "cobblemon:scope_lens",
            "cobblemon:sharp_beak",
            "cobblemon:shiny_stone",
            "cobblemon:silk_scarf",
            "cobblemon:silver_powder",
            "cobblemon:soft_sand",
            "cobblemon:spell_tag",
            "cobblemon:sun_stone",
            "cobblemon:super_potion",
            "cobblemon:thunder_stone",
            "cobblemon:timer_ball",
            "cobblemon:twisted_spoon",
            "cobblemon:ultra_ball",
            "cobblemon:water_stone",
            "cobblemon:wise_glasses",
            "cobblemon:zinc",
            "tmcraft:tm_razorleaf",
            "tmcraft:tm_taunt");

    private CobbleverseMerchantOverlap() {}

    static boolean hidesOffer(MerchantCatalog.OfferDefinition offer) {
        FabricLoader loader = FabricLoader.getInstance();
        return loader.isModLoaded("cobbleversebadges") && loader.isModLoaded("lumymon")
                && SHOP_PRODUCTS.contains(offer.rewardItemId());
    }
}
