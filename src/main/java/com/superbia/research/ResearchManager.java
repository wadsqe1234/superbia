package com.superbia.research;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 研发核心逻辑：手动开始、按阶段推进、阶段完成判定、解锁查询。
 */
public final class ResearchManager {
    private ResearchManager() {}

    public static Map<ResourceLocation, ResearchDefinition> definitions() {
        return ResearchData.server().isEmpty() ? ResearchData.client() : ResearchData.server();
    }

    /** 玩家手动开始一个研发（需要前置完成、且尚未开始/完成）。 */
    public static boolean start(ServerPlayer player, ResourceLocation id) {
        ResearchDefinition def = definitions().get(id);
        if (def == null) {
            return false;
        }
        ResearchProgress data = ModAttachments.of(player);
        if (data.isCompleted(id) || data.isStarted(id)) {
            return false;
        }
        if (!prerequisitesMet(player, def)) {
            return false;
        }
        data.markStarted(id.toString());
        data.setStage(id.toString(), 0);
        ModAttachments.set(player, data);
        player.displayClientMessage(Component.translatable("research.superbia.started",
                Component.translatable("research.superbia." + id.getPath() + ".title")), true);
        return true;
    }

    /** 推进某类目标（只对"已开始且未完成"的节点的当前阶段生效）。 */
    public static void progress(ServerPlayer player, ResearchObjective.Kind kind,
                                Predicate<ResearchObjective> filter, int amount) {
        var definitions = definitions();
        if (definitions.isEmpty() || amount <= 0) {
            return;
        }
        ResearchProgress data = ModAttachments.of(player);
        boolean changed = false;

        for (var entry : definitions.entrySet()) {
            ResourceLocation id = entry.getKey();
            if (data.isCompleted(id) || !data.isStarted(id)) {
                continue;
            }
            ResearchDefinition def = entry.getValue();
            int stage = data.stageOf(id.toString());
            List<ResearchObjective> objectives = def.objectivesOfStage(stage);
            if (objectives.isEmpty()) {
                continue;
            }
            int base = def.stageOffset(stage);
            List<Integer> counters = data.countersFor(id.toString(), def.totalObjectives());

            boolean touched = false;
            for (int i = 0; i < objectives.size(); i++) {
                ResearchObjective objective = objectives.get(i);
                if (objective.kind() != kind || !filter.test(objective)) {
                    continue;
                }
                int target = objective.targetCount();
                int index = base + i;
                int current = counters.get(index);
                if (current >= target) {
                    continue;
                }
                counters.set(index, Math.min(target, current + amount));
                touched = true;
            }
            if (touched) {
                changed = true;
                advanceIfStageDone(player, data, id, def, stage, objectives, counters, base);
            }
        }
        if (changed) {
            ModAttachments.set(player, data);
        }
    }

    /** 当前阶段是否全部达成；达成则进入下一阶段或直接完成。 */
    private static void advanceIfStageDone(ServerPlayer player, ResearchProgress data, ResourceLocation id,
                                           ResearchDefinition def, int stage,
                                           List<ResearchObjective> objectives, List<Integer> counters, int base) {
        for (int i = 0; i < objectives.size(); i++) {
            if (counters.get(base + i) < objectives.get(i).targetCount()) {
                return;
            }
        }
        Component title = Component.translatable("research.superbia." + id.getPath() + ".title");
        if (stage + 1 < def.stageCount()) {
            data.setStage(id.toString(), stage + 1);
            player.displayClientMessage(Component.translatable("research.superbia.stage.done",
                    title, stage + 1, def.stageCount()), true);
        } else {
            // 所有阶段完成 → 进入"待确认"，需要玩家回到终端点击"完成研发"
            data.setStage(id.toString(), def.stageCount());
            player.displayClientMessage(Component.translatable("research.superbia.ready", title), true);
        }
    }

    /** 重置所有已开始但未完成的研发，返回数量。 */
    public static int resetStarted(ServerPlayer player) {
        ResearchProgress data = ModAttachments.of(player);
        int count = data.resetStarted();
        ModAttachments.set(player, data);
        return count;
    }

    /** 重置玩家的全部研发数据。 */
    public static void resetAll(ServerPlayer player) {
        ResearchProgress data = ModAttachments.of(player);
        data.resetAll();
        ModAttachments.set(player, data);
    }

