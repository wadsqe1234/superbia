package com.superbia;

import com.superbia.block.PrideCraftingTableBlock;
import com.superbia.block.PrideCraftingTableBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 方块 + 方块实体 + 方块物品。 */
public final class ModBlocks {
    private ModBlocks() {}

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(Registries.BLOCK, Superbia.MODID);

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Superbia.MODID);

    /** 9x9 合成台（傲慢工坊）。 */
    public static final DeferredHolder<Block, PrideCraftingTableBlock> PRIDE_CRAFTING_TABLE =
            BLOCKS.register("pride_crafting_table", PrideCraftingTableBlock::new);

    /** 方块物品：必须注册，否则方块无法被拾取/放置。 */
    public static final DeferredHolder<Item, BlockItem> PRIDE_CRAFTING_TABLE_ITEM =
            ModItems.ITEMS.register("pride_crafting_table",
                    () -> new BlockItem(PRIDE_CRAFTING_TABLE.get(), new Item.Properties().rarity(Rarity.EPIC)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PrideCraftingTableBlockEntity>> PRIDE_CRAFTING_TABLE_BE =
            BLOCK_ENTITIES.register("pride_crafting_table",
                    () -> BlockEntityType.Builder.of(PrideCraftingTableBlockEntity::new, PRIDE_CRAFTING_TABLE.get()).build(null));

    /** 傲慢凝聚器（压缩机）：吞任意物品累积进度，64000 个产出微型人造黑洞。 */
    /** 本源研究终端：研发系统的入口方块。 */
    public static final DeferredHolder<Block, com.superbia.block.PrideResearchConsoleBlock>
            PRIDE_RESEARCH_CONSOLE =
            BLOCKS.register("pride_research_console",
                    com.superbia.block.PrideResearchConsoleBlock::new);

    public static final DeferredHolder<Item, BlockItem> PRIDE_RESEARCH_CONSOLE_ITEM =
            ModItems.ITEMS.register("pride_research_console",
                    () -> new com.superbia.item.PrideResearchConsoleItem(
                            PRIDE_RESEARCH_CONSOLE.get(),
                            new Item.Properties().rarity(Rarity.EPIC)));

    public static final DeferredHolder<Block, com.superbia.block.PrideCompressorBlock> PRIDE_COMPRESSOR =
            BLOCKS.register("pride_matter_compressor", com.superbia.block.PrideCompressorBlock::new);

    public static final DeferredHolder<Item, BlockItem> PRIDE_COMPRESSOR_ITEM =
            ModItems.ITEMS.register("pride_matter_compressor",
                    () -> new BlockItem(PRIDE_COMPRESSOR.get(), new Item.Properties().rarity(Rarity.EPIC)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.superbia.block.PrideCompressorBlockEntity>>
            PRIDE_COMPRESSOR_BE = BLOCK_ENTITIES.register("pride_matter_compressor",
                    () -> BlockEntityType.Builder
                            .of(com.superbia.block.PrideCompressorBlockEntity::new, PRIDE_COMPRESSOR.get())
                            .build(null));

    /** 人造基岩：外观同原版基岩（偏浅），硬度同黑曜石。 */
    public static final DeferredHolder<Block, com.superbia.block.ArtificialBedrockBlock> ARTIFICIAL_BEDROCK =
            BLOCKS.register("artificial_bedrock", com.superbia.block.ArtificialBedrockBlock::new);

    public static final DeferredHolder<Item, BlockItem> ARTIFICIAL_BEDROCK_ITEM =
            ModItems.ITEMS.register("artificial_bedrock",
                    () -> new BlockItem(ARTIFICIAL_BEDROCK.get(),
                            new Item.Properties().rarity(Rarity.RARE)));   // 与普通金苹果同级

    /** 暗物质实验室：凭空生产「人造暗物质」（12 秒/份，装黑洞后 6 秒/份）。 */
    public static final DeferredHolder<Block, com.superbia.block.DarkMatterLabBlock> DARK_MATTER_LAB =
            BLOCKS.register("dark_matter_lab", com.superbia.block.DarkMatterLabBlock::new);

    public static final DeferredHolder<Item, BlockItem> DARK_MATTER_LAB_ITEM =
            ModItems.ITEMS.register("dark_matter_lab",
                    () -> new BlockItem(DARK_MATTER_LAB.get(), new Item.Properties().rarity(Rarity.EPIC)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.superbia.block.DarkMatterLabBlockEntity>>
            DARK_MATTER_LAB_BE = BLOCK_ENTITIES.register("dark_matter_lab",
                    () -> BlockEntityType.Builder
                            .of(com.superbia.block.DarkMatterLabBlockEntity::new, DARK_MATTER_LAB.get())
                            .build(null));

    /** 下界高压锅：远古记忆核心为催化剂，投入下界岩/玄武岩/黑石累积压力，满 64 产出远古残骸。 */
    public static final DeferredHolder<Block, com.superbia.block.NetherPressureCoreBlock> NETHER_PRESSURE_CORE =
            BLOCKS.register("nether_pressure_core",
                    () -> new com.superbia.block.NetherPressureCoreBlock(
                            com.superbia.block.NetherPressureCoreBlock.defaultProperties()));

    public static final DeferredHolder<Item, BlockItem> NETHER_PRESSURE_CORE_ITEM =
            ModItems.ITEMS.register("nether_pressure_core",
                    () -> new BlockItem(NETHER_PRESSURE_CORE.get(), new Item.Properties().rarity(Rarity.EPIC)));

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<com.superbia.block.NetherPressureCoreBlockEntity>> NETHER_PRESSURE_CORE_BE =
            BLOCK_ENTITIES.register("nether_pressure_core",
                    () -> BlockEntityType.Builder
                            .of(com.superbia.block.NetherPressureCoreBlockEntity::new,
                                    NETHER_PRESSURE_CORE.get())
                            .build(null));

    /** 本源解析器：64 材料 + 1 人造黑洞 → 对应核心。 */
    public static final DeferredHolder<Block, com.superbia.block.OriginAnalystBlock> ORIGIN_ANALYST =
            BLOCKS.register("pride_origin_analyst", com.superbia.block.OriginAnalystBlock::new);

    public static final DeferredHolder<Item, BlockItem> ORIGIN_ANALYST_ITEM =
            ModItems.ITEMS.register("pride_origin_analyst",
                    () -> new BlockItem(ORIGIN_ANALYST.get(), new Item.Properties().rarity(Rarity.EPIC)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.superbia.block.OriginAnalystBlockEntity>>
            ORIGIN_ANALYST_BE = BLOCK_ENTITIES.register("pride_origin_analyst",
                    () -> BlockEntityType.Builder
                            .of(com.superbia.block.OriginAnalystBlockEntity::new, ORIGIN_ANALYST.get())
                            .build(null));

    /** 多方块「下界高压锅」成形后放在结构六个面中心的接口方块（无物品形态、不可合成）。 */
    public static final DeferredHolder<Block, com.superbia.block.NetherPressurePortBlock> NETHER_PRESSURE_PORT =
            BLOCKS.register("nether_pressure_port",
                    () -> new com.superbia.block.NetherPressurePortBlock(
                            com.superbia.block.NetherPressurePortBlock.defaultProperties().noLootTable()));

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<com.superbia.block.NetherPressurePortBlock.NetherPressurePortBlockEntity>>
            NETHER_PRESSURE_PORT_BE = BLOCK_ENTITIES.register("nether_pressure_port",
            () -> BlockEntityType.Builder
                    .of(com.superbia.block.NetherPressurePortBlock.NetherPressurePortBlockEntity::new,
                            NETHER_PRESSURE_PORT.get())
                    .build(null));

    /** 多方块「下界高压锅」成形后替换 26 个结构方块的不可见外壳（无物品形态）。 */
    public static final DeferredHolder<Block, com.superbia.block.NetherPressureShellBlock> NETHER_PRESSURE_SHELL =
            BLOCKS.register("nether_pressure_shell",
                    () -> new com.superbia.block.NetherPressureShellBlock(
                            com.superbia.block.NetherPressureShellBlock.defaultProperties()));

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<com.superbia.block.NetherPressureShellBlock.NetherPressureShellBlockEntity>>
            NETHER_PRESSURE_SHELL_BE = BLOCK_ENTITIES.register("nether_pressure_shell",
            () -> BlockEntityType.Builder
                    .of(com.superbia.block.NetherPressureShellBlock.NetherPressureShellBlockEntity::new,
                            NETHER_PRESSURE_SHELL.get())
                    .build(null));

    /** 太虚本源之块：9 锭 → 1 块（1 块 → 9 锭）。 */
    public static final DeferredHolder<Block, Block> SUPERBIA_BLOCK =
            BLOCKS.register("superbia_block", () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK)
                            .strength(3.0F, 3600.0F)     // 硬度=末地石，抗爆 3600
                            .sound(net.minecraft.world.level.block.SoundType.METAL)
                            .requiresCorrectToolForDrops()));

    public static final DeferredHolder<Item, BlockItem> SUPERBIA_BLOCK_ITEM =
            ModItems.ITEMS.register("superbia_block",
                    () -> new BlockItem(SUPERBIA_BLOCK.get(), new Item.Properties()
                            .rarity(Rarity.EPIC)
                            .fireResistant()
                            .component(net.minecraft.core.component.DataComponents.ITEM_NAME,
                                    net.minecraft.network.chat.Component
                                            .translatable("block.superbia.superbia_block")
                                            .withStyle(net.minecraft.ChatFormatting.RED))));
}
