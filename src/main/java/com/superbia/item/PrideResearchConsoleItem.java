package com.superbia.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;

/**
 * 本源研究终端的物品形态。
 *
 * <p>tooltip：名称下方先显示描述（灰色斜体），再显示一行<b>红色</b>的"未完成物品"，
 * 表示该方块的功能尚在开发中。</p>
 */
public class PrideResearchConsoleItem extends BlockItem {
    public PrideResearchConsoleItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.superbia.pride_research_console.desc")
                .withStyle(ChatFormatting.DARK_GRAY)
                .withStyle(ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.superbia.pride_research_console.wip")
                .withStyle(ChatFormatting.RED));
    }
}
