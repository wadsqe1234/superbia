package com.superbia.recipe;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;

/** Network helpers for the optional remainder and durability-cost maps of the 9x9 recipes. */
final class PrideRecipeStreamCodecs {
    private static final int MAX_ENTRIES = 256;

    private PrideRecipeStreamCodecs() {}

    static void writeRemainders(RegistryFriendlyByteBuf buf, Map<String, ItemStack> remainders) {
        buf.writeVarInt(remainders.size());
        for (Map.Entry<String, ItemStack> entry : remainders.entrySet()) {
            buf.writeUtf(entry.getKey(), 16);
            ItemStack.STREAM_CODEC.encode(buf, entry.getValue());
        }
    }

    static Map<String, ItemStack> readRemainders(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) {
            throw new DecoderException("Bad pride recipe remainder count: " + size);
        }
        Map<String, ItemStack> remainders = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            String key = buf.readUtf(16);
            ItemStack remainder = ItemStack.STREAM_CODEC.decode(buf);
            remainders.put(key, remainder);
        }
        return remainders;
    }

    static void writeDurabilityCosts(RegistryFriendlyByteBuf buf, Map<String, Integer> costs) {
        buf.writeVarInt(costs.size());
        for (Map.Entry<String, Integer> entry : costs.entrySet()) {
            buf.writeUtf(entry.getKey(), 16);
            buf.writeVarInt(entry.getValue());
        }
    }

    static Map<String, Integer> readDurabilityCosts(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) {
            throw new DecoderException("Bad pride recipe durability cost count: " + size);
        }
        Map<String, Integer> costs = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            String key = buf.readUtf(16);
            costs.put(key, buf.readVarInt());
        }
        return costs;
    }
}
