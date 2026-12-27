package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.superbia.client.model.SuperbiaArmorModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * 傲慢盔甲**表面**的星空特效层：着色器产生的星空叠在盔甲材质之上，**盔甲贴图本身不动**。
 *
 * <h2>三条硬约束（缺一个就是之前的失败现象）</h2>
 * <ol>
 *   <li><b>几何与盔甲逐像素一致</b> —— 见 {@link SuperbiaArmorModel}（外层 1.0 / 内层 0.5，腿部 {@code extend(-0.1F)}）；</li>
 *   <li><b>渲染状态</b> —— {@code LEQUAL} + {@code VIEW_OFFSET_Z_LAYERING} + 不写深度，
 *       见 {@link SuperbiaRenderTypes#cosmicArmor(Identifier)}（目标回退版保持同样状态，但着色器是原版核心静态近似）；</li>
 *   <li><b>绘制顺序</b> —— 先 {@code endBatch()} 把前面的批次（含原版盔甲层）刷出去，
 *       否则盔甲可能晚于特效绘制、用不透明像素把特效盖掉（与 {@link StarVeilLayer} 对皮肤罩层的手法相同）。</li>
 * </ol>
 *
 * <h2>目标 26.1.2 重写：提取式状态 + 延迟提交</h2>
 * <ul>
 *   <li>旧基类 {@code RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>} 的 {@code render(PoseStack,
 *       MultiBufferSource, int, AbstractClientPlayer, ...)} 已不存在。目标基类是
 *       {@code RenderLayer<S extends EntityRenderState, M extends EntityModel<? super S>>}，唯一抽象方法是
 *       {@code submit(PoseStack, SubmitNodeCollector, int lightCoords, S state, float yRot, float xRot)}；
 *       玩家渲染器是 {@code AvatarRenderer<...> extends LivingEntityRenderer<..., AvatarRenderState, PlayerModel>}，
 *       所以本层固定为 {@code RenderLayer<AvatarRenderState, PlayerModel>}，目标没有 {@code PlayerRenderState}/{@code PlayerRenderer}。</li>
 *   <li>旧 {@code AbstractClientPlayer player} 参数换成 {@link AvatarRenderState}：全套判断改读
 *       {@code state.headEquipment / chestEquipment / legsEquipment / feetEquipment}（{@code HumanoidMobRenderer}
 *       在提取时把可渲染的装备 {@code copy()} 进状态；傲慢四件都有带 assetId 的 {@code Equippable} 组件，因此必在其中），
 *       隐形条件改读 {@code state.isInvisible}。</li>
 *   <li>旧立即式 {@code buffers.getBuffer(...)} + {@code model.renderToBuffer(...)} + {@code endBatch()} 全部移除：
 *       改为对每个槽位调用 {@code submitNodeCollector.submitModel(model, state, poseStack, renderType, lightCoords,
 *       OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, null, 0, null)}。真正的顶点生成/绘制在目标帧装配阶段由
 *       {@code ModelFeatureRenderer} 完成：它先调用模型的 {@code setupAnim(state)} 再 {@code renderToBuffer}，
 *       并自动按 {@link net.minecraft.client.renderer.rendertype.RenderType} 分桶、对带混合的类型走半透明批次。</li>
 *   <li>姿态：不再显式 {@code copyPropertiesTo}；{@link SuperbiaArmorModel#setupAnim(AvatarRenderState)} 用同一份
 *       {@link AvatarRenderState} 重算人形姿态，等价于旧线"复制玩家模型全部部件"。</li>
 *   <li>每槽一个由 {@link SuperbiaArmorModel#forSlot(EntityModelSet, EquipmentSlot)} 烘焙的原版盔甲层实例；
 *       旧线外/内模型字段语义保留在 {@link SuperbiaArmorModel#outer}/{@link SuperbiaArmorModel#inner}，
 *       但延迟提交期间同一实例不能先后套不同可见性，所以图层不复用单个 outer 模型。</li>
 *   <li>旧 {@code SuperbiaShaders.COSMIC_ARMOR == null} 就绪门控保留源码形状：目标字段是 {@code public static final
 *       RenderPipeline}，永远非空，因此该门控现在恒为"已就绪"，不再屏蔽绘制；旧自定义 GLSL 效果没有等价恢复，
 *       回退版只是把传入的遮罩图按模型 UV 静态采样（重大视觉降级，见 {@link SuperbiaRenderTypes}）。</li>
 *   <li>旧"先 endBatch 再画、画完再 endBatch"的顺序保证在目标由渲染类型分桶取代：{@code cosmicArmor(...)} 的
 *       TSRC_ALPHA/1-SRC_ALPHA 带混合 → 进入半透明模型批次；原版盔甲走不透明/镂空批次，先于特效绘制。
 *       本层四个提交同处一个位姿原点，稳定排序保持 胸→腿→靴→头 的插入顺序。</li>
 * </ul>
 *
 * <h2>哪些像素格出星点：由遮罩图决定（旧线行为，目标回退版无法复原）</h2>
 * 旧线绑定给着色器 {@code Sampler0} 的不是盔甲贴图，而是**像素格遮罩**
 * （{@link SuperbiaRenderTypes#STAR_CELLS_OUTER} / {@link SuperbiaRenderTypes#STAR_CELLS_INNER}）。
 * 旧 {@code useMask=2} 分支直接采样它的 alpha：遮罩里有的像素才发光，其余 discard。
 * 遮罩与盔甲同一个 64×32 UV 布局。目标回退版没有遮罩 alpha 门控/星点/时间漂移，只是把遮罩图静态半透明叠上去；
 * 这里保留旧线的纹理/mask 选择逻辑（含 GUI 别名遮罩），以便将来换回真正的目标 26 着色器时无需再改本层。
 */
public class SuperbiaArmorLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    /** 渲染顺序与原版盔甲层一致（胸 → 腿 → 靴 → 头）。 */
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HEAD
    };

    /** 外层（头盔 / 胸甲 / 靴）逐槽绑定模型：直接烘焙原版 {@code PLAYER_ARMOR} 对应槽位。 */
    private final SuperbiaArmorModel headModel;
    private final SuperbiaArmorModel chestModel;
    private final SuperbiaArmorModel feetModel;
    /** 内层（护腿）：原版 {@code PLAYER_ARMOR.leggings()}（内膨胀 0.5，腿 0.4）。 */
    private final SuperbiaArmorModel legsModel;

    public SuperbiaArmorLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent,
                              EntityModelSet models) {
        super(parent);
        this.headModel = SuperbiaArmorModel.forSlot(models, EquipmentSlot.HEAD);
        this.chestModel = SuperbiaArmorModel.forSlot(models, EquipmentSlot.CHEST);
        this.legsModel = SuperbiaArmorModel.forSlot(models, EquipmentSlot.LEGS);
        this.feetModel = SuperbiaArmorModel.forSlot(models, EquipmentSlot.FEET);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
                       AvatarRenderState state, float yRot, float xRot) {
        // 管线未注册（客户端启动期 RegisterRenderPipelinesEvent 之前）时直接不画，让"没效果"退化成"没有星空"而不是崩游戏。
        if (SuperbiaShaders.COSMIC_ARMOR == null) {
            return;
        }
        if (!StarVeilLayer.wearsFullSet(state) || state.isInvisible) {
            return;
        }

        // 物品栏等 GUI 用单独的遮罩（旧线默认与世界上相同，SuperbiaRenderTypes 里 GUI 只是别名）。
        // 旧线在渲染时读投影类型；目标提交发生在帧装配阶段，仍在制表/绘制期间调用，按当前投影类型现算。
        boolean inGui = SuperbiaRenderTypes.isOrthographic();
        float time = SuperbiaShaderUniforms.wallTimeSeconds();
        float yaw = SuperbiaShaderUniforms.cameraYaw();
        float pitch = SuperbiaShaderUniforms.cameraPitch();

        for (EquipmentSlot slot : ARMOR_SLOTS) {
            boolean inner = slot == EquipmentSlot.LEGS;
            SuperbiaArmorModel model = switch (slot) {
                case HEAD -> this.headModel;
                case CHEST -> this.chestModel;
                case LEGS -> this.legsModel;
                case FEET -> this.feetModel;
                default -> throw new IllegalStateException("Not an armor slot: " + slot);
            };

            Identifier cells = inGui
                    ? (inner ? SuperbiaRenderTypes.STAR_CELLS_GUI_INNER : SuperbiaRenderTypes.STAR_CELLS_GUI_OUTER)
                    : (inner ? SuperbiaRenderTypes.STAR_CELLS_INNER : SuperbiaRenderTypes.STAR_CELLS_OUTER);
            // 真实 cosmic_armor 着色器（useMask=2：只有绑定贴图 alpha 不为 0 的像素格出星点）。
            // 逐 RenderType 写入 UBO 切片：time/yaw/pitch 与旧 OutputStateShard 同源，opacity=1，guiMode 按投影类型。
            RenderType renderType = SuperbiaRenderTypes.cosmicArmor(cells);
            SuperbiaShaderUniforms.set(
                    renderType,
                    SuperbiaShaderUniforms.Effect.COSMIC_ARMOR,
                    time,
                    yaw,
                    pitch,
                    1.0F,
                    inGui ? 1.0F : 0.0F,
                    2.0F,
                    0.0F,
                    null,
                    null);
            // 提交模型：姿态在绘制前由模型 setupAnim(state) 重算，可见部件由逐槽实例固定；
            // lightCoords 即旧 packedLight，overlay 仍为 NO_OVERLAY，顶点色全白。
            submitNodeCollector.submitModel(
                    model,
                    state,
                    poseStack,
                    renderType,
                    lightCoords,
                    OverlayTexture.NO_OVERLAY,
                    0xFFFFFFFF,
                    null,
                    0,
                    null);
        }
        // 旧线末尾两次 endBatch(cosmicArmor(GUI_INNER/OUTER)) 不再需要：目标按 RenderType 自动合批并在半透明批次绘制。
        // 旧线先 endBatch() 再绘制、避免被原版盔甲盖住的保证由"混合类型进半透明批次、晚于不透明盔甲"承担。
    }
}
