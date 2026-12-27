package com.superbia.event;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.superbia.DevFlags;
import com.superbia.Superbia;
import com.superbia.api.GuideEntry;
import com.superbia.guide.GuideData;
import com.superbia.guide.GuideSyncPayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Development-only read-only runtime probe for the guide-book data that reaches clients through
 * {@link GuideSyncPayload}: the server guide entries are encoded exactly as the sync handler's
 * {@link GuideEntry#LIST_CODEC} expects, every icon/item id resolves to a registered non-air item,
 * every referenced recipe id resolves through the live {@code RecipeManager}, and the recipe-type
 * breakdown documents how many guide recipes the 9x9 pride-crafting client cache can display versus
 * the vanilla recipe types that still fall back to the missing-recipe hint.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class GuideRecipeDataRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/guide-data-probe");
    private GuideRecipeDataRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        int passed = 0;
        try {
            LOG.info("[guide-data-probe] guide recipe data smoke begin");

            // ---------- server entries -> GuideSyncPayload JSON -> client LIST_CODEC ----------
            List<GuideEntry> serverEntries = new ArrayList<>(GuideData.server().values());
            GuideSyncPayload payload = GuideSyncPayload.ofServerData();
            var parsed = GuideEntry.LIST_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(payload.json()));
            List<GuideEntry> decoded = parsed.result().orElse(List.of());
            Set<String> ids = new HashSet<>();
            for (GuideEntry entry : serverEntries) {
                ids.add(entry.id());
            }
            passed = check(parsed.error().isEmpty() && serverEntries.size() == 22 && decoded.size() == 22
                            && ids.size() == 22 && decoded.equals(serverEntries)
                            && !payload.json().isEmpty(),
                    passed, "GuideSyncPayload.ofServerData encodes all 22 server guide entries and the LIST_CODEC client parse yields an equal list with 22 distinct ids");

            // ---------- every icon and item id resolves to a registered non-air item ----------
            int iconCount = 0;
            int itemRefCount = 0;
            List<String> unresolvedItems = new ArrayList<>();
            for (GuideEntry entry : decoded) {
                iconCount++;
                Item icon = entry.icon() == null ? null : BuiltInRegistries.ITEM.getValue(entry.icon());
                if (icon == null || icon == Items.AIR) {
                    unresolvedItems.add(entry.id() + " icon " + entry.icon());
                }
                for (Identifier itemId : entry.items()) {
                    itemRefCount++;
                    Item item = BuiltInRegistries.ITEM.getValue(itemId);
                    if (item == null || item == Items.AIR) {
                        unresolvedItems.add(entry.id() + " item " + itemId);
                    }
                }
            }
            passed = check(iconCount == 22 && itemRefCount > 0 && unresolvedItems.isEmpty(),
                    passed, "all 22 guide icons and all " + itemRefCount + " referenced item ids resolve to registered non-air items (" + unresolvedItems + ")");

            // ---------- every referenced recipe resolves through the live RecipeManager ----------
            Map<String, GuideEntry> byId = new LinkedHashMap<>();
            for (GuideEntry entry : decoded) {
                byId.put(entry.id(), entry);
            }
            int refCount = 0;
            int missingRecipes = 0;
            Set<Identifier> distinctRecipes = new HashSet<>();
            Map<String, Integer> typeCounts = new TreeMap<>();
            Map<Identifier, String> typeByRecipe = new LinkedHashMap<>();
            for (GuideEntry entry : decoded) {
                for (Identifier recipeId : entry.recipes()) {
                    refCount++;
                    distinctRecipes.add(recipeId);
                    var holder = server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, recipeId));
                    if (holder.isEmpty()) {
                        missingRecipes++;
                        LOG.warn("[guide-data-probe] unresolved guide recipe {} in entry {}", recipeId, entry.id());
                        continue;
                    }
                    RecipeHolder<?> recipe = holder.get();
                    Identifier typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.value().getType());
                    String typeKey = typeId == null ? "<unregistered>" : typeId.toString();
                    typeCounts.merge(typeKey, 1, Integer::sum);
                    typeByRecipe.put(recipeId, typeKey);
                }
            }
            passed = check(refCount == 44 && distinctRecipes.size() == 44 && missingRecipes == 0,
                    passed, "all 44 recipe references across the 22 guide entries are distinct and resolve through the live RecipeManager");

            // ---------- recipe-type breakdown ----------
            LOG.info("[guide-data-probe] recipe types of the 44 guide refs: {} types={}", typeCounts, typeCounts.size());
            // Target 26.1.2 registers consolidated runtime recipe types: shaped/shapeless JSON both load
            // as the generic minecraft:crafting type and smithing_transform loads as minecraft:smithing.
            passed = check(Integer.valueOf(32).equals(typeCounts.get("superbia:pride_crafting_table"))
                            && Integer.valueOf(10).equals(typeCounts.get("minecraft:smithing"))
                            && Integer.valueOf(2).equals(typeCounts.get("minecraft:crafting"))
                            && typeCounts.size() == 3,
                    passed, "the 44 guide recipes load as exactly 32 superbia:pride_crafting_table, 10 minecraft:smithing and 2 minecraft:crafting (target 26.1.2 consolidates shaped/shapeless and smithing_transform JSON into these runtime types)");

            // ---------- the four recipe files that the old handoff listed as missing now resolve ----------
            Map<String, String> formerlyMissing = new LinkedHashMap<>();
            formerlyMissing.put("superbia:pride_terminal", "minecraft:crafting");
            formerlyMissing.put("superbia:unstable_superbia_bomb", "superbia:pride_crafting_table");
            formerlyMissing.put("superbia:artificial_blackhole_reader", "superbia:pride_crafting_table");
            formerlyMissing.put("superbia:artificial_blackhole_mobile_reader", "superbia:pride_crafting_table");
            boolean formerlyMissingOk = true;
            for (Map.Entry<String, String> expected : formerlyMissing.entrySet()) {
                Identifier recipeId = Identifier.parse(expected.getKey());
                var holder = server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, recipeId));
                String actualType = holder.isEmpty() ? "<missing>" : typeByRecipe.get(recipeId);
                if (!expected.getValue().equals(actualType)) {
                    formerlyMissingOk = false;
                    LOG.warn("[guide-data-probe] formerly missing recipe {} expected type {} but was {}",
                            recipeId, expected.getValue(), actualType);
                }
            }
            GuideEntry storageEntry = byId.get("artificial_blackhole_storage");
            boolean storageEntryOk = storageEntry != null && storageEntry.recipes().size() == 5;
            if (storageEntryOk) {
                Set<Identifier> expectedStorage = Set.of(
                        Identifier.parse("superbia:artificial_blackhole_drive_array"),
                        Identifier.parse("superbia:artificial_blackhole_drive"),
                        Identifier.parse("superbia:artificial_blackhole_reader"),
                        Identifier.parse("superbia:artificial_blackhole_mobile_reader"),
                        Identifier.parse("superbia:artificial_blackhole_interface"));
                storageEntryOk = new HashSet<>(storageEntry.recipes()).equals(expectedStorage);
                for (Identifier recipeId : storageEntry.recipes()) {
                    storageEntryOk &= "superbia:pride_crafting_table".equals(typeByRecipe.get(recipeId));
                }
            }
            passed = check(formerlyMissingOk && storageEntryOk,
                    passed, "the formerly missing guide recipes pride_terminal (vanilla crafting, JSON crafting_shapeless), unstable_superbia_bomb, artificial_blackhole_reader and artificial_blackhole_mobile_reader (pride crafting) all resolve, and artificial_blackhole_storage now has five resolvable pride-crafting recipes");

            // ---------- what the 9x9 pride-crafting cache can display and what still falls back ----------
            Set<Identifier> nonPride = new HashSet<>();
            for (Map.Entry<Identifier, String> entry : typeByRecipe.entrySet()) {
                if (!"superbia:pride_crafting_table".equals(entry.getValue())) {
                    nonPride.add(entry.getKey());
                }
            }
            Set<Identifier> expectedNonPride = new HashSet<>();
            expectedNonPride.add(Identifier.parse("superbia:pride_terminal"));
            expectedNonPride.add(Identifier.parse("superbia:pride_crafting_table"));
            for (String tool : new String[]{"sword", "pickaxe", "axe", "shovel", "hoe", "bow",
                    "helmet", "chestplate", "leggings", "boots"}) {
                expectedNonPride.add(Identifier.parse("superbia:artificial_bedrock_" + tool + "_smithing"));
            }
            passed = check(nonPride.equals(expectedNonPride) && nonPride.size() == 12
                            && typeByRecipe.size() == 44
                            && typeByRecipe.size() - nonPride.size() == 32,
                    passed, "32 of 44 guide recipes load as superbia:pride_crafting_table and thus are eligible for the 9x9 client cache; the remaining 12 are exactly the 10 artificial-bedrock smithing recipes plus the vanilla-crafting pride_terminal (crafting_shapeless JSON) and pride_crafting_table (crafting_shaped JSON)");

            LOG.info("[guide-data-probe] guide recipe data smoke PASS assertions={} entries=22 refs=44 cacheEligible=32 nonCache={} types={}",
                    passed, nonPride.size(), typeCounts);
        } catch (Throwable failure) {
            LOG.error("[guide-data-probe] guide recipe data smoke FAIL after assertions={}", passed, failure);
        }
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[guide-data-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
