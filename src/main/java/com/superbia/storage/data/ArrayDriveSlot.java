package com.superbia.storage.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.superbia.storage.core.StorageLimits;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

/** One occupied drive slot carried by an array item: slot index 0..9 and a single drive stack. */
public record ArrayDriveSlot(int slot, ItemStack stack) {
    public ArrayDriveSlot {
        if (slot < 0 || slot >= StorageLimits.MAX_DRIVES) {
            throw new IllegalArgumentException("slot out of range: " + slot);
        }
        if (stack == null || stack.isEmpty()) {
            throw new IllegalArgumentException("drive stack must not be empty");
        }
        stack = stack.copyWithCount(1);
    }

    public static final Codec<ArrayDriveSlot> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    Codec.INT.fieldOf("slot").forGetter(ArrayDriveSlot::slot),
                    ItemStackTemplate.CODEC.xmap(ItemStackTemplate::create, ItemStackTemplate::fromNonEmptyStack)
                            .fieldOf("stack").forGetter(ArrayDriveSlot::stack))
            .apply(instance, ArrayDriveSlot::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ArrayDriveSlot> STREAM_CODEC = StreamCodec.of(
            (buf, entry) -> {
                buf.writeByte(entry.slot());
                ItemStack.STREAM_CODEC.encode(buf, entry.stack());
            },
            buf -> {
                int slot = buf.readByte() & 0xFF;
                ItemStack stack = ItemStack.STREAM_CODEC.decode(buf);
                try {
                    return new ArrayDriveSlot(slot, stack);
                } catch (IllegalArgumentException e) {
                    throw new DecoderException("Invalid ArrayDriveSlot", e);
                }
            });
}
