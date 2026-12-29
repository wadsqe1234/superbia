package com.superbia.event;

import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Superbia-series animal armor protects its wearer by cancelling the incoming damage event.
 *
 * <p>{@link LivingIncomingDamageEvent} is fired for every {@link LivingEntity} (not only players)
 * after invulnerability checks and before any mitigation. Cancelling it here means a horse or wolf
 * wearing a Superbia animal armor (horse, wolf, nautilus or harness) takes no damage from the event,
 * regardless of armor toughness, armor-piercing tags or vanilla durability absorption. Only the
 * wearer carrying our armor in its BODY slot is affected; entities without either item are untouched.
 * The two Artificial Bedrock animal armors are intentionally not handled here.</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class SuperbiaAnimalArmorGuard {
    private SuperbiaAnimalArmorGuard() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity wearer = event.getEntity();
        if (wearer.level().isClientSide()) {
            return;
        }
        ItemStack bodyArmor = wearer.getItemBySlot(EquipmentSlot.BODY);
        if (bodyArmor.is(ModItems.SUPERBIA_HORSE_ARMOR.get())
                || bodyArmor.is(ModItems.SUPERBIA_WOLF_ARMOR.get())
                || bodyArmor.is(ModItems.SUPERBIA_NAUTILUS_ARMOR.get())
                || bodyArmor.is(ModItems.SUPERBIA_HARNESS.get())) {
            event.setCanceled(true);
        }
    }

    /**
     * Server-side cleanup fallback for effects already present (or applied while the mixin was
     * bypassed/unavailable) on any entity wearing a Superbia animal armor. Entry rejection
     * in {@code MixinLivingEntityEffects} remains the zero-delay primary defense.
     */
    @SubscribeEvent
    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity wearer) || wearer.level().isClientSide()) {
            return;
        }
        if (ArmorAbilities.isWearingSuperbiaAnimalArmor(wearer)) {
            ArmorAbilities.removeNonBeneficialEffects(wearer);
        }
    }
}
