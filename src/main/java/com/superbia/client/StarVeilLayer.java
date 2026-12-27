package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.superbia.ModItems;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * 全套傲慢盔甲时的**皮肤罩层**（贴身体的那一层星空）。
 *
 * <p>做法：把玩家模型（{@code PlayerModel}）用我们的 {@code cosmic_armor} 着色器再画一遍——
 * 程序化星空按视线方向采样，因此不需要任何逐帧贴图。
 * 因为是同一个模型、同一套骨骼，星空会**完全跟随玩家动作**（走路、挥手、潜行都跟着变形）。</p>
 *
 * <p>这里只画"皮肤层"；**盔甲表面**的星空是另一层：
 * {@link SuperbiaArmorLayer}（共面叠加，见 cosmic-shell-status §16）。
 * 两者用的是同一个着色器。</p>
 *
 * <h2>目标 26.1.2 重写（提取式状态 + 延迟提交）</h2>
 * <ul>
 *   <li>旧 {@code RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>} + 立即式
 *       {@code render(PoseStack, MultiBufferSource, ...)} 已不存在。目标玩家渲染器是
 *       {@code AvatarRenderer<...> extends LivingEntityRenderer<..., AvatarRenderState, PlayerModel>}，
 *       所以本层固定为 {@code RenderLayer<AvatarRenderState, PlayerModel>}，重写唯一抽象方法
 *       {@code submit(PoseStack, SubmitNodeCollector, int lightCoords, AvatarRenderState state, float yRot, float xRot)}。</li>
 *   <li>旧 {@code parent.renderToBuffer(poseStack, buffers.getBuffer(COSMIC_ARMOR), packedLight, NO_OVERLAY, 0xFFFFFFFF)}
 *       + {@code endBatch} 改为一次 {@code submitNodeCollector.submitModel(parentModel, state, poseStack,
 *       SuperbiaRenderTypes.COSMIC_ARMOR, lightCoords, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, null, 0, null)}：
 *       目标在帧装配时由 {@code ModelFeatureRenderer} 调用父模型 {@code setupAnim(state)} 后再
 *       {@code renderToBuffer}，提交时捕获的 poseStack 位姿（玩家根变换/缩放/翻转）与旧线完全同源。</li>
 *   <li>旧门控 {@code SuperbiaShaders.COSMIC_ARMOR == null} 保留为就绪检查：目标字段在客户端启动期
 *       {@code RegisterRenderPipelinesEvent} 才赋值，未注册前为 {@code null} 时会提前返回（不画而不是崩）。</li>
 *   <li>全四件 + 非隐形门控保留：新增按 {@link HumanoidRenderState} 装备栈判断的重载供目标状态路径使用；
 *       旧的 {@link #wearsFullSet(AbstractClientPlayer)} 原样保留（未来第一人称 Mixin 手臂仍可调用）。</li>
 *   <li>旧"先 endBatch 刷出原版盔甲，保证罩层画在其后"的保证在目标由渲染类型分桶承担：{@code COSMIC_ARMOR} 是
 *       TSRC_ALPHA/1-SRC_ALPHA 带混合的模型提交 → 目标半透明模型批次；原版皮肤/盔甲先于它绘制。</li>
 * </ul>
 *
 * <p><b>真实着色器已恢复</b>：{@link SuperbiaRenderTypes#cosmicArmorVeil()} 使用目标 26 管线化的
 * {@code cosmic_armor} 着色器（useMask=0 整片程序化星空：26 层立方体面采样 + 时间漂移 + 相机 yaw/pitch 旋转）；
 * 每次提交前经 {@link SuperbiaShaderUniforms#set} 把 time/yaw/pitch/opacity/guiMode 写进该 RenderType 的 UBO 切片。</p>
 */
public class StarVeilLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public StarVeilLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    /** 是否穿齐四件套（皮肤罩层与盔甲表面层共用这个门控；旧实体入口，保留给第一人称手臂等直接持有玩家的调用方）。 */
    public static boolean wearsFullSet(AbstractClientPlayer player) {
        return player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(ModItems.SUPERBIA_HELMET.get())
                && player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(ModItems.SUPERBIA_CHESTPLATE.get())
                && player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).is(ModItems.SUPERBIA_LEGGINGS.get())
                && player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).is(ModItems.SUPERBIA_BOOTS.get());
    }

    /**
     * 目标状态路径的全套判断：读取目标提取到渲染状态里的四件装备副本。
     * {@code HumanoidMobRenderer.extractHumanoidRenderState} 只在物品带可渲染的 {@code Equippable}（assetId 存在且槽位匹配）
     * 时才写入副本；傲慢四件在注册时都带 assetId，因此穿戴时与旧 {@code player.getItemBySlot(...).is(...)} 等价。
     */
    public static boolean wearsFullSet(HumanoidRenderState state) {
        return state.headEquipment.is(ModItems.SUPERBIA_HELMET.get())
                && state.chestEquipment.is(ModItems.SUPERBIA_CHESTPLATE.get())
                && state.legsEquipment.is(ModItems.SUPERBIA_LEGGINGS.get())
                && state.feetEquipment.is(ModItems.SUPERBIA_BOOTS.get());
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
                       AvatarRenderState state, float yRot, float xRot) {
        // 管线未注册（客户端启动期 RegisterRenderPipelinesEvent 之前）时直接不画。
        if (SuperbiaShaders.COSMIC_ARMOR == null) {
            return;
        }
        if (!wearsFullSet(state) || state.isInvisible) {
            return;
        }
        // 真实 cosmic_armor 着色器（useMask=0 整片星空）：提交阶段写入该 RenderType 的 UBO 切片，
        // 批次真正 draw 时由 SuperbiaShaderUniforms.bindIfSuperbia 绑定到管线的 SuperbiaParams 块。
        RenderType veil = SuperbiaRenderTypes.cosmicArmorVeil();
        SuperbiaShaderUniforms.set(
                veil,
                SuperbiaShaderUniforms.Effect.COSMIC_ARMOR,
                SuperbiaShaderUniforms.wallTimeSeconds(),
                SuperbiaShaderUniforms.cameraYaw(),
                SuperbiaShaderUniforms.cameraPitch(),
                1.0F,
                SuperbiaShaderUniforms.guiMode(),
                0.0F,
                0.0F,
                null,
                null);
        // 用自定义几何 + 显式 order=1 提交父模型（同一个 PlayerModel 实例，setupAnim(state) 已由渲染器在图层前调用）：
        // 皮肤本体（entityTranslucent）在 order=0 的模型部件集合里，order=1 的集合整体后绘且其自定义几何缓冲后写入
        // bufferSource，保证星海罩层永远画在皮肤之上（按 RenderType 哈希排序的 submitModel 不保证先后）。
        submitNodeCollector.order(1).submitCustomGeometry(poseStack, veil, (pose, vertexConsumer) -> {
            PoseStack modelPose = new PoseStack();
            modelPose.last().set(pose);
            this.getParentModel().renderToBuffer(modelPose, vertexConsumer, lightCoords, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        });
    }
}
