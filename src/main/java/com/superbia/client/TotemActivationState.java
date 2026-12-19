package com.superbia.client;

/**
 * 客户端：记录“即将到来的图腾激活动画”应显示改良型不死图腾的图标（仅客户端，纯状态类，无 Minecraft 依赖）。
 */
public final class TotemActivationState {
    /** 标记的过期时间（毫秒时间戳）；0 表示没有待处理的标记。 */
    private static volatile long advancedPendingUntil = 0L;

    /** 标记短期有效，避免异常情况下（事件未到达）误影响下一次原版图腾动画。 */
    private static final long PENDING_TTL_MS = 5000L;

    private TotemActivationState() {}

    /** 收到服务端 {@code AdvancedTotemFlashPayload} 时调用。 */
    public static void markAdvancedTotem() {
        advancedPendingUntil = System.currentTimeMillis() + PENDING_TTL_MS;
    }

    /** 取出并清除标记；true 表示紧接着的图腾动画应显示改良型不死图腾。 */
    public static boolean consumeAdvancedTotem() {
        long until = advancedPendingUntil;
        advancedPendingUntil = 0L;
        return until != 0L && System.currentTimeMillis() <= until;
    }
}
