package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.core.StorageLimits;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * S2C: full configuration state of a Black Hole Interface. Sent when the menu opens and after every
 * binding or configuration change. {@code bound} is true only when the stored binding is active
 * (channel exists and {@code boundBy} may still access it); {@code stale} marks a stored binding
 * that is no longer active. Unbound payloads use a zero {@code channelId} and an empty name.
 */
public record InterfaceInfoPayload(
        long pos,
        boolean bound,
        boolean stale,
        UUID channelId,
        String channelName,
        int mode,
        int filterMode,
        boolean autoPickup,
        int pickupRadius,
        List<ItemStack> filters,
        List<String> tagFilters,
        List<ItemStack> tagIcons,
        List<ChannelSummary> bindable,
        boolean canConfigure) implements CustomPacketPayload {
    public static final int MAX_FILTERS = 27;
    public static final UUID ZERO_UUID = new UUID(0L, 0L);

    public static final Type<InterfaceInfoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "interface_info"));

    public InterfaceInfoPayload {
        channelId = channelId == null ? ZERO_UUID : channelId;
        channelName = channelName == null ? "" : channelName;
        filters = List.copyOf(filters);
        tagFilters = List.copyOf(tagFilters);
        tagIcons = List.copyOf(tagIcons);
        bindable = List.copyOf(bindable);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceInfoPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeBoolean(payload.bound());
                buf.writeBoolean(payload.stale());
                buf.writeUUID(payload.channelId());
                StorageCodecs.writeBoundedString(buf, payload.channelName(), StorageLimits.MAX_NAME_BYTES);
                buf.writeVarInt(payload.mode());
                buf.writeVarInt(payload.filterMode());
                buf.writeBoolean(payload.autoPickup());
                buf.writeVarInt(payload.pickupRadius());
                buf.writeVarInt(payload.filters().size());
                for (ItemStack filter : payload.filters()) {
                    StorageCodecs.writeDescriptor(buf, filter);
                }
                buf.writeVarInt(payload.tagFilters().size());
                for (int i = 0; i < payload.tagFilters().size(); i++) {
                    StorageCodecs.writeBoundedString(buf, payload.tagFilters().get(i), 128);
                    StorageCodecs.writeDescriptor(buf, payload.tagIcons().get(i));
                }
                buf.writeVarInt(payload.bindable().size());
                for (ChannelSummary summary : payload.bindable()) {
                    StorageCodecs.writeChannelSummary(buf, summary);
                }
                buf.writeBoolean(payload.canConfigure());
            },
            buf -> {
                long pos = buf.readLong();
                boolean bound = buf.readBoolean();
                boolean stale = buf.readBoolean();
                UUID channelId = buf.readUUID();
                String channelName = buf.readUtf(StorageLimits.MAX_NAME_BYTES);
                int mode = buf.readVarInt();
                int filterMode = buf.readVarInt();
                if (mode < 0 || mode > 1 || filterMode < 0 || filterMode > 1) {
                    throw new DecoderException("Invalid interface mode: " + mode + "/" + filterMode);
                }
                boolean autoPickup = buf.readBoolean();
                int pickupRadius = buf.readVarInt();
                if (pickupRadius < 1 || pickupRadius > 5) {
                    throw new DecoderException("Invalid interface pickup radius: " + pickupRadius);
                }
                int filterCount = buf.readVarInt();
                if (filterCount < 0 || filterCount > MAX_FILTERS) {
                    throw new DecoderException("Bad interface filter list size: " + filterCount);
                }
                List<ItemStack> filters = new ArrayList<>(filterCount);
                for (int i = 0; i < filterCount; i++) {
                    filters.add(StorageCodecs.readDescriptor(buf));
                }
                int tagCount = buf.readVarInt();
                if (tagCount < 0 || tagCount > MAX_FILTERS || filterCount + tagCount > MAX_FILTERS) {
                    throw new DecoderException("Bad interface tag filter list size: " + tagCount);
                }
                List<String> tagFilters = new ArrayList<>(tagCount);
                List<ItemStack> tagIcons = new ArrayList<>(tagCount);
                for (int i = 0; i < tagCount; i++) {
                    tagFilters.add(StorageCodecs.readBoundedString(buf, 128));
                    tagIcons.add(StorageCodecs.readDescriptor(buf));
                }
                int bindableCount = buf.readVarInt();
                if (bindableCount < 0 || bindableCount > StorageCodecs.MAX_CHANNEL_SUMMARIES) {
                    throw new DecoderException("Bad interface bindable list size: " + bindableCount);
                }
                List<ChannelSummary> bindable = new ArrayList<>(Math.min(bindableCount, 16));
                for (int i = 0; i < bindableCount; i++) {
                    bindable.add(StorageCodecs.readChannelSummary(buf));
                }
                boolean canConfigure = buf.readBoolean();
                return new InterfaceInfoPayload(pos, bound, stale, channelId, channelName, mode, filterMode,
                        autoPickup, pickupRadius, filters, tagFilters, tagIcons, bindable, canConfigure);
            });

    @Override
    public Type<InterfaceInfoPayload> type() {
        return TYPE;
    }

    public static void handle(InterfaceInfoPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.storage.StorageClient.onInterfaceInfo(payload));
    }
}
