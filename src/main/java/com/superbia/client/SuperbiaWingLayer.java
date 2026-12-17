package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.ModAttachments;
import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 胸甲飞行背饰（星月厚弧）：两侧各一片的厚新月弧（深海军蓝底 + 星空）+ 加色脉冲亮边。
 * 只在穿戴 Superbia 胸甲且处于飞行状态（非鞘翅滑翔）时渲染。
 */
public class SuperbiaWingLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation WING_MASK = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/models/armor/superbia_wings_mask.png");
    private static final ResourceLocation WING_GLOW = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/models/armor/superbia_wings_glow.png");

    private static final ModelPart MODEL = buildModel();
    private static final ModelPart WING_ROOT = MODEL.getChild("wing_root");

    private static final RenderType BASE_TYPE = SuperbiaRenderTypes.wingBase(WING_MASK);
    private static final RenderType COSMIC_TYPE = SuperbiaRenderTypes.cosmicArmor(WING_MASK);
    private static final RenderType GLOW_TYPE = SuperbiaRenderTypes.wingGlow(WING_GLOW);

    /** 淡入/淡出各持续 20 tick。 */
    private static final float FADE_TICKS = 20.0F;

    private final Map<UUID, WingFade> fades = new HashMap<>();

    private static final class WingFade {
        float fade;
        float lastAge;
    }

    public SuperbiaWingLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    private static ModelPart buildModel() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition wingRoot = root.addOrReplaceChild("wing_root", CubeListBuilder.create(), PartPose.ZERO);
        // 两片改为与玩家背面平行（Y 旋转 ±72° → ±90°），z 由 6 收到 3（贴近背部），
        // 根部 x 偏移改为 ∓1.0，使两片之间的间隔比上一版再收窄一点
        wingRoot.addOrReplaceChild("left_wing",
                CubeListBuilder.create().texOffs(0, 0).addBox(0.0F, -11.6F, 0.0F, 0.0F, 32.0F, 32.0F),
                PartPose.offsetAndRotation(-1.0F, 0.0F, 3.0F, 0.0F, (float) (Math.PI / 2.0), 0.0F));
        wingRoot.addOrReplaceChild("right_wing",
                CubeListBuilder.create().texOffs(0, 0).mirror().addBox(0.0F, -11.6F, 0.0F, 0.0F, 32.0F, 32.0F),
                PartPose.offsetAndRotation(1.0F, 0.0F, 3.0F, 0.0F, (float) (-Math.PI / 2.0), 0.0F));
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (SuperbiaShaders.COSMIC_ARMOR == null || SuperbiaShaders.WING == null) {
            return;
        }
        UUID id = player.getUUID();
        if (player.isInvisible()) {
            this.fades.remove(id);
            return;
        }
        boolean target = player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.SUPERBIA_CHESTPLATE.get())
                && (player.isLocalPlayer()
                ? player.getAbilities().flying
                : player.getData(ModAttachments.CHEST_FLYING));

        WingFade state = this.fades.get(id);
        if (state == null) {
            state = new WingFade();
            state.lastAge = ageInTicks;
            this.fades.put(id, state);
        }
        float delta = ageInTicks - state.lastAge;
        state.lastAge = ageInTicks;
        if (delta < 0.0F || delta > 5.0F) {
            delta = 0.0F;
        }
        float step = delta / FADE_TICKS;
        state.fade = target
                ? Math.min(1.0F, state.fade + step)
                : Math.max(0.0F, state.fade - step);
        float fade = state.fade;
        if (fade <= 0.0F) {
            if (!target) {
                this.fades.remove(id);
            }
            return;
        }
        WING_ROOT.copyFrom(this.getParentModel().body);

        MultiBufferSource.BufferSource bufferSource =
                buffers instanceof MultiBufferSource.BufferSource bs ? bs : null;
        if (bufferSource != null) {
            bufferSource.endBatch();
        }

        // 顶点 alpha = 像素溶解进度（0..1），由着色器按贴图像素格阈值决定显隐
        int fadeAlpha = Math.min(255, (int) (fade * 255.0F));
        VertexConsumer base = buffers.getBuffer(BASE_TYPE);
        // 底色改为项目深海军蓝（原 0xFF000000 纯黑），使整片更偏向主题色
        WING_ROOT.render(poseStack, base, packedLight, OverlayTexture.NO_OVERLAY,
                (fadeAlpha << 24) | 0x28304C);
        if (bufferSource != null) {
            bufferSource.endBatch(BASE_TYPE);
        }

        VertexConsumer cosmic = buffers.getBuffer(COSMIC_TYPE);
        WING_ROOT.render(poseStack, cosmic, packedLight, OverlayTexture.NO_OVERLAY,
                (fadeAlpha << 24) | 0xFFFFFF);
        if (bufferSource != null) {
            bufferSource.endBatch(COSMIC_TYPE);
        }

        float pulse = (float) (Math.sin(ageInTicks / 8.0) * 0.5 + 0.5);
        float p2 = pulse * pulse;
        float p6 = p2 * p2 * p2;
        // glow 整体提亮：常亮底 0.25 + 脉冲峰值 0.75（原为 p6*0.5，大部分时间几乎不可见）
        float glowStrength = 0.25F + 0.75F * p6;
        int glowGray = Math.min(255, (int) (glowStrength * 255.0F));
        // 顶点 alpha 只用于像素溶解；亮度放进 RGB（加色混合）
        int glowColor = (fadeAlpha << 24) | (glowGray << 16) | (glowGray << 8) | glowGray;
        VertexConsumer glow = buffers.getBuffer(GLOW_TYPE);
        WING_ROOT.render(poseStack, glow, packedLight, OverlayTexture.NO_OVERLAY, glowColor);
        if (bufferSource != null) {
            bufferSource.endBatch(GLOW_TYPE);
        }
    }
}
