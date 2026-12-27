package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: remove the filter entry at {@code index} from the interface at {@code pos}. */
public record InterfaceFilterRemovePayload(long pos, int index) implements CustomPacketPayload {
    public static final Type<InterfaceFilterRemovePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "interface_filter_remove"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceFilterRemovePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeVarInt(payload.index());
            },
            buf -> new InterfaceFilterRemovePayload(buf.readLong(), buf.readVarInt()));

    @Override
    public Type<InterfaceFilterRemovePayload> type() {
        return TYPE;
    }

}
