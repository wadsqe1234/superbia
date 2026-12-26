package com.superbia.compat;

import com.superbia.ModRecipes;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

/** Requests NeoForge's targeted raw-recipe sync so clients/JEI can list the custom 9x9 recipes. */
public final class PrideCraftingRecipeSync {
    private PrideCraftingRecipeSync() {}

    public static void onDatapackSync(OnDatapackSyncEvent event) {
        event.sendRecipes(ModRecipes.prideForgeType());
    }
}
