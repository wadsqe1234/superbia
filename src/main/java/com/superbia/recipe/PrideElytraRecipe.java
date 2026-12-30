package com.superbia.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.superbia.ModItems;
import com.superbia.ModRecipes;
import com.superbia.item.ArtificialBedrockArmorItem;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;

import java.util.List;
import java.util.Optional;

/**
 * 9×9 workbench recipes that merge an Elytra into an Artificial Bedrock Chestplate or take it out
 * again. The result is derived from the actual chestplate stack, so enchantments, custom names,
 * damage and every other component survive both directions. The installation consumes a
 * full-durability Elytra; removal returns a fresh unenchanted full-durability Elytra through the
 * normal remainder path.
 *
 * <p>Target 26.1.2's native glider component ({@code DataComponents.GLIDER}) is both the merged
 * marker and the flight switch, so vanilla fall-flying logic works without a separate flight item
 * hook. {@code MixinArtificialBedrockElytra} keeps the chestplate's durability unchanged during
 * gliding. This class extends {@link PrideShapelessRecipe} and keeps its recipe type, so the
 * existing shapeless matching, JEI display/transfer and plan execution paths handle it.</p>
 */
public class PrideElytraRecipe extends PrideShapelessRecipe {
    public enum Action {
        INSTALL,
        REMOVE
    }

    private static final Codec<Action> ACTION_CODEC = Codec.STRING.comapFlatMap(id -> switch (id) {
        case "install" -> DataResult.success(Action.INSTALL);
        case "remove" -> DataResult.success(Action.REMOVE);
        default -> DataResult.error(() -> "Unknown elytra action: " + id);
    }, action -> action == Action.INSTALL ? "install" : "remove");

    private final Action action;

    public PrideElytraRecipe(Action action) {
        super(previewIngredients(action), previewResult(action));
        this.action = action;
    }

    private static List<Ingredient> previewIngredients(Action action) {
        Ingredient chestplate;
        if (action == Action.REMOVE) {
            chestplate = DataComponentIngredient.of(false, DataComponents.GLIDER, Unit.INSTANCE,
                    ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get());
        } else {
            chestplate = Ingredient.of(ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get());
        }
        if (action == Action.INSTALL) {
            return List.of(chestplate, Ingredient.of(Items.ELYTRA));
        }
        return List.of(chestplate);
    }

    private static ItemStackTemplate previewResult(Action action) {
        ItemStack result = new ItemStack(ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get());
        if (action == Action.INSTALL) {
            ArtificialBedrockArmorItem.setElytra(result, true);
        }
        return ItemStackTemplate.fromNonEmptyStack(result);
    }

    public static final MapCodec<PrideElytraRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            ACTION_CODEC.fieldOf("action").forGetter(PrideElytraRecipe::action)
    ).apply(inst, PrideElytraRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, PrideElytraRecipe> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public PrideElytraRecipe decode(RegistryFriendlyByteBuf buf) {
                    String id = buf.readUtf(16);
                    return switch (id) {
                        case "install" -> new PrideElytraRecipe(Action.INSTALL);
                        case "remove" -> new PrideElytraRecipe(Action.REMOVE);
                        default -> throw new DecoderException("Unknown elytra action: " + id);
                    };
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, PrideElytraRecipe recipe) {
                    buf.writeUtf(recipe.action == Action.INSTALL ? "install" : "remove", 16);
                }
            };

    public Action action() {
        return action;
    }

    @Override
    public boolean matches(PrideCraftingTableRecipeInput input, Level level) {
        return findMatch(input) != null;
    }

    private int[] findMatch(PrideCraftingTableRecipeInput input) {
        if (input.size() < GRID * GRID) {
            return null;
        }
        int first = -1;
        int second = -1;
        int count = 0;
        for (int slot = 0; slot < GRID * GRID; slot++) {
            if (!input.getItem(slot).isEmpty()) {
                if (count == 0) {
                    first = slot;
                } else if (count == 1) {
                    second = slot;
                }
                count++;
                if (count > 2) {
                    return null;
                }
            }
        }
        if (action == Action.INSTALL) {
            if (count != 2) {
                return null;
            }
            ItemStack a = input.getItem(first);
            ItemStack b = input.getItem(second);
            if (isPlainChestplate(a) && isFullElytra(b)) {
                return new int[]{first, second};
            }
            if (isPlainChestplate(b) && isFullElytra(a)) {
                return new int[]{second, first};
            }
            return null;
        }
        if (count != 1) {
            return null;
        }
        return isEquippedChestplate(input.getItem(first)) ? new int[]{first} : null;
    }

    private static boolean isPlainChestplate(ItemStack stack) {
        return stack.is(ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get())
                && !ArtificialBedrockArmorItem.hasElytra(stack);
    }

    private static boolean isEquippedChestplate(ItemStack stack) {
        return stack.is(ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get())
                && ArtificialBedrockArmorItem.hasElytra(stack);
    }

    private static boolean isFullElytra(ItemStack stack) {
        return stack.is(Items.ELYTRA) && stack.getDamageValue() == 0;
    }

    @Override
    public Optional<PrideCraftingPlan> plan(PrideCraftingTableRecipeInput input) {
        int[] slots = findMatch(input);
        if (slots == null) {
            return Optional.empty();
        }
        if (action == Action.INSTALL) {
            ItemStack result = input.getItem(slots[0]).copy();
            result.setCount(1);
            ArtificialBedrockArmorItem.setElytra(result, true);
            return Optional.of(new PrideCraftingPlan(result, List.of(
                    PrideCraftingPlan.SlotUse.consumed(slots[0], ItemStack.EMPTY),
                    PrideCraftingPlan.SlotUse.consumed(slots[1], ItemStack.EMPTY))));
        }
        ItemStack result = input.getItem(slots[0]).copy();
        result.setCount(1);
        ArtificialBedrockArmorItem.setElytra(result, false);
        return Optional.of(new PrideCraftingPlan(result, List.of(
                PrideCraftingPlan.SlotUse.consumed(slots[0], new ItemStack(Items.ELYTRA)))));
    }

    @Override
    public ItemStack assemble(PrideCraftingTableRecipeInput input) {
        return plan(input).map(craftPlan -> craftPlan.result().copy()).orElse(ItemStack.EMPTY);
    }

    @Override
    public ItemStack assemble(PrideCraftingTableRecipeInput input, HolderLookup.Provider ignored) {
        return assemble(input);
    }

    /** 26.1.2 {@code Recipe} no longer declares {@code getRemainingItems}; keep the same public view for callers. */
    public NonNullList<ItemStack> getRemainingItems(PrideCraftingTableRecipeInput input) {
        return plan(input)
                .map(craftPlan -> craftPlan.remainingItems(input))
                .orElseGet(() -> NonNullList.withSize(input.size(), ItemStack.EMPTY));
    }

    /** JEI uses this to show the returned Elytra on the removal recipe's chestplate slot. */
    @Override
    public ItemStack explicitRemainder(int ingredientIndex) {
        if (action == Action.REMOVE && ingredientIndex == 0) {
            return new ItemStack(Items.ELYTRA);
        }
        return ItemStack.EMPTY;
    }

    @Override
    public RecipeSerializer<? extends Recipe<PrideCraftingTableRecipeInput>> getSerializer() {
        return ModRecipes.PRIDE_ELYTRA_SERIALIZER.get();
    }

    @Override
    public String toString() {
        return "PrideElytraRecipe[" + action + "]";
    }
}
