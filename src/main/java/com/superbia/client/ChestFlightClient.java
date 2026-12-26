package com.superbia.client;

import com.superbia.ChestFlightTogglePayload;
import com.superbia.ModAttachments;
import com.superbia.Superbia;
import com.superbia.event.ArmorAbilities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Independent double-jump flight toggle and client-side predictor for the Superbia chestplate. */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class ChestFlightClient {
    private static boolean jumpWasDown;
    /** Client ticks left to accept the second press, matching vanilla's seven-tick window. */
    private static int jumpTicksRemaining;
    private static boolean ourGrantActive;
    private static boolean externalMayflyAtGrant;
    private static LocalPlayer grantOwner;

    private ChestFlightClient() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (grantOwner != player) {
            ourGrantActive = false;
            grantOwner = player;
        }
        if (player == null || minecraft.screen != null) {
            jumpWasDown = false;
            jumpTicksRemaining = 0;
            return;
        }
        boolean jumpDown = minecraft.options.keyJump.isDown();
        if (jumpDown && !jumpWasDown && ArmorAbilities.isWearingSuperbiaChestplate(player) && !player.isSpectator()) {
            if (jumpTicksRemaining > 0) {
                boolean target = !player.getData(ModAttachments.CHEST_FLIGHT_ACTIVE.get());
                ClientPacketDistributor.sendToServer(new ChestFlightTogglePayload(target));
                jumpTicksRemaining = 0;
            } else {
                jumpTicksRemaining = 7;
            }
        }
        jumpWasDown = jumpDown;
        if (jumpTicksRemaining > 0) {
            jumpTicksRemaining--;
        }
        if (ArmorAbilities.isWearingSuperbiaChestplate(player) && player.getData(ModAttachments.CHEST_FLIGHT_ACTIVE.get())) {
            if (!ourGrantActive) {
                externalMayflyAtGrant = player.getAbilities().mayfly;
                ourGrantActive = true;
            }
            boolean desired = player.getData(ModAttachments.CHEST_FLIGHT_ACTIVE.get());
            var abilities = player.getAbilities();
            if (!abilities.mayfly || abilities.flying != desired) {
                abilities.mayfly = true;
                abilities.flying = desired;
            }
        } else if (ourGrantActive) {
            var abilities = player.getAbilities();
            abilities.flying = false;
            if (!externalMayflyAtGrant) {
                abilities.mayfly = false;
            }
            ourGrantActive = false;
        }
    }
}
