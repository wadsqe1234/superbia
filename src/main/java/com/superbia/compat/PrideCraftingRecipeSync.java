package com.superbia.compat;

import com.superbia.ModRecipes;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

/**
 * Requests NeoForge's targeted raw-recipe sync.
 *
 * <p>Besides the mod's own 9x9 shaped and shapeless recipe types (JEI categories + guide cards), the
 * vanilla {@code minecraft:crafting} and {@code minecraft:smithing} types are requested as well, so the
 * terminal guide screen can draw the non-pride recipes it references (10 artificial-bedrock smithing
 * upgrades, the shapeless private terminal and the shaped 9x9 crafting table). Without this the client has
 * no raw recipe data for those 12 references and the guide falls back to the "see JEI" hint.</p>
 */
public final class PrideCraftingRecipeSync {
    private PrideCraftingRecipeSync() {}

    public static void onDatapackSync(OnDatapackSyncEvent event) {
        event.sendRecipes(ModRecipes.prideForgeType(), ModRecipes.prideForgeShapelessType(),
                RecipeType.CRAFTING, RecipeType.SMITHING);
    }
}
