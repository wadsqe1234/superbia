package com.superbia;

import com.superbia.block.ArtificialBedrockBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Superbia 26-line block registry, migrated incrementally from the 1.21.1 definitions.
 * This batch contains the two blocks without block entities; block-item registrations still
 * use the shared {@link ModItems#ITEMS} register exactly as on the upstream line.
 */
public final class ModBlocks {
    private ModBlocks() {}

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(Registries.BLOCK, Superbia.MODID);

    /** Kept registered for later block-entity batches; empty until those classes migrate. */
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Superbia.MODID);

    /** 人造基岩：外观同原版基岩（偏浅），硬度同黑曜石。 */
    public static final DeferredHolder<Block, ArtificialBedrockBlock> ARTIFICIAL_BEDROCK =
            BLOCKS.register("artificial_bedrock", ArtificialBedrockBlock::new);

    public static final DeferredHolder<Item, BlockItem> ARTIFICIAL_BEDROCK_ITEM =
            ModItems.ITEMS.register("artificial_bedrock",
                    () -> new BlockItem(ARTIFICIAL_BEDROCK.get(),
                            new Item.Properties().rarity(Rarity.RARE)));

    /** 太虚本源之块：9 锭 → 1 块（1 块 → 9 锭）。 */
    public static final DeferredHolder<Block, Block> SUPERBIA_BLOCK =
            BLOCKS.register("superbia_block", () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(3.0F, 3600.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()));

    public static final DeferredHolder<Item, BlockItem> SUPERBIA_BLOCK_ITEM =
            ModItems.ITEMS.register("superbia_block",
                    () -> new BlockItem(SUPERBIA_BLOCK.get(), new Item.Properties()
                            .rarity(Rarity.EPIC)
                            .fireResistant()
                            .component(DataComponents.ITEM_NAME,
                                    Component.translatable("block.superbia.superbia_block")
                                            .withStyle(ChatFormatting.RED))));
}
