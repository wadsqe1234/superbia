package com.superbia.client.model;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * 盔甲**表面特效**的载体模型：几何与原版盔甲逐像素一致，只负责"把哪些部件画出来"。
 *
 * <h2>为什么这里必须与原版几何**完全一致**（而不是"自己另定义一套"）</h2>
 * 这里的模型不是"替盔甲造型"，而是**贴在同一层表面上的特效**：深度测试是 {@code LEQUAL}，
 * 只有顶点位置与原版盔甲逐位相同时，特效片元才落在同一深度上、稳定盖在盔甲表面
 * （再配合 {@code VIEW_OFFSET_Z_LAYERING} 做视空间 Z 微缩，见
 * {@code SuperbiaRenderTypes#cosmicArmor}）。差 0.1 个膨胀量就会共面失败——
 * §14 里"只有头盔 + 护腿可见"就是这个原因：1.21.1 的盔甲模型把**腿**单独改成了
 * {@code deform.extend(-0.1F)}（{@code HumanoidArmorModel#createBodyLayer}），
 * 其余部件沿用统一膨胀量。
 *
 * <p>所以外层/内层分别直接烘焙原版的 {@code PLAYER_OUTER_ARMOR}（膨胀 1.0）与
 * {@code PLAYER_INNER_ARMOR}（膨胀 0.5，腿 0.4）——**用原版的层定义就等于拿到逐像素相同的几何**，
 * 手势/蹲伏/骑乘的姿态则由 {@code HumanoidArmorLayer} 同一条公共入口
 * （{@code HumanoidModel#copyPropertiesTo}）复制过来。</p>
 *
 * <p>相比之下 §15 那条"自建几何"路线追求的是"替盔甲重新造型"，目标不同：那条路要偏离原版几何，
 * 于是永远无法与盔甲共面。这里要的是"叠在盔甲上"，一致才是正确。</p>
 */
public class SuperbiaArmorModel extends HumanoidModel<AbstractClientPlayer> {
    private SuperbiaArmorModel(ModelPart root) {
        super(root);
    }

    /** 外层（头盔 / 胸甲 / 靴）：膨胀 1.0，腿 0.9。 */
    public static SuperbiaArmorModel outer(EntityModelSet models) {
        return new SuperbiaArmorModel(models.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
    }

    /** 内层（护腿）：膨胀 0.5，腿 0.4。 */
    public static SuperbiaArmorModel inner(EntityModelSet models) {
        return new SuperbiaArmorModel(models.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR));
    }

    /**
     * 只显示该槽位对应的部件，逻辑与 {@code HumanoidArmorLayer#setPartVisibility} 逐案一致：
     * 头盔 = 头 + 帽层、胸甲 = 躯干 + 双臂、护腿 = 躯干 + 双腿、靴 = 双腿。
     *
     * <p>必须每次重设（先全隐藏再开）：外层模型被头盔/胸甲/靴共用，残留的可见性会让
     * 头盔出现手臂的光。</p>
     */
    public void showOnly(EquipmentSlot slot) {
        this.setAllVisible(false);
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
