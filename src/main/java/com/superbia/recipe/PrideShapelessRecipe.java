package com.superbia.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.superbia.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 9x9 精密物质工作台的无序（shapeless）配方。
 *
 * <p>JSON 形态（{@code data/superbia/recipe/} 下任意 .json）：</p>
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
 * <p>匹配规则：网格里的非空槽数量必须正好等于 {@code ingredients} 的数量，且每个原料都能
 * 匹配到一个互不相同的非空槽；原料顺序、槽位坐标均不影响结果。多出的非空槽（额外物品）
 * 会导致不匹配；同一槽位堆叠多个物品时只要至少 1 个即可匹配。合成时每个参与匹配的非空槽
 * 各消耗 1 个。
 * 单个 {@code Ingredient} 可以使用多个候选物品/tag，重叠候选按二分图增广路求解。</p>
 */
public class PrideShapelessRecipe implements Recipe<PrideCraftingTableRecipeInput> {
    public static final int GRID = PrideCraftingTableRecipe.GRID;
    public static final int MAX_INGREDIENTS = GRID * GRID;

    /** 所需原料；顺序仅用于展示，不参与槽位位置要求。 */
    private final List<Ingredient> ingredients;
    private final ItemStack result;

    public PrideShapelessRecipe(List<Ingredient> ingredients, ItemStack result) {
        this.ingredients = List.copyOf(ingredients);
        this.result = result.copy();
    }

    /** 读 JSON 与网络同步共用。 */
    public static final MapCodec<PrideShapelessRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC_NONEMPTY.listOf().fieldOf("ingredients").forGetter(r -> r.ingredients),
            ItemStack.CODEC.fieldOf("result").forGetter(r -> r.result)
    ).apply(inst, PrideShapelessRecipe::new));

    /**
     * 网络同步：与 shaped 配方一致，经同一 MapCodec 的 JSON 桥接，保证客户端解出的配方与
     * 服务端从数据包读到的完全一致。
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, PrideShapelessRecipe> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public PrideShapelessRecipe decode(RegistryFriendlyByteBuf buf) {
                    JsonElement json = JsonParser.parseString(buf.readUtf());
                    return CODEC.codec().decode(JsonOps.INSTANCE, json).getOrThrow().getFirst();
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, PrideShapelessRecipe recipe) {
                    JsonElement json = CODEC.codec().encodeStart(JsonOps.INSTANCE, recipe).getOrThrow();
                    buf.writeUtf(json.toString());
                }
            };

    @Override
    public boolean matches(PrideCraftingTableRecipeInput input, Level level) {
        int required = ingredients.size();
        if (required == 0 || required > MAX_INGREDIENTS || input.size() < MAX_INGREDIENTS) {
            return false;
        }
        // Collect the slots that actually hold items. Every one of them must be claimed by exactly
        // one required ingredient; an extra non-empty slot makes the recipe invalid.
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
    public ItemStack assemble(PrideCraftingTableRecipeInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        int required = ingredients.size();
        return required > 0 && required <= MAX_INGREDIENTS && width > 0 && height > 0
                && (long) width * height >= required;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.addAll(ingredients);
        return list;
    }

    /** 只读原料表（展示/测试用）；顺序不代表摆放位置。 */
    public List<Ingredient> ingredients() {
        return ingredients;
    }

    /** 供 GUI/JEI 展示：结果物品副本。 */
    public ItemStack resultStack() {
        return result.copy();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.PRIDE_CRAFTING_TABLE_SHAPELESS_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.PRIDE_CRAFTING_TABLE_SHAPELESS_TYPE.get();
    }

    @Override
    public String toString() {
        return "PrideShapelessRecipe[" + ingredients.size() + " ingredients -> " + result + "]";
    }
}
