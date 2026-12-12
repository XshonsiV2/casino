package com.xshonsi.cobbleroyale.merchant;

import com.xshonsi.cobbleroyale.CobbleRoyale;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Durable physical delivery container for Casinomon Royale Pokemon rewards (both tiered Gacha Capsules
 * and Direct Featured Pokemon Contracts). Purchased through the 2-phase SIGKILL-verified CasinoJournal
 * + playerdata checkpoint flow, then right-clicked to claim idempotently into Cobblemon's native Party or PC.
 */
public final class RoyalePokemonCapsuleItem extends Item {
    public static final String TAG_OP_ID = "royale_op_id";
    public static final String TAG_POOL = "royale_pool";
    public static final String TAG_PROPS = "royale_props";
    public static final String TAG_SPECIES = "royale_species";
    public static final String TAG_LEVEL = "royale_level";
    public static final String TAG_IV = "royale_iv";
    public static final String TAG_SHINY = "royale_shiny";
    public static final String TAG_DIRECT = "royale_direct";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final String defaultPool;
    private final String fixedSpeciesId;
    private final int defaultLevel;
    private final int defaultIv;
    private final String defaultShinyMode;
    private final boolean foil;

    public RoyalePokemonCapsuleItem(
            String defaultPool,
            String fixedSpeciesId,
            int defaultLevel,
            int defaultIv,
            String defaultShinyMode,
            Rarity rarity,
            boolean foil
    ) {
        super(new Properties().stacksTo(16).rarity(rarity));
        this.defaultPool = defaultPool;
        this.fixedSpeciesId = fixedSpeciesId;
        this.defaultLevel = defaultLevel;
        this.defaultIv = defaultIv;
        this.defaultShinyMode = defaultShinyMode;
        this.foil = foil;
    }

    public boolean isDirectContract() {
        return fixedSpeciesId != null && !fixedSpeciesId.isBlank();
    }

    private boolean isMarketContract() {
        return "direct".equals(defaultPool) && !isDirectContract();
    }

    public String defaultPool() {
        return defaultPool;
    }

    public String fixedSpeciesId() {
        return fixedSpeciesId;
    }

