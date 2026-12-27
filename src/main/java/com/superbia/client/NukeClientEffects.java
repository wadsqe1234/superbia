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
import com.superbia.ModSounds;
import com.superbia.Superbia;
import com.superbia.bomb.NukeConstants;
import com.superbia.bomb.NukeDamageEndPayload;
import com.superbia.bomb.NukeDetonatePayload;
import com.superbia.bomb.NukeStrikePayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 湮灭弹客户端表现：落地前 160 格内的闪烁红色 WARN、引爆闪光与镜头震动，
 * 以及 128 格范围的程序化蘑菇云占位特效（只渲染，不参与服务端结算）。
 *
 * <p>目标 26 适配：GUI 覆层改用提取式 {@link GuiGraphicsExtractor}（经 {@link RegisterGuiLayersEvent} 注册的
 * {@code GuiLayer}）；世界云/辉光不再有 {@code RenderLevelStageEvent.AFTER_PARTICLES} 的即时缓冲源，改为在
 * {@link SubmitCustomGeometryEvent} 中向 {@link SubmitNodeCollector} 提交顶点，由目标的提取/提交管线绘制。
 * 旧 {@code SuperbiaRenderTypes.NUKE_SMOKE/NUKE_GLOW} 与 {@code SuperbiaShaders.NUKE} 未迁：本类自建两条私有管线
 * （原版 {@code core/position_tex_color} 着色器 + 目标 {@code BlendFunction}），继续采样随包的 4×4 烟雾/辉光图集。
 * 自定 {@code nuke_fx} 流动噪声着色器不随迁，辉光层为静态图集×顶点色的加色近似，不是视觉等价。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class NukeClientEffects {
    private NukeClientEffects() {}

    private static final Identifier OVERLAY_ID =
            Identifier.fromNamespaceAndPath(Superbia.MODID, "nuke_overlay");
    private static final int BLAST_DURATION_TICKS = 260;
    private static final int FLASH_TICKS = 12;
    private static final int SHAKE_TICKS = 60;
    private static final float SHAKE_MAX_DEGREES = 6.2F;
    private static final int HEAT_OVERLAY_ALPHA = 90;
    /** 收到服务端 damage-end 后橙色滤镜淡出的 tick 数。 */
    private static final int DAMAGE_FADE_TICKS = 18;
    /** 客户端兜底：即使未收到结束包也不会无限保留橙色滤镜（大于服务端发现上限 1200 + 最后一段 127 tick）。 */
    private static final int DAMAGE_OVERLAY_SAFETY_TICKS = 1400;

    // ── 目标 26 私有渲染管线/类型（只在本类内使用，不修改全局注册表之外的任何类） ────────────────
    /** 烟雾/星云图集：256×256，4×4 张 64×64 柔和噪声烟团（旧线既有资源，目标资源树已随包）。 */
    private static final Identifier NUKE_SMOKE_TEX =
            Identifier.fromNamespaceAndPath(Superbia.MODID, "textures/entity/nuke_smoke.png");
    /** 等离子辉光图集：白炽核心 + 日冕环 + 丝状射线。 */
    private static final Identifier NUKE_GLOW_TEX =
            Identifier.fromNamespaceAndPath(Superbia.MODID, "textures/entity/nuke_glow.png");

    /**
     * 烟雾层管线：原版 {@code core/position_tex_color}（贴图 × 顶点色 × ColorModulator），POSITION_TEX_COLOR 四边形。
     * 混合/深度写入对应旧 NUKE_SMOKE：TRANSLUCENT、仅写颜色不写深度、LEQUAL 深度测试、无背面剔除。
     */
    private static final RenderPipeline NUKE_SMOKE_PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(Superbia.MODID, "pipeline/nuke_smoke"))
            .withVertexShader("core/position_tex_color")
            .withFragmentShader("core/position_tex_color")
            .withSampler("Sampler0")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
            .withCull(false)
            .build();

    /**
     * 辉光层管线：同一贴图着色器，混合改为加色（SRC_ALPHA, ONE，对应旧 LIGHTNING_TRANSPARENCY），不写深度、无剔除。
     * 旧自定 nuke_fx 的流动 fbm/丝状噪声无法在原版着色器中复现，仅保留图集自身的柔光纹理。
     */
    private static final RenderPipeline NUKE_GLOW_PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(Superbia.MODID, "pipeline/nuke_glow"))
            .withVertexShader("core/position_tex_color")
            .withFragmentShader("core/position_tex_color")
            .withSampler("Sampler0")
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
            .withCull(false)
            .build();

    private static final RenderType NUKE_SMOKE = RenderType.create("superbia_nuke_smoke",
            RenderSetup.builder(NUKE_SMOKE_PIPELINE)
                    .withTexture("Sampler0", NUKE_SMOKE_TEX)
                    .setOutputTarget(OutputTarget.MAIN_TARGET)
                    .bufferSize(16384)
                    .createRenderSetup());

    private static final RenderType NUKE_GLOW = RenderType.create("superbia_nuke_glow",
            RenderSetup.builder(NUKE_GLOW_PIPELINE)
                    .withTexture("Sampler0", NUKE_GLOW_TEX)
                    .setOutputTarget(OutputTarget.MAIN_TARGET)
                    .bufferSize(16384)
                    .createRenderSetup());

    private static final List<Strike> STRIKES = new ArrayList<>();
    private static final List<Blast> BLASTS = new ArrayList<>();
    private static Identifier shakeDimension;
    private static int shakeTicks;
    private static float shakeSeed;

    public static void onStrike(NukeStrikePayload payload) {
        STRIKES.add(new Strike(payload.dimension(), payload.x(), payload.y(), payload.z(), payload.fuseTicks()));
        // 预警红字出现的同时播放防空警报（位置声源，仅本机触发者附近的客户端能听到）
        playBombSfx(payload.x(), payload.y(), payload.z(), ModSounds.BOMB_WARN, 0.20F, 1.0F);
        // 同一目标重复宣告时只保留最新一条。
        Iterator<Strike> it = STRIKES.iterator();
        while (STRIKES.size() > 8 && it.hasNext()) {
            it.next();
            it.remove();
        }
    }

    public static void onDamageEnd(NukeDamageEndPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Identifier dim = level.dimension().identifier();
        for (Blast b : BLASTS) {
            if (b.dimension.equals(dim) && Math.abs(b.x - payload.x()) < 0.75D
                    && Math.abs(b.z - payload.z()) < 0.75D && b.damageActive) {
                b.damageActive = false;
                b.damageFadeTicks = DAMAGE_FADE_TICKS;
            }
        }
    }

    public static void onDetonate(NukeDetonatePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null) {
            return;
        }
        Identifier dim = level.dimension().identifier();
        BLASTS.add(new Blast(dim, payload.x(), payload.y(), payload.z(), payload.seed()));
        // 爆心位置的沉闷爆炸声（低频成分重，近距离才响亮）
        playBombSfx(payload.x(), payload.y(), payload.z(), ModSounds.BOMB_DETONATE, 1.5F, 1.0F);
        // 移除对应的落地预警。
        STRIKES.removeIf(s -> s.dimension.equals(dim) && Math.abs(s.x - payload.x()) < 0.75D
                && Math.abs(s.z - payload.z()) < 0.75D);
        if (player != null) {
            double limit = (double) NukeConstants.WARN_RADIUS * NukeConstants.WARN_RADIUS;
            if (player.distanceToSqr(payload.x(), payload.y(), payload.z()) <= limit) {
                shakeDimension = dim;
                shakeTicks = SHAKE_TICKS;
                shakeSeed = (float) ((payload.seed() & 0xFFFFL) / 65535.0D) * 6.2831855F;
            }
        }
    }

    /**
     * 模组自制音效：仅当玩家在预警可观测范围内（WARN_RADIUS = 160 格，与红字提示同一判定）时播放；
     * 范围内音量恒定、不随距离衰减（目标 26 已无 LocalPlayer#playNotifySound，改用其旧实现所调的
     * ClientLevel#playLocalSound(x,y,z,...,HOSTILE,volume,pitch,false)，声源在玩家自身位置）。
     */
    private static void playBombSfx(double x, double y, double z, SoundEvent sound, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        double limit = (double) NukeConstants.WARN_RADIUS * NukeConstants.WARN_RADIUS;
        if (player.distanceToSqr(x, y, z) <= limit) {
            player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), sound,
                    SoundSource.HOSTILE, volume, pitch, false);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            STRIKES.clear();
            BLASTS.clear();
            shakeTicks = 0;
            return;
        }
        Identifier dim = level.dimension().identifier();
        Iterator<Strike> sit = STRIKES.iterator();
        while (sit.hasNext()) {
            Strike s = sit.next();
            if (--s.remaining <= 0) {
                sit.remove();
            }
        }
        Iterator<Blast> bit = BLASTS.iterator();
        while (bit.hasNext()) {
            Blast b = bit.next();
            b.age++;
            if (!b.damageActive && b.damageFadeTicks > 0) {
                b.damageFadeTicks--;
            }
            boolean cloudDone = b.age > BLAST_DURATION_TICKS && !b.damageActive && b.damageFadeTicks <= 0;
            boolean safetyDone = b.age > DAMAGE_OVERLAY_SAFETY_TICKS;
            if (!b.dimension.equals(dim) || cloudDone || safetyDone) {
                bit.remove();
            }
        }
        if (shakeTicks > 0) {
            if (!dim.equals(shakeDimension)) {
                shakeTicks = 0;
            } else {
                shakeTicks--;
            }
        }
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null || shakeTicks <= 0
                || !level.dimension().identifier().equals(shakeDimension)) {
            return;
        }
        float progress = shakeTicks / (float) SHAKE_TICKS;
        float amp = SHAKE_MAX_DEGREES * progress * progress;
        float time = (float) (player.tickCount + event.getPartialTick()) * 1.9F;
        float yawOff = Mth.sin(time * 1.3F + shakeSeed) * amp;
        float pitchOff = Mth.sin(time * 1.7F + shakeSeed * 1.3F) * amp * 0.8F;
        float rollOff = Mth.sin(time * 2.1F + shakeSeed * 1.7F) * amp * 0.35F;
        event.setYaw(event.getYaw() + yawOff);
        event.setPitch(Mth.clamp(event.getPitch() + pitchOff, -90.0F, 90.0F));
        event.setRoll(event.getRoll() + rollOff);
    }

    @SubscribeEvent
    public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(OVERLAY_ID, NukeClientEffects::renderGui);
    }

    /** 目标 26 提取式 GUI 覆层：填充/渐变/文本均写入 {@link GuiGraphicsExtractor} 的延迟状态，由目标统一渲染。 */
    private static void renderGui(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            return;
        }
        Identifier dim = level.dimension().identifier();
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        float time = player.tickCount + partial;

        // 1) 伤害阶段的高温橙色滤镜：从引爆开始，持续到服务端通知“全部伤害脉冲结束”，再短暂淡出。
        float heat = 0.0F;
        double warnLimitSq = (double) NukeConstants.WARN_RADIUS * NukeConstants.WARN_RADIUS;
        for (Blast b : BLASTS) {
            if (!b.dimension.equals(dim)) {
                continue;
            }
            float age = b.age + partial;
            if (age > DAMAGE_OVERLAY_SAFETY_TICKS || (!b.damageActive && b.damageFadeTicks <= 0)) {
                continue;
            }
            double distSq = player.distanceToSqr(b.x, b.y, b.z);
            if (distSq > warnLimitSq) {
                continue;
            }
            float timeIn = Mth.clamp(age / 5.0F, 0.0F, 1.0F);
            float sustain = b.damageActive ? 1.0F
                    : Mth.clamp((b.damageFadeTicks - partial) / (float) DAMAGE_FADE_TICKS, 0.0F, 1.0F);
            float dist = (float) Math.sqrt(distSq);
            float distFactor = 1.0F - 0.55F * Mth.clamp(dist / NukeConstants.WARN_RADIUS, 0.0F, 1.0F);
            float pulse = 0.9F + 0.1F * Mth.sin(time * 0.55F + (b.seed & 0xFFFF));
            heat = Math.max(heat, timeIn * sustain * distFactor * pulse);
        }
        if (heat > 0.005F) {
            renderRadiationFilter(graphics, width, height, Mth.clamp(heat, 0.0F, 1.0F), time);
        }

        float flash = 0.0F;
        for (Blast b : BLASTS) {
            if (!b.dimension.equals(dim)) {
                continue;
            }
            float age = b.age + partial;
            if (age >= FLASH_TICKS) {
                continue;
            }
            double dist = Math.sqrt(player.distanceToSqr(b.x, b.y, b.z));
            if (dist > NukeConstants.OBSERVE_RADIUS) {
                continue;
            }
            float timeFactor = 1.0F - age / (float) FLASH_TICKS;
            float distFactor = 1.0F - (float) (dist / (NukeConstants.OBSERVE_RADIUS + 64.0F));
            flash = Math.max(flash, timeFactor * Mth.clamp(distFactor, 0.0F, 1.0F));
        }
        if (flash > 0.01F) {
            int alpha = (int) (Mth.clamp(flash, 0.0F, 1.0F) * 190.0F);
            graphics.fill(0, 0, width, height, (alpha << 24) | 0xF4EAFF);
        }

        // 3) 落地前：距爆心 160 格内，屏幕中央闪烁红色 WARN!!!（无背景底色）。
        boolean warn = false;
        for (Strike s : STRIKES) {
            if (s.remaining > 0 && s.dimension.equals(dim)
                    && player.distanceToSqr(s.x, s.y, s.z) <= warnLimitSq) {
                warn = true;
                break;
            }
        }
        if (warn) {
            float pulse = 0.5F + 0.5F * Mth.sin(time * 0.85F);
            int alpha = (int) (105.0F + 150.0F * pulse);
            int color = (alpha << 24) | 0xFF2626;
            // 旧 PoseStack push/translate/scale/pop → 目标 Matrix3x2fStack pushMatrix/translate/scale/popMatrix。
            graphics.pose().pushMatrix();
            graphics.pose().translate(width / 2.0F, height / 2.0F - 14.0F);
            float scale = 4.0F + 0.3F * pulse;
            graphics.pose().scale(scale, scale);
            String text = "WARN!!!";
            int tw = mc.font.width(text);
            graphics.text(mc.font, text, -tw / 2, 0, color, true);
            graphics.pose().popMatrix();
        }
    }

    // ── 程序化蘑菇云占位渲染 ───────────────────────────────────────────────

    /**
     * 湮灭辐射滤镜（多层屏幕后处理，纯 2D 绘制，无额外 shader 开销）：
     * ① 紫色↔品红缓慢呼吸的基础染色；② 四边向内渐隐的紫红/靛紫暗角；③ 顶底边缘脉冲色散细带（品红/冷青）；
     * ④ 自上而下扫掠的柔和能量带（~1.2s 一趟）；⑤ 向上飘散的紫/粉/青/白辐射星屑。所有周期都压在约 6 秒的滤镜寿命内，整体强度由 heat 驱动并随伤害结束淡出。
     */
    private static void renderRadiationFilter(GuiGraphicsExtractor g, int w, int h, float heat, float time) {
        // ① 基础染色：颜色在深紫与亮品红之间缓慢漂移，并整体提亮
        int baseRgb = mix(0x7A2BFF, 0xD24DFF, 0.5F + 0.5F * Mth.sin(time * 2.6F));   // 周期≈2.4s
        int baseA = (int) (heat * (116.0F + 16.0F * Mth.sin(time * 3.6F)));          // 周期≈1.75s 呼吸（幅度降低）
        g.fill(0, 0, w, h, (baseA << 24) | baseRgb);

        // ② 暗角：上缘亮品紫、下缘深靛紫（竖向渐变），左右两侧用细条带逼近横向渐变
        int aEdge = (int) (heat * 195.0F);
        int topH = Math.max(24, (int) (h * 0.36F));
        g.fillGradient(0, 0, w, topH, (aEdge << 24) | 0xC24CFF, 0x00C24CFF);
        int botY = (int) (h * 0.60F);
        g.fillGradient(0, botY, w, h, 0x00422BD8, ((int) (heat * 205.0F) << 24) | 0x6A2BE6);
        int sideW = Math.max(30, (int) (w * 0.27F));
        int strips = 22;
        for (int i = 0; i < strips; i++) {
            float t = i / (float) (strips - 1);
            int a = (int) (heat * 165.0F * (1.0F - t) * (1.0F - t));
            if (a <= 0) continue;
            int x0 = i * sideW / strips, x1 = (i + 1) * sideW / strips;
            g.fill(x0, 0, x1, h, (a << 24) | 0xD24DFF);
            g.fill(w - x1, 0, w - x0, h, (a << 24) | 0x8A5CFF);
        }

        // ③ 边缘色散细带：上方品红、下方冷青，随心跳脉冲
        float beat = 0.5F + 0.5F * Mth.sin(time * 4.4F);                              // 周期≈1.43s 心跳
        int fringeH = Math.max(10, (int) (h * 0.085F));
        int fa = (int) (heat * (50.0F + 60.0F * beat));
        g.fillGradient(0, 0, w, fringeH, (fa << 24) | 0xFF86EC, 0x00FF86EC);
        g.fillGradient(0, h - fringeH, w, h, 0x0082ECFF, ((int) (heat * (45.0F + 55.0F * beat)) << 24) | 0x82ECFF);

        // ④ 自上而下扫掠的等离子能浪（柔和亮带）
        float sweep = (time * 0.85F) % 1.0F;                                          // 每≈1.18s 扫过一次，6s 内约 5 趟
        int bandY = (int) (sweep * (h + 140)) - 70;
        for (int k = -5; k <= 5; k++) {
            int y0 = bandY + k * 9;
            if (y0 + 10 < 0 || y0 > h) continue;
            float fall = 1.0F - Math.abs(k) / 6.0F;
            int a = (int) (heat * (26.0F + 20.0F * beat) * fall);
            if (a > 0) g.fill(0, y0, w, y0 + 10, (a << 24) | 0xF2D8FF);
        }

        // ⑤ 向上漂移的辐射星屑（紫 / 粉 / 青 / 白）
        long fxSeed = 0x51A7C0DEL;
        for (int i = 0; i < 78; i++) {
            float h1 = hash(fxSeed, i, 301), h2 = hash(fxSeed, i, 302), h3 = hash(fxSeed, i, 303);
            float speed = 2.6F + 8.0F * h2;     // px/tick：一次滤镜内可上升 300+ px
            float y = (float) ((h + 60.0F - ((time * speed + h1 * (h + 60.0F)) % (h + 60.0F))) - 30.0F);
            float x = h2 * w + Mth.sin(time * 0.17F + i * 1.7F) * (10.0F + 22.0F * h3);   // 横向摆动周期≈1.85s
            int size = 1 + (int) (h3 * 2.9F);
            float twinkle = 0.84F + 0.16F * Mth.sin(time * 0.42F + i * 2.3F);   // 闪烁周期≈0.75s，明暗幅度 ±16%（原 ±45%）
            int a = (int) (heat * (95.0F + 115.0F * h1) * twinkle);
            if (a <= 4) continue;
            int col = switch (i % 6) { case 0 -> 0xFFFFFF; case 1 -> 0xFF8CF2; case 2 -> 0x8CE8FF; case 3 -> 0xFFC46B; default -> 0xDCA6FF; };
            g.fill((int) x, (int) y, (int) x + size, (int) y + size, (Math.min(255, a) << 24) | col);
            if (size >= 3) {
                int hx = (int) x + size / 2;
                g.fill(hx, (int) y - 2, hx + 1, (int) y + size + 2, (Math.min(255, a / 2) << 24) | col);
                g.fill((int) x - 2, (int) y + size / 2, (int) x + size + 2, (int) y + size / 2 + 1, (Math.min(255, a / 2) << 24) | col);
            }
        }
    }

    /** 模组总线事件：把两条私有管线登记进目标的着色器预编译集合，否则自建 RenderType 无法取到已编译管线。 */
    @SubscribeEvent
    public static void onRegisterRenderPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(NUKE_SMOKE_PIPELINE);
        event.registerPipeline(NUKE_GLOW_PIPELINE);
    }

    /**
     * 目标 26 世界渲染入口：旧 {@code onRenderLevelStage(RenderLevelStageEvent)} 在 AFTER_PARTICLES 阶段用
     * MultiBufferSource 立即构建并 endBatch；目标 {@link RenderLevelStageEvent} 已变为无收集器/缓冲源的阶段通知
     * （NeoForge 文档明确要求自定义几何改用 {@link SubmitCustomGeometryEvent} + {@link SubmitNodeCollector}）。
     * 这里在每帧提交阶段把烟尘与辉光顶点写入收集器，随后由目标在 translucency 特性阶段各绘制一批。
     *
     * <p>顺序：烟尘提交到 order(0)、辉光提交到 order(1)，由目标按 order 升序绘制，保持旧的“先烟后光”两趟顺序。
     * 与旧 AFTER_PARTICLES 的差异：目标自定义几何在 renderTranslucentFeatures 内绘制，早于半透明地形/粒子。</p>
     */
    @SubscribeEvent
    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        if (BLASTS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Identifier dim = level.dimension().identifier();
        boolean any = false;
        for (Blast b : BLASTS) {
            if (b.dimension.equals(dim)) {
                any = true;
                break;
            }
        }
        if (!any) {
            return;
        }
        CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
        if (!camera.initialized) {
            return;
        }
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 cam = camera.pos;
        Quaternionf rot = camera.orientation;
        // 旧代码在 PoseStack 上 mulPose(camera.rotation()) 让公告板正对镜头；目标矩阵由管线统一提供相机视图，
        // 因此改为把相机朝向的右/上轴直接作用到顶点的世界偏移上（等价于 rot * (rx, ry, 0)）。
        Vector3f right = rot.transform(new Vector3f(1.0F, 0.0F, 0.0F));
        Vector3f up = rot.transform(new Vector3f(0.0F, 1.0F, 0.0F));
        SubmitNodeCollector collector = event.getSubmitNodeCollector();
        PoseStack pose = event.getPoseStack();

        // 烟尘与火光必须分两趟各自成批；不同 RenderType 在同一节点集合内按哈希顺序绘制，故分 order 保证先后。
        OrderedSubmitNodeCollector smoke = collector.order(0);
        for (Blast b : BLASTS) {
            if (!b.dimension.equals(dim)) {
                continue;
            }
            float age = b.age + partial;
            float t = age / 20.0F;
            if (t > BLAST_DURATION_TICKS / 20.0F) {
                continue;
            }
            pose.pushPose();
            pose.translate((float) (b.x - cam.x), (float) (b.y - cam.y), (float) (b.z - cam.z));
            smoke.submitCustomGeometry(pose, NUKE_SMOKE, (vertexPose, vc) -> renderCloud(vertexPose, vc, right, up, b, t, false));
            pose.popPose();
        }

        OrderedSubmitNodeCollector glow = collector.order(1);
        for (Blast b : BLASTS) {
            if (!b.dimension.equals(dim)) {
                continue;
            }
            float age = b.age + partial;
            float t = age / 20.0F;
            if (t > BLAST_DURATION_TICKS / 20.0F) {
                continue;
            }
            pose.pushPose();
            pose.translate((float) (b.x - cam.x), (float) (b.y - cam.y), (float) (b.z - cam.z));
            glow.submitCustomGeometry(pose, NUKE_GLOW, (vertexPose, vc) -> renderCloud(vertexPose, vc, right, up, b, t, true));
            pose.popPose();
        }
    }

    /**
     * 方案A 重写的湮灭云：贴图化柔光公告板 + 湮灭主题造型。
     * 层次：① 吸积盘（双旋臂绕白炽核心）② 双螺旋上升的紫电浆烟柱 ③ 顶盖旋涡星云 + 中心吸积眼
     * ④ 沿旋臂飞散的等离子星屑 ⑤ 贴地冷钢蓝星尘环 ⑥ 五圈错开扩散的细密同心冲击波。
     * 时间轴与外部闪光/震屏/伤害结算不变。{@code pose} 已在提交前平移到相对相机的爆心位置。
     */
    private static void renderCloud(PoseStack.Pose pose, VertexConsumer vc, Vector3f right, Vector3f up,
                                    Blast b, float t, boolean glowPass) {
        long seed = b.seed;
        float fadeOut = 1.0F - Mth.clamp((t - 8.0F) / 5.0F, 0.0F, 1.0F);
        if (fadeOut <= 0.005F) {
            return;
        }
        float rise = smooth(Mth.clamp(t / 4.2F, 0.0F, 1.0F));
        float capY = 26.0F + 46.0F * rise;
        float capR = 12.0F + 52.0F * smooth(Mth.clamp(t / 4.0F, 0.0F, 1.0F));
        double bx = b.x, by = b.y, bz = b.z;

        // ① 白炽核心 + 吸积盘（发光层，早期出现）
        float fireFade = 1.0F - Mth.clamp((t - 2.2F) / 3.8F, 0.0F, 1.0F);
        if (glowPass && fireFade > 0.01F) {
            float diskT = smooth(Mth.clamp(t / 1.8F, 0.0F, 1.0F));
            for (int i = 0; i < 8; i++) {
                float h1 = hash(seed, i, 101), h2 = hash(seed, i, 102), h3 = hash(seed, i, 103);
                float a = h1 * 6.2831855F;
                float rad = h2 * 10.0F * diskT;
                int col = i % 3 == 0 ? 0xFFFFFF : (i % 3 == 1 ? 0xFFF0FF : 0xE8C8FF);
                double px = bx + Mth.cos(a) * rad;
                double pz = bz + Mth.sin(a) * rad;
                double py = by + 9.0F + (h3 - 0.5F) * 8.0F;
                puff(pose, vc, right, up, bx, by, bz, px, py, pz, 13.0F + 9.0F * h3, col, (int) (200.0F * fireFade));
            }
            float diskR = 8.0F + 58.0F * diskT;
            for (int arm = 0; arm < 2; arm++) {
                for (int i = 0; i < 22; i++) {
                    float s = (i + 0.5F) / 22.0F;
                    float h1 = hash(seed, i, 110 + arm * 17), h2 = hash(seed, i, 120 + arm * 17);
                    float spin = arm == 0 ? t * 0.9F : -t * 0.75F;
                    float ang = arm * 3.1415927F + s * 8.4F + spin + (h1 - 0.5F) * 0.25F;
                    float rr = 5.0F + diskR * s * (0.85F + 0.2F * h2);
                    double px = bx + Mth.cos(ang) * rr;
                    double pz = bz + Mth.sin(ang) * rr * 0.72F;
                    double py = by + 10.0F + 13.0F * diskT + Mth.sin(ang + t * 2.0F) * 2.2F + (h2 - 0.5F) * 3.0F;
                    int col = mix(0xFFFFFF, 0xE2A6FF, Mth.clamp(s * 1.3F, 0.0F, 1.0F));
                    col = mix(col, 0xB56CFF, Mth.clamp((s - 0.55F) * 1.8F, 0.0F, 1.0F));
                    int alpha = (int) (fireFade * (155.0F + 60.0F * h1) * (1.0F - 0.35F * s));
                    puff(pose, vc, right, up, bx, by, bz, px, py, pz, 5.0F + 7.5F * s, col, alpha);
                }
            }
        }

        // ② 双螺旋上升烟柱（烟雾层：底部紫电浆 → 顶部冷钢蓝星云）
        float stemTop = capY - 12.0F;
        if (!glowPass && t > 0.3F && stemTop > 4.0F) {
            float stemAppear = smooth(Mth.clamp((t - 0.3F) / 2.0F, 0.0F, 1.0F));
            for (int arm = 0; arm < 2; arm++) {
                for (int i = 0; i < 30; i++) {
                    float s = (i + 0.5F) / 30.0F;
                    float h1 = hash(seed, i, 130 + arm * 19), h2 = hash(seed, i, 140 + arm * 19), h3 = hash(seed, i, 150 + arm * 19);
                    float a = arm * 3.1415927F + s * 7.6F + t * 0.45F + (h1 - 0.5F) * 0.5F;
                    float rad = (6.0F + 17.0F * s) * stemAppear * (0.6F + 0.5F * h2);
                    double px = bx + Mth.cos(a) * rad;
                    double pz = bz + Mth.sin(a) * rad;
                    double py = by + 3.0F + s * stemTop * stemAppear + (h3 - 0.5F) * 5.0F;
                    float r = (8.0F + 10.0F * s) * (0.7F + 0.55F * h3);
                    int col = mix(0x7A3BD0, 0x34457A, Mth.clamp(s * 0.9F + t / 13.0F, 0.0F, 1.0F));
                    col = mix(col, 0x6B2FC4, (1.0F - s) * 0.35F);
                    int alpha = (int) (fadeOut * (72.0F + 62.0F * h2) * stemAppear);
                    puff(pose, vc, right, up, bx, by, bz, px, py, pz, r, col, alpha);
                }
            }
        }

        // ③ 顶盖旋涡星云（两条对数旋臂）+ 中心吸积眼
        if (t > 0.7F) {
            float capAppear = smooth(Mth.clamp((t - 0.7F) / 1.8F, 0.0F, 1.0F));
            if (!glowPass) {
                for (int arm = 0; arm < 2; arm++) {
                    for (int i = 0; i < 36; i++) {
                        float s = (i + 0.5F) / 36.0F;
                        float h1 = hash(seed, i, 160 + arm * 23), h2 = hash(seed, i, 170 + arm * 23), h3 = hash(seed, i, 180 + arm * 23);
                        float ang = arm * 3.1415927F + s * 9.2F + t * 0.16F + (h1 - 0.5F) * 0.35F;
                        float domeK = Mth.clamp(1.0F - s * s, 0.0F, 1.0F);
                        float rad = (5.0F + capR * 0.98F * s) * capAppear * (0.82F + 0.26F * h2);
                        double px = bx + Mth.cos(ang) * rad;
                        double pz = bz + Mth.sin(ang) * rad;
                        double py = by + capY + Math.sqrt(domeK) * capR * 0.26F + (h3 - 0.5F) * 9.0F;
                        float r = (8.0F + 11.0F * (capR / 64.0F)) * (0.68F + 0.6F * h3);
                        int col = mix(mix(0x6B2FC4, 0xC77DFF, h1), mix(0x2B3560, 0x5F78B0, h2), Mth.clamp(s * 0.95F + (t - 1.2F) / 5.0F, 0.0F, 1.0F));
                        int alpha = (int) (fadeOut * (78.0F + 66.0F * h2) * capAppear);
                        puff(pose, vc, right, up, bx, by, bz, px, py, pz, r, col, alpha);
                    }
                }
            }
            float capGlow = (1.0F - Mth.clamp((t - 1.0F) / 4.0F, 0.0F, 1.0F)) * capAppear;
            if (glowPass && capGlow > 0.01F) {
                for (int i = 0; i < 20; i++) {
                    float h1 = hash(seed, i, 190), h2 = hash(seed, i, 191);
                    float ang = i * 0.46F + t * 0.9F * (i % 2 == 0 ? 1.0F : -1.0F) + h1 * 0.4F;
                    float rad = (0.14F + 0.44F * ((i % 9) / 8.0F)) * capR * capAppear * (0.85F + 0.25F * h2);
                    double px = bx + Mth.cos(ang) * rad;
                    double pz = bz + Mth.sin(ang) * rad;
                    double py = by + capY - 2.0F - rad * 0.10F + (h1 - 0.5F) * 3.0F;
                    int col = i % 4 == 0 ? 0xFFFFFF : (i % 4 == 1 ? 0xF2C4FF : (i % 4 == 2 ? 0xD98CFF : 0xBE5CFF));
                    int alpha = (int) (160.0F * capGlow * (0.65F + 0.35F * h2));
                    puff(pose, vc, right, up, bx, by, bz, px, py, pz, 12.0F + 9.0F * h1, col, alpha);
                }
            }
        }

        // ④ 沿旋臂飞散的等离子星屑（发光层）
        if (glowPass && t > 0.35F && t < 9.5F) {
            float sparkFade = fadeOut * (1.0F - Mth.clamp((t - 7.2F) / 2.3F, 0.0F, 1.0F));
            for (int i = 0; i < 34; i++) {
                float h1 = hash(seed, i, 201), h2 = hash(seed, i, 202), h3 = hash(seed, i, 203);
                float s = (h1 + (t * 0.09F) * (0.6F + 0.6F * h2)) % 1.0F;
                int arm = i & 1;
                float ang = arm * 3.1415927F + s * 8.0F + t * 0.42F + (h3 - 0.5F) * 0.6F;
                float rad = (6.0F + 30.0F * s) * (0.5F + 0.7F * h2);
                double px = bx + Mth.cos(ang) * rad;
                double pz = bz + Mth.sin(ang) * rad;
                double py = by + 4.0F + s * (capY - 8.0F) + (h3 - 0.5F) * 8.0F;
                int col = h3 > 0.7F ? 0xFFFFFF : (h3 > 0.35F ? 0xE2C4FF : 0xD98CFF);
                int alpha = (int) (sparkFade * (110.0F + 110.0F * h2) * (1.0F - 0.5F * s));
                puff(pose, vc, right, up, bx, by, bz, px, py, pz, 2.4F + 4.6F * h3, col, alpha);
            }
        }

        // ⑤ 贴地冷钢蓝星尘环（烟雾层）
        float ringLife = 1.0F - Mth.clamp((t - 1.8F) / 6.5F, 0.0F, 1.0F);
        if (!glowPass && t > 0.15F && ringLife > 0.01F) {
            float ringT = smooth(Mth.clamp((t - 0.15F) / 4.0F, 0.0F, 1.0F));
            float ringR = 10.0F + 102.0F * ringT;
            for (int i = 0; i < 32; i++) {
                float h1 = hash(seed, i, 211), h2 = hash(seed, i, 212), h3 = hash(seed, i, 213);
                float a = i * 2.3999632F + (h1 - 0.5F) * 0.3F + t * 0.05F;
                float rr = ringR + (h2 - 0.5F) * 12.0F;
                double px = bx + Mth.cos(a) * rr;
                double pz = bz + Mth.sin(a) * rr;
                double py = by + 2.0F + h3 * 7.0F;
                float r = (9.0F + 9.0F * ringT) * (0.65F + 0.6F * h2);
                int col = mix(0x34457A, 0x7A90C8, h1);
                int alpha = (int) (ringLife * (50.0F + 60.0F * h2));
                puff(pose, vc, right, up, bx, by, bz, px, py, pz, r, col, alpha);
            }
        }

        // ⑥ 五圈错开扩散的细密同心冲击波（发光层：越外圈越细越淡）
        if (glowPass && t > 0.10F && t < 3.0F) {
            int seg = 36;
            for (int ring = 0; ring < 3; ring++) {
                float rt = (t - 0.10F - ring * 0.13F) / 2.15F;
                if (rt <= 0.0F || rt >= 1.0F) {
                    continue;
                }
                float sr = 8.0F + (112.0F - ring * 6.0F) * smooth(rt);
                float aFade = (1.0F - rt) * (1.0F - rt) * (1.0F - ring * 0.14F);
                int col = ring % 2 == 0 ? 0xF2FBFF : 0xB9E6FF;
                float pr = Math.max(2.4F, 3.4F + 2.6F * (1.0F - rt) - ring * 0.3F);
                for (int i = 0; i < seg; i++) {
                    float a = (float) (Math.PI * 2.0 * i / seg) + ring * 0.37F;
                    double px = bx + Mth.cos(a) * sr;
                    double pz = bz + Mth.sin(a) * sr;
                    int segAlpha = (int) Mth.clamp(aFade * (95.0F + 55.0F * (1.0F - rt)), 0.0F, 235.0F);
                    puff(pose, vc, right, up, bx, by, bz, px, by + 1.2F + ring * 0.4F, pz, pr, col, segAlpha);
                }
            }
        }
    }

    /**
     * 方案A：带 UV 的柔光公告板。每片 puff 是一个正对镜头的四边形，从 4×4 图集里按世界坐标
     * 确定性挑选图块并随机旋转；贴图提供径向软衰减与内部云絮/丝状细节，顶点色负责染色与透明度。
     *
     * <p>位置构造与旧目标等价：旧代码为 translate(world - cam) · mulPose(cameraRotation) · (rx, ry, 0)；
     * 现在 pose 只含 translate(blastCenter - cam)，顶点本地坐标为 (world - blastCenter) + rot·(rx, ry, 0)。
     * 哈希仍以世界坐标计算，因此图块选择/随机角与原实现逐 puff 一致。</p>
     */
    private static void puff(PoseStack.Pose pose, VertexConsumer vc, Vector3f right, Vector3f up,
                             double bx, double by, double bz,
                             double worldX, double worldY, double worldZ, float radius, int rgb, int alpha) {
        if (alpha <= 0 || radius <= 0.0F) {
            return;
        }
        int r = (rgb >> 16) & 255;
        int g = (rgb >> 8) & 255;
        int b = rgb & 255;
        int a = Mth.clamp(alpha, 0, 255);
        long h = Double.doubleToLongBits(worldX) * 0x9E3779B97F4A7C15L
                ^ Double.doubleToLongBits(worldY) * 0xC2B2AE3D27D4EB4FL
                ^ Double.doubleToLongBits(worldZ) * 0x94D049BB133111EBL
                ^ ((long) rgb) * 0xBF58476D1CE4E5B9L ^ ((long) a << 17);
        h ^= (h >>> 33);
        h *= 0xFF51AFD7ED558CCDL;
        h ^= (h >>> 33);
        int tile = (int) Math.floorMod(h, 16L);
        float ang = ((h >>> 11) & 1023L) / 1024.0F * 6.2831855F;
        float ca = Mth.cos(ang), sa = Mth.sin(ang);
        float ts = 0.25F;
        float u0 = (tile & 3) * ts, v0 = ((tile >> 2) & 3) * ts;
        // 四个角：左下、右下、右上、左上（相机朝向平面内绕中心旋转）
        float[] cx = {-1.0F, 1.0F, 1.0F, -1.0F};
        float[] cy = {-1.0F, -1.0F, 1.0F, 1.0F};
        float[] uu = {u0, u0 + ts, u0 + ts, u0};
        float[] vv = {v0 + ts, v0 + ts, v0, v0};
        float dx = (float) (worldX - bx);
        float dy = (float) (worldY - by);
        float dz = (float) (worldZ - bz);
        for (int i = 0; i < 4; i++) {
            float lx = cx[i] * radius, ly = cy[i] * radius;
            float rx = lx * ca - ly * sa;
            float ry = lx * sa + ly * ca;
            float ox = right.x * rx + up.x * ry;
            float oy = right.y * rx + up.y * ry;
            float oz = right.z * rx + up.z * ry;
            vc.addVertex(pose, dx + ox, dy + oy, dz + oz).setColor(r, g, b, a).setUv(uu[i], vv[i]);
        }
    }

    private static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        int r = (int) (ar + (br - ar) * t);
        int g = (int) (ag + (bg - ag) * t);
        int bl = (int) (ab + (bb - ab) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    private static float hash(long seed, int i, int salt) {
        long z = seed + i * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= z >>> 31;
        return (z >>> 40) / (float) (1 << 24);
    }

    private static final class Strike {
        final Identifier dimension;
        final double x, y, z;
        int remaining;

        Strike(Identifier dimension, double x, double y, double z, int remaining) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.remaining = remaining;
        }
    }

    private static final class Blast {
        final Identifier dimension;
        final double x, y, z;
        final long seed;
        int age;
        boolean damageActive = true;
        int damageFadeTicks;

        Blast(Identifier dimension, double x, double y, double z, long seed) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.seed = seed;
        }
    }
}
