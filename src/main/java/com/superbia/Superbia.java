package com.superbia;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;

@Mod(Superbia.MODID)
public class Superbia {
    // [mc:fields]
    public static final String MODID = "superbia";
    private static final Logger LOGGER = LogUtils.getLogger();

    public Superbia(IEventBus modEventBus, net.neoforged.fml.ModContainer modContainer) {
        // 机器数值的单一数据源：config/superbia-common.toml
        modContainer.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, SuperbiaConfig.SPEC);
        // mod bus（IEventBus）：模组生命周期事件与 DeferredRegister 的注册挂载点。
        // game bus（NeoForge.EVENT_BUS）：游戏运行期事件；@SubscribeEvent 方法所在对象需先注册。
        NeoForge.EVENT_BUS.register(this);
        // [mc:init]
        // 注册必须在 mod bus 上：挂到 game bus 上不会发生任何注册（DeferredRegister 靠
        // mod bus 的 RegisterEvent 触发）。
        ModItems.ITEMS.register(modEventBus);
        ModItems.CREATIVE_TABS.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlocks.BLOCK_ENTITIES.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        ModRecipes.RECIPE_TYPES.register(modEventBus);
        com.superbia.progress.ModCriteria.TRIGGERS.register(modEventBus);
        ModRecipes.RECIPE_SERIALIZERS.register(modEventBus);
        ModArmorMaterials.ARMOR_MATERIALS.register(modEventBus);
        ModEntities.ENTITIES.register(modEventBus);
        ModAttachments.ATTACHMENT_TYPES.register(modEventBus);
        ModDataComponents.DATA_COMPONENTS.register(modEventBus);
        ModParticles.PARTICLES.register(modEventBus);

        // 物品能力：核心与外壳都向漏斗/管道暴露同一个物品栏（外壳代理到控制器）
        modEventBus.addListener(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent.class, event -> {
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                    ModBlocks.NETHER_PRESSURE_CORE_BE.get(),
                    (be, side) -> new net.neoforged.neoforge.items.wrapper.InvWrapper(be));
            // 岩浆罐：核心与成形外壳都对外暴露（侧面/顶部输入岩浆）
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                    ModBlocks.NETHER_PRESSURE_CORE_BE.get(),
                    (be, side) -> new com.superbia.block.CookerLavaTank(be));
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                    ModBlocks.NETHER_PRESSURE_SHELL_BE.get(),
                    (be, side) -> {
                        var controller = com.superbia.block.NetherPressureCoreBlockEntity
                                .findController(be.getLevel(), be.getBlockPos());
                        return controller == null ? null : new com.superbia.block.CookerLavaTank(controller);
                    });
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                    ModBlocks.NETHER_PRESSURE_SHELL_BE.get(),
                    (be, side) -> {
                        var controller = com.superbia.block.NetherPressureCoreBlockEntity
                                .findController(be.getLevel(), be.getBlockPos());
                        return controller == null ? null
                                : new net.neoforged.neoforge.items.wrapper.InvWrapper(controller);
                    });
            // 黑洞交互接口：模式感知的 27 格物品能力（存入模式只进不出，取出模式只出不进）
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                    ModBlocks.ARTIFICIAL_BLACKHOLE_INTERFACE_BE.get(),
                    (be, side) -> be.getExternalHandler());
        });

        // 受保护的掉落物不参与爆炸（ImmortalItems 给它们设了 invulnerable，
        // 但爆炸仍会把实体从受影响列表里带走，这里显式摘掉）
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate.class,
                event -> event.getAffectedEntities().removeIf(entity ->
                        entity instanceof net.minecraft.world.entity.item.ItemEntity item && item.isInvulnerable()));

        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.RegisterCommandsEvent.class,
                event -> com.superbia.command.FixedModeCommand.register(event.getDispatcher()));

        // 以下均为**仅开发环境**：测试实体属性表 + 调试命令
        if (DevFlags.DEBUG_TOOLS) {
            modEventBus.addListener(net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent.class,
                    event -> {
                        var attrs = net.minecraft.world.entity.Mob.createMobAttributes()
                                .add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, 20.0)
                                .add(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, 0.25)
                                .add(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, 1.0)
                                .build();
                        event.put(ModEntities.MIRROR_DUMMY.get(), attrs);
                        event.put(ModEntities.ENERGY_DUMMY.get(), attrs);
                    });

            // 调试：击杀测试命令
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.RegisterCommandsEvent.class,
                    event -> com.superbia.command.KillTestCommand.register(event.getDispatcher()));
        }
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("{} server starting", MODID);
        com.superbia.asm.SuperbiaLaunchPluginService.logSummary(LOGGER);
    }
}
