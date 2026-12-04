package com.superbia.client;

import net.minecraft.client.Minecraft;

/** 客户端入口：打开研发界面。 */
public final class ClientResearch {
    private ClientResearch() {}

    public static void open() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new ResearchScreen());
    }
}
