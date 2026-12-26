package com.superbia.mixin;

import com.superbia.ModItems;
import com.superbia.event.SuperbiaSetGuard;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.function.Predicate;

/** 实体射线选取：受傲慢盔甲守护的玩家（穿齐或卸甲宽限内、非破甲窗口）只对持有傲慢之剑的射手可见。 */
@Mixin(ProjectileUtil.class)
public abstract class MixinProjectileTargetFilter {
    @Redirect(
            method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"),
            require = 0)
    private static List<Entity> superbia$filterTargets(Level level, Entity shooter, AABB box,
                                                       Predicate<Entity> predicate) {
        return level.getEntities(shooter, box, predicate.and(e -> superbia$targetable(e, shooter)));
    }

    private static boolean superbia$targetable(Entity candidate, Entity shooter) {
        if (!(candidate instanceof Player p) || !SuperbiaSetGuard.isGuarded(p)) {
            return true;
        }
        return shooter instanceof Player sp
                && (sp.getMainHandItem().is(ModItems.SUPERBIA_SWORD.get())
                || sp.getOffhandItem().is(ModItems.SUPERBIA_SWORD.get()));
    }
}
