package com.superbia.client;

import com.superbia.Superbia;
import com.superbia.client.model.CosmicOverlayItemModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.entity.HorseRenderer;
import net.minecraft.client.renderer.entity.HappyGhastRenderer;
import net.minecraft.client.renderer.entity.NautilusRenderer;
import net.minecraft.client.renderer.entity.WolfRenderer;
import net.minecraft.client.renderer.entity.ZombieNautilusRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.nautilus.Nautilus;
import net.minecraft.world.entity.player.PlayerModelType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.Map;

/**
 * 目标 26.1.2（NeoForge 26.1.2.130 / Java 25）客户端接线入口。
 *
 * <p>旧 1.21.1 线的 {@code SuperbiaClient} 是一个"大而全"的注册类。目标线已经把大部分职责拆到各自带
 * {@code @EventBusSubscriber} 的独立类里，所以本类<b>只做客户端外观/管线接线</b>，其余旧注册刻意不再重复：</p>
 * <ol>
 *   <li><b>mod 总线 {@link RegisterRenderPipelinesEvent}</b>（{@code IModBusEvent}）：
 *       {@link SuperbiaShaders#onRegisterRenderPipelines(RegisterRenderPipelinesEvent)} 登记 6 条自定义着色器管线
 *       （cosmic_shell / cosmic_armor / wing_base / wing_glow / nuke_glow / energy_shield）。
 *       目标已无 {@code ShaderInstance}/{@code RegisterShadersEvent}，旧 {@code registerShaders} 由本方法取代。</li>
 *   <li><b>mod 总线 {@link ModelEvent.ModifyBakingResult}</b>：{@link #addCosmicOverlay} 把 18 件带星空覆层的物品模型（13 件普通固定遮罩 + 本源核心专属“群星万象” + 弓 4 变体）
 *       替换为 {@link CosmicOverlayItemModel}（星空覆层经 {@code SpecialModelRenderer} 提交，见 {@code CosmicOverlayRenderer}）。</li>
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
 *       目标线不保留该类，三叉戟改由数据驱动的平面物品模型渲染，无需额外烘焙模型。</li>
 *   <li>{@code registerDarkMatterRenderers}：旧线用 {@code RegisterClientExtensionsEvent} +
 *       {@code IClientItemExtensions.getCustomRenderer()} 挂护盾/三叉戟的旧 BEWLR 外观；目标接口已移除该方法且物品模型数据驱动，不迁移。</li>
 *   <li>配方书分类 {@code registerRecipeBookCategories}：目标已删除 {@code RegisterRecipeBookCategoriesEvent.registerRecipeCategoryFinder}，
 *       {@code ClientRecipeBook} 也不再有 "Unknown recipe category" 警告路径；配方分类由 {@code Recipe.recipeBookCategory()} 决定
 *       （目标 {@code PrideCraftingTableRecipe} 已返回 {@code RecipeBookCategories.CRAFTING_MISC}）。NeoForge 仅剩的
 *       {@code RegisterRecipeBookSearchCategoriesEvent} 用于 mod 搜索页签，不是旧 finder 的替代品，故整段省略。</li>
 * </ul>
 *
 * <p><b>外观实现（§211 起）：</b>{@link SuperbiaShaders} 的 6 条管线加载随包的 {@code #version 330} 着色器
 * （{@code assets/superbia/shaders/core/cosmic_shell|cosmic_armor|wing|nuke_fx|energy_shield}），
 * {@link SuperbiaRenderTypes} 用这些管线构造 RenderType；自定义参数经 {@link SuperbiaShaderUniforms}（std140 UBO
 * {@code SuperbiaParams}）与三条客户端 Mixin（{@code SuperbiaRenderPassMixin}/{@code SuperbiaRenderTypeMixin}/
 * {@code SuperbiaRenderSystemMixin}）在真实 draw 时绑定。旧线“静态贴图回退”已全部替换。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class SuperbiaClient {
    private SuperbiaClient() {}

    /**
     * 13 件普通固定遮罩物品：物品 path 名 → 遮罩文件名（{@code textures/mask/<name>.png}）。
     * 本源核心使用专属 {@code origin_celestial} 覆层（见 {@link #addCosmicOverlay}），不在此表；弓（pulling_0/1/2 三个拉弓帧）
     * 也不在此表，由 {@link CosmicOverlayItemModel#bowOverlay} 按 using_item/use_duration 条件选择。
     */
    private static final Map<String, String> COSMIC_OVERLAYS = Map.ofEntries(
            Map.entry("superbia_sword", "superbia_sword_blade_mask"),
            Map.entry("superbia_pickaxe", "superbia_pickaxe_head_mask"),
            Map.entry("superbia_axe", "superbia_axe_head_mask"),
            Map.entry("superbia_shovel", "superbia_shovel_head_mask"),
            Map.entry("superbia_hoe", "superbia_hoe_head_mask"),
            Map.entry("superbia_ingot", "superbia_ingot_mask"),
            Map.entry("superbia_nugget", "superbia_nugget_mask"),
            Map.entry("superbia_helmet", "superbia_helmet_mask"),
            Map.entry("superbia_chestplate", "superbia_chestplate_mask"),
            Map.entry("superbia_leggings", "superbia_leggings_mask"),
            Map.entry("superbia_boots", "superbia_boots_mask"),
            Map.entry("superbia_horse_armor", "superbia_horse_armor_mask"),
            Map.entry("superbia_wolf_armor", "superbia_wolf_armor_mask"),
            Map.entry("superbia_nautilus_armor", "superbia_nautilus_armor_mask"),
            Map.entry("superbia_harness", "superbia_harness_mask"));

    /**
     * 给带星空覆层的物品套一层 {@link CosmicOverlayItemModel}（mod 总线，仅客户端）。
     *
     * <p>旧线把 {@code BakedModel} 包成 {@code CosmicBakedModel} 并由 {@code MixinItemRenderer} 在 ItemRenderer HEAD
     * 接管；目标物品模型改为数据驱动的 {@code ItemModel}，扩展点是本事件给出的
     * {@code ModelEvent.ModifyBakingResult#getBakingResult().itemStackModels()}：键是物品 id（{@code assets/superbia/items/<path>.json}），
     * 值是已烘焙的 {@link ItemModel}。这里把 13 件固定遮罩物品与弓替换为包装模型，原模型保留为 delegate 继续画底图。</p>
     *
     * <p>本事件在模型烘焙工作线程触发：只做映射表替换与常量构造，不访问 {@code Minecraft} 或图集；sprite 解析推迟到
     * {@link CosmicOverlayItemModel#update}（渲染线程）里进行。</p>
     */
    @SubscribeEvent
    public static void addCosmicOverlay(ModelEvent.ModifyBakingResult event) {
        Map<Identifier, ItemModel> models = event.getBakingResult().itemStackModels();
        for (Map.Entry<String, String> entry : COSMIC_OVERLAYS.entrySet()) {
            Identifier id = Identifier.fromNamespaceAndPath(Superbia.MODID, entry.getKey());
            ItemModel baked = models.get(id);
            if (baked != null && !(baked instanceof CosmicOverlayItemModel)) {
                models.put(id, CosmicOverlayItemModel.staticOverlay(
                        baked, CosmicOverlayItemModel.Kind.STATIC, entry.getKey(), entry.getValue()));
            }
        }
        // 本源核心使用专属“群星万象”着色器，不与普通 cosmic_shell 覆层混用。
        Identifier originId = Identifier.fromNamespaceAndPath(Superbia.MODID, "pride_origin_core");
        ItemModel origin = models.get(originId);
        if (origin != null && !(origin instanceof CosmicOverlayItemModel)) {
            models.put(originId, CosmicOverlayItemModel.staticOverlay(
                    origin, CosmicOverlayItemModel.Kind.STATIC, "pride_origin_core", "pride_origin_core_mask",
                    CosmicOverlayItemModel.OverlayStyle.CELESTIAL));
        }
        Identifier bowId = Identifier.fromNamespaceAndPath(Superbia.MODID, "superbia_bow");
        ItemModel bow = models.get(bowId);
        if (bow != null && !(bow instanceof CosmicOverlayItemModel)) {
            models.put(bowId, CosmicOverlayItemModel.bowOverlay(bow));
        }
        Identifier spearId = Identifier.fromNamespaceAndPath(Superbia.MODID, "superbia_spear");
        ItemModel spear = models.get(spearId);
        if (spear != null && !(spear instanceof CosmicOverlayItemModel)) {
            models.put(spearId, CosmicOverlayItemModel.spearOverlay(spear));
        }
    }

    /**
     * 目标 26 的着色器/管线槽位入口（mod 总线，仅客户端；取代旧 {@code RegisterShadersEvent}）。
     *
     * <p>{@link SuperbiaShaders} 登记 6 条自定义着色器管线（内部有重复调用保护，忽略第二次）。
     * 本方法只挂一次，所以不会触发目标 "duplicate pipeline location" 异常。</p>
     */
    @SubscribeEvent
    public static void onRegisterRenderPipelines(RegisterRenderPipelinesEvent event) {
        SuperbiaShaders.onRegisterRenderPipelines(event);
    }

    /**
     * 注册自定义特殊模型渲染器编解码器（mod 总线，仅客户端）：{@code superbia:dark_matter_shield}
     * 用于暗物质能量护盾的 3D 护盾渲染（原版 {@code ShieldModel} 几何 + 模组贴图
     * {@code superbia:entity/artificial_dark_matter_shield}），见 {@link DarkMatterShieldSpecialRenderer}。
     */
    @SubscribeEvent
    public static void onRegisterSpecialModelRenderers(RegisterSpecialModelRendererEvent event) {
        event.register(Identifier.fromNamespaceAndPath(Superbia.MODID, "dark_matter_shield"),
                DarkMatterShieldSpecialRenderer.Unbaked.MAP_CODEC);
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
        // Animal armor starfield: same cosmicArmor render type on the vanilla HORSE_ARMOR / WOLF_ARMOR
        // geometry, added after the vanilla equipment layers.
        HorseRenderer horse = event.getRenderer(EntityType.HORSE);
        if (horse != null) {
            horse.addLayer(new SuperbiaHorseArmorLayer(horse, models));
        }
        WolfRenderer wolf = event.getRenderer(EntityType.WOLF);
        if (wolf != null) {
            wolf.addLayer(new SuperbiaWolfArmorLayer(wolf, models));
        }
        NautilusRenderer<Nautilus> nautilus = event.getRenderer(EntityType.NAUTILUS);
        if (nautilus != null) {
            nautilus.addLayer(new SuperbiaNautilusArmorLayer(nautilus, models));
        }
        ZombieNautilusRenderer zombieNautilus = event.getRenderer(EntityType.ZOMBIE_NAUTILUS);
        if (zombieNautilus != null) {
            zombieNautilus.addLayer(new SuperbiaNautilusArmorLayer(zombieNautilus, models));
        }
        HappyGhastRenderer happyGhast = event.getRenderer(EntityType.HAPPY_GHAST);
        if (happyGhast != null) {
            happyGhast.addLayer(new SuperbiaHarnessLayer(happyGhast, models));
        }
    }
}
