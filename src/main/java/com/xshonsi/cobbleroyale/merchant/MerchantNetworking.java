package com.xshonsi.cobbleroyale.merchant;

import com.xshonsi.cobbleroyale.CobbleRoyale;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Dedicated server-authoritative networking protocol for Royale Merchants.
 * Client packets NEVER carry prices, items, quantities, or rewards — only
 * (merchantEntityId, offerId, offerVersion, purchaseToken, clientNonce, cycleId).
 */
public final class MerchantNetworking {
    private static final int MAX_SNAPSHOT_OFFERS = 6;
    private static final int MAX_SPECIES_ODDS = 96;
    private static boolean registeredTypes;

    private MerchantNetworking() {}

    /** The chance for a species or distinct form is weight / totalWeight. */
    public record SpeciesOdds(String variant, int weight, int totalWeight) {
        public SpeciesOdds {
            if (variant.isBlank() || weight < 1 || weight > totalWeight) {
                throw new IllegalArgumentException("Invalid capsule odds");
            }
        }
    }

    public record OfferView(
            String offerId,
            String category,
            String tradeClass,
            String rewardItemId,
            int rewardQuantity,
            long priceCd,
            String costItemId,
            int costQuantity,
            int remainingStock,
            int maxStock,
            String statusName,
            String statusTranslationKey,
            String statusReason,
            String previewSummary,
            String rarity,
            List<SpeciesOdds> speciesOdds
    ) {
        public OfferView {
            speciesOdds = List.copyOf(speciesOdds);
            if (speciesOdds.size() > MAX_SPECIES_ODDS) {
                throw new IllegalArgumentException("Too many species odds in a merchant offer");
            }
        }

        public OfferView(String offerId, String category, String tradeClass, String rewardItemId, int rewardQuantity,
                         long priceCd, String costItemId, int costQuantity, int remainingStock, int maxStock,
                         String statusName, String statusTranslationKey, String statusReason, String previewSummary,
                         String rarity) {
            this(offerId, category, tradeClass, rewardItemId, rewardQuantity, priceCd, costItemId, costQuantity,
                    remainingStock, maxStock, statusName, statusTranslationKey, statusReason, previewSummary,
                    rarity, List.of());
        }
        public OfferView(String offerId, String category, String tradeClass, String rewardItemId, int rewardQuantity,
                         long priceCd, String costItemId, int costQuantity, int remainingStock, int maxStock,
                         String statusName, String statusTranslationKey, String statusReason, String previewSummary) {
            this(offerId, category, tradeClass, rewardItemId, rewardQuantity, priceCd, costItemId, costQuantity,
                    remainingStock, maxStock, statusName, statusTranslationKey, statusReason, previewSummary, "common");
        }

        public boolean active() {
            return "ACTIVE".equals(statusName) && remainingStock > 0;
        }

        public boolean soldOut() {
            return "ACTIVE".equals(statusName) && remainingStock == 0;
        }
    }

    public record SnapshotPayload(
            int merchantEntityId,
            String roleKey,
            String villagerTranslationKey,
            int accentColor,
            String balanceText,
            String purchaseToken,
            int catalogVersion,
            boolean open,
            List<OfferView> offers,
            long cycleId,
            long nextRenewalEpochMs,
            long serverNowEpochMs
    ) implements CustomPacketPayload {
        public static final Type<SnapshotPayload> TYPE = new Type<>(CobbleRoyale.id("merchant_premium_snapshot"));
        public static final StreamCodec<FriendlyByteBuf, SnapshotPayload> CODEC = StreamCodec.of(
                SnapshotPayload::write, SnapshotPayload::read);

        public SnapshotPayload(int merchantEntityId, String roleKey, String villagerTranslationKey, int accentColor,
                               String balanceText, String purchaseToken, int catalogVersion, boolean open,
                               List<OfferView> offers) {
            this(merchantEntityId, roleKey, villagerTranslationKey, accentColor, balanceText, purchaseToken,
                    catalogVersion, open, offers, 0, 0, 0);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        private static void write(FriendlyByteBuf buf, SnapshotPayload p) {
            buf.writeVarInt(p.merchantEntityId);
            buf.writeUtf(p.roleKey, 64);
            buf.writeUtf(p.villagerTranslationKey, 128);
            buf.writeInt(p.accentColor);
            buf.writeUtf(p.balanceText, 64);
            buf.writeUtf(p.purchaseToken, 64);
            buf.writeVarInt(p.catalogVersion);
            buf.writeBoolean(p.open);
            buf.writeVarLong(p.cycleId);
            buf.writeVarLong(p.nextRenewalEpochMs);
            buf.writeVarLong(p.serverNowEpochMs);
            buf.writeVarInt(p.offers.size());
            for (OfferView o : p.offers) {
                buf.writeUtf(o.offerId, 96);
                buf.writeUtf(o.category, 64);
                buf.writeUtf(o.tradeClass, 32);
                buf.writeUtf(o.rewardItemId, 128);
                buf.writeVarInt(o.rewardQuantity);
                buf.writeVarLong(o.priceCd);
                buf.writeUtf(o.costItemId, 128);
                buf.writeVarInt(o.costQuantity);
                buf.writeVarInt(o.remainingStock);
                buf.writeVarInt(o.maxStock);
                buf.writeUtf(o.statusName, 32);
                buf.writeUtf(o.statusTranslationKey, 128);
                buf.writeUtf(o.statusReason, 256);
                buf.writeUtf(o.previewSummary, 256);
                buf.writeUtf(o.rarity, 16);
                buf.writeVarInt(o.speciesOdds.size());
                for (SpeciesOdds odds : o.speciesOdds) {
                    buf.writeUtf(odds.variant, 96);
                    buf.writeVarInt(odds.weight);
                    buf.writeVarInt(odds.totalWeight);
                }
            }
        }

        private static SnapshotPayload read(FriendlyByteBuf buf) {
            int entityId = buf.readVarInt();
            String roleKey = buf.readUtf(64);
            String titleKey = buf.readUtf(128);
            int accent = buf.readInt();
            String balance = buf.readUtf(64);
            String token = buf.readUtf(64);
            int version = buf.readVarInt();
            boolean open = buf.readBoolean();
            long cycleId = buf.readVarLong();
            long nextRenewal = buf.readVarLong();
            long serverNow = buf.readVarLong();
            int count = buf.readVarInt();
            if (count < 0 || count > MAX_SNAPSHOT_OFFERS) {
                throw new IllegalArgumentException("Merchant snapshot contains an invalid offer count: " + count);
            }
            List<OfferView> offers = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                offers.add(new OfferView(
                        buf.readUtf(96),
                        buf.readUtf(64),
                        buf.readUtf(32),
                        buf.readUtf(128),
                        buf.readVarInt(),
                        buf.readVarLong(),
                        buf.readUtf(128),
                        buf.readVarInt(),
                        buf.readVarInt(),
                        buf.readVarInt(),
                        buf.readUtf(32),
                        buf.readUtf(128),
                        buf.readUtf(256),
                        buf.readUtf(256),
                        buf.readUtf(16), readSpeciesOdds(buf)));
            }
            return new SnapshotPayload(entityId, roleKey, titleKey, accent, balance, token, version, open,
                    List.copyOf(offers), cycleId, nextRenewal, serverNow);
        }
    }

