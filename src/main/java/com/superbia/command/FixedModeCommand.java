package com.superbia.command;

import com.mojang.brigadier.CommandDispatcher;
import com.superbia.event.FixedMode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;

/** Operator exit for fixed mode: only changes the switch, never restores or copies items. */
public final class FixedModeCommand {
    private FixedModeCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("superbia")
                .then(Commands.literal("fixed")
                        .then(Commands.literal("off")
                                .requires(source -> source.permissions().hasPermission(
                                        net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(ctx -> off(ctx.getSource(),
                                                EntityArgument.getPlayers(ctx, "targets")))))));
    }

    private static int off(CommandSourceStack source, Collection<ServerPlayer> targets) {
        for (ServerPlayer player : targets) {
            FixedMode.setEnabled(player, false);
            player.sendOverlayMessage(Component.translatable("message.superbia.fixed_mode.off"));
        }
        source.sendSuccess(() -> Component.translatable("commands.superbia.fixed.off.success", targets.size()), true);
        return targets.size();
    }
}
