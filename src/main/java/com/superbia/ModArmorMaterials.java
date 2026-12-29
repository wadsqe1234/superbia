package com.superbia;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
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
    public static final ResourceKey<EquipmentAsset> ARTIFICIAL_BEDROCK_HORSE_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Superbia.MODID, "artificial_bedrock_horse"));
    public static final ResourceKey<EquipmentAsset> ARTIFICIAL_BEDROCK_WOLF_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Superbia.MODID, "artificial_bedrock_wolf"));
    public static final ResourceKey<EquipmentAsset> ARTIFICIAL_BEDROCK_NAUTILUS_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Superbia.MODID, "artificial_bedrock_nautilus"));
    public static final ResourceKey<EquipmentAsset> ARTIFICIAL_BEDROCK_HARNESS_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Superbia.MODID, "artificial_bedrock_harness"));
    public static final ResourceKey<EquipmentAsset> SUPERBIA_HORSE_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Superbia.MODID, "superbia_horse"));
    public static final ResourceKey<EquipmentAsset> SUPERBIA_WOLF_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Superbia.MODID, "superbia_wolf"));
    public static final ResourceKey<EquipmentAsset> SUPERBIA_NAUTILUS_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Superbia.MODID, "superbia_nautilus"));
    public static final ResourceKey<EquipmentAsset> SUPERBIA_HARNESS_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Superbia.MODID, "superbia_harness"));

    /** Existing item tag holding artificial bedrock (repair material of the artificial bedrock series). */
    private static final TagKey<Item> ARTIFICIAL_BEDROCK_REPAIR =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Superbia.MODID, "artificial_bedrock_tool_materials"));

    /** Superbia ingot repair tag for the Superbia animal armor materials. */
    private static final TagKey<Item> SUPERBIA_REPAIR =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Superbia.MODID, "superbia_repair_materials"));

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

    /**
     * Artificial Bedrock horse armor: BODY defense 20, toughness 6, knockback resistance 0.2.
     * The horse armor template ignores the durability multiplier; the value is metadata only.
     */
    public static final ArmorMaterial ARTIFICIAL_BEDROCK_HORSE = new ArmorMaterial(
            99,
            Map.of(ArmorType.BODY, 20),
            20,
            SoundEvents.ARMOR_EQUIP_DIAMOND,
            6.0F,
            0.2F,
            ARTIFICIAL_BEDROCK_REPAIR,
            ARTIFICIAL_BEDROCK_HORSE_ASSET);

    /**
     * Artificial Bedrock wolf armor: same numbers as the vanilla armadillo-scute wolf armor
     * (BODY defense 11, toughness 0, knockback resistance 0, durability multiplier 4 -> 64);
     * only the equipment asset (texture) is replaced.
     */
    public static final ArmorMaterial ARTIFICIAL_BEDROCK_WOLF = new ArmorMaterial(
            4,
            Map.of(ArmorType.BODY, 11),
            10,
            SoundEvents.ARMOR_EQUIP_WOLF,
            0.0F,
            0.0F,
            ItemTags.REPAIRS_WOLF_ARMOR,
            ARTIFICIAL_BEDROCK_WOLF_ASSET);

    /**
     * Artificial Bedrock nautilus armor: BODY defense 20, toughness 6, knockback resistance 0.2.
     * Target {@code nautilusArmor} only consumes the BODY attributes/asset; the durability value is metadata.
     */
    public static final ArmorMaterial ARTIFICIAL_BEDROCK_NAUTILUS = new ArmorMaterial(
            99,
            Map.of(ArmorType.BODY, 20),
            20,
            SoundEvents.ARMOR_EQUIP_NAUTILUS,
            6.0F,
            0.2F,
            ARTIFICIAL_BEDROCK_REPAIR,
            ARTIFICIAL_BEDROCK_NAUTILUS_ASSET);

    /**
     * Artificial Bedrock harness: BODY defense 20, toughness 6, no knockback resistance.
     * Harness behavior (allowed entities, shearing, interaction) is installed as an Equippable in ModItems.
     */
    public static final ArmorMaterial ARTIFICIAL_BEDROCK_HARNESS = new ArmorMaterial(
            99,
            Map.of(ArmorType.BODY, 20),
            20,
            SoundEvents.HARNESS_EQUIP,
            6.0F,
            0.0F,
            ARTIFICIAL_BEDROCK_REPAIR,
            ARTIFICIAL_BEDROCK_HARNESS_ASSET);

    /** Starflow Horse Armor: BODY defense 30, toughness 20, knockback resistance 1.0 (100%). */
    public static final ArmorMaterial SUPERBIA_HORSE = new ArmorMaterial(
            37,
            Map.of(ArmorType.BODY, 30),
            15,
            SoundEvents.ARMOR_EQUIP_NETHERITE,
            20.0F,
            1.0F,
            SUPERBIA_REPAIR,
            SUPERBIA_HORSE_ASSET);

    /**
     * Stellar Hunter Wolf Armor: BODY defense 30, toughness 20, knockback resistance 0;
     * durability multiplier 37 gives the legacy 592 maximum durability (16 * 37) for display.
     */
    public static final ArmorMaterial SUPERBIA_WOLF = new ArmorMaterial(
            37,
            Map.of(ArmorType.BODY, 30),
            15,
            SoundEvents.ARMOR_EQUIP_NETHERITE,
            20.0F,
            0.0F,
            SUPERBIA_REPAIR,
            SUPERBIA_WOLF_ASSET);

    /**
     * Abyssal Elegy Nautilus Armor: BODY defense 30, toughness 20, knockback resistance 1.0 (100%).
     * Target {@code nautilusArmor} consumes the BODY attributes and equipment asset; durability is metadata.
     */
    public static final ArmorMaterial SUPERBIA_NAUTILUS = new ArmorMaterial(
            37,
            Map.of(ArmorType.BODY, 30),
            15,
            SoundEvents.ARMOR_EQUIP_NETHERITE,
            20.0F,
            1.0F,
            SUPERBIA_REPAIR,
            SUPERBIA_NAUTILUS_ASSET);

    /**
     * Galaxy Roamer Harness: BODY defense 30, toughness 20, no knockback resistance.
     * Harness behavior (allowed entities, shearing, interaction) is installed as an Equippable in ModItems.
     */
    public static final ArmorMaterial SUPERBIA_HARNESS = new ArmorMaterial(
            37,
            Map.of(ArmorType.BODY, 30),
            15,
            SoundEvents.HARNESS_EQUIP,
            20.0F,
            0.0F,
            SUPERBIA_REPAIR,
            SUPERBIA_HARNESS_ASSET);
}
