package com.superbia.item;

import com.superbia.bomb.OpenBombScreenPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 不稳定星辰物质湮灭弹：右键打开坐标发射界面。 */
public class UnstableSuperbiaBombItem extends Item {
    public UnstableSuperbiaBombItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(stack)) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            OpenBombScreenPayload.send(serverPlayer,
                    com.superbia.SuperbiaConfig.bombBlockDestructionAllowed());
        }
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }
}
