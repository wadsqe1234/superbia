package com.superbia.block;

import com.mojang.serialization.MapCodec;
import com.superbia.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 9x9 合成台（傲慢工坊）。
 *
 * 用 {@link BaseEntityBlock} 而不是 {@code CraftingTableBlock}：原版合成台把 3x3 的
 * CraftingMenu 写死在方块类里，9x9 必须自带方块实体与菜单。
 */
public class PrideCraftingTableBlock extends BaseEntityBlock {
    public static final MapCodec<PrideCraftingTableBlock> CODEC = simpleCodec(PrideCraftingTableBlock::new);

    public PrideCraftingTableBlock() {
        this(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .strength(3.0F, 3600.0F)
                .sound(SoundType.METAL));
    }

    private PrideCraftingTableBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** 有方块实体且要正常渲染模型（不是 ENTITYBLOCK_ANIMATED）。 */
    @Override
    protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
        return net.minecraft.world.level.block.RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PrideCraftingTableBlockEntity(pos, state);
    }

    /** 右键（空手/手持都要能开）：真正的开启逻辑只在服务端跑。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!com.superbia.research.MachineAccess.check(player,
                com.superbia.research.ResearchGroups.PRIDE_CRAFTING_TABLE)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PrideCraftingTableBlockEntity forge) {
            player.openMenu(forge);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** 被破坏时把 81 个格子和结果槽里的东西全部掉出来。 */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof PrideCraftingTableBlockEntity forge) {
            Containers.dropContents(level, pos, forge);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
