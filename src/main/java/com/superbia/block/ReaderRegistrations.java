package com.superbia.block;

import com.superbia.Superbia;
import com.superbia.item.PortableBlackholeReaderItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Staged (compile-only) registrations for the two Black Hole Information Reader forms: the wall
 * reader block, its block item and block entity type, plus the portable reader item.
 *
 * <p>These three registries are intentionally NOT passed to the mod event bus anywhere:
 * {@code Superbia} does not reference this class, so no reader block/item/block entity exists at
 * runtime yet. The reader payload handlers, screens and the terminal wiring are a later slice. The
 * registry names, block properties and item display properties mirror the old line
 * ({@code ModBlocks.ARTIFICIAL_BLACKHOLE_READER*}/{@code ModItems.ARTIFICIAL_BLACKHOLE_MOBILE_READER}).</p>
 */
public final class ReaderRegistrations {
    private ReaderRegistrations() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Superbia.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Superbia.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Superbia.MODID);

    /** Old block: black map colour, hardness 0.5, glass sound, no collision, no occlusion. */
    public static final DeferredBlock<BlackholeReaderBlock> BLOCK =
            BLOCKS.registerBlock("artificial_blackhole_reader",
                    BlackholeReaderBlock::new,
                    () -> BlackholeReaderBlock.defaultProperties());

    /** Old block item: EPIC rarity and red block-name component. */
    public static final DeferredItem<BlockItem> ITEM =
            ITEMS.registerItem("artificial_blackhole_reader",
                    properties -> new BlockItem(BLOCK.get(), properties),
                    properties -> properties.rarity(Rarity.EPIC)
                            .component(DataComponents.ITEM_NAME,
                                    Component.translatable("block.superbia.artificial_blackhole_reader")
                                            .withStyle(ChatFormatting.RED)));

    /** Old portable reader: EPIC rarity, single stack and red item-name component. */
    public static final DeferredItem<PortableBlackholeReaderItem> MOBILE_READER =
            ITEMS.registerItem("artificial_blackhole_mobile_reader",
                    PortableBlackholeReaderItem::new,
                    properties -> properties.rarity(Rarity.EPIC).stacksTo(1)
                            .component(DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.artificial_blackhole_mobile_reader")
                                            .withStyle(ChatFormatting.RED)));

    /** Old block entity type, registered under the same name as the block. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlackholeReaderBlockEntity>> BLOCK_ENTITY =
            BLOCK_ENTITIES.register("artificial_blackhole_reader",
                    () -> new BlockEntityType<>(BlackholeReaderBlockEntity::new, BLOCK.get()));
}
