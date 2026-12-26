package com.superbia;

import com.superbia.block.ArtificialBedrockBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Superbia 26-line block registry, migrated incrementally from the 1.21.1 definitions.
 * This batch contains the two blocks without block entities; block-item registrations still
 * use the shared {@link ModItems#ITEMS} register exactly as on the upstream line.
 */
public final class ModBlocks {
    private ModBlocks() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Superbia.MODID);

    /** Kept registered for later block-entity batches; empty until those classes migrate. */
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Superbia.MODID);

    /** 人造基岩：外观同原版基岩（偏浅），硬度同黑曜石。 */
    public static final DeferredBlock<ArtificialBedrockBlock> ARTIFICIAL_BEDROCK =
            BLOCKS.registerBlock("artificial_bedrock", ArtificialBedrockBlock::new, properties -> properties
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(100.0F, 3600.0F)         // 硬度为黑曜石的两倍（100），抗爆 3600
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.STONE));

    public static final DeferredItem<net.minecraft.world.item.BlockItem> ARTIFICIAL_BEDROCK_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("artificial_bedrock", ARTIFICIAL_BEDROCK,
                    properties -> properties.rarity(Rarity.RARE));

    /** 太虚本源之块：9 锭 → 1 块（1 块 → 9 锭）。 */
    public static final DeferredBlock<Block> SUPERBIA_BLOCK =
            BLOCKS.registerSimpleBlock("superbia_block", properties -> properties
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(3.0F, 3600.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops());

    public static final DeferredItem<net.minecraft.world.item.BlockItem> SUPERBIA_BLOCK_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("superbia_block", SUPERBIA_BLOCK, properties -> properties
                            .rarity(Rarity.EPIC)
                            .fireResistant()
                            .component(DataComponents.ITEM_NAME,
                                    Component.translatable("block.superbia.superbia_block")
                                            .withStyle(ChatFormatting.RED)));

    /** 傲慢工坊：9×9 合成台，带 82 槽方块实体与菜单。 */
    public static final DeferredBlock<com.superbia.block.PrideCraftingTableBlock> PRIDE_CRAFTING_TABLE =
            BLOCKS.registerBlock("pride_crafting_table", com.superbia.block.PrideCraftingTableBlock::new,
                    properties -> properties.mapColor(MapColor.COLOR_BLACK)
                            .instrument(NoteBlockInstrument.BASEDRUM)
                            .strength(3.0F, 3600.0F)
                            .sound(SoundType.METAL));

    public static final DeferredItem<net.minecraft.world.item.BlockItem> PRIDE_CRAFTING_TABLE_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("pride_crafting_table", PRIDE_CRAFTING_TABLE,
                    properties -> properties.rarity(Rarity.EPIC));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.superbia.block.PrideCraftingTableBlockEntity>>
            PRIDE_CRAFTING_TABLE_BE = BLOCK_ENTITIES.register("pride_crafting_table",
                    () -> new BlockEntityType<>(com.superbia.block.PrideCraftingTableBlockEntity::new,
                            PRIDE_CRAFTING_TABLE.get()));

    /** 傲慢凝聚器：自发光/无遮挡玻璃机器，吞入物品累积进度产出微型黑洞。 */
    public static final DeferredBlock<com.superbia.block.PrideCompressorBlock> PRIDE_COMPRESSOR =
            BLOCKS.registerBlock("pride_matter_compressor", com.superbia.block.PrideCompressorBlock::new,
                    properties -> properties.mapColor(MapColor.COLOR_BLACK)
                            .instrument(NoteBlockInstrument.BASEDRUM)
                            .strength(3.0F, 3600.0F)
                            .lightLevel(state -> 15)
                            .noOcclusion()
                            .sound(SoundType.METAL));

    public static final DeferredItem<net.minecraft.world.item.BlockItem> PRIDE_COMPRESSOR_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("pride_matter_compressor", PRIDE_COMPRESSOR,
                    properties -> properties.rarity(Rarity.EPIC));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.superbia.block.PrideCompressorBlockEntity>>
            PRIDE_COMPRESSOR_BE = BLOCK_ENTITIES.register("pride_matter_compressor",
                    () -> new BlockEntityType<>(com.superbia.block.PrideCompressorBlockEntity::new,
                            PRIDE_COMPRESSOR.get()));

    /** 暗物质实验室：使用微型人造黑洞作催化剂生产人造暗物质。 */
    public static final DeferredBlock<com.superbia.block.DarkMatterLabBlock> DARK_MATTER_LAB =
            BLOCKS.registerBlock("dark_matter_lab", com.superbia.block.DarkMatterLabBlock::new,
                    properties -> properties.mapColor(MapColor.COLOR_PURPLE)
                            .instrument(NoteBlockInstrument.BASEDRUM)
                            .strength(3.0F, 3600.0F)
                            .lightLevel(state -> 15)
                            .noOcclusion()
                            .sound(SoundType.METAL));

    public static final DeferredItem<net.minecraft.world.item.BlockItem> DARK_MATTER_LAB_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("dark_matter_lab", DARK_MATTER_LAB,
                    properties -> properties.rarity(Rarity.EPIC));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.superbia.block.DarkMatterLabBlockEntity>>
            DARK_MATTER_LAB_BE = BLOCK_ENTITIES.register("dark_matter_lab",
                    () -> new BlockEntityType<>(com.superbia.block.DarkMatterLabBlockEntity::new,
                            DARK_MATTER_LAB.get()));

    /** 本源解析器：九种基础材料配合一个微型人造黑洞产出对应核心。 */
    public static final DeferredBlock<com.superbia.block.OriginAnalystBlock> ORIGIN_ANALYST =
            BLOCKS.registerBlock("pride_origin_analyst", com.superbia.block.OriginAnalystBlock::new,
                    properties -> properties.mapColor(MapColor.COLOR_BLACK)
                            .instrument(NoteBlockInstrument.BASEDRUM)
                            .strength(3.0F, 3600.0F)
                            .lightLevel(state -> 8)
                            .noOcclusion()
                            .sound(SoundType.METAL));

    public static final DeferredItem<net.minecraft.world.item.BlockItem> ORIGIN_ANALYST_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("pride_origin_analyst", ORIGIN_ANALYST,
                    properties -> properties.rarity(Rarity.EPIC));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.superbia.block.OriginAnalystBlockEntity>>
            ORIGIN_ANALYST_BE = BLOCK_ENTITIES.register("pride_origin_analyst",
                    () -> new BlockEntityType<>(com.superbia.block.OriginAnalystBlockEntity::new,
                            ORIGIN_ANALYST.get()));

    /** Nether pressure cooker core. Shell/port formation blocks are staged for a later batch. */
    public static final DeferredBlock<com.superbia.block.NetherPressureCoreBlock> NETHER_PRESSURE_CORE =
            BLOCKS.registerBlock("nether_pressure_core", com.superbia.block.NetherPressureCoreBlock::new,
                    properties -> com.superbia.block.NetherPressureCoreBlock.defaultProperties());

    public static final DeferredItem<net.minecraft.world.item.BlockItem> NETHER_PRESSURE_CORE_ITEM =
            ModItems.ITEMS.registerSimpleBlockItem("nether_pressure_core", NETHER_PRESSURE_CORE,
                    properties -> properties.rarity(Rarity.EPIC));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.superbia.block.NetherPressureCoreBlockEntity>>
            NETHER_PRESSURE_CORE_BE = BLOCK_ENTITIES.register("nether_pressure_core",
                    () -> new BlockEntityType<>(com.superbia.block.NetherPressureCoreBlockEntity::create,
                            NETHER_PRESSURE_CORE.get()));

    public static final DeferredBlock<com.superbia.block.NetherPressureShellBlock> NETHER_PRESSURE_SHELL =
            BLOCKS.registerBlock("nether_pressure_shell", com.superbia.block.NetherPressureShellBlock::new,
                    properties -> com.superbia.block.NetherPressureShellBlock.defaultProperties());

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.superbia.block.NetherPressureShellBlock.NetherPressureShellBlockEntity>>
            NETHER_PRESSURE_SHELL_BE = BLOCK_ENTITIES.register("nether_pressure_shell",
                    () -> new BlockEntityType<>(com.superbia.block.NetherPressureShellBlock.NetherPressureShellBlockEntity::create,
                            NETHER_PRESSURE_SHELL.get()));

    /** Legacy visible ports, retained without item form for old structures. */
    public static final DeferredBlock<com.superbia.block.NetherPressurePortBlock> NETHER_PRESSURE_PORT =
            BLOCKS.registerBlock("nether_pressure_port", com.superbia.block.NetherPressurePortBlock::new,
                    properties -> com.superbia.block.NetherPressurePortBlock.defaultProperties());

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.superbia.block.NetherPressurePortBlock.NetherPressurePortBlockEntity>>
            NETHER_PRESSURE_PORT_BE = BLOCK_ENTITIES.register("nether_pressure_port",
                    () -> new BlockEntityType<>(com.superbia.block.NetherPressurePortBlock.NetherPressurePortBlockEntity::create,
                            NETHER_PRESSURE_PORT.get()));
}
