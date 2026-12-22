package com.superbia.storage.net;

import com.superbia.storage.core.StorageLimits;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * Shared wire helpers and bounds for the storage protocol. Every length / count read from the wire is
 * validated before it is used to allocate or loop.
 */
public final class StorageCodecs {
    private StorageCodecs() {}

    /** Maximum UTF-8 byte length of a player / owner display name on the wire. */
    public static final int MAX_PLAYER_NAME_BYTES = 64;
    /** Maximum entries in one snapshot chunk or one delta packet. */
    public static final int MAX_ENTRIES_PER_PACKET = 128;
    /** Maximum summaries in one channel list / bay bindable list. */
    public static final int MAX_CHANNEL_SUMMARIES = StorageLimits.MAX_CHANNEL_LIST_ENTRIES;

    // ------------------------------------------------------------------ primitives

    public static void writeUuid(FriendlyByteBuf buf, UUID id) {
        buf.writeUUID(id);
    }

    public static UUID readUuid(FriendlyByteBuf buf) {
        return buf.readUUID();
    }

    public static void writeBoundedString(FriendlyByteBuf buf, String value, int maxBytes) {
        buf.writeUtf(value == null ? "" : value, maxBytes);
    }

    public static String readBoundedString(FriendlyByteBuf buf, int maxBytes) {
        return buf.readUtf(maxBytes);
    }

    // ------------------------------------------------------------------ item stacks

    public static void writeItemStack(RegistryFriendlyByteBuf buf, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            throw new EncoderException("ItemStack must not be empty");
        }
        ItemStack.STREAM_CODEC.encode(buf, stack);
    }

    public static ItemStack readItemStack(RegistryFriendlyByteBuf buf) {
        ItemStack stack = ItemStack.STREAM_CODEC.decode(buf);
        if (stack == null || stack.isEmpty()) {
            throw new DecoderException("Empty ItemStack on wire");
        }
        return stack;
    }

    /** Writes a canonical (count 1) non-empty descriptor. */
    public static void writeDescriptor(RegistryFriendlyByteBuf buf, ItemStack descriptor) {
        if (descriptor == null || descriptor.isEmpty()) {
            throw new EncoderException("Descriptor must not be empty");
        }
        ItemStack.STREAM_CODEC.encode(buf, descriptor.copyWithCount(1));
    }

    /** Reads a descriptor and normalises it to count 1. */
    public static ItemStack readDescriptor(RegistryFriendlyByteBuf buf) {
        ItemStack stack = ItemStack.STREAM_CODEC.decode(buf);
        if (stack == null || stack.isEmpty()) {
            throw new DecoderException("Empty descriptor on wire");
        }
        return stack.copyWithCount(1);
    }

    // ------------------------------------------------------------------ channel summaries

    public static void writeChannelSummary(RegistryFriendlyByteBuf buf, ChannelSummary summary) {
        buf.writeUUID(summary.id());
        buf.writeUtf(summary.name(), StorageLimits.MAX_NAME_BYTES);
        buf.writeUUID(summary.ownerId());
        buf.writeUtf(summary.ownerName(), MAX_PLAYER_NAME_BYTES);
        buf.writeBoolean(summary.publicAccess());
        buf.writeBoolean(summary.canManage());
        buf.writeBoolean(summary.bound());
        buf.writeVarInt(summary.installedDrives());
        buf.writeVarInt(summary.typeCapacity());
        buf.writeVarInt(summary.typeCount());
        buf.writeVarLong(summary.totalCount());
    }

    public static ChannelSummary readChannelSummary(RegistryFriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        String name = buf.readUtf(StorageLimits.MAX_NAME_BYTES);
        UUID ownerId = buf.readUUID();
        String ownerName = buf.readUtf(MAX_PLAYER_NAME_BYTES);
        boolean publicAccess = buf.readBoolean();
        boolean canManage = buf.readBoolean();
        boolean bound = buf.readBoolean();
        int installedDrives = buf.readVarInt();
        int typeCapacity = buf.readVarInt();
        int typeCount = buf.readVarInt();
        long totalCount = buf.readVarLong();
        if (installedDrives < 0 || installedDrives > StorageLimits.MAX_DRIVES
                || typeCapacity < 0 || typeCount < 0 || totalCount < 0L) {
            throw new DecoderException("Invalid ChannelSummary fields");
        }
        return new ChannelSummary(id, name, ownerId, ownerName, publicAccess, canManage, bound,
                installedDrives, typeCapacity, typeCount, totalCount);
    }
}
