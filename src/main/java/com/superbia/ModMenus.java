package com.superbia;

import com.superbia.menu.PrideCraftingTableMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Superbia 26-line menu registry, migrated incrementally. The client placeholder uses the
 * target SimpleContainer; only the block-entity-backed menu instance computes recipes.
 */
public final class ModMenus {
    private ModMenus() {}

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, Superbia.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<PrideCraftingTableMenu>> PRIDE_CRAFTING_TABLE =
            MENUS.register("pride_crafting_table", () -> new MenuType<PrideCraftingTableMenu>(
                    (windowId, inv) -> new PrideCraftingTableMenu(windowId, inv,
                            new SimpleContainer(PrideCraftingTableMenu.CONTAINER_SLOTS)),
                    FeatureFlags.VANILLA_SET));
}
