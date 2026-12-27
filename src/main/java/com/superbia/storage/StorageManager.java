package com.superbia.storage;

import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.core.IntLongMap;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.net.ClosedReason;
import com.superbia.storage.net.StorageFeedbackPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * Target-26 storage runtime core, first slice: persisted data, player naming and sync ownership.
 * Drive-array/interface operations are added by later migration slices; networking is not registered here.
 */
public final class StorageManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("superbia-storage");
    @Nullable private static StorageManager instance;
    private final MinecraftServer server;
    private final SuperbiaStorageData data;
    private final StorageSyncService sync;

    private StorageManager(MinecraftServer server) {
        this.server = server;
        this.data = server.getLevel(Level.OVERWORLD).getDataStorage().computeIfAbsent(SuperbiaStorageData.TYPE);
        this.sync = new StorageSyncService(this);
    }

    public static StorageManager get(MinecraftServer server) {
        StorageManager current = instance;
        if (current == null || current.server != server) {
            current = new StorageManager(server);
            instance = current;
            LOGGER.info("[superbia/storage] core ready ({} drive ledger(s), {} channel(s))",
                    current.data.drives.size(), current.data.channels.size());
        }
        return current;
    }

    @Nullable public static StorageManager getIfPresent(MinecraftServer server) {
        StorageManager current = instance;
        return current != null && current.server == server ? current : null;
    }

    public static void onServerStopped(MinecraftServer server) {
        StorageManager current = instance;
        if (current != null && current.server == server) {
            current.sync.resetAll();
            instance = null;
        }
    }

    public MinecraftServer server() { return this.server; }
    public SuperbiaStorageData data() { return this.data; }
    public StorageSyncService sync() { return this.sync; }

    public String resolveName(@Nullable UUID id) {
        if (id == null) return "";
        String cached = this.data.knownNames.get(id);
        if (cached != null && !cached.isEmpty()) return cached;
        ServerPlayer online = this.server.getPlayerList().getPlayer(id);
        if (online != null) {
            String name = online.getScoreboardName();
            this.data.knownNames.put(id, name);
            this.data.markDirty();
            return name;
        }
        return id.toString().substring(0, 8);
    }

    public void sendTo(ServerPlayer player, CustomPacketPayload payload) {
        if (player != null && !player.hasDisconnected()) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public void sendFeedback(ServerPlayer player, StorageFeedback feedback) {
        this.sendTo(player, new StorageFeedbackPayload(feedback.ordinal()));
    }

    public void tick() { this.sync.tick(); }

    public void onLogin(ServerPlayer player) {
        String name = player.getScoreboardName();
        String previous = this.data.knownNames.put(player.getUUID(), name);
        if (!name.equals(previous)) this.data.markDirty();
    }

    public void onLogout(ServerPlayer player) { this.sync.unsubscribe(player); }

    /**
     * Persist logical ledger mutations and stream deltas. Physical drive-stack materialisation is
     * added with the drive-array migration, so this core slice deliberately does not touch BE slots.
     */
    public void afterContentMutation(ChannelRecord channel, IntLongMap changedFinalCounts) {
        this.data.markDirty();
        this.sync.onContentChanged(channel, changedFinalCounts);
    }

    public void onChannelMetaChanged(ChannelRecord channel) {
        this.data.markDirty();
        this.sync.onMetaChanged(channel);
    }

    public void onChannelDeleted(@Nullable ChannelRecord channel) {
        if (channel == null) return;
        this.sync.onClosed(channel.id, ClosedReason.DELETED);
        channel.boundArray = null;
        this.data.markDirty();
    }

    public void onAccessRulesChanged(ChannelRecord channel) {
        this.data.markDirty();
        this.sync.onAccessRulesChanged(channel);
    }
}
