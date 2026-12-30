package com.superbia.client;

import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;

/**
 * 剑与矛的特殊提示显示（太虚掌握之剑、维度裂隙之矛共用红名与彩虹流动“攻击伤害”行）。
 *
 * <p>tooltip 每帧重建，用当前时间算色相即可持续流动。剑保留原来的两字符乱码（加粗、彩虹、
 * 每帧随机）作为攻击伤害前缀；矛使用加粗彩虹“大量/Massive”前缀（与 Superbia Integration 的
 * 现实坍缩之刃一致）。两者前缀与“攻击伤害”错开 0.45 圈色相。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class SwordTooltip {
    private SwordTooltip() {}

    /** 名字固定红，作为终局武器的标识。 */
    private static final int NAME_RED = 0xFF5555;
    /** 流动周期（毫秒）。 */
    private static final long PERIOD = 2400L;

    /** 色相循环；offset 让两段颜色错开（0~1 为一个整圈）。 */
    private static int rainbowHue(float offset) {
        float t = ((System.currentTimeMillis() % PERIOD) / (float) PERIOD + offset) % 1.0F;
        return java.awt.Color.HSBtoRGB(t, 0.6F, 1.0F) & 0xFFFFFF;
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        boolean spear = event.getItemStack().is(ModItems.SUPERBIA_SPEAR.get());
        if (!event.getItemStack().is(ModItems.SUPERBIA_SWORD.get()) && !spear) {
            return;
        }

        List<Component> lines = event.getToolTip();

        // 1) 物品名：固定红
        if (!lines.isEmpty()) {
            lines.set(0, lines.get(0).copy().withStyle(Style.EMPTY.withColor(NAME_RED)));
        }

        // 2) 前缀与“攻击伤害”：两段各自的流动色（相位错开 0.45 圈）
        //   攻击伤害属性的翻译键在目标 26.1.2 改名为 attribute.name.attack_damage（旧线为 attribute.name.generic.attack_damage；
        //   硬编码旧键会翻译失败，拿到的就是原始键名，导致既找不到原版那行、又在末尾多出一条原始键名行）。
        //   直接用目标 Attributes.ATTACK_DAMAGE 的描述键，随版本自动正确。
        String attackDamageKey = Attributes.ATTACK_DAMAGE.value().getDescriptionId();
        Style cipherStyle = Style.EMPTY.withColor(TextColor.fromRgb(rainbowHue(0.0F)))
                .withObfuscated(true).withBold(true);
        Style massiveStyle = Style.EMPTY.withColor(TextColor.fromRgb(rainbowHue(0.0F))).withBold(true);
        Style damageStyle = Style.EMPTY.withColor(TextColor.fromRgb(rainbowHue(0.45F)));

        Component prefix = spear
                ? Component.translatable("tooltip.superbia.massive_attack_damage").withStyle(massiveStyle)
                : Component.literal("xx").withStyle(cipherStyle);
        Component damageLine = Component.literal(" ")
                .append(prefix)
                .append(Component.literal(" "))
                .append(Component.translatable(attackDamageKey).withStyle(damageStyle));

        // 3) 替换原版"攻击伤害"那一行
        String damageName = Component.translatable(attackDamageKey).getString();
        int target = -1;
        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).getString().contains(damageName)) {
                target = i;
                break;
            }
        }
        if (target >= 0) {
            lines.set(target, damageLine);
        } else {
            lines.add(damageLine);
        }
    }
}
