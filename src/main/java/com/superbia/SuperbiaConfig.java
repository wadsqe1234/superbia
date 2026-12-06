package com.superbia;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 机器数值的唯一数据源。
 *
 * <p>配置文件：{@code config/superbia-common.toml}（COMMON 类型，单人存档也会加载）。
 * 改完重启游戏生效。</p>
 *
 * <p><b>为什么要有这一层</b>：配方/机器数值如果散落在各个类里，JEI 展示很容易和实际逻辑
 * 对不上。这里让"机器逻辑"和"JEI 文本"读同一个值，改数字只需要改配置（或这里的默认值）。</p>
 */
public final class SuperbiaConfig {
    private SuperbiaConfig() {}

    public static final ModConfigSpec SPEC;

    /** 新玩家首次进入时赠送一个私人智能终端。 */
    public static final ModConfigSpec.BooleanValue GIVE_STARTER_TERMINAL;

    /** 物质凝聚器：产出 1 个人造黑洞需要投入的物品总数。 */
    public static final ModConfigSpec.IntValue COMPRESSOR_ITEMS_PER_OUTPUT;

    /** 暗物质实验室：无催化剂时每份产出的 tick 数。 */
    public static final ModConfigSpec.IntValue LAB_BASE_TICKS;

    /** 本源解析器：合成 1 个核心需要投入的材料数量。 */
    public static final ModConfigSpec.IntValue ORIGIN_ANALYST_ITEMS;


    /** 傲慢之剑砍在穿齐全套玩家身上的单次固定伤害。 */
    public static final ModConfigSpec.DoubleValue SWORD_VS_ARMOR_DAMAGE;

    /** 虚空里待多少 tick 后把玩家拉回安全点。 */
    public static final ModConfigSpec.IntValue VOID_RESCUE_TICKS;


    /** 防缴械：拦截掉落物的半径（格）。 */
    public static final ModConfigSpec.DoubleValue ANTI_DISARM_RANGE;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("物质凝聚器").push("pride_matter_compressor");
        COMPRESSOR_ITEMS_PER_OUTPUT = builder
                .comment("产出 1 个人造黑洞需要投入多少物品（默认 6400）")
                .defineInRange("items_per_output", 6400, 1, 10_000_000);
        builder.pop();

        builder.comment("暗物质实验室").push("dark_matter_lab");
        LAB_BASE_TICKS = builder
                .comment("无催化剂时每份人造暗物质需要的 tick（20 tick = 1 秒，默认 24000 = 1200 秒 = 20 分钟）")
                .defineInRange("base_ticks", 24000, 1, 10_000_000);
        builder.pop();

        builder.comment("开局赠送").push("starter");
        GIVE_STARTER_TERMINAL = builder
                .comment("新玩家首次进入世界时赠送一个私人智能终端（默认 true）")
                .define("give_terminal", true);
        builder.pop();

        builder.comment("傲慢盔甲·全套防护").push("superbia_set");
        SWORD_VS_ARMOR_DAMAGE = builder
                .comment("傲慢之剑砍在穿齐全套玩家身上的单次固定伤害（绕过护甲、可累积，默认 10；0 = 完全免疫）")
                .defineInRange("sword_vs_armor_damage", 10.0D, 0.0D, 10_000.0D);
        VOID_RESCUE_TICKS = builder
                .comment("掉进虚空后多少 tick 触发救援（20 tick = 1 秒，默认 40 = 2 秒）")
                .defineInRange("void_rescue_ticks", 40, 20, 1200);
        builder.pop();

        builder.comment("防缴械").push("anti_disarm");
        ANTI_DISARM_RANGE = builder
                .comment("受保护物品的掉落物在玩家多少格内会被拦截并回填（默认 6.0）")
                .defineInRange("range", 6.0D, 0.5D, 32.0D);
        builder.pop();

        builder.comment("本源解析器").push("pride_origin_analyst");
        ORIGIN_ANALYST_ITEMS = builder
                .comment("合成 1 个核心需要投入的材料数量（默认 640）")
                .defineInRange("items_per_core", 640, 1, 10_000_000);
        builder.pop();

        SPEC = builder.build();
    }

    // ---- 读取封装：机器逻辑与 JEI 都走这里 ----

    /** 是否给新玩家赠送终端。 */
    public static boolean giveStarterTerminal() {
        return GIVE_STARTER_TERMINAL.get();
    }

    public static int compressorItemsPerOutput() {
        return Math.max(1, COMPRESSOR_ITEMS_PER_OUTPUT.get());
    }

    public static int labBaseTicks() {
        return Math.max(1, LAB_BASE_TICKS.get());
    }

    public static int originAnalystItemsPerCore() {
        return Math.max(1, ORIGIN_ANALYST_ITEMS.get());
    }

    /** 傲慢之剑 vs 全套玩家的固定伤害；0 表示完全免疫。 */
    public static float swordVsArmorDamage() {
        return (float) Math.max(0.0D, SWORD_VS_ARMOR_DAMAGE.get());
    }

    public static int voidRescueTicks() {
        return Math.max(1, VOID_RESCUE_TICKS.get());
    }

    public static double antiDisarmRange() {
        return Math.max(0.5D, ANTI_DISARM_RANGE.get());
    }
}
