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

    /** Matter Compressor：产出 1 个人造黑洞需要投入的物品总数。 */
    public static final ModConfigSpec.IntValue COMPRESSOR_ITEMS_PER_OUTPUT;

    /** Dark Matter Lab：无催化剂时每份产出的 tick 数。 */
    public static final ModConfigSpec.IntValue LAB_BASE_TICKS;

    /** Origin Analyst：合成 1 个核心需要投入的材料数量。 */
    public static final ModConfigSpec.IntValue ORIGIN_ANALYST_ITEMS;


    /** 傲慢之剑砍在穿齐全套玩家身上的单次固定伤害。 */
    public static final ModConfigSpec.DoubleValue SWORD_VS_ARMOR_DAMAGE;

    /** 维度裂隙之矛（戳刺/冲锋）打在穿齐全套玩家身上的单次固定伤害。 */
    public static final ModConfigSpec.DoubleValue SPEAR_VS_ARMOR_DAMAGE;

    /** 虚空里待多少 tick 后把玩家拉回安全点。 */
    public static final ModConfigSpec.IntValue VOID_RESCUE_TICKS;


    /** Anti-Disarm：拦截掉落物的半径（格）。 */
    public static final ModConfigSpec.DoubleValue ANTI_DISARM_RANGE;

    /** 湮灭弹：是否允许破坏方块（关闭后所有发射都只能选择不破坏方块，其它效果照常）。 */
    public static final ModConfigSpec.BooleanValue BOMB_BLOCK_DESTRUCTION;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("Matter Compressor").push("pride_matter_compressor");
        COMPRESSOR_ITEMS_PER_OUTPUT = builder
                .comment("Items required per Tiny Artificial Black Hole (default 2560)")
                .defineInRange("items_per_output", 2560, 1, 10_000_000);
        builder.pop();

        builder.comment("Dark Matter Lab").push("dark_matter_lab");
        LAB_BASE_TICKS = builder
                .comment("Ticks per unit of dark matter (20 ticks = 1 s; default 6000 = 300 s)")
                .defineInRange("base_ticks", 6000, 1, 10_000_000);
        builder.pop();

        builder.comment("Starter Items").push("starter");
        GIVE_STARTER_TERMINAL = builder
                .comment("Give a Personal Smart Terminal to new players on first join (default true)")
                .define("give_terminal", true);
        builder.pop();

        builder.comment("Superbia Armor - Full Set").push("superbia_set");
        SWORD_VS_ARMOR_DAMAGE = builder
                .comment("Flat damage dealt by the Superbia Sword to a player in a full set (armour-bypassing; default 10; 0 = immune)")
                .defineInRange("sword_vs_armor_damage", 10.0D, 0.0D, 10_000.0D);
        SPEAR_VS_ARMOR_DAMAGE = builder
                .comment("Flat damage dealt by the Dimensional Rift Spear to a player in a full set (armour-bypassing; default 5; 0 = immune)")
                .defineInRange("spear_vs_armor_damage", 5.0D, 0.0D, 10_000.0D);
        VOID_RESCUE_TICKS = builder
                .comment("Ticks before a void rescue triggers (default 40 = 2 s)")
                .defineInRange("void_rescue_ticks", 40, 20, 1200);
        builder.pop();

        builder.comment("Anti-Disarm").push("anti_disarm");
        ANTI_DISARM_RANGE = builder
                .comment("Radius in blocks where protected item drops are intercepted and returned (default 6.0)")
                .defineInRange("range", 6.0D, 0.5D, 32.0D);
        builder.pop();

        builder.comment("Origin Analyst").push("pride_origin_analyst");
        ORIGIN_ANALYST_ITEMS = builder
                .comment("Materials required per core (default 640)")
                .defineInRange("items_per_core", 640, 1, 10_000_000);
        builder.pop();

        builder.comment("Unstable Starmatter Annihilation Bomb").push("annihilation_bomb");
        BOMB_BLOCK_DESTRUCTION = builder
                .comment("Whether the annihilation bomb may destroy blocks (default true). When false, players can only launch in no-destruction mode; damage and visuals still occur.")
                .define("allow_block_destruction", true);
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

    /** 维度裂隙之矛 vs 全套玩家的固定伤害；0 表示完全免疫。 */
    public static float spearVsArmorDamage() {
        return (float) Math.max(0.0D, SPEAR_VS_ARMOR_DAMAGE.get());
    }

    public static int voidRescueTicks() {
        return Math.max(1, VOID_RESCUE_TICKS.get());
    }

    public static double antiDisarmRange() {
        return Math.max(0.5D, ANTI_DISARM_RANGE.get());
    }

    /** 配置是否允许湮灭弹破坏方块。 */
    public static boolean bombBlockDestructionAllowed() {
        return BOMB_BLOCK_DESTRUCTION.get();
    }
}
