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
 * 剑与矛的特殊提示显示（太虚掌握之剑、维度裂隙之矛共用同款乱码 + 彩虹流动“攻击伤害”行）。
 *
 * 三个原理：
 *   1. tooltip **每帧重建** → 用当前时间算色相，就能持续变色（流动）；
 *   2. {@link Style#withObfuscated(boolean)} 是原版自带的"乱码"样式，每帧替换成随机字符；
 *   3. 乱码与"攻击伤害"用**不同的色相偏移**，两段颜色错开，视觉层次更清楚。
 *
 * 显示结构：名字固定红；属性行 = "乱码(2 字符) + 空格 + 攻击伤害"，
 * 与下面的"1.6 攻击速度"自然对齐。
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
        if (!event.getItemStack().is(ModItems.SUPERBIA_SWORD.get())
                && !event.getItemStack().is(ModItems.SUPERBIA_SPEAR.get())) {
            return;
        }

        List<Component> lines = event.getToolTip();

        // 1) 物品名：固定红
        if (!lines.isEmpty()) {
            lines.set(0, lines.get(0).copy().withStyle(Style.EMPTY.withColor(NAME_RED)));
        }

        // 2) 乱码与名称：两段各自的流动色（相位错开 0.45 圈）
        //   攻击伤害属性的翻译键在目标 26.1.2 改名为 attribute.name.attack_damage（旧线为 attribute.name.generic.attack_damage；
        //   硬编码旧键会翻译失败，拿到的就是原始键名，导致既找不到原版那行、又在末尾多出一条原始键名行）。
        //   直接用目标 Attributes.ATTACK_DAMAGE 的描述键，随版本自动正确。
        String attackDamageKey = Attributes.ATTACK_DAMAGE.value().getDescriptionId();
        Style cipherStyle = Style.EMPTY.withColor(TextColor.fromRgb(rainbowHue(0.0F)))
                .withObfuscated(true).withBold(true);
        Style nameStyle = Style.EMPTY.withColor(TextColor.fromRgb(rainbowHue(0.45F)));

        Component cipher = Component.literal(" ")
                .append(Component.literal("xx").withStyle(cipherStyle))
                .append(Component.literal(" "))
                .append(Component.translatable(attackDamageKey).withStyle(nameStyle));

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
            lines.set(target, cipher);
        } else {
            lines.add(cipher);
        }
    }
}
