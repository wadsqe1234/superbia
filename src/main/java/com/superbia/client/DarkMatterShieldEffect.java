package com.superbia.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.superbia.Superbia;
import com.superbia.item.DarkMatterShieldItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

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
 *   <li>举盾后 20 tick 从 0 线性长到 1；</li>
 *   <li>放下盾牌后 20 tick 从当前值线性衰减到 0；</li>
 *   <li>渲染时用 partialTick 在上一 tick 与当前 tick 强度间插值，保证高帧率下也平滑。</li>
 * </ul>
 *
 * <p>几何：以玩家脚底为原点的椭球（中心 y=0.98，半径 1.05 / 1.16 / 1.05 格，24 段 × 36 片，每片 4 个顶点）。
 * 实际护盾大小始终为 100%，出现/消失只做显形强度渐变。</p>
 *
 * <p><b>目标 26 渲染适配（与旧线不同，不得视为视觉等价）：</b>旧 {@code SuperbiaRenderTypes.DARK_SHIELD_FILM}
 * 依赖 1.21.1 时代的 {@code RenderStateShard}/{@code ShaderInstance}/{@code MultiBufferSource.endBatch}，目标均未迁；
 * 随包的旧 {@code assets/superbia/shaders/core/energy_shield.vsh/.fsh} 是 {@code #version 150} + 裸 uniform
 * （{@code ModelViewMat}/{@code ProjMat}/{@code time}）的旧格式，而目标 26 的 {@code ShaderManager} 只加载
 * {@code #version 330}、经 {@code layout(std140)} UBO（{@code DynamicTransforms}/{@code Projection}/{@code Globals}）
 * 取矩阵的着色器，{@code GlProgram} 也不再为管线绑定普通 float uniform，因此旧着色器无法原样挂到
 * {@code RenderPipeline} 上。本类改为自建一条只使用原版 {@code core/position_color} 的私有管线
 * （{@code POSITION_COLOR} 四边形、原版 {@code BlendFunction.TRANSLUCENT}、{@code LEQUAL} 深度测试但不写深度、
 * 不剔除、无光照/无雾），并把旧 {@code energy_shield.fsh} 中可由顶点承载的连续项（暗紫底色、菲涅尔边缘、
 * 上行扫波）逐顶点求值后写入顶点色 ARGB。六边形晶格、逐格闪烁与星点火花是片元级 UV 图案，顶点色管线无法表达，已舍弃。</p>
 *
 * <p><b>调用入口（沿用旧线“普通类 + 静态方法”，本类刻意不加 {@code @EventBusSubscriber} 以免与未来
 * {@code SuperbiaClient} 的调用重复）：</b>由客户端外观入口在 {@code ClientTickEvent.Post} 调用 {@link #tick()}，
 * 在 {@code SubmitCustomGeometryEvent}（替代旧 {@code RenderLevelStageEvent.AFTER_ENTITIES}）调用
 * {@link #render(SubmitCustomGeometryEvent)}；可选地在 mod 总线 {@code RegisterRenderPipelinesEvent} 调用
 * {@link #onRegisterRenderPipelines(RegisterRenderPipelinesEvent)} 让本类管线进入启动预编译集合
 * （不调用也会在首次绘制时由目标惰性编译，因为只用到原版核心着色器）。{@code SuperbiaClient} 尚未迁入目标，
 * 当前本类为编译暂存、没有运行期调用者。</p>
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

    // ── 旧类遗留的颜色 / 透明度调参常量（原值保留） ──
    // 旧线后期由 energy_shield.fsh 全权负责栅格着色，这些 Java 常量当时就已不再传入 GPU；保留供美术对照。
    private static final int DEEP_R = 44;
    private static final int DEEP_G = 16;
    private static final int DEEP_B = 78;
    private static final int RIM_R = 126;
    private static final int RIM_G = 58;
    private static final int RIM_B = 196;
    private static final float MIN_ALPHA = 0.13F;
    private static final float MAX_ALPHA = 0.42F;

    // ── 旧 energy_shield.fsh 里硬编码、真正决定旧线观感的调色板（GLSL 线性 0..1 值） ──
    private static final float FILM_DEEP_R = 0.15F;
    private static final float FILM_DEEP_G = 0.05F;
    private static final float FILM_DEEP_B = 0.38F;
    private static final float FILM_VIOLET_R = 0.74F;
    private static final float FILM_VIOLET_G = 0.44F;
    private static final float FILM_VIOLET_B = 1.0F;
    /** 旧 fsh 的 {@code mix(cyan, violet, 0.35)}：{@code cyan=(0.42,0.86,1.0)}、{@code violet=(0.74,0.44,1.0)}。 */
    private static final float SWEEP_GLOW_R = 0.42F * 0.65F + 0.74F * 0.35F;
    private static final float SWEEP_GLOW_G = 0.86F * 0.65F + 0.44F * 0.35F;
    private static final float SWEEP_GLOW_B = 1.0F;

    // ── 目标 26 私有渲染管线 / RenderType（只在本类内使用；不修改任何全局注册表或其它类） ──

    /**
     * 薄膜管线：原版 {@code core/position_color}（仅顶点色 × ColorModulator，无纹理、无光照、无雾）。
     * 对应旧 DARK_SHIELD_FILM：SRC_ALPHA/ONE_MINUS_SRC_ALPHA 混合、仅写颜色不写深度、LEQUAL 深度测试、无背面剔除。
     */
    private static final RenderPipeline SHIELD_FILM_PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(Superbia.MODID, "pipeline/dark_shield_film"))
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
            .withCull(false)
            .build();

    /** 沿用旧 RenderType 名 {@code superbia_dark_shield_film} 与旧缓冲区初值 8192；输出到主目标。 */
    private static final RenderType DARK_SHIELD_FILM = RenderType.create("superbia_dark_shield_film",
            RenderSetup.builder(SHIELD_FILM_PIPELINE)
                    .setOutputTarget(OutputTarget.MAIN_TARGET)
                    .bufferSize(8192)
                    .createRenderSetup());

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
     * 目标 26 世界渲染入口：在 {@link SubmitCustomGeometryEvent}（主 NeoForge 事件总线，仅客户端）中调用，
     * 替代旧 {@code render(RenderLevelStageEvent)}（旧 AFTER_ENTITIES 阶段 + MultiBufferSource 立即构建并 endBatch）。
     *
     * <p>目标 {@code RenderLevelStageEvent} 已变为无收集器/无缓冲源的阶段通知（{@code getPartialTick/getCamera/getStage}
     * 均不存在，且 NeoForge 文档明确要求自定义几何改走 {@link SubmitCustomGeometryEvent}），所以旧签名无法保留。
     * 相机位置改取 {@code LevelRenderState.cameraRenderState.pos}，部分刻改取
     * {@code mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)}，几何经 {@code SubmitNodeCollector} 延迟提交。
     * 对齐方式与旧线相同：每个玩家把姿态平移到其“渲染插值后的位置 − 相机位置”，顶点仍是玩家局部坐标。</p>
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
        // 旧 DARK_SHIELD_FILM 的 OutputStateShard 在每次绘制前把 time uniform 写成
        // (System.currentTimeMillis() % 1_000_000L) / 1000.0F（约 1000 秒一循环的墙钟秒）；扫波/边缘呼吸的时间相位照旧取自它，
        // 而不是玩家 tickCount。这里在提交阶段取同一表达式，实际绘制同帧稍后进行，相位差可忽略。
        float time = (System.currentTimeMillis() % 1_000_000L) / 1000.0F;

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

            // 旧线在这里 getBuffer(DARK_SHIELD_FILM) 并逐顶点直写、最后 buffers.endBatch；目标改为把顶点构建器提交给
            // 收集器，在同一 RenderType 的批内按玩家顺序回调。poseStack 会被复制保存，因此提交后立即 pop 是安全的。
            poseStack.pushPose();
            poseStack.translate((float) ox, (float) oy, (float) oz);
            collector.submitCustomGeometry(poseStack, DARK_SHIELD_FILM,
                    (pose, consumer) -> buildEllipsoid(consumer, pose, ox, oy, oz, strength, time));
            poseStack.popPose();
        }
    }

    /**
     * 可选的目标 26 预编译入口：把本类私有管线登记进 {@code RegisterRenderPipelinesEvent}（mod 总线，仅客户端）。
     * 接线方在客户端 {@code @EventBusSubscriber} 类中把此方法挂到该事件即可；本类自身不订阅。
     */
    public static void onRegisterRenderPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(SHIELD_FILM_PIPELINE);
    }

    /**
     * 生成椭球薄膜顶点：24 段（phi ∈ [0, π]）× 36 片（theta ∈ [0, 2π]），每片按旧顺序
     * (phi0,th0) → (phi1,th0) → (phi1,th1) → (phi0,th1) 写入 4 个顶点。
     * {@code pose} 已含平移到“该玩家渲染位置 − 相机位置”。
     */
    private static void buildEllipsoid(VertexConsumer consumer, PoseStack.Pose pose,
                                       double offX, double offY, double offZ,
                                       float strength, float time) {
        // 形成过程中从 82% 平滑扩张到 100% 的旧设计已停用：出现/消失只做显形强度渐变，护盾大小始终为 100%，不再缩放
        float scale = 1.0F;
        float rx = RADIUS_X * scale;
        float ry = RADIUS_Y * scale;
        float rz = RADIUS_Z * scale;

        for (int i = 0; i < STACKS; i++) {
            float phi0 = (float) (Math.PI * i / STACKS);
            float phi1 = (float) (Math.PI * (i + 1) / STACKS);
            for (int j = 0; j < SLICES; j++) {
                float th0 = (float) (Math.PI * 2 * j / SLICES);
                float th1 = (float) (Math.PI * 2 * (j + 1) / SLICES);
                addVertex(consumer, pose, offX, offY, offZ, rx, ry, rz, phi0, th0, strength, time);
                addVertex(consumer, pose, offX, offY, offZ, rx, ry, rz, phi1, th0, strength, time);
                addVertex(consumer, pose, offX, offY, offZ, rx, ry, rz, phi1, th1, strength, time);
                addVertex(consumer, pose, offX, offY, offZ, rx, ry, rz, phi0, th1, strength, time);
            }
        }
    }

    private static void addVertex(VertexConsumer consumer, PoseStack.Pose pose,
                                  double offX, double offY, double offZ,
                                  float rx, float ry, float rz,
                                  float phi, float theta, float strength, float time) {
        float sp = Mth.sin(phi), cp = Mth.cos(phi), st = Mth.sin(theta), ct = Mth.cos(theta);
        float lx = rx * sp * ct;
        float ly = CENTER_Y + ry * cp;
        float lz = rz * sp * st;
        // 旧线顶点色是 (255,255,255, round(strength*255))：rgb 纯白、alpha 只携带显形强度 S，真正的颜色/透明度由 fsh 算。
        // 目标的顶点色管线只有 Color 一个颜色属性可用，所以这里把 fsh 的最终颜色写进 rgb，把 clamp(fshAlpha*S) 写进 a。
        // 旧 UV 约定保留为着色参数：u = theta/2π，v = phi/π（POSITION_COLOR 没有 UV 通道，不再上传到 GPU）。
        float u = theta / 6.2831855F;
        float v = phi / 3.1415927F;
        int argb = filmColor(lx, ly, lz, offX, offY, offZ, u, v, strength, time);
        // POSITION_COLOR 没有 lightmap 通道：旧 .setLight(15728880) 在全亮 custom shader 里本就被忽略，不再需要。
        consumer.addVertex(pose, lx, ly, lz).setColor(argb);
    }

    /**
     * 旧 {@code energy_shield.fsh} 的逐顶点近似（顶点色版）：保留所有平滑、可由顶点插值承载的项。
     *
     * <p>保留：暗紫底色 {@code deep * (0.5 + 0.5*core) + violet * (core*0.15 + 0.055*wB)}；
     * 掠射边缘 {@code rimHot}（含 {@code 0.95 + 0.25*sin(time*3)} 呼吸）与最外圈 {@code rimLine}；
     * 上行扫波 {@code wA → ring} 的胞内微光；以及旧 alpha 公式里对应的各项，最后乘显形强度 S。</p>
     *
     * <p>舍弃（片元级图案）：六边形晶格距离场 {@code line}、其配色 {@code lineCol}/gold 混合与 {@code lineAmt}、
     * 逐格随机闪烁 {@code flick}、由 {@code cellRand} 驱动的星点火花 {@code sparkle}。数学上等价于把旧公式中
     * {@code line=0}、{@code flick=1}、{@code sparkle=0}。旧 vsh 的法线写作 {@code normalize(Position - (0,0.98,0))}，
     * 这里按该注释的设计意图用玩家局部坐标求椭球近似球法线；视线向量取“顶点 − 相机”（相机相对坐标）。</p>
     */
    private static int filmColor(float lx, float ly, float lz,
                                 double offX, double offY, double offZ,
                                 float u, float v, float strength, float time) {
        // 法线：以 (0, CENTER_Y, 0) 为中心的近似球法线（rx≈rz≈1.05、ry=1.16）。
        float nx = lx, ny = ly - CENTER_Y, nz = lz;
        float nInv = 1.0F / (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        nx *= nInv;
        ny *= nInv;
        nz *= nInv;
        // 顶点相对相机的向量（世界轴）：(玩家渲染位置 − 相机) + 局部坐标。视图矩阵是正交旋转，不改变点积与长度。
        float wx = lx + (float) offX;
        float wy = ly + (float) offY;
        float wz = lz + (float) offZ;
        float wLen = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);
        float ndv = wLen <= 1.0E-6F ? 0.0F : Math.abs(nx * wx + ny * wy + nz * wz) / wLen;
        ndv = Mth.clamp(ndv, 0.0F, 1.0F);

        float fres = (float) Math.pow(1.0F - ndv, 2.4F);   // 掠射边缘强度
        float core = ndv * ndv;                             // 正对镜头中心（pow(ndv, 2.0)）
        // 上行能量扫波（带方位扭曲）与缓慢旋转的第二波纹；time 为与旧 OutputStateShard 相同的墙钟秒表达式。
        float wA = 0.5F + 0.5F * Mth.sin(v * 22.0F - time * 2.8F + Mth.sin(u * 18.8496F + time * 0.5F) * 0.8F);
        float wB = 0.5F + 0.5F * Mth.sin(v * 9.0F + u * 12.566F - time * 1.3F);
        float ring = smoothstep(0.72F, 1.0F, wA);

        // col = deep * (0.5 + 0.5 * core) + violet * (core * 0.15 + 0.055 * wB)
        float base = 0.5F + 0.5F * core;
        float violetAmt = core * 0.15F + 0.055F * wB;
        float r = FILM_DEEP_R * base + FILM_VIOLET_R * violetAmt;
        float g = FILM_DEEP_G * base + FILM_VIOLET_G * violetAmt;
        float b = FILM_DEEP_B * base + FILM_VIOLET_B * violetAmt;

        // 扫波前沿胞内微光：col += mix(cyan, violet, 0.35) * ring * (1 - line) * 0.11 * flick（line=0, flick=1）。
        float sweepGlow = ring * 0.11F;
        r += SWEEP_GLOW_R * sweepGlow;
        g += SWEEP_GLOW_G * sweepGlow;
        b += SWEEP_GLOW_B * sweepGlow;
        // 晶格线本体（lineCol * lineAmt）与只作用于晶格线的 ring2/gold 混色在 line=0 时恒为 0，整体省略。

        // 边缘：淡紫白热边 + 最外圈细亮线（旧线按 time 呼吸的相位原样保留）。
        float rimHot = (float) Math.pow(fres, 1.35F);
        float rimWave = 0.95F + 0.25F * Mth.sin(time * 3.0F);
        r += 0.86F * rimHot * rimWave;
        g += 0.72F * rimHot * rimWave;
        b += 1.00F * rimHot * rimWave;
        float rimLine = smoothstep(0.78F, 0.985F, 1.0F - ndv);
        r += 0.95F * rimLine * 0.55F;
        g += 0.88F * rimLine * 0.55F;
        b += 1.00F * rimLine * 0.55F;
        // 星点火花依赖每个六边形单元的随机数 cellRand，无法逐顶点复现，省略。

        // 旧线：fragColor = vec4(clamp(col, 0, 1), clamp(alpha * S, 0, 1))，S 来自旧顶点色 alpha 字节 round(strength*255)。
        // alpha（lineAmt=0）：0.04 + 0.09*core + 0.11*fres + rimHot*0.40 + rimLine*0.26 + ring*(1-line)*0.045。
        float alpha = 0.04F + 0.09F * core + 0.11F * fres + rimHot * 0.40F + rimLine * 0.26F + ring * 0.045F;
        alpha = Mth.clamp(alpha * strength, 0.0F, 1.0F);
        int a = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);
        int ri = Mth.clamp(Math.round(Mth.clamp(r, 0.0F, 1.0F) * 255.0F), 0, 255);
        int gi = Mth.clamp(Math.round(Mth.clamp(g, 0.0F, 1.0F) * 255.0F), 0, 255);
        int bi = Mth.clamp(Math.round(Mth.clamp(b, 0.0F, 1.0F) * 255.0F), 0, 255);
        return (a << 24) | (ri << 16) | (gi << 8) | bi;
    }

    /** GLSL {@code smoothstep(edge0, edge1, x)} 的逐顶点等价实现。 */
    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
