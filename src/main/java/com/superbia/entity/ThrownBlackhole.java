package com.superbia.entity;

import com.superbia.ModEntities;
import com.superbia.ModItems;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 投掷出去的微型人造黑洞（表现同雪球/鸡蛋）。
 *
 * <p>命中方块或生物后：
 * <ul>
 *   <li>在命中位置生成一个真正的 {@link BlackHole}；</li>
 *   <li>自身立刻消失。</li>
 * </ul>
 */
public class ThrownBlackhole extends ThrowableItemProjectile {

    public ThrownBlackhole(EntityType<? extends ThrownBlackhole> type, Level level) {
        super(type, level);
    }

    public ThrownBlackhole(Level level, LivingEntity shooter) {
        super(ModEntities.THROWN_BLACKHOLE.get(), shooter, level, new ItemStack(ModItems.TINY_BLACKHOLE.get()));
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.TINY_BLACKHOLE.get();
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (level().isClientSide()) {
            return;
        }
        if (result.getType() == HitResult.Type.BLOCK || result instanceof EntityHitResult) {
            BlackHole hole = new BlackHole(ModEntities.BLACK_HOLE.get(), level());
            hole.snapTo(getX(), getY(), getZ());
            level().addFreshEntity(hole);
            discard();
        }
    }
}
