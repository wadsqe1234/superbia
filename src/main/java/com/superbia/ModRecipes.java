package com.superbia;

import com.superbia.recipe.PrideCraftingTableRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 自定义配方类型与序列化器的注册。
 *
 * 为什么要自定义：原版 {@code ShapedRecipe} 的 pattern 被写死为最多 3x3（行数 ≤ 3、每行长度 ≤ 3），
 * 9x9 网格塞不进去，所以必须自己定义配方格式。
 *
 * 签名来源：反编译源码 —— {@code RecipeType.simple(ResourceLocation)}、
 * {@code RecipeSerializer#codec()} 返回 {@code MapCodec<T>}、
 * {@code RecipeSerializer#streamCodec()} 返回 {@code StreamCodec<RegistryFriendlyByteBuf, T>}。
 */
public final class ModRecipes {
    private ModRecipes() {}

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, Superbia.MODID);

    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Superbia.MODID);

    public static final DeferredHolder<RecipeType<?>, RecipeType<PrideCraftingTableRecipe>> PRIDE_CRAFTING_TABLE_TYPE =
            RECIPE_TYPES.register("pride_crafting_table", () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "pride_crafting_table")));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<PrideCraftingTableRecipe>> PRIDE_CRAFTING_TABLE_SERIALIZER =
            RECIPE_SERIALIZERS.register("pride_crafting_table", () -> new RecipeSerializer<PrideCraftingTableRecipe>() {
                @Override
                public com.mojang.serialization.MapCodec<PrideCraftingTableRecipe> codec() {
                    return PrideCraftingTableRecipe.CODEC;
                }

                @Override
                public net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, PrideCraftingTableRecipe> streamCodec() {
                    return PrideCraftingTableRecipe.STREAM_CODEC;
                }
            });

    /** 方便泛型推断：{@code getRecipeFor} 需要具体的 {@code RecipeType<T>}。 */
    public static RecipeType<PrideCraftingTableRecipe> prideForgeType() {
        return PRIDE_CRAFTING_TABLE_TYPE.get();
    }
}
