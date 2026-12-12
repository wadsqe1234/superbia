package com.superbia.client;

import com.superbia.ModItems;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/**
 * 客户端侧的傲慢四件套判定。
 *
 * <p>盔甲是同步的，其它玩家与本机玩家的四个护甲槽在客户端都有完整副本，
 * 因此渲染/客户端保护逻辑可以直接读，不需要额外网络包。</p>
 */
public final class ClientArmorCheck {
    private ClientArmorCheck() {}

    /**
     * 是否正在处理服务端下发的血量包（客户端线程）。
     *
     * <p>服务端是血量的权威来源：血量包里的值（包括真正的死亡）必须原样生效。
     * 客户端血量钳制只在"非血量包来源"的写入上生效，避免把正常死亡也挡掉。</p>
     */
    public static boolean serverHealthUpdate;

    /** 该实体此刻四件护甲槽是否全是傲慢盔甲。 */
    public static boolean wearsFullSet(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        return entity.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.SUPERBIA_HELMET.get())
                && entity.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.SUPERBIA_CHESTPLATE.get())
                && entity.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.SUPERBIA_LEGGINGS.get())
                && entity.getItemBySlot(EquipmentSlot.FEET).is(ModItems.SUPERBIA_BOOTS.get());
    }
}
