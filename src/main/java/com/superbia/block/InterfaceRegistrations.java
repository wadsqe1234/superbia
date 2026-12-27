package com.superbia.block;

import com.superbia.Superbia;
import com.superbia.menu.BlackholeInterfaceMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Staged (compile-only) registrations for the Black Hole Interface: block, block item, block entity
 * type and menu type. These registries are intentionally NOT passed to the mod event bus anywhere:
 * {@code Superbia} does not reference this class, so no interface block/item/block entity/menu exists
 * at runtime yet. The interface screen and its payload handlers are a later slice.
 *
 * <p>The four registry names and the block item's display properties mirror the old line
 * ({@code ModBlocks.ARTIFICIAL_BLACKHOLE_INTERFACE*}/{@code ModMenus.ARTIFICIAL_BLACKHOLE_INTERFACE}).</p>
 */
public final class InterfaceRegistrations {
    private InterfaceRegistrations() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Superbia.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Superbia.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Superbia.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, Superbia.MODID);

    /** Old block properties: metal map colour, hardness 2.5, metal sound. */
    public static final DeferredBlock<BlackholeInterfaceBlock> BLOCK =
            BLOCKS.registerBlock("artificial_blackhole_interface",
                    BlackholeInterfaceBlock::new,
                    properties -> properties.mapColor(MapColor.METAL)
                            .strength(2.5F)
                            .sound(SoundType.METAL));

    /** Old block item: EPIC rarity and red block-name component. */
    public static final DeferredItem<BlockItem> ITEM =
            ITEMS.registerItem("artificial_blackhole_interface",
                    properties -> new BlockItem(BLOCK.get(), properties),
                    properties -> properties.rarity(Rarity.EPIC)
                            .component(DataComponents.ITEM_NAME,
                                    Component.translatable("block.superbia.artificial_blackhole_interface")
                                            .withStyle(ChatFormatting.RED)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlackholeInterfaceBlockEntity>> BLOCK_ENTITY =
            BLOCK_ENTITIES.register("artificial_blackhole_interface",
                    () -> new BlockEntityType<>(BlackholeInterfaceBlockEntity::new, BLOCK.get()));

    public static final DeferredHolder<MenuType<?>, MenuType<BlackholeInterfaceMenu>> MENU =
            MENUS.register("artificial_blackhole_interface",
                    () -> new MenuType<BlackholeInterfaceMenu>(BlackholeInterfaceMenu::new, FeatureFlags.VANILLA_SET));
}
