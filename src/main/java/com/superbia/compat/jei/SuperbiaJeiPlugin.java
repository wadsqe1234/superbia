package com.superbia.compat.jei;

import com.superbia.ModBlocks;
import com.superbia.ModMenus;
import com.superbia.ModRecipes;
import com.superbia.Superbia;
import com.superbia.client.storage.StorageTerminalScreen;
import com.superbia.menu.PrideCraftingTableMenu;
import com.superbia.recipe.PrideCraftingTableRecipe;
import com.superbia.recipe.PrideShapelessRecipe;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.List;
import java.util.Optional;

/**
 * JEI 配方显示插件。
 *
 * 三类内容：
 *   1. 精密物质工作台（9x9 图案）—— 走真实配方数据；
 *   2. 物质凝聚器 —— 手绘机器分类（任意物品 → 微型人造黑洞 + 耗时）；
 *   3. 暗物质实验室 —— 手绘机器分类（无催化剂 / 装黑洞 两行耗时）。
 *
 * 关键签名来自 JEI 19.76.1 的 API（javap 核对）：
 *   - {@code IRecipeCategory#getWidth/getHeight/draw}
 *   - {@code IRecipeRegistration#addRecipes(RecipeType, List)}
 *   - {@code IRecipeCatalystRegistration#addRecipeCatalyst}
 */
