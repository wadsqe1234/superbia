package com.superbia.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the Artificial Bedrock Chestplate + Elytra mechanism on 26.1.2. */
class ElytraChestplateMechanicTest {
    private static final Path JAVA = Path.of("src/main/java/com/superbia");
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    private static JsonObject json(Path path) throws IOException {
        return JsonParser.parseString(read(path)).getAsJsonObject();
    }

    @Test
    void chestplateUsesNativeGliderAndGlideNeverDamagesIt() throws IOException {
        String armor = compact(JAVA.resolve("item/ArtificialBedrockArmorItem.java"));
        assertTrue(armor.contains("publicstaticbooleanhasElytra(ItemStackstack){"
                        + "returnstack!=null&&!stack.isEmpty()"
                        + "&&stack.is(ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get())"
                        + "&&stack.has(DataComponents.GLIDER);}"),
                "hasElytra must recognize the native 26.1.2 glider component on the chestplate");
        assertTrue(armor.contains("publicstaticvoidsetElytra(ItemStackstack,booleaninstalled){"
                        + "if(installed){stack.set(DataComponents.GLIDER,Unit.INSTANCE);}"
                        + "else{stack.remove(DataComponents.GLIDER);}}"),
                "setElytra must add/remove only GLIDER and preserve every other component");

        String mixin = compact(JAVA.resolve("mixin/MixinArtificialBedrockElytra.java"));
        assertTrue(mixin.contains("canGlideUsing(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;)Z"));
        assertTrue(mixin.contains("if(slot==EquipmentSlot.CHEST&&ArtificialBedrockArmorItem.hasElytra(stack)){cir.setReturnValue(true);}"),
                "the merged chestplate may glide even when one hit from breaking");
        assertTrue(mixin.contains("updateFallFlying()V"));
        assertTrue(mixin.contains("hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V"));
        assertTrue(mixin.contains("if(ArtificialBedrockArmorItem.hasElytra(stack)){return;}stack.hurtAndBreak(amount,owner,slot);"),
                "only the glide durability tick is skipped for the merged chestplate");
        assertTrue(read(RESOURCES.resolve("superbia.mixins.json")).contains("\"MixinArtificialBedrockElytra\""),
                "the glider compatibility mixin must be registered");

        String descriptions = compact(JAVA.resolve("event/ItemDescriptions.java"));
        assertTrue(descriptions.contains("if(ArtificialBedrockArmorItem.hasElytra(stack)){"
                        + "lines.add(insert+described.size(),Component.translatable("
                        + "\"tooltip.superbia.artificial_bedrock_chestplate.elytra\")"
                        + ".withStyle(ChatFormatting.GOLD));}"),
                "the gold Elytra tooltip line must sit directly below the grey description");
        JsonObject zh = json(RESOURCES.resolve("assets/superbia/lang/zh_cn.json"));
        JsonObject en = json(RESOURCES.resolve("assets/superbia/lang/en_us.json"));
        assertEquals("鞘翅", zh.get("tooltip.superbia.artificial_bedrock_chestplate.elytra").getAsString());
        assertEquals("Elytra", en.get("tooltip.superbia.artificial_bedrock_chestplate.elytra").getAsString());
    }

    @Test
    void installAndRemoveRecipesUseActualChestplateCopyAndFullElytra() throws IOException {
        JsonObject install = json(RESOURCES.resolve("data/superbia/recipe/artificial_bedrock_chestplate_elytra_install.json"));
        JsonObject remove = json(RESOURCES.resolve("data/superbia/recipe/artificial_bedrock_chestplate_elytra_remove.json"));
        assertEquals("superbia:pride_elytra", install.get("type").getAsString());
        assertEquals("install", install.get("action").getAsString());
        assertEquals("superbia:pride_elytra", remove.get("type").getAsString());
        assertEquals("remove", remove.get("action").getAsString());

        String recipes = compact(JAVA.resolve("ModRecipes.java"));
        assertTrue(recipes.contains("RECIPE_SERIALIZERS.register(\"pride_elytra\",()->newRecipeSerializer<>(PrideElytraRecipe.CODEC,PrideElytraRecipe.STREAM_CODEC));"),
                "the pride_elytra serializer must be registered");

        String recipe = compact(JAVA.resolve("recipe/PrideElytraRecipe.java"));
        assertTrue(recipe.contains("extendsPrideShapelessRecipe"), "the special recipe must reuse the shapeless type/JEI path");
        assertTrue(recipe.contains("DataComponentIngredient.of(false,DataComponents.GLIDER,Unit.INSTANCE,ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get())"),
                "removal preview must require the native GLIDER component on the chestplate");
        assertTrue(recipe.contains("stack.is(Items.ELYTRA)&&stack.getDamageValue()==0"),
                "installation requires a full-durability Elytra");
        assertTrue(recipe.contains("ItemStackresult=input.getItem(slots[0]).copy();result.setCount(1);ArtificialBedrockArmorItem.setElytra(result,true);"),
                "installation result must copy the actual chestplate and only add GLIDER");
        assertTrue(recipe.contains("ItemStackresult=input.getItem(slots[0]).copy();result.setCount(1);ArtificialBedrockArmorItem.setElytra(result,false);"),
                "removal result must copy the actual chestplate and only remove GLIDER");
        assertTrue(recipe.contains("PrideCraftingPlan.SlotUse.consumed(slots[0],newItemStack(Items.ELYTRA))"),
                "removal returns a fresh full-durability Elytra through the remainder path");
        assertTrue(recipe.contains("publicNonNullList<ItemStack>getRemainingItems(PrideCraftingTableRecipeInputinput)"));
        assertTrue(recipe.contains("if(action==Action.REMOVE&&ingredientIndex==0){returnnewItemStack(Items.ELYTRA);}"),
                "JEI must show the returned Elytra on the removal recipe");
    }

    @Test
    void guideDescribesChestplateElytraInstallAndRemoval() throws IOException {
        String zh = read(RESOURCES.resolve("assets/superbia/lang/zh_cn.json"));
        String en = read(RESOURCES.resolve("assets/superbia/lang/en_us.json"));
        String zhCap = "单次最多只能对你造成 5 点伤害。";
        String zhElytra = "人造基岩胸甲可以加装/拆除鞘翅。";
        int zhCapAt = zh.indexOf(zhCap);
        int zhElytraAt = zh.indexOf(zhElytra);
        int zhAnimalsAt = zh.indexOf("所有人造基岩动物铠甲都拥有较高的防护属性");
        assertTrue(zhCapAt >= 0 && zhElytraAt == zhCapAt + zhCap.length());
        assertTrue(zhAnimalsAt > zhElytraAt);

        String enCap = "any damage that armour can reduce is capped at 5 points.";
        String enElytra = "The Artificial Bedrock Chestplate can have an Elytra installed or removed.";
        int enCapAt = en.indexOf(enCap);
        int enElytraAt = en.indexOf(enElytra);
        int enAnimalsAt = en.indexOf("All Artificial Bedrock animal armors have high protection");
        assertTrue(enCapAt >= 0 && enElytraAt > enCapAt);
        assertTrue(enAnimalsAt > enElytraAt);
    }
}
