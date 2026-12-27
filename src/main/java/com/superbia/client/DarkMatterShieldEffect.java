package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.item.DarkMatterShieldItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 暗物质能量护盾的薄膜特效（纯客户端视觉）。
 *
 * <p>状态完全来自原版同步的"正在使用物品"标志（{@code LivingEntity#isUsingItem} +
 * {@code getUseItem} 是暗物质能量护盾），所以不需要自定义网络包，其他玩家也能看到。</p>
 *
 * <p>每 tick 把强度向目标（举盾 = 1，否则 = 0）移动 1/20：形成 20 tick 从 0 线性长到 1，放下后 20 tick 衰减回 0；
 * 渲染时用 partialTick 插值，护盾大小始终为 100%。</p>
 *
 * <h2>目标 26.1.2 渲染（真实 energy_shield 着色器）</h2>
 * <ul>
 *   <li>RenderType 用 {@link SuperbiaRenderTypes#darkShieldFilm()}：管线 {@link SuperbiaShaders#SHIELD}（energy_shield 着色器，
 *       POSITION_COLOR_TEX_LIGHTMAP 顶点、TRANSLUCENT、LEQUAL 不写深度、不剔除，缓冲 8192、sortOnUpload），
 *       与旧线 {@code DARK_SHIELD_FILM} 状态一致。</li>
 *   <li>顶点：旧线写入 {@code (255,255,255,round(strength*255))} 与球面 UV（u=theta/2π、v=phi/π）——rgb 纯白，
 *       alpha 只携带显形强度 S；颜色、透明度、六边形晶格、菲涅尔、扫波、星点火花全部由 energy_shield.fsh 实时计算。</li>
 *   <li>旧线是 {@code RenderLevelStageEvent} AFTER_ENTITIES + {@code buffers.getBuffer(...)} + {@code endBatch}；目标改为
 *       {@link SubmitCustomGeometryEvent} + {@code submitCustomGeometry}。time 的表达式与旧 OutputStateShard 相同，在提交阶段取。旧
 *       {@code time} uniform 改由 {@link SuperbiaShaderUniforms} 写进当前 RenderType 的 UBO 切片（绘制时绑定）。</li>
 * </ul>
 */
public final class DarkMatterShieldEffect {
    /** 形成 / 消散各需要的 tick 数。 */
    public static final float FADE_TICKS = 20.0F;
    private static final float STEP = 1.0F / FADE_TICKS;

    // ── 椭球尺寸（格）：能把站立的玩家（高 1.8、宽 0.6）完整罩住 ──
    private static final float CENTER_Y = 0.98F;
    private static final float RADIUS_X = 1.05F;
    private static final float RADIUS_Y = 1.16F;
    private static final float RADIUS_Z = 1.05F;
    private static final int STACKS = 24;
    private static final int SLICES = 36;

    private static final Map<Integer, State> STATES = new HashMap<>();

    private static final class State {
        float previous;
        float current;
    }

    private DarkMatterShieldEffect() {
    }

    /** 每个客户端 tick 结束时调用（ClientTickEvent.Post）。 */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            STATES.clear();
            return;
        }
        Set<Integer> present = new HashSet<>();
        for (AbstractClientPlayer player : level.players()) {
            present.add(player.getId());
            State state = STATES.computeIfAbsent(player.getId(), id -> new State());
            state.previous = state.current;
            boolean active = isShieldRaised(player);
            state.current = active
                    ? Math.min(1.0F, state.current + STEP)
                    : Math.max(0.0F, state.current - STEP);
        }
        STATES.keySet().removeIf(id -> !present.contains(id));
    }

    private static boolean isShieldRaised(AbstractClientPlayer player) {
        return player.isAlive()
                && player.isUsingItem()
                && player.getUseItem().getItem() instanceof DarkMatterShieldItem;
    }

    /**
     * 世界渲染入口：在 {@link SubmitCustomGeometryEvent}（主 NeoForge 事件总线，仅客户端）中调用。
     * 每个玩家把姿态平移到“渲染插值后的位置 − 相机位置”，顶点仍是玩家局部坐标。
     */
    public static void render(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || STATES.isEmpty()) {
            return;
        }
        CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
        if (!camera.initialized) {
            return;
        }
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 camPos = camera.pos;
        PoseStack poseStack = event.getPoseStack();
        SubmitNodeCollector collector = event.getSubmitNodeCollector();
        RenderType renderType = SuperbiaRenderTypes.darkShieldFilm();
        // 旧 OutputStateShard 在每次绘制前写 time = (System.currentTimeMillis() % 1_000_000L) / 1000.0F。
        // 目标没有逐 draw 回调，改为提交阶段取同一表达式写进该 RenderType 的 UBO 切片；同帧稍后绘制，相位差可忽略。
        float time = SuperbiaShaderUniforms.wallTimeSeconds();
        SuperbiaShaderUniforms.set(
                renderType,
                SuperbiaShaderUniforms.Effect.SHIELD,
                time,
                0.0F,
                0.0F,
                1.0F,
                0.0F,
                0.0F,
                0.0F,
                null,
                null);

        for (AbstractClientPlayer player : level.players()) {
            if (player.isRemoved() || player.isSpectator()) {
                continue;
            }
            // 第一人称看不到自己模型，也不希望整个视野被薄膜糊住；切到第三人称后才显示自己的膜。
            if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
                continue;
            }
            State state = STATES.get(player.getId());
            if (state == null) {
                continue;
            }
            float strength = Mth.clamp(state.previous + (state.current - state.previous) * partialTick, 0.0F, 1.0F);
            if (strength <= 0.001F) {
                continue;
            }

            // 必须用“渲染插值后的位置”而不是 getX()/getY()/getZ()（那是上一 tick 的整点位置）。
            Vec3 playerRenderPos = player.getPosition(partialTick);
            double ox = playerRenderPos.x - camPos.x;
            double oy = playerRenderPos.y - camPos.y;
            double oz = playerRenderPos.z - camPos.z;

            poseStack.pushPose();
            poseStack.translate((float) ox, (float) oy, (float) oz);
            collector.submitCustomGeometry(poseStack, renderType,
                    (pose, consumer) -> buildEllipsoid(consumer, pose, RADIUS_X, RADIUS_Y, RADIUS_Z, strength));
            poseStack.popPose();
        }
    }

    /**
     * 生成椭球薄膜顶点：24 段（phi ∈ [0, π]）× 36 片（theta ∈ [0, 2π]），每片按旧顺序
     * (phi0,th0) → (phi1,th0) → (phi1,th1) → (phi0,th1) 写入 4 个顶点。
     */
    private static void buildEllipsoid(VertexConsumer consumer, PoseStack.Pose pose,
                                       float rx, float ry, float rz, float strength) {
        for (int i = 0; i < STACKS; i++) {
            float phi0 = (float) (Math.PI * i / STACKS);
            float phi1 = (float) (Math.PI * (i + 1) / STACKS);
            for (int j = 0; j < SLICES; j++) {
                float th0 = (float) (Math.PI * 2 * j / SLICES);
                float th1 = (float) (Math.PI * 2 * (j + 1) / SLICES);
                addVertex(consumer, pose, rx, ry, rz, phi0, th0, strength);
                addVertex(consumer, pose, rx, ry, rz, phi1, th0, strength);
                addVertex(consumer, pose, rx, ry, rz, phi1, th1, strength);
                addVertex(consumer, pose, rx, ry, rz, phi0, th1, strength);
            }
        }
    }

    private static void addVertex(VertexConsumer consumer, PoseStack.Pose pose,
                                  float rx, float ry, float rz,
                                  float phi, float theta, float strength) {
        float sp = Mth.sin(phi), cp = Mth.cos(phi), st = Mth.sin(theta), ct = Mth.cos(theta);
        float lx = rx * sp * ct;
        float ly = CENTER_Y + ry * cp;
        float lz = rz * sp * st;
        // 旧线顶点色：rgb 纯白、alpha = round(strength*255)（显形强度 S）；颜色/透明度由 energy_shield.fsh 实时计算。
        int a = Mth.clamp(Math.round(strength * 255.0F), 0, 255);
        // 顶点格式 POSITION_COLOR_TEX_LIGHTMAP：Position/Color/UV0/UV2。UV 为球面参数（u=theta/2π、v=phi/π），
        // 晶格/扫波按它计算；lightmap 全亮 15728880（旧线一致，fsh 不采样 lightmap）。
        consumer.addVertex(pose, lx, ly, lz)
                .setColor(255, 255, 255, a)
                .setUv(theta / 6.2831855F, phi / 3.1415927F)
                .setLight(15728880);
    }
}
