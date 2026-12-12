package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.ModItems;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * 全套傲慢盔甲时的**星空覆层**。
 *
 * <p>做法：把玩家模型（{@code PlayerModel}）用一张按**皮肤 UV 布局**铺满星空的贴图再画一遍。
 * 因为是同一个模型、同一套骨骼，星空会**完全跟随玩家动作**（走路、挥手、潜行都跟着变形），
 * 相当于"量身定做的护盾"。</p>
 *
 * <p>星点贴图是**逐帧切图**（实体贴图不支持 mcmeta 动画）：128 帧由同一张底图按整数 texel
 * 对角平移生成，逐帧只位移 (2,2)，且 {@code 128 × 2 = 256} 正好走满整幅纹理，
 * 因此循环首尾无缝、运动方向始终一致，看起来是"持续下滑"而不是往复或逐帧闪烁。
 * 用 {@code entityTranslucentEmissive} 让星点在黑暗中也发亮。</p>
 */
public class StarVeilLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** 逐帧贴图数量。实体贴图不支持 mcmeta 动画，只能按时间切图。 */
    private static final int FRAMES = 128;
    /** 每帧毫秒（128 帧 x 100ms = 10 fps，一个完整循环 12.8 秒）。 */
    private static final long FRAME_MS = 100L;
    /** 预加载的贴图路径，避免每帧字符串拼接。 */
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[FRAMES];

    static {
        for (int i = 0; i < FRAMES; i++) {
            TEXTURES[i] = ResourceLocation.fromNamespaceAndPath("superbia",
                    String.format("textures/models/armor/superbia_stars_%02d.png", i));
        }
    }

    public StarVeilLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    /** 当前帧的贴图（第一人称手臂的 mixin 也会用到）。 */
    public static ResourceLocation currentTexture() {
        int frame = (int) ((net.minecraft.Util.getMillis() / FRAME_MS) % FRAMES);
        return TEXTURES[frame];
    }

    /** 是否穿齐四件套。 */
    public static boolean wearsFullSet(AbstractClientPlayer player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.SUPERBIA_HELMET.get())
                && player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.SUPERBIA_CHESTPLATE.get())
                && player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.SUPERBIA_LEGGINGS.get())
                && player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.SUPERBIA_BOOTS.get());
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!wearsFullSet(player) || player.isInvisible()) {
            return;
        }
        int frame = (int) ((net.minecraft.Util.getMillis() / FRAME_MS) % FRAMES);
        VertexConsumer consumer = buffers.getBuffer(
                RenderType.entityTranslucentEmissive(TEXTURES[frame]));
        this.getParentModel().renderToBuffer(poseStack, consumer, packedLight,
                OverlayTexture.NO_OVERLAY, 0xB0FFFFFF);   // 整体偏淡：alpha 0xB0 让黑纱更透
    }
}
