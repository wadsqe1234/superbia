package com.superbia;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.enchantment.Repairable;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Optional;

/**
 * Superbia 26-line item registry. Uses the target's specialized {@link DeferredRegister.Items}:
 * it assigns the required registry id to Item.Properties before construction. Materials, cores,
 * tools, armor, ranged weapons, machine items and the creative tab are registered here; storage
 * block and reader items are registered by the split registration classes wired in {@link Superbia}.
 */
public final class ModItems {
    private ModItems() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Superbia.MODID);

    /** 创造模式页签；当前只列出已完成迁移且已注册的物品，后续随迁移补齐其余条目。 */
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Superbia.MODID);

    public static final DeferredItem<Item> SUPERBIA_INGOT = ITEMS.registerSimpleItem(
            "superbia_ingot", props -> props.rarity(Rarity.EPIC).fireResistant()
                    .component(DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_ingot")
                                    .withStyle(ChatFormatting.RED)));

    /** 太虚本源之粒：锭的 1/9 形态（9 粒 ↔ 1 锭）。 */
    public static final DeferredItem<Item> SUPERBIA_NUGGET = ITEMS.registerSimpleItem(
            "superbia_nugget", props -> props.rarity(Rarity.EPIC).fireResistant()
                    .component(DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_nugget")
                                    .withStyle(ChatFormatting.RED)));

    /** 不稳定傲慢锭：由人造基岩、微型人造黑洞与罐中星系合成。 */
    public static final DeferredItem<Item> UNSTABLE_SUPERBIA_INGOT = ITEMS.registerSimpleItem(
            "unstable_superbia_ingot", props -> props.rarity(Rarity.EPIC).fireResistant());

    /** 罐中星系：高阶材料。 */
    public static final DeferredItem<Item> GALAXY_IN_JAR = ITEMS.registerSimpleItem(
            "galaxy_in_jar", props -> props.fireResistant().rarity(Rarity.EPIC));

    /** 人造暗物质：暗物质实验室的产物。 */
    public static final DeferredItem<Item> ARTIFICIAL_DARK_MATTER = ITEMS.registerSimpleItem(
            "artificial_dark_matter", props -> props.fireResistant().rarity(Rarity.EPIC));

    /** 本源核心：由九种核心与高阶材料无序合成的终阶材料，本身没有使用效果。 */
    public static final DeferredItem<Item> PRIDE_ORIGIN_CORE = ITEMS.registerSimpleItem(
            "pride_origin_core", props -> props.fireResistant().rarity(Rarity.EPIC));

    /** 改良型不死图腾。 */
    public static final DeferredItem<Item> ADVANCED_UNDYING_TOTEM = ITEMS.registerSimpleItem(
            "advanced_undying_totem", props -> props.stacksTo(1).rarity(Rarity.EPIC)
                    .component(DataComponents.DEATH_PROTECTION,
                            new net.minecraft.world.item.component.DeathProtection(java.util.List.of(
                                    new net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect(
                                            java.util.List.of(
                                                    new net.minecraft.world.effect.MobEffectInstance(
                                                            net.minecraft.world.effect.MobEffects.ABSORPTION, 100, 4),
                                                    new net.minecraft.world.effect.MobEffectInstance(
                                                            net.minecraft.world.effect.MobEffects.REGENERATION, 100, 4),
                                                    new net.minecraft.world.effect.MobEffectInstance(
                                                            net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 600, 0)))))));

    /** 人造基岩锻造模板。 */
    public static final DeferredItem<Item> ARTIFICIAL_BEDROCK_SMITHING_TEMPLATE = ITEMS.registerItem(
            "artificial_bedrock_smithing_template", com.superbia.item.ArtificialBedrockSmithingTemplateItem::new,
            props -> props.rarity(Rarity.EPIC).fireResistant());

    // Nine charge cores. Their ids, rarities and fire resistance match the upstream definitions.
    public static final DeferredItem<Item> PRIDE_COPPER_CORE = ITEMS.registerItem(
            "pride_copper_core", com.superbia.item.LightningCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_IRON_CORE = ITEMS.registerItem(
            "pride_iron_core", com.superbia.item.UniversalCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_GOLD_CORE = ITEMS.registerItem(
            "pride_gold_core", com.superbia.item.WealthCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_DIAMOND_CORE = ITEMS.registerItem(
            "pride_diamond_core", com.superbia.item.TreasureCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_EMERALD_CORE = ITEMS.registerItem(
            "pride_emerald_core", com.superbia.item.VillagerCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_NETHERITE_CORE = ITEMS.registerItem(
            "pride_netherite_core", com.superbia.item.MemoryCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_COAL_CORE = ITEMS.registerItem(
            "pride_coal_core", com.superbia.item.SmeltingCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_REDSTONE_CORE = ITEMS.registerItem(
            "pride_redstone_core", com.superbia.item.InspirationCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_LAPIS_CORE = ITEMS.registerItem(
            "pride_lapis_core", com.superbia.item.EnchantCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    /** 人造黑洞驱动器：单格存储盘句柄（内容存于世界数据，按盘 UUID 索引）。 */
    public static final DeferredItem<com.superbia.item.ArtificialBlackholeDriveItem> ARTIFICIAL_BLACKHOLE_DRIVE =
            ITEMS.registerItem("artificial_blackhole_drive", com.superbia.item.ArtificialBlackholeDriveItem::new,
                    props -> props.rarity(Rarity.EPIC).stacksTo(1).fireResistant()
                            .component(DataComponents.ITEM_NAME,
                                            Component.translatable("item.superbia.artificial_blackhole_drive")
                                            .withStyle(ChatFormatting.RED)));

    /** Private intelligence terminal: guide screen entry item. */
    public static final DeferredItem<com.superbia.item.PrideTerminalItem> PRIDE_TERMINAL =
            ITEMS.registerItem("pride_terminal", com.superbia.item.PrideTerminalItem::new,
                    props -> props.rarity(Rarity.EPIC).stacksTo(1));

    /** 暗物质能量护盾：EPIC、耐久336、无限耐久且隐藏该组件提示、空旗帜纹样。 */
    public static final DeferredItem<com.superbia.item.DarkMatterShieldItem> ARTIFICIAL_DARK_MATTER_SHIELD =
            ITEMS.registerItem("artificial_dark_matter_shield", com.superbia.item.DarkMatterShieldItem::new,
                    props -> props.rarity(Rarity.EPIC).durability(336)
                            .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                            .component(DataComponents.TOOLTIP_DISPLAY,
                                    TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true))
                            .delayedComponent(DataComponents.BLOCKS_ATTACKS, context -> new net.minecraft.world.item.component.BlocksAttacks(
                                    0.0F, 1.0F,
                                    java.util.List.of(new net.minecraft.world.item.component.BlocksAttacks.DamageReduction(
                                            180.0F, java.util.Optional.empty(), 0.0F, 1.0F)),
                                    new net.minecraft.world.item.component.BlocksAttacks.ItemDamageFunction(3.0F, 1.0F, 1.0F),
                                    java.util.Optional.of(context.getOrThrow(net.minecraft.tags.DamageTypeTags.BYPASSES_SHIELD)),
                                    java.util.Optional.of(net.minecraft.sounds.SoundEvents.SHIELD_BLOCK),
                                    java.util.Optional.of(net.minecraft.sounds.SoundEvents.SHIELD_BREAK)))
                            .component(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY));

    /** Artificial dark-matter trident: +26 melee, 3x thrown/riptide damage, unrestricted riptide start. */
    public static final DeferredItem<com.superbia.item.DarkMatterTridentItem> ARTIFICIAL_DARK_MATTER_TRIDENT =
            ITEMS.registerItem("artificial_dark_matter_trident", com.superbia.item.DarkMatterTridentItem::new,
                    props -> props.rarity(Rarity.EPIC).durability(250)
                            .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                            .component(DataComponents.TOOLTIP_DISPLAY,
                                    TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true))
                            .attributes(com.superbia.item.DarkMatterTridentItem.createAttributes())
                            .component(DataComponents.TOOL, net.minecraft.world.item.TridentItem.createToolProperties()));

    /** Artificial dark-matter mace: +17 melee, doubled smash bonus, smash AoE and charged wind burst. */
    public static final DeferredItem<com.superbia.item.DarkMatterMaceItem> ARTIFICIAL_DARK_MATTER_MACE =
            ITEMS.registerItem("artificial_dark_matter_mace", com.superbia.item.DarkMatterMaceItem::new,
                    props -> props.rarity(Rarity.EPIC).durability(500)
                            .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                            .component(DataComponents.TOOLTIP_DISPLAY,
                                    TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true))
                            .component(DataComponents.TOOL,
                                    net.minecraft.world.item.MaceItem.createToolProperties())
                            .attributes(com.superbia.item.DarkMatterMaceItem.createAttributes())
                            // Target ItemStack.hurtEnemy only reports weapon hits when WEAPON is present.
                            .component(DataComponents.WEAPON, new net.minecraft.world.item.component.Weapon(1)));

    /** Unstable annihilation bomb: EPIC, red display name; right-click opens the launch screen. */
    public static final DeferredItem<com.superbia.item.UnstableSuperbiaBombItem> UNSTABLE_SUPERBIA_BOMB =
            ITEMS.registerItem("unstable_superbia_bomb", com.superbia.item.UnstableSuperbiaBombItem::new,
                    props -> props.rarity(Rarity.EPIC)
                            .component(DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.unstable_superbia_bomb")
                                            .withStyle(ChatFormatting.RED)));

    /** Artificial dark-matter crossbow: no ammo required, always fires its own DarkMatterArrow. */
    public static final DeferredItem<com.superbia.item.DarkMatterCrossbowItem> ARTIFICIAL_DARK_MATTER_CROSSBOW =
            ITEMS.registerItem("artificial_dark_matter_crossbow", com.superbia.item.DarkMatterCrossbowItem::new,
                    props -> props.rarity(Rarity.EPIC).stacksTo(1).durability(465)
                            .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                            .component(DataComponents.TOOLTIP_DISPLAY,
                                    TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true))
                            .component(DataComponents.CHARGED_PROJECTILES,
                                    net.minecraft.world.item.component.ChargedProjectiles.EMPTY)
                            // Vanilla crossbow enchantability; target requires ENCHANTABLE for table rolls.
                            .enchantable(1));

    /**
     * Pride sword: netherite sword attributes (+3 baseline, -2.4 speed), fire resistant and unbreakable.
     * Target sword properties add ENCHANTABLE; removing it keeps the enchanting table unavailable.
     * The item class itself accepts anvil books via supportsEnchantment and never renders foil.
     */
    public static final DeferredItem<com.superbia.item.SuperbiaSwordItem> SUPERBIA_SWORD =
            ITEMS.registerItem("superbia_sword", com.superbia.item.SuperbiaSwordItem::new,
                    props -> props.fireResistant()
                            .sword(net.minecraft.world.item.ToolMaterial.NETHERITE, 3.0F, -2.4F)
                            // 永不可破坏 → 不需要铁砧修复：移除 .sword() 从 NETHERITE 工具材质写入的 REPAIRABLE
                            // （否则 JEI 的“铁砧”分类会按该组件列出 剑 + 下界合金锭 → 剑 的修复配方）。
                            .component(DataComponents.REPAIRABLE, (Repairable) null)
                            .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                            // 永不可破坏是设定的一部分，不在物品面板里显示“无法破坏”标签（与工具/盔甲/护盾一致）。
                            .component(DataComponents.TOOLTIP_DISPLAY,
                                    TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true))
                            .component(DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.superbia_sword").withStyle(ChatFormatting.RED))
                            // Null component entries remove the material-added ENCHANTABLE at item build.
                            .component(DataComponents.ENCHANTABLE,
                                    (net.minecraft.world.item.enchantment.Enchantable) null));

    /**
     * Dimension Rift Spear: 5 attack damage, 0.87 attack speed, unbreakable with hidden label;
     * charge matches netherite spear. Custom item subclass so both stab and charge hits reach the
     * sword-style kill arbitration ({@code SuperbiaSpearItem.hurtEnemy} backup + SpearAttackHandler).
     */
    public static final DeferredItem<com.superbia.item.SuperbiaSpearItem> SUPERBIA_SPEAR =
            ITEMS.registerItem("superbia_spear", com.superbia.item.SuperbiaSpearItem::new,
                    props -> superbiaToolProps(props, "superbia_spear")
                            .spear(ToolMaterial.NETHERITE, 1.15F, 2.0F, 0.25F, 2.5F, 9.0F, 5.5F, 5.1F, 8.75F, 4.6F)
                            .component(DataComponents.REPAIRABLE, (Repairable) null)
                            .component(DataComponents.ENCHANTABLE, null)
                            // Vanilla .spear() builds time-limited conditions from the float args; replace the
                            // component so all three windows last for the full 72000-tick hold (permanent charge).
                            .component(DataComponents.KINETIC_WEAPON, superbiaSpearKineticWeapon()));

    /**
     * Dimensional Rift Spear charge profile: damageMultiplier 2.0, delay 0.25 s (5 ticks),
     * threshold values unchanged, but the dismount / knockback / damage condition windows never
     * expire before the vanilla 72000-tick use duration ends (i.e. until right-click is released).
     */
    private static KineticWeapon superbiaSpearKineticWeapon() {
        return new KineticWeapon(
                10,                                             // contactCooldownTicks
                5,                                              // delayTicks = 0.25 s
                KineticWeapon.Condition.ofAttackerSpeed(com.superbia.item.SuperbiaSpearItem.CHARGE_DURATION_TICKS, 9.0F),
                KineticWeapon.Condition.ofAttackerSpeed(com.superbia.item.SuperbiaSpearItem.CHARGE_DURATION_TICKS, 5.1F),
                KineticWeapon.Condition.ofRelativeSpeed(com.superbia.item.SuperbiaSpearItem.CHARGE_DURATION_TICKS, 4.6F),
                0.38F,                                          // forwardMovement
                2.0F,                                           // damageMultiplier
                Optional.of(SoundEvents.SPEAR_USE),
                Optional.of(SoundEvents.SPEAR_HIT));
    }

    /** Pride bow: 500 max base damage scaled by draw, no ammo required, automatic full-draw fire. */
    public static final DeferredItem<com.superbia.item.SuperbiaBowItem> SUPERBIA_BOW =
            ITEMS.registerItem("superbia_bow", com.superbia.item.SuperbiaBowItem::new,
                    props -> props.fireResistant().durability(2031)
                            .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                            .component(DataComponents.TOOLTIP_DISPLAY,
                                    TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true))
                            .component(DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.superbia_bow").withStyle(ChatFormatting.RED))
                            .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false));

    /** Artificial bedrock bow: vanilla draw/enchant pipeline with doubled arrow base damage. */
    public static final DeferredItem<com.superbia.item.ArtificialBedrockBowItem> ARTIFICIAL_BEDROCK_BOW =
            ITEMS.registerItem("artificial_bedrock_bow", com.superbia.item.ArtificialBedrockBowItem::new,
                    props -> props.rarity(Rarity.RARE).fireResistant().durability(384 * 3).enchantable(1)
                            .component(DataComponents.REPAIRABLE,
                                    new net.minecraft.world.item.enchantment.Repairable(
                                            net.minecraft.core.HolderSet.direct(ModBlocks.ARTIFICIAL_BEDROCK_ITEM))));

    // ── Artificial bedrock armor (4/7/10/4 defense, multiplier 99, toughness 3, +20% knockback each) ──
    public static final DeferredItem<com.superbia.item.ArtificialBedrockArmorItem> ARTIFICIAL_BEDROCK_HELMET =
            ITEMS.registerItem("artificial_bedrock_helmet",
                    props -> new com.superbia.item.ArtificialBedrockArmorItem(ModArmorMaterials.ARTIFICIAL_BEDROCK,
                            ArmorType.HELMET, artificialBedrockArmorProps(props, ArmorType.HELMET)));
    public static final DeferredItem<com.superbia.item.ArtificialBedrockArmorItem> ARTIFICIAL_BEDROCK_CHESTPLATE =
            ITEMS.registerItem("artificial_bedrock_chestplate",
                    props -> new com.superbia.item.ArtificialBedrockArmorItem(ModArmorMaterials.ARTIFICIAL_BEDROCK,
                            ArmorType.CHESTPLATE, artificialBedrockArmorProps(props, ArmorType.CHESTPLATE)));
    public static final DeferredItem<com.superbia.item.ArtificialBedrockArmorItem> ARTIFICIAL_BEDROCK_LEGGINGS =
            ITEMS.registerItem("artificial_bedrock_leggings",
                    props -> new com.superbia.item.ArtificialBedrockArmorItem(ModArmorMaterials.ARTIFICIAL_BEDROCK,
                            ArmorType.LEGGINGS, artificialBedrockArmorProps(props, ArmorType.LEGGINGS)));
    public static final DeferredItem<com.superbia.item.ArtificialBedrockArmorItem> ARTIFICIAL_BEDROCK_BOOTS =
            ITEMS.registerItem("artificial_bedrock_boots",
                    props -> new com.superbia.item.ArtificialBedrockArmorItem(ModArmorMaterials.ARTIFICIAL_BEDROCK,
                            ArmorType.BOOTS, artificialBedrockArmorProps(props, ArmorType.BOOTS)));

    // ── Superbia armor (5/12/8/5 defense, multiplier 37, toughness 5, enchant value 15) ──
    public static final DeferredItem<com.superbia.item.SuperbiaArmorItem> SUPERBIA_HELMET =
            ITEMS.registerItem("superbia_helmet",
                    props -> new com.superbia.item.SuperbiaArmorItem(ModArmorMaterials.SUPERBIA,
                            ArmorType.HELMET, superbiaArmorProps(props, ArmorType.HELMET, 0.20D)));
    public static final DeferredItem<com.superbia.item.SuperbiaArmorItem> SUPERBIA_CHESTPLATE =
            ITEMS.registerItem("superbia_chestplate",
                    props -> new com.superbia.item.SuperbiaArmorItem(ModArmorMaterials.SUPERBIA,
                            ArmorType.CHESTPLATE, superbiaArmorProps(props, ArmorType.CHESTPLATE, 0.35D)));
    public static final DeferredItem<com.superbia.item.SuperbiaArmorItem> SUPERBIA_LEGGINGS =
            ITEMS.registerItem("superbia_leggings",
                    props -> new com.superbia.item.SuperbiaArmorItem(ModArmorMaterials.SUPERBIA,
                            ArmorType.LEGGINGS, superbiaArmorProps(props, ArmorType.LEGGINGS, 0.25D)));
    public static final DeferredItem<com.superbia.item.SuperbiaArmorItem> SUPERBIA_BOOTS =
            ITEMS.registerItem("superbia_boots",
                    props -> new com.superbia.item.SuperbiaArmorItem(ModArmorMaterials.SUPERBIA,
                            ArmorType.BOOTS, superbiaArmorProps(props, ArmorType.BOOTS, 0.20D)));

    // ── Animal armor (R2): vanilla horse/wolf armor pipeline with custom equipment assets ──
    /** Artificial Bedrock horse armor: 20 armor, 6 toughness, 20% knockback resistance. */
    public static final DeferredItem<Item> ARTIFICIAL_BEDROCK_HORSE_ARMOR = ITEMS.registerSimpleItem(
            "artificial_bedrock_horse_armor",
            props -> props.rarity(Rarity.RARE).fireResistant()
                    .horseArmor(ModArmorMaterials.ARTIFICIAL_BEDROCK_HORSE)
                    .component(DataComponents.REPAIRABLE, (Repairable) null));

    /** Artificial Bedrock wolf armor: vanilla armadillo-scute attributes (11 armor, 64 max durability), unbreakable. */
    public static final DeferredItem<Item> ARTIFICIAL_BEDROCK_WOLF_ARMOR = ITEMS.registerSimpleItem(
            "artificial_bedrock_wolf_armor",
            props -> props.rarity(Rarity.RARE).fireResistant()
                    .wolfArmor(ModArmorMaterials.ARTIFICIAL_BEDROCK_WOLF)
                    // 永不可破坏 → 不保留 wolfArmor() 写入的修复材料，避免铁砧/ JEI 列出修复配方。
                    .component(DataComponents.REPAIRABLE, (Repairable) null)
                    .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                    .component(DataComponents.TOOLTIP_DISPLAY,
                            TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true)));

    // ── Artificial bedrock 26-only equipment: spear, nautilus armor, harness ──
    /** Artificial bedrock spear: 10 attack damage, 0.87 attack speed, 4683 durability. */
    public static final DeferredItem<Item> ARTIFICIAL_BEDROCK_SPEAR = ITEMS.registerSimpleItem(
            "artificial_bedrock_spear",
            props -> props.rarity(Rarity.RARE).fireResistant()
                    .spear(ModTiers.ARTIFICIAL_BEDROCK_SPEAR,
                            1.15F, 1.4F, 0.35F, 2.5F, 9.0F, 5.5F, 5.1F, 8.75F, 4.6F));

    /** Artificial bedrock nautilus armor: 20 armor, 6 toughness, 20% knockback resistance. */
    public static final DeferredItem<Item> ARTIFICIAL_BEDROCK_NAUTILUS_ARMOR = ITEMS.registerSimpleItem(
            "artificial_bedrock_nautilus_armor",
            props -> props.rarity(Rarity.RARE).fireResistant()
                    .nautilusArmor(ModArmorMaterials.ARTIFICIAL_BEDROCK_NAUTILUS));

    /** Artificial bedrock harness: 20 armor, 6 toughness, vanilla harness behavior, cannot be dyed. */
    public static final DeferredItem<Item> ARTIFICIAL_BEDROCK_HARNESS = ITEMS.registerSimpleItem(
            "artificial_bedrock_harness",
            props -> props.rarity(Rarity.RARE).fireResistant().stacksTo(1)
                    .attributes(ModArmorMaterials.ARTIFICIAL_BEDROCK_HARNESS.createAttributes(ArmorType.BODY))
                    .component(DataComponents.EQUIPPABLE, artificialBedrockHarnessEquippable()));

    /** Vanilla harness Equippable behavior with the Artificial Bedrock equipment asset (fixed, non-dyeable). */
    private static Equippable artificialBedrockHarnessEquippable() {
        return harnessEquippable(ModArmorMaterials.ARTIFICIAL_BEDROCK_HARNESS_ASSET);
    }

    /** Vanilla harness Equippable behavior with the Superbia equipment asset. */
    private static Equippable superbiaHarnessEquippable() {
        return harnessEquippable(ModArmorMaterials.SUPERBIA_HARNESS_ASSET);
    }

    private static Equippable harnessEquippable(ResourceKey<EquipmentAsset> asset) {
        var entityGetter = BuiltInRegistries.acquireBootstrapRegistrationLookup(BuiltInRegistries.ENTITY_TYPE);
        return Equippable.builder(EquipmentSlot.BODY)
                .setEquipSound(SoundEvents.HARNESS_EQUIP)
                .setAsset(asset)
                .setAllowedEntities(entityGetter.getOrThrow(EntityTypeTags.CAN_EQUIP_HARNESS))
                .setEquipOnInteract(true)
                .setCanBeSheared(true)
                .setShearingSound(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.HARNESS_UNEQUIP))
                .build();
    }

    /** Starflow Horse Armor: 30 armor, 20 toughness, 100% knockback resistance; red display name. */
    public static final DeferredItem<Item> SUPERBIA_HORSE_ARMOR = ITEMS.registerSimpleItem(
            "superbia_horse_armor",
            props -> props.rarity(Rarity.EPIC).fireResistant()
                    .horseArmor(ModArmorMaterials.SUPERBIA_HORSE)
                    .component(DataComponents.REPAIRABLE, (Repairable) null)
                    .component(DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_horse_armor")
                                    .withStyle(ChatFormatting.RED)));

    /** Stellar Hunter Wolf Armor: 30 armor, 20 toughness, infinite durability (592 displayed max); red display name. */
    public static final DeferredItem<Item> SUPERBIA_WOLF_ARMOR = ITEMS.registerSimpleItem(
            "superbia_wolf_armor",
            props -> props.rarity(Rarity.EPIC).fireResistant()
                    .wolfArmor(ModArmorMaterials.SUPERBIA_WOLF)
                    // 永不可破坏 → 不保留 wolfArmor() 写入的修复材料，避免铁砧/ JEI 列出修复配方。
                    .component(DataComponents.REPAIRABLE, (Repairable) null)
                    .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                    .component(DataComponents.TOOLTIP_DISPLAY,
                            TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true))
                    .component(DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_wolf_armor")
                                    .withStyle(ChatFormatting.RED)));

    /** Abyssal Elegy Nautilus Armor: 30 armor, 20 toughness, 100% knockback resistance; red display name. */
    public static final DeferredItem<Item> SUPERBIA_NAUTILUS_ARMOR = ITEMS.registerSimpleItem(
            "superbia_nautilus_armor",
            props -> props.rarity(Rarity.EPIC).fireResistant()
                    .nautilusArmor(ModArmorMaterials.SUPERBIA_NAUTILUS)
                    .component(DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_nautilus_armor")
                                    .withStyle(ChatFormatting.RED)));

    /** Galaxy Roamer Harness: 30 armor, 20 toughness, vanilla harness behavior; red display name. */
    public static final DeferredItem<Item> SUPERBIA_HARNESS = ITEMS.registerSimpleItem(
            "superbia_harness",
            props -> props.rarity(Rarity.EPIC).fireResistant().stacksTo(1)
                    .attributes(ModArmorMaterials.SUPERBIA_HARNESS.createAttributes(ArmorType.BODY))
                    .component(DataComponents.EQUIPPABLE, superbiaHarnessEquippable())
                    .component(DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_harness")
                                    .withStyle(ChatFormatting.RED)));

    private static Item.Properties applyArmorAttributes(Item.Properties props, ArmorMaterial material,
                                                        ArmorType type, double knockbackBoost, Identifier knockbackId) {
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(type.getSlot());
        var builder = ItemAttributeModifiers.builder();
        builder.add(Attributes.ARMOR, new AttributeModifier(
                        Identifier.fromNamespaceAndPath(Superbia.MODID, "base_armor_" + type.getName()),
                        material.defense().get(type), AttributeModifier.Operation.ADD_VALUE), group);
        if (material.toughness() > 0.0F) {
            builder.add(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(
                            Identifier.fromNamespaceAndPath(Superbia.MODID, "base_toughness_" + type.getName()),
                            material.toughness(), AttributeModifier.Operation.ADD_VALUE), group);
        }
        if (knockbackBoost > 0.0D) {
            builder.add(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(
                    knockbackId, knockbackBoost, AttributeModifier.Operation.ADD_VALUE), group);
        }
        return props.attributes(builder.build());
    }

    private static Item.Properties artificialBedrockArmorProps(Item.Properties props, ArmorType type) {
        ArmorMaterial material = ModArmorMaterials.ARTIFICIAL_BEDROCK;
        props.rarity(Rarity.RARE).fireResistant().stacksTo(1)
                .humanoidArmor(material, type)
                // Use the deferred holder itself: resolving .get() during registration is too early.
                .component(DataComponents.REPAIRABLE,
                        new Repairable(HolderSet.direct(ModBlocks.ARTIFICIAL_BEDROCK_ITEM)));
        return applyArmorAttributes(props, material, type, 0.2D,
                Identifier.fromNamespaceAndPath(Superbia.MODID, "artificial_bedrock_knockback_resistance"));
    }

    private static Item.Properties superbiaArmorProps(Item.Properties props, ArmorType type, double knockbackBoost) {
        ArmorMaterial material = ModArmorMaterials.SUPERBIA;
        props.rarity(Rarity.EPIC).fireResistant().stacksTo(1)
                .durability(type.getDurability(material.durability()))
                .component(DataComponents.EQUIPPABLE, Equippable.builder(type.getSlot())
                        .setEquipSound(material.equipSound()).setAsset(material.assetId()).build())
                // 永不可破坏 → 不写 REPAIRABLE 修复材料（旧迁移值 SUPERBIA_INGOT 会让 JEI“铁砧”分类列出修复配方）。
                .component(DataComponents.REPAIRABLE, (Repairable) null)
                .component(DataComponents.ITEM_NAME,
                        Component.translatable("item.superbia.superbia_" + type.getName()).withStyle(ChatFormatting.RED))
                .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                .component(DataComponents.TOOLTIP_DISPLAY,
                        TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true));
        // Deliberately no ENCHANTABLE component: upstream forbids enchanting-table use.
        return applyArmorAttributes(props, material, type, knockbackBoost,
                Identifier.fromNamespaceAndPath(Superbia.MODID, "knockback_" + type.getName()));
    }

    /**
     * 地壳崩坏之镐：目标 ToolMaterial.NETHERITE 通过 pickaxe 组件生成工具属性与基础数值，
     * 随后移除 ENCHANTABLE（旧实现禁止附魔台）；瞬间挖掘/范围平面逻辑在自定义 Item 钩子中。
     */
    public static final DeferredItem<com.superbia.item.SuperbiaPickaxeItem> SUPERBIA_PICKAXE =
            ITEMS.registerItem("superbia_pickaxe", com.superbia.item.SuperbiaPickaxeItem::new,
                    props -> superbiaToolProps(props, "superbia_pickaxe")
                            .pickaxe(ToolMaterial.NETHERITE, 21.0F, -2.8F)
                            // 永不可破坏 → 移除工具材质写入的 REPAIRABLE（同上，避免 JEI 铁砧分类列出修复配方）。
                            .component(DataComponents.REPAIRABLE, (Repairable) null)
                            .component(DataComponents.ENCHANTABLE, null));

    private static Item.Properties superbiaToolProps(Item.Properties props, String toolName) {
        return props.fireResistant()
                .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                .component(DataComponents.TOOLTIP_DISPLAY,
                        TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true))
                .component(DataComponents.ITEM_NAME,
                        Component.translatable("item.superbia." + toolName).withStyle(ChatFormatting.RED));
    }

    // ── Artificial bedrock equipment: durability 4683, speed 9.5, attack bonus +3, enchantability 20 ──
    /** Target swords are component-built items (the old SwordItem class is gone). */
    public static final DeferredItem<Item> ARTIFICIAL_BEDROCK_SWORD = ITEMS.registerSimpleItem(
            "artificial_bedrock_sword", props -> props.rarity(Rarity.RARE).fireResistant()
                    .sword(ModTiers.ARTIFICIAL_BEDROCK, 9.0F, -2.4F));

    public static final DeferredItem<Item> ARTIFICIAL_BEDROCK_PICKAXE = ITEMS.registerSimpleItem(
            "artificial_bedrock_pickaxe", props -> props.rarity(Rarity.RARE).fireResistant()
                    .pickaxe(ModTiers.ARTIFICIAL_BEDROCK, 5.0F, -2.8F));

    public static final DeferredItem<net.minecraft.world.item.AxeItem> ARTIFICIAL_BEDROCK_AXE =
            ITEMS.registerItem("artificial_bedrock_axe",
                    props -> new net.minecraft.world.item.AxeItem(ModTiers.ARTIFICIAL_BEDROCK, 13.0F, -3.0F, props),
                    props -> props.rarity(Rarity.RARE).fireResistant());

    public static final DeferredItem<net.minecraft.world.item.ShovelItem> ARTIFICIAL_BEDROCK_SHOVEL =
            ITEMS.registerItem("artificial_bedrock_shovel",
                    props -> new net.minecraft.world.item.ShovelItem(ModTiers.ARTIFICIAL_BEDROCK, 6.0F, -3.0F, props),
                    props -> props.rarity(Rarity.RARE).fireResistant());

    public static final DeferredItem<net.minecraft.world.item.HoeItem> ARTIFICIAL_BEDROCK_HOE =
            ITEMS.registerItem("artificial_bedrock_hoe",
                    props -> new net.minecraft.world.item.HoeItem(ModTiers.ARTIFICIAL_BEDROCK, -1.0F, 0.0F, props),
                    props -> props.rarity(Rarity.RARE).fireResistant());

    /** 大地重塑之铲：组件工具，保留瞬间挖掘、无视等级、13×13平面与默认 flatten/douse。 */
    public static final DeferredItem<com.superbia.item.SuperbiaShovelItem> SUPERBIA_SHOVEL =
            ITEMS.registerItem("superbia_shovel", com.superbia.item.SuperbiaShovelItem::new,
                    props -> superbiaToolProps(props, "superbia_shovel")
                            .shovel(ToolMaterial.NETHERITE, 22.0F, -3.0F)
                            .component(DataComponents.REPAIRABLE, (Repairable) null)
                            .component(DataComponents.ENCHANTABLE, null));

    /** 绿洲再临之锄：瞬间挖掘 + Shift/右键催生，普通右键保留目标默认耕地动作。 */
    public static final DeferredItem<com.superbia.item.SuperbiaHoeItem> SUPERBIA_HOE =
            ITEMS.registerItem("superbia_hoe", com.superbia.item.SuperbiaHoeItem::new,
                    props -> superbiaToolProps(props, "superbia_hoe")
                            .hoe(ToolMaterial.NETHERITE, 16.0F, 0.0F)
                            .component(DataComponents.REPAIRABLE, (Repairable) null)
                            .component(DataComponents.ENCHANTABLE, null));

    /** 生命凋落之斧：瞬间挖掘/无视等级、一键砍树、Shift切换；非Shift右键保留目标默认斧动作。 */
    public static final DeferredItem<com.superbia.item.SuperbiaAxeItem> SUPERBIA_AXE =
            ITEMS.registerItem("superbia_axe", com.superbia.item.SuperbiaAxeItem::new,
                    props -> superbiaToolProps(props, "superbia_axe")
                            .axe(ToolMaterial.NETHERITE, 25.0F, -3.0F)
                            .component(DataComponents.REPAIRABLE, (Repairable) null)
                            .component(DataComponents.ENCHANTABLE, null));

    /** 微型人造黑洞：雪球式投掷物，命中后展开黑洞牵引生物与掉落物5秒。 */
    public static final DeferredItem<com.superbia.item.TinyBlackholeItem> TINY_BLACKHOLE =
            ITEMS.registerItem("tiny_artificial_blackhole", com.superbia.item.TinyBlackholeItem::new,
                    props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = CREATIVE_TABS.register(
            "main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.superbia"))
                    .icon(() -> new ItemStack(SUPERBIA_INGOT.get()))
                    .displayItems((params, output) -> {
                        // Functional items migrated so far.
                        output.accept(PRIDE_TERMINAL.get());
                        output.accept(ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get());
                        output.accept(ModBlocks.PRIDE_COMPRESSOR_ITEM.get());
                        output.accept(ModBlocks.DARK_MATTER_LAB_ITEM.get());
            output.accept(ModBlocks.ORIGIN_ANALYST_ITEM.get());
            output.accept(ModBlocks.NETHER_PRESSURE_CORE_ITEM.get());
            output.accept(com.superbia.block.DriveArrayRegistrations.ITEM.get());
            output.accept(ARTIFICIAL_BLACKHOLE_DRIVE.get());
            output.accept(com.superbia.block.ReaderRegistrations.ITEM.get());
            output.accept(com.superbia.block.ReaderRegistrations.MOBILE_READER.get());
            output.accept(com.superbia.block.InterfaceRegistrations.ITEM.get());
                        // Raw materials and the nine charge cores.
                        output.accept(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get());
                        output.accept(TINY_BLACKHOLE.get());
                        output.accept(ARTIFICIAL_DARK_MATTER.get());
                        output.accept(PRIDE_COPPER_CORE.get());
                        output.accept(PRIDE_IRON_CORE.get());
                        output.accept(PRIDE_GOLD_CORE.get());
                        output.accept(PRIDE_DIAMOND_CORE.get());
                        output.accept(PRIDE_EMERALD_CORE.get());
                        output.accept(PRIDE_NETHERITE_CORE.get());
                        output.accept(PRIDE_COAL_CORE.get());
                        output.accept(PRIDE_REDSTONE_CORE.get());
                        output.accept(PRIDE_LAPIS_CORE.get());
                        output.accept(GALAXY_IN_JAR.get());
                        output.accept(UNSTABLE_SUPERBIA_INGOT.get());
                        output.accept(PRIDE_ORIGIN_CORE.get());
                        output.accept(SUPERBIA_INGOT.get());
                        output.accept(SUPERBIA_NUGGET.get());
                        output.accept(ModBlocks.SUPERBIA_BLOCK_ITEM.get());
                        output.accept(ADVANCED_UNDYING_TOTEM.get());
                        // Migrated smithing template and dark-matter shield.
                        output.accept(ARTIFICIAL_BEDROCK_SMITHING_TEMPLATE.get());
                        output.accept(ARTIFICIAL_BEDROCK_SWORD.get());
                        output.accept(ARTIFICIAL_BEDROCK_SPEAR.get());
                        output.accept(ARTIFICIAL_BEDROCK_BOW.get());
                        output.accept(ARTIFICIAL_BEDROCK_PICKAXE.get());
                        output.accept(ARTIFICIAL_BEDROCK_AXE.get());
                        output.accept(ARTIFICIAL_BEDROCK_SHOVEL.get());
                        output.accept(ARTIFICIAL_BEDROCK_HOE.get());
                        output.accept(ARTIFICIAL_BEDROCK_HELMET.get());
                        output.accept(ARTIFICIAL_BEDROCK_CHESTPLATE.get());
                        output.accept(ARTIFICIAL_BEDROCK_LEGGINGS.get());
                        output.accept(ARTIFICIAL_BEDROCK_BOOTS.get());
                        output.accept(ARTIFICIAL_BEDROCK_HORSE_ARMOR.get());
                        output.accept(ARTIFICIAL_BEDROCK_WOLF_ARMOR.get());
                        output.accept(ARTIFICIAL_BEDROCK_NAUTILUS_ARMOR.get());
                        output.accept(ARTIFICIAL_BEDROCK_HARNESS.get());
                        output.accept(ARTIFICIAL_DARK_MATTER_SHIELD.get());
                        output.accept(ARTIFICIAL_DARK_MATTER_TRIDENT.get());
                        output.accept(ARTIFICIAL_DARK_MATTER_CROSSBOW.get());
                        output.accept(ARTIFICIAL_DARK_MATTER_MACE.get());
                        output.accept(UNSTABLE_SUPERBIA_BOMB.get());
                        output.accept(SUPERBIA_SWORD.get());
                        output.accept(SUPERBIA_SPEAR.get());
                        output.accept(SUPERBIA_BOW.get());
                        output.accept(SUPERBIA_PICKAXE.get());
                        output.accept(SUPERBIA_AXE.get());
                        output.accept(SUPERBIA_SHOVEL.get());
                        output.accept(SUPERBIA_HOE.get());
                        output.accept(SUPERBIA_HELMET.get());
                        output.accept(SUPERBIA_CHESTPLATE.get());
                        output.accept(SUPERBIA_LEGGINGS.get());
                        output.accept(SUPERBIA_BOOTS.get());
                        // Superbia animal armors: after the full Superbia armor set, last in the tab.
                        output.accept(SUPERBIA_HORSE_ARMOR.get());
                        output.accept(SUPERBIA_WOLF_ARMOR.get());
                        output.accept(SUPERBIA_NAUTILUS_ARMOR.get());
                        output.accept(SUPERBIA_HARNESS.get());
                    })
                    .build());
}
