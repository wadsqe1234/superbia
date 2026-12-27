package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import com.superbia.Superbia;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.equipment.ShieldModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/**
 * 人造暗物质能量护盾的自定义特殊模型渲染器（目标 26.1.2 数据驱动物品模型版）。
 *
 * <h2>背景</h2>
 * <p>目标线不再有 1.21.1 的 {@code BlockEntityWithoutLevelRenderer}/{@code IClientItemExtensions.getCustomRenderer()}；
 * 原 {@code DarkMatterVanillaRenderer} 用原版 {@code ShieldModel} 几何 + 模组贴图
 * {@code superbia:textures/entity/artificial_dark_matter_shield.png}（64×64）绘制护盾盘面与握把。
 * 迁移时该物品暂时套用了原版 {@code minecraft:special → minecraft:shield} 特殊模型，结果渲染成原版木盾贴图
 * （用户实机反馈“盾牌的材质不知道去哪里了”）。</p>
 *
 * <h2>目标线做法</h2>
 * <p>NeoForge 的 {@code RegisterSpecialModelRendererEvent}（mod 总线）允许注册自定义的
 * {@link SpecialModelRenderer.Unbaked} 编解码器；物品 JSON 的 {@code "model": {"type": "superbia:dark_matter_shield"}}
 * 即可使用本渲染器。实现与原版 {@code ShieldSpecialRenderer}（26.1.2）同构：</p>
 * <ul>
 *   <li>几何：原版 {@code ShieldModel}（{@code ModelLayers.SHIELD} 烘焙的 plate + handle 部件，UV 布局与原 1.21.1
 *       {@code ShieldModel} 相同，所以旧 64×64 护盾贴图可直接复用）；</li>
 *   <li>贴图：{@link #SPRITE} = 方块图集里 stitched 的 {@code superbia:entity/artificial_dark_matter_shield}
 *       （由 {@code assets/minecraft/atlases/blocks.json} 的 single source 加入）；</li>
 *   <li>提交：{@code submitNodeCollector.submitModel(model, Unit.INSTANCE, poseStack, lightCoords, overlayCoords, -1,
 *       SPRITE, sprites, outlineColor, null)} —— 走模型部件渲染管线，按当前投影/深度/发光（附魔光泽）正常参与批次；
 *       姿态翻转由物品 JSON 里的 transformation |scale [1,-1,-1]| 提供（与原版盾相同）。</li>
 * </ul>
 * <p>没有旗帜纹样层（旧线护盾就是纯暗物质盘面；物品组件 BANNER_PATTERNS 为空，仅用于原版盾牌组件兼容）。</p>
 */
public final class DarkMatterShieldSpecialRenderer implements SpecialModelRenderer<Unit> {
    /** 方块图集里的精灵 id：纹理 {@code assets/superbia/textures/entity/artificial_dark_matter_shield.png}。 */
    public static final SpriteId SPRITE = new SpriteId(
            TextureAtlas.LOCATION_BLOCKS,
            Identifier.fromNamespaceAndPath(Superbia.MODID, "entity/artificial_dark_matter_shield"));

    private final SpriteGetter sprites;
    private final ShieldModel model;

    public DarkMatterShieldSpecialRenderer(SpriteGetter sprites, ShieldModel model) {
        this.sprites = sprites;
        this.model = model;
    }

    @Override
    @Nullable
    public Unit extractArgument(ItemStack stack) {
        return Unit.INSTANCE;
    }

    @Override
    public void submit(@Nullable Unit argument, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
                       int lightCoords, int overlayCoords, boolean hasFoil, int outlineColor) {
        submitNodeCollector.submitModel(this.model, Unit.INSTANCE, poseStack, lightCoords, overlayCoords, -1,
                SPRITE, this.sprites, outlineColor, null);
        if (hasFoil) {
            submitNodeCollector.submitModel(this.model, Unit.INSTANCE, poseStack, RenderTypes.entityGlint(),
                    lightCoords, overlayCoords, -1, this.sprites.get(SPRITE), 0, null);
        }
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        PoseStack poseStack = new PoseStack();
        this.model.root().getExtentsForGui(poseStack, output);
    }

    /** 物品 JSON 里 {@code {"type": "superbia:dark_matter_shield"}} 的无参编解码器。 */
    public record Unbaked() implements SpecialModelRenderer.Unbaked<Unit> {
        public static final Unbaked INSTANCE = new Unbaked();
        public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(INSTANCE);

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public SpecialModelRenderer<Unit> bake(SpecialModelRenderer.BakingContext context) {
            return new DarkMatterShieldSpecialRenderer(context.sprites(),
                    new ShieldModel(context.entityModelSet().bakeLayer(ModelLayers.SHIELD)));
        }
    }
}
