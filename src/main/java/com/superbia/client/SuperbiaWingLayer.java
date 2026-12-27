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
 *   <li><b>已知视觉降级与顺序差异（不得宣称等价）</b>：回退版 {@code wingBase/wingGlow/cosmicArmor} 用原版核心着色器
 *       静态贴图回退，"顶点 alpha 作像素格溶解阈值"变为贴图 alpha × 顶点 alpha 的连续淡入淡出，星月程序化星空与
 *       加色脉冲里的时间 fbm 消失（见 {@link SuperbiaRenderTypes}）。旧线每个玩家按 底→星空→亮边 顺序各自 endBatch，
 *       目标按渲染类型分桶（同一类型的提交按插入顺序，不同类型由半透明批次排序决定），跨玩家/跨图层的相对顺序可能不同。</li>
 * </ul>
 */
public class SuperbiaWingLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier WING_MASK = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/models/armor/superbia_wings_mask.png");
    private static final Identifier WING_GLOW = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/models/armor/superbia_wings_glow.png");

    /** 未烘焙的模型模板：每次提交用 {@code bakeRoot()} 烘一份独立部件树（原因见类文档）。 */
    private static final LayerDefinition WING_MODEL = buildModel();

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

    public SuperbiaWingLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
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
        if (SuperbiaShaders.COSMIC_ARMOR == null || SuperbiaShaders.WING == null) {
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

        // 底色改为项目深海军蓝（原 0xFF000000 纯黑），使整片更偏向主题色
        int baseColor = (fadeAlpha << 24) | 0x28304C;
        submitNodeCollector.submitModelPart(
                wingRoot, poseStack, BASE_TYPE, lightCoords, OverlayTexture.NO_OVERLAY, null, false, false, baseColor, null, 0);

        // 旧线：buffers.getBuffer(COSMIC_TYPE) + WING_ROOT.render(..., (fadeAlpha<<24)|0xFFFFFF) + endBatch(COSMIC_TYPE)
        int cosmicColor = (fadeAlpha << 24) | 0xFFFFFF;
        submitNodeCollector.submitModelPart(
                wingRoot, poseStack, COSMIC_TYPE, lightCoords, OverlayTexture.NO_OVERLAY, null, false, false, cosmicColor, null, 0);

        float pulse = (float) (Math.sin(state.ageInTicks / 8.0) * 0.5 + 0.5);
        float p2 = pulse * pulse;
        float p6 = p2 * p2 * p2;
        // glow 整体提亮：常亮底 0.25 + 脉冲峰值 0.75（原为 p6*0.5，大部分时间几乎不可见）
        float glowStrength = 0.25F + 0.75F * p6;
        int glowGray = Math.min(255, (int) (glowStrength * 255.0F));
        // 顶点 alpha 只用于像素溶解；亮度放进 RGB（加色混合）
        int glowColor = (fadeAlpha << 24) | (glowGray << 16) | (glowGray << 8) | glowGray;
        submitNodeCollector.submitModelPart(
                wingRoot, poseStack, GLOW_TYPE, lightCoords, OverlayTexture.NO_OVERLAY, null, false, false, glowColor, null, 0);
    }
}
