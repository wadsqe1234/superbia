package com.superbia.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.superbia.FixedModeTogglePayload;
import com.superbia.Superbia;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Rebindable in-game shortcut that asks the server to toggle fixed mode (default H). */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class FixedModeKeyMappings {
    /**
     * Shared with {@link StorageKeyMappings}: {@code RegisterKeyMappingsEvent.registerCategory}
     * rejects a second category with the same id, so the single category instance is registered
     * there and merely reused here.
     */
    public static final KeyMapping.Category CATEGORY = StorageKeyMappings.CATEGORY;
    public static final KeyMapping TOGGLE_FIXED_MODE = new KeyMapping(
            "key.superbia.toggle_fixed_mode",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H,
            CATEGORY);

    private FixedModeKeyMappings() {}

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_FIXED_MODE);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (TOGGLE_FIXED_MODE.consumeClick()) {
            if (minecraft.player != null && minecraft.getConnection() != null) {
                ClientPacketDistributor.sendToServer(FixedModeTogglePayload.INSTANCE);
            }
        }
    }
}
