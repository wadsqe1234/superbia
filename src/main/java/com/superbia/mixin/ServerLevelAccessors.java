package com.superbia.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** ServerLevel 实体管理器入口（供守护 Watchdog 重新登记被摘除的受守护玩家）。 */
@Mixin(ServerLevel.class)
public interface ServerLevelAccessors {
    @Accessor("entityManager")
    PersistentEntitySectionManager<Entity> superbia$entityManager();
}
