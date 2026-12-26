package com.superbia.item;

import net.minecraft.world.item.ShieldItem;

/**
 * 暗物质能量护盾。
 *
 * <p>行为在 {@code MixinDarkMatterShield} / {@code MixinPlayerShieldDisable} 中实现：</p>
 * <ul>
 *   <li>举起即生效（不受原版 5 tick 生效延迟限制）；</li>
 *   <li>格挡不受来源方向限制（全角度防护），也不会被穿透箭的无视护盾分支跳过；</li>
 *   <li>格挡时不会被斧类 / 监守者等破盾能力打断。</li>
 * </ul>
 * <p>其余属性（耐久上限、UNBREAKABLE、附魔标签、模型渲染）沿用原版盾牌体系。</p>
 */
public class DarkMatterShieldItem extends ShieldItem {
    public DarkMatterShieldItem(Properties properties) {
        super(properties);
    }
}
