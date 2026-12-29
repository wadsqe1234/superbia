package com.superbia.client.model;

import com.google.common.collect.ImmutableMap;
import com.mojang.math.Quadrant;
import com.superbia.client.SuperbiaRenderTypes;
import com.superbia.client.SuperbiaShaders;
import com.superbia.client.SuperbiaShaderUniforms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.cuboid.ItemModelGenerator;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.ExtraFaceData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * 带星空覆层的物品模型包装（目标 26.1.2，替代旧线 {@code CosmicBakedModel} + {@code MixinItemRenderer}）。
 *
 * <h2>为什么不再包 BakedModel、也不再 Mixin ItemRenderer</h2>
 * <p>目标物品模型是数据驱动的 {@link ItemModel}：{@code assets/superbia/items/<id>.json} 被烘焙成
 * {@code composite / condition / range_dispatch / model} 等 {@code ItemModel} 树，由 {@link ItemStackRenderState}
 * 描述一帧的绘制，再经 {@code SubmitNodeCollector} 延迟提交。旧线“在 {@code ItemRenderer.render} HEAD 取消、
 * 自己画底图、endBatch、再画覆层”的路径已不存在。目标提供的等价扩展点是：
 * {@code ModelEvent.ModifyBakingResult} 里替换 {@code itemStackModels} 映射表项，把烘焙好的 {@link ItemModel}
 * 用本类包一层；{@link #update} 先让被包装模型按原样填充 {@link ItemStackRenderState}（底图），再追加一个
 * {@link ItemStackRenderState.LayerRenderState}，用 {@link CosmicOverlayRenderer} 作为特殊模型渲染器提交星空覆层。</p>
 *
 * <h2>与底图的对齐</h2>
 * <ul>
 *   <li>覆层图层使用与底图模型相同的 {@link ItemTransforms}（按物品模型的 JSON 继承关系在构造时给出：generated / handheld / bow）；
 *       {@code ItemStackRenderState.LayerRenderState.applyTransform} 对每个图层都先应用 {@code itemTransform}（含左手镜像）
 *       再乘 {@code localTransform}（本类为恒等矩阵，与 {@code minecraft:model} 物品一致），因此覆层与底图逐像素重合。</li>
 *   <li>覆层几何与目标 26.1.2 原版物品模型生成器逐顶点相同：复刻 {@code ItemModelGenerator.bakeExtrudedSprite}
 *       （from 0,0,7.5 → to 16,16,8.5；SOUTH 面 UV 0,0,16,16；NORTH 面 UV 16,0,0,16；外加
 *       {@code ItemModelGenerator.bakeSideFaces} 的像素边缘挤出侧面），与旧线 1.21.1
 *       {@code CosmicBakedModel} 用旧 {@code ItemModelGenerator.processFrames + FaceBakery.bakeQuad}
 *       生成底图同款网格的做法一致（2026-12-27 修正：此前手搓 0.25..15.75 内缩两片平面导致覆层相对底图微小偏移）。
 *       着色器用 {@code local = (UV0 - spriteRect.xy) / spriteRect.zw} 还原 0..1 的物品局部坐标，再按 maskRect
 *       采样方块图集里的遮罩 alpha 决定哪些像素出星。</li>
 *   <li>物品 sprite 在 items 图集、遮罩 sprite 在方块图集（目标把物品图集独立为 {@code textures/atlas/items.png}），
 *       两者都在运行时经 {@link net.minecraft.client.resources.model.sprite.AtlasManager} 解析（资源重载后自动取新 sprite）。</li>
 * </ul>
 *
 * <h2>弓的拉弓变体</h2>
 * <p>底图 {@code superbia:superbia_bow} 是一个 {@code condition(using_item)} → {@code range_dispatch(use_duration, scale=0.05)}
 * 的条件模型树；它只负责底图。覆层同样需要在“未拉弓 / pulling_0 / pulling_1 / pulling_2”之间切换遮罩与物品 sprite：
 * 本类对 {@link Kind#BOW} 用与数据驱动模型完全相同的判据（{@code owner.isUsingItem() && getUseItem()==stack}，
 * 数值 = {@code (stack.getUseDuration(owner) - owner.getUseItemRemainingTicks()) * 0.05}，阈值 0.65 / 0.9）选择变体。</p>
 */
public final class CosmicOverlayItemModel implements ItemModel {
    /** 物品图集纹理标识（= 已过时的 {@code TextureAtlas.LOCATION_ITEMS} 同值）。 */
    private static final Identifier ITEMS_ATLAS = Identifier.withDefaultNamespace("textures/atlas/items.png");

    private static final Matrix4fc IDENTITY = new Matrix4f();

    /** 覆层遮罩/物品 sprite 的选择方式。 */
    public enum Kind {
        /** 固定遮罩（剑、镐、斧、锹、锄、锭、粒、四件盔甲）。 */
        STATIC,
        /** 弓：按原版 using_item + use_duration 条件在 4 段拉弓外观间切换。 */
        BOW,
        /** 矛：与 items JSON 的 display_context 选择一致，GUI/展示用图标变体，手持用 in-hand 变体。 */
        SPEAR
    }

    /** 覆层图案风格：默认球面星海，或本源核心专属的“群星万象”。 */
    public enum OverlayStyle {
        COSMIC_SHELL,
        CELESTIAL
    }

    /** 一组“遮罩 sprite + 物品 sprite”（均在各自图集中的 sprite id）。 */
    private record Variant(Identifier mask, Identifier sprite) {
    }

    private final ItemModel delegate;
    private final Kind kind;
    private final OverlayStyle style;
    private final ItemTransforms transforms;
    private final Variant fixedVariant;
    private final Variant bowIdle;
    private final Variant bowPulling0;
    private final Variant bowPulling1;
    private final Variant bowPulling2;
    /** 矛的 in-hand 变体；其它 Kind 为 null。 */
    private final Variant alternateVariant;

    private final Map<TextureAtlasSprite, List<BakedQuad>> quadsBySprite = new IdentityHashMap<>();
    private final Map<TextureAtlasSprite, Vector3fc[]> extentsBySprite = new IdentityHashMap<>();

    private CosmicOverlayItemModel(ItemModel delegate, Kind kind, OverlayStyle style, ItemTransforms transforms,
                                   Variant fixedVariant, Variant bowIdle, Variant bowPulling0,
                                   Variant bowPulling1, Variant bowPulling2, Variant alternateVariant) {
        this.delegate = delegate;
        this.kind = kind;
        this.style = style;
        this.transforms = transforms;
        this.fixedVariant = fixedVariant;
        this.bowIdle = bowIdle;
        this.bowPulling0 = bowPulling0;
        this.bowPulling1 = bowPulling1;
        this.bowPulling2 = bowPulling2;
        this.alternateVariant = alternateVariant;
    }

    // ------------------------------------------------------------------ 构造入口（由 SuperbiaClient.addCosmicOverlay 调用）

    /**
     * 固定遮罩的物品（模型父级为 {@code item/handheld} 或 {@code item/generated}）。
     *
     * @param delegate 已烘焙的原物品模型
     * @param kind     {@link Kind#STATIC} 或 {@link Kind#BOW}
     * @param itemName 物品 path 名（如 {@code superbia_sword}）：物品 sprite 为 {@code superbia:item/<itemName>}
     * @param maskName 遮罩文件名（不含路径/扩展名，如 {@code superbia_sword_blade_mask}）：遮罩 sprite 为 {@code superbia:mask/<maskName>}
     */
    public static CosmicOverlayItemModel staticOverlay(ItemModel delegate, Kind kind, String itemName, String maskName) {
        return staticOverlay(delegate, kind, itemName, maskName, OverlayStyle.COSMIC_SHELL);
    }

    /** 固定遮罩，可指定覆层风格（本源核心使用 {@link OverlayStyle#CELESTIAL}）。 */
    public static CosmicOverlayItemModel staticOverlay(ItemModel delegate, Kind kind, String itemName,
                                                       String maskName, OverlayStyle style) {
        Variant v = variant("superbia:item/" + itemName, "superbia:mask/" + maskName);
        ItemTransforms transforms = kind == Kind.BOW ? BOW_TRANSFORMS : (isHandheld(itemName) ? HANDHELD_TRANSFORMS : GENERATED_TRANSFORMS);
        return new CosmicOverlayItemModel(delegate, kind, style, transforms, v, null, null, null, null, null);
    }

    /** 弓：4 段拉弓变体（idle=bow、pulling_0/1/2），模型父级带 {@code superbia_bow} 的自定义 display。 */
    public static CosmicOverlayItemModel bowOverlay(ItemModel delegate) {
        return new CosmicOverlayItemModel(delegate, Kind.BOW, OverlayStyle.COSMIC_SHELL, BOW_TRANSFORMS, null,
                variant("superbia:item/superbia_bow", "superbia:mask/superbia_bow_head_mask"),
                variant("superbia:item/superbia_bow_pulling_0", "superbia:mask/superbia_bow_pulling_0_mask"),
                variant("superbia:item/superbia_bow_pulling_1", "superbia:mask/superbia_bow_pulling_1_mask"),
                variant("superbia:item/superbia_bow_pulling_2", "superbia:mask/superbia_bow_pulling_2_mask"), null);
    }

    /**
     * 矛：GUI/ground/fixed/on_shelf 用 16×16 图标与对应矛头遮罩；其余 display_context（手持/展示等）
     * 用 32×32 in-hand 贴图与对应矛头遮罩，变换沿用原版 {@code spear_in_hand} 的 display。
     */
    public static CosmicOverlayItemModel spearOverlay(ItemModel delegate) {
        return new CosmicOverlayItemModel(
                delegate, Kind.SPEAR, OverlayStyle.COSMIC_SHELL, GENERATED_TRANSFORMS,
                variant("superbia:item/superbia_spear", "superbia:mask/superbia_spear_head_mask"),
                null, null, null, null,
                variant("superbia:item/superbia_spear_in_hand", "superbia:mask/superbia_spear_in_hand_head_mask"));
    }

    private static Variant variant(String sprite, String mask) {
        return new Variant(Identifier.parse(mask), Identifier.parse(sprite));
    }

    private static boolean isHandheld(String itemName) {
        return switch (itemName) {
            case "superbia_sword", "superbia_pickaxe", "superbia_axe", "superbia_shovel", "superbia_hoe",
                    "pride_origin_core" -> true;
            default -> false;
        };
    }

    /** Matches the cases in the spear items JSON: only these contexts use the 16×16 GUI icon model. */
    private static boolean isSpearInHandContext(ItemDisplayContext context) {
        return context != ItemDisplayContext.GUI
                && context != ItemDisplayContext.GROUND
                && context != ItemDisplayContext.FIXED
                && context != ItemDisplayContext.ON_SHELF;
    }

    // ------------------------------------------------------------------ ItemModel

    @Override
    public void update(ItemStackRenderState output, ItemStack stack, ItemModelResolver resolver,
                       ItemDisplayContext displayContext, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        // 1) 原物品模型照常填充底图图层（含弓的条件切换、附魔光泽等全部原版行为）。
        this.delegate.update(output, stack, resolver, displayContext, level, owner, seed);

        // 2) 选本次要画的覆层变体。
        boolean spearInHand = false;
        Variant variant;
        if (this.kind == Kind.BOW) {
            variant = selectBowVariant(stack, owner);
        } else if (this.kind == Kind.SPEAR) {
            spearInHand = isSpearInHandContext(displayContext);
            variant = spearInHand ? this.alternateVariant : this.fixedVariant;
        } else {
            variant = this.fixedVariant;
        }
        if (variant == null) {
            return;
        }

        // 3) 运行时解析图集 sprite：物品 sprite 在 items 图集，遮罩 sprite 在方块图集。
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getAtlasManager() == null) {
            return;
        }
        TextureAtlasSprite itemSprite = minecraft.getAtlasManager().get(new SpriteId(ITEMS_ATLAS, variant.sprite()));
        TextureAtlasSprite maskSprite = minecraft.getAtlasManager().get(new SpriteId(SuperbiaRenderTypes.BLOCK_ATLAS, variant.mask()));
        if (itemSprite == null || maskSprite == null) {
            return;
        }

        List<BakedQuad> quads = this.quadsBySprite.computeIfAbsent(itemSprite, CosmicOverlayItemModel::bakeOverlayQuads);
        Vector3fc[] extents = this.extentsBySprite.computeIfAbsent(itemSprite, sprite -> CuboidItemModelWrapper.computeExtents(bakeOverlayQuads(sprite)));
        if (quads.isEmpty()) {
            return;
        }

        float[] spriteRect = rectOf(itemSprite);
        float[] maskRect = rectOf(maskSprite);
        RenderType renderType;
        SuperbiaShaderUniforms.Effect effect;
        if (this.style == OverlayStyle.CELESTIAL) {
            // 着色器注册失败时只跳过我方覆层，底图仍由 delegate 正常绘制。
            if (SuperbiaShaders.ORIGIN_CELESTIAL == null) {
                return;
            }
            renderType = SuperbiaRenderTypes.celestialShell(variant.mask(), spriteRect);
            effect = SuperbiaShaderUniforms.Effect.ORIGIN_CELESTIAL;
        } else {
            if (SuperbiaShaders.COSMIC_SHELL == null) {
                return;
            }
            renderType = SuperbiaRenderTypes.cosmicShell(variant.mask(), spriteRect);
            effect = SuperbiaShaderUniforms.Effect.COSMIC_SHELL;
        }

        // 4) 追加覆层图层：与原版特殊模型（盾/三叉戟）相同的图层结构，变换与底图一致。
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        layer.setExtents(() -> extents);
        layer.setLocalTransform(IDENTITY);
        ItemTransforms itemTransforms = this.kind == Kind.SPEAR
                ? (spearInHand ? SPEAR_IN_HAND_TRANSFORMS : GENERATED_TRANSFORMS)
                : this.transforms;
        layer.setItemTransform(itemTransforms.getTransform(displayContext));
        layer.setUsesBlockLight(false);
        layer.setParticleMaterial(new Material.Baked(itemSprite, false));

        float guiMode = displayContext == ItemDisplayContext.GUI ? 1.0F : 0.0F;
        layer.setupSpecialModel(CosmicOverlayRenderer.INSTANCE, new CosmicOverlayArgument(
                renderType,
                quads,
                spriteRect,
                maskRect,
                SuperbiaShaderUniforms.wallTimeSeconds(),
                SuperbiaShaderUniforms.cameraYaw(),
                SuperbiaShaderUniforms.cameraPitch(),
                guiMode,
                effect));
        // 覆层随时间漂移/旋转，必须标记为动态，否则物品渲染状态会被缓存复用、参数不刷新。
        output.setAnimated();
    }

    /** 与 {@code superbia_bow.json} 的条件模型同样的判据（using_item → use_duration×0.05，阈值 0.65/0.9）。 */
    @Nullable
    private Variant selectBowVariant(ItemStack stack, @Nullable ItemOwner owner) {
        LivingEntity user = owner == null ? null : owner.asLivingEntity();
        if (user == null || !user.isUsingItem() || user.getUseItem() != stack) {
            return this.bowIdle;
        }
        float value = (stack.getUseDuration(user) - user.getUseItemRemainingTicks()) * 0.05F;
        if (value >= 0.9F) {
            return this.bowPulling2;
        }
        if (value >= 0.65F) {
            return this.bowPulling1;
        }
        return this.bowPulling0;
    }

    // ------------------------------------------------------------------ 几何

    /** sprite 在所属图集中的矩形 (u0, v0, du, dv)。 */
    private static float[] rectOf(TextureAtlasSprite sprite) {
        return new float[]{sprite.getU0(), sprite.getV0(), sprite.getU1() - sprite.getU0(), sprite.getV1() - sprite.getV0()};
    }

    /** 与目标原版物品模型烘焙相同的恒等 ModelState（BlockModelRotation.IDENTITY，与 CuboidItemModelWrapper.bake 传入者一致）。 */
    private static final ModelState OVERLAY_MODEL_STATE = BlockModelRotation.IDENTITY;

    /**
     * 目标原版烘焙器的 interner 只是一个相等性/去重缓存；覆层几何在运行时逐 sprite 烘焙并缓存，
     * 这里用恒等实现即可产出与底图完全相同的顶点位置/UV。
     */
    private static final ModelBaker.Interner OVERLAY_INTERNER = new ModelBaker.Interner() {
        @Override
        public Vector3fc vector(Vector3fc vector) {
            return vector;
        }

        @Override
        public BakedQuad.MaterialInfo materialInfo(BakedQuad.MaterialInfo materialInfo) {
            return materialInfo;
        }
    };

    /**
     * 烘出覆层几何：与目标 26.1.2 原版 {@code ItemModelGenerator.bakeExtrudedSprite} 完全同法、同参数——
     * from=(0,0,7.5F)、to=(16,16,8.5F)，SOUTH 面 {@code CuboidFace.UVs(0,0,16,16)}、NORTH 面
     * {@code CuboidFace.UVs(16,0,0,16)}，再由 {@link ItemModelGenerator#bakeSideFaces} 生成非透明像素边缘的挤出侧面。
     * 这样覆层与底图逐顶点重合、UV 映射一致（旧线 1.21.1 CosmicBakedModel 用旧
     * {@code ItemModelGenerator.processFrames + FaceBakery.bakeQuad} 得到的也正是这套「16×16 平面 + 侧面」网格）。
     * 此前手搓的两张 0.25..15.75 内缩平面会让遮罩/星场相对物品贴图缩进最多 0.25 模型单位并约 3% 压缩，
     * 即用户看到的微小偏移；现在统一回到生成器原样。
     */
    private static List<BakedQuad> bakeOverlayQuads(TextureAtlasSprite sprite) {
        BakedQuad.MaterialInfo material = new BakedQuad.MaterialInfo(
                sprite,
                ChunkSectionLayer.TRANSLUCENT,
                RenderTypes.itemTranslucent(sprite.atlasLocation()),
                0,
                true,
                0,
                true);
        Vector3f from = new Vector3f(0.0F, 0.0F, 7.5F);
        Vector3f to = new Vector3f(16.0F, 16.0F, 8.5F);
        QuadCollection.Builder builder = new QuadCollection.Builder();
        builder.addUnculledFace(FaceBakery.bakeQuad(
                OVERLAY_INTERNER, from, to, new CuboidFace.UVs(0.0F, 0.0F, 16.0F, 16.0F),
                Quadrant.R0, material, Direction.SOUTH, OVERLAY_MODEL_STATE, null, ExtraFaceData.DEFAULT));
        builder.addUnculledFace(FaceBakery.bakeQuad(
                OVERLAY_INTERNER, from, to, new CuboidFace.UVs(16.0F, 0.0F, 0.0F, 16.0F),
                Quadrant.R0, material, Direction.NORTH, OVERLAY_MODEL_STATE, null, ExtraFaceData.DEFAULT));
        ItemModelGenerator.bakeSideFaces(builder, OVERLAY_INTERNER, OVERLAY_MODEL_STATE, material, ExtraFaceData.DEFAULT);
        return builder.build().getAll();
    }

    // ------------------------------------------------------------------ 物品显示变换（与模型 JSON 的继承结果一致）

    /** 构造一个 {@link ItemTransform}：旋转（度）、平移（1/16 方块，与 JSON 一致在后乘以 0.0625）、等比缩放。 */
    private static ItemTransform transform(float rotX, float rotY, float rotZ,
                                           float tx, float ty, float tz, float scale) {
        return transform(rotX, rotY, rotZ, tx, ty, tz, scale, scale, scale);
    }

    /** Same as above with a non-uniform scale (spear in-hand display uses anisotropic scale). */
    private static ItemTransform transform(float rotX, float rotY, float rotZ,
                                           float tx, float ty, float tz, float sx, float sy, float sz) {
        return new ItemTransform(
                new Vector3f(rotX, rotY, rotZ),
                new Vector3f(tx, ty, tz).mul(0.0625F),
                new Vector3f(sx, sy, sz));
    }

    /** {@code assets/minecraft/models/item/generated.json} 的 display 变换（其余上下文 NO_TRANSFORM）。 */
    private static final ItemTransforms GENERATED_TRANSFORMS = generated(null, null, null, null);

    /** {@code assets/minecraft/models/item/handheld.json}（父级 generated + 手持覆盖）。 */
    private static final ItemTransforms HANDHELD_TRANSFORMS = generated(
            transform(0.0F, -90.0F, 55.0F, 0.0F, 4.0F, 0.5F, 0.85F),
            transform(0.0F, 90.0F, -55.0F, 0.0F, 4.0F, 0.5F, 0.85F),
            transform(0.0F, -90.0F, 25.0F, 1.13F, 3.2F, 1.13F, 0.68F),
            transform(0.0F, 90.0F, -25.0F, 1.13F, 3.2F, 1.13F, 0.68F));

    /** {@code superbia:item/superbia_bow.json}（父级 handheld + 自定义 display 覆盖；拉弓三帧继承它）。 */
    private static final ItemTransforms BOW_TRANSFORMS = generated(
            transform(-80.0F, 260.0F, -40.0F, -1.0F, -2.0F, 2.5F, 0.9F),
            transform(-80.0F, -280.0F, 40.0F, -1.0F, -2.0F, 2.5F, 0.9F),
            transform(0.0F, -90.0F, 25.0F, 1.13F, 3.2F, 1.13F, 0.68F),
            transform(0.0F, 90.0F, -25.0F, 1.13F, 3.2F, 1.13F, 0.68F));

    /** {@code assets/minecraft/models/item/spear_in_hand.json}（generated 基座 + 四个手持覆盖）。 */
    private static final ItemTransforms SPEAR_IN_HAND_TRANSFORMS = generated(
            transform(5.0F, 270.0F, -40.0F, 0.0F, 2.0F, 2.0F, 1.7F, 1.7F, 0.85F),
            transform(5.0F, -270.0F, 40.0F, 0.0F, 2.0F, 2.0F, 1.7F, 1.7F, 0.85F),
            transform(-20.0F, 90.0F, -35.0F, 3.13F, 2.0F, 0.13F, 1.36F, 1.36F, 0.68F),
            transform(-20.0F, -90.0F, 35.0F, 3.13F, 2.0F, 0.13F, 1.36F, 1.36F, 0.68F));

    /**
     * 以 generated 的 ground/head/fixed 为基，按需覆盖四个手持上下文（null 表示沿用 generated 的值：
     * thirdperson_righthand(0,3,1)×0.55、firstperson_righthand(0,-90,25) trans(1.13,3.2,1.13)×0.68；
     * 左手的缺省 = 右手，由 {@code ItemTransforms} 的缺省语义一致处理）。
     */
    private static ItemTransforms generated(@Nullable ItemTransform thirdRight, @Nullable ItemTransform thirdLeft,
                                            @Nullable ItemTransform firstRight, @Nullable ItemTransform firstLeft) {
        ItemTransform genThirdRight = transform(0.0F, 0.0F, 0.0F, 0.0F, 3.0F, 1.0F, 0.55F);
        ItemTransform genFirstRight = transform(0.0F, -90.0F, 25.0F, 1.13F, 3.2F, 1.13F, 0.68F);
        ItemTransform thirdR = thirdRight != null ? thirdRight : genThirdRight;
        ItemTransform thirdL = thirdLeft != null ? thirdLeft : thirdR;
        ItemTransform firstR = firstRight != null ? firstRight : genFirstRight;
        ItemTransform firstL = firstLeft != null ? firstLeft : firstR;
        return new ItemTransforms(
                thirdL, thirdR, firstL, firstR,
                transform(0.0F, 180.0F, 0.0F, 0.0F, 13.0F, 7.0F, 1.0F),   // head
                ItemTransform.NO_TRANSFORM,                                 // gui（generated 未定义）
                transform(0.0F, 0.0F, 0.0F, 0.0F, 2.0F, 0.0F, 0.5F),       // ground
                transform(0.0F, 180.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F),     // fixed
                ItemTransform.NO_TRANSFORM,                                 // on_shelf
                ImmutableMap.of());
    }
}
