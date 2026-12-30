package com.superbia.recipe;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regression checks for data-driven 9x9 remainder and durability-cost recipes on 26.1.2. */
class PrideCraftingRecipeExtensionsTest {
    private static final Path JAVA = Path.of("src/main/java/com/superbia");
    private static final Path DOCS = Path.of("docs");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    @Test
    void bothRecipeCodecsAcceptOptionalRemaindersAndDurabilityCosts() throws IOException {
        for (String file : new String[]{
                "recipe/PrideCraftingTableRecipe.java",
                "recipe/PrideShapelessRecipe.java"}) {
            String src = compact(JAVA.resolve(file));
            assertTrue(src.contains("optionalFieldOf(\"remainders\",Map.of())"), file);
            assertTrue(src.contains("optionalFieldOf(\"durability_cost\",Map.of())"), file);
            assertTrue(src.contains("Codec.intRange(1,Integer.MAX_VALUE)"), file);
        }
        String shaped = compact(JAVA.resolve("recipe/PrideCraftingTableRecipe.java"));
        assertTrue(shaped.contains("PrideCraftingPlan.SlotUse.durability(slot,cost)"));
        assertTrue(shaped.contains("PrideCraftingPlan.SlotUse.consumed(slot,remainder)"));
        assertTrue(shaped.contains("stack.getCraftingRemainder()"),
                "26.1.2 uses the ItemInstance-sensitive ItemStack remainder API");
        assertTrue(shaped.contains("cannotbothreturnaremainderandcostdurability"),
                "shaped recipes must reject a key used by both maps");

        String shapeless = compact(JAVA.resolve("recipe/PrideShapelessRecipe.java"));
        assertTrue(shapeless.contains("ShapelessMatching.findPerfectMatching(candidates)"));
        assertTrue(shapeless.contains("nonEmptySlots[columnForIngredient[ingredient]]"),
                "shapeless costs must follow the actual ingredient-to-slot assignment");
        assertTrue(shapeless.contains("validateIndex(entry.getKey(),ingredients.size(),\"remainders\")"));
        assertTrue(shapeless.contains("validateIndex(entry.getKey(),ingredients.size(),\"durability_cost\")"));
        assertTrue(shapeless.contains("cannotbothreturnaremainderandcostdurability"));
    }

    @Test
    void bothRecipeStreamCodecsCarryTheOptionalMaps() throws IOException {
        for (String file : new String[]{
                "recipe/PrideCraftingTableRecipe.java",
                "recipe/PrideShapelessRecipe.java"}) {
            String src = compact(JAVA.resolve(file));
            assertTrue(src.contains("PrideRecipeStreamCodecs.readRemainders(buf)"), file);
            assertTrue(src.contains("PrideRecipeStreamCodecs.writeRemainders(buf,recipe.remainders)"), file);
            assertTrue(src.contains("PrideRecipeStreamCodecs.readDurabilityCosts(buf)"), file);
            assertTrue(src.contains("PrideRecipeStreamCodecs.writeDurabilityCosts(buf,recipe.durabilityCosts)"), file);
        }
    }

    @Test
    void serverPlanConsumesReturnsAndDamagesToolsWithoutMovingThem() throws IOException {
        String src = compact(JAVA.resolve("block/PrideCraftingTableBlockEntity.java"));
        assertTrue(src.contains("player.getInventory().placeItemBackInInventory(remainder.copy())"),
                "remainders must go to the player inventory and overflow to a drop");
        assertTrue(src.contains("longafter=(long)stack.getDamageValue()+use.durabilityCost()"));
        assertTrue(src.contains("if(after>=stack.getMaxDamage())"));
        assertTrue(src.contains("stack.shrink(1)"),
                "a durability-costed tool breaks when damage reaches max");
        assertTrue(src.contains("stack.setDamageValue((int)after)"),
                "otherwise the tool stays in its slot with increased damage");
        assertTrue(src.contains("returnplan!=null&&applyCraftPlan(player,plan)"));
        assertTrue(src.contains("refreshResult();"), "the result preview must refresh after a craft");

        String plan = compact(JAVA.resolve("recipe/PrideCraftingPlan.java"));
        assertTrue(plan.contains("durabilitycostmustnotbenegative"));
        assertTrue(plan.contains("a durability-costed slot cannot also return a remainder".replace(" ", "")));
    }