    /** 直接把某个节点的所有阶段目标填满并标记完成。 */
    public static void forceComplete(ServerPlayer player, ResearchProgress data,
                                     ResourceLocation id, ResearchDefinition def) {
        List<Integer> counters = data.countersFor(id.toString(), def.totalObjectives());
        for (int i = 0; i < counters.size(); i++) {
            counters.set(i, 0);
        }
        int index = 0;
        for (ResearchStage stage : def.stages()) {
            for (ResearchObjective objective : stage.objectives()) {
                counters.set(index++, objective.targetCount());
            }
        }
        data.markStarted(id.toString());
        data.setStage(id.toString(), def.stageCount() - 1);
        data.markCompleted(id.toString());
    }

    /** 完成所有"已开始但未完成"的研发，返回数量。 */
    public static int completeStarted(ServerPlayer player) {
        ResearchProgress data = ModAttachments.of(player);
        int count = 0;
        for (var entry : definitions().entrySet()) {
            if (data.isStarted(entry.getKey()) && !data.isCompleted(entry.getKey())) {
                forceComplete(player, data, entry.getKey(), entry.getValue());
                count++;
            }
        }
        ModAttachments.set(player, data);
        return count;
    }

    /** 完成全部研发，返回数量。 */
    public static int completeAll(ServerPlayer player) {
        ResearchProgress data = ModAttachments.of(player);
        for (var entry : definitions().entrySet()) {
            forceComplete(player, data, entry.getKey(), entry.getValue());
        }
        ModAttachments.set(player, data);
        return definitions().size();
    }

    /** 玩家是否处于"所有阶段已完成，等待确认"的状态。 */
    public static boolean awaitingConfirmation(ResearchProgress data, ResourceLocation id,
                                               ResearchDefinition def) {
        return data.isStarted(id) && !data.isCompleted(id)
                && data.stageOf(id.toString()) >= def.stageCount();
    }

    /** 确认完成：把"待确认"的研发正式标记为完成（此时才解锁内容）。 */
    public static boolean confirm(ServerPlayer player, ResourceLocation id) {
        ResearchDefinition def = definitions().get(id);
        if (def == null) {
            return false;
        }
        ResearchProgress data = ModAttachments.of(player);
        if (!awaitingConfirmation(data, id, def)) {
            return false;
        }
        data.markCompleted(id.toString());
        ModAttachments.set(player, data);
        player.displayClientMessage(Component.translatable("research.superbia.completed",
                Component.translatable("research.superbia." + id.getPath() + ".title")), true);
        playCompletionSound(player, def);
        return true;
    }

    /** 研发完成音效：初级/进阶/高级 = 升级音效，终极 = 挑战完成音效。 */
    private static void playCompletionSound(ServerPlayer player, ResearchDefinition def) {
        net.minecraft.sounds.SoundEvent sound =
                def.tier() == ResearchTier.ULTIMATE
                        ? net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE
                        : net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP;
        player.playNotifySound(sound, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    /** 特殊击杀（ForceKill 等无伤害来源的方式）手动记一次击杀。 */
    public static void notifyKill(ServerPlayer player, net.minecraft.world.entity.Entity target) {
        net.minecraft.resources.ResourceLocation type =
                net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        progress(player, ResearchObjective.Kind.KILL,
                objective -> objective.target().map(type::equals).orElse(false), 1);
    }

    /** 某个配方组是否已解锁。 */
    public static boolean isUnlocked(ServerPlayer player, String group) {
        if (group == null || group.isBlank()) {
            return true;
        }
        ResearchProgress data = ModAttachments.of(player);
        for (var entry : definitions().entrySet()) {
            ResearchDefinition def = entry.getValue();
            if (def.unlocks().contains(group) && data.isCompleted(entry.getKey())) {
                return true;
            }
        }
        return false;
    }

    /** 玩家版重载：非服务端玩家直接放行（客户端不做判定）。 */
    public static boolean isUnlocked(net.minecraft.world.entity.player.Player player, String group) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return true;
        }
        return isUnlocked(serverPlayer, group);
    }

    /** 前置是否全部完成。 */
    public static boolean prerequisitesMet(ServerPlayer player, ResearchDefinition def) {
        ResearchProgress data = ModAttachments.of(player);
        for (ResourceLocation req : def.requires()) {
            if (!data.isCompleted(req)) {
                return false;
            }
        }
        return true;
    }
}
