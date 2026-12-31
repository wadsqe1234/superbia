package com.superbia.compat.jei;

import com.mojang.logging.LogUtils;
import com.superbia.ModBlocks;
import com.superbia.Superbia;
import com.superbia.client.storage.StorageTerminalScreen;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import com.superbia.recipe.PrideCraftingTableRecipe;
import com.superbia.recipe.PrideShapelessRecipe;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * JEI 29.54 plugin for the 26 line. Registers the 9x9 Pride crafting category and the hand-drawn
 * compressor, dark-matter lab, origin analyst, nether pressure cooker and cooker structure pages,
 * with their catalysts and the 9x9 recipe transfer handler.
 */
@JeiPlugin
public class SuperbiaJeiPlugin implements IModPlugin {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final Identifier PLUGIN_UID =
            Identifier.fromNamespaceAndPath(Superbia.MODID, "jei_plugin");

    public static final IRecipeType<MachineInfo> PRIDE_COMPRESSOR_JEI_TYPE =
            IRecipeType.create(Identifier.fromNamespaceAndPath(Superbia.MODID, "pride_matter_compressor_jei"),
                    MachineInfo.class);
    public static final IRecipeType<MachineInfo> DARK_MATTER_LAB_JEI_TYPE =
            IRecipeType.create(Identifier.fromNamespaceAndPath(Superbia.MODID, "dark_matter_lab_jei"),
                    MachineInfo.class);
    public static final IRecipeType<OriginAnalystJeiRecipe> ORIGIN_ANALYST_JEI_TYPE =
            IRecipeType.create(Identifier.fromNamespaceAndPath(Superbia.MODID, "pride_origin_analyst_jei"),
                    OriginAnalystJeiRecipe.class);
    public static final IRecipeType<NetherPressureCoreJeiCategory.CookerRecipe> NETHER_PRESSURE_CORE_JEI_TYPE =
            IRecipeType.create(Identifier.fromNamespaceAndPath(Superbia.MODID, "nether_pressure_core_jei"),
                    NetherPressureCoreJeiCategory.CookerRecipe.class);
    public static final IRecipeType<CookerStructureJeiCategory.StructurePage> COOKER_STRUCTURE_JEI_TYPE =
            IRecipeType.create(Identifier.fromNamespaceAndPath(Superbia.MODID, "cooker_structure_jei"),
                    CookerStructureJeiCategory.StructurePage.class);
    public static final IRecipeHolderType<PrideCraftingTableRecipe> PRIDE_CRAFTING_TABLE_JEI_TYPE =
            IRecipeHolderType.create(Identifier.fromNamespaceAndPath(Superbia.MODID, "pride_crafting_table"));

    /** 9x9 table shapeless recipes: separate JEI category, same table catalyst. */
    public static final IRecipeHolderType<PrideShapelessRecipe> PRIDE_CRAFTING_TABLE_SHAPELESS_JEI_TYPE =
            IRecipeHolderType.create(Identifier.fromNamespaceAndPath(Superbia.MODID, "pride_crafting_table_shapeless"));

    @Override
    public Identifier getPluginUid() {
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
        LOGGER.info("[superbia/jei] categories registered: pride_crafting_table / pride_crafting_table_shapeless / compressor / dark_matter_lab / origin_analyst");
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            LOGGER.warn("[superbia/jei] no client level yet, skip recipe registration");
            return;
        }
        List<RecipeHolder<PrideCraftingTableRecipe>> prideRecipes = PrideCraftingRecipeClientCache.recipes();
        registration.addRecipes(PRIDE_CRAFTING_TABLE_JEI_TYPE, prideRecipes);
        List<RecipeHolder<PrideShapelessRecipe>> shapelessRecipes = PrideCraftingRecipeClientCache.shapelessRecipes();
        registration.addRecipes(PRIDE_CRAFTING_TABLE_SHAPELESS_JEI_TYPE, shapelessRecipes);

        // Machine summary entries consumed by the hand-drawn categories. The upstream plugin
        // registered only "lab_fast" for the lab, so preserve that actual payload.
        registration.addRecipes(PRIDE_COMPRESSOR_JEI_TYPE, List.of(new MachineInfo("compressor")));
        registration.addRecipes(DARK_MATTER_LAB_JEI_TYPE, List.of(new MachineInfo("lab_fast")));

