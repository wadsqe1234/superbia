package com.superbia.mixin;

import com.superbia.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 傲慢之镐的**通解**：破坏一切"硬度 -1"的方块（基岩 / 屏障 / 末地传送门框架 / 其它模组的同类方块）。
 *
 * <h2>原理</h2>
 * 原版唯一一处"不可破坏"判定在 {@code BlockBehaviour#getDestroyProgress}：
 * <pre>
 *   float f = state.getDestroySpeed(level, pos);
 *   if (f == -1.0F) return 0.0F;    // 进度永远为 0 → 挖不动
 * </pre>
 * 这里在方法入口拦截：**手持傲慢之镐**且**该方块硬度为 -1** 时，直接返回 {@code 1.0F}
 * （满进度），于是：
 * <ul>
 *   <li>客户端能正常累积进度并发出 {@code STOP_DESTROY_BLOCK}；</li>
 *   <li>服务端 {@code ServerPlayerGameMode#destroyBlock} 本身不校验硬度，因此方块被真正移除；</li>
 *   <li>不点名任何方块，所以对原版与其它模组的"不可破坏"方块同样生效。</li>
 * </ul>
 *
 * <h2>不做的事</h2>
 * <ul>
 *   <li>不绕过**冒险模式**限制（{@code blockActionRestricted}）；</li>
 *   <li>不绕过领地/保护类模组（它们取消的是 {@code BlockEvent.BreakEvent}）；</li>
 *   <li>不改变掉落：没有战利品表的方块（基岩、屏障）挖掉后依然不掉落。</li>
 * </ul>
 *
 * <p>{@code require = 0}：注入点变化时降级为不生效，不会让游戏启动崩溃。</p>
 */
@Mixin(BlockBehaviour.class)
public abstract class MixinBlockDestroyProgress {

    @Inject(method = "getDestroyProgress", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$pickaxeBreaksUnbreakable(BlockState state, Player player, BlockGetter level,
                                                   BlockPos pos, CallbackInfoReturnable<Float> cir) {
        if (player == null) {
            return;
        }
        if (!player.getMainHandItem().is(ModItems.SUPERBIA_PICKAXE.get())
                && !player.getOffhandItem().is(ModItems.SUPERBIA_PICKAXE.get())) {
            return;
        }
        BlockGetter getter = level != null ? level : player.level();
        if (state.getDestroySpeed(getter, pos) == -1.0F) {
            cir.setReturnValue(1.0F);       // 满进度 = 瞬间破坏
        }
    }
}
