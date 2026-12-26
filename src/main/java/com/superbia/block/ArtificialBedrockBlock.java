package com.superbia.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * 人造基岩：素材与外观沿用原版基岩（整体调浅），硬度/抗爆与本原版**黑曜石**一致。
 *
 * 获取方式：在傲慢工坊的 9×9 网格里铺满黑曜石。
 * 数值后续可能调整，集中放在构造函数里便于改。
 */
public class ArtificialBedrockBlock extends Block {
    public ArtificialBedrockBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }
}
