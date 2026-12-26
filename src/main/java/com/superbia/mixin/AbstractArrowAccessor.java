package com.superbia.mixin;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** 供暗物质强化箭复用原版 AbstractArrow 的穿透去重字段。 */
@Mixin(AbstractArrow.class)
public interface AbstractArrowAccessor {
    @Accessor("piercingIgnoreEntityIds")
    IntOpenHashSet superbia$getPiercingIgnoreEntityIds();

    @Accessor("piercingIgnoreEntityIds")
    void superbia$setPiercingIgnoreEntityIds(IntOpenHashSet ids);

    @Accessor("piercedAndKilledEntities")
    List<Entity> superbia$getPiercedAndKilledEntities();

    @Accessor("piercedAndKilledEntities")
    void superbia$setPiercedAndKilledEntities(List<Entity> entities);
}
