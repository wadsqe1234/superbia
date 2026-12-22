package com.superbia.item;

import com.superbia.ModDataComponents;
import com.superbia.storage.ReaderBindingService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.UUID;

/**
 * Portable Black Hole Information Reader: right-click opens its bound channel directly, or the
 * channel list to choose a binding while it is unbound.
 */
public class PortableBlackholeReaderItem extends Item {
    public PortableBlackholeReaderItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            ReaderBindingService.openFromMobile(serverPlayer, hand, stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        UUID channel = stack.get(ModDataComponents.READER_CHANNEL.get());
        if (channel == null) {
            tooltip.add(Component.translatable("tooltip.superbia.mobile_reader.unbound")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        String name = stack.get(ModDataComponents.READER_CHANNEL_NAME.get());
        String shown = name == null || name.isBlank() ? channel.toString().substring(0, 8) : name;
        tooltip.add(Component.translatable("tooltip.superbia.mobile_reader.bound", shown)
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
