package com.superbia.research;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** 把研发目标翻译成人能读的文本（用于界面与提示）。 */
public final class ObjectiveText {
    private ObjectiveText() {}

    /** 目标的一句话描述（含目标名称，不含进度）。 */
    public static Component describe(ResearchObjective objective) {
        String targetName = nameOf(objective);
        return switch (objective.kind()) {
            case KILL -> Component.translatable("research.superbia.objective.kill", targetName, objective.count());
            case OBSERVE -> Component.translatable("research.superbia.objective.observe",
                    targetName, String.format("%.1f", objective.seconds()), objective.count());
            case OBSERVE_BLOCK -> Component.translatable("research.superbia.objective.observe_block",
                    targetName, String.format("%.1f", objective.seconds()), objective.count());
            case BREAK_ITEM -> Component.translatable("research.superbia.objective.break_item",
                    targetName, objective.count());
            case WALK_EQUIPPED -> Component.translatable("research.superbia.objective.walk",
                    objective.count());
            case DEPLETE_DURABILITY -> Component.translatable("research.superbia.objective.durability",
                    targetName, objective.count());
            case COLLECT -> Component.translatable("research.superbia.objective.collect",
                    targetName, objective.count());
            case CRAFT -> Component.translatable("research.superbia.objective.craft",
                    targetName, objective.count());
            case PLACE_BLOCK -> Component.translatable("research.superbia.objective.place",
                    targetName, objective.count());
            case BREAK_BLOCK -> Component.translatable("research.superbia.objective.break",
                    targetName, objective.count());
            case USE_ITEM -> Component.translatable("research.superbia.objective.use",
                    targetName, objective.count());
            case HAVE_ITEM -> Component.translatable("research.superbia.objective.have",
                    targetName, objective.count());
            case HAVE_ALL -> Component.translatable("research.superbia.objective.have_all",
                    objective.label().isBlank() ? "物品" : objective.label(),
                    objective.items().size(), objective.count());
            case DIMENSION -> Component.translatable("research.superbia.objective.dimension", targetName);
            case BIOME -> Component.translatable("research.superbia.objective.biome", targetName);
            case HEIGHT -> heightText(objective);
        };
    }

    /** 目标名称：优先用物品标签的语言键，其次用物品/实体显示名。 */
    private static String nameOf(ResearchObjective objective) {
        if (objective.tag().isPresent()) {
            String tag = objective.tag().get().toString();
            String key = "research.superbia.tag." + objective.tag().get().getPath();
            Component translated = Component.translatable(key);
            if (!translated.getString().equals(key)) {
                return translated.getString();
            }
            return "#" + tag;
        }
        String target = objective.target().map(Object::toString).orElse("");
        return displayName(target);
    }

    private static Component heightText(ResearchObjective objective) {
        if (objective.max() == Integer.MAX_VALUE) {
            return Component.translatable("research.superbia.objective.height.above", objective.min());
        }
        if (objective.min() == Integer.MIN_VALUE) {
            return Component.translatable("research.superbia.objective.height.below", objective.max());
        }
        return Component.translatable("research.superbia.objective.height",
                objective.min(), objective.max());
    }

    /** 目标右侧的进度文本，例如 "13 / 20"。 */
    public static String progress(ResearchObjective objective, int current) {
        return current + " / " + objective.targetCount();
    }

    /** 用物品/方块的显示名代替 id，便于阅读。 */
    private static String displayName(String id) {
        if (id == null || id.isBlank()) {
            return "";
        }
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            return id;
        }
        var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        if (items.containsKey(rl) && items.get(rl) != net.minecraft.world.item.Items.AIR) {
            return items.get(rl).getDescription().getString();
        }
        var entities = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
        if (entities.containsKey(rl)) {
            return Component.translatable(entities.get(rl).getDescriptionId()).getString();
        }
        var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        if (blocks.containsKey(rl) && blocks.get(rl) != net.minecraft.world.level.block.Blocks.AIR) {
            return blocks.get(rl).getName().getString();
        }
        // 维度 / 群系：用原版的短键（the_end → 末地）
        String shortKey = rl.getPath();
        Component translated = Component.translatable(shortKey);
        return translated.getString().equals(shortKey) ? id : translated.getString();
    }

    /** 目标左侧的对勾/圆点。 */
    public static Component marker(boolean done) {
        return done
                ? Component.literal("✔ ").withStyle(ChatFormatting.GREEN)
                : Component.literal("• ").withStyle(ChatFormatting.GRAY);
    }
}
