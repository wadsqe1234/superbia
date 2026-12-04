package com.superbia.research;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;

/**
 * 研发门禁：机器 GUI 的开启权限（策略 2 —— 只锁 GUI，自动化照常工作）。
 *
 * <p>如果**没有任何研发节点**声明解锁该分组，则视为"尚未设置研发要求"，默认放行，
 * 这样在研发内容补齐之前不会把现有玩家卡住。</p>
 */
public final class MachineAccess {
    private MachineAccess() {}

    /** 玩家是否理解这台机器（可以打开 GUI）。 */
    public static boolean canOpen(Player player, String group) {
        if (player == null || player.level().isClientSide()) {
            return true;   // 客户端不参与判定（避免双端不一致）
        }
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
            return true;
        }
        if (group == null || group.isBlank()) {
            return true;
        }
        // 该分组没有任何节点声明 → 说明还没做研发内容，默认解锁
        boolean defined = ResearchData.server().values().stream()
                .anyMatch(def -> def.unlocks().contains(group));
        if (!defined) {
            return true;
        }
        return ResearchManager.isUnlocked(serverPlayer, group);
    }

    /** 打开前的校验 + 提示；返回 true 表示允许打开。 */
    public static boolean check(Player player, String group) {
        if (canOpen(player, group)) {
            return true;
        }
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(
                    Component.translatable("research.superbia.locked_machine"), true);
        }
        return false;
    }
}
