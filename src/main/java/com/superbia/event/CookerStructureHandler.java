package com.superbia.event;

import com.superbia.ModBlocks;
import com.superbia.Superbia;
import com.superbia.block.CookerStructure;
import com.superbia.block.NetherPressureCoreBlock;
import com.superbia.block.NetherPressureCoreBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 「下界高压锅」多方块结构的成形检测。
 *
 * <p>对着**任意结构组成方块** Shift + 右键：</p>
 * <ul>
 *   <li>附近有核心且结构完整 → 静默成形（无提示）；</li>
 *   <li>附近有核心但结构不完整 → 动作栏提示「结构不完整」；</li>
 *   <li>附近没有核心 → 不处理，交给原版。</li>
 * </ul>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class CookerStructureHandler {
    private CookerStructureHandler() {}

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isShiftKeyDown()) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos clicked = event.getPos();

        for (BlockPos candidate : CookerStructure.candidateCores(clicked)) {
            BlockState state = level.getBlockState(candidate);
            if (!state.is(ModBlocks.NETHER_PRESSURE_CORE.get())) {
                continue;
            }
            if (state.getValue(NetherPressureCoreBlock.FORMED)) {
                event.setCanceled(true);      // 已成形：Shift 右键不重复检测
                return;
            }
            if (CookerStructure.isComplete(level, candidate)) {
                boolean formedNow = NetherPressureCoreBlockEntity.tryForm(level, candidate);
                if (formedNow && event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
                    com.superbia.progress.ModCriteria.COOKER_FORMED.get().trigger(sp);
                }
            } else {
                if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
                    sp.sendOverlayMessage(Component.translatable("structure.superbia.incomplete"));
                }
            }
            event.setCanceled(true);
            return;
        }
    }
}
