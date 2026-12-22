package com.superbia.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.superbia.Superbia;
import com.superbia.client.storage.StorageClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** Client key bindings for storage access. */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class StorageKeyMappings {
    public static final String CATEGORY = "key.categories.superbia";
    public static final KeyMapping ACCESS_STORAGE = new KeyMapping(
            "key.superbia.access_storage",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B,
            CATEGORY);

    private StorageKeyMappings() {}

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(ACCESS_STORAGE);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (ACCESS_STORAGE.consumeClick()) {
            if (minecraft.player != null) {
                StorageClient.openPortableReaderFromInventory();
            }
        }
    }
}
