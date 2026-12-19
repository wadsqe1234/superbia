package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ShieldModel;
import net.minecraft.client.model.TridentModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 人造暗物质三叉戟 / 护盾的 3D 物品渲染器。
 *
 * <p>不再委托原版（原版固定使用青绿色 trident / 橡木盾贴图），而是复用原版
 * {@link TridentModel} / {@link ShieldModel} 的几何，换成模组自绘的暗紫色贴图：
 * 护盾的盘面、背板与把手使用 {@code textures/entity/artificial_dark_matter_shield.png}。</p>
 *
 * <p>三叉戟：手持/投掷姿态走这里的 3D 渲染（贴图 {@code textures/entity/artificial_dark_matter_trident.png}）；
 * GUI / 地面 / 物品展示框仍保持原版三叉戟的“平面 2D 图标”呈现方式，由 {@code MixinItemRenderer}
 * 用 {@link #DM_TRIDENT_FLAT_MODEL}（自绘暗紫 16×16 图标）渲染。投掷出去的实体仍是原版外观。</p>
 */
public final class DarkMatterVanillaRenderer extends BlockEntityWithoutLevelRenderer {
    /** 3D 三叉戟模型贴图（32×32，与 TridentModel 的 UV 对应）。 */
    public static final ResourceLocation DM_TRIDENT_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/artificial_dark_matter_trident.png");
    /** 3D 护盾模型贴图（64×64，与 ShieldModel 的面板/把手 UV 对应）。 */
    public static final ResourceLocation DM_SHIELD_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/artificial_dark_matter_shield.png");
    /**
     * 三叉戟的 2D 平面图标模型（item/generated，用自绘暗紫贴图），仅用于 GUI / 地面 / 物品展示框；
     * 在 {@code SuperbiaClient.registerAdditionalModels} 里通过 ModelEvent.RegisterAdditional 额外烘焙。
     */
    public static final ModelResourceLocation DM_TRIDENT_FLAT_MODEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "item/artificial_dark_matter_trident_flat"));

    private static DarkMatterVanillaRenderer instance;

    private final TridentModel dmTridentModel;
    private final ShieldModel dmShieldModel;

    private DarkMatterVanillaRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        EntityModelSet models = Minecraft.getInstance().getEntityModels();
        this.dmTridentModel = new TridentModel(models.bakeLayer(ModelLayers.TRIDENT));
        this.dmShieldModel = new ShieldModel(models.bakeLayer(ModelLayers.SHIELD));
        // 父类需要一次资源重载来初始化它自己的模型（其它原版 BEWLR 物品的委托路径仍会用到）
        this.onResourceManagerReload(Minecraft.getInstance().getResourceManager());
    }

    public static DarkMatterVanillaRenderer getInstance() {
        if (instance == null) {
            instance = new DarkMatterVanillaRenderer();
        }
        return instance;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack,
                             MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        if (stack.is(ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get())) {
            // 与 BlockEntityWithoutLevelRenderer 中三叉戟分支相同的姿态
            poseStack.pushPose();
            poseStack.scale(1.0F, -1.0F, -1.0F);
            VertexConsumer vc = ItemRenderer.getFoilBufferDirect(bufferSource,
                    this.dmTridentModel.renderType(DM_TRIDENT_TEXTURE), false, stack.hasFoil());
            this.dmTridentModel.renderToBuffer(poseStack, vc, packedLight, packedOverlay);
            poseStack.popPose();
        } else if (stack.is(ModItems.ARTIFICIAL_DARK_MATTER_SHIELD.get())) {
            // 与 BlockEntityWithoutLevelRenderer 中盾牌分支相同的姿态（仅无图案自绘盘面）
            poseStack.pushPose();
            poseStack.scale(1.0F, -1.0F, -1.0F);
            VertexConsumer vc = ItemRenderer.getFoilBufferDirect(bufferSource,
                    this.dmShieldModel.renderType(DM_SHIELD_TEXTURE), true, stack.hasFoil());
            this.dmShieldModel.handle().render(poseStack, vc, packedLight, packedOverlay);
            this.dmShieldModel.plate().render(poseStack, vc, packedLight, packedOverlay);
            poseStack.popPose();
        } else {
            super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
        }
    }
}
