package com.superbia.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** 玩家最大生命基值跟踪：记录最近一次正值，基值被压到 <= 0 时恢复。 */
public final class MaxHealthGuard {
    private MaxHealthGuard() {}

    /** 玩家持久数据中的键（跨重生保留）。 */
    private static final String TAG = "superbia_max_health_base";

    private static final org.slf4j.Logger LOG =
            org.slf4j.LoggerFactory.getLogger("superbia/diag");

    /**
     * 观测并修复最大生命基值：正值写入玩家持久数据，<= 0 时恢复为最近一次正值；
     * 没有记录时恢复为属性默认值。
     */
    public static void maintain(Player player) {
        if (player == null) {
            return;
        }
        AttributeInstance attr = player.getAttribute(Attributes.MAX_HEALTH);
        if (attr == null) {
            return;
        }
        double base = attr.getBaseValue();
        if (Double.isFinite(base) && base > 0.0) {
            if (recall(player) != base) {
                remember(player, base);
            }
            return;
        }
        double restored = recall(player);
        if (!Double.isFinite(restored) || restored <= 0.0) {
            restored = Attributes.MAX_HEALTH.value().getDefaultValue();
        }
        attr.setBaseValue(restored);
        LOG.info("[superbia] max-health base restored {} -> {} for {}", base, restored,
                player.getGameProfile().name());
    }

    private static void remember(Player player, double base) {
        CompoundTag root = player.getPersistentData();
        CompoundTag sub;
        if (root.get(Player.PERSISTED_NBT_TAG) instanceof CompoundTag existing) {
            sub = existing;
        } else {
            sub = new CompoundTag();
            root.put(Player.PERSISTED_NBT_TAG, sub);
        }
        sub.putDouble(TAG, base);
    }

    private static double recall(Player player) {
        CompoundTag root = player.getPersistentData();
        return root.get(Player.PERSISTED_NBT_TAG) instanceof CompoundTag sub
                ? sub.getDouble(TAG).orElse(0.0D) : 0.0D;
    }
}
