package com.superbia.compat;

import com.superbia.Superbia;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Client-side index of every raw recipe received through NeoForge's targeted recipe sync
 * ({@link PrideCraftingRecipeSync} requests the mod's 9x9 shaped/shapeless types plus vanilla crafting and smithing).
 *
 * <p>The terminal guide screen looks guide recipe ids up here by id. Target 26.1.2's client has no
 * recipe-manager lookup by id any more ({@code ClientLevel.recipeAccess()} only exposes property sets and
 * stonecutter recipes), so this cache is the single raw-recipe source for the guide's recipe cards:
 * {@code superbia:pride_crafting_table} / {@code superbia:pride_crafting_table_shapeless} entries, 10 {@code minecraft:smithing} entries and 2
 * {@code minecraft:crafting} entries (the terminal and the crafting table).</p>
 *
 * <p>The JEI plugin keeps its own typed {@code PrideCraftingRecipeClientCache} for the 9x9 category; both
 * are rebuilt from the same {@link RecipesReceivedEvent} payload and both clear on disconnect.</p>
 */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class GuideRecipeClientCache {
    private static volatile Map<Identifier, RecipeHolder<?>> byId = Map.of();

    private GuideRecipeClientCache() {}

    /** Looks a raw recipe holder up by its registry id (e.g. {@code superbia:artificial_bedrock_sword_smithing}). */
    public static Optional<RecipeHolder<?>> find(Identifier recipeId) {
        return recipeId == null ? Optional.empty() : Optional.ofNullable(byId.get(recipeId));
    }

    @SubscribeEvent
    public static void onRecipesReceived(RecipesReceivedEvent event) {
        Map<Identifier, RecipeHolder<?>> received = new HashMap<>();
        for (RecipeHolder<?> holder : event.getRecipeMap().values()) {
            received.put(holder.id().identifier(), holder);
        }
        byId = Map.copyOf(received);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        byId = Map.of();
    }
}
