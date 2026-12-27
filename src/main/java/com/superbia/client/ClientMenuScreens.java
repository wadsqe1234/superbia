package com.superbia.client;

import com.superbia.ModMenus;
import com.superbia.Superbia;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client factories for the migrated machine menus (other screens return with their target ports). */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class ClientMenuScreens {
    private ClientMenuScreens() {}

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.PRIDE_CRAFTING_TABLE.get(), PrideCraftingTableScreen::new);
        event.register(ModMenus.PRIDE_COMPRESSOR.get(), PrideCompressorScreen::new);
        event.register(ModMenus.DARK_MATTER_LAB.get(), DarkMatterLabScreen::new);
        event.register(ModMenus.PRIDE_ORIGIN_ANALYST.get(), OriginAnalystScreen::new);
        event.register(ModMenus.NETHER_PRESSURE_CORE.get(), NetherPressureCoreScreen::new);
        event.register(com.superbia.block.DriveArrayRegistrations.MENU.get(), DriveArrayScreen::new);
        event.register(com.superbia.block.InterfaceRegistrations.MENU.get(), com.superbia.client.storage.BlackholeInterfaceScreen::new);
        event.register(com.superbia.menu.StorageTerminalRegistrations.STORAGE_TERMINAL.get(),
                com.superbia.client.storage.StorageTerminalScreen::new);
    }
}
