package com.superbia.storage;

import com.superbia.storage.net.DeltaEntry;
import com.superbia.storage.net.TypeEntry;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.connection.ConnectionType;

/**
 * Measures the exact encoded size of a single sync row with the same stream codecs the payloads
 * use. One scratch buffer is reused across measurements; server main thread only.
 */
final class SyncEntryMeter {
    private static final int INITIAL_CAPACITY = 4096;
    /** A buffer that grew past this for an oversized row is dropped instead of being pinned. */
    private static final int MAX_RETAINED_CAPACITY = 65536;

    private final RegistryAccess registries;
    private RegistryFriendlyByteBuf scratch;

    SyncEntryMeter(RegistryAccess registries) {
        this.registries = registries;
    }

    /** Bytes of one {@link TypeEntry}: type id varint, count varlong and the count-1 descriptor. */
    int measureTypeEntry(int typeId, long count, ItemStack descriptor) {
        return this.measure(TypeEntry.STREAM_CODEC, new TypeEntry(typeId, count, descriptor));
    }

    /** Bytes of one {@link DeltaEntry}; tombstones ({@code newCount == 0}) carry no descriptor. */
    int measureDeltaEntry(int typeId, long newCount, ItemStack descriptorOrNull) {
        return this.measure(DeltaEntry.STREAM_CODEC,
                new DeltaEntry(typeId, newCount, newCount > 0L ? descriptorOrNull : null));
    }

    private <T> int measure(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        RegistryFriendlyByteBuf buf = this.scratch();
        buf.clear();
        codec.encode(buf, value);
        int bytes = buf.readableBytes();
        buf.clear();
        if (buf.capacity() > MAX_RETAINED_CAPACITY) {
            this.scratch = null;
            if (buf.refCnt() > 0) {
                buf.release();
            }
        }
        return bytes;
    }

    private RegistryFriendlyByteBuf scratch() {
        RegistryFriendlyByteBuf buf = this.scratch;
        if (buf == null || buf.refCnt() <= 0) {
            buf = new RegistryFriendlyByteBuf(Unpooled.buffer(INITIAL_CAPACITY), this.registries,
                    ConnectionType.NEOFORGE);
            this.scratch = buf;
        }
        return buf;
    }

    /** Releases the scratch buffer. Safe to call repeatedly and after a previous release. */
    void release() {
        RegistryFriendlyByteBuf buf = this.scratch;
        this.scratch = null;
        if (buf != null && buf.refCnt() > 0) {
            buf.release();
        }
    }
}
