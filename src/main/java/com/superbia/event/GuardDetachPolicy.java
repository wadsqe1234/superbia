package com.superbia.event;

/**
 * 受守护在线玩家“被摘除”检测的纯策略（不依赖 Minecraft 类，便于单元测试）。
 *
 * <p>只处理通用不变量：在线、受守护、未提交死亡、不在换维度流程中的 {@code ServerPlayer}
 * 必须仍然登记在其 {@code ServerLevel} 中。不引用任何第三方模组的 modid、类名或 API。</p>
 */
public final class GuardDetachPolicy {
    private GuardDetachPolicy() {}

    /** 连续多少个服务端 tick 观察到异常后才确认（去抖；正常换维度/重生是瞬时的）。 */
    public static final int CONFIRM_TICKS = 3;
    /** 一个恢复窗口内最多尝试恢复的次数；达到后清 knownUuids 并安全断线。 */
    public static final int MAX_RECOVERIES = 3;
    /** 恢复计数窗口（tick）。 */
    public static final int RECOVERY_WINDOW_TICKS = 100;

    /**
     * 是否进入检测：连接仍属于该实例、受守护、死亡未提交、且不在换维度/重生流程中。
     */
    public static boolean isCandidate(boolean connected, boolean guarded, boolean deathCommitted,
                                      boolean changingDimension) {
        return connected && guarded && !deathCommitted && !changingDimension;
    }

    /**
     * 本 tick 是否构成异常。
     *
     * <p>若实体已 removed 但原因是正常生命周期原因（{@code CHANGED_DIMENSION} /
     * {@code UNLOADED_TO_CHUNK} / {@code UNLOADED_WITH_PLAYER}，由调用方折算为
     * {@code fatalRemovalReason=false}），则放行、不算异常；致命移除原因
     * （{@code KILLED} / {@code DISCARDED}），或未 removed 却不在 level 可见索引里，
     * 才算异常。</p>
     */
    public static boolean isSuspect(boolean removed, boolean fatalRemovalReason, boolean lookupMissing) {
        if (removed && !fatalRemovalReason) {
            return false;
        }
        return fatalRemovalReason || lookupMissing;
    }

    /** 距离上次窗口起点超过 {@link #RECOVERY_WINDOW_TICKS} 时把恢复计数清零。 */
    public static int recoveriesInWindow(int recoveries, int windowStartTick, int nowTick) {
        if (recoveries <= 0) {
            return 0;
        }
        return nowTick - windowStartTick > RECOVERY_WINDOW_TICKS ? 0 : recoveries;
    }

    public static boolean shouldDisconnect(int recoveries) {
        return recoveries >= MAX_RECOVERIES;
    }
}
