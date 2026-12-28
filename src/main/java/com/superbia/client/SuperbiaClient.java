package com.superbia.client;

import com.superbia.ModItems;
import com.superbia.ModMenus;
import com.superbia.Superbia;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import java.util.Map;

/**
 * 客户端注册。
 *
 * {@code value = Dist.CLIENT} 保证这个类只在客户端加载。
 * 不要写 {@code bus = Bus.MOD}：该属性在 NeoForge 21.1 已标记为 deprecated/removal ——
 * FML 的 AutomaticEventSubscriber 会按"事件参数是否实现 IModBusEvent"自动分流到 mod bus 或 game bus
 * （反编译 net.neoforged.fml.javafmlmod.AutomaticEventSubscriber 确认），
 * 而这里面的事件都是 IModBusEvent。
 *
 * ============================ 星空管线备忘 ============================
 * 早期实验曾用 BlockEntityWithoutLevelRenderer **整体替换**物品渲染去实现刀身星空，
 * 结果连原版物品管线的固有优点（真实厚度、各 context 的姿态、光照）都被丢掉了，
 * 而且反复出现错位/重影——**整体替换物品渲染是错误的路线**，已回退。
 *
 * 现行的物品星空走「不替换管线、只叠加」的路线（b 的落地版）：
 *   model/CosmicBakedModel.java        包装原版 BakedModel，只改渲染类型
 *   mixin/MixinItemRenderer.java       原版模型画完之后再叠一层星空
 *   mixin/MixinArmRenderer.java        第一人称手臂同法
 *   client/SuperbiaRenderTypes.java    自定义 RenderType（含球面采样星空）
 *   client/SuperbiaShaders.java        着色器注册
 *   assets/superbia/shaders/core/*     程序化星空着色器
 *   textures/mask/*                    各物品的泛白区域遮罩（离线合成用）
 * 原则不变：星空层只是"叠加"，出错时最多是星空不显示，绝不会破坏物品本身。
 * ==================================================================================
 */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class SuperbiaClient {
    private SuperbiaClient() {}

    /** 物品星空覆层的着色器（图集单采样：母题 + 遮罩）。 */
    @SubscribeEvent
    public static void registerShaders(net.neoforged.neoforge.client.event.RegisterShadersEvent event) {
        SuperbiaShaders.onRegisterShaders(event);
    }

    /** 傲慢之弓满弦暴击粒子：冷钢配色。 */
    @SubscribeEvent
    public static void registerParticleProviders(
            net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(com.superbia.ModParticles.STEEL_CRIT.get(), SteelCritParticle.Provider::new);
        event.registerSpriteSet(com.superbia.ModParticles.VIOLET_CRIT.get(), VioletCritParticle.Provider::new);
    }

    /**
     * 额外烘焙模型：人造暗物质三叉戟的 2D 平面图标（{@code models/item/artificial_dark_matter_trident_flat.json}）。
     * 只用于 GUI / 地面 / 物品展示框；手持与投掷姿态仍由 builtin/entity 模型 + DarkMatterVanillaRenderer 渲染 3D。
     */
    @SubscribeEvent
    public static void registerAdditionalModels(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
        event.register(com.superbia.client.DarkMatterVanillaRenderer.DM_TRIDENT_FLAT_MODEL);
    }


    /**
     * 给带星空覆层的物品套一层 {@code CosmicBakedModel}。
     *
     * <p>新增一件物品只需要两步：给它准备一张 16x16 的"泛白区域"遮罩（放
     * {@code textures/mask/}），然后在下表里加一行。</p>
     */
    @SubscribeEvent
    public static void addCosmicOverlay(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        Map<String, String> overlays = Map.ofEntries(
                Map.entry("superbia_sword", "superbia_sword_blade_mask"),
                Map.entry("superbia_pickaxe", "superbia_pickaxe_head_mask"),
                Map.entry("superbia_axe", "superbia_axe_head_mask"),
                Map.entry("superbia_shovel", "superbia_shovel_head_mask"),
                Map.entry("superbia_hoe", "superbia_hoe_head_mask"),
                Map.entry("superbia_bow", "superbia_bow_head_mask"),
                Map.entry("superbia_bow_pulling_0", "superbia_bow_pulling_0_mask"),
                Map.entry("superbia_bow_pulling_1", "superbia_bow_pulling_1_mask"),
                Map.entry("superbia_bow_pulling_2", "superbia_bow_pulling_2_mask"),
                Map.entry("superbia_ingot", "superbia_ingot_mask"),
                Map.entry("superbia_nugget", "superbia_nugget_mask"),
                Map.entry("superbia_helmet", "superbia_helmet_mask"),
                Map.entry("superbia_chestplate", "superbia_chestplate_mask"),
                Map.entry("superbia_leggings", "superbia_leggings_mask"),
                Map.entry("superbia_boots", "superbia_boots_mask"),
                Map.entry("superbia_horse_armor", "superbia_horse_armor_mask"),
                Map.entry("superbia_wolf_armor", "superbia_wolf_armor_mask"));

        // 拉弓三帧用的是各自形状的遮罩，需按模型登记（覆写返回的模型是直接引用）
        for (String pulling : new String[]{"superbia_bow_pulling_0", "superbia_bow_pulling_1", "superbia_bow_pulling_2"}) {
            var pk = new net.minecraft.client.resources.model.ModelResourceLocation(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Superbia.MODID, pulling), "inventory");
            var pm = event.getModels().get(pk);
            if (pm != null) {
                com.superbia.client.model.CosmicBakedModel.registerOverrideMask(pm,
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                                Superbia.MODID, "mask/" + pulling + "_mask"));
            }
        }

        for (Map.Entry<String, String> e : overlays.entrySet()) {
            var key = new net.minecraft.client.resources.model.ModelResourceLocation(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Superbia.MODID, e.getKey()),
                    "inventory");
            var baked = event.getModels().get(key);
            if (baked != null) {
                event.getModels().put(key, new com.superbia.client.model.CosmicBakedModel(
                        baked,
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                                Superbia.MODID, "mask/" + e.getValue())));
            }
        }

        // 本源核心：换成新的“群星万象”覆层（多色恒星 + 双黑洞）。仍是同一套 CosmicBakedModel：
        // 同一批与底图重合的四边面、同一张 16x16 遮罩、同一套 uniform 下发；只换了着色器图案。
        var originKey = new net.minecraft.client.resources.model.ModelResourceLocation(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "pride_origin_core"),
                "inventory");
        var originBaked = event.getModels().get(originKey);
        if (originBaked != null) {
            event.getModels().put(originKey, new com.superbia.client.model.CosmicBakedModel(
                    originBaked,
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                            Superbia.MODID, "mask/pride_origin_core_mask"),
                    com.superbia.client.model.CosmicBakedModel.OverlayStyle.CELESTIAL));
        }
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.PRIDE_CRAFTING_TABLE.get(), PrideCraftingTableScreen::new);
        event.register(ModMenus.PRIDE_COMPRESSOR.get(), PrideCompressorScreen::new);
        event.register(ModMenus.DARK_MATTER_LAB.get(), DarkMatterLabScreen::new);
        event.register(ModMenus.PRIDE_ORIGIN_ANALYST.get(), OriginAnalystScreen::new);
        event.register(ModMenus.NETHER_PRESSURE_CORE.get(), NetherPressureCoreScreen::new);
        event.register(ModMenus.ARTIFICIAL_BLACKHOLE_DRIVE_ARRAY.get(), DriveArrayScreen::new);
        event.register(ModMenus.STORAGE_TERMINAL.get(),
                com.superbia.client.storage.StorageTerminalScreen::new);
        event.register(ModMenus.ARTIFICIAL_BLACKHOLE_INTERFACE.get(),
                com.superbia.client.storage.BlackholeInterfaceScreen::new);
    }

    /**
     * 给自定义配方类型登记一个配方书分类。
     *
     * <p>不登记的话，{@code ClientRecipeBook} 在加载每条该类型配方时都会打一条
     * {@code Unknown recipe category: superbia:pride_crafting_table/...} 警告
     * （一次进服 22 条）。我们的配方只在「傲慢工作台」里用，配方书并不展示，
     * 所以归到 {@code CRAFTING_MISC} 只是为了让日志干净。</p>
     */
    @SubscribeEvent
    public static void registerRecipeBookCategories(
            net.neoforged.neoforge.client.event.RegisterRecipeBookCategoriesEvent event) {
        event.registerRecipeCategoryFinder(com.superbia.ModRecipes.PRIDE_CRAFTING_TABLE_TYPE.get(),
                holder -> net.minecraft.client.RecipeBookCategories.CRAFTING_MISC);
        event.registerRecipeCategoryFinder(com.superbia.ModRecipes.PRIDE_CRAFTING_TABLE_SHAPELESS_TYPE.get(),
                holder -> net.minecraft.client.RecipeBookCategories.CRAFTING_MISC);
    }

    /** 全套傲慢盔甲 → 玩家模型上的星空覆层（跟随动作，含第一/第三人称以外的所有视角）。 */
    @SubscribeEvent
    public static void addPlayerLayers(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            var renderer = event.getSkin(skin);
            if (renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer pr) {
                pr.addLayer(new com.superbia.client.StarVeilLayer(pr));
                // 盔甲表面特效：几何与原版盔甲逐像素一致 + VIEW_OFFSET_Z_LAYERING 共面叠加
                pr.addLayer(new com.superbia.client.SuperbiaArmorLayer(pr, event.getEntityModels()));
                pr.addLayer(new com.superbia.client.SuperbiaWingLayer(pr));
            }
        }
        // Animal armor starfield: reuse the existing cosmicArmor render type on the vanilla
        // HORSE_ARMOR / WOLF_ARMOR baked geometry. Added after vanilla armor layers.
        net.minecraft.client.renderer.entity.HorseRenderer horse =
                event.getRenderer(net.minecraft.world.entity.EntityType.HORSE);
        if (horse != null) {
            horse.addLayer(new com.superbia.client.SuperbiaHorseArmorLayer(horse, event.getEntityModels()));
        }
        net.minecraft.client.renderer.entity.WolfRenderer wolf =
                event.getRenderer(net.minecraft.world.entity.EntityType.WOLF);
        if (wolf != null) {
            wolf.addLayer(new com.superbia.client.SuperbiaWolfArmorLayer(wolf, event.getEntityModels()));
        }
    }

    /** 暗物质实验室：舱内漂浮旋转的暗物质核心。 */
    /**
     * 弓的 "pull" 谓词：原版按 20 tick 计算，我们按 10 tick 重算，
     * 否则拉弓贴图会比实际射击慢一半。
     */
    @SubscribeEvent
    public static void registerItemProperties(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var bow = com.superbia.ModItems.SUPERBIA_BOW.get();
            var bedrockBow = com.superbia.ModItems.ARTIFICIAL_BEDROCK_BOW.get();
            // 原版只给 Items.BOW 注册了 pull / pulling，自定义弓必须自己补上，
            // 否则模型永远不会切到 bow_pulling_* —— 表现就是"没有拉弓动作"。
            net.minecraft.client.renderer.item.ItemProperties.register(
                    bow,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("pulling"),
                    (stack, level, entity, seed) ->
                            entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0F : 0.0F);
            net.minecraft.client.renderer.item.ItemProperties.register(
                    bow,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("pull"),
                    (stack, level, entity, seed) -> {
                        if (entity == null || !entity.isUsingItem() || entity.getUseItem() != stack) {
                            return 0.0F;
                        }
                        int charge = stack.getUseDuration(entity) - entity.getUseItemRemainingTicks();
                        return com.superbia.item.SuperbiaBowItem.powerForCharge(charge);
                    });
            // 人造基岩弓：原版 20 tick 满弦，同样需要补 pull / pulling 谓词
            net.minecraft.client.renderer.item.ItemProperties.register(
                    bedrockBow,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("pulling"),
                    (stack, level, entity, seed) ->
                            entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0F : 0.0F);
            net.minecraft.client.renderer.item.ItemProperties.register(
                    bedrockBow,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("pull"),
                    (stack, level, entity, seed) -> {
                        if (entity == null || !entity.isUsingItem() || entity.getUseItem() != stack) {
                            return 0.0F;
                        }
                        float f = (stack.getUseDuration(entity) - entity.getUseItemRemainingTicks()) / 20.0F;
                        f = (f * f + f * 2.0F) / 3.0F;
                        return Math.min(1.0F, f);
                    });

            // ── 人造暗物质占位装备：借用原版物品所需的模型切换谓词 ────────────
            var dmTrident = com.superbia.ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get();
            var dmCrossbow = com.superbia.ModItems.ARTIFICIAL_DARK_MATTER_CROSSBOW.get();
            var dmShield = com.superbia.ModItems.ARTIFICIAL_DARK_MATTER_SHIELD.get();

            // 原版只给 Items.TRIDENT 注册了 throwing，自定义三叉戟需要自己补
            net.minecraft.client.renderer.item.ItemProperties.register(
                    dmTrident,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("throwing"),
                    (stack, level, entity, seed) ->
                            entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0F : 0.0F);

            // 原版只给 Items.CROSSBOW 注册了 pull / pulling / charged / firework
            net.minecraft.client.renderer.item.ItemProperties.register(
                    dmCrossbow,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("pull"),
                    (stack, level, entity, seed) -> {
                        if (entity == null) {
                            return 0.0F;
                        }
                        return net.minecraft.world.item.CrossbowItem.isCharged(stack)
                                ? 0.0F
                                : (float) (stack.getUseDuration(entity) - entity.getUseItemRemainingTicks())
                                        / (float) net.minecraft.world.item.CrossbowItem.getChargeDuration(stack, entity);
                    });
            net.minecraft.client.renderer.item.ItemProperties.register(
                    dmCrossbow,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("pulling"),
                    (stack, level, entity, seed) ->
                            entity != null && entity.isUsingItem() && entity.getUseItem() == stack
                                    && !net.minecraft.world.item.CrossbowItem.isCharged(stack) ? 1.0F : 0.0F);
            net.minecraft.client.renderer.item.ItemProperties.register(
                    dmCrossbow,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("charged"),
                    (stack, level, entity, seed) ->
                            net.minecraft.world.item.CrossbowItem.isCharged(stack) ? 1.0F : 0.0F);
            net.minecraft.client.renderer.item.ItemProperties.register(
                    dmCrossbow,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("firework"),
                    (stack, level, entity, seed) -> {
                        var charged = stack.get(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES);
                        return charged != null && charged.contains(net.minecraft.world.item.Items.FIREWORK_ROCKET)
                                ? 1.0F : 0.0F;
                    });

            // 原版只给 Items.SHIELD 注册了 blocking，自定义盾牌需要自己补
            net.minecraft.client.renderer.item.ItemProperties.register(
                    dmShield,
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("blocking"),
                    (stack, level, entity, seed) ->
                            entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0F : 0.0F);
        });
    }

    @SubscribeEvent
    public static void registerBlockEntityRenderers(
            net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(com.superbia.ModBlocks.DARK_MATTER_LAB_BE.get(),
                DarkMatterLabRenderer::new);
        event.registerBlockEntityRenderer(com.superbia.ModBlocks.PRIDE_COMPRESSOR_BE.get(),
                PrideCompressorRenderer::new);
        event.registerBlockEntityRenderer(com.superbia.ModBlocks.ORIGIN_ANALYST_BE.get(),
                OriginAnalystRenderer::new);

        // 微型黑洞投掷物：用原版"投掷物品"渲染器；展开后的黑洞用自定义球体渲染器
        event.registerEntityRenderer(com.superbia.ModEntities.THROWN_BLACKHOLE.get(),
                net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.registerEntityRenderer(com.superbia.ModEntities.SUPERBIA_ARROW.get(),
                SuperbiaArrowRenderer::new);
        event.registerEntityRenderer(com.superbia.ModEntities.DARK_MATTER_ARROW.get(),
                DarkMatterArrowRenderer::new);
        event.registerEntityRenderer(com.superbia.ModEntities.BLACK_HOLE.get(),
                BlackHoleRenderer::new);
        event.registerEntityRenderer(com.superbia.ModEntities.ANNIHILATION_BOMB.get(),
                AnnihilationBombRenderer::new);

    }

    /** 调试实体借用牛渲染器（仅开发环境；正式版这些实体不注册）。 */
    @SubscribeEvent
    public static void registerEntityRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        if (!com.superbia.DevFlags.DEBUG_TOOLS) {
            return;
        }
        event.registerEntityRenderer(com.superbia.ModEntities.MIRROR_DUMMY.get(),
                net.minecraft.client.renderer.entity.CowRenderer::new);
        event.registerEntityRenderer(com.superbia.ModEntities.ENERGY_DUMMY.get(),
                net.minecraft.client.renderer.entity.CowRenderer::new);
    }

    // 视差着色器实验暂停（见 README「视差实验」）。当前叠加层是贴图版，不需要着色器。

    // 相关类保留：client/SuperbiaShaders.java、assets/superbia/shaders/core/*

    // 整体替换式渲染器保持关闭（A/B 对照：那条路线会破坏物品显示）。
    // @SubscribeEvent
    // public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
    //     event.registerItem(new IClientItemExtensions() {
    //         private BlockEntityWithoutLevelRenderer renderer;
    //         @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
    //             if (renderer == null) renderer = new SwordCosmicRenderer();
    //             return renderer;
    //         }
    //     }, ModItems.SUPERBIA_SWORD.get());
    // }

    /**
     * 人造暗物质三叉戟 / 护盾的占位外观。
     *
     * <p>原版 {@code ItemRenderer} 与 {@code BlockEntityWithoutLevelRenderer} 里对三叉戟/盾牌的
     * 3D 模型判断是写死 {@code Items.TRIDENT} / {@code Items.SHIELD} 的；自定义物品要得到同样的
     * 原版外观，必须为它们注册客户端扩展，让自定义 BEWLR 委托原版渲染器画原版模型。</p>
     */
    @SubscribeEvent
    public static void registerDarkMatterRenderers(
            net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        event.registerItem(new DarkMatterItemExtensions(),
                com.superbia.ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get(),
                com.superbia.ModItems.ARTIFICIAL_DARK_MATTER_SHIELD.get());
    }

    /** 暗物质能量护盾薄膜：客户端每 tick 推进 20 tick 的形成 / 消散动画。 */
    @SubscribeEvent
    public static void onDarkMatterShieldClientTick(
            net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        DarkMatterShieldEffect.tick();
    }

    /** 暗物质能量护盾薄膜：在实体渲染完成后，以世界空间椭球绘制暗紫色薄膜。 */
    @SubscribeEvent
    public static void onRenderDarkMatterShieldFilm(
            net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            DarkMatterShieldEffect.render(event);
        }
    }

}
