package com.superbia.storage.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.superbia.storage.core.StorageLimits;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Drives carried by an array item ({@code superbia:array_drives} component): at most 10 entries with
 * unique slot indexes. Entries are normalised to ascending slot order on the wire.
 */
public record ArrayDriveContents(List<ArrayDriveSlot> entries) {
    public static final ArrayDriveContents EMPTY = new ArrayDriveContents(List.of());

    public ArrayDriveContents {
        if (entries == null) {
            throw new IllegalArgumentException("entries must not be null");
        }
        List<ArrayDriveSlot> copy = List.copyOf(entries);
        if (copy.size() > StorageLimits.MAX_DRIVES) {
            throw new IllegalArgumentException("Too many drive slots: " + copy.size());
        }
        boolean[] seen = new boolean[StorageLimits.MAX_DRIVES];
        for (ArrayDriveSlot entry : copy) {
            if (entry == null) {
                throw new IllegalArgumentException("drive entry must not be null");
            }
            int slot = entry.slot();
            if (seen[slot]) {
                throw new IllegalArgumentException("Duplicate drive slot: " + slot);
            }
            seen[slot] = true;
        }
        entries = copy;
    }

    public static final Codec<ArrayDriveContents> CODEC = ArrayDriveSlot.CODEC.listOf()
            .flatXmap(list -> {
                try {
                    return DataResult.success(new ArrayDriveContents(list));
                } catch (IllegalArgumentException e) {
                    return DataResult.error(e::getMessage);
                }
            }, contents -> DataResult.success(contents.entries()));

    public static final StreamCodec<RegistryFriendlyByteBuf, ArrayDriveContents> STREAM_CODEC = StreamCodec.of(
            (buf, contents) -> {
                List<ArrayDriveSlot> sorted = new ArrayList<>(contents.entries());
                sorted.sort(Comparator.comparingInt(ArrayDriveSlot::slot));
                buf.writeVarInt(sorted.size());
                for (ArrayDriveSlot entry : sorted) {
                    buf.writeByte(entry.slot());
                    ItemStack.STREAM_CODEC.encode(buf, entry.stack());
                }
            },
            buf -> {
                int count = buf.readVarInt();
                if (count < 0 || count > StorageLimits.MAX_DRIVES) {
                    throw new DecoderException("Bad ArrayDriveContents entry count: " + count);
                }
                List<ArrayDriveSlot> list = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    int slot = buf.readByte() & 0xFF;
                    ItemStack stack = ItemStack.STREAM_CODEC.decode(buf);
                    if (stack == null || stack.isEmpty()) {
                        throw new DecoderException("Empty drive stack in ArrayDriveContents");
                    }
                    try {
                        list.add(new ArrayDriveSlot(slot, stack));
                    } catch (IllegalArgumentException e) {
                        throw new DecoderException("Invalid ArrayDriveContents", e);
                    }
                }
                try {
                    return new ArrayDriveContents(list);
                } catch (IllegalArgumentException e) {
                    throw new DecoderException("Invalid ArrayDriveContents", e);
                }
            });

    public int size() {
        return this.entries.size();
    }

    public boolean isEmpty() {
        return this.entries.isEmpty();
    }
}
