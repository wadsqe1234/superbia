package com.superbia;

import com.superbia.menu.PrideCraftingTableMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Superbia 26-line menu registry for the machine menus. The client-side menu instance uses the
 * target SimpleContainer; only the block-entity-backed instance computes recipes. Storage menus
 * are registered by {@link com.superbia.block.DriveArrayRegistrations},
 * {@link com.superbia.block.InterfaceRegistrations} and
 * {@link com.superbia.menu.StorageTerminalRegistrations}.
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

    /** 傲慢凝聚器：输入/输出两格 + 进度条。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.superbia.menu.PrideCompressorMenu>> PRIDE_COMPRESSOR =
            MENUS.register("pride_matter_compressor", () -> new MenuType<com.superbia.menu.PrideCompressorMenu>(
                    com.superbia.menu.PrideCompressorMenu::new,
                    FeatureFlags.VANILLA_SET));

    /** 暗物质实验室：催化剂槽 + 产出槽 + 进度/目标两路数据。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.superbia.menu.DarkMatterLabMenu>> DARK_MATTER_LAB =
            MENUS.register("dark_matter_lab", () -> new MenuType<com.superbia.menu.DarkMatterLabMenu>(
                    com.superbia.menu.DarkMatterLabMenu::new,
                    FeatureFlags.VANILLA_SET));

    /** 本源解析器：材料槽 + 催化剂槽 + 产出槽 + 进度/目标/配方号三路数据。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.superbia.menu.OriginAnalystMenu>> PRIDE_ORIGIN_ANALYST =
            MENUS.register("pride_origin_analyst", () -> new MenuType<com.superbia.menu.OriginAnalystMenu>(
                    com.superbia.menu.OriginAnalystMenu::new,
                    FeatureFlags.VANILLA_SET));

    /** Nether pressure cooker: catalyst/input/output slots and four synced data lanes. */
    public static final DeferredHolder<MenuType<?>, MenuType<com.superbia.menu.NetherPressureCoreMenu>> NETHER_PRESSURE_CORE =
            MENUS.register("nether_pressure_core", () -> new MenuType<com.superbia.menu.NetherPressureCoreMenu>(
                    com.superbia.menu.NetherPressureCoreMenu::new,
                    FeatureFlags.VANILLA_SET));
}
