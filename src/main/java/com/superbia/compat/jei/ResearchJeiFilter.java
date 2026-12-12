package com.superbia.compat.jei;

import com.superbia.ModItems;
import com.superbia.research.ModAttachments;
import com.superbia.research.ResearchData;
import com.superbia.research.ResearchDefinition;
import com.superbia.research.ResearchProgress;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * JEI 研发过滤：未解锁的配方与物品在 JEI 中隐藏。
 *
 * <p>解锁状态来自同步到客户端的研发进度；每次刷新只做"差量"更新，避免每 tick 全量重扫。</p>
 */
public final class ResearchJeiFilter {
    private ResearchJeiFilter() {}

    private static IJeiRuntime runtime;
    private static String appliedSnapshot = null;

    private static final List<RecipeHolder<com.superbia.recipe.PrideCraftingTableRecipe>> hiddenForge =
            new ArrayList<>();
    private static final List<mezz.jei.api.recipe.RecipeType<?>> hiddenCategories = new ArrayList<>();
    private static final List<ItemStack> hiddenItems = new ArrayList<>();

    /** 锁组 → 受其控制的物品（用于整件隐藏）。 */
    private static final Map<String, List<ResourceLocation>> GROUP_ITEMS = new HashMap<>();

    static {
        GROUP_ITEMS.put("core_use", List.of(
                id("pride_copper_core"), id("pride_iron_core"), id("pride_gold_core"),
                id("pride_diamond_core"), id("pride_emerald_core"), id("pride_coal_core"),
                id("pride_redstone_core"), id("pride_lapis_core"), id("pride_netherite_core")));
        GROUP_ITEMS.put("material_blackhole", List.of(id("tiny_artificial_blackhole")));
        GROUP_ITEMS.put("material_dark_matter", List.of(id("artificial_dark_matter")));
        GROUP_ITEMS.put("material_galaxy", List.of(id("galaxy_in_jar")));
        GROUP_ITEMS.put("material_cosmic", List.of(id("virtual_universe")));
        GROUP_ITEMS.put("material_unstable_ingot", List.of(id("unstable_superbia_ingot")));
        GROUP_ITEMS.put("material_superbia",
                List.of(id("superbia_ingot"), id("superbia_nugget"), id("superbia_block")));
        GROUP_ITEMS.put("artificial_bedrock_block", List.of(id("artificial_bedrock")));
        GROUP_ITEMS.put("artificial_bedrock_template",
                List.of(id("artificial_bedrock_smithing_template")));
        GROUP_ITEMS.put("gear_superbia_tools", List.of(
                id("superbia_sword"), id("superbia_pickaxe"), id("superbia_axe"),
                id("superbia_shovel"), id("superbia_hoe"), id("superbia_bow")));
        GROUP_ITEMS.put("gear_superbia_armor", List.of(
                id("superbia_helmet"), id("superbia_chestplate"),
                id("superbia_leggings"), id("superbia_boots")));
        GROUP_ITEMS.put("machine_pride_crafting_table", List.of(id("pride_crafting_table")));
        GROUP_ITEMS.put("machine_compressor", List.of(id("pride_matter_compressor")));
        GROUP_ITEMS.put("machine_lab", List.of(id("dark_matter_lab")));
        GROUP_ITEMS.put("machine_analyst", List.of(id("pride_origin_analyst")));
        GROUP_ITEMS.put("machine_cooker", List.of(id("nether_pressure_core")));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("superbia", path);
    }

    public static void init(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        appliedSnapshot = null;
        refresh();
    }

    public static void clear() {
        runtime = null;
        appliedSnapshot = null;
    }

    /** 按当前解锁状态刷新隐藏列表（可反复调用）。 */
    public static void refresh() {
        if (runtime == null || Minecraft.getInstance().player == null) {
            return;
        }
        ResearchProgress progress = Minecraft.getInstance().player.getData(ModAttachments.RESEARCH.get());
        Set<String> locked = lockedGroups(progress);
        String snapshot = String.join(",", locked);
        if (snapshot.equals(appliedSnapshot)) {
            return;
        }

        unhideAll();
        hideLocked(locked);
        appliedSnapshot = snapshot;
    }

