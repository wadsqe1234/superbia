package com.superbia;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TridentItem;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Superbia 的物品注册。
 *
 * 签名来源：build/moddev/artifacts/neoforge-21.1.249-sources.jar 反编译源码，逐个核对。
 *   - {@code SwordItem(Tier, Item.Properties)} + {@code SwordItem.createAttributes(Tier, float, float)}
 *   - {@code ArmorItem(Holder<ArmorMaterial>, ArmorItem.Type, Item.Properties)}
 *   - {@code Item.Properties#stacksTo/durability/rarity/fireResistant/attributes}
 *
 * 注意：傲慢盔甲使用数据驱动的 {@link ModArmorMaterials#SUPERBIA} 材质；人造基岩装备使用
 * {@link ModArmorMaterials#ARTIFICIAL_BEDROCK}。物品 id 与贴图/模型名必须一致，
 * 否则会静默变成紫黑方块（missing texture）。
 */
public final class ModItems {
    private ModItems() {}

    /** 物品与方块的注册表：必须 register(modBus)，见 {@link Superbia} 构造器。 */
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, Superbia.MODID);

    /** 创造模式物品栏页签。 */
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Superbia.MODID);

    /** 下界合金的耐久倍率（与 {@code ArmorMaterials.NETHERITE} 一致）。 */
    private static final int NETHERITE_DURABILITY_MULTIPLIER = 37;

    /** 地壳崩坏之镐：下界合金镐的数值基底，配色换成我们的，镐头带白色闪烁 + 星流。 */
    public static final DeferredHolder<Item, PickaxeItem> SUPERBIA_PICKAXE = ITEMS.register(
            "superbia_pickaxe",
            () -> new com.superbia.item.SuperbiaPickaxeItem(
                    Tiers.NETHERITE,
                    new Item.Properties()
                            .fireResistant()
                            // 耐久由 TieredItem 自动取 Tier.getUses() = 2031（与下界合金镐一致），
                            // 再用 UNBREAKABLE 保证永不消耗
                            .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                                    new net.minecraft.world.item.component.Unbreakable(false))
                            .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.superbia_pickaxe")
                                            .withStyle(net.minecraft.ChatFormatting.RED))
                            // 攻击伤害：下界合金镐的 1.0 + 20 → 参数 21.0（Tier 加成 +4，面板合计 26）
                            .attributes(PickaxeItem.createAttributes(Tiers.NETHERITE, 21.0F, -2.8F))));

    /** 地壳崩坏之斧：下界合金斧数值基底 + 斧刃闪烁与星空叠加。 */
    public static final DeferredHolder<Item, AxeItem> SUPERBIA_AXE = ITEMS.register(
            "superbia_axe",
            () -> new com.superbia.item.SuperbiaAxeItem(
                    Tiers.NETHERITE,
                    new Item.Properties()
                            .fireResistant()
                            .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                                    new net.minecraft.world.item.component.Unbreakable(false))
                            .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.superbia_axe")
                                            .withStyle(net.minecraft.ChatFormatting.RED))
                            // 攻击伤害：下界合金斧的 5.0 + 20 → 参数 25.0（Tier 加成 +4，面板合计 30）
                            .attributes(AxeItem.createAttributes(Tiers.NETHERITE, 25.0F, -3.0F))));

    /** 大地重塑之铲：下界合金铲数值基底 + 铲头闪烁与星空叠加。 */
    public static final DeferredHolder<Item, ShovelItem> SUPERBIA_SHOVEL = ITEMS.register(
            "superbia_shovel",
            () -> new com.superbia.item.SuperbiaShovelItem(
                    Tiers.NETHERITE,
                    new Item.Properties()
                            .fireResistant()
                            .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                                    new net.minecraft.world.item.component.Unbreakable(false))
                            .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.superbia_shovel")
                                            .withStyle(net.minecraft.ChatFormatting.RED))
                            // 攻击伤害：下界合金铲的 1.5 + 20.5 → 参数 22.0（Tier 加成 +4，面板合计 27）
                            .attributes(ShovelItem.createAttributes(Tiers.NETHERITE, 22.0F, -3.0F))));

    /** 绿洲再临之锄：下界合金锄数值基底 + 锄刃闪烁与星空叠加。 */
    public static final DeferredHolder<Item, HoeItem> SUPERBIA_HOE = ITEMS.register(
            "superbia_hoe",
            () -> new com.superbia.item.SuperbiaHoeItem(
                    Tiers.NETHERITE,
                    new Item.Properties()
                            .fireResistant()
                            .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                                    new net.minecraft.world.item.component.Unbreakable(false))
                            .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.superbia_hoe")
                                            .withStyle(net.minecraft.ChatFormatting.RED))
                            // 攻击伤害：下界合金锄的 -4.0 + 20 → 参数 16.0（Tier 加成 +4，面板合计 21）
                            .attributes(HoeItem.createAttributes(Tiers.NETHERITE, 16.0F, 0.0F))));

    /** 傲慢之弓：2 倍拉弓速度、无需箭矢、按住右键自动连射。 */
    public static final DeferredHolder<Item, BowItem> SUPERBIA_BOW = ITEMS.register(
            "superbia_bow",
            () -> new com.superbia.item.SuperbiaBowItem(
                    new Item.Properties()
                            .fireResistant()
                            .durability(2031)
                            .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                                    new net.minecraft.world.item.component.Unbreakable(false))
                            .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.superbia_bow")
                                            .withStyle(net.minecraft.ChatFormatting.RED))));

    // ── 人造基岩装备（耐久 3 倍 / 攻击 2 倍 / 附魔性 20；配方暂缺） ─────────
    public static final DeferredHolder<Item, SwordItem> ARTIFICIAL_BEDROCK_SWORD = ITEMS.register(
            "artificial_bedrock_sword",
            () -> new SwordItem(ModTiers.ARTIFICIAL_BEDROCK,
                    new Item.Properties().rarity(Rarity.RARE).fireResistant()
                            .attributes(SwordItem.createAttributes(ModTiers.ARTIFICIAL_BEDROCK, 9.0F, -2.4F))));

    public static final DeferredHolder<Item, PickaxeItem> ARTIFICIAL_BEDROCK_PICKAXE = ITEMS.register(
            "artificial_bedrock_pickaxe",
            () -> new PickaxeItem(ModTiers.ARTIFICIAL_BEDROCK,
                    new Item.Properties().rarity(Rarity.RARE).fireResistant()
                            .attributes(PickaxeItem.createAttributes(ModTiers.ARTIFICIAL_BEDROCK, 5.0F, -2.8F))));

    public static final DeferredHolder<Item, AxeItem> ARTIFICIAL_BEDROCK_AXE = ITEMS.register(
            "artificial_bedrock_axe",
            () -> new AxeItem(ModTiers.ARTIFICIAL_BEDROCK,
                    new Item.Properties().rarity(Rarity.RARE).fireResistant()
                            .attributes(AxeItem.createAttributes(ModTiers.ARTIFICIAL_BEDROCK, 13.0F, -3.0F))));

    public static final DeferredHolder<Item, ShovelItem> ARTIFICIAL_BEDROCK_SHOVEL = ITEMS.register(
            "artificial_bedrock_shovel",
            () -> new ShovelItem(ModTiers.ARTIFICIAL_BEDROCK,
                    new Item.Properties().rarity(Rarity.RARE).fireResistant()
                            .attributes(ShovelItem.createAttributes(ModTiers.ARTIFICIAL_BEDROCK, 6.0F, -3.0F))));

    public static final DeferredHolder<Item, HoeItem> ARTIFICIAL_BEDROCK_HOE = ITEMS.register(
            "artificial_bedrock_hoe",
            () -> new HoeItem(ModTiers.ARTIFICIAL_BEDROCK,
                    new Item.Properties().rarity(Rarity.RARE).fireResistant()
                            .attributes(HoeItem.createAttributes(ModTiers.ARTIFICIAL_BEDROCK, -1.0F, 0.0F))));

    public static final DeferredHolder<Item, com.superbia.item.ArtificialBedrockBowItem> ARTIFICIAL_BEDROCK_BOW =
            ITEMS.register("artificial_bedrock_bow",
                    () -> new com.superbia.item.ArtificialBedrockBowItem(
                            new Item.Properties().rarity(Rarity.RARE).fireResistant().durability(384 * 3)));

    public static final DeferredHolder<Item, ArmorItem> ARTIFICIAL_BEDROCK_HELMET = ITEMS.register(
            "artificial_bedrock_helmet",
            () -> new com.superbia.item.ArtificialBedrockArmorItem(ModArmorMaterials.ARTIFICIAL_BEDROCK,
                    ArmorItem.Type.HELMET,
                    new Item.Properties().rarity(Rarity.RARE).fireResistant()
                            .durability(ArmorItem.Type.HELMET.getDurability(99))));

    public static final DeferredHolder<Item, ArmorItem> ARTIFICIAL_BEDROCK_CHESTPLATE = ITEMS.register(
            "artificial_bedrock_chestplate",
            () -> new com.superbia.item.ArtificialBedrockArmorItem(ModArmorMaterials.ARTIFICIAL_BEDROCK,
                    ArmorItem.Type.CHESTPLATE,
                    new Item.Properties().rarity(Rarity.RARE).fireResistant()
                            .durability(ArmorItem.Type.CHESTPLATE.getDurability(99))));

    public static final DeferredHolder<Item, ArmorItem> ARTIFICIAL_BEDROCK_LEGGINGS = ITEMS.register(
            "artificial_bedrock_leggings",
            () -> new com.superbia.item.ArtificialBedrockArmorItem(ModArmorMaterials.ARTIFICIAL_BEDROCK,
                    ArmorItem.Type.LEGGINGS,
                    new Item.Properties().rarity(Rarity.RARE).fireResistant()
                            .durability(ArmorItem.Type.LEGGINGS.getDurability(99))));

    public static final DeferredHolder<Item, ArmorItem> ARTIFICIAL_BEDROCK_BOOTS = ITEMS.register(
            "artificial_bedrock_boots",
            () -> new com.superbia.item.ArtificialBedrockArmorItem(ModArmorMaterials.ARTIFICIAL_BEDROCK,
                    ArmorItem.Type.BOOTS,
                    new Item.Properties().rarity(Rarity.RARE).fireResistant()
                            .durability(ArmorItem.Type.BOOTS.getDurability(99))));

    /** 人造基岩马铠：钻石马铠 + 人造基岩 + 人造基岩锻造模板；20 护甲 / 6 韧性 / 20% 击退抗性。 */
    public static final DeferredHolder<Item, AnimalArmorItem> ARTIFICIAL_BEDROCK_HORSE_ARMOR = ITEMS.register(
            "artificial_bedrock_horse_armor",
            () -> new com.superbia.item.TexturedAnimalArmorItem(
                    ModArmorMaterials.ARTIFICIAL_BEDROCK_HORSE, AnimalArmorItem.BodyType.EQUESTRIAN,
                    ResourceLocation.fromNamespaceAndPath(Superbia.MODID,
                            "textures/entity/horse/armor/horse_armor_artificial_bedrock.png"),
                    new Item.Properties().rarity(Rarity.RARE).fireResistant().stacksTo(1)));

    /**
     * 人造基岩狼铠：狼铠 + 人造基岩 + 人造基岩锻造模板；沿用原版狼铠的 ARMADILLO 属性
     * （BODY 护甲 11 / 韧性 0 / 击退抗性 0），仅额外赋予无限耐久（保留原版 64 上限供显示/同步）。
     */
    public static final DeferredHolder<Item, AnimalArmorItem> ARTIFICIAL_BEDROCK_WOLF_ARMOR = ITEMS.register(
            "artificial_bedrock_wolf_armor",
            () -> new com.superbia.item.TexturedAnimalArmorItem(
                    net.minecraft.world.item.ArmorMaterials.ARMADILLO, AnimalArmorItem.BodyType.CANINE,
                    ResourceLocation.fromNamespaceAndPath(Superbia.MODID,
                            "textures/entity/wolf/wolf_armor_artificial_bedrock.png"),
                    new Item.Properties().rarity(Rarity.RARE).fireResistant().stacksTo(1)
                            .durability(ArmorItem.Type.BODY.getDurability(4))
                            .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                                    new net.minecraft.world.item.component.Unbreakable(false))));

    // ── 傲慢系列坐骑/伙伴护甲（配方另行决定；穿戴者由 SuperbiaAnimalArmorGuard 取消受伤害事件） ──
    /** 星海奔流马铠：BODY 护甲30 / 韧性20 / 击退抗性100%；红名；终身不损坏沿用原版马铠通道。 */
    public static final DeferredHolder<Item, AnimalArmorItem> SUPERBIA_HORSE_ARMOR = ITEMS.register(
            "superbia_horse_armor",
            () -> new com.superbia.item.TexturedAnimalArmorItem(
                    ModArmorMaterials.SUPERBIA_HORSE, AnimalArmorItem.BodyType.EQUESTRIAN,
                    ResourceLocation.fromNamespaceAndPath(Superbia.MODID,
                            "textures/entity/horse/armor/horse_armor_superbia.png"),
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant().stacksTo(1)
                            .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.superbia_horse_armor")
                                            .withStyle(net.minecraft.ChatFormatting.RED))));

    /** 恒星猎手狼铠：BODY 护甲30 / 韧性20，红名；无限耐久（保留592最大耐久供显示/读取）。 */
    public static final DeferredHolder<Item, AnimalArmorItem> SUPERBIA_WOLF_ARMOR = ITEMS.register(
            "superbia_wolf_armor",
            () -> new com.superbia.item.TexturedAnimalArmorItem(
                    ModArmorMaterials.SUPERBIA_WOLF, AnimalArmorItem.BodyType.CANINE,
                    ResourceLocation.fromNamespaceAndPath(Superbia.MODID,
                            "textures/entity/wolf/wolf_armor_superbia.png"),
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant().stacksTo(1)
                            .durability(ArmorItem.Type.BODY.getDurability(NETHERITE_DURABILITY_MULTIPLIER))
                            .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                                    new net.minecraft.world.item.component.Unbreakable(false))
                            .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.superbia_wolf_armor")
                                            .withStyle(net.minecraft.ChatFormatting.RED))));

    // ── 材料 ────────────────────────────────────────────────────────────────
    public static final DeferredHolder<Item, Item> SUPERBIA_INGOT = ITEMS.register(
            "superbia_ingot",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                    // 红色显示名（与傲慢之剑一致）
                    .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_ingot")
                                    .withStyle(net.minecraft.ChatFormatting.RED))));


    /** 太虚本源之粒：锭的 1/9 形态（9 粒 ↔ 1 锭）。 */
    public static final DeferredHolder<Item, Item> SUPERBIA_NUGGET = ITEMS.register(
            "superbia_nugget",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                    .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_nugget")
                                    .withStyle(net.minecraft.ChatFormatting.RED))));

    /** 不稳定傲慢锭：傲慢锭的浅色版本，星光流动更快（由九核心配方产出）。 */
    public static final DeferredHolder<Item, Item> UNSTABLE_SUPERBIA_INGOT = ITEMS.register(
            "unstable_superbia_ingot",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    /** 锻造模板（人造基岩升级）：钻石装备 + 人造基岩 → 对应的人造基岩装备。 */
    /** 私人智能终端：guide book 的入口物品。 */
    public static final DeferredHolder<Item, Item> PRIDE_TERMINAL =
            ITEMS.register("pride_terminal",
                    () -> new com.superbia.item.PrideTerminalItem(
                    new Item.Properties().rarity(Rarity.EPIC).stacksTo(1)));

    /** 人造黑洞驱动器：单格存储盘句柄（内容存于世界数据，按盘 UUID 索引）。 */
    public static final DeferredHolder<Item, com.superbia.item.ArtificialBlackholeDriveItem> ARTIFICIAL_BLACKHOLE_DRIVE =
        ITEMS.register("artificial_blackhole_drive",
                    () -> new com.superbia.item.ArtificialBlackholeDriveItem(
                            new Item.Properties().rarity(Rarity.EPIC).stacksTo(1).fireResistant()
                                    .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                                            Component.translatable("item.superbia.artificial_blackhole_drive")
                                                    .withStyle(net.minecraft.ChatFormatting.RED))));

    /** 便携式黑洞信息读取器：绑定频道后右键直达该频道，解除绑定后右键重新选择。 */
    public static final DeferredHolder<Item, com.superbia.item.PortableBlackholeReaderItem> ARTIFICIAL_BLACKHOLE_MOBILE_READER =
        ITEMS.register("artificial_blackhole_mobile_reader",
                    () -> new com.superbia.item.PortableBlackholeReaderItem(
                            new Item.Properties().rarity(Rarity.EPIC).stacksTo(1)
                                    .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                                            Component.translatable("item.superbia.artificial_blackhole_mobile_reader")
                                                    .withStyle(net.minecraft.ChatFormatting.RED))));

    public static final DeferredHolder<Item, Item> ARTIFICIAL_BEDROCK_SMITHING_TEMPLATE = ITEMS.register(
            "artificial_bedrock_smithing_template",
            () -> new com.superbia.item.ArtificialBedrockSmithingTemplateItem(
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    // ── 武器 ────────────────────────────────────────────────────────────────
    public static final DeferredHolder<Item, SwordItem> SUPERBIA_SWORD = ITEMS.register(
            "superbia_sword",
            () -> new com.superbia.item.SuperbiaSwordItem(
                    Tiers.NETHERITE,
                    new Item.Properties()
                            .fireResistant()
                            // 无限耐久：Unbreakable 组件（showInTooltip=false 时不显示"无法破坏"字样）
                            .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                                    new net.minecraft.world.item.component.Unbreakable(false))
                            // 显示名固定红色（快捷栏切换时的名称弹窗也走这个组件）
                            .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.superbia_sword")
                                            .withStyle(net.minecraft.ChatFormatting.RED))
                            // 总伤害 = 1(玩家基础) + 3 + 4(下界合金加成) = 8，与下界合金剑一致
                            .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 3.0F, -2.4F))));

    // ── 材料 ────────────────────────────────────────────────────────────────
    /** 微型人造黑洞：傲慢凝聚器累计默认 2560 个物品后的产物，后续材料链的核心。 */
    public static final DeferredHolder<Item, Item> TINY_BLACKHOLE = ITEMS.register(
            "tiny_artificial_blackhole",
            () -> new com.superbia.item.TinyBlackholeItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 罐中星系：透明罐 + 棕色盖 + 旋转星系（动画贴图），高阶材料。 */
    public static final DeferredHolder<Item, Item> GALAXY_IN_JAR = ITEMS.register(
            "galaxy_in_jar",
            () -> new Item(new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 人造暗物质：暗物质实验室凭空生产的产物，后续材料链的关键。 */
    public static final DeferredHolder<Item, Item> ARTIFICIAL_DARK_MATTER = ITEMS.register(
            "artificial_dark_matter",
            () -> new Item(new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    // ── 盔甲属性（护甲值 / 韧性 / 击退抗性） ────────────────────────────

    /**
     * 生成一件盔甲完整的属性修饰符。
     *
     * <p>1.21.1 里护甲值/韧性/击退抗性都来自 {@code ATTRIBUTE_MODIFIERS} 组件，
     * 自定义组件会**整体替换**默认值，所以护甲值和韧性必须在这里一并写全。</p>
     *
     * @param type    部位（决定作用到哪个装备槽、以及该部位的护甲值）
     * @param kbBoost 额外击退抗性（0.2 = 20%），与材质自带值无关
     */
    private static net.minecraft.world.item.component.ItemAttributeModifiers armorModifiers(
            ArmorItem.Type type, double kbBoost) {
        net.minecraft.world.item.ArmorMaterial material = ModArmorMaterials.SUPERBIA.value();
        net.minecraft.world.entity.EquipmentSlotGroup group =
                net.minecraft.world.entity.EquipmentSlotGroup.bySlot(type.getSlot());
        net.minecraft.world.item.component.ItemAttributeModifiers.Builder builder =
                net.minecraft.world.item.component.ItemAttributeModifiers.builder();

        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                com.superbia.Superbia.MODID, "base_armor_" + type.getName());
        builder.add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        id, material.getDefense(type),
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                group);

        float toughness = material.toughness();
        if (toughness > 0.0F) {
            builder.add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS,
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                                    com.superbia.Superbia.MODID, "base_toughness_" + type.getName()),
                            toughness,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                    group);
        }

        if (kbBoost > 0.0D) {
            builder.add(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE,
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                                    com.superbia.Superbia.MODID, "knockback_" + type.getName()),
                            kbBoost,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                    group);
        }
        return builder.build();
    }

    /** 盔甲通用属性 + 指定击退抗性。 */
    private static Item.Properties armorProps(ArmorItem.Type type, double kbBoost) {
        return new Item.Properties().rarity(Rarity.EPIC).fireResistant().stacksTo(1)
                // 耐久上限：与下界合金同值（倍率 37 → 头盔 407 / 胸甲 592 / 护腿 555 / 靴子 481）。
                // 注意：ArmorItem 自己**不会**设置耐久，必须在这里显式调用；
                // 即使带 UNBREAKABLE 永不掉耐久，也要有 MAX_DAMAGE，
                // 否则读耐久显示的模组会把它当作"没有耐久的物品"。
                .durability(type.getDurability(NETHERITE_DURABILITY_MULTIPLIER))
                // 红色显示名（四件套统一）
                .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                        Component.translatable("item.superbia.superbia_" + type.getName())
                                .withStyle(net.minecraft.ChatFormatting.RED))
                // 无限耐久（与傲慢之剑一致）
                .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                        new net.minecraft.world.item.component.Unbreakable(false))
                .component(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS,
                        armorModifiers(type, kbBoost));
    }

    /** 雷电承载核心。 */
    public static final DeferredHolder<Item, Item> PRIDE_COPPER_CORE = ITEMS.register(
            "pride_copper_core",
            () -> new com.superbia.item.LightningCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 万用工具核心。 */
    public static final DeferredHolder<Item, Item> PRIDE_IRON_CORE = ITEMS.register(
            "pride_iron_core",
            () -> new com.superbia.item.UniversalCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 财富象征核心。 */
    public static final DeferredHolder<Item, Item> PRIDE_GOLD_CORE = ITEMS.register(
            "pride_gold_core",
            () -> new com.superbia.item.WealthCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 华丽宝藏核心。 */
    public static final DeferredHolder<Item, Item> PRIDE_DIAMOND_CORE = ITEMS.register(
            "pride_diamond_core",
            () -> new com.superbia.item.TreasureCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 村民倾倒核心。 */
    public static final DeferredHolder<Item, Item> PRIDE_EMERALD_CORE = ITEMS.register(
            "pride_emerald_core",
            () -> new com.superbia.item.VillagerCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 远古记忆核心。 */
    public static final DeferredHolder<Item, Item> PRIDE_NETHERITE_CORE = ITEMS.register(
            "pride_netherite_core",
            () -> new com.superbia.item.MemoryCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 永恒燃烧核心。 */
    public static final DeferredHolder<Item, Item> PRIDE_COAL_CORE = ITEMS.register(
            "pride_coal_core",
            () -> new com.superbia.item.SmeltingCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 电路创意核心。 */
    public static final DeferredHolder<Item, Item> PRIDE_REDSTONE_CORE = ITEMS.register(
            "pride_redstone_core",
            () -> new com.superbia.item.InspirationCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 附魔流转核心。 */
    public static final DeferredHolder<Item, Item> PRIDE_LAPIS_CORE = ITEMS.register(
            "pride_lapis_core",
            () -> new com.superbia.item.EnchantCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 本源核心：由九种核心与最顶阶材料无序合成的终阶核心；本身只作为材料，不附加使用效果。 */
    public static final DeferredHolder<Item, Item> PRIDE_ORIGIN_CORE = ITEMS.register(
            "pride_origin_core",
            () -> new Item(new Item.Properties().fireResistant().rarity(Rarity.EPIC)
                    .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.pride_origin_core")
                                    .withStyle(net.minecraft.ChatFormatting.RED))));



    // ── 盔甲（数据驱动材质 SUPERBIA，四件套） ───────────────────────────────
    public static final DeferredHolder<Item, ArmorItem> SUPERBIA_HELMET = ITEMS.register(
            "superbia_helmet",
            () -> new com.superbia.item.SuperbiaArmorItem(ModArmorMaterials.SUPERBIA, ArmorItem.Type.HELMET,
                    armorProps(ArmorItem.Type.HELMET, 0.20D)));

    public static final DeferredHolder<Item, ArmorItem> SUPERBIA_CHESTPLATE = ITEMS.register(
            "superbia_chestplate",
            () -> new com.superbia.item.SuperbiaArmorItem(ModArmorMaterials.SUPERBIA, ArmorItem.Type.CHESTPLATE,
                    armorProps(ArmorItem.Type.CHESTPLATE, 0.35D)));

    public static final DeferredHolder<Item, ArmorItem> SUPERBIA_LEGGINGS = ITEMS.register(
            "superbia_leggings",
            () -> new com.superbia.item.SuperbiaArmorItem(ModArmorMaterials.SUPERBIA, ArmorItem.Type.LEGGINGS,
                    armorProps(ArmorItem.Type.LEGGINGS, 0.25D)));

    public static final DeferredHolder<Item, ArmorItem> SUPERBIA_BOOTS = ITEMS.register(
            "superbia_boots",
            () -> new com.superbia.item.SuperbiaArmorItem(ModArmorMaterials.SUPERBIA, ArmorItem.Type.BOOTS,
                    armorProps(ArmorItem.Type.BOOTS, 0.20D)));

    // ── 人造暗物质系列（占位：材质、属性与机制暂时完全沿用原版对应物品） ─────
    /** 暗物质强化三叉戟：占位，沿用原版三叉戟的属性与机制；稀有度 EPIC、无限耐久。 */
    public static final DeferredHolder<Item, TridentItem> ARTIFICIAL_DARK_MATTER_TRIDENT = ITEMS.register(
            "artificial_dark_matter_trident",
            () -> new com.superbia.item.DarkMatterTridentItem(new Item.Properties()
                    .rarity(Rarity.EPIC)
                    .durability(250)
                    .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                            new net.minecraft.world.item.component.Unbreakable(false))
                    .attributes(com.superbia.item.DarkMatterTridentItem.createAttributes())
                    .component(net.minecraft.core.component.DataComponents.TOOL, TridentItem.createToolProperties())));

    /** 暗物质强化弩：占位，沿用原版弩的属性与机制；稀有度 EPIC、无限耐久。 */
    public static final DeferredHolder<Item, CrossbowItem> ARTIFICIAL_DARK_MATTER_CROSSBOW = ITEMS.register(
            "artificial_dark_matter_crossbow",
            () -> new com.superbia.item.DarkMatterCrossbowItem(new Item.Properties()
                    .rarity(Rarity.EPIC)
                    .stacksTo(1)
                    .durability(465)
                    .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                            new net.minecraft.world.item.component.Unbreakable(false))
                    .component(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES,
                            net.minecraft.world.item.component.ChargedProjectiles.EMPTY)));

    /** 暗物质强化重锤：占位，沿用原版重锤的属性与机制；稀有度 EPIC、无限耐久。 */
    public static final DeferredHolder<Item, MaceItem> ARTIFICIAL_DARK_MATTER_MACE = ITEMS.register(
            "artificial_dark_matter_mace",
            () -> new com.superbia.item.DarkMatterMaceItem(new Item.Properties()
                    .rarity(Rarity.EPIC)
                    .durability(500)
                    .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                            new net.minecraft.world.item.component.Unbreakable(false))
                    .component(net.minecraft.core.component.DataComponents.TOOL, MaceItem.createToolProperties())
                    .attributes(com.superbia.item.DarkMatterMaceItem.createAttributes())));

    /** 暗物质能量护盾：占位，沿用原版盾牌的属性与机制；稀有度 EPIC、无限耐久。 */
    public static final DeferredHolder<Item, ShieldItem> ARTIFICIAL_DARK_MATTER_SHIELD = ITEMS.register(
            "artificial_dark_matter_shield",
            () -> new com.superbia.item.DarkMatterShieldItem(new Item.Properties()
                    .rarity(Rarity.EPIC)
                    .durability(336)
                    .component(net.minecraft.core.component.DataComponents.UNBREAKABLE,
                            new net.minecraft.world.item.component.Unbreakable(false))
                    .component(net.minecraft.core.component.DataComponents.BANNER_PATTERNS,
                            net.minecraft.world.level.block.entity.BannerPatternLayers.EMPTY)));

    // ── 不稳定星辰物质湮灭弹 ────────────────────────────────────────────────
    /** 不稳定星辰物质湮灭弹：右键打开坐标发射界面，稀有度 EPIC。 */
    public static final DeferredHolder<Item, Item> UNSTABLE_SUPERBIA_BOMB = ITEMS.register(
            "unstable_superbia_bomb",
            () -> new com.superbia.item.UnstableSuperbiaBombItem(new Item.Properties().rarity(Rarity.EPIC)
                    // 红色显示名，与傲慢系列一致
                    .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.unstable_superbia_bomb")
                                    .withStyle(net.minecraft.ChatFormatting.RED))));

    // ── 改良型不死图腾 ──────────────────────────────────────────────────────
    /** 改良型不死图腾：材质与功能沿用原版不死图腾，稀有度 EPIC。 */
    public static final DeferredHolder<Item, Item> ADVANCED_UNDYING_TOTEM = ITEMS.register(
            "advanced_undying_totem",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    // ── 创造模式页签 ────────────────────────────────────────────────────────
    // displayItems 的 lambda 参数是 (ItemDisplayParameters params, CreativeModeTab.Output output)。
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = CREATIVE_TABS.register(
            "main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.superbia"))
                    .icon(() -> new ItemStack(SUPERBIA_INGOT.get()))
                    .displayItems((params, output) -> {
                        // ── 功能性方块 ──
                        output.accept(ModItems.PRIDE_TERMINAL.get());
                        output.accept(ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get());
                        output.accept(ModBlocks.PRIDE_COMPRESSOR_ITEM.get());
                        output.accept(ModBlocks.DARK_MATTER_LAB_ITEM.get());
                        output.accept(ModBlocks.ORIGIN_ANALYST_ITEM.get());
                        output.accept(ModBlocks.NETHER_PRESSURE_CORE_ITEM.get());
                        output.accept(ModBlocks.ARTIFICIAL_BLACKHOLE_DRIVE_ARRAY_ITEM.get());
                        output.accept(ARTIFICIAL_BLACKHOLE_DRIVE.get());
                        output.accept(ModBlocks.ARTIFICIAL_BLACKHOLE_READER_ITEM.get());
                        output.accept(ARTIFICIAL_BLACKHOLE_MOBILE_READER.get());
                        output.accept(ModBlocks.ARTIFICIAL_BLACKHOLE_INTERFACE_ITEM.get());
                        // ── 原材料 ──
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
                        // ── 罐中星系 / 不稳定锭 / 本源核心 / 太虚本源系列 ──
                        output.accept(GALAXY_IN_JAR.get());
                        output.accept(UNSTABLE_SUPERBIA_INGOT.get());
                        output.accept(PRIDE_ORIGIN_CORE.get());
                        output.accept(SUPERBIA_INGOT.get());
                        output.accept(SUPERBIA_NUGGET.get());
                        output.accept(ModBlocks.SUPERBIA_BLOCK_ITEM.get());
                        output.accept(ADVANCED_UNDYING_TOTEM.get());
                        // ── 人造基岩：锻造模板 + 装备 ──
                        output.accept(ARTIFICIAL_BEDROCK_SMITHING_TEMPLATE.get());
                        output.accept(ARTIFICIAL_BEDROCK_SWORD.get());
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
                        // ── 人造暗物质：占位装备（暂沿用原版对应物品外观与机制）──
                        output.accept(ARTIFICIAL_DARK_MATTER_SHIELD.get());
                        output.accept(ARTIFICIAL_DARK_MATTER_TRIDENT.get());
                        output.accept(ARTIFICIAL_DARK_MATTER_CROSSBOW.get());
                        output.accept(ARTIFICIAL_DARK_MATTER_MACE.get());
                        output.accept(UNSTABLE_SUPERBIA_BOMB.get());
                        // ── 傲慢系列：武器 / 工具 / 装备 ──
                        output.accept(SUPERBIA_SWORD.get());
                        output.accept(SUPERBIA_BOW.get());
                        output.accept(SUPERBIA_PICKAXE.get());
                        output.accept(SUPERBIA_AXE.get());
                        output.accept(SUPERBIA_SHOVEL.get());
                        output.accept(SUPERBIA_HOE.get());
                        output.accept(SUPERBIA_HELMET.get());
                        output.accept(SUPERBIA_CHESTPLATE.get());
                        output.accept(SUPERBIA_LEGGINGS.get());
                        output.accept(SUPERBIA_BOOTS.get());
                        // 傲慢系列动物铠：排在整套 Superbia armor 之后，保持在创造页签最末。
                        output.accept(SUPERBIA_HORSE_ARMOR.get());
                        output.accept(SUPERBIA_WOLF_ARMOR.get());
                    })
                    .build());
}
