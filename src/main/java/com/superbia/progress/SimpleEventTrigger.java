package com.superbia.progress;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import net.minecraft.advancements.criterion.EntityPredicate;
import net.minecraft.advancements.criterion.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

/**
 * 通用"一次性事件"触发器：玩家触发了某件事就达成，JSON 里不需要写任何条件。
 *
 * <pre>
 * "criteria": { "done": { "trigger": "superbia:cooker_formed" } }
 * </pre>
 */
public class SimpleEventTrigger extends SimpleCriterionTrigger<SimpleEventTrigger.TriggerInstance> {

    @Override
    public Codec<TriggerInstance> codec() {
        return TriggerInstance.CODEC;
    }

    /** 事件发生：把所有监听该触发器的玩家条件标记为达成。 */
    public void trigger(ServerPlayer player) {
        this.trigger(player, instance -> true);
    }

    /** 无条件实例：条件永远成立，触发即完成。 */
    public record TriggerInstance(Optional<ContextAwarePredicate> player)
            implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<TriggerInstance> CODEC =
                RecordCodecBuilder.create(instance -> instance.group(
                                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player")
                                        .forGetter(TriggerInstance::player))
                        .apply(instance, TriggerInstance::new));

        @Override
        public Optional<ContextAwarePredicate> player() {
            return player;
        }
    }
}
