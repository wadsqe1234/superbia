package com.superbia.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.superbia.client.StarVeilLayer;
import com.superbia.client.SuperbiaRenderTypes;
import com.superbia.client.SuperbiaShaderUniforms;
import com.superbia.client.SuperbiaShaders;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第一人称手臂覆层：穿齐傲慢四件套时，在玩家第一人称手臂几何上用
 * {@link SuperbiaRenderTypes#COSMIC_ARMOR} 再提交一遍手臂+外层袖套。
 *
 * <h2>目标 26.1.2 重写（读 {@code minecraft-patched-26.1.2.130} 源与编译产物核对）</h2>
 * <ul>
 *   <li>旧线 {@code @Mixin(PlayerRenderer.class)} 的目标类在目标已不存在；第一人称手臂的归属改为
 *       {@code net.minecraft.client.renderer.entity.player.AvatarRenderer}，
 *       {@code PlayerModel} 也移到 {@code net.minecraft.client.model.player}（不再是泛型
 *       {@code PlayerModel<AbstractClientPlayer>}，而是 {@code HumanoidModel<AvatarRenderState>} 的子类）。
 *       立即式 {@code MultiBufferSource}/{@code VertexConsumer}/{@code ModelPart.render(poseStack, vc, ...)}
 *       与 {@code endBatch} 已被提取式 {@code SubmitNodeCollector} 取代。</li>
 *   <li><b>注入点</b>：目标 {@code AvatarRenderer} 有两个同名重载——
 *       {@code renderRightHand/renderLeftHand(PoseStack, SubmitNodeCollector, int, Identifier, boolean)V}
 *       是 NeoForge 标记 {@code @Deprecated} 的旧 5 参兼容重载，只把调用转给 6 参版本（补 {@code mc.player}）；
 *       真正的入口是带玩家的 6 参
 *       {@code renderRightHand/renderLeftHand(PoseStack, SubmitNodeCollector, int, Identifier, boolean, AbstractClientPlayer)V}。
 *       两者都以完整方法名+JVM 描述符书写，不会落到 5 参过时重载。{@code ItemInHandRenderer.renderPlayerArm}
 *       与 {@code renderMapHand} 都直接调用 6 参重载并传入本地玩家。</li>
 *   <li>6 参方法先经 NeoForge {@code ClientHooks.renderSpecificFirstPersonArm}(可被 RenderArmEvent 取消)
 *       再调用私有 {@code renderHand(poseStack, collector, lightCoords, skinTexture, ModelPart arm, boolean hasSleeve)}。
 *       {@code renderHand} 把手臂 {@code resetPose}、设为可见、设置左右袖套可见性与左右臂 zRot，然后
 *       {@code submitModelPart(arm, poseStack, RenderTypes.entityTranslucent(skinTexture), lightCoords, OverlayTexture.NO_OVERLAY, null)}。
 *       本 Mixin 在 6 参方法 {@code @At("TAIL")} 注入：此时 vanilla 已摆好模型姿态并把皮肤手臂提交进 collector，
 *       同一 PoseStack、同一 {@code lightCoords}、同一只手的 {@code ModelPart} 可直接再提交一份 COSMIC_ARMOR 版本。</li>
 *   <li><b>提交签名</b>：{@code OrderedSubmitNodeCollector.submitModelPart(ModelPart, PoseStack, RenderType, int lightCoords,
 *       int overlayCoords, @Nullable TextureAtlasSprite sprite,...)} 的 6 参便捷重载最终转到 11 参核心重载
 *       （tintedColor=-1 即白色、sheeted/hasFoil=false、crumblingOverlay=null、outlineColor=0），与 {@code renderHand}
 *       调用的是同一重载。overlay 固定 {@link OverlayTexture#NO_OVERLAY}，light 透传 {@code renderHandsWithItems}
 *       给的世界打包光照（{@code EntityRenderDispatcher.getPackedLightCoords}）。</li>
 *   <li><b>无需显式再交 sleeve</b>：{@code PlayerModel} 构造时把 {@code left_sleeve}/{@code right_sleeve} 挂为
 *       {@code leftArm}/{@code rightArm} 的子部件；{@code ModelPart.render} 在画完自身立方体后会递归渲染全部子部件。
 *       {@code renderHand} 又已把两个袖套的 {@code visible} 设为 {@code hasSleeve}。因此一次
 *       {@code submitModelPart(arm, ...)} 同时覆盖 base arm 与 outer sleeve（玩家关闭袖套时不画袖套，与皮肤手臂一致）；
 *       若再单独提交 sleeve 会在袖套可见时把外层几何画两遍。</li>
 * </ul>
 *
 * <h2>保留的旧判别（逐项）</h2>
 * <ul>
 *   <li>{@code SuperbiaShaders.COSMIC_ARMOR == null} 就绪门控形状保留；目标该字段是 {@code public static final RenderPipeline}，
 *       类初始化后恒非空，此门控实际恒通过，不再能像旧线那样在着色器未加载时屏蔽绘制。</li>
 *   <li>{@code Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON}：
 *       {@code ItemInHandRenderer.renderHandsWithItems} 本身只在第一人称且未隐藏 GUI、非旁观者时被调用，这里仍保留冗余门控。</li>
 *   <li>{@code StarVeilLayer.wearsFullSet(player)}（目标仍保留的 {@code public static boolean wearsFullSet(AbstractClientPlayer)}，
 *       按四槽 {@code ModItems.SUPERBIA_*} 判定）且 {@code !player.isInvisible()}。</li>
 *   <li>渲染类型固定 {@link SuperbiaRenderTypes#COSMIC_ARMOR}（旧名 {@code superbia_cosmic_armor_arm}）；
 *       右手取 {@code model.rightArm}、左手取 {@code model.leftArm}；模型经 {@code AvatarRenderer.getModel()} 取得（目标返回 {@code PlayerModel}）。</li>
 * </ul>
 *
 * <h2>着色器与绘制顺序（§211 起）</h2>
 * <ul>
 *   <li>真实 {@code cosmic_armor} 着色器（useMask=0 整片星空）已恢复：{@code SuperbiaRenderTypes.cosmicArmorVeil()}
 *       = {@code superbia_cosmic_armor_arm} RenderType；提交前把当前时间/相机 yaw,pitch/guiMode 写进该 RenderType 的
 *       UBO 切片（{@code SuperbiaShaderUniforms.set}），绘制时由 Mixin 链绑定。</li>
 *   <li>目标 {@code ItemInHandRenderer.renderHandsWithItems} 在两只手都提交完后才调用
 *       {@code FeatureRenderDispatcher.renderAllFeatures()}：先实心后半透明。vanilla 皮肤手臂（{@code entityTranslucent}）
 *       与本覆层（TRANSLUCENT 混合）都进入半透明 {@code ModelPartFeatureRenderer} 桶，
 *       但该桶按 {@code HashMap<RenderType, List<...>>} 的键遍历，不同 RenderType 之间的绘制先后不由提交顺序保证；
 *       同一 RenderType 内才保持提交顺序。旧线"先 endBatch 刷底再画覆层"的保证在目标不存在：若覆层先画、
 *       皮肤手臂后画，覆盖效果会被皮肤混合削弱；该排序与深度的实际像素观感尚待第一人称专项复核。</li>
 * </ul>
 */
@Mixin(AvatarRenderer.class)
public abstract class MixinArmRenderer {

    @Inject(
            method = "renderRightHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;ZLnet/minecraft/client/player/AbstractClientPlayer;)V",
            at = @At("TAIL"),
            require = 1)
    private void superbia$rightHandOverlay(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
                                           Identifier skinTexture, boolean hasSleeve, AbstractClientPlayer player,
                                           CallbackInfo ci) {
        draw(false, poseStack, submitNodeCollector, lightCoords, player);
    }

    @Inject(
            method = "renderLeftHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;ZLnet/minecraft/client/player/AbstractClientPlayer;)V",
            at = @At("TAIL"),
            require = 1)
    private void superbia$leftHandOverlay(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
                                          Identifier skinTexture, boolean hasSleeve, AbstractClientPlayer player,
                                          CallbackInfo ci) {
        draw(true, poseStack, submitNodeCollector, lightCoords, player);
    }

    private void draw(boolean left, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
                      AbstractClientPlayer player) {
        // 旧线着色器就绪门控：目标为 static final RenderPipeline，恒非 null。
        if (SuperbiaShaders.COSMIC_ARMOR == null) {
            return;
        }
        if (Minecraft.getInstance().options.getCameraType() != CameraType.FIRST_PERSON) {
            return;
        }
        if (!StarVeilLayer.wearsFullSet(player) || player.isInvisible()) {
            return;
        }
        // 目标 getModel() 声明在 LivingEntityRenderer，AvatarRenderer 固定 M = PlayerModel。
        PlayerModel model = ((AvatarRenderer<?>) (Object) this).getModel();
        if (model == null) {
            return;
        }
        // 与 vanilla renderHand 用同一只手的 ModelPart：姿态(zRot -0.1/0.1、resetPose、visible)已由 renderHand 设好。
        // 外层袖套是该手臂的子部件：ModelPart.render 递归子部件，袖套可见性已由 renderHand 设为 hasSleeve，
        // 所以这一次提交即同时覆盖 base arm 与 outer sleeve（不再单独提交 sleeve，避免可见时重复叠加）。
        ModelPart arm = left ? model.leftArm : model.rightArm;
        // 真实 cosmic_armor 着色器（useMask=0：皮肤 UV 不适用盔甲遮罩，整片出星空）。提交阶段写入该 RenderType 的 UBO 切片。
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
        // 自定义几何 + 显式 order=1：原版皮肤手臂（renderHand 的 submitModelPart）在 order=0 的部件集合里，
        // 本覆层放 order=1 保证永远画在皮肤之上（避免按 RenderType 哈希排序时被皮肤盖住）。
        submitNodeCollector.order(1).submitCustomGeometry(poseStack, veil, (pose, vertexConsumer) -> {
            PoseStack modelPose = new PoseStack();
            modelPose.last().set(pose);
            arm.render(modelPose, vertexConsumer, lightCoords, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        });
    }
}
