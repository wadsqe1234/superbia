package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.core.StorageLimits;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * S2C: state of a drive array bay, sent when the menu opens and whenever {@code infoVersion} changes.
 * Unbound arrays use a zero {@code channelId}, empty names, {@code owner=false} and zero counts.
 */
public record BayInfoPayload(
        long pos,
        boolean bound,
        UUID channelId,
        String channelName,
        String ownerName,
        boolean owner,
        boolean publicAccess,
        int installedDrives,
        int typeCapacity,
        int typeCount,
        long totalCount,
        List<ChannelSummary> bindable) implements CustomPacketPayload {
    public static final Type<BayInfoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "bay_info"));

    public BayInfoPayload {
        bindable = List.copyOf(bindable);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, BayInfoPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeBoolean(payload.bound());
                buf.writeUUID(payload.channelId());
                buf.writeUtf(payload.channelName(), StorageLimits.MAX_NAME_BYTES);
                buf.writeUtf(payload.ownerName(), StorageCodecs.MAX_PLAYER_NAME_BYTES);
                buf.writeBoolean(payload.owner());
                buf.writeBoolean(payload.publicAccess());
                buf.writeVarInt(payload.installedDrives());
                buf.writeVarInt(payload.typeCapacity());
                buf.writeVarInt(payload.typeCount());
                buf.writeVarLong(payload.totalCount());
                buf.writeVarInt(payload.bindable().size());
                for (ChannelSummary summary : payload.bindable()) {
                    StorageCodecs.writeChannelSummary(buf, summary);
                }
            },
            buf -> {
                long pos = buf.readLong();
                boolean bound = buf.readBoolean();
                UUID channelId = buf.readUUID();
                String channelName = buf.readUtf(StorageLimits.MAX_NAME_BYTES);
                String ownerName = buf.readUtf(StorageCodecs.MAX_PLAYER_NAME_BYTES);
                boolean owner = buf.readBoolean();
                boolean publicAccess = buf.readBoolean();
                int installedDrives = buf.readVarInt();
                int typeCapacity = buf.readVarInt();
                int typeCount = buf.readVarInt();
                long totalCount = buf.readVarLong();
                int bindableCount = buf.readVarInt();
                if (bindableCount < 0 || bindableCount > StorageCodecs.MAX_CHANNEL_SUMMARIES) {
                    throw new DecoderException("Bad bay bindable list size: " + bindableCount);
                }
                List<ChannelSummary> bindable = new ArrayList<>(Math.min(bindableCount, 16));
                for (int i = 0; i < bindableCount; i++) {
                    bindable.add(StorageCodecs.readChannelSummary(buf));
                }
                return new BayInfoPayload(pos, bound, channelId, channelName, ownerName, owner, publicAccess,
                        installedDrives, typeCapacity, typeCount, totalCount, bindable);
            });

    @Override
    public Type<BayInfoPayload> type() {
        return TYPE;
    }

    public static void handle(BayInfoPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.storage.StorageClient.onBayInfo(payload));
    }
}