    @Test
    void menuAppliesThePlanForNormalAndShiftClickPickup() throws IOException {
        String src = compact(JAVA.resolve("menu/PrideCraftingTableMenu.java"));
        assertTrue(src.contains("forge.applyCurrentCraft(player)"),
                "normal pickup must execute the matched plan");
        assertTrue(src.contains("PrideCraftingPlanplan=forge.currentPlan();"));
        assertTrue(src.contains("if(playerInventoryCapacity(original)<original.getCount())"),
                "shift-click must not consume inputs when the result cannot fully fit");
        assertTrue(src.contains("forge.applyCraftPlan(player,plan);"));
        assertFalse(src.contains("if(index==RESULT_SLOT){consumeInputs();"),
                "result shift-click must not use the old consume-every-slot path");
    }

    @Test
    void bothLanguageGuidesDocumentTheNewFields() throws IOException {
        for (String file : new String[]{"kubejs-datapack-guide.zh_cn.md", "kubejs-datapack-guide.md"}) {
            String text = read(DOCS.resolve(file));
            assertTrue(text.contains("`remainders`"), file);
            assertTrue(text.contains("`durability_cost`"), file);
            assertTrue(text.contains("minecraft:flint_and_steel"), file);
            assertTrue(text.contains("\"0\""), file);
            assertTrue(text.contains("Unbreaking") || text.contains("耐久附魔"), file);
            assertTrue(text.contains("superbia:nether_star"), file);
        }
    }

    @Test
    void jeiShowsDurabilityAndExplicitRemainderTooltips() throws IOException {
        for (String file : new String[]{
                "compat/jei/PrideCraftingTableCategory.java",
                "compat/jei/PrideShapelessCraftingCategory.java"}) {
            String src = compact(JAVA.resolve(file));
            assertTrue(src.contains("addRichTooltipCallback("), file);
            assertTrue(src.contains("pride_crafting_table.durability_cost"), file);
            assertTrue(src.contains("pride_crafting_table.remainder"), file);
            assertTrue(src.contains("recipe.durabilityCost("), file);
            assertTrue(src.contains("recipe.explicitRemainder("), file);
        }
        for (String file : new String[]{"zh_cn.json", "en_us.json"}) {
            String lang = read(Path.of("src/main/resources/assets/superbia/lang").resolve(file));
            assertTrue(lang.contains("jei.superbia.pride_crafting_table.durability_cost"), file);
            assertTrue(lang.contains("jei.superbia.pride_crafting_table.remainder"), file);
        }
    }

    @Test
    void standardGetRemainingItemsUsesTheSameCraftPlan() throws IOException {
        for (String file : new String[]{
                "recipe/PrideCraftingTableRecipe.java",
                "recipe/PrideShapelessRecipe.java"}) {
            String src = compact(JAVA.resolve(file));
            assertTrue(src.contains("publicNonNullList<ItemStack>getRemainingItems(PrideCraftingTableRecipeInputinput)"),
                    file);
            assertTrue(src.contains(".map(craftPlan->craftPlan.remainingItems(input))"), file);
        }
        String plan = compact(JAVA.resolve("recipe/PrideCraftingPlan.java"));
        assertTrue(plan.contains("publicNonNullList<ItemStack>remainingItems(PrideCraftingTableRecipeInputinput)"));
        assertTrue(plan.contains("tool.setDamageValue((int)after)"));
        assertTrue(plan.contains("remaining.set(use.slot(),use.remainder().copy())"));
    }
}
