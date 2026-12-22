package com.superbia.item;

import com.superbia.ModDataComponents;
import com.superbia.storage.data.ArrayDriveContents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.UUID;

/**
 * Block item of the Artificial Black Hole Drive Array. When the array is dismantled the stack carries
 * the installed drives ({@code superbia:array_drives}) and the carried channel binding
 * ({@code superbia:array_channel}); placement is handled entirely by the block / block entity.
 */
public class BlackholeDriveArrayItem extends BlockItem {
    public BlackholeDriveArrayItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        ArrayDriveContents contents = stack.get(ModDataComponents.ARRAY_DRIVES.get());
        int carried = contents == null ? 0 : contents.size();
        tooltip.add(Component.translatable("tooltip.superbia.array.drives", carried)
                .withStyle(ChatFormatting.GRAY));
        UUID channel = stack.get(ModDataComponents.ARRAY_CHANNEL.get());
        if (channel != null) {
            String channelName = stack.get(ModDataComponents.ARRAY_CHANNEL_NAME.get());
            String shown = channelName == null || channelName.isBlank()
                    ? channel.toString().substring(0, 8) : channelName;
            tooltip.add(Component.translatable("tooltip.superbia.array.channel_bound",
                    shown).withStyle(ChatFormatting.LIGHT_PURPLE));
        } else {
            tooltip.add(Component.translatable("tooltip.superbia.array.channel_none")
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
