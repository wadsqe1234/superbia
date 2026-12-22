package com.superbia.item;

import com.superbia.ModDataComponents;
import com.superbia.storage.data.DriveStats;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Artificial Black Hole Drive: a single-slot storage handle. Its content lives in world data under the
 * drive UUID carried by the {@code superbia:drive_id} component; the stack only holds the UUID and a
 * display-only {@link DriveStats} cache. No right-click behaviour.
 */
public class ArtificialBlackholeDriveItem extends Item {
    public ArtificialBlackholeDriveItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        UUID id = stack.get(ModDataComponents.DRIVE_ID.get());
        if (id == null) {
            tooltip.add(Component.translatable("tooltip.superbia.drive.unbound").withStyle(ChatFormatting.GRAY));
            return;
        }
        DriveStats stats = stack.get(ModDataComponents.DRIVE_STATS.get());
        int usedTypes = stats == null ? 0 : stats.usedTypes();
        long totalCount = stats == null ? 0L : stats.totalCount();
        tooltip.add(Component.translatable("tooltip.superbia.drive.types",
                String.format(Locale.ROOT, "%,d", usedTypes)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.superbia.drive.total",
                String.format(Locale.ROOT, "%,d", totalCount)).withStyle(ChatFormatting.GRAY));
    }
}
