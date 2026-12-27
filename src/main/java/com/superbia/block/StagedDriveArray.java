package com.superbia.block;

import com.superbia.Superbia;
import com.superbia.item.BlackholeDriveArrayItem;
import com.superbia.menu.DriveArrayMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Target-adapted drive-array registrations kept in isolated, <b>unregistered</b> deferred registers
 * until the client screen and storage networking are migrated. The registers are intentionally not
 * passed to the mod event bus yet, so neither the block/item/menu types nor their IDs become live and
 * the half-wired server path is unreachable in normal play. When the UI/network slice lands, either
 * pass these registers to the mod bus or move the entries into ModBlocks/ModItems/ModMenus.
 */
public final class StagedDriveArray {
    private StagedDriveArray() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Superbia.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Superbia.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Superbia.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, Superbia.MODID);

    public static final DeferredBlock<ArtificialBlackholeDriveArrayBlock> BLOCK =
            BLOCKS.registerBlock("artificial_blackhole_drive_array",
                    ArtificialBlackholeDriveArrayBlock::new,
                    properties -> properties.mapColor(MapColor.COLOR_BLACK)
                            .instrument(NoteBlockInstrument.BASEDRUM)
                            .strength(3.0F, 3600000.0F)
                            .sound(SoundType.METAL)
                            // Upstream loot table had no pools; the drop is built by onArrayBroken.
                            .noLootTable());

    public static final DeferredItem<BlackholeDriveArrayItem> ITEM =
            ITEMS.registerItem("artificial_blackhole_drive_array",
                    properties -> new BlackholeDriveArrayItem(BLOCK.get(), properties),
                    properties -> properties.rarity(Rarity.EPIC).stacksTo(1).fireResistant()
                            .component(DataComponents.ITEM_NAME,
                                    Component.translatable("block.superbia.artificial_blackhole_drive_array")
                                            .withStyle(ChatFormatting.RED)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DriveArrayBlockEntity>> BLOCK_ENTITY =
            BLOCK_ENTITIES.register("artificial_blackhole_drive_array",
                    () -> new BlockEntityType<>(DriveArrayBlockEntity::new, BLOCK.get()));

    public static final DeferredHolder<MenuType<?>, MenuType<DriveArrayMenu>> MENU =
            MENUS.register("artificial_blackhole_drive_array",
                    () -> new MenuType<DriveArrayMenu>(DriveArrayMenu::new, FeatureFlags.VANILLA_SET));
}
