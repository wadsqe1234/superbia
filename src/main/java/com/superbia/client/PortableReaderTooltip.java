package com.superbia.client;

import com.superbia.Superbia;
import com.superbia.block.ReaderRegistrations;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Adds the current key binding (including player rebinds) to the portable reader tooltip. */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class PortableReaderTooltip {
    private PortableReaderTooltip() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTooltip(ItemTooltipEvent event) {
        if (!event.getItemStack().is(ReaderRegistrations.MOBILE_READER.get())) {
            return;
        }
        Component hint = Component.translatable("tooltip.superbia.mobile_reader.key_hint",
                        StorageKeyMappings.ACCESS_STORAGE.getTranslatedKeyMessage())
                .withStyle(ChatFormatting.YELLOW);
        var lines = event.getToolTip();
        String registryName = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem()).toString();
        int insertAt = lines.size();
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (registryName.equals(lines.get(i).getString())) {
                insertAt = i;
                break;
            }
        }
        lines.add(insertAt, hint);
    }
}
