package com.superbia.block;

import com.superbia.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Block entity of the Black Hole Information Reader. Only the server uses the binding; the client
 * receives the reader mode through {@code StorageReaderStatePayload}.
 */
public class BlackholeReaderBlockEntity extends BlockEntity {
    @Nullable
    public UUID boundChannel;
    /** Display cache of the bound channel name; refreshed whenever the binding is validated. */
    @Nullable
    public String boundChannelName;

    public BlackholeReaderBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.ARTIFICIAL_BLACKHOLE_READER_BE.get(), pos, state);
    }

    public void setBinding(@Nullable UUID channelId, @Nullable String channelName) {
        this.boundChannel = channelId;
        this.boundChannelName = channelId == null ? null : channelName;
        this.setChanged();
    }

    public void clearBinding() {
        if (this.boundChannel != null || this.boundChannelName != null) {
            this.boundChannel = null;
            this.boundChannelName = null;
            this.setChanged();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (this.boundChannel != null) {
            tag.putLong("BoundChannelMsb", this.boundChannel.getMostSignificantBits());
            tag.putLong("BoundChannelLsb", this.boundChannel.getLeastSignificantBits());
            if (this.boundChannelName != null) {
                tag.putString("BoundChannelName", this.boundChannelName);
            }
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("BoundChannelMsb") && tag.contains("BoundChannelLsb")) {
            this.boundChannel = new UUID(tag.getLong("BoundChannelMsb"), tag.getLong("BoundChannelLsb"));
            this.boundChannelName = tag.contains("BoundChannelName") ? tag.getString("BoundChannelName") : null;
        } else {
            this.boundChannel = null;
            this.boundChannelName = null;
        }
    }
}
