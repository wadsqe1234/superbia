package com.superbia.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * Block entity of the Black Hole Information Reader. Only the server uses the binding; the client
 * receives the reader mode through {@code StorageReaderStatePayload}.
 *
 * <p>Target-26 adaptation: the block entity type comes from the staged, unregistered
 * {@link ReaderRegistrations#BLOCK_ENTITY} holder; persistence uses {@link ValueOutput} /
 * {@link ValueInput} with the same {@code BoundChannelMsb} / {@code BoundChannelLsb} /
 * {@code BoundChannelName} keys and null semantics as the old {@code CompoundTag} code.</p>
 */
public class BlackholeReaderBlockEntity extends BlockEntity {
    @Nullable
    public UUID boundChannel;
    /** Display cache of the bound channel name; refreshed whenever the binding is validated. */
    @Nullable
    public String boundChannelName;

    public BlackholeReaderBlockEntity(BlockPos pos, BlockState state) {
        super(ReaderRegistrations.BLOCK_ENTITY.get(), pos, state);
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
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (this.boundChannel != null) {
            output.putLong("BoundChannelMsb", this.boundChannel.getMostSignificantBits());
            output.putLong("BoundChannelLsb", this.boundChannel.getLeastSignificantBits());
            if (this.boundChannelName != null) {
                output.putString("BoundChannelName", this.boundChannelName);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        Optional<Long> msb = input.getLong("BoundChannelMsb");
        Optional<Long> lsb = input.getLong("BoundChannelLsb");
        if (msb.isPresent() && lsb.isPresent()) {
            this.boundChannel = new UUID(msb.get(), lsb.get());
            this.boundChannelName = input.getString("BoundChannelName").orElse(null);
        } else {
            this.boundChannel = null;
            this.boundChannelName = null;
        }
    }
}
