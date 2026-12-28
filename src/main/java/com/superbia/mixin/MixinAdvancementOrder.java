package com.superbia.mixin;

import net.minecraft.advancements.AdvancementNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 让**我们自己的**进度节点按固定顺序排列。
 *
 * <h2>为什么需要这个</h2>
 * 1.21 的原版进度**不再读取 JSON 里的 x / y**：位置由服务端
 * {@code TreeNodePosition}（Reingold–Tilford 布局）自动计算，而布局顺序直接来自
 * {@code AdvancementNode#children()} 的迭代顺序。
 * 那个集合是 fastutil 的 {@code ReferenceOpenHashSet} —— **按对象身份哈希**排序，
 * 也就是说同一层兄弟节点的上下顺序在每个 JVM 里都可能是随机的，
 * 无法通过数据包控制。
 *
 * <h2>做法</h2>
 * 对 {@code superbia:} 命名空间下的子节点按 {@link #ORDER} 里声明的顺序排序后返回；
 * 其它命名空间（原版与扩展）原样返回，不做任何改动。
 *
 * <p>{@code require = 0}：注入失败时退回原版行为（顺序随机），不会崩。</p>
 */
@Mixin(AdvancementNode.class)
public abstract class MixinAdvancementOrder {

    /** 期望的显示顺序（自上而下）。未列出的节点排在最后，按 id 字典序。 */
    private static final List<String> ORDER = List.of(
            "superbia:progress/craftingtable",
            "superbia:progress/artbedrock",
            "superbia:progress/artbedrockweapon",
            "superbia:progress/artbedrockgear",
            "superbia:progress/mattercompressor",
            "superbia:progress/microblackhole",
            "superbia:progress/originanalyst",
            "superbia:progress/powerofcore",
            "superbia:progress/pressurecooker",
            "superbia:progress/buildpressurecooker",
            "superbia:progress/darkmatterlab",
            "superbia:progress/artdarkmatter",
            "superbia:progress/galaxyinjar",
            "superbia:progress/virtualuniverse",
            "superbia:progress/origincore",
            "superbia:progress/unstableingot",
            "superbia:progress/stableingot",
            "superbia:progress/superbiasword",
            "superbia:progress/superbiagear"
    );

    @Inject(method = "children", at = @At("RETURN"), cancellable = true, require = 0)
    private void superbia$orderChildren(CallbackInfoReturnable<Iterable<AdvancementNode>> cir) {
        List<AdvancementNode> children = new ArrayList<>();
        for (AdvancementNode child : cir.getReturnValue()) {
            children.add(child);
        }
        if (children.size() < 2) {
            return;
        }
        for (AdvancementNode child : children) {
            if (!child.holder().id().getNamespace().equals("superbia")) {
                return;                       // 混入外部命名空间的节点 → 不动
            }
        }
        children.sort(Comparator
                .comparingInt((AdvancementNode n) -> {
                    int i = ORDER.indexOf(n.holder().id().toString());
                    return i < 0 ? Integer.MAX_VALUE : i;
                })
                .thenComparing(n -> n.holder().id().toString()));
        cir.setReturnValue(children);
    }
}
