package com.superbia.menu;

import com.superbia.Superbia;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Staged (compile-only) registration of the storage terminal menu type.
 *
 * <p>This registry is intentionally NOT passed to the mod event bus anywhere: {@code Superbia} does
 * not reference this class, so no {@code storage_terminal} menu type exists at runtime yet. Only
 * {@link StorageTerminalMenu}'s constructor resolves {@link #STORAGE_TERMINAL}; the terminal is not
 * reachable because the terminal item's storage entry and every storage C2S handler are still
 * unregistered. The registry name mirrors the old {@code ModMenus.STORAGE_TERMINAL}.</p>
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
