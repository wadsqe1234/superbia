package com.superbia.storage.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Global type table: {@code typeId -> canonical item descriptor (count 1)}.
 *
 * <p>Type ids are list indexes and never get reused or reordered. A descriptor that fails to load is
 * kept as an {@link ItemStack#EMPTY} placeholder so later ids stay stable. Server main thread only.</p>
 */
public final class TypeTable {
    private final List<ItemStack> byId = new ArrayList<>();
    private final Map<Key, Integer> index = new HashMap<>();

    /** Identity key for item + components (ignoring count), canonicalised to a private count-1 copy. */
    private static final class Key {
        final ItemStack stack;
        final int hash;

        Key(ItemStack canonical) {
            this.stack = canonical;
            this.hash = ItemStack.hashItemAndComponents(canonical);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key k && this.hash == k.hash
                    && ItemStack.isSameItemSameComponents(this.stack, k.stack);
        }

        @Override
        public int hashCode() {
            return this.hash;
        }
    }

    /** Returns the existing type id for any stack of that item+components, or {@code -1}. */
    public int find(ItemStack any) {
        if (any == null || any.isEmpty()) {
            return -1;
        }
        Integer id = this.index.get(new Key(any.copyWithCount(1)));
        return id == null ? -1 : id;
    }

    /** Returns the type id for the stack, appending a new entry when needed. Caller marks world data dirty. */
    public int intern(ItemStack any) {
        if (any == null || any.isEmpty()) {
            throw new IllegalArgumentException("Cannot intern an empty item stack");
        }
        int existing = find(any);
        if (existing >= 0) {
            return existing;
        }
        ItemStack canonical = any.copyWithCount(1);
        int id = this.byId.size();
        this.byId.add(canonical);
        this.index.put(new Key(canonical), id);
        return id;
    }

    /** Returns a count-1 copy of the descriptor, or {@link ItemStack#EMPTY} for invalid/unknown ids. */
    public ItemStack descriptor(int typeId) {
        if (typeId < 0 || typeId >= this.byId.size()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = this.byId.get(typeId);
        return stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
    }

    public int size() {
        return this.byId.size();
    }

    /** Returns the internal immutable-by-convention view (do not expose or mutate). */
    List<ItemStack> rawEntries() {
        return this.byId;
    }

    /** Serialises every slot in id order; empty placeholders become empty compounds. */
    public ListTag save() {
        ListTag list = new ListTag();
        for (ItemStack stack : this.byId) {
            if (stack.isEmpty()) {
                list.add(new CompoundTag());
                continue;
            }
            Tag saved = ItemStackTemplate.CODEC
                    .encodeStart(NbtOps.INSTANCE, ItemStackTemplate.fromNonEmptyStack(stack))
                    .result().orElse(null);
            list.add(saved instanceof CompoundTag compound ? compound : new CompoundTag());
        }
        return list;
    }

    /** Rebuilds a table; unparsable entries keep their index as {@link ItemStack#EMPTY}. */
    public static TypeTable load(ListTag tag) {
        TypeTable table = new TypeTable();
        if (tag == null) {
            return table;
        }
        for (int i = 0; i < tag.size(); i++) {
            CompoundTag compound = tag.getCompoundOrEmpty(i);
            ItemStack parsed = compound.isEmpty() ? ItemStack.EMPTY
                    : ItemStackTemplate.CODEC.parse(NbtOps.INSTANCE, compound)
                            .result().map(ItemStackTemplate::create).orElse(ItemStack.EMPTY);
            if (parsed.isEmpty()) {
                table.byId.add(ItemStack.EMPTY);
                continue;
            }
            ItemStack canonical = parsed.copyWithCount(1);
            int id = table.byId.size();
            table.byId.add(canonical);
            table.index.putIfAbsent(new Key(canonical), id);
        }
        return table;
    }
}
