package com.superbia;

import net.minecraft.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.List;

/**
 * Superbia 专属盔甲材质。
 *
 * <p>1.21.1 里盔甲**穿在身上的贴图路径来自 {@code ArmorMaterial.layers}**
 * （客户端拼成 {@code textures/models/armor/<assetName>_layer_1.png} / {@code _layer_2.png}）。</p>
 *
 * <p>签名来源（反编译 {@code net/minecraft/world/item/ArmorMaterial.java}）：</p>
 * <pre>
 * public record ArmorMaterial(Map&lt;ArmorItem.Type, Integer&gt; defense, int enchantmentValue,
 *         Holder&lt;SoundEvent&gt; equipSound, Supplier&lt;Ingredient&gt; repairIngredient,
 *         List&lt;ArmorMaterial.Layer&gt; layers, float toughness, float knockbackResistance)
 * public Layer(ResourceLocation assetName, String suffix, boolean dyeable)
 * </pre>
 */
public final class ModArmorMaterials {
    private ModArmorMaterials() {}

    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, Superbia.MODID);

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> SUPERBIA =
            ARMOR_MATERIALS.register("superbia", () -> new ArmorMaterial(
                    // 护甲值：整体压过人造基岩系列（4/7/10/4），面板上一眼可见
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> {
                        map.put(ArmorItem.Type.BOOTS, 5);
                        map.put(ArmorItem.Type.LEGGINGS, 8);
                        map.put(ArmorItem.Type.CHESTPLATE, 12);
                        map.put(ArmorItem.Type.HELMET, 5);
                    }),
                    15,                                  // 附魔性
                    SoundEvents.ARMOR_EQUIP_NETHERITE,   // 穿戴音效
                    () -> Ingredient.of(ModItems.SUPERBIA_INGOT.get()),
                    List.of(new ArmorMaterial.Layer(
                            // 对应 textures/models/armor/superbia_layer_1.png 与 _layer_2.png
                            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "superbia"), "", false)),
                    5.0F,                                // 韧性（原 3.0；现压过人造基岩的 3.0）
                    0.1F));                              // 击退抗性

    /**
     * 人造基岩盔甲：数值对齐**钻石**（护甲值 3/6/8/3，韧性 2，耐久倍率 33）。
     *
     * <p>穿戴贴图：{@code textures/models/armor/artificial_bedrock_layer_1.png} / {@code _layer_2.png}。</p>
     */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> ARTIFICIAL_BEDROCK =
            ARMOR_MATERIALS.register("artificial_bedrock", () -> new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> {
                        map.put(ArmorItem.Type.BOOTS, 4);
                        map.put(ArmorItem.Type.LEGGINGS, 7);
                        map.put(ArmorItem.Type.CHESTPLATE, 10);
                        map.put(ArmorItem.Type.HELMET, 4);
                    }),
                    20,
                    SoundEvents.ARMOR_EQUIP_DIAMOND,
                    () -> Ingredient.of(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get()),
                    List.of(new ArmorMaterial.Layer(
                            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "artificial_bedrock"), "", false)),
                    3.0F,
                    0.0F));

    /**
     * 人造基岩马铠的坐骑护甲材质：护甲值 20、韧性 6、击退抗性 0.2（20%）。
     * {@code BODY} 是马铠实际使用的槽位；贴图由物品显式指定，不依赖此注册名。
     */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> ARTIFICIAL_BEDROCK_HORSE =
            ARMOR_MATERIALS.register("artificial_bedrock_horse", () -> new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> map.put(ArmorItem.Type.BODY, 20)),
                    20,
                    SoundEvents.ARMOR_EQUIP_DIAMOND,
                    () -> Ingredient.of(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get()),
                    List.of(new ArmorMaterial.Layer(
                            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "artificial_bedrock"), "", false)),
                    6.0F,
                    0.2F));

    /** 星海奔流马铠：BODY 护甲30、韧性20、击退抗性1.0（100%）；其余沿用傲慢系列材质设置。 */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> SUPERBIA_HORSE =
            ARMOR_MATERIALS.register("superbia_horse", () -> new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> map.put(ArmorItem.Type.BODY, 30)),
                    15,
                    SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.of(ModItems.SUPERBIA_INGOT.get()),
                    List.of(new ArmorMaterial.Layer(
                            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "superbia"), "", false)),
                    20.0F,
                    1.0F));

    /** 恒星猎手狼铠：BODY 护甲30、韧性20、击退抗性0；其余沿用傲慢系列材质设置。 */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> SUPERBIA_WOLF =
            ARMOR_MATERIALS.register("superbia_wolf", () -> new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> map.put(ArmorItem.Type.BODY, 30)),
                    15,
                    SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.of(ModItems.SUPERBIA_INGOT.get()),
                    List.of(new ArmorMaterial.Layer(
                            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "superbia"), "", false)),
                    20.0F,
                    0.0F));
}
