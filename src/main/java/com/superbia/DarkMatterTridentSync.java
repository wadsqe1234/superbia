package com.superbia;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;

/**
 * 飞行中三叉戟的“是否为人造暗物质三叉戟”同步标记。
 *
 * <p>原版 {@link ThrownTrident} 只同步忠诚等级与附魔光效，投掷物实际持有的物品栈
 * （pickupItemStack）并不会发到客户端，客户端上它始终是默认的原版三叉戟栈。因此
 * 仅靠物品栈无法让客户端渲染器换贴图；这里给 {@code ThrownTrident} 增加一个同步布尔字段，
 * 由 {@code MixinThrownTrident} 在服务端/双端构造时写入，客户端渲染器读取它来选择暗紫贴图。</p>
 */
public final class DarkMatterTridentSync {
    /** 实体数据索引：true 表示该投掷三叉戟来自人工暗物质三叉戟。 */
    public static final EntityDataAccessor<Boolean> IS_ARTIFICIAL_DARK_MATTER =
            SynchedEntityData.defineId(ThrownTrident.class, EntityDataSerializers.BOOLEAN);

    private DarkMatterTridentSync() {}

    /** 服务端/双端：把标记同步给客户端。 */
    public static void mark(ThrownTrident trident) {
        trident.getEntityData().set(IS_ARTIFICIAL_DARK_MATTER, true);
    }

    /** 客户端(及服务端)：读取同步标记。 */
    public static boolean isArtificialDarkMatter(ThrownTrident trident) {
        return trident.getEntityData().get(IS_ARTIFICIAL_DARK_MATTER);
    }
}