@JeiPlugin
public class SuperbiaJeiPlugin implements IModPlugin {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final ResourceLocation PLUGIN_UID =
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "jei_plugin");

    /** 工作台的 JEI 类型：用 recipe-holder 形态与 NeoForge 1.21.1 的 RecipeManager 对齐。 */
    public static final RecipeType<RecipeHolder<PrideCraftingTableRecipe>> PRIDE_CRAFTING_TABLE_JEI_TYPE =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "pride_crafting_table"));

    /** 9×9 工作台的无序配方：独立 JEI 分类，同一工作台可催化。 */
    public static final RecipeType<RecipeHolder<PrideShapelessRecipe>> PRIDE_CRAFTING_TABLE_SHAPELESS_JEI_TYPE =
            RecipeType.createRecipeHolderType(
                    ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "pride_crafting_table_shapeless"));

    /** 物质凝聚器（手绘分类）。 */
    public static final RecipeType<MachineInfo> PRIDE_COMPRESSOR_JEI_TYPE =
            RecipeType.create(Superbia.MODID, "pride_matter_compressor_jei", MachineInfo.class);

    /** 本源解析器：材料 → 核心。 */
    public static final RecipeType<OriginAnalystJeiRecipe> ORIGIN_ANALYST_JEI_TYPE =
            RecipeType.create(Superbia.MODID, "pride_origin_analyst_jei", OriginAnalystJeiRecipe.class);

    /** 下界高压锅：催化剂 + 三种原料 → 远古残骸。 */
    public static final RecipeType<NetherPressureCoreJeiCategory.CookerRecipe>
            NETHER_PRESSURE_CORE_JEI_TYPE =
            RecipeType.create(Superbia.MODID, "nether_pressure_core_jei",
                    NetherPressureCoreJeiCategory.CookerRecipe.class);

    /** 下界高压锅多方块结构预览（整体 + 逐层）。 */
    public static final RecipeType<CookerStructureJeiCategory.StructurePage>
            COOKER_STRUCTURE_JEI_TYPE =
            RecipeType.create(Superbia.MODID, "cooker_structure_jei",
                    CookerStructureJeiCategory.StructurePage.class);

    /** 暗物质实验室（手绘分类）。 */
    public static final RecipeType<MachineInfo> DARK_MATTER_LAB_JEI_TYPE =
            RecipeType.create(Superbia.MODID, "dark_matter_lab_jei", MachineInfo.class);

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper helper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new PrideCraftingTableCategory(helper),
                new PrideShapelessCraftingCategory(helper),
                new PrideCompressorJeiCategory(helper),
                new DarkMatterLabJeiCategory(helper),
                new OriginAnalystJeiCategory(helper),
                new NetherPressureCoreJeiCategory(helper),
                new CookerStructureJeiCategory(helper));
        LOGGER.info("[superbia/jei] categories registered: pride_crafting_table / pride_crafting_table_shapeless / compressor / dark_matter_lab / cooker");
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            LOGGER.warn("[superbia/jei] no client level yet, skip recipe registration");
            return;
        }
        List<RecipeHolder<PrideCraftingTableRecipe>> recipes =
                level.getRecipeManager().getAllRecipesFor(ModRecipes.prideForgeType());
        registration.addRecipes(PRIDE_CRAFTING_TABLE_JEI_TYPE, recipes);
        LOGGER.info("[superbia/jei] registered {} pride_crafting_table recipes", recipes.size());
        List<RecipeHolder<PrideShapelessRecipe>> shapeless =
                level.getRecipeManager().getAllRecipesFor(ModRecipes.prideForgeShapelessType());
        registration.addRecipes(PRIDE_CRAFTING_TABLE_SHAPELESS_JEI_TYPE, shapeless);
        LOGGER.info("[superbia/jei] registered {} pride_crafting_table_shapeless recipes", shapeless.size());

        // 机器类：每个分类只放 1 条占位配方，内容全部在 category.draw() 里手绘
        registration.addRecipes(PRIDE_COMPRESSOR_JEI_TYPE, List.of(new MachineInfo("compressor")));
        registration.addRecipes(DARK_MATTER_LAB_JEI_TYPE, List.of(
                new MachineInfo("lab_fast")));
        LOGGER.info("[superbia/jei] registered machine categories (compressor / lab)");

        // 下界高压锅：三种原料，各自贡献不同压力
        java.util.List<NetherPressureCoreJeiCategory.CookerRecipe> cookerRecipes = java.util.List.of(
                new NetherPressureCoreJeiCategory.CookerRecipe(
                        new ItemStack(net.minecraft.world.item.Items.NETHERRACK), 1),
                new NetherPressureCoreJeiCategory.CookerRecipe(
                        new ItemStack(net.minecraft.world.item.Items.BASALT), 2),
                new NetherPressureCoreJeiCategory.CookerRecipe(
                        new ItemStack(net.minecraft.world.item.Items.BLACKSTONE), 4));
        registration.addRecipes(NETHER_PRESSURE_CORE_JEI_TYPE, cookerRecipes);

        // 多方块结构：整体 + 3 层
        // 只保留"整体结构"一页（分层改成并排展示，不再分页）
        java.util.List<CookerStructureJeiCategory.StructurePage> structurePages = java.util.List.of(
                new CookerStructureJeiCategory.StructurePage(0));
        registration.addRecipes(COOKER_STRUCTURE_JEI_TYPE, structurePages);
        LOGGER.info("[superbia/jei] registered {} cooker structure pages", structurePages.size());
        LOGGER.info("[superbia/jei] registered {} nether_pressure_core recipes", cookerRecipes.size());

        // 本源解析器：九种材料 → 九种核心
        java.util.List<OriginAnalystJeiRecipe> analystRecipes = new java.util.ArrayList<>();
        for (net.minecraft.world.item.Item[] pair : com.superbia.block.OriginAnalystBlockEntity.CONVERSIONS) {
            analystRecipes.add(new OriginAnalystJeiRecipe(
                    new ItemStack(pair[0]), new ItemStack(pair[1])));
        }
        registration.addRecipes(ORIGIN_ANALYST_JEI_TYPE, analystRecipes);
        LOGGER.info("[superbia/jei] registered {} origin_analyst recipes", analystRecipes.size());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get()),
                PRIDE_CRAFTING_TABLE_JEI_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get()),
                PRIDE_CRAFTING_TABLE_SHAPELESS_JEI_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.PRIDE_COMPRESSOR_ITEM.get()),
                PRIDE_COMPRESSOR_JEI_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.DARK_MATTER_LAB_ITEM.get()),
                DARK_MATTER_LAB_JEI_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.ORIGIN_ANALYST_ITEM.get()),
                ORIGIN_ANALYST_JEI_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.NETHER_PRESSURE_CORE_ITEM.get()),
                NETHER_PRESSURE_CORE_JEI_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.NETHER_PRESSURE_CORE_ITEM.get()),
                COOKER_STRUCTURE_JEI_TYPE);
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        // 傲慢工坊：81 个输入格（槽位 0..80）← 配方槽位 0..80；玩家背包槽位 82..117（36 格）。
        registration.addRecipeTransferHandler(
                PrideCraftingTableMenu.class,
                ModMenus.PRIDE_CRAFTING_TABLE.get(),
                PRIDE_CRAFTING_TABLE_JEI_TYPE,
                0,
                PrideCraftingTableMenu.INPUT_SLOTS,
                PrideCraftingTableMenu.CONTAINER_SLOTS,
                36);
        // Shapeless uses the same 81 recipe slots (leading slots hold the unordered ingredients),
        // so the same menu slot mapping is valid; no position requirement exists on the server.
        registration.addRecipeTransferHandler(
                PrideCraftingTableMenu.class,
                ModMenus.PRIDE_CRAFTING_TABLE.get(),
                PRIDE_CRAFTING_TABLE_SHAPELESS_JEI_TYPE,
                0,
                PrideCraftingTableMenu.INPUT_SLOTS,
                PrideCraftingTableMenu.CONTAINER_SLOTS,
                36);
        LOGGER.info("[superbia/jei] recipe transfer handler registered for pride_crafting_table");
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(StorageTerminalScreen.class,
                new IGuiContainerHandler<StorageTerminalScreen>() {
                    @Override
                    public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(
                            IClickableIngredientFactory factory, StorageTerminalScreen screen,
                            double mouseX, double mouseY) {
                        StorageTerminalScreen.HoveredStorageItem hovered =
                                screen.hoveredStorageItem(mouseX, mouseY);
                        if (hovered == null) {
                            return Optional.empty();
                        }
                        return factory.createBuilder(hovered.stack())
                                .buildWithArea(hovered.area());
                    }
                });
        LOGGER.info("[superbia/jei] storage terminal clickable-item handler registered");
    }

    /** 只是为了让 IDE 里能一眼看到网格尺寸来源。 */
    static int gridSlots() {
        return PrideCraftingTableMenu.INPUT_SLOTS;
    }
}
