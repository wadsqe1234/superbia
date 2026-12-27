package com.superbia.menu;

import com.superbia.Superbia;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registration of the storage terminal menu type ({@code superbia:storage_terminal}).
 *
 * <p>{@link Superbia} passes {@link #MENUS} to the mod event bus; {@code ClientMenuScreens} binds
 * this holder to {@code StorageTerminalScreen} and {@link StorageTerminalMenu} resolves the same
 * holder. The registry name mirrors the old {@code ModMenus.STORAGE_TERMINAL}.</p>
 */
public final class StorageTerminalRegistrations {
    private StorageTerminalRegistrations() {}

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, Superbia.MODID);

    /** Old registration: {@code MenuType<StorageTerminalMenu>} under {@code superbia:storage_terminal}. */
    public static final DeferredHolder<MenuType<?>, MenuType<StorageTerminalMenu>> STORAGE_TERMINAL =
            MENUS.register("storage_terminal", () -> new MenuType<StorageTerminalMenu>(
                    StorageTerminalMenu::new,
                    FeatureFlags.VANILLA_SET));
}
