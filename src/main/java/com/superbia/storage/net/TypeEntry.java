package com.superbia.storage.net;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** One snapshot row: type id, positive aggregated count and its canonical count-1 descriptor. */
public record TypeEntry(int typeId, long count, ItemStack descriptor) {
    public static final StreamCodec<RegistryFriendlyByteBuf, TypeEntry> STREAM_CODEC = StreamCodec.of(
            (buf, entry) -> {
                buf.writeVarInt(entry.typeId());
                buf.writeVarLong(entry.count());
                StorageCodecs.writeDescriptor(buf, entry.descriptor());
            },
            buf -> {
                int typeId = buf.readVarInt();
                long count = buf.readVarLong();
                if (typeId < 0 || count <= 0L) {
                    throw new DecoderException("Invalid TypeEntry header: typeId=" + typeId + " count=" + count);
                }
                ItemStack descriptor = StorageCodecs.readDescriptor(buf);
                return new TypeEntry(typeId, count, descriptor);
            });
}
