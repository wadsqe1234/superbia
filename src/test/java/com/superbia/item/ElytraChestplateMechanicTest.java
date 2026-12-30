package com.superbia.item;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the Artificial Bedrock Chestplate + Elytra mechanic. */
class ElytraChestplateMechanicTest {
    private static final Path JAVA = Path.of("src/main/java/com/superbia");
    private static final Path DATA = Path.of("src/main/resources/data/superbia/recipe");
    private static final Path LANG = Path.of("src/main/resources/assets/superbia/lang");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    @Test
    void componentAndArmorFlightHooksAreWired() throws IOException {
        String components = compact(JAVA.resolve("ModDataComponents.java"));
        assertTrue(components.contains("registerComponentType(\"elytra_equipped\""));
        assertTrue(components.contains("DataComponentType<Boolean>>ELYTRA_EQUIPPED"));

        String armor = compact(JAVA.resolve("item/ArtificialBedrockArmorItem.java"));
        assertTrue(armor.contains("hasElytra(ItemStackstack)"));
        assertTrue(armor.contains("Boolean.TRUE.equals(stack.get(ModDataComponents.ELYTRA_EQUIPPED.get()))"));
        assertTrue(armor.contains("canElytraFly(ItemStackstack,LivingEntityentity)"));
        assertTrue(armor.contains("this.getType()==ArmorItem.Type.CHESTPLATE&&hasElytra(stack)"));
        assertTrue(armor.contains("elytraFlightTick(ItemStackstack,LivingEntityentity,intflightTicks)"));
        assertTrue(armor.contains("entity.gameEvent(GameEvent.ELYTRA_GLIDE)"));
        assertFalse(armor.contains("hurtAndBreak"),
                "Elytra flight with this chestplate must not damage any durability");
    }

    @Test
    void installedChestplateTooltipShowsGoldElytraBelowDescription() throws IOException {
        String descriptions = compact(JAVA.resolve("event/ItemDescriptions.java"));
        assertTrue(descriptions.contains("ArtificialBedrockArmorItem.hasElytra(stack)"));
        assertTrue(descriptions.contains("insert+described.size()"));
        assertTrue(descriptions.contains("tooltip.superbia.artificial_bedrock_chestplate.elytra"));
        assertTrue(descriptions.contains("ChatFormatting.GOLD"));
        assertTrue(read(LANG.resolve("zh_cn.json")).contains(
                "\"tooltip.superbia.artificial_bedrock_chestplate.elytra\": \"鞘翅\""));
        assertTrue(read(LANG.resolve("en_us.json")).contains(
                "\"tooltip.superbia.artificial_bedrock_chestplate.elytra\": \"Elytra\""));
    }

    @Test
    void installAndRemoveRecipesUseDynamicPlansAndPreserveTheChestplate() throws IOException {
        assertTrue(compact(DATA.resolve("artificial_bedrock_chestplate_elytra_install.json"))
                .contains("\"type\":\"superbia:pride_elytra\",\"action\":\"install\""));
        assertTrue(compact(DATA.resolve("artificial_bedrock_chestplate_elytra_remove.json"))
                .contains("\"type\":\"superbia:pride_elytra\",\"action\":\"remove\""));

        String recipe = compact(JAVA.resolve("recipe/PrideElytraRecipe.java"));
        assertTrue(recipe.contains("classPrideElytraRecipeextendsPrideShapelessRecipe"));
        assertTrue(recipe.contains("stack.is(Items.ELYTRA)&&stack.getDamageValue()==0"),
                "installation must require a full-durability Elytra");
        assertTrue(recipe.contains("isPlainChestplate(a)&&isFullElytra(b)"));
        assertTrue(recipe.contains("isPlainChestplate(b)&&isFullElytra(a)"),
                "installation must be shapeless");
        assertTrue(recipe.contains("isEquippedChestplate(input.getItem(first))"));
        assertTrue(recipe.contains("ItemStackresult=input.getItem(slots[0]).copy()"));
        assertTrue(recipe.contains("ArtificialBedrockArmorItem.setElytra(result,true)"));
        assertTrue(recipe.contains("ArtificialBedrockArmorItem.setElytra(result,false)"));
        assertTrue(recipe.contains("newItemStack(Items.ELYTRA)"),
                "removal returns a fresh full-durability unenchanted Elytra");
        assertTrue(recipe.contains("publicNonNullList<ItemStack>getRemainingItems("),
                "standard Recipe consumers must see the same remainder plan");
        assertTrue(compact(JAVA.resolve("ModRecipes.java")).contains("register(\"pride_elytra\""));
    }
}
