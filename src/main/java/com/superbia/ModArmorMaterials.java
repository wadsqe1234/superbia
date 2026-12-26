package com.superbia;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

import java.util.Map;

/**
 * Superbia 26.1.2 armor materials. Unlike 1.21.1 these are plain records consumed by
 * Item.Properties.humanoidArmor; there is no ARMOR_MATERIAL registry entry. The client renders them
 * through equipment asset definitions (assets/superbia/equipment/*.json).
 */
public final class ModArmorMaterials {
    private ModArmorMaterials() {}

    public static final ResourceKey<EquipmentAsset> SUPERBIA_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Superbia.MODID, "superbia"));
    public static final ResourceKey<EquipmentAsset> ARTIFICIAL_BEDROCK_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Superbia.MODID, "artificial_bedrock"));

    /**
     * Defenses 5/8/12/5 (boots/leggings/chestplate/helmet), enchantment value 15, netherite equip
     * sound, toughness 5. The old item's custom attribute builder ignored the material's 0.1 base
     * knockback and supplied its own 0.20/0.35/0.25/0.20 per piece. The record keeps that 0.1 as
     * metadata, while the items reproduce the old effective per-piece values explicitly.
     */
    public static final ArmorMaterial SUPERBIA = new ArmorMaterial(
            37,
            Map.of(ArmorType.BOOTS, 5, ArmorType.LEGGINGS, 8, ArmorType.CHESTPLATE, 12, ArmorType.HELMET, 5),
            15,
            SoundEvents.ARMOR_EQUIP_NETHERITE,
            5.0F,
            0.1F,
            ItemTags.REPAIRS_NETHERITE_ARMOR,
            SUPERBIA_ASSET);

    /**
     * Artificial bedrock armor: defense 4/7/10/4, toughness 3, enchantment value 20, diamond sound,
     * durability multiplier 99. Each piece gets an additional 0.2 knockback resistance in ModItems.
     */
    public static final ArmorMaterial ARTIFICIAL_BEDROCK = new ArmorMaterial(
            99,
            Map.of(ArmorType.BOOTS, 4, ArmorType.LEGGINGS, 7, ArmorType.CHESTPLATE, 10, ArmorType.HELMET, 4),
            20,
            SoundEvents.ARMOR_EQUIP_DIAMOND,
            3.0F,
            0.0F,
            ItemTags.REPAIRS_DIAMOND_ARMOR,
            ARTIFICIAL_BEDROCK_ASSET);
}