        List<OriginAnalystJeiRecipe> analystRecipes = new ArrayList<>();
        for (net.minecraft.world.item.Item[] pair : com.superbia.block.OriginAnalystBlockEntity.CONVERSIONS) {
            analystRecipes.add(new OriginAnalystJeiRecipe(new ItemStack(pair[0]), new ItemStack(pair[1])));
        }
        registration.addRecipes(ORIGIN_ANALYST_JEI_TYPE, analystRecipes);
        List<NetherPressureCoreJeiCategory.CookerRecipe> cookerRecipes = List.of(
                new NetherPressureCoreJeiCategory.CookerRecipe(new ItemStack(net.minecraft.world.item.Items.NETHERRACK), 1),
                new NetherPressureCoreJeiCategory.CookerRecipe(new ItemStack(net.minecraft.world.item.Items.BASALT), 2),
                new NetherPressureCoreJeiCategory.CookerRecipe(new ItemStack(net.minecraft.world.item.Items.BLACKSTONE), 4));
        registration.addRecipes(NETHER_PRESSURE_CORE_JEI_TYPE, cookerRecipes);
        List<CookerStructureJeiCategory.StructurePage> structurePages =
                List.of(new CookerStructureJeiCategory.StructurePage(0));
        registration.addRecipes(COOKER_STRUCTURE_JEI_TYPE, structurePages);
        LOGGER.info("[superbia/jei] registered pride_crafting_table={} pride_crafting_table_shapeless={} compressor=1 lab=1 origin_analyst={} nether_pressure_core={} cooker_structure={}",
                prideRecipes.size(), shapelessRecipes.size(), analystRecipes.size(), cookerRecipes.size(), structurePages.size());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addCraftingStation(PRIDE_CRAFTING_TABLE_JEI_TYPE, ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get());
        registration.addCraftingStation(PRIDE_CRAFTING_TABLE_SHAPELESS_JEI_TYPE, ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get());
        registration.addCraftingStation(PRIDE_COMPRESSOR_JEI_TYPE, ModBlocks.PRIDE_COMPRESSOR_ITEM.get());
        registration.addCraftingStation(DARK_MATTER_LAB_JEI_TYPE, ModBlocks.DARK_MATTER_LAB_ITEM.get());
        registration.addCraftingStation(ORIGIN_ANALYST_JEI_TYPE, ModBlocks.ORIGIN_ANALYST_ITEM.get());
        registration.addCraftingStation(NETHER_PRESSURE_CORE_JEI_TYPE, ModBlocks.NETHER_PRESSURE_CORE_ITEM.get());
        registration.addCraftingStation(COOKER_STRUCTURE_JEI_TYPE, ModBlocks.NETHER_PRESSURE_CORE_ITEM.get());
        LOGGER.info("[superbia/jei] registered catalysts for pride_crafting_table / compressor / dark_matter_lab / origin_analyst");
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        // 81 grid slots (0..80) map to recipe slots 0..80; player inventory starts at 82, 36 slots.
        registration.addRecipeTransferHandler(
                com.superbia.menu.PrideCraftingTableMenu.class,
                com.superbia.ModMenus.PRIDE_CRAFTING_TABLE.get(),
                PRIDE_CRAFTING_TABLE_JEI_TYPE,
                0,
                com.superbia.menu.PrideCraftingTableMenu.INPUT_SLOTS,
                com.superbia.menu.PrideCraftingTableMenu.CONTAINER_SLOTS,
                36);
        // Shapeless uses the same 81 recipe slots (leading slots hold the unordered ingredients),
        // so the same menu slot mapping is valid; no position requirement exists on the server.
        registration.addRecipeTransferHandler(
                com.superbia.menu.PrideCraftingTableMenu.class,
                com.superbia.ModMenus.PRIDE_CRAFTING_TABLE.get(),
                PRIDE_CRAFTING_TABLE_SHAPELESS_JEI_TYPE,
                0,
                com.superbia.menu.PrideCraftingTableMenu.INPUT_SLOTS,
                com.superbia.menu.PrideCraftingTableMenu.CONTAINER_SLOTS,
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
}
