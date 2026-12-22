package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.ReaderBindingService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: hotkey asks to use a portable storage reader found in the player's inventory. */
public record StorageKeyOpenPayload() implements CustomPacketPayload {
    public static final StorageKeyOpenPayload INSTANCE = new StorageKeyOpenPayload();

    public static final Type<StorageKeyOpenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_key_open"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageKeyOpenPayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<StorageKeyOpenPayload> type() {
        return TYPE;
    }

    public static void handle(StorageKeyOpenPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && !player.isSpectator()
                    && player.containerMenu instanceof InventoryMenu) {
                ReaderBindingService.openFromInventory(player);
            }
        });
    }
}
