package com.superbia.event;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.superbia.Superbia;
import com.superbia.research.ModAttachments;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * 研发系统调试命令（权限等级 2，普通玩家无法使用）：
 *
 * <pre>
 * /superbia_research list   —— 列出所有研发节点与自己的完成状态
 * </pre>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ResearchCommand {
    private ResearchCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("superbia_research")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("list").executes(context -> {
                    CommandSourceStack source = context.getSource();
                    ServerPlayer player = source.getPlayerOrException();
                    var definitions = com.superbia.research.ResearchData.server();
                    var data = ModAttachments.of(player);

                    source.sendSuccess(() -> Component.literal("§6[Superbia] 研发节点：" +
                            definitions.size() + " 个"), false);
                    for (var entry : definitions.entrySet()) {
                        String id = entry.getKey().toString();
                        String titleKey = "research.superbia." + entry.getKey().getPath() + ".title";
                        boolean done = data.isCompleted(id);
                        var def = entry.getValue();
                        int total = def.totalObjectives();
                        int stage = Math.min(data.stageOf(id), def.stageCount() - 1);
                        var stageObjectives = def.objectivesOfStage(stage);
                        int base = def.stageOffset(stage);
                        var counters = data.countersFor(id, total);
                        StringBuilder progress = new StringBuilder();
                        for (int i = 0; i < stageObjectives.size(); i++) {
                            if (i > 0) {
                                progress.append(" ");
                            }
                            progress.append(counters.get(base + i)).append('/')
                                    .append(stageObjectives.get(i).targetCount());
                        }
                        if (def.stageCount() > 1) {
                            progress.append("  [阶段 ").append(stage + 1).append("/")
                                    .append(def.stageCount()).append("]");
                        }
                        if (!done && !data.isStarted(id)) {
                            progress.append("  [未开始]");
                        }
                        source.sendSuccess(() -> Component.literal(
                                (done ? "§a✔ " : "§7✘ ") + Component.translatable(titleKey).getString()
                                        + " §8(" + id + ") §f" + progress), false);
                    }
                    return 1;
                }));

        root.then(Commands.literal("reset_started").executes(context -> {
            CommandSourceStack source = context.getSource();
            int count = com.superbia.research.ResearchManager.resetStarted(source.getPlayerOrException());
            source.sendSuccess(() -> Component.literal("§a已重置 " + count + " 个进行中的研发"), false);
            return count;
        }));

        root.then(Commands.literal("reset_all").executes(context -> {
            CommandSourceStack source = context.getSource();
            com.superbia.research.ResearchManager.resetAll(source.getPlayerOrException());
            source.sendSuccess(() -> Component.literal("§a已重置全部研发数据"), false);
            return 1;
        }));

        root.then(Commands.literal("complete_started").executes(context -> {
            CommandSourceStack source = context.getSource();
            int count = com.superbia.research.ResearchManager.completeStarted(source.getPlayerOrException());
            source.sendSuccess(() -> Component.literal("§a已直接完成 " + count + " 个进行中的研发"), false);
            return count;
        }));

        root.then(Commands.literal("complete_all").executes(context -> {
            CommandSourceStack source = context.getSource();
            int count = com.superbia.research.ResearchManager.completeAll(source.getPlayerOrException());
            source.sendSuccess(() -> Component.literal("§a已直接完成全部 " + count + " 个研发"), false);
            return count;
        }));

        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(root);
    }
}
