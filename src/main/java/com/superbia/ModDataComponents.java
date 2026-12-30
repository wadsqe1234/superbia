package com.superbia;

import com.superbia.storage.data.ArrayDriveContents;
import com.superbia.storage.data.DriveStats;
import com.superbia.storage.core.StorageLimits;
import com.mojang.serialization.Codec;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.UUID;

/**
 * Custom data components of the storage system.
 *
 * <p>Must be registered on the mod event bus from the {@link Superbia} constructor:
 * {@code ModDataComponents.DATA_COMPONENTS.register(modEventBus);}</p>
 */
public final class ModDataComponents {
    private ModDataComponents() {}

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Superbia.MODID);

    /**
     * Explicit {@code RegistryFriendlyByteBuf} UUID codec (UUIDUtil.STREAM_CODEC is bound to {@code ByteBuf},
     * which is not directly assignable to the {@code ? super RegistryFriendlyByteBuf} parameter).
     */
    private static final StreamCodec<RegistryFriendlyByteBuf, UUID> UUID_STREAM_CODEC = StreamCodec.of(
            (buf, uuid) -> buf.writeUUID(uuid),
            buf -> buf.readUUID());

    /** Drive UUID; assigned by the server the first time the drive is installed in an array. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> DRIVE_ID =
            DATA_COMPONENTS.registerComponentType("drive_id", builder -> builder
                    .persistent(UUIDUtil.CODEC)
                    .networkSynchronized(UUID_STREAM_CODEC));

    /** Display-only cache of a drive's used types / total count. Server logic never trusts it. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DriveStats>> DRIVE_STATS =
            DATA_COMPONENTS.registerComponentType("drive_stats", builder -> builder
                    .persistent(DriveStats.CODEC)
                    .networkSynchronized(DriveStats.STREAM_CODEC));

    /** Drives carried by an array item: non-empty slots (slot, drive stack). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ArrayDriveContents>> ARRAY_DRIVES =
            DATA_COMPONENTS.registerComponentType("array_drives", builder -> builder
                    .persistent(ArrayDriveContents.CODEC)
                    .networkSynchronized(ArrayDriveContents.STREAM_CODEC));

    /** Channel binding carried by an array item while it is dismantled. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> ARRAY_CHANNEL =
            DATA_COMPONENTS.registerComponentType("array_channel", builder -> builder
                    .persistent(UUIDUtil.CODEC)
                    .networkSynchronized(UUID_STREAM_CODEC));

    /** Display-only cached channel name carried with a dismantled array for its tooltip. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> ARRAY_CHANNEL_NAME =
            DATA_COMPONENTS.registerComponentType("array_channel_name", builder -> builder
                    .persistent(Codec.STRING)
                    .networkSynchronized(StreamCodec.of(
                            (buf, value) -> buf.writeUtf(value, StorageLimits.MAX_NAME_BYTES),
                            buf -> buf.readUtf(StorageLimits.MAX_NAME_BYTES))));

    /** Channel binding carried by a portable reader item. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> READER_CHANNEL =
            DATA_COMPONENTS.registerComponentType("reader_channel", builder -> builder
                    .persistent(UUIDUtil.CODEC)
                    .networkSynchronized(UUID_STREAM_CODEC));

    /** Display-only cached channel name carried with a portable reader for its tooltip. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> READER_CHANNEL_NAME =
            DATA_COMPONENTS.registerComponentType("reader_channel_name", builder -> builder
                    .persistent(Codec.STRING)
                    .networkSynchronized(StreamCodec.of(
                            (buf, value) -> buf.writeUtf(value, StorageLimits.MAX_NAME_BYTES),
                            buf -> buf.readUtf(StorageLimits.MAX_NAME_BYTES))));

    /** Marks an Artificial Bedrock Chestplate as merged with an Elytra. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> ELYTRA_EQUIPPED =
            DATA_COMPONENTS.registerComponentType("elytra_equipped", builder -> builder
                    .persistent(Codec.BOOL)
                    .networkSynchronized(StreamCodec.of(
                            (buf, value) -> buf.writeBoolean(value),
                            buf -> buf.readBoolean())));
}
