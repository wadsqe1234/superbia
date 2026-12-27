package com.superbia.client.model;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * 盔甲**表面特效**的载体模型：几何与原版盔甲逐像素一致，只负责"把哪些部件画出来"。
 *
 * <h2>目标 26.1.2 适配说明（旧线 {@code extends HumanoidModel<AbstractClientPlayer>}）</h2>
 * <ul>
 *   <li>目标 {@code HumanoidModel<T extends HumanoidRenderState>} 的泛型参数是**渲染状态**而非实体；
 *       玩家的模型/状态现在是 {@code PlayerModel extends HumanoidModel<AvatarRenderState>}，
 *       所以这里同样固定为 {@link AvatarRenderState}。姿态不再由图层
 *       {@code copyPropertiesTo(model)} 推过去，而是由目标 {@code ModelFeatureRenderer} 在真正绘制前对提交的模型
 *       调用 {@code setupAnim(state)}（与 {@code HumanoidModel} 同一套公式），等价于旧线"复制玩家模型全部部件"的公共入口。</li>
 *   <li>旧 {@code ModelLayers.PLAYER_OUTER_ARMOR / PLAYER_INNER_ARMOR} 两个整身层常量已不存在；目标把玩家盔甲拆成
 *       {@code ModelLayers.PLAYER_ARMOR}（{@code ArmorModelSet<ModelLayerLocation>}：helmet / chestplate / leggings / boots），
 *       由 {@code LayerDefinitions} 用 {@code PlayerModel.createArmorMeshSet(INNER 0.5, OUTER 1.0)} 烘焙：
 *       头盔/胸甲/靴用外层膨胀 1.0，腿部再 {@code extend(-0.1F)} 得 0.9；护腿用内层 0.5、腿部 0.4。
 *       原版 {@code HumanoidArmorLayer}/{@code AvatarRenderer} 画盔甲用的就是这四份逐槽网格。</li>
 *   <li>因此 {@link #forSlot(EntityModelSet, EquipmentSlot)} 直接 {@code bakeLayer(ModelLayers.PLAYER_ARMOR.get(slot))}
 *       取得与原版盔甲同一份烘焙结果（每槽模型只含该槽的立方体）；旧线"一份 outer 模型被头/胸/靴共用、每次先
 *       {@code setAllVisible(false)} 再按槽打开"的做法在目标延迟提交下会让共用实例互相踩可见性，
 *       所以图层改为**每槽一个绑定模型实例**，并在 {@link #setupAnim(AvatarRenderState)} 里每次重设可见性。</li>
 *   <li>{@link #outer(EntityModelSet)} / {@link #inner(EntityModelSet)} 公开入口保留：返回与旧线同语义的
 *       "整身外/内层"模型（所有部件默认可见，可用 {@link #showOnly(EquipmentSlot)} 选择）。目标没有整身盔甲层，
 *       故用原版公开工厂 {@link HumanoidModel#createMesh(CubeDeformation, float)} + {@link LayerDefinitions} 的
 *       外/内膨胀量重建：只有腿与 {@code HumanoidModel#createArmorMeshSet} 的私有基础网格一样改用
 *       {@code deformation.extend(-0.1F)}。{@code models} 参数为兼容旧调用签名保留（这两条整身路径不读取模型集）。</li>
 *   <li>目标移除了 {@code setAllVisible(boolean)}；{@link #showOnly(EquipmentSlot)} 改为显式逐个清掉七个部件
 *       （root 本身保持可见，否则 {@code ModelPart.render} 会整棵跳过）。映射逐案与旧线/原版盔甲层一致。</li>
 * </ul>
 *
 * <p>着色器仍决定"哪些像素格出星点"（遮罩 alpha 门控）；目标回退版的 {@code SuperbiaRenderTypes.cosmicArmor}
 * 只是静态贴图近似，本类不改变几何、只保证与原版盔甲同顶点。</p>
 */
public class SuperbiaArmorModel extends HumanoidModel<AvatarRenderState> {
    /**
     * {@code null} = 未绑定槽位的整身模型（{@link #outer}/{@link #inner}），可见性由调用方的 {@link #showOnly} 决定；
     * 非空 = {@link #forSlot} 的逐槽模型，每次 {@link #setupAnim} 都强制只显示该槽部件。
     */
    private final EquipmentSlot onlySlot;

    private SuperbiaArmorModel(ModelPart root, EquipmentSlot onlySlot) {
        super(root);
        this.onlySlot = onlySlot;
        if (onlySlot != null) {
            this.showOnly(onlySlot);
        }
    }

    /**
     * 整身盔甲网格：与目标 {@code HumanoidModel#createBaseArmorMesh} 相同的原版基础人形 + 腿额外收 0.1。
     * 纹理图集 64×32（与目标 {@code LayerDefinitions.createRoots()} 里的 playerArmor 一致）。
     */
    private static ModelPart bakeFullArmor(CubeDeformation deformation) {
        MeshDefinition mesh = HumanoidModel.createMesh(deformation, 0.0F);
        PartDefinition root = mesh.getRoot();
        CubeDeformation legDeformation = deformation.extend(-0.1F);
        root.addOrReplaceChild("right_leg",
                CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, legDeformation),
                PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg",
                CubeListBuilder.create().texOffs(0, 16).mirror().addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, legDeformation),
                PartPose.offset(1.9F, 12.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 32).bakeRoot();
    }

    /** 外层（头盔 / 胸甲 / 靴）：膨胀 1.0，腿 0.9；默认全部件可见，可再用 {@link #showOnly(EquipmentSlot)} 筛选。 */
    public static SuperbiaArmorModel outer(EntityModelSet models) {
        return new SuperbiaArmorModel(bakeFullArmor(LayerDefinitions.OUTER_ARMOR_DEFORMATION), null);
    }

    /** 内层（护腿）：膨胀 0.5，腿 0.4；默认全部件可见，可再用 {@link #showOnly(EquipmentSlot)} 筛选。 */
    public static SuperbiaArmorModel inner(EntityModelSet models) {
        return new SuperbiaArmorModel(bakeFullArmor(LayerDefinitions.INNER_ARMOR_DEFORMATION), null);
    }

    /**
     * 目标新增的逐槽入口：直接烘焙原版玩家盔甲层 {@code ModelLayers.PLAYER_ARMOR.get(slot)}，
     * 得到与目标原版 {@code HumanoidArmorLayer} 画盔甲所用完全相同的几何；该模型固定只显示 {@code slot} 对应部件。
     */
    public static SuperbiaArmorModel forSlot(EntityModelSet models, EquipmentSlot slot) {
        return new SuperbiaArmorModel(models.bakeLayer(ModelLayers.PLAYER_ARMOR.get(slot)), slot);
    }

    /**
     * 目标在真正绘制每个已提交模型前调用（{@code ModelFeatureRenderer#renderModel}）。
     * 先按渲染状态重算人形姿态（与玩家主模型同一公式），再为逐槽实例重新套用可见性，
     * 这样即使实例被多次/跨帧提交也不会残留上一次的部件开关。
     */
    @Override
    public void setupAnim(AvatarRenderState state) {
        super.setupAnim(state);
        if (this.onlySlot != null) {
            this.showOnly(this.onlySlot);
        }
    }

    /**
     * 只显示该槽位对应的部件，逻辑与旧线及原版盔甲层的分槽规则逐案一致：
     * 头盔 = 头 + 帽层、胸甲 = 躯干 + 双臂、护腿 = 躯干 + 双腿、靴 = 双腿；其它槽位全部隐藏。
     *
     * <p>必须每次重设（先全隐藏再开）：外层模型若被多个槽位共用，残留的可见性会让头盔出现手臂的光。
     * 目标已移除 {@code setAllVisible}，这里显式清掉 {@code HumanoidModel} 暴露的七个部件（不碰 root 自身）。</p>
     */
    public void showOnly(EquipmentSlot slot) {
        this.head.visible = false;
        this.hat.visible = false;
        this.body.visible = false;
        this.rightArm.visible = false;
        this.leftArm.visible = false;
        this.rightLeg.visible = false;
        this.leftLeg.visible = false;
        switch (slot) {
            case HEAD -> {
                this.head.visible = true;
                this.hat.visible = true;
            }
            case CHEST -> {
                this.body.visible = true;
                this.rightArm.visible = true;
                this.leftArm.visible = true;
            }
            case LEGS -> {
                this.body.visible = true;
                this.rightLeg.visible = true;
                this.leftLeg.visible = true;
            }
            case FEET -> {
                this.rightLeg.visible = true;
                this.leftLeg.visible = true;
            }
            default -> {
            }
        }
    }
}
