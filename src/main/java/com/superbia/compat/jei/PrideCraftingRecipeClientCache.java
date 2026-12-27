package com.superbia.compat.jei;

import com.superbia.ModRecipes;
import com.superbia.Superbia;
import com.superbia.recipe.PrideCraftingTableRecipe;
import com.superbia.recipe.PrideShapelessRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

import java.util.ArrayList;
import java.util.List;

/** Client-side raw shaped and shapeless 9x9 recipes received through NeoForge's targeted recipe sync. */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class PrideCraftingRecipeClientCache {
    private static volatile List<RecipeHolder<PrideCraftingTableRecipe>> recipes = List.of();
    private static volatile List<RecipeHolder<PrideShapelessRecipe>> shapelessRecipes = List.of();

    private PrideCraftingRecipeClientCache() {}

    public static List<RecipeHolder<PrideCraftingTableRecipe>> recipes() {
        return recipes;
    }

    public static List<RecipeHolder<PrideShapelessRecipe>> shapelessRecipes() {
        return shapelessRecipes;
    }

    @SubscribeEvent
    public static void onRecipesReceived(RecipesReceivedEvent event) {
        List<RecipeHolder<PrideCraftingTableRecipe>> received = new ArrayList<>();
        for (RecipeHolder<PrideCraftingTableRecipe> holder : event.getRecipeMap().byType(ModRecipes.prideForgeType())) {
            received.add(holder);
        }
        recipes = List.copyOf(received);
        List<RecipeHolder<PrideShapelessRecipe>> receivedShapeless = new ArrayList<>();
        for (RecipeHolder<PrideShapelessRecipe> holder
                : event.getRecipeMap().byType(ModRecipes.prideForgeShapelessType())) {
            receivedShapeless.add(holder);
        }
        shapelessRecipes = List.copyOf(receivedShapeless);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        recipes = List.of();
        shapelessRecipes = List.of();
    }
}
