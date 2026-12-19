package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.item.DarkMatterShieldItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 暗物质能量护盾的薄膜特效（纯客户端视觉）。
 *
 * <p>状态完全来自原版同步的“正在使用物品”标志（{@code LivingEntity#isUsingItem} +
 * {@code getUseItem} 是暗物质能量护盾），所以不需要自定义网络包，其他玩家也能看到。</p>
 *
 * <p>每 tick 把强度向目标（举盾 = 1，否则 = 0）移动 1/20：</p>
 * <ul>
 *   <li>举盾后 20 tick 从 0 线性长到 1，同时椭球由 82% 扩张到 100%；</li>
 *   <li>放下盾牌后 20 tick 从当前值线性衰减到 0，椭球同步略微收缩；</li>
 *   <li>渲染时用 partialTick 在上一 tick 与当前 tick 强度间插值，保证高帧率下也平滑。</li>
 * </ul>
 *
 * <p>几何：以玩家脚底为原点的椭球（中心 y=0.98，半径 1.05 / 1.16 / 1.05 格），
 * 顶点颜色由“暗紫底色 → 亮紫边缘”按视角掠射程度渐变：正对镜头处更透明，轮廓处更亮更实，
 * 形成一层薄膜的观感。后续美术调整集中在本类顶部常量与
 * {@link SuperbiaRenderTypes#DARK_SHIELD_FILM}。</p>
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
    private static final int STACKS = 16;
    private static final int SLICES = 24;

    // ── 颜色 / 透明度（美术后续可集中调这里） ──
    private static final int DEEP_R = 44;
    private static final int DEEP_G = 16;
    private static final int DEEP_B = 78;
    private static final int RIM_R = 126;
    private static final int RIM_G = 58;
    private static final int RIM_B = 196;
    private static final float MIN_ALPHA = 0.13F;
    private static final float MAX_ALPHA = 0.42F;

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

    /** RenderLevelStageEvent(AFTER_ENTITIES) 时调用。 */
    public static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || STATES.isEmpty()) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camPos = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean any = false;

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

            // 必须用“渲染插值后的位置”而不是 getX()/getY()/getZ()（那是上一 tick 的整点位置）：
            // 玩家实体本身按 partialTick 插值渲染，相机位置也按 partialTick 插值；
            // 薄膜若用整点坐标，会相对玩家与相机滞后最多 1 tick，移动时表现为强烈抖动。
            Vec3 playerRenderPos = player.getPosition(partialTick);
            double ox = playerRenderPos.x - camPos.x;
            double oy = playerRenderPos.y - camPos.y;
            double oz = playerRenderPos.z - camPos.z;
            float age = player.tickCount + partialTick;

            poseStack.pushPose();
            poseStack.translate(ox, oy, oz);
            Matrix4f matrix = poseStack.last().pose();
            VertexConsumer consumer = buffers.getBuffer(SuperbiaRenderTypes.DARK_SHIELD_FILM);
            buildEllipsoid(consumer, matrix, ox, oy, oz, strength, age);
            poseStack.popPose();
            any = true;
        }

        if (any) {
            buffers.endBatch(SuperbiaRenderTypes.DARK_SHIELD_FILM);
        }
    }

    private static void buildEllipsoid(VertexConsumer consumer, Matrix4f matrix,
                                       double offX, double offY, double offZ,
                                       float strength, float age) {
        // 形成过程中从 82% 平滑扩张到 100%
        float formed = strength * strength * (3.0F - 2.0F * strength);
        float scale = 0.82F + 0.18F * formed;
        // 极轻微的呼吸感（±5% 透明度）
        float pulse = 0.95F + 0.05F * Mth.sin(age * 0.25F);
        float rx = RADIUS_X * scale;
        float ry = RADIUS_Y * scale;
        float rz = RADIUS_Z * scale;

        for (int i = 0; i < STACKS; i++) {
            float phi0 = (float) (Math.PI * i / STACKS);
            float phi1 = (float) (Math.PI * (i + 1) / STACKS);
            for (int j = 0; j < SLICES; j++) {
                float th0 = (float) (Math.PI * 2 * j / SLICES);
                float th1 = (float) (Math.PI * 2 * (j + 1) / SLICES);
                addVertex(consumer, matrix, offX, offY, offZ, rx, ry, rz, phi0, th0, strength, pulse);
                addVertex(consumer, matrix, offX, offY, offZ, rx, ry, rz, phi1, th0, strength, pulse);
                addVertex(consumer, matrix, offX, offY, offZ, rx, ry, rz, phi1, th1, strength, pulse);
                addVertex(consumer, matrix, offX, offY, offZ, rx, ry, rz, phi0, th1, strength, pulse);
            }
        }
    }

    private static void addVertex(VertexConsumer consumer, Matrix4f matrix,
                                  double offX, double offY, double offZ,
                                  float rx, float ry, float rz,
                                  float phi, float theta, float strength, float pulse) {
        float sp = Mth.sin(phi);
        float cp = Mth.cos(phi);
        float st = Mth.sin(theta);
        float ct = Mth.cos(theta);

        // 以脚底 y=0 为原点的局部坐标
        float lx = rx * sp * ct;
        float ly = CENTER_Y + ry * cp;
        float lz = rz * sp * st;

        // 椭球表面法线 ∝ (x/rx², y'/ry², z/rz²)
        float nx = sp * ct / rx;
        float ny = cp / ry;
        float nz = sp * st / rz;
        float nLen = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nLen > 1e-6F) {
            nx /= nLen;
            ny /= nLen;
            nz /= nLen;
        }

        // 平移后的相机位于原点：计算表面点指向相机的单位视线
        double wx = offX + lx;
        double wy = offY + ly;
        double wz = offZ + lz;
        double wLen = Math.sqrt(wx * wx + wy * wy + wz * wz);
        float vx = wLen > 1e-6 ? (float) (-wx / wLen) : 0.0F;
        float vy = wLen > 1e-6 ? (float) (-wy / wLen) : 0.0F;
        float vz = wLen > 1e-6 ? (float) (-wz / wLen) : 0.0F;

        // 掠射程度：正对镜头为 0（更透更暗），轮廓边缘为 1（更亮更实）
        float rim = Mth.clamp(1.0F - Math.abs(nx * vx + ny * vy + nz * vz), 0.0F, 1.0F);
        rim = rim * rim;

        int r = Math.round(Mth.lerp(rim, DEEP_R, RIM_R));
        int g = Math.round(Mth.lerp(rim, DEEP_G, RIM_G));
        int b = Math.round(Mth.lerp(rim, DEEP_B, RIM_B));
        float alpha = Mth.lerp(rim, MIN_ALPHA, MAX_ALPHA) * strength * pulse;
        int a = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);

        consumer.addVertex(matrix, lx, ly, lz).setColor(r, g, b, a);
    }
}
