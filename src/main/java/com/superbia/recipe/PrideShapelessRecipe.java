package com.superbia.recipe;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.superbia.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 9x9 Precision Matter Crafting Table shapeless recipe.
 *
 * <p>JSON shape ({@code data/superbia/recipe/}):</p>
 * <pre>
 * {
 *   "type": "superbia:pride_crafting_table_shapeless",
 *   "ingredients": [
 *     { "item": "superbia:pride_copper_core" },
 *     { "item": "superbia:pride_iron_core" }
 *   ],
 *   "result": { "id": "superbia:example", "count": 1 }
 * }
 * </pre>
 *
 * <p>Matching: the grid must hold exactly as many non-empty slots as there are ingredients, and
 * each ingredient must map to its own non-empty slot regardless of position or order. Extra
 * non-empty slots reject the recipe; one item is consumed from every occupied slot per craft.
 * Overlapping tag candidates are resolved by augmenting-path bipartite matching.</p>
 *
 * <p>An empty list or more than 81 ingredients still decodes but never matches.</p>
 */
public class PrideShapelessRecipe implements Recipe<PrideCraftingTableRecipeInput> {
    public static final int GRID = PrideCraftingTableRecipe.GRID;
    public static final int MAX_INGREDIENTS = GRID * GRID;

    /** Required ingredients; the list order is display-only and carries no slot position. */
    private final List<Ingredient> ingredients;
    private final ItemStackTemplate result;
    /** Computed lazily: tag-based ingredients cannot be inspected during codec decoding. */
    private PlacementInfo placementInfo;

    public PrideShapelessRecipe(List<Ingredient> ingredients, ItemStackTemplate result) {
        this.ingredients = List.copyOf(ingredients);
        this.result = result;
    }

    /** Shared by JSON decoding and network sync. */
    public static final MapCodec<PrideShapelessRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC.listOf().fieldOf("ingredients").forGetter(r -> r.ingredients),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(r -> r.result)
    ).apply(inst, PrideShapelessRecipe::new));

    /** Network sync: ingredient list plus the target ItemStackTemplate result. */
    public static final StreamCodec<RegistryFriendlyByteBuf, PrideShapelessRecipe> STREAM_CODEC =
            StreamCodec.composite(
                    Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()),
                    r -> r.ingredients,
                    ItemStackTemplate.STREAM_CODEC,
                    r -> r.result,
                    PrideShapelessRecipe::new);

    @Override
    public boolean matches(PrideCraftingTableRecipeInput input, Level level) {
        int required = ingredients.size();
        if (required == 0 || required > MAX_INGREDIENTS || input.size() < MAX_INGREDIENTS) {
            return false;
        }
        // Every non-empty slot must be claimed by exactly one required ingredient; an extra
        // non-empty slot makes the recipe invalid.
        int[] nonEmptySlots = new int[MAX_INGREDIENTS];
        int filled = 0;
        for (int slot = 0; slot < MAX_INGREDIENTS; slot++) {
            if (!input.getItem(slot).isEmpty()) {
                nonEmptySlots[filled++] = slot;
            }
        }
        if (filled != required) {
            return false;
        }
        boolean[][] candidates = new boolean[required][filled];
        for (int ingredient = 0; ingredient < required; ingredient++) {
            Ingredient accepted = ingredients.get(ingredient);
            for (int j = 0; j < filled; j++) {
                candidates[ingredient][j] = accepted.test(input.getItem(nonEmptySlots[j]));
            }
        }
        return ShapelessMatching.hasPerfectMatching(candidates);
    }

    @Override
    public ItemStack assemble(PrideCraftingTableRecipeInput input) {
        return result.create();
    }

    /** Legacy call-site helper; target Recipe#assemble no longer takes a registry provider. */
    public ItemStack assemble(PrideCraftingTableRecipeInput input, HolderLookup.Provider ignored) {
        return assemble(input);
    }

    public boolean canCraftInDimensions(int width, int height) {
        int required = ingredients.size();
        return required > 0 && required <= MAX_INGREDIENTS && width > 0 && height > 0
                && (long) width * height >= required;
    }

    public ItemStack getResultItem(HolderLookup.Provider ignored) {
        return result.create();
    }

    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.addAll(ingredients);
        return list;
    }

    /** Read-only ingredient list for display and tests; order carries no slot requirement. */
    public List<Ingredient> ingredients() {
        return ingredients;
    }

    /** Result stack copy for GUI/JEI display. */
    public ItemStack resultStack() {
        return result.create();
    }

    @Override
    public RecipeSerializer<? extends Recipe<PrideCraftingTableRecipeInput>> getSerializer() {
        return ModRecipes.PRIDE_CRAFTING_TABLE_SHAPELESS_SERIALIZER.get();
    }

    @Override
    public RecipeType<? extends Recipe<PrideCraftingTableRecipeInput>> getType() {
        return ModRecipes.PRIDE_CRAFTING_TABLE_SHAPELESS_TYPE.get();
    }

    @Override
    public boolean showNotification() {
        return true;
    }

    @Override
    public String group() {
        return "";
    }

    @Override
    public PlacementInfo placementInfo() {
        if (this.placementInfo == null) {
            int required = ingredients.size();
            this.placementInfo = required <= 0 || required > MAX_INGREDIENTS
                    ? PlacementInfo.NOT_PLACEABLE
                    : PlacementInfo.create(ingredients);
        }
        return placementInfo;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        return RecipeBookCategories.CRAFTING_MISC;
    }

    @Override
    public String toString() {
        return "PrideShapelessRecipe[" + ingredients.size() + " ingredients -> " + result + "]";
    }
}
