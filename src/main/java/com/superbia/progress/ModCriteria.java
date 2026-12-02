package com.superbia.progress;

import com.superbia.Superbia;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 自定义进度触发器注册表。
 *
 * <p>每个触发器对应一种"事件"；进度 JSON 用 {@code superbia:<id>} 引用它。
 * 目前只有下界高压锅成形一种，后续若需要更多（右键核心、穿齐全套等）在这里加即可。</p>
 */
public final class ModCriteria {
    private ModCriteria() {}

    public static final DeferredRegister<net.minecraft.advancements.CriterionTrigger<?>> TRIGGERS =
            DeferredRegister.create(Registries.TRIGGER_TYPE, Superbia.MODID);

    /** 下界高压锅多方块结构首次成形。 */
    public static final DeferredHolder<net.minecraft.advancements.CriterionTrigger<?>, SimpleEventTrigger>
            COOKER_FORMED = TRIGGERS.register("cooker_formed", SimpleEventTrigger::new);

    /** 下界高压锅产出远古残骸（预留）。 */
    public static final DeferredHolder<net.minecraft.advancements.CriterionTrigger<?>, SimpleEventTrigger>
            COOKER_PRODUCED = TRIGGERS.register("cooker_produced", SimpleEventTrigger::new);

    /** 使用任意核心（预留）。 */
    public static final DeferredHolder<net.minecraft.advancements.CriterionTrigger<?>, SimpleEventTrigger>
            CORE_USED = TRIGGERS.register("core_used", SimpleEventTrigger::new);

    /** 穿齐傲慢四件套（预留）。 */
    public static final DeferredHolder<net.minecraft.advancements.CriterionTrigger<?>, SimpleEventTrigger>
            FULL_SUPERBIA_SET = TRIGGERS.register("full_superbia_set", SimpleEventTrigger::new);

    /** 穿齐人造基岩四件套（预留）。 */
    public static final DeferredHolder<net.minecraft.advancements.CriterionTrigger<?>, SimpleEventTrigger>
            FULL_BEDROCK_SET = TRIGGERS.register("full_bedrock_set", SimpleEventTrigger::new);
}
