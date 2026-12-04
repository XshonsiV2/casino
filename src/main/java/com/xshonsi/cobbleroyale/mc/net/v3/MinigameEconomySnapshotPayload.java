package com.xshonsi.cobbleroyale.mc.net.v3;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Funded table snapshots require a client that can display the wager and denomination. */
public record MinigameEconomySnapshotPayload(MinigameSnapshotPayload snapshot) implements CustomPacketPayload {
    public static final Type<MinigameEconomySnapshotPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("cobbleroyale", "minigame_economy_snapshot_v41"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MinigameEconomySnapshotPayload> CODEC =
            MinigameSnapshotPayload.CODEC.map(MinigameEconomySnapshotPayload::new, MinigameEconomySnapshotPayload::snapshot);

    @Override
    public Type<MinigameEconomySnapshotPayload> type() {
        return TYPE;
    }
}
