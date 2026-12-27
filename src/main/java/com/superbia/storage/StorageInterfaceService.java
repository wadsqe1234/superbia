package com.superbia.storage;

import com.superbia.ModItems;
import com.superbia.block.BlackholeInterfaceBlockEntity;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.menu.BlackholeInterfaceMenu;
import com.superbia.storage.core.ChannelLedger;
import com.superbia.storage.core.IntLongMap;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.core.StorageLimits;
import com.superbia.storage.core.StorageRules;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.net.ChannelSummary;
import com.superbia.storage.net.InterfaceInfoPayload;
import com.superbia.storage.net.StorageCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Server-side logic of the Black Hole Interface: authoritative configuration actions, the info
 * payload and the per-tick transfer between the 27-slot buffer and the bound channel ledger.
 * Server main thread only.
 */
public final class StorageInterfaceService {
    private StorageInterfaceService() {}

    // ------------------------------------------------------------------ filter rules

    /** Whether {@code stack} is a canonical-count match for any entry of the filter list. */
    public static boolean containsStack(List<ItemStack> filters, @Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        for (ItemStack entry : filters) {
            if (!entry.isEmpty() && ItemStack.isSameItemSameComponents(entry, stack)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Live filter decision: blacklist rejects listed items (empty list accepts all); whitelist accepts
     * only listed items (empty list accepts none). Matching is by item and components, ignoring count.
     */
    public static boolean passesFilter(BlackholeInterfaceBlockEntity be, @Nullable ItemStack stack) {
        if (be == null || stack == null || stack.isEmpty()) {
            return false;
        }
        boolean listed = containsStack(be.filters, stack) || matchesTagFilters(be.tagFilters, stack);
        return be.filterMode == BlackholeInterfaceBlockEntity.FILTER_WHITELIST ? listed : !listed;
    }

    public static final String TAG_PREFIX_ITEM = "item:";
    public static final String TAG_PREFIX_BLOCK = "block:";

    /** Whether the stack is covered by any configured item or block tag filter. */
    public static boolean matchesTagFilters(List<String> tagFilters, @Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || tagFilters.isEmpty()) {
            return false;
        }
        for (String entry : tagFilters) {
            if (entry == null) {
                continue;
            }
            if (entry.startsWith(TAG_PREFIX_ITEM)) {
                Identifier id = Identifier.tryParse(entry.substring(TAG_PREFIX_ITEM.length()));
                if (id != null && stack.is(TagKey.create(Registries.ITEM, id))) {
                    return true;
                }
            } else if (entry.startsWith(TAG_PREFIX_BLOCK)) {
                Identifier id = Identifier.tryParse(entry.substring(TAG_PREFIX_BLOCK.length()));
                if (id != null && stack.getItem() instanceof BlockItem blockItem
                        && blockItem.getBlock().defaultBlockState().is(TagKey.create(Registries.BLOCK, id))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Representative icon for a stored tag filter; barrier only if the tag no longer resolves. */
    public static ItemStack tagFilterIcon(String entry) {
        try {
            if (entry != null && entry.startsWith(TAG_PREFIX_ITEM)) {
                Identifier id = Identifier.tryParse(entry.substring(TAG_PREFIX_ITEM.length()));
                if (id != null) {
                    // Target Registry offers getTagOrEmpty (Iterable) instead of the old Optional getTag.
                    Iterable<Holder<Item>> tag = BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, id));
                    for (Holder<Item> holder : tag) {
                        Item item = holder.value();
                        if (item != Items.AIR) {
                            return new ItemStack(item);
                        }
                    }
                }
            } else if (entry != null && entry.startsWith(TAG_PREFIX_BLOCK)) {
                Identifier id = Identifier.tryParse(entry.substring(TAG_PREFIX_BLOCK.length()));
                if (id != null) {
                    Iterable<Holder<net.minecraft.world.level.block.Block>> tag =
                            BuiltInRegistries.BLOCK.getTagOrEmpty(TagKey.create(Registries.BLOCK, id));
                    for (Holder<net.minecraft.world.level.block.Block> holder : tag) {
                        Item item = holder.value().asItem();
                        if (item != Items.AIR) {
                            return new ItemStack(item);
                        }
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Fall through to the barrier placeholder below.
        }
        return new ItemStack(Items.BARRIER);
    }

    /**
     * Target-26 replacement for the old {@code Registry#getTag(TagKey).isPresent()} existence check:
     * the tag counts as present even when it currently resolves to an empty holder set.
     */
    private static <T> boolean isTagPresent(Registry<T> registry, TagKey<T> key) {
        return registry.getTags().anyMatch(tag -> tag.key().equals(key));
    }

    // ------------------------------------------------------------------ info payload

    public static void sendInfo(ServerPlayer player, BlackholeInterfaceBlockEntity be) {
        if (player == null || be == null || be.isRemoved()) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        manager.sendTo(player, buildInfo(player, be));
    }

    public static InterfaceInfoPayload buildInfo(ServerPlayer viewer, BlackholeInterfaceBlockEntity be) {
        StorageManager manager = StorageManager.get(viewer.level().getServer());
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = be.boundChannel == null ? null : data.findChannel(be.boundChannel);
        boolean active = channel != null && be.boundBy != null
                && StorageRules.canAccess(channel.mode, channel.owner, channel.whitelist, be.boundBy);
        boolean stale = be.boundChannel != null && !active;
        UUID channelId = be.boundChannel == null ? InterfaceInfoPayload.ZERO_UUID : be.boundChannel;
        String channelName = channel != null ? channel.name
                : (be.boundChannelName == null ? "" : be.boundChannelName);

        List<ItemStack> filters = new ArrayList<>();
        for (ItemStack filter : be.filters) {
            if (!filter.isEmpty() && filters.size() < BlackholeInterfaceBlockEntity.FILTER_LIMIT) {
                filters.add(filter.copyWithCount(1));
            }
        }
        List<String> tagFilters = new ArrayList<>();
        List<ItemStack> tagIcons = new ArrayList<>();
        for (String entry : be.tagFilters) {
            if (entry != null && !entry.isEmpty()
                    && filters.size() + tagFilters.size() < BlackholeInterfaceBlockEntity.FILTER_LIMIT) {
                tagFilters.add(entry);
                tagIcons.add(tagFilterIcon(entry));
            }
        }

        boolean canConfigure = canConfigure(be, viewer);
        List<ChannelSummary> bindable = new ArrayList<>();
        if (canConfigure && !active) {
            for (ChannelRecord candidate : data.channels.values()) {
                if (!StorageRules.canAccess(candidate.mode, candidate.owner, candidate.whitelist, viewer.getUUID())) {
                    continue;
                }
                bindable.add(summarize(manager, candidate, viewer.getUUID()));
                if (bindable.size() >= StorageCodecs.MAX_CHANNEL_SUMMARIES) {
                    break;
                }
            }
        }
        return new InterfaceInfoPayload(be.getBlockPos().asLong(), active, stale, channelId, channelName,
                be.mode, be.filterMode, be.autoPickup, be.pickupRadius, filters, tagFilters, tagIcons, bindable,
                canConfigure);
    }

    private static ChannelSummary summarize(StorageManager manager, ChannelRecord channel, UUID viewerId) {
        return new ChannelSummary(
                channel.id,
                channel.name,
                channel.owner,
                manager.resolveName(channel.owner),
                channel.isPublic(),
                StorageRules.canManage(channel.owner, viewerId),
                channel.boundArray != null,
                channel.ledger.driveCount(),
                channel.ledger.typeCapacity(),
                channel.ledger.typeCount(),
                channel.ledger.totalCount());
    }

    // ------------------------------------------------------------------ permissions

    /** Interface owners may configure; an ownerless (e.g. creative-placed) interface may be claimed by the first configurator. */
    public static boolean canConfigure(BlackholeInterfaceBlockEntity be, @Nullable ServerPlayer player) {
        if (be == null || player == null) {
            return false;
        }
        return be.owner == null || be.owner.equals(player.getUUID());
    }

    private static boolean claimOwnership(BlackholeInterfaceBlockEntity be, ServerPlayer player) {
        if (be.owner == null) {
            be.owner = player.getUUID();
            be.setChanged();
            return true;
        }
        return false;
    }

    /** The bound channel while the binding is active (channel exists and {@code boundBy} may access it), else {@code null}. */
    @Nullable
    private static ChannelRecord activeChannel(BlackholeInterfaceBlockEntity be, StorageManager manager) {
        if (be.boundChannel == null || be.boundBy == null) {
            return null;
        }
        ChannelRecord channel = manager.data().findChannel(be.boundChannel);
        if (channel == null) {
            return null;
        }
        return StorageRules.canAccess(channel.mode, channel.owner, channel.whitelist, be.boundBy) ? channel : null;
    }

    // ------------------------------------------------------------------ C2S handlers

    @Nullable
    private static BlackholeInterfaceBlockEntity interfaceFromMenu(ServerPlayer player, long packedPos) {
        if (player == null || !(player.containerMenu instanceof BlackholeInterfaceMenu menu)) {
            return null;
        }
        BlockPos target = BlockPos.of(packedPos);
        if (!menu.pos().equals(target)) {
            return null;
        }
        BlackholeInterfaceBlockEntity be = menu.be();
        if (be == null || be.isRemoved() || be.getLevel() != player.level()) {
            return null;
        }
        if (be.getType() != InterfaceRegistrations.BLOCK_ENTITY.get()) {
            return null;
        }
        if (!(player.level().getBlockEntity(target) instanceof BlackholeInterfaceBlockEntity current) || current != be) {
            return null;
        }
        if (!Container.stillValidBlockEntity(be, player)) {
            return null;
        }
        return be;
    }

    public static void handleBind(ServerPlayer player, long packedPos, UUID channelId) {
        BlackholeInterfaceBlockEntity be = interfaceFromMenu(player, packedPos);
        if (be == null) {
            return;
        }
        finish(player, be, bind(player, be, channelId));
    }

    public static void handleUnbind(ServerPlayer player, long packedPos) {
        BlackholeInterfaceBlockEntity be = interfaceFromMenu(player, packedPos);
        if (be == null) {
            return;
        }
        finish(player, be, unbind(player, be));
    }

    public static void handleSetMode(ServerPlayer player, long packedPos, int mode) {
        BlackholeInterfaceBlockEntity be = interfaceFromMenu(player, packedPos);
        if (be == null) {
            return;
        }
        finish(player, be, setMode(player, be, mode));
    }

    public static void handleSetAutoPickup(ServerPlayer player, long packedPos, boolean enabled) {
        BlackholeInterfaceBlockEntity be = interfaceFromMenu(player, packedPos);
        if (be == null) {
            return;
        }
        finish(player, be, setAutoPickup(player, be, enabled));
    }

    public static void handleSetPickupRadius(ServerPlayer player, long packedPos, int radius) {
        BlackholeInterfaceBlockEntity be = interfaceFromMenu(player, packedPos);
        if (be == null) {
            return;
        }
        finish(player, be, setPickupRadius(player, be, radius));
    }

    public static void handleSetFilterMode(ServerPlayer player, long packedPos, int filterMode) {
        BlackholeInterfaceBlockEntity be = interfaceFromMenu(player, packedPos);
        if (be == null) {
            return;
        }
        finish(player, be, setFilterMode(player, be, filterMode));
    }

    public static void handleFilterAdd(ServerPlayer player, long packedPos) {
        BlackholeInterfaceBlockEntity be = interfaceFromMenu(player, packedPos);
        if (be == null) {
            return;
        }
        ItemStack carried = player.containerMenu.getCarried();
        finish(player, be, addFilter(player, be, carried));
    }

    public static void handleFilterAddByName(ServerPlayer player, long packedPos, String registryName) {
        BlackholeInterfaceBlockEntity be = interfaceFromMenu(player, packedPos);
        if (be == null) {
            return;
        }
        finish(player, be, addFilterByName(player, be, registryName));
    }

    public static void handleFilterRemove(ServerPlayer player, long packedPos, int index) {
        BlackholeInterfaceBlockEntity be = interfaceFromMenu(player, packedPos);
        if (be == null) {
            return;
        }
        finish(player, be, removeFilter(player, be, index));
    }

    private static void finish(ServerPlayer player, BlackholeInterfaceBlockEntity be, StorageFeedback result) {
        StorageManager manager = StorageManager.get(player.level().getServer());
        manager.sendFeedback(player, result);
        // Always resend: the action may have claimed ownership even when the visible value did not change.
        sendInfo(player, be);
    }

    // ------------------------------------------------------------------ configuration actions

    public static StorageFeedback bind(ServerPlayer player, BlackholeInterfaceBlockEntity be, @Nullable UUID channelId) {
        if (player == null || be == null || be.isRemoved()) {
            return StorageFeedback.INVALID_REQUEST;
        }
        if (!canConfigure(be, player)) {
            return StorageFeedback.NOT_OWNER;
        }
        if (channelId == null) {
            return StorageFeedback.INVALID_REQUEST;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        ChannelRecord channel = manager.data().findChannel(channelId);
        if (channel == null) {
            return StorageFeedback.CHANNEL_NOT_FOUND;
        }
        if (!StorageRules.canAccess(channel.mode, channel.owner, channel.whitelist, player.getUUID())) {
            return StorageFeedback.NO_ACCESS;
        }
        if (activeChannel(be, manager) != null) {
            return StorageFeedback.ALREADY_BOUND;
        }
        claimOwnership(be, player);
        be.boundChannel = channel.id;
        be.boundChannelName = channel.name;
        be.boundBy = player.getUUID();
        be.lastBindingActive = true;
        be.setChanged();
        be.bumpInfoVersion();
        return StorageFeedback.OK;
    }

    public static StorageFeedback unbind(ServerPlayer player, BlackholeInterfaceBlockEntity be) {
        if (player == null || be == null || be.isRemoved()) {
            return StorageFeedback.INVALID_REQUEST;
        }
        if (!canConfigure(be, player)) {
            return StorageFeedback.NOT_OWNER;
        }
        boolean hadBinding = be.boundChannel != null || be.boundBy != null
                || (be.boundChannelName != null && !be.boundChannelName.isEmpty());
        if (!hadBinding) {
            return StorageFeedback.NOT_BOUND;
        }
        claimOwnership(be, player);
        be.boundChannel = null;
        be.boundChannelName = "";
        be.boundBy = null;
        be.lastBindingActive = false;
        be.setChanged();
        be.bumpInfoVersion();
        return StorageFeedback.OK;
    }

    public static StorageFeedback setMode(ServerPlayer player, BlackholeInterfaceBlockEntity be, int mode) {
        if (player == null || be == null || be.isRemoved()) {
            return StorageFeedback.INVALID_REQUEST;
        }
        if (!canConfigure(be, player)) {
            return StorageFeedback.NOT_OWNER;
        }
        if (mode != BlackholeInterfaceBlockEntity.MODE_INSERT && mode != BlackholeInterfaceBlockEntity.MODE_EXTRACT) {
            return StorageFeedback.INVALID_REQUEST;
        }
        boolean claimed = claimOwnership(be, player);
        if (be.mode != mode) {
            be.mode = mode;
            if (mode == BlackholeInterfaceBlockEntity.MODE_EXTRACT) {
                // Auto-pickup only exists in insert mode; switching away turns it off explicitly.
                be.autoPickup = false;
            }
            be.setChanged();
            be.bumpInfoVersion();
        } else if (claimed) {
            be.bumpInfoVersion();
        }
        return StorageFeedback.OK;
    }

    /** Enables or disables drop vacuuming; enabling is only accepted while in insert mode. */
    public static StorageFeedback setAutoPickup(ServerPlayer player, BlackholeInterfaceBlockEntity be,
                                                boolean enabled) {
        if (player == null || be == null || be.isRemoved()) {
            return StorageFeedback.INVALID_REQUEST;
        }
        if (!canConfigure(be, player)) {
            return StorageFeedback.NOT_OWNER;
        }
        if (enabled && be.mode != BlackholeInterfaceBlockEntity.MODE_INSERT) {
            return StorageFeedback.INVALID_REQUEST;
        }
        boolean claimed = claimOwnership(be, player);
        if (be.autoPickup != enabled) {
            be.autoPickup = enabled;
            be.setChanged();
            be.bumpInfoVersion();
        } else if (claimed) {
            be.bumpInfoVersion();
        }
        return StorageFeedback.OK;
    }

    /** Sets the pick-up cube half-width (0..5 -> side 1..11), only configurable in insert mode. */
    public static StorageFeedback setPickupRadius(ServerPlayer player, BlackholeInterfaceBlockEntity be, int radius) {
        if (player == null || be == null || be.isRemoved()) {
            return StorageFeedback.INVALID_REQUEST;
        }
        if (!canConfigure(be, player)) {
            return StorageFeedback.NOT_OWNER;
        }
        if (radius < BlackholeInterfaceBlockEntity.MIN_PICKUP_RADIUS
                || radius > BlackholeInterfaceBlockEntity.MAX_PICKUP_RADIUS
                || be.mode != BlackholeInterfaceBlockEntity.MODE_INSERT) {
            return StorageFeedback.INVALID_REQUEST;
        }
        boolean claimed = claimOwnership(be, player);
        if (be.pickupRadius != radius) {
            be.pickupRadius = radius;
            be.setChanged();
            be.bumpInfoVersion();
        } else if (claimed) {
            be.bumpInfoVersion();
        }
        return StorageFeedback.OK;
    }

    public static StorageFeedback setFilterMode(ServerPlayer player, BlackholeInterfaceBlockEntity be, int filterMode) {
        if (player == null || be == null || be.isRemoved()) {
            return StorageFeedback.INVALID_REQUEST;
        }
        if (!canConfigure(be, player)) {
            return StorageFeedback.NOT_OWNER;
        }
        if (filterMode != BlackholeInterfaceBlockEntity.FILTER_BLACKLIST
                && filterMode != BlackholeInterfaceBlockEntity.FILTER_WHITELIST) {
            return StorageFeedback.INVALID_REQUEST;
        }
        boolean claimed = claimOwnership(be, player);
        if (be.filterMode != filterMode) {
            be.filterMode = filterMode;
            be.setChanged();
            be.bumpInfoVersion();
        } else if (claimed) {
            be.bumpInfoVersion();
        }
        return StorageFeedback.OK;
    }

    /** Adds a canonical count-1 copy of {@code carried}; never consumes the carried stack. */
    public static StorageFeedback addFilter(ServerPlayer player, BlackholeInterfaceBlockEntity be, @Nullable ItemStack carried) {
        if (player == null || be == null || be.isRemoved()) {
            return StorageFeedback.INVALID_REQUEST;
        }
        if (!canConfigure(be, player)) {
            return StorageFeedback.NOT_OWNER;
        }
        if (carried == null || carried.isEmpty()) {
            return StorageFeedback.NOTHING_HELD;
        }
        ItemStack canonical = carried.copyWithCount(1);
        if (containsStack(be.filters, canonical)) {
            // Already listed: no duplicate is added. Reuse a frozen feedback code; the interface screen words it.
            return StorageFeedback.ALREADY_WHITELISTED;
        }
        if (be.filters.size() + be.tagFilters.size() >= BlackholeInterfaceBlockEntity.FILTER_LIMIT) {
            // The feedback ordinal table is frozen; the interface screen maps this code to its own wording.
            return StorageFeedback.WHITELIST_FULL;
        }
        claimOwnership(be, player);
        be.filters.add(canonical);
        be.setChanged();
        be.bumpInfoVersion();
        return StorageFeedback.OK;
    }

    /**
     * Adds a canonical count-1 stack of a registered item looked up by registry name (for example
     * {@code minecraft:diamond} or {@code superbia:artificial_bedrock}). A bare path defaults to the
     * {@code minecraft} namespace; matching is case-insensitive. Duplicate/full handling is the same
     * as adding the carried item.
     */
    public static StorageFeedback addFilterByName(ServerPlayer player, BlackholeInterfaceBlockEntity be,
                                                  @Nullable String rawName) {
        if (player == null || be == null || be.isRemoved()) {
            return StorageFeedback.INVALID_REQUEST;
        }
        if (!canConfigure(be, player)) {
            return StorageFeedback.NOT_OWNER;
        }
        if (rawName == null) {
            return StorageFeedback.ITEM_NOT_FOUND;
        }
        String name = rawName.trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty() || name.length() > 128) {
            return StorageFeedback.ITEM_NOT_FOUND;
        }
        if (name.startsWith("#")) {
            String tagName = name.substring(1);
            if (tagName.isEmpty()) {
                return StorageFeedback.ITEM_NOT_FOUND;
            }
            if (tagName.indexOf(':') < 0) {
                tagName = "minecraft:" + tagName;
            }
            Identifier tagId = Identifier.tryParse(tagName);
            if (tagId == null) {
                return StorageFeedback.ITEM_NOT_FOUND;
            }
            String entry;
            if (isTagPresent(BuiltInRegistries.ITEM, TagKey.create(Registries.ITEM, tagId))) {
                entry = TAG_PREFIX_ITEM + tagId;
            } else if (isTagPresent(BuiltInRegistries.BLOCK, TagKey.create(Registries.BLOCK, tagId))) {
                entry = TAG_PREFIX_BLOCK + tagId;
            } else {
                return StorageFeedback.ITEM_NOT_FOUND;
            }
            if (be.tagFilters.contains(entry)) {
                return StorageFeedback.ALREADY_WHITELISTED;
            }
            if (be.filters.size() + be.tagFilters.size() >= BlackholeInterfaceBlockEntity.FILTER_LIMIT) {
                return StorageFeedback.WHITELIST_FULL;
            }
            claimOwnership(be, player);
            be.tagFilters.add(entry);
            be.setChanged();
            be.bumpInfoVersion();
            return StorageFeedback.OK;
        }
        if (name.indexOf(':') < 0) {
            name = "minecraft:" + name;
        }
        Identifier id = Identifier.tryParse(name);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            return StorageFeedback.ITEM_NOT_FOUND;
        }
        // Target Registry#get(Identifier) returns Optional<Holder.Reference<Item>>; getValue is the
        // direct nullable Item lookup replacing the old defaulted-registry get.
        net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.getValue(id);
        if (item == null) {
            return StorageFeedback.ITEM_NOT_FOUND;
        }
        return addFilter(player, be, new ItemStack(item));
    }

    public static StorageFeedback removeFilter(ServerPlayer player, BlackholeInterfaceBlockEntity be, int index) {
        if (player == null || be == null || be.isRemoved()) {
            return StorageFeedback.INVALID_REQUEST;
        }
        if (!canConfigure(be, player)) {
            return StorageFeedback.NOT_OWNER;
        }
        int total = be.filters.size() + be.tagFilters.size();
        if (index < 0 || index >= total) {
            return StorageFeedback.INVALID_REQUEST;
        }
        claimOwnership(be, player);
        if (index < be.filters.size()) {
            be.filters.remove(index);
        } else {
            be.tagFilters.remove(index - be.filters.size());
        }
        be.setChanged();
        be.bumpInfoVersion();
        return StorageFeedback.OK;
    }

    // ------------------------------------------------------------------ server tick

    /** Per-tick entry: refreshes the cached binding name/validity, then moves up to the budget of items. */
    public static void tick(BlackholeInterfaceBlockEntity be, StorageManager manager) {
        if (be == null || be.isRemoved()) {
            return;
        }
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = be.boundChannel == null ? null : data.findChannel(be.boundChannel);
        boolean active = channel != null && be.boundBy != null
                && StorageRules.canAccess(channel.mode, channel.owner, channel.whitelist, be.boundBy);
        boolean refresh = false;
        if (channel != null && !channel.name.equals(be.boundChannelName)) {
            be.boundChannelName = channel.name;
            be.setChanged();
            refresh = true;
        }
        if (active != be.lastBindingActive || refresh) {
            be.lastBindingActive = active;
            be.bumpInfoVersion();
        }
        if (!active) {
            return;
        }
        if (be.mode == BlackholeInterfaceBlockEntity.MODE_INSERT) {
            if (be.autoPickup) {
                pickupDrops(be);
            }
            tickInsert(be, manager, data, channel);
        } else if (be.mode == BlackholeInterfaceBlockEntity.MODE_EXTRACT) {
            tickExtract(be, manager, data, channel);
        }
    }

    /**
     * INSERT-mode auto-pickup: pulls matching item entities inside the centered cube into the real
     * 27-slot buffer. Only as many items as fit (and up to the per-step budget) leave the ground;
     * the normal insert pass then moves filtered buffer items into the channel in the same step.
     */
    private static void pickupDrops(BlackholeInterfaceBlockEntity be) {
        if (!(be.getLevel() instanceof ServerLevel level)) {
            return;
        }
        int radius = Math.max(BlackholeInterfaceBlockEntity.MIN_PICKUP_RADIUS,
                Math.min(BlackholeInterfaceBlockEntity.MAX_PICKUP_RADIUS, be.pickupRadius));
        BlockPos pos = be.getBlockPos();
        AABB box = new AABB(pos.getX() - radius, pos.getY() - radius, pos.getZ() - radius,
                pos.getX() + radius + 1.0D, pos.getY() + radius + 1.0D, pos.getZ() + radius + 1.0D);
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, box,
                entity -> entity.isAlive() && !entity.isRemoved());
        int budget = BlackholeInterfaceBlockEntity.PICKUP_ITEMS_PER_STEP;
        boolean changed = false;
        for (ItemEntity drop : drops) {
            if (budget <= 0) {
                break;
            }
            if (!drop.isAlive() || drop.isRemoved()) {
                continue;
            }
            ItemStack stack = drop.getItem();
            if (stack.isEmpty() || stack.is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()) || !passesFilter(be, stack)) {
                continue;
            }
            int want = Math.min(stack.getCount(), budget);
            long room = bucketRoom(be, stack, want);
            int take = (int) Math.min((long) want, room);
            if (take <= 0) {
                continue;
            }
            int placed = addToBucket(be, stack, take);
            if (placed <= 0) {
                continue;
            }
            stack.shrink(placed);
            if (stack.isEmpty()) {
                drop.discard();
            } else {
                // Push the reduced count to tracking clients for partially collected stacks.
                drop.setItem(stack);
            }
            budget -= placed;
            changed = true;
        }
        if (changed) {
            be.setChanged();
        }
    }

    /** INSERT: moves filtered buffer stacks into the channel ledger, creating types only when pre-checks pass. */
    private static void tickInsert(BlackholeInterfaceBlockEntity be, StorageManager manager,
                                   SuperbiaStorageData data, ChannelRecord channel) {
        ChannelLedger ledger = channel.ledger;
        IntLongMap changed = new IntLongMap();
        int budget = BlackholeInterfaceBlockEntity.TRANSFER_BUDGET;
        for (int slot = 0; slot < BlackholeInterfaceBlockEntity.SLOT_COUNT && budget > 0; slot++) {
            ItemStack stack = be.items.get(slot);
            if (stack.isEmpty() || !passesFilter(be, stack)) {
                continue;
            }
            int amount = Math.min(stack.getCount(), budget);
            if (amount <= 0) {
                break;
            }
            ItemStack canonical = stack.copyWithCount(1);
            int typeId = data.types.find(canonical);
            if (typeId < 0) {
                // New global type: pre-check capacity and type slots before intern-and-credit.
                if (ledger.totalCount() >= StorageLimits.MAX_TOTAL_COUNT) {
                    continue;
                }
                if (!ledger.hasFreeTypeSlotOnSomeDrive()) {
                    continue;
                }
                int predicted = data.types.size();
                long accepted = ledger.insert(predicted, amount, true);
                if (accepted <= 0L) {
                    continue;
                }
                int interned = data.types.intern(canonical);
                data.markDirty();
                if (interned != predicted) {
                    // The predicted id was not used; do not credit a different type.
                    continue;
                }
                typeId = interned;
            } else if (ledger.totalCount() >= StorageLimits.MAX_TOTAL_COUNT) {
                continue;
            }
            long added = ledger.insert(typeId, amount, false);
            if (added <= 0L) {
                continue;
            }
            int moved = (int) Math.min(added, (long) amount);
            stack.shrink(moved);
            if (stack.isEmpty()) {
                be.items.set(slot, ItemStack.EMPTY);
            }
            changed.put(typeId, 1L);
            budget -= moved;
            be.setChanged();
        }
        if (!changed.isEmpty()) {
            manager.afterContentMutation(channel, changed);
        }
    }

    /** EXTRACT: fills matching partial stacks and empty buffer slots from filtered channel types, in ascending type id order. */
    private static void tickExtract(BlackholeInterfaceBlockEntity be, StorageManager manager,
                                    SuperbiaStorageData data, ChannelRecord channel) {
        if (be.filterMode == BlackholeInterfaceBlockEntity.FILTER_WHITELIST
                && be.filters.isEmpty() && be.tagFilters.isEmpty()) {
            return;
        }
        boolean hasEmptySlot = false;
        boolean bufferHasRoom = false;
        for (int slot = 0; slot < BlackholeInterfaceBlockEntity.SLOT_COUNT; slot++) {
            ItemStack existing = be.items.get(slot);
            if (existing.isEmpty()) {
                hasEmptySlot = true;
                bufferHasRoom = true;
                break;
            }
            if (existing.getCount() < Math.min(BlackholeInterfaceBlockEntity.CONTAINER_STACK_LIMIT, existing.getMaxStackSize())) {
                bufferHasRoom = true;
            }
        }
        if (!bufferHasRoom) {
            return;
        }
        ChannelLedger ledger = channel.ledger;
        // Rebuild the candidate index only when the binding/filter configuration or the channel's
        // set of present type ids changed. Own extractions only change counts and reuse the cache.
        long generation = ledger.typeGeneration();
        if (!channel.id.equals(be.exportCacheChannelId) || be.exportCacheGeneration != generation
                || be.exportCacheInfoVersion != be.infoVersion()) {
            be.exportTypeCache.clear();
            ledger.forEachType((typeId, count) -> {
                if (count <= 0L) {
                    return;
                }
                ItemStack descriptor = data.types.descriptor(typeId);
                if (!descriptor.isEmpty() && passesFilter(be, descriptor)) {
                    be.exportTypeCache.add(typeId);
                }
            });
            be.exportTypeCache.sort(Comparator.naturalOrder());
            be.exportCursor = 0;
            be.exportCacheChannelId = channel.id;
            be.exportCacheGeneration = generation;
            be.exportCacheInfoVersion = be.infoVersion();
        }
        if (be.exportTypeCache.isEmpty()) {
            return;
        }
        IntLongMap changed = new IntLongMap();
        int budget = BlackholeInterfaceBlockEntity.TRANSFER_BUDGET;
        int remaining = be.exportTypeCache.size();
        int index = be.exportCursor;
        if (index < 0 || index >= be.exportTypeCache.size()) {
            index = 0;
        }
        while (budget > 0 && remaining > 0 && !be.exportTypeCache.isEmpty()) {
            if (index >= be.exportTypeCache.size()) {
                index = 0;
            }
            int typeId = be.exportTypeCache.get(index);
            long have = ledger.getCount(typeId);
            if (have <= 0L) {
                // Drop drained ids lazily so long-running interfaces do not accumulate dead entries.
                be.exportTypeCache.remove(index);
                remaining--;
                if (index >= be.exportTypeCache.size()) {
                    index = 0;
                }
                continue;
            }
            remaining--;
            ItemStack descriptor = data.types.descriptor(typeId);
            if (descriptor.isEmpty()) {
                index++;
                continue;
            }
            long room = bucketRoom(be, descriptor, budget);
            if (room <= 0L) {
                // With an empty slot any valid stack fits; otherwise another type may still match a partial stack.
                if (hasEmptySlot) {
                    break;
                }
                index++;
                continue;
            }
            long take = Math.min(have, Math.min(room, (long) budget));
            if (take <= 0L) {
                index++;
                continue;
            }
            long removed = ledger.extract(typeId, take, false);
            if (removed <= 0L) {
                index++;
                continue;
            }
            int placed = addToBucket(be, descriptor, (int) removed);
            if (placed < removed) {
                // Placement should always fit the capacity computed above; restore anything that did not.
                long restored = ledger.insert(typeId, removed - placed, false);
                removed -= restored;
            }
            if (removed <= 0L) {
                index++;
                continue;
            }
            changed.put(typeId, 1L);
            budget -= (int) removed;
            be.setChanged();
            index++;
        }
        be.exportCursor = be.exportTypeCache.isEmpty() ? 0 : index % be.exportTypeCache.size();
        if (!changed.isEmpty()) {
            manager.afterContentMutation(channel, changed);
        }
    }

    /** Total amount of {@code descriptor} the buffer can still accept, capped at {@code cap}. */
    private static long bucketRoom(BlackholeInterfaceBlockEntity be, ItemStack descriptor, int cap) {
        int limit = Math.min(BlackholeInterfaceBlockEntity.CONTAINER_STACK_LIMIT, descriptor.getMaxStackSize());
        if (limit <= 0) {
            return 0L;
        }
        long room = 0L;
        for (int slot = 0; slot < BlackholeInterfaceBlockEntity.SLOT_COUNT; slot++) {
            ItemStack existing = be.items.get(slot);
            if (existing.isEmpty()) {
                room += limit;
            } else if (ItemStack.isSameItemSameComponents(existing, descriptor)) {
                room += Math.max(0, limit - existing.getCount());
            }
            if (room >= cap) {
                return cap;
            }
        }
        return room;
    }

    /** Adds up to {@code amount} items: first onto matching partial stacks, then into empty slots. */
    private static int addToBucket(BlackholeInterfaceBlockEntity be, ItemStack descriptor, int amount) {
        int remaining = amount;
        int limit = Math.min(BlackholeInterfaceBlockEntity.CONTAINER_STACK_LIMIT, descriptor.getMaxStackSize());
        if (limit <= 0 || remaining <= 0) {
            return 0;
        }
        for (int slot = 0; slot < BlackholeInterfaceBlockEntity.SLOT_COUNT && remaining > 0; slot++) {
            ItemStack existing = be.items.get(slot);
            if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, descriptor)) {
                continue;
            }
            int room = Math.max(0, limit - existing.getCount());
            if (room <= 0) {
                continue;
            }
            int add = Math.min(room, remaining);
            existing.grow(add);
            remaining -= add;
        }
        for (int slot = 0; slot < BlackholeInterfaceBlockEntity.SLOT_COUNT && remaining > 0; slot++) {
            if (!be.items.get(slot).isEmpty()) {
                continue;
            }
            int add = Math.min(limit, remaining);
            be.items.set(slot, descriptor.copyWithCount(add));
            remaining -= add;
        }
        return amount - remaining;
    }
}
