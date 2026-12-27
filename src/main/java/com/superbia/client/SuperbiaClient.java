package com.superbia.client;

import com.superbia.Superbia;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.player.PlayerModelType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * 目标 26.1.2（NeoForge 26.1.2.130 / Java 25）客户端接线入口。
 *
 * <p>旧 1.21.1 线的 {@code SuperbiaClient} 是一个"大而全"的注册类。目标线已经把大部分职责拆到各自带
 * {@code @EventBusSubscriber} 的独立类里，所以本类<b>只做尚未有人接线的三件事</b>，其余旧注册刻意不再重复：</p>
 * <ol>
 *   <li><b>mod 总线 {@link RegisterRenderPipelinesEvent}</b>（{@code IModBusEvent}）：
 *       {@link SuperbiaShaders#onRegisterRenderPipelines(RegisterRenderPipelinesEvent)} 登记 5 条回退槽位管线；
 *       {@link DarkMatterShieldEffect#onRegisterRenderPipelines(RegisterRenderPipelinesEvent)} 预编译暗物质护盾的私有管线。
 *       目标已无 {@code ShaderInstance}/{@code RegisterShadersEvent}，旧 {@code registerShaders} 由本方法取代。</li>
 *   <li><b>game 总线</b>：{@link ClientTickEvent.Post} → {@link DarkMatterShieldEffect#tick()}；
 *       {@link SubmitCustomGeometryEvent} → {@link DarkMatterShieldEffect#render(SubmitCustomGeometryEvent)}。
 *       {@code DarkMatterShieldEffect} 是刻意不带 {@code @EventBusSubscriber} 的普通类，只由本类驱动，不能重复订阅或重复调用。
 *       1.21.1 的 {@code RenderLevelStageEvent.AFTER_ENTITIES} 分支在目标没有对应阶段/缓冲源，目标改走自定义几何提交事件。</li>
 *   <li><b>mod 总线 {@link EntityRenderersEvent.AddLayers}</b>：给玩家 {@link AvatarRenderer} 依序添加
 *       {@link StarVeilLayer} → {@link SuperbiaArmorLayer} → {@link SuperbiaWingLayer} 三层。</li>
 * </ol>
 *
 * <p><b>事件总线分流：</b>不要写 {@code bus = Bus.MOD}。{@code value = Dist.CLIENT} 保证类只在客户端加载，
 * FML 的 {@code AutomaticEventSubscriber} 按"事件是否实现 {@code IModBusEvent}"把静态 {@code @SubscribeEvent} 方法
 * 自动分到 mod 总线（{@code RegisterRenderPipelinesEvent}/{@code EntityRenderersEvent.AddLayers}）或 game 总线
 * （{@code ClientTickEvent.Post}/{@code SubmitCustomGeometryEvent}）。</p>
 *
 * <p><b>刻意省略的旧注册（目标已有独立接线，或已被数据驱动/新架构替代，重复会冲突或编译不过）：</b></p>
 * <ul>
 *   <li>粒子 {@code registerParticleProviders}：目标 {@link ClientParticleProviders} 自带 {@code @EventBusSubscriber}。</li>
 *   <li>菜单屏 {@code registerScreens}：目标 {@link ClientMenuScreens} 已注册全部已迁菜单。</li>
 *   <li>实体/BE 渲染器 {@code registerBlockEntityRenderers}/{@code registerEntityRenderers}（含调试牛）：
 *       目标 {@link ClientEntityRenderers} 已完整包含，包括 {@code DEBUG_TOOLS} 分支。</li>
 *   <li>键位（{@link StorageKeyMappings}/{@link FixedModeKeyMappings}）、链接/读取器 tooltip
 *       （{@link PortableReaderTooltip}、{@link SwordTooltip} 等）：各自独立 {@code @EventBusSubscriber}，旧 {@code SuperbiaClient} 本就不管。</li>
 *   <li>核爆表现 {@code NukeClientEffects}：已在 §165 迁为目标类，自身 {@code @EventBusSubscriber} 处理
 *       pipelines / GUI / {@code SubmitCustomGeometryEvent} / tick / 相机事件，本类<b>不调用、不订阅</b>，否则会重复绘制或重复注册管线。</li>
 *   <li>{@code registerItemProperties}：旧线用 {@code ItemProperties.register} 注册弓/弩/三叉戟/盾的 pulling、pull、charged、
 *       throwing、blocking 等谓词；目标由 {@code assets/superbia/items/<id>.json} 的 select/condition/range_dispatch 数据驱动，
 *       且目标无旧 {@code ItemProperties} 注册路径，不迁移。</li>
 *   <li>{@code registerAdditionalModels}：旧线为人造暗物质三叉戟注册 {@code DarkMatterVanillaRenderer} 的扁平 2D 模型；
 *       目标未迁 {@code DarkMatterVanillaRenderer}，三叉戟改为数据驱动的平面物品模型，无需额外烘焙模型。</li>
 *   <li>{@code registerDarkMatterRenderers}：旧线用 {@code RegisterClientExtensionsEvent} +
 *       {@code IClientItemExtensions.getCustomRenderer()} 挂护盾/三叉戟的旧 BEWLR 外观；目标接口已移除该方法且物品模型数据驱动，不迁移。</li>
 *   <li>{@code addCosmicOverlay}：旧线用 {@code ModelEvent.ModifyBakingResult} 把带遮罩的物品包成 {@code CosmicBakedModel}，
 *       再由 {@code MixinItemRenderer}/{@code MixinArmRenderer} 叠画星空。目标未迁该模型包装与 Mixin，物品模型数据驱动，不迁移。</li>
 *   <li>配方书分类 {@code registerRecipeBookCategories}：目标已删除 {@code RegisterRecipeBookCategoriesEvent.registerRecipeCategoryFinder}，
 *       {@code ClientRecipeBook} 也不再有 "Unknown recipe category" 警告路径；配方分类由 {@code Recipe.recipeBookCategory()} 决定
 *       （目标 {@code PrideCraftingTableRecipe} 已返回 {@code RecipeBookCategories.CRAFTING_MISC}）。NeoForge 仅剩的
 *       {@code RegisterRecipeBookSearchCategoriesEvent} 用于 mod 搜索页签，不是旧 finder 的替代品，故整段省略。</li>
 *   <li>旧类 Javadoc 里的「物品星空叠加」说明（{@code CosmicBakedModel}/{@code MixinItemRenderer}/{@code MixinArmRenderer}）描述的是
 *       尚未迁入目标的旧架构，不是本入口的当前行为。{@link SuperbiaRenderTypes}/{@link SuperbiaShaders} 的回退管线是核心着色器静态近似，
 *       星海/背翼/护盾外观不等价于旧线（见交接 §169-§170）。</li>
 * </ul>
 */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class SuperbiaClient {
    private SuperbiaClient() {}

    /**
     * 目标 26 的着色器/管线槽位入口（mod 总线，仅客户端；取代旧 {@code RegisterShadersEvent}）。
     *
     * <p>两处登记都必须发生在客户端启动期：{@link SuperbiaShaders} 登记自己的 5 条槽位管线（内部有重复调用保护，忽略第二次）；
     * {@link DarkMatterShieldEffect} 把自己的私有薄膜管线加入预编译集合（不登记也会在首次绘制时惰性编译，登记只是提前到启动期）。
     * 本方法只挂一次，所以不会触发目标 "duplicate pipeline location" 异常。</p>
     */
    @SubscribeEvent
    public static void onRegisterRenderPipelines(RegisterRenderPipelinesEvent event) {
        SuperbiaShaders.onRegisterRenderPipelines(event);
        DarkMatterShieldEffect.onRegisterRenderPipelines(event);
    }

    /** 暗物质能量护盾薄膜：客户端每 tick 推进 20 tick 的形成 / 消散动画（game 总线）。 */
    @SubscribeEvent
    public static void onDarkMatterShieldClientTick(ClientTickEvent.Post event) {
        DarkMatterShieldEffect.tick();
    }

    /**
     * 暗物质能量护盾薄膜：以世界空间椭球绘制暗紫色薄膜（game 总线）。
     *
     * <p>旧线在这里判断 {@code RenderLevelStageEvent.Stage.AFTER_ENTITIES}；目标 {@code SubmitCustomGeometryEvent} 没有阶段枚举，
     * 类内自行按相机/关卡就绪与每名玩家强度过滤，再经 {@code SubmitNodeCollector} 延迟提交几何。本处不做额外门控。</p>
     */
    @SubscribeEvent
    public static void onRenderDarkMatterShieldFilm(SubmitCustomGeometryEvent event) {
        DarkMatterShieldEffect.render(event);
    }

    /**
     * 给玩家渲染器挂上 Superbia 的三层外观（mod 总线，仅客户端）：星海皮肤罩层 → 盔甲星空表面层 → 胸甲飞行背翼。
     *
     * <p><b>目标 API 适配（读 26.1.2.130 源核对）：</b>旧 {@code getSkins()/getSkin(skin)} + {@code PlayerRenderer} 已不存在。
     * 目标 {@code EntityRenderersEvent.AddLayers} 提供 {@code Set<PlayerModelType> getSkins()}（枚举仅 {@code WIDE}/{@code SLIM}）
     * 与 {@code <R extends AvatarRenderer<AbstractClientPlayer>> R getPlayerRenderer(PlayerModelType)}（可空）；
     * {@code AvatarRenderer<AbstractClientPlayer>} 继承 {@code LivingEntityRenderer<..., AvatarRenderState, PlayerModel>}，
     * 其 {@code addLayer(RenderLayer<AvatarRenderState, PlayerModel>)} 返回 boolean；三个迁移层的父类参数均为
     * {@code RenderLayerParent<AvatarRenderState, PlayerModel>}，渲染器自身即实现该接口，所以可直接把 {@code renderer} 作为 parent 传入。
     * 三层顺序与旧线一致，每个模型类型下一律 StarVeil → Armor → Wing。</p>
     *
     * <p><b>只加一次：</b>目标在 {@code EntityRenderDispatcher.onResourceManagerReload} 中每次重建全部渲染器实例后 post 本事件，
     * 因此这里按 {@code getSkins()} 的每个模型类型各装饰一次当前的新渲染器即可。不设 static "已加过"标志——那会在资源重载后
     * 跳过全新渲染器，导致外观永久消失。</p>
     */
    @SubscribeEvent
    public static void addPlayerLayers(EntityRenderersEvent.AddLayers event) {
        EntityModelSet models = event.getEntityModels();
        for (PlayerModelType skin : event.getSkins()) {
            AvatarRenderer<AbstractClientPlayer> renderer = event.getPlayerRenderer(skin);
            if (renderer == null) {
                continue;
            }
            // 1) 全套傲慢盔甲 → 父模型星空罩层（跟随动作）。
            renderer.addLayer(new StarVeilLayer(renderer));
            // 2) 盔甲表面特效：逐槽烘焙目标原版盔甲几何；构造二参 (parent, EntityModelSet)。
            renderer.addLayer(new SuperbiaArmorLayer(renderer, models));
            // 3) 胸甲飞行背翼；UUID/飞行态由该层在 submit 时经 state.id 回查客户端玩家（见 §170）。
            renderer.addLayer(new SuperbiaWingLayer(renderer));
        }
    }
}
