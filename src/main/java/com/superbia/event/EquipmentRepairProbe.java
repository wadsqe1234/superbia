package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.ModBlocks;
import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Development-only runtime probe for the repair data components of the equipment.
 *
 * <p>JEI 26.1.2's anvil category ({@code AnvilRecipeMaker.getRepairableItems}) reads
 * {@code item.components().get(DataComponents.REPAIRABLE)} and, whenever the holder set is non-empty,
 * emits "item + repair material → item" recipes — even when the item is unbreakable. The superbia_*
 * equipment is unbreakable by design, so it must not carry REPAIRABLE:</p>
 * <ul>
 *   <li>the 10 superbia_* equipment items (sword, bow, pickaxe, axe, shovel, hoe, helmet, chestplate,
 *       leggings, boots) have no REPAIRABLE component, accept neither netherite nor superbia ingots as
 *       repair material and {@code isDamageableItem()} is false;</li>
 *   <li>the sword and helmet keep UNBREAKABLE and their MAX_DAMAGE (2031 / 407);</li>
 *   <li>the artificial_bedrock_* equipment keeps its intended REPAIRABLE (artificial bedrock).</li>
 * </ul>
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class EquipmentRepairProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/equipment-repair-probe");
    private EquipmentRepairProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        int passed = 0;
        try {
            LOG.info("[equipment-repair-probe] equipment repair smoke begin");
            ItemStack netherite = new ItemStack(Items.NETHERITE_INGOT);
            ItemStack superbiaIngot = new ItemStack(ModItems.SUPERBIA_INGOT.get());
            Item[] superbiaGear = {
                    ModItems.SUPERBIA_SWORD.get(), ModItems.SUPERBIA_BOW.get(),
                    ModItems.SUPERBIA_PICKAXE.get(), ModItems.SUPERBIA_AXE.get(),
                    ModItems.SUPERBIA_SHOVEL.get(), ModItems.SUPERBIA_HOE.get(),
                    ModItems.SUPERBIA_HELMET.get(), ModItems.SUPERBIA_CHESTPLATE.get(),
                    ModItems.SUPERBIA_LEGGINGS.get(), ModItems.SUPERBIA_BOOTS.get()};
            List<String> withRepairable = new ArrayList<>();
            List<String> repairableByMaterial = new ArrayList<>();
            List<String> damageable = new ArrayList<>();
            for (Item item : superbiaGear) {
                ItemStack stack = new ItemStack(item);
                if (stack.has(DataComponents.REPAIRABLE)) withRepairable.add(String.valueOf(item));
                if (stack.isValidRepairItem(netherite) || stack.isValidRepairItem(superbiaIngot)) {
                    repairableByMaterial.add(String.valueOf(item));
                }
                if (stack.isDamageableItem()) damageable.add(String.valueOf(item));
            }
            passed = check(withRepairable.isEmpty() && repairableByMaterial.isEmpty() && damageable.isEmpty(),
                    passed, "the 10 superbia_* equipment items have no REPAIRABLE component, accept neither netherite nor superbia ingots as repair material and are not damageable (JEI anvil repair generation skips them) [" + withRepairable + repairableByMaterial + damageable + "]");

            ItemStack sword = new ItemStack(ModItems.SUPERBIA_SWORD.get());
            ItemStack helmet = new ItemStack(ModItems.SUPERBIA_HELMET.get());
            passed = check(sword.has(DataComponents.UNBREAKABLE) && sword.getMaxDamage() == 2031
                            && helmet.has(DataComponents.UNBREAKABLE) && helmet.getMaxDamage() == 407,
                    passed, "sword and helmet keep UNBREAKABLE and their MAX_DAMAGE (2031 / 407)");

            Item[] bedrockGear = {
                    ModItems.ARTIFICIAL_BEDROCK_SWORD.get(), ModItems.ARTIFICIAL_BEDROCK_PICKAXE.get(),
                    ModItems.ARTIFICIAL_BEDROCK_AXE.get(), ModItems.ARTIFICIAL_BEDROCK_SHOVEL.get(),
                    ModItems.ARTIFICIAL_BEDROCK_HOE.get(), ModItems.ARTIFICIAL_BEDROCK_BOW.get(),
                    ModItems.ARTIFICIAL_BEDROCK_HELMET.get(), ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get(),
                    ModItems.ARTIFICIAL_BEDROCK_LEGGINGS.get(), ModItems.ARTIFICIAL_BEDROCK_BOOTS.get()};
            ItemStack bedrock = new ItemStack(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get());
            List<String> broken = new ArrayList<>();
            for (Item item : bedrockGear) {
                ItemStack stack = new ItemStack(item);
                if (!stack.has(DataComponents.REPAIRABLE) || !stack.isValidRepairItem(bedrock)) {
                    broken.add(String.valueOf(item));
                }
            }
            passed = check(broken.isEmpty(),
                    passed, "the 10 artificial_bedrock_* equipment items keep their REPAIRABLE component with artificial bedrock as the repair material [" + broken + "]");

            LOG.info("[equipment-repair-probe] equipment repair smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[equipment-repair-probe] equipment repair smoke FAIL after assertions={}", passed, failure);
        }
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[equipment-repair-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
