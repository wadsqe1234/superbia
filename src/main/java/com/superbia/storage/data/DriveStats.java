package com.superbia.storage.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.superbia.storage.core.StorageLimits;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * Display-only cache of a drive's usage, stored in the {@code superbia:drive_stats} component.
 * The authoritative counts live in the world data ledger; server logic never trusts this value.
 */
public record DriveStats(int usedTypes, long totalCount) {
    public static final DriveStats EMPTY = new DriveStats(0, 0L);

    public DriveStats {
        if (usedTypes < 0 || usedTypes > StorageLimits.TYPES_PER_DRIVE) {
            throw new IllegalArgumentException("usedTypes out of range: " + usedTypes);
        }
        if (totalCount < 0L) {
            throw new IllegalArgumentException("totalCount must be >= 0: " + totalCount);
        }
    }

    public static final Codec<DriveStats> CODEC = RecordCodecBuilder.<DriveStats>create(instance -> instance.group(
                    Codec.INT.fieldOf("used_types").forGetter(DriveStats::usedTypes),
                    Codec.LONG.fieldOf("total_count").forGetter(DriveStats::totalCount))
            .apply(instance, DriveStats::new))
            .validate(stats -> stats.usedTypes() >= 0 && stats.usedTypes() <= StorageLimits.TYPES_PER_DRIVE
                    ? DataResult.success(stats)
                    : DataResult.error(() -> "usedTypes out of range: " + stats.usedTypes()));

    public static final StreamCodec<RegistryFriendlyByteBuf, DriveStats> STREAM_CODEC = StreamCodec.of(
            (buf, stats) -> {
                buf.writeVarInt(stats.usedTypes());
                buf.writeVarLong(stats.totalCount());
            },
            buf -> {
                int used = buf.readVarInt();
                long total = buf.readVarLong();
                try {
                    return new DriveStats(used, total);
                } catch (IllegalArgumentException e) {
                    throw new io.netty.handler.codec.DecoderException("Invalid DriveStats", e);
                }
            });
}
