package com.superbia.api.storage;

import com.superbia.ModItems;
import com.superbia.block.BlackholeInterfaceBlockEntity;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.IntLongMap;
import com.superbia.storage.core.StorageRules;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Programmatic server-side facade for storage channels. All methods taking a {@link MinecraftServer}
 * must be called on the server thread. Mutating methods check access for {@code actorId} and return
 * the amount actually moved; callers are responsible for consuming/providing the matching physical
 * items on their side (logical credits/debits only, like any inventory API).
 */
public final class StorageApi {
    public static final int API_VERSION = 1;
    public static final int MAX_CONTENT_PAGE = 1024;

    private StorageApi() {}

    private static StorageManager manager(MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        if (!server.isSameThread()) {
            throw new IllegalStateException("StorageApi must be called on the server thread");
        }
        return StorageManager.get(server);
    }

    private static StorageChannelInfo info(ChannelRecord channel) {
        return new StorageChannelInfo(channel.id, channel.name, channel.owner, channel.isPublic(),
                channel.ledger.driveCount(), channel.ledger.typeCapacity(), channel.ledger.typeCount(),
                channel.ledger.totalCount());
    }

    private static boolean canAccess(ChannelRecord channel, @Nullable UUID actorId) {
        return actorId != null && StorageRules.canAccess(channel.mode, channel.owner, channel.whitelist, actorId);
    }

    public static Optional<StorageChannelInfo> channel(MinecraftServer server, @Nullable UUID channelId) {
        if (channelId == null) {
            return Optional.empty();
        }
        ChannelRecord channel = manager(server).data().findChannel(channelId);
        return channel == null ? Optional.empty() : Optional.of(info(channel));
    }

    /** Channels {@code viewerId} may currently read/write, ordered by name then id. */
    public static List<StorageChannelInfo> accessibleChannels(MinecraftServer server, @Nullable UUID viewerId) {
        List<StorageChannelInfo> result = new ArrayList<>();
        if (viewerId == null) {
            return result;
        }
        for (ChannelRecord channel : manager(server).data().channels.values()) {
            if (canAccess(channel, viewerId)) {
                result.add(info(channel));
            }
        }
        result.sort(Comparator.comparing(StorageChannelInfo::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(StorageChannelInfo::id));
        return List.copyOf(result);
    }

    public static boolean canAccess(MinecraftServer server, @Nullable UUID channelId, @Nullable UUID actorId) {
        if (channelId == null) {
            return false;
        }
        ChannelRecord channel = manager(server).data().findChannel(channelId);
        return channel != null && canAccess(channel, actorId);
    }

    /**
     * Stable page of stored types ordered by internal type id (insertion order of first discovery).
     * Unauthorized/unknown channels return an empty list; all returned stacks are defensive copies.
     */
    public static List<StorageStoredType> contents(MinecraftServer server, @Nullable UUID channelId,
                                                   @Nullable UUID viewerId, int offset, int limit) {
        if (channelId == null || offset < 0 || limit <= 0) {
            return List.of();
        }
        StorageManager manager = manager(server);
        ChannelRecord channel = manager.data().findChannel(channelId);
        if (channel == null || !canAccess(channel, viewerId)) {
            return List.of();
        }
        SuperbiaStorageData data = manager.data();
        int pageSize = Math.min(limit, MAX_CONTENT_PAGE);
        record TypeCount(int typeId, long count) {}
        List<TypeCount> all = new ArrayList<>();
        channel.ledger.forEachType((typeId, count) -> {
            if (count > 0L) {
                all.add(new TypeCount(typeId, count));
            }
        });
        all.sort(Comparator.comparingInt(TypeCount::typeId));
        int from = Math.min(offset, all.size());
        int to = Math.min(all.size(), from + pageSize);
        List<StorageStoredType> page = new ArrayList<>(Math.max(0, to - from));
        for (int i = from; i < to; i++) {
            TypeCount entry = all.get(i);
            ItemStack descriptor = data.types.descriptor(entry.typeId());
            if (!descriptor.isEmpty()) {
                page.add(new StorageStoredType(descriptor, entry.count()));
            }
        }
        return List.copyOf(page);
    }

    /** Total stored amount matching the prototype item and components (count ignored). */
    public static long count(MinecraftServer server, @Nullable UUID channelId, @Nullable UUID viewerId,
                             @Nullable ItemStack prototype) {
        if (channelId == null || prototype == null || prototype.isEmpty()) {
            return 0L;
        }
        StorageManager manager = manager(server);
        ChannelRecord channel = manager.data().findChannel(channelId);
        if (channel == null || !canAccess(channel, viewerId)) {
            return 0L;
        }
        int typeId = manager.data().types.find(prototype.copyWithCount(1));
        return typeId < 0 ? 0L : channel.ledger.getCount(typeId);
    }

    /**
     * Returns the active storage binding of the black hole interface at {@code pos}. Empty when the
     * block is not a black hole interface, the interface is unbound or removed, the bound channel no
     * longer exists, or the player who bound it can no longer access that channel. {@code actorId}
     * is the binding player; {@code revision} is the channel's current content ledger revision.
     * Read-only; server thread only.
     */
    public static Optional<StorageInterfaceBinding> interfaceBinding(ServerLevel level, BlockPos pos) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(pos, "pos");
        MinecraftServer server = level.getServer();
        if (!server.isSameThread()) {
            throw new IllegalStateException("StorageApi must be called on the server thread");
        }
        if (!(level.getBlockEntity(pos) instanceof BlackholeInterfaceBlockEntity be) || be.isRemoved()) {
            return Optional.empty();
        }
        if (be.boundChannel == null || be.boundBy == null) {
            return Optional.empty();
        }
        ChannelRecord channel = StorageManager.get(server).data().findChannel(be.boundChannel);
        if (channel == null
                || !StorageRules.canAccess(channel.mode, channel.owner, channel.whitelist, be.boundBy)) {
            return Optional.empty();
        }
        return Optional.of(new StorageInterfaceBinding(channel.id, be.boundBy, channel.ledger.revision()));
    }

