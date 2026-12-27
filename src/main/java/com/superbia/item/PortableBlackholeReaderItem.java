package com.superbia.item;

import com.superbia.ModDataComponents;
import com.superbia.storage.ReaderBindingService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Portable Black Hole Information Reader: right-click opens its bound channel directly, or the
 * channel list to choose a binding while it is unbound.
 *
 * <p>Target-26 adaptation: {@code use} returns the target {@link InteractionResult}
 * ({@code SUCCESS} on the client, {@code CONSUME} on the server — the old
 * {@code InteractionResultHolder.sidedSuccess} pair), reads the side through
 * {@code level.isClientSide()} and appends its tooltip through the target
 * {@link TooltipDisplay}/{@link Consumer} signature. The binding components and both tooltip
 * texts (unbound grey; bound channel name or 8-character UUID prefix in light purple) are
 * unchanged.</p>
 */
public class PortableBlackholeReaderItem extends Item {
    public PortableBlackholeReaderItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            ReaderBindingService.openFromMobile(serverPlayer, hand, stack);
        }
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        UUID channel = stack.get(ModDataComponents.READER_CHANNEL.get());
        if (channel == null) {
            tooltip.accept(Component.translatable("tooltip.superbia.mobile_reader.unbound")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        String name = stack.get(ModDataComponents.READER_CHANNEL_NAME.get());
        String shown = name == null || name.isBlank() ? channel.toString().substring(0, 8) : name;
        tooltip.accept(Component.translatable("tooltip.superbia.mobile_reader.bound", shown)
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
