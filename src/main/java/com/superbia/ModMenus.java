package com.superbia;

import com.superbia.menu.PrideCraftingTableMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 容器菜单类型注册。
 *
 * 客户端拿到的容器是占位的 {@link SimpleContainer}：槽位内容由服务端同步（与原版箱子一致的做法），
 * 因此 {@link PrideCraftingTableMenu} 里所有"算配方"的逻辑都只在容器是方块实体时执行。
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

    /** 暗物质实验室：催化剂槽 + 产出槽 + 倒计时数据。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.superbia.menu.DarkMatterLabMenu>> DARK_MATTER_LAB =
            MENUS.register("dark_matter_lab", () -> new MenuType<com.superbia.menu.DarkMatterLabMenu>(
                    com.superbia.menu.DarkMatterLabMenu::new,
                    FeatureFlags.VANILLA_SET));

    /** 下界高压锅：催化剂槽 + 原料槽 + 产出槽 + 压力数据。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.superbia.menu.NetherPressureCoreMenu>>
            NETHER_PRESSURE_CORE =
            MENUS.register("nether_pressure_core",
                    () -> new MenuType<com.superbia.menu.NetherPressureCoreMenu>(
                            com.superbia.menu.NetherPressureCoreMenu::new,
                            FeatureFlags.VANILLA_SET));

    /** 本源解析器：材料槽 + 黑洞槽 + 产出槽 + 进度数据。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.superbia.menu.OriginAnalystMenu>> PRIDE_ORIGIN_ANALYST =
            MENUS.register("pride_origin_analyst", () -> new MenuType<com.superbia.menu.OriginAnalystMenu>(
                    com.superbia.menu.OriginAnalystMenu::new,
                    FeatureFlags.VANILLA_SET));

    /** 人造黑洞驱动器阵列盘舱：10 个盘槽 + 玩家背包。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.superbia.menu.DriveArrayMenu>> ARTIFICIAL_BLACKHOLE_DRIVE_ARRAY =
            MENUS.register("artificial_blackhole_drive_array", () -> new MenuType<com.superbia.menu.DriveArrayMenu>(
                    com.superbia.menu.DriveArrayMenu::new,
                    FeatureFlags.VANILLA_SET));

    /** 储物终端：仅玩家背包 36 格，仓库行由屏幕自绘、经载荷存取。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.superbia.menu.StorageTerminalMenu>> STORAGE_TERMINAL =
            MENUS.register("storage_terminal", () -> new MenuType<com.superbia.menu.StorageTerminalMenu>(
                    com.superbia.menu.StorageTerminalMenu::new,
                    FeatureFlags.VANILLA_SET));

    /** 黑洞交互接口：接口桶仓 27 格 + 玩家背包 36 格。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.superbia.menu.BlackholeInterfaceMenu>>
            ARTIFICIAL_BLACKHOLE_INTERFACE =
            MENUS.register("artificial_blackhole_interface", () -> new MenuType<com.superbia.menu.BlackholeInterfaceMenu>(
                    com.superbia.menu.BlackholeInterfaceMenu::new,
                    FeatureFlags.VANILLA_SET));

}