    /** Stamps server-authoritative pre-rolled reward payload onto a capsule/contract ItemStack before delivery. */
    public static ItemStack stampReward(
            Item item,
            String operationId,
            String pool,
            PokemonRewardCatalog.ValidatedEntry entry,
            boolean shiny,
            boolean direct
    ) {
        ItemStack stack = new ItemStack(item, 1);
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_OP_ID, operationId);
        tag.putString(TAG_POOL, pool == null ? "" : pool);
        tag.putString(TAG_PROPS, entry.cobblemonProperties());
        tag.putString(TAG_SPECIES, entry.resolvedSpeciesName());
        tag.putInt(TAG_LEVEL, entry.raw().level());
        tag.putInt(TAG_IV, entry.raw().ivsPerStat());
        tag.putBoolean(TAG_SHINY, shiny);
        tag.putBoolean(TAG_DIRECT, direct);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        if (foil) {
            return true;
        }
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        return cd != null && cd.copyTag().getBoolean(TAG_DIRECT);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.pass(stack);
        }

        CompoundTag tag = Optional.ofNullable(stack.get(DataComponents.CUSTOM_DATA))
                .map(CustomData::copyTag)
                .orElseGet(CompoundTag::new);
        UUID purchase;
        try {
            purchase = tag.contains(TAG_OP_ID) ? UUID.fromString(tag.getString(TAG_OP_ID)) : null;
        } catch (IllegalArgumentException invalid) {
            serverPlayer.sendSystemMessage(Component.translatable("screen.cobbleroyale.merchant.err.invalid")
                    .withStyle(ChatFormatting.RED));
            return InteractionResultHolder.fail(stack);
        }

        if (isMarketContract() && (purchase == null || !tag.getBoolean(TAG_DIRECT)
                || tag.getString(TAG_PROPS).isBlank())) {
            serverPlayer.sendSystemMessage(Component.translatable("screen.cobbleroyale.merchant.err.invalid")
                    .withStyle(ChatFormatting.RED));
            return InteractionResultHolder.fail(stack);
        }

        PokemonRewardCatalog.ValidatedEntry resolvedEntry;
        boolean shiny;
        if (tag.contains(TAG_PROPS) && !tag.getString(TAG_PROPS).isBlank()) {
            String props = tag.getString(TAG_PROPS);
            String spName = tag.getString(TAG_SPECIES);
            int lv = Math.max(1, Math.min(100, tag.getInt(TAG_LEVEL)));
            int iv = Math.max(0, Math.min(31, tag.getInt(TAG_IV)));
            shiny = tag.getBoolean(TAG_SHINY);
            PokemonRewardCatalog.RawEntry raw = new PokemonRewardCatalog.RawEntry(
                    0, tag.getString(TAG_POOL), props, lv, iv, shiny ? "yes" : "default", 1);
            resolvedEntry = new PokemonRewardCatalog.ValidatedEntry(raw, spName.isBlank() ? props : spName, props, true, "");
        } else if (isDirectContract()) {
            resolvedEntry = PokemonRewardCatalog.validateDirect(fixedSpeciesId, defaultLevel, defaultIv, defaultShinyMode);
            if (!resolvedEntry.valid()) {
                serverPlayer.sendSystemMessage(Component.translatable("screen.cobbleroyale.merchant.err.invalid")
                        .withStyle(ChatFormatting.RED));
                return InteractionResultHolder.fail(stack);
            }
            shiny = PokemonRewardCatalog.rollShiny(defaultShinyMode, RANDOM);
        } else {
            PokemonRewardCatalog.ValidationReport report = PokemonRewardCatalog.get().validateAgainstCobblemon();
            List<PokemonRewardCatalog.ValidatedEntry> poolEntries = report.validEntries().stream()
                    .filter(e -> defaultPool.equals(e.raw().pool()))
                    .toList();
            Optional<PokemonRewardCatalog.ValidatedEntry> rolled = PokemonRewardCatalog.selectWeighted(poolEntries, RANDOM);
            if (rolled.isEmpty()) {
                serverPlayer.sendSystemMessage(Component.translatable("screen.cobbleroyale.merchant.err.invalid")
                        .withStyle(ChatFormatting.RED));
                return InteractionResultHolder.fail(stack);
            }
            resolvedEntry = rolled.get();
            shiny = PokemonRewardCatalog.rollShiny(resolvedEntry.raw().shinyMode(), RANDOM);
        }

        PokemonRewardDelivery.DeliveryResult result;
        try {
            result = purchase == null
                    ? PokemonRewardDelivery.deliverIdempotent(serverPlayer, UUID.randomUUID().toString(), resolvedEntry, shiny)
                    : PokemonRewardDelivery.claimPurchased(serverPlayer, purchase, resolvedEntry, shiny);
        } catch (IOException | RuntimeException failure) {
            CobbleRoyale.LOGGER.error("Could not confirm Pokémon claim {}", purchase, failure);
            serverPlayer.sendSystemMessage(Component.translatable("item.cobbleroyale.royale_capsule.claim_recorded")
                    .withStyle(ChatFormatting.RED));
            return InteractionResultHolder.fail(stack);
        }
        if (!result.delivered()) {
            String key = "CLAIM_RECORDED".equals(result.destination())
                    ? "item.cobbleroyale.royale_capsule.claim_recorded"
                    : "item.cobbleroyale.royale_capsule.storage_full";
            serverPlayer.sendSystemMessage(Component.translatable(key).withStyle(ChatFormatting.RED));
            return InteractionResultHolder.fail(stack);
        }

        if (!serverPlayer.getAbilities().instabuild || tag.contains(TAG_OP_ID)) {
            stack.shrink(1);
        }

        if (level instanceof ServerLevel serverLevel) {
            CapsulePresentation presentation = CapsulePresentation.ofPool(defaultPool);
            if (presentation == null) {
                serverLevel.sendParticles(shiny ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.END_ROD,
                        serverPlayer.getX(), serverPlayer.getY() + 1.1, serverPlayer.getZ(),
                        shiny ? 14 : 8, 0.36, 0.33, 0.36, 0.06);
                level.playSound(null, serverPlayer.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.PLAYERS, 0.66f, shiny ? 1.2f : 1.05f);
            } else if (result.appearance() != null) {
                presentation.play(serverLevel, serverPlayer, shiny);
                CapsuleOpeningPayload.send(serverPlayer, presentation, result.appearance());
            }
        }

        String destKey = "PC".equals(result.destination())
                ? "item.cobbleroyale.royale_capsule.dest_pc"
                : "item.cobbleroyale.royale_capsule.dest_party";
        String msgKey = shiny
                ? "item.cobbleroyale.royale_capsule.claimed_shiny"
                : "item.cobbleroyale.royale_capsule.claimed";
        serverPlayer.sendSystemMessage(Component.translatable(
                msgKey,
                resolvedEntry.resolvedSpeciesName(),
                Integer.toString(resolvedEntry.raw().level()),
                Component.translatable(destKey))
                .withStyle(shiny ? ChatFormatting.GOLD : ChatFormatting.GREEN));

        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = cd != null ? cd.copyTag() : null;
        if (isDirectContract() || isMarketContract()) {
            if (isMarketContract() && tag != null && !tag.getString(TAG_SPECIES).isBlank()) {
                tooltip.add(Component.literal(tag.getString(TAG_SPECIES)).withStyle(ChatFormatting.AQUA));
            }
            int lv = (tag != null && tag.getInt(TAG_LEVEL) > 0) ? tag.getInt(TAG_LEVEL) : defaultLevel;
            int iv = (tag != null && tag.contains(TAG_IV)) ? tag.getInt(TAG_IV) : defaultIv;
            tooltip.add(Component.translatable("item.cobbleroyale.royale_contract.stats",
                    Integer.toString(lv), Integer.toString(iv)).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("item.cobbleroyale.royale_contract.hint")
                    .withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("item.cobbleroyale.royale_capsule.tier." + defaultPool)
                    .withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("item.cobbleroyale.royale_capsule.hint")
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
