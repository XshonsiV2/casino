package com.xshonsi.cobbleroyale.merchant;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The 8 deterministic Casinomon Royale merchant roles audited in Merchant Expansion V3.
 * Each role owns a dedicated 1x1 Royale Trade Atelier workstation, an exclusive PoiType,
 * a deterministic VillagerProfession, and an original 64x64 villager profession overlay.
 */
public enum MerchantRole {
    CASHIER("cashier", "royale_cashier", "royale_trade_atelier_cashier", 0x941E2E, null),
    CHIP_DEALER("chip_dealer", "royale_chip_dealer", "royale_trade_atelier_chip_dealer", 0x6C30A2, null),
    BANKER("banker", "royale_banker", "royale_trade_atelier_banker", 0x1E764E, null),
    PRIZE_DEALER("prize_dealer", "royale_prize_dealer", "royale_trade_atelier_prize_dealer", 0xA62434, null),
    TM_INSTRUCTOR("tm_instructor", "royale_tm_instructor", "royale_trade_atelier_tm_instructor", 0x3EBAD4, "tmcraft"),
    BATTLE_GEAR("battle_gear", "royale_battle_gear", "royale_trade_atelier_battle_gear", 0xB82A2E, null),
    SNACKMASTER("snackmaster", "royale_snackmaster", "royale_trade_atelier_snackmaster", 0x349056, "cobblecuisine"),
    MR_LUCKY("mr_lucky", "royale_mr_lucky", "royale_trade_atelier_mr_lucky", 0x7C36B8, null);

    private static final Map<String, MerchantRole> BY_KEY = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(MerchantRole::key, Function.identity()));
    private static final Map<String, MerchantRole> BY_PROFESSION_PATH = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(MerchantRole::professionPath, Function.identity()));

    private final String key;
    private final String professionPath;
    private final String atelierBlockPath;
    private final int accentColor;
    private final String optionalModId;

    MerchantRole(String key, String professionPath, String atelierBlockPath, int accentColor, String optionalModId) {
        this.key = key;
        this.professionPath = professionPath;
        this.atelierBlockPath = atelierBlockPath;
        this.accentColor = accentColor;
        this.optionalModId = optionalModId;
    }

    public String key() {
        return key;
    }

    public String professionPath() {
        return professionPath;
    }

    public String atelierBlockPath() {
        return atelierBlockPath;
    }

    public ResourceLocation professionId() {
        return CobbleRoyale.id(professionPath);
    }

    public ResourceLocation poiId() {
        return CobbleRoyale.id(professionPath);
    }

    public ResourceLocation atelierBlockId() {
        return CobbleRoyale.id(atelierBlockPath);
    }

    public ResourceLocation workSoundId() {
        return CobbleRoyale.id("entity.villager.work_" + professionPath);
    }

    public int accentColor() {
        return accentColor;
    }

    /** Optional dependency mod ID when the role's primary reference catalog belongs to an optional mod. */
    public Optional<String> optionalModId() {
        return Optional.ofNullable(optionalModId);
    }

    public String villagerTranslationKey() {
        return "entity.minecraft.villager." + professionPath;
    }

    public String atelierTranslationKey() {
        return "block.cobbleroyale." + atelierBlockPath;
    }

    public static Optional<MerchantRole> byKey(String key) {
        return key == null ? Optional.empty() : Optional.ofNullable(BY_KEY.get(key));
    }

    public static Optional<MerchantRole> byProfessionPath(String path) {
        return path == null ? Optional.empty() : Optional.ofNullable(BY_PROFESSION_PATH.get(path));
    }
}
