package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.superbia.ModAttachments;
import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 胸甲飞行背饰（星月厚弧）：两侧各一片的厚新月弧（深海军蓝底 + 星空）+ 加色脉冲亮边。
 * 只在穿戴 Superbia 胸甲且处于飞行状态（非鞘翅滑翔）时渲染。
 *
 * <h2>目标 26.1.2 重写（提取式状态 + 延迟提交）</h2>
 * <ul>
 *   <li>旧 {@code RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>.render(...)} 改为目标
 *       {@code RenderLayer<AvatarRenderState, PlayerModel>.submit(PoseStack, SubmitNodeCollector, int lightCoords,
 *       AvatarRenderState state, float yRot, float xRot)}。</li>
 *   <li>几何/UV/镜像/姿态逐字保留：{@link #buildModel()} 仍是同一套 {@code MeshDefinition → PartDefinition →
 *       CubeListBuilder(texOffs(0,0), addBox(0,-11.6,0, 0,32,32), mirror) → LayerDefinition(64,64)}；
 *       {@code left_wing} 绕 Y +90°、{@code right_wing} 绕 Y −90°，根部 x=∓1、z=3 不变。
 *       区别只在烘焙时机：目标把"模型部件引用"存进提交节点、到帧装配阶段才真正写顶点，若所有玩家共用旧静态
 *       {@code WING_ROOT}，后提交的玩家会改写先提交玩家的姿态。因此 {@link #WING_MODEL} 只保留未烘焙的
 *       {@link LayerDefinition} 模板，每次提交现烘一份独立的 {@code wing_root} 再拷贝父模型 {@code body} 的位姿。</li>
 *   <li>旧 {@code WING_ROOT.copyFrom(parentModel.body)}：目标 {@code ModelPart} 已无 {@code copyFrom}，改为等价的
 *       {@link #copyPose(ModelPart, ModelPart)}（逐字段拷贝位移/旋转/缩放九个公开姿态字段，不碰 visible/skipDraw）。</li>
 *   <li>旧立即式三段 {@code WING_ROOT.render(poseStack, buffers.getBuffer(type), packedLight, NO_OVERLAY, color)}
 *       + 每段 {@code endBatch} 改为三次 {@code submitNodeCollector.submitModelPart(wingRoot, poseStack, type,
 *       lightCoords, OverlayTexture.NO_OVERLAY, null, false, false, color, null, 0)}：顶点色（含 alpha 溶解进度）、
 *       光照坐标、overlay 与原值逐位相同；由 {@code ModelPartFeatureRenderer} 在目标模型部件半透明批次绘制。
 *       {@code WING_MASK / WING_GLOW} 改为目标 {@link Identifier}，三个 {@link RenderType} 仍取自
 *       {@link SuperbiaRenderTypes#wingBase}/{@link SuperbiaRenderTypes#cosmicArmor}/{@link SuperbiaRenderTypes#wingGlow}。</li>
 *   <li>淡入淡出状态机逐行保留：{@link #fades} 以玩家 UUID 为键，{@link WingFade#fade}/{@link WingFade#lastAge}，
 *       {@link #FADE_TICKS}=20，delta 夹取（<0 或 >5 视为 0），每帧步进 delta/20 并夹在 0..1；
 *       {@code ageInTicks} 改读目标 {@code state.ageInTicks}（原 {@code EntityRenderState.ageInTicks = tickCount + partialTick}）。
 *       目标 {@code AvatarRenderState} 不带 UUID，也不带 {@code abilities.flying}/{@code ModAttachments.CHEST_FLYING}：
 *       本层按目标 {@code state.id}（{@code AvatarRenderer.extractRenderState} 写入的实体 id）在客户端世界取回对应玩家实体，
 *       仍用旧公式：本机玩家读 {@code getAbilities().flying}，其他玩家读 {@code getData(ModAttachments.CHEST_FLYING.get())}。
 *       胸甲条件改读目标提取的 {@code state.chestEquipment}（等价旧 {@code getItemBySlot(CHEST).is(SUPERBIA_CHESTPLATE)}），
 *       隐形条件改读 {@code state.isInvisible}。取不到实体（尚未提取/已卸载/无世界）时不提交、不改淡入淡出状态。</li>
 *   <li>旧 {@code SuperbiaShaders.COSMIC_ARMOR == null || WING == null} 门控保留源码形状；目标两字段是
 *       {@code public static final RenderPipeline}，恒非空，不再屏蔽绘制。</li>
 *   <li><b>真实着色器已恢复（§211）</b>：{@code wingBase/wingGlow} 走 {@code wing} 着色器（贴图 × 顶点色 + 64×64 像素格
 *       溶解阈值；底面 TRANSLUCENT 写深度、亮边 LIGHTNING 加色）；{@code cosmicArmor(WING_MASK)} 走 {@code cosmic_armor}
 *       着色器（useMask=2 按背翼遮罩 alpha 出星点，顶点 alpha 同时驱动像素格溶解），提交前经
 *       {@link SuperbiaShaderUniforms#set} 写入该 RenderType 的 UBO 切片（时间/相机/opacity/guiMode/useMask）。
 *       三层的几何、顶点色与淡入淡出状态机与旧线逐位一致。</li>
 * </ul>
 */
public class SuperbiaWingLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier WING_MASK = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/models/armor/superbia_wings_mask.png");
    private static final Identifier WING_GLOW = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/models/armor/superbia_wings_glow.png");

    /** 未烘焙的模型模板：每次提交用 {@code bakeRoot()} 烘一份独立部件树（原因见类文档）。 */
    private static final LayerDefinition WING_MODEL = buildModel();

    /** 三个 RenderType 在构造期（资源重载后的 AddLayers）解析：此时 RegisterRenderPipelinesEvent 已经跑完。 */
    private final RenderType baseType;
    private final RenderType cosmicType;
    private final RenderType glowType;

    /** 淡入/淡出各持续 20 tick。 */
    private static final float FADE_TICKS = 20.0F;

    private final Map<UUID, WingFade> fades = new HashMap<>();

    private static final class WingFade {
        float fade;
        float lastAge;
    }

    public SuperbiaWingLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
        this.baseType = SuperbiaRenderTypes.wingBase(WING_MASK);
        this.cosmicType = SuperbiaRenderTypes.cosmicArmor(WING_MASK);
        this.glowType = SuperbiaRenderTypes.wingGlow(WING_GLOW);
    }

    private static LayerDefinition buildModel() {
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
        return LayerDefinition.create(mesh, 64, 64);
    }

    /**
     * 目标 {@code ModelPart} 没有旧版 {@code copyFrom(ModelPart)}；按旧实现逐字段拷贝姿态九元组
     * （位置 x/y/z、旋转 xRot/yRot/zRot、缩放 xScale/yScale/zScale），不复制 visible/skipDraw/initialPose。
     * 旧线 {@code WING_ROOT.copyFrom(this.getParentModel().body)} 即用本方法替代。
     */
    private static void copyPose(ModelPart from, ModelPart to) {
        to.x = from.x;
        to.y = from.y;
        to.z = from.z;
        to.xRot = from.xRot;
        to.yRot = from.yRot;
        to.zRot = from.zRot;
        to.xScale = from.xScale;
        to.yScale = from.yScale;
        to.zScale = from.zScale;
    }

    /**
     * 以“自定义几何 + 显式 order”提交一段模型部件：底座 order=0、星空 order=1、亮边 order=2。
     *
     * <p>为什么不用 {@code submitModelPart}：目标把模型部件提交按 RenderType 放进
     * {@code HashMap<RenderType, List<...>>}（{@code ModelPartFeatureRenderer.Storage.translucentModelPartSubmits}），
     * 不同 RenderType 的绘制先后由哈希顺序决定——底座（深海军蓝、近不透明）可能晚于星空/亮边绘制，
     * 把它们整个盖住（用户实机截图：翅膀只有纯深蓝剪影 + 像素溶解边，没有星场与加色亮边）。
     * {@code SubmitNodeCollector.order(n)} 的集合按 n 升序渲染（{@code Int2ObjectAVLTreeMap}），因此三层各自一个 order：
     * 底座 collection 先完整渲染（其自定义几何缓冲先进入 bufferSource），随后星空、再亮边，绘制顺序确定。</p>
     */
    private static void submitPart(SubmitNodeCollector collector, int order, PoseStack poseStack, RenderType renderType,
                                   ModelPart part, int lightCoords, int overlayCoords, int color) {
        collector.order(order).submitCustomGeometry(poseStack, renderType, (pose, vertexConsumer) -> {
            PoseStack modelPose = new PoseStack();
            modelPose.last().set(pose);
            part.render(modelPose, vertexConsumer, lightCoords, overlayCoords, color);
        });
    }

    /**
     * 目标渲染状态只携带提取后的数据：玩家 UUID、飞行能力/同步飞行附件都不在 {@code AvatarRenderState} 内。
     * 按 {@code state.id}（{@code AvatarRenderer} 提取时写入的实体 id）取回本帧对应的客户端玩家实体。
     * 这是当前不新增事件注册/渲染状态修饰器前提下的行为保持方案；未来接线可改用
     * {@code RegisterRenderStateModifiersEvent} 把 UUID 与飞行态写入渲染数据，届时本方法可整体替换。
     */
    private static AbstractClientPlayer resolvePlayer(AvatarRenderState state) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null) {
            return null;
        }
        Entity entity = minecraft.level.getEntity(state.id);
        return entity instanceof AbstractClientPlayer player ? player : null;
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
                       AvatarRenderState state, float yRot, float xRot) {
        if (SuperbiaShaders.COSMIC_ARMOR == null || SuperbiaShaders.WING_BASE == null) {
            return;
        }
        AbstractClientPlayer player = resolvePlayer(state);
        if (player == null) {
            return;
        }
        UUID id = player.getUUID();
        if (state.isInvisible) {
            this.fades.remove(id);
            return;
        }
        boolean target = state.chestEquipment.is(ModItems.SUPERBIA_CHESTPLATE.get())
                && (player.isLocalPlayer()
                ? player.getAbilities().flying
                : player.getData(ModAttachments.CHEST_FLYING.get()));

        WingFade fadeState = this.fades.get(id);
        if (fadeState == null) {
            fadeState = new WingFade();
            fadeState.lastAge = state.ageInTicks;
            this.fades.put(id, fadeState);
        }
        float delta = state.ageInTicks - fadeState.lastAge;
        fadeState.lastAge = state.ageInTicks;
        if (delta < 0.0F || delta > 5.0F) {
            delta = 0.0F;
        }
        float step = delta / FADE_TICKS;
        fadeState.fade = target
                ? Math.min(1.0F, fadeState.fade + step)
                : Math.max(0.0F, fadeState.fade - step);
        float fade = fadeState.fade;
        if (fade <= 0.0F) {
            if (!target) {
                this.fades.remove(id);
            }
            return;
        }

        // 旧线：WING_ROOT.copyFrom(this.getParentModel().body)。父模型在本层 submit 之前刚由
        // LivingEntityRenderer 调用过 setupAnim(state)，body 字段保存着当前帧的躯干位姿。
        // 目标延迟提交：每次提交烘一份独立部件树，避免共享静态部件被后续玩家提交覆盖。
        ModelPart wingRoot = WING_MODEL.bakeRoot().getChild("wing_root");
        copyPose(this.getParentModel().body, wingRoot);

        // 顶点 alpha = 像素溶解进度（0..1），旧线由着色器按贴图像素格阈值决定显隐；目标回退版见 SuperbiaRenderTypes。
        int fadeAlpha = Math.min(255, (int) (fade * 255.0F));

        // 背翼星空层走真实 cosmic_armor 着色器（useMask=2：绑定的是背翼遮罩 superbia_wings_mask，按它的 alpha 出星点；
        // 顶点 alpha = 淡入淡出，在 fsh 里同时驱动像素格溶解阈值）。逐 RenderType 写入 UBO 切片。
        SuperbiaShaderUniforms.set(
                this.cosmicType,
                SuperbiaShaderUniforms.Effect.COSMIC_ARMOR,
                SuperbiaShaderUniforms.wallTimeSeconds(),
                SuperbiaShaderUniforms.cameraYaw(),
                SuperbiaShaderUniforms.cameraPitch(),
                1.0F,
                SuperbiaShaderUniforms.guiMode(),
                2.0F,
                0.0F,
                null,
                null);

        // 三层按显式 order 提交：0=底座（wing 着色器、写深度），1=星空（cosmic_armor useMask=2），2=亮边（wing 加色）。
        // 底色改为项目深海军蓝（原 0xFF000000 纯黑），使整片更偏向主题色
        int baseColor = (fadeAlpha << 24) | 0x28304C;
        submitPart(submitNodeCollector, 0, poseStack, this.baseType, wingRoot, lightCoords, OverlayTexture.NO_OVERLAY, baseColor);

        int cosmicColor = (fadeAlpha << 24) | 0xFFFFFF;
        submitPart(submitNodeCollector, 1, poseStack, this.cosmicType, wingRoot, lightCoords, OverlayTexture.NO_OVERLAY, cosmicColor);

        float pulse = (float) (Math.sin(state.ageInTicks / 8.0) * 0.5 + 0.5);
        float p2 = pulse * pulse;
        float p6 = p2 * p2 * p2;
        // glow 整体提亮：常亮底 0.25 + 脉冲峰值 0.75（原为 p6*0.5，大部分时间几乎不可见）
        float glowStrength = 0.25F + 0.75F * p6;
        int glowGray = Math.min(255, (int) (glowStrength * 255.0F));
        // 顶点 alpha 只用于像素溶解；亮度放进 RGB（加色混合）
        int glowColor = (fadeAlpha << 24) | (glowGray << 16) | (glowGray << 8) | glowGray;
        submitPart(submitNodeCollector, 2, poseStack, this.glowType, wingRoot, lightCoords, OverlayTexture.NO_OVERLAY, glowColor);
    }
}
