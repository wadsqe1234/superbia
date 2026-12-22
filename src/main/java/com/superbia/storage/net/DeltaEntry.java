package com.superbia.storage.net;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * One delta row: the final aggregated count of a type after the change. {@code newCount == 0} is a
 * deletion marker and carries no descriptor on the wire.
 */
public record DeltaEntry(int typeId, long newCount, ItemStack descriptor) {
    public static final StreamCodec<RegistryFriendlyByteBuf, DeltaEntry> STREAM_CODEC = StreamCodec.of(
            (buf, entry) -> {
                buf.writeVarInt(entry.typeId());
                buf.writeVarLong(entry.newCount());
                if (entry.newCount() > 0L) {
                    StorageCodecs.writeDescriptor(buf, entry.descriptor());
                }
            },
            buf -> {
                int typeId = buf.readVarInt();
                long newCount = buf.readVarLong();
                if (typeId < 0 || newCount < 0L) {
                    throw new DecoderException("Invalid DeltaEntry header: typeId=" + typeId + " newCount=" + newCount);
                }
                ItemStack descriptor = newCount > 0L ? StorageCodecs.readDescriptor(buf) : null;
                return new DeltaEntry(typeId, newCount, descriptor);
            });
}