    /**
     * Credits {@code amount} of {@code stack}'s type to a channel (logical insertion, no source
     * items consumed). Simulate never mutates the ledger or type table. A real call writes exactly
     * once and notifies content listeners. Storage drives themselves cannot be stored and return 0.
     */
    public static long insert(MinecraftServer server, @Nullable UUID actorId, @Nullable UUID channelId,
                              @Nullable ItemStack stack, long amount, boolean simulate) {
        if (channelId == null || stack == null || stack.isEmpty() || amount <= 0L
                || stack.is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())) {
            return 0L;
        }
        StorageManager manager = manager(server);
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = data.findChannel(channelId);
        if (channel == null || !canAccess(channel, actorId)) {
            return 0L;
        }
        ItemStack canonical = stack.copyWithCount(1);
        int existingTypeId = data.types.find(canonical);
        int predictedTypeId = existingTypeId < 0 ? data.types.size() : -1;
        long added = StorageLedgerWriter.insert(channel.ledger, existingTypeId, predictedTypeId, amount, simulate, () -> {
            int interned = data.types.intern(canonical);
            data.markDirty();
            return interned;
        });
        if (added > 0L) {
            int typeId = existingTypeId >= 0 ? existingTypeId : predictedTypeId;
            IntLongMap changed = new IntLongMap();
            changed.put(typeId, 1L);
            manager.afterContentMutation(channel, changed);
        }
        return added;
    }

    /** Debits up to {@code amount} of the prototype type from a channel (logical extraction). */
    public static long extract(MinecraftServer server, @Nullable UUID actorId, @Nullable UUID channelId,
                               @Nullable ItemStack prototype, long amount, boolean simulate) {
        if (channelId == null || prototype == null || prototype.isEmpty() || amount <= 0L) {
            return 0L;
        }
        StorageManager manager = manager(server);
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = data.findChannel(channelId);
        if (channel == null || !canAccess(channel, actorId)) {
            return 0L;
        }
        int typeId = data.types.find(prototype.copyWithCount(1));
        if (typeId < 0) {
            return 0L;
        }
        long removed = channel.ledger.extract(typeId, amount, simulate);
        if (!simulate && removed > 0L) {
            IntLongMap changed = new IntLongMap();
            changed.put(typeId, 1L);
            manager.afterContentMutation(channel, changed);
        }
        return removed;
    }
}
