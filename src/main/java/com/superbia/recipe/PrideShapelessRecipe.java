package com.superbia.recipe;

import com.mojang.serialization.Codec;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
    /** Ingredient index → explicit remainder; omitted consumed ingredients use item remainders. */
    private final Map<String, ItemStack> remainders;
    /** Ingredient index → durability cost; that ingredient stays in its slot and gains damage. */
    private final Map<String, Integer> durabilityCosts;
    /** Computed lazily: tag-based ingredients cannot be inspected during codec decoding. */
    private PlacementInfo placementInfo;

    public PrideShapelessRecipe(List<Ingredient> ingredients, ItemStackTemplate result) {
        this(ingredients, result, Map.of(), Map.of());
    }

    public PrideShapelessRecipe(List<Ingredient> ingredients, ItemStackTemplate result,
                                Map<String, ItemStack> remainders,
                                Map<String, Integer> durabilityCosts) {
        this.ingredients = List.copyOf(ingredients);
        this.result = result;
        this.remainders = validateRemainders(this.ingredients, remainders);
        this.durabilityCosts = validateDurabilityCosts(this.ingredients, durabilityCosts, this.remainders);
    }

    /** Shared by JSON decoding and network sync. */
    public static final MapCodec<PrideShapelessRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC.listOf().fieldOf("ingredients").forGetter(r -> r.ingredients),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(r -> r.result),
            Codec.unboundedMap(Codec.STRING, ItemStack.CODEC)
                    .optionalFieldOf("remainders", Map.of()).forGetter(r -> r.remainders),
            Codec.unboundedMap(Codec.STRING, Codec.intRange(1, Integer.MAX_VALUE))
                    .optionalFieldOf("durability_cost", Map.of()).forGetter(r -> r.durabilityCosts)
    ).apply(inst, PrideShapelessRecipe::new));

    private static final StreamCodec<RegistryFriendlyByteBuf, List<Ingredient>> INGREDIENT_LIST_STREAM_CODEC =
            Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list());

    /** Network sync: ingredient list plus the target ItemStackTemplate result. */
    public static final StreamCodec<RegistryFriendlyByteBuf, PrideShapelessRecipe> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public PrideShapelessRecipe decode(RegistryFriendlyByteBuf buf) {
                    List<Ingredient> ingredients = INGREDIENT_LIST_STREAM_CODEC.decode(buf);
                    ItemStackTemplate result = ItemStackTemplate.STREAM_CODEC.decode(buf);
                    Map<String, ItemStack> remainders = PrideRecipeStreamCodecs.readRemainders(buf);
                    Map<String, Integer> durabilityCosts = PrideRecipeStreamCodecs.readDurabilityCosts(buf);
                    return new PrideShapelessRecipe(ingredients, result, remainders, durabilityCosts);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, PrideShapelessRecipe recipe) {
                    INGREDIENT_LIST_STREAM_CODEC.encode(buf, recipe.ingredients);
                    ItemStackTemplate.STREAM_CODEC.encode(buf, recipe.result);
                    PrideRecipeStreamCodecs.writeRemainders(buf, recipe.remainders);
                    PrideRecipeStreamCodecs.writeDurabilityCosts(buf, recipe.durabilityCosts);
                }
            };

    @Override
    public boolean matches(PrideCraftingTableRecipeInput input, Level level) {
        return findMatch(input) != null;
    }

    /** Returns ingredient-index → actual grid slot, or null when there is no valid assignment. */
    private int[] findMatch(PrideCraftingTableRecipeInput input) {
        int required = ingredients.size();
        if (required == 0 || required > MAX_INGREDIENTS || input.size() < MAX_INGREDIENTS) {
            return null;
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
            return null;
        }
        boolean[][] candidates = new boolean[required][filled];
        for (int ingredient = 0; ingredient < required; ingredient++) {
            Ingredient accepted = ingredients.get(ingredient);
            int cost = durabilityCosts.getOrDefault(Integer.toString(ingredient), 0);
            for (int j = 0; j < filled; j++) {
                ItemStack stack = input.getItem(nonEmptySlots[j]);
                candidates[ingredient][j] = accepted.test(stack)
                        && (cost == 0 || PrideCraftingTableRecipe.acceptsDurabilityCost(stack, cost));
            }
        }
        int[] columnForIngredient = ShapelessMatching.findPerfectMatching(candidates);
        if (columnForIngredient == null) {
            return null;
        }
        int[] gridSlotForIngredient = new int[required];
        for (int ingredient = 0; ingredient < required; ingredient++) {
            gridSlotForIngredient[ingredient] = nonEmptySlots[columnForIngredient[ingredient]];
        }
        return gridSlotForIngredient;
    }

    /** Builds the per-slot consumption/damage plan using the actual ingredient-to-slot assignment. */
    public Optional<PrideCraftingPlan> plan(PrideCraftingTableRecipeInput input) {
        int[] slots = findMatch(input);
        if (slots == null) {
            return Optional.empty();
        }
        List<PrideCraftingPlan.SlotUse> uses = new ArrayList<>();
        for (int ingredient = 0; ingredient < slots.length; ingredient++) {
            int slot = slots[ingredient];
            uses.add(useFor(slot, input.getItem(slot), ingredient));
        }
        return Optional.of(new PrideCraftingPlan(result.create(), uses));
    }

    private PrideCraftingPlan.SlotUse useFor(int slot, ItemStack stack, int ingredientIndex) {
        String index = Integer.toString(ingredientIndex);
        Integer cost = durabilityCosts.get(index);
        if (cost != null) {
            return PrideCraftingPlan.SlotUse.durability(slot, cost);
        }
        ItemStack remainder = remainders.get(index);
        if (remainder == null) {
            ItemStackTemplate automatic = stack.getCraftingRemainder();
            remainder = automatic != null ? automatic.create() : ItemStack.EMPTY;
        }
        return PrideCraftingPlan.SlotUse.consumed(slot, remainder);
    }

    private static Map<String, ItemStack> validateRemainders(List<Ingredient> ingredients,
                                                             Map<String, ItemStack> remainders) {
        if (remainders == null || remainders.isEmpty()) {
            return Map.of();
        }
        Map<String, ItemStack> copy = new HashMap<>();
        for (Map.Entry<String, ItemStack> entry : remainders.entrySet()) {
            String index = validateIndex(entry.getKey(), ingredients.size(), "remainders");
            ItemStack remainder = entry.getValue();
            if (remainder == null || remainder.isEmpty() || remainder.getCount() <= 0) {
                throw new IllegalArgumentException("remainder for ingredient " + index + " must be a non-empty item stack");
            }
            copy.put(index, remainder.copy());
        }
        return Map.copyOf(copy);
    }

    private static Map<String, Integer> validateDurabilityCosts(List<Ingredient> ingredients,
                                                                Map<String, Integer> costs,
                                                                Map<String, ItemStack> remainders) {
        if (costs == null || costs.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> copy = new HashMap<>();
        for (Map.Entry<String, Integer> entry : costs.entrySet()) {
            String index = validateIndex(entry.getKey(), ingredients.size(), "durability_cost");
            Integer cost = entry.getValue();
            if (cost == null || cost <= 0) {
                throw new IllegalArgumentException("durability_cost for ingredient " + index + " must be positive");
            }
            if (remainders.containsKey(index)) {
                throw new IllegalArgumentException("ingredient " + index + " cannot both return a remainder and cost durability");
            }
            copy.put(index, cost);
        }
        return Map.copyOf(copy);
    }

    private static String validateIndex(String raw, int size, String field) {
        if (raw == null) {
            throw new IllegalArgumentException(field + " index must not be null");
        }
        int index;
        try {
            index = Integer.parseInt(raw);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(field + " index must be a non-negative integer: " + raw, ex);
        }
        if (index < 0 || index >= size || !Integer.toString(index).equals(raw)) {
            throw new IllegalArgumentException(field + " index out of range or not canonical: " + raw);
        }
        return raw;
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

    /** Durability cost for a 0-based ingredient index, or 0 when it is consumed normally. */
    public int durabilityCost(int ingredientIndex) {
        return durabilityCosts.getOrDefault(Integer.toString(ingredientIndex), 0);
    }

    /** Explicit remainder for a 0-based ingredient index; empty when automatic item remainders apply. */
    public ItemStack explicitRemainder(int ingredientIndex) {
        ItemStack remainder = remainders.get(Integer.toString(ingredientIndex));
        return remainder == null ? ItemStack.EMPTY : remainder.copy();
    }

    /** Result stack copy for GUI/JEI display. */
    public ItemStack resultStack() {
        return result.create();
    }

    /** 26.1.2 {@code Recipe} no longer declares {@code getRemainingItems}; keep the same public view for callers. */
    public NonNullList<ItemStack> getRemainingItems(PrideCraftingTableRecipeInput input) {
        return plan(input)
                .map(craftPlan -> craftPlan.remainingItems(input))
                .orElseGet(() -> NonNullList.withSize(input.size(), ItemStack.EMPTY));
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
