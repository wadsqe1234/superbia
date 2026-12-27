package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.ModBlocks;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.block.ReaderRegistrations;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Development-only read-only smoke probe for runtime data loading on a real dedicated server:
 * all migrated superbia recipes resolve through RecipeManager, all advancements resolve through
 * ServerAdvancementManager, all loot tables resolve through ReloadableServerRegistries, the
 * annihilation-bomb immunity block tag has its exact nine-mod-block set, and sample item/block
 * registry keys match their expected resource ids. Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class DataRuntimeLoadProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/data-probe");
    private static final List<String> RECIPES = List.of(
            "advanced_undying_totem", "artificial_bedrock", "artificial_bedrock_axe_smithing",
            "artificial_bedrock_boots_smithing", "artificial_bedrock_bow_smithing",
            "artificial_bedrock_chestplate_smithing", "artificial_bedrock_helmet_smithing",
            "artificial_bedrock_hoe_smithing", "artificial_bedrock_leggings_smithing",
            "artificial_bedrock_pickaxe_smithing", "artificial_bedrock_shovel_smithing",
            "artificial_bedrock_smithing_template", "artificial_bedrock_smithing_template_copy",
            "artificial_bedrock_sword_smithing", "artificial_blackhole_drive",
            "artificial_blackhole_drive_array", "artificial_blackhole_interface",
            "artificial_blackhole_mobile_reader", "artificial_blackhole_reader",
            "artificial_dark_matter_crossbow", "artificial_dark_matter_mace",
            "artificial_dark_matter_shield", "artificial_dark_matter_trident", "dark_matter_lab",
            "galaxy_in_jar", "nether_pressure_core", "pride_crafting_table",
            "pride_matter_compressor", "pride_origin_analyst", "pride_terminal", "superbia_axe",
            "superbia_block_from_ingots", "superbia_boots", "superbia_bow", "superbia_chestplate",
            "superbia_helmet", "superbia_hoe", "superbia_ingot", "superbia_ingot_from_block",
            "superbia_ingot_from_nuggets", "superbia_leggings", "superbia_nugget_from_ingot",
            "superbia_pickaxe", "superbia_shovel", "superbia_sword", "unstable_superbia_bomb",
            "unstable_superbia_ingot", "virtual_universe");
    private static final List<String> ADVANCEMENTS = List.of(
            "progress/annihilationbomb", "progress/artbedrock", "progress/artbedrockgear",
            "progress/artbedrockweapon", "progress/artdarkmatter", "progress/artdarkmatterweapon",
            "progress/blackholestorage", "progress/buildpressurecooker", "progress/craftingtable",
            "progress/darkmatterlab", "progress/galaxyinjar", "progress/mattercompressor",
            "progress/microblackhole", "progress/originanalyst", "progress/powerofcore",
            "progress/pressurecooker", "progress/root", "progress/stableingot",
            "progress/superbiagear", "progress/superbiasword", "progress/unstableingot",
            "progress/virtualuniverse");
    private static final List<String> LOOT_TABLES = List.of(
            "blocks/artificial_bedrock", "blocks/artificial_blackhole_drive_array",
            "blocks/artificial_blackhole_interface", "blocks/artificial_blackhole_reader",
            "blocks/dark_matter_lab", "blocks/nether_pressure_core",
            "blocks/pride_crafting_table", "blocks/pride_matter_compressor",
            "blocks/pride_origin_analyst", "blocks/superbia_block");
    private static final Set<String> IMMUNITY_BLOCKS = Set.of(
            "superbia:pride_crafting_table", "superbia:pride_matter_compressor",
            "superbia:artificial_bedrock", "superbia:dark_matter_lab",
            "superbia:pride_origin_analyst", "superbia:artificial_blackhole_drive_array",
            "superbia:artificial_blackhole_reader", "superbia:artificial_blackhole_interface",
            "superbia:superbia_block");

    private DataRuntimeLoadProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        int passed = 0;
        try {
            LOG.info("[data-probe] data runtime load smoke begin");
            int recipeNamespaceCount = 0;
            for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
                if ("superbia".equals(holder.id().identifier().getNamespace())) {
                    recipeNamespaceCount++;
                }
            }
            boolean allRecipesPresent = recipeNamespaceCount == RECIPES.size();
            for (String name : RECIPES) {
                ResourceKey<Recipe<?>> key = ResourceKey.create(Registries.RECIPE,
                        Identifier.fromNamespaceAndPath("superbia", name));
                if (server.getRecipeManager().byKey(key).isEmpty()) {
                    allRecipesPresent = false;
                    LOG.warn("[data-probe] recipe not loaded: superbia:{}", name);
                }
            }
            passed = check(allRecipesPresent, passed,
                    "all 48 migrated superbia recipes are loaded and resolvable by ResourceKey at runtime");

            int advancementNamespaceCount = 0;
            for (AdvancementHolder holder : server.getAdvancements().getAllAdvancements()) {
                if ("superbia".equals(holder.id().getNamespace())) {
                    advancementNamespaceCount++;
                }
            }
            boolean allAdvancementsPresent = advancementNamespaceCount == ADVANCEMENTS.size();
            for (String name : ADVANCEMENTS) {
                if (server.getAdvancements().get(Identifier.fromNamespaceAndPath("superbia", name)) == null) {
                    allAdvancementsPresent = false;
                    LOG.warn("[data-probe] advancement not loaded: superbia:{}", name);
                }
            }
            passed = check(allAdvancementsPresent, passed,
                    "all 22 migrated superbia advancements are loaded and resolvable by Identifier at runtime");

            boolean allLootTablesLoaded = true;
            for (String name : LOOT_TABLES) {
                LootTable table = server.reloadableRegistries().getLootTable(
                        ResourceKey.create(Registries.LOOT_TABLE,
                                Identifier.fromNamespaceAndPath("superbia", name)));
                if (table == LootTable.EMPTY) {
                    allLootTablesLoaded = false;
                    LOG.warn("[data-probe] loot table missing: superbia:{}", name);
                }
            }
            passed = check(allLootTablesLoaded, passed,
                    "all 10 migrated superbia block loot tables resolve to loaded tables through ReloadableServerRegistries");

            Set<String> actualImmunity = new HashSet<>();
            TagKey<Block> immunityTag = TagKey.create(Registries.BLOCK,
                    Identifier.fromNamespaceAndPath("superbia", "annihilation_bomb_immunity"));
            for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(immunityTag)) {
                actualImmunity.add(BuiltInRegistries.BLOCK.getKey(holder.value()).toString());
            }
            passed = check(actualImmunity.equals(IMMUNITY_BLOCKS), passed,
                    "the annihilation_bomb_immunity block tag loads at runtime with exactly the nine expected mod blocks");

            boolean registryKeysOk = "superbia:pride_terminal".equals(
                            String.valueOf(BuiltInRegistries.ITEM.getKey(ModItems.PRIDE_TERMINAL.get())))
                    && "superbia:unstable_superbia_bomb".equals(
                            String.valueOf(BuiltInRegistries.ITEM.getKey(ModItems.UNSTABLE_SUPERBIA_BOMB.get())))
                    && "superbia:artificial_blackhole_interface".equals(
                            String.valueOf(BuiltInRegistries.ITEM.getKey(InterfaceRegistrations.ITEM.get())))
                    && "superbia:artificial_blackhole_reader".equals(
                            String.valueOf(BuiltInRegistries.ITEM.getKey(ReaderRegistrations.ITEM.get())))
                    && "superbia:artificial_blackhole_mobile_reader".equals(
                            String.valueOf(BuiltInRegistries.ITEM.getKey(ReaderRegistrations.MOBILE_READER.get())))
                    && "superbia:artificial_blackhole_drive_array".equals(
                            String.valueOf(BuiltInRegistries.ITEM.getKey(DriveArrayRegistrations.ITEM.get())))
                    && "superbia:artificial_blackhole_interface".equals(
                            String.valueOf(BuiltInRegistries.BLOCK.getKey(InterfaceRegistrations.BLOCK.get())))
                    && "superbia:artificial_blackhole_reader".equals(
                            String.valueOf(BuiltInRegistries.BLOCK.getKey(ReaderRegistrations.BLOCK.get())))
                    && "superbia:artificial_blackhole_drive_array".equals(
                            String.valueOf(BuiltInRegistries.BLOCK.getKey(DriveArrayRegistrations.BLOCK.get())))
                    && "superbia:superbia_block".equals(
                            String.valueOf(BuiltInRegistries.BLOCK.getKey(ModBlocks.SUPERBIA_BLOCK.get())));
            passed = check(registryKeysOk, passed,
                    "sample storage/bomb item and block instances carry the expected superbia registry ids at runtime");

            LOG.info("[data-probe] data runtime load smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[data-probe] data runtime load smoke FAIL after assertions={}", passed, failure);
        }
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[data-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