    private static List<SpeciesOdds> readSpeciesOdds(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_SPECIES_ODDS) {
            throw new IllegalArgumentException("Invalid merchant species odds count");
        }
        List<SpeciesOdds> odds = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            odds.add(new SpeciesOdds(buf.readUtf(96), buf.readVarInt(), buf.readVarInt()));
        }
        return odds;
    }

    public record NoticePayload(
            int merchantEntityId,
            boolean success,
            String translationKey,
            String arg1,
            String arg2
    ) implements CustomPacketPayload {
        public static final Type<NoticePayload> TYPE = new Type<>(CobbleRoyale.id("merchant_notice"));
        public static final StreamCodec<FriendlyByteBuf, NoticePayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.merchantEntityId);
                    buf.writeBoolean(p.success);
                    buf.writeUtf(p.translationKey, 128);
                    buf.writeUtf(p.arg1, 128);
                    buf.writeUtf(p.arg2, 128);
                },
                buf -> new NoticePayload(
                        buf.readVarInt(),
                        buf.readBoolean(),
                        buf.readUtf(128),
                        buf.readUtf(128),
                        buf.readUtf(128)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record PurchaseRequestPayload(
            int merchantEntityId,
            String offerId,
            int offerVersion,
            String purchaseToken,
            String clientNonce,
            long cycleId
    ) implements CustomPacketPayload {
        public static final Type<PurchaseRequestPayload> TYPE = new Type<>(CobbleRoyale.id("merchant_market_purchase"));
        public static final StreamCodec<FriendlyByteBuf, PurchaseRequestPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.merchantEntityId);
                    buf.writeUtf(p.offerId, 96);
                    buf.writeVarInt(p.offerVersion);
                    buf.writeUtf(p.purchaseToken, 64);
                    buf.writeUtf(p.clientNonce, 64);
                    buf.writeVarLong(p.cycleId);
                },
                buf -> new PurchaseRequestPayload(
                        buf.readVarInt(),
                        buf.readUtf(96),
                        buf.readVarInt(),
                        buf.readUtf(64),
                        buf.readUtf(64),
                        buf.readVarLong()));

        public PurchaseRequestPayload(int merchantEntityId, String offerId, int offerVersion, String purchaseToken,
                                      String clientNonce) {
            this(merchantEntityId, offerId, offerVersion, purchaseToken, clientNonce, 0);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ClosePayload(int merchantEntityId) implements CustomPacketPayload {
        public static final Type<ClosePayload> TYPE = new Type<>(CobbleRoyale.id("merchant_close"));
        public static final StreamCodec<FriendlyByteBuf, ClosePayload> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeVarInt(p.merchantEntityId),
                buf -> new ClosePayload(buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static synchronized void registerPayloadTypes() {
        if (registeredTypes) {
            return;
        }
        registeredTypes = true;
        PayloadTypeRegistry.playS2C().register(SnapshotPayload.TYPE, SnapshotPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(NoticePayload.TYPE, NoticePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PurchaseRequestPayload.TYPE, PurchaseRequestPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ClosePayload.TYPE, ClosePayload.CODEC);
    }

    public static void registerServerReceivers(
            BiConsumer<ServerPlayer, PurchaseRequestPayload> onPurchase,
            BiConsumer<ServerPlayer, ClosePayload> onClose
    ) {
        registerPayloadTypes();
        ServerPlayNetworking.registerGlobalReceiver(PurchaseRequestPayload.TYPE,
                (payload, context) -> context.server().execute(() -> onPurchase.accept(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(ClosePayload.TYPE,
                (payload, context) -> context.server().execute(() -> onClose.accept(context.player(), payload)));
    }

    public static void sendSnapshot(ServerPlayer player, SnapshotPayload payload) {
        if (ServerPlayNetworking.canSend(player, SnapshotPayload.TYPE)) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    public static void sendNotice(ServerPlayer player, NoticePayload payload) {
        ServerPlayNetworking.send(player, payload);
    }
}