    private static Set<String> lockedGroups(ResearchProgress progress) {
        Set<String> unlocked = new HashSet<>();
        Set<String> all = new HashSet<>();
        for (var entry : ResearchData.client().entrySet()) {
            ResearchDefinition def = entry.getValue();
            for (String group : def.unlocks()) {
                all.add(group);
                if (progress.isCompleted(entry.getKey())) {
                    unlocked.add(group);
                }
            }
        }
        all.removeAll(unlocked);
        return all;
    }

    private static void unhideAll() {
        if (!hiddenForge.isEmpty()) {
            runtime.getRecipeManager().unhideRecipes(SuperbiaJeiPlugin.PRIDE_CRAFTING_TABLE_JEI_TYPE, hiddenForge);
            hiddenForge.clear();
        }
        for (var type : hiddenCategories) {
            runtime.getRecipeManager().unhideRecipeCategory(type);
        }
        hiddenCategories.clear();
        if (!hiddenItems.isEmpty()) {
            runtime.getIngredientVisibility().unhideIngredients(
                    VanillaTypes.ITEM_STACK, hiddenItems, Set.of(UidContext.Ingredient));
            hiddenItems.clear();
        }
    }

    private static void hideLocked(Set<String> locked) {
        // 1) 工作台配方：按配方自带的 unlock 字段隐藏
        java.util.List<RecipeHolder<com.superbia.recipe.PrideCraftingTableRecipe>> forgeRecipes =
                runtime.getRecipeManager()
                        .createRecipeLookup(SuperbiaJeiPlugin.PRIDE_CRAFTING_TABLE_JEI_TYPE)
                        .get().toList();
        for (var holder : forgeRecipes) {
            String group = holder.value().unlock();
            if (!group.isEmpty() && locked.contains(group)) {
                hiddenForge.add(holder);
            }
        }
        if (!hiddenForge.isEmpty()) {
            runtime.getRecipeManager().hideRecipes(SuperbiaJeiPlugin.PRIDE_CRAFTING_TABLE_JEI_TYPE, hiddenForge);
        }

        // 2) 机器分类：对应锁组未解锁时整类隐藏
        Map<mezz.jei.api.recipe.RecipeType<?>, String> categories = new LinkedHashMap<>();
        categories.put(SuperbiaJeiPlugin.PRIDE_COMPRESSOR_JEI_TYPE, "material_blackhole");
        categories.put(SuperbiaJeiPlugin.DARK_MATTER_LAB_JEI_TYPE, "material_dark_matter");
        categories.put(SuperbiaJeiPlugin.ORIGIN_ANALYST_JEI_TYPE, "core_use");
        categories.put(SuperbiaJeiPlugin.NETHER_PRESSURE_CORE_JEI_TYPE, "cooker_output");
        for (var entry : categories.entrySet()) {
            if (locked.contains(entry.getValue())) {
                runtime.getRecipeManager().hideRecipeCategory(entry.getKey());
                hiddenCategories.add(entry.getKey());
            }
        }

        // 3) 物品本身：按锁组映射隐藏
        List<ItemStack> stacks = new ArrayList<>();
        for (String group : locked) {
            for (ResourceLocation itemId : GROUP_ITEMS.getOrDefault(group, List.of())) {
                var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(itemId);
                if (item != null && item != net.minecraft.world.item.Items.AIR) {
                    stacks.add(new ItemStack(item));
                }
            }
        }
        if (!stacks.isEmpty()) {
            runtime.getIngredientVisibility().hideIngredients(
                    VanillaTypes.ITEM_STACK, stacks, Set.of(UidContext.Ingredient));
            hiddenItems.addAll(stacks);
        }
    }
}
