package com.superbia.event;

import com.superbia.ModBlocks;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.block.ReaderRegistrations;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

/**
 * 红色物品名（与原 1.21.1 线一致的物品集合：太虚本源材料、傲慢武器/工具/盔甲、人造黑洞系列方块物品）。
 *
 * <h2>为什么不能再用 {@code Item.Properties.component(ITEM_NAME, ...)}</h2>
 * <p>原 1.21.1 线在注册属性里写 {@code .component(DataComponents.ITEM_NAME, Component.translatable(key).withStyle(RED))}。
 * 目标 26.1.2 的 {@code Item} 构造器（{@code Item(Item.Properties)} → {@code Properties.finalizeInitializer}）会在
 * 全部属性 component 之后**再**追加一步 {@code components.set(ITEM_NAME, Component.translatable(descriptionId))}，
 * 把模组设的 ITEM_NAME 整个覆盖成默认名（无颜色）。结果：所有红色名字丢失；方块物品（drive array / reader / interface /
 * superbia_block）的默认名键是 {@code item.superbia.<id>} 而语言文件里只有 {@code block.superbia.<id>}，于是直接显示原始键名。</p>
 *
 * <p>目标线正确的覆盖点是 NeoForge 的 {@link ModifyDefaultComponentsEvent}（mod 总线）：它在原版默认 component
 * 初始化完成之后、绑定到物品之前运行（{@code DataComponentInitializers.apply → DataComponentModifiers.apply}），
 * 此时写入的 {@code ITEM_NAME} 才不会被覆盖。这里按物品重新写入红色可翻译名：</p>
 * <ul>
 *   <li>普通/工具/盔甲物品用 {@code item.superbia.<id>}；</li>
 *   <li>方块物品用原版的方块名键 {@code block.superbia.<id>}（与旧线 ITEM_NAME 的键完全一致）。</li>
 * </ul>
 * <p>物品名文本本身仍来自语言文件，这里只负责红色样式；Bow/Sword/Armor/Tool/Shield 等注册属性里遗留的
 * {@code .component(ITEM_NAME, ...)} 已被原版覆盖，留着无害。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ItemNames {
    private ItemNames() {
    }

    @SubscribeEvent
    public static void onModifyDefaultComponents(ModifyDefaultComponentsEvent event) {
        // 材料
        red(event, ModItems.SUPERBIA_INGOT.get(), "item.superbia.superbia_ingot");
        red(event, ModItems.SUPERBIA_NUGGET.get(), "item.superbia.superbia_nugget");
        red(event, ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get(), "item.superbia.artificial_blackhole_drive");
        red(event, ReaderRegistrations.MOBILE_READER.get(), "item.superbia.artificial_blackhole_mobile_reader");
        red(event, ModItems.UNSTABLE_SUPERBIA_BOMB.get(), "item.superbia.unstable_superbia_bomb");

        // 傲慢武器 / 工具 / 盔甲
        red(event, ModItems.SUPERBIA_SWORD.get(), "item.superbia.superbia_sword");
        red(event, ModItems.SUPERBIA_SPEAR.get(), "item.superbia.superbia_spear");
        red(event, ModItems.SUPERBIA_BOW.get(), "item.superbia.superbia_bow");
        red(event, ModItems.SUPERBIA_PICKAXE.get(), "item.superbia.superbia_pickaxe");
        red(event, ModItems.SUPERBIA_AXE.get(), "item.superbia.superbia_axe");
        red(event, ModItems.SUPERBIA_SHOVEL.get(), "item.superbia.superbia_shovel");
        red(event, ModItems.SUPERBIA_HOE.get(), "item.superbia.superbia_hoe");
        red(event, ModItems.SUPERBIA_HELMET.get(), "item.superbia.superbia_helmet");
        red(event, ModItems.SUPERBIA_CHESTPLATE.get(), "item.superbia.superbia_chestplate");
        red(event, ModItems.SUPERBIA_LEGGINGS.get(), "item.superbia.superbia_leggings");
        red(event, ModItems.SUPERBIA_BOOTS.get(), "item.superbia.superbia_boots");
        red(event, ModItems.SUPERBIA_HORSE_ARMOR.get(), "item.superbia.superbia_horse_armor");
        red(event, ModItems.SUPERBIA_WOLF_ARMOR.get(), "item.superbia.superbia_wolf_armor");
        red(event, ModItems.SUPERBIA_NAUTILUS_ARMOR.get(), "item.superbia.superbia_nautilus_armor");
        red(event, ModItems.SUPERBIA_HARNESS.get(), "item.superbia.superbia_harness");
        red(event, ModItems.PRIDE_ORIGIN_CORE.get(), "item.superbia.pride_origin_core");

        // 人造黑洞系列方块物品（沿用方块名键，与旧线一致）
        red(event, DriveArrayRegistrations.ITEM.get(), "block.superbia.artificial_blackhole_drive_array");
        red(event, ReaderRegistrations.ITEM.get(), "block.superbia.artificial_blackhole_reader");
        red(event, InterfaceRegistrations.ITEM.get(), "block.superbia.artificial_blackhole_interface");
        red(event, ModBlocks.SUPERBIA_BLOCK_ITEM.get(), "block.superbia.superbia_block");
    }

    private static void red(ModifyDefaultComponentsEvent event, Item item, String key) {
        Component name = Component.translatable(key).withStyle(ChatFormatting.RED);
        event.modify(item, (components, context, ignored) -> components.set(DataComponents.ITEM_NAME, name));
    }
}
