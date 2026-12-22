package com.superbia;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** 湮灭弹音效事件（资源在 assets/superbia/sounds/unstable_bomb/*.ogg，映射见 sounds.json）。 */
public final class ModSounds {
    private ModSounds() {}

    /** 预警红字出现时的防空警报（约 6.4s）。 */
    public static final SoundEvent BOMB_WARN = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "unstable_bomb.warn"));
    /** 落地爆炸的沉闷巨响（约 6.8s）。 */
    public static final SoundEvent BOMB_DETONATE = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "unstable_bomb.detonate"));
}
