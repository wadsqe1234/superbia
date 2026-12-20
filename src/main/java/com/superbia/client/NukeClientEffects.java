package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.Superbia;
import com.superbia.bomb.NukeConstants;
import com.superbia.bomb.NukeDamageEndPayload;
import com.superbia.bomb.NukeDetonatePayload;
import com.superbia.bomb.NukeStrikePayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 湮灭弹客户端表现：落地前 160 格内的闪烁红色 WARN、引爆闪光与镜头震动，
 * 以及 128 格范围的程序化蘑菇云占位特效（只渲染，不参与服务端结算）。
 */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class NukeClientEffects {
    private NukeClientEffects() {}

    private static final ResourceLocation OVERLAY_ID =
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "nuke_overlay");
    private static final int BLAST_DURATION_TICKS = 260;
    private static final int FLASH_TICKS = 12;
    private static final int SHAKE_TICKS = 60;
    private static final float SHAKE_MAX_DEGREES = 6.2F;
    private static final int HEAT_OVERLAY_ALPHA = 90;
    /** 收到服务端 damage-end 后橙色滤镜淡出的 tick 数。 */
    private static final int DAMAGE_FADE_TICKS = 18;
    /** 客户端兜底：即使未收到结束包也不会无限保留橙色滤镜（大于服务端发现上限 1200 + 最后一段 127 tick）。 */
    private static final int DAMAGE_OVERLAY_SAFETY_TICKS = 1400;

    private static final List<Strike> STRIKES = new ArrayList<>();
    private static final List<Blast> BLASTS = new ArrayList<>();
    private static ResourceLocation shakeDimension;
    private static int shakeTicks;
    private static float shakeSeed;

    public static void onStrike(NukeStrikePayload payload) {
        STRIKES.add(new Strike(payload.dimension(), payload.x(), payload.y(), payload.z(), payload.fuseTicks()));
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
        ResourceLocation dim = level.dimension().location();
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
        ResourceLocation dim = level.dimension().location();
        BLASTS.add(new Blast(dim, payload.x(), payload.y(), payload.z(), payload.seed()));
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
        ResourceLocation dim = level.dimension().location();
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
                || !level.dimension().location().equals(shakeDimension)) {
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

    private static void renderGui(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            return;
        }
        ResourceLocation dim = level.dimension().location();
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
            int alpha = (int) (Mth.clamp(heat, 0.0F, 1.0F) * HEAT_OVERLAY_ALPHA);
            graphics.fill(0, 0, width, height, (alpha << 24) | 0xFF6A0E);
        }

        // 2) 引爆瞬间的屏幕闪光（随距离与时间衰减）。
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
            graphics.fill(0, 0, width, height, (alpha << 24) | 0xFFF2DC);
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
            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(width / 2.0F, height / 2.0F - 14.0F, 0.0F);
            float scale = 4.0F + 0.3F * pulse;
            pose.scale(scale, scale, 1.0F);
            String text = "WARN!!!";
            int tw = mc.font.width(text);
            graphics.drawString(mc.font, text, -tw / 2, 0, color, true);
            pose.popPose();
        }
    }

    // ── 程序化蘑菇云占位渲染 ───────────────────────────────────────────────

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || BLASTS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        ResourceLocation dim = level.dimension().location();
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
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        Quaternionf rot = event.getCamera().rotation();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // 自定义 RenderType 共用共享缓冲，同一时刻只能构建一种；烟尘与火光必须分两趟各自 endBatch。
        VertexConsumer smoke = buffers.getBuffer(SuperbiaRenderTypes.DARK_SHIELD_FILM);
        for (Blast b : BLASTS) {
            if (!b.dimension.equals(dim)) {
                continue;
            }
            float age = b.age + partial;
            float t = age / 20.0F;
            if (t > BLAST_DURATION_TICKS / 20.0F) {
                continue;
            }
            renderCloud(pose, smoke, cam, rot, b, t, false);
        }
        buffers.endBatch(SuperbiaRenderTypes.DARK_SHIELD_FILM);

        VertexConsumer glow = buffers.getBuffer(SuperbiaRenderTypes.BLACKHOLE_GLOW);
        for (Blast b : BLASTS) {
            if (!b.dimension.equals(dim)) {
                continue;
            }
            float age = b.age + partial;
            float t = age / 20.0F;
            if (t > BLAST_DURATION_TICKS / 20.0F) {
                continue;
            }
            renderCloud(pose, glow, cam, rot, b, t, true);
        }
        buffers.endBatch(SuperbiaRenderTypes.BLACKHOLE_GLOW);
    }

    private static void renderCloud(PoseStack pose, VertexConsumer vc, Vec3 cam, Quaternionf rot,
                                    Blast b, float t, boolean glowPass) {
        long seed = b.seed;
        float fadeOut = 1.0F - Mth.clamp((t - 6.5F) / 6.0F, 0.0F, 1.0F);
        if (fadeOut <= 0.005F) {
            return;
        }
        float rise = smooth(Mth.clamp(t / 4.2F, 0.0F, 1.0F));
        float capY = 28.0F + 52.0F * rise;
        float capR = 10.0F + 56.0F * smooth(Mth.clamp(t / 4.8F, 0.0F, 1.0F));

        // 1) 上升的火球（加色发光）。
        float fireFade = 1.0F - Mth.clamp((t - 1.6F) / 3.2F, 0.0F, 1.0F);
        if (glowPass && fireFade > 0.01F) {
            float ballT = Mth.clamp(t / 2.6F, 0.0F, 1.0F);
            float ballR = (8.0F + 34.0F * smooth(ballT)) * (1.0F - 0.28F * Mth.clamp((t - 2.6F) / 2.2F, 0.0F, 1.0F));
            float ballY = 8.0F + 30.0F * smooth(Mth.clamp(t / 3.0F, 0.0F, 1.0F));
            for (int i = 0; i < 32; i++) {
                float h1 = hash(seed, i, 1);
                float h2 = hash(seed, i, 2);
                float h3 = hash(seed, i, 3);
                float h4 = hash(seed, i, 4);
                float a = h1 * 6.2831855F;
                float rad = (float) Math.sqrt(h2) * ballR * 0.82F;
                double px = b.x + Mth.cos(a) * rad;
                double pz = b.z + Mth.sin(a) * rad;
                double py = b.y + ballY + (h3 - 0.35F) * ballR * 0.9F + (h4 - 0.5F) * 4.0F;
                float r = ballR * (0.42F + 0.30F * h4);
                int col = h3 > 0.55F ? 0xFFF3C4 : (h3 > 0.28F ? 0xFFB43C : 0xFF6B1E);
                int alpha = (int) (fireFade * (120 + 80 * h2));
                puff(pose, vc, cam, rot, px, py, pz, r * 1.15F, col, alpha / 2, 8);
                puff(pose, vc, cam, rot, px, py, pz, r * 0.68F, col, alpha, 8);
            }
        }

        // 2) 蘑菇柱（烟尘）。
        float stemTop = capY - 14.0F;
        if (!glowPass && t > 0.35F && stemTop > 4.0F) {
            float stemAppear = smooth(Mth.clamp((t - 0.35F) / 2.0F, 0.0F, 1.0F));
            for (int i = 0; i < 26; i++) {
                float s = i / 25.0F;
                float h1 = hash(seed, i, 11);
                float h2 = hash(seed, i, 12);
                float h3 = hash(seed, i, 13);
                float a = h1 * 6.2831855F + s * 1.7F + t * 0.15F;
                float rad = (5.0F + 12.0F * s) * stemAppear * (0.55F + 0.5F * h2);
                double px = b.x + Mth.cos(a) * rad;
                double pz = b.z + Mth.sin(a) * rad;
                double py = b.y + 4.0F + s * stemTop * stemAppear + (h3 - 0.5F) * 5.0F;
                float r = (8.0F + 8.0F * s) * (0.65F + 0.5F * h3);
                int col = mix(0x8A5A3C, 0x4E4A52, Mth.clamp(s + t / 9.0F, 0.0F, 1.0F));
                int alpha = (int) (fadeOut * (70 + 65 * h2) * stemAppear);
                puff(pose, vc, cam, rot, px, py, pz, r, col, alpha, 8);
            }
        }

        // 3) 伞盖（烟尘 + 早期底部火光）。
        if (t > 0.8F) {
            float capAppear = smooth(Mth.clamp((t - 0.8F) / 1.8F, 0.0F, 1.0F));
            if (!glowPass) {
            for (int i = 0; i < 56; i++) {
                float h1 = hash(seed, i, 21);
                float h2 = hash(seed, i, 22);
                float h3 = hash(seed, i, 23);
                float h4 = hash(seed, i, 24);
                float a = i * 2.3999632F + (h1 - 0.5F) * 0.8F + seed * 0.00001F;
                float rad = (float) Math.sqrt(h2) * capR * capAppear;
                float dome = (float) Math.sqrt(Math.max(0.0F, 1.0F - (rad / Math.max(1.0F, capR)) * (rad / Math.max(1.0F, capR))));
                double px = b.x + Mth.cos(a) * rad;
                double pz = b.z + Mth.sin(a) * rad;
                double py = b.y + capY + dome * capR * 0.36F + (h3 - 0.5F) * 9.0F;
                float r = (8.0F + 11.0F * (capR / 66.0F)) * (0.7F + 0.6F * h4);
                int warm = mix(0xA65A2C, 0xC98A42, h3);
                int col = mix(warm, mix(0x56515C, 0x918C98, h3), Mth.clamp((t - 1.2F) / 3.0F, 0.0F, 1.0F));
                int alpha = (int) (fadeOut * (78 + 70 * h2) * capAppear);
                puff(pose, vc, cam, rot, px, py, pz, r, col, alpha, 8);
            }
            }
            // 伞盖下方的橙红火光，早期明显，随后退去。
            float capGlow = (1.0F - Mth.clamp((t - 1.0F) / 3.0F, 0.0F, 1.0F)) * capAppear;
            if (glowPass && capGlow > 0.01F) {
                for (int i = 0; i < 18; i++) {
                    float h1 = hash(seed, i, 31);
                    float h2 = hash(seed, i, 32);
                    float a = h1 * 6.2831855F;
                    float rad = (0.25F + 0.55F * h2) * capR * capAppear;
                    double px = b.x + Mth.cos(a) * rad;
                    double pz = b.z + Mth.sin(a) * rad;
                    double py = b.y + capY - 4.0F - domeFactor(rad, capR) * 3.0F;
                    int col = h2 > 0.5F ? 0xFFB040 : 0xFF7A22;
                    puff(pose, vc, cam, rot, px, py, pz, 14.0F + 10.0F * h1, col,
                            (int) (150.0F * capGlow), 8);
                }
            }
        }

        // 4) 贴地扩散的尘环与冲击波光环。
        float ringLife = 1.0F - Mth.clamp((t - 2.0F) / 6.5F, 0.0F, 1.0F);
        if (t > 0.2F && ringLife > 0.01F) {
            float ringT = smooth(Mth.clamp((t - 0.2F) / 4.0F, 0.0F, 1.0F));
            float ringR = 10.0F + 100.0F * ringT;
            if (!glowPass) {
            for (int i = 0; i < 34; i++) {
                float h1 = hash(seed, i, 41);
                float h2 = hash(seed, i, 42);
                float a = i * 2.3999632F * 1.2F + (h1 - 0.5F) * 0.4F;
                float rr = ringR + (h2 - 0.5F) * 14.0F;
                double px = b.x + Mth.cos(a) * rr;
                double pz = b.z + Mth.sin(a) * rr;
                double py = b.y + 2.0F + h1 * 6.0F;
                float r = (8.0F + 7.0F * ringT) * (0.7F + 0.6F * h2);
                int col = mix(0x6F6358, 0x8C837D, h1);
                int alpha = (int) (ringLife * (55.0F + 55.0F * h2));
                puff(pose, vc, cam, rot, px, py, pz, r, col, alpha, 8);
            }
            }
            float shock = 1.0F - Mth.clamp(t / 2.4F, 0.0F, 1.0F);
            if (glowPass && shock > 0.01F) {
                float sr = 8.0F + 108.0F * smooth(Mth.clamp(t / 2.4F, 0.0F, 1.0F));
                for (int i = 0; i < 30; i++) {
                    float a = i * 6.2831855F / 30.0F;
                    double px = b.x + Mth.cos(a) * sr;
                    double pz = b.z + Mth.sin(a) * sr;
                    puff(pose, vc, cam, rot, px, b.y + 1.2F, pz, 10.5F, 0xFFD890,
                            (int) (115.0F * shock), 8);
                }
            }
        }
    }

    private static float domeFactor(float rad, float capR) {
        float k = rad / Math.max(1.0F, capR);
        return (float) Math.sqrt(Math.max(0.0F, 1.0F - k * k));
    }

    private static void puff(PoseStack pose, VertexConsumer vc, Vec3 cam, Quaternionf rot,
                             double worldX, double worldY, double worldZ, float radius, int rgb, int alpha, int sides) {
        if (alpha <= 2 || radius <= 0.05F) {
            return;
        }
        pose.pushPose();
        pose.translate(worldX - cam.x, worldY - cam.y, worldZ - cam.z);
        pose.mulPose(rot);
        Matrix4f m = pose.last().pose();
        disc(vc, m, radius, rgb, alpha, sides);
        pose.popPose();
    }

    /** 在相机朝向平面内画一个实心多边形圆片（QUADS 模式下用扇形三角化）。 */
    private static void disc(VertexConsumer vc, Matrix4f m, float radius, int rgb, int alpha, int sides) {
        int r = (rgb >> 16) & 255;
        int g = (rgb >> 8) & 255;
        int b = rgb & 255;
        for (int i = 0; i < sides; i++) {
            double a0 = Math.PI * 2.0 * i / sides;
            double a1 = Math.PI * 2.0 * (i + 1) / sides;
            float x0 = (float) Math.cos(a0) * radius;
            float y0 = (float) Math.sin(a0) * radius;
            float x1 = (float) Math.cos(a1) * radius;
            float y1 = (float) Math.sin(a1) * radius;
            vc.addVertex(m, 0.0F, 0.0F, 0.0F).setColor(r, g, b, alpha);
            vc.addVertex(m, x0, y0, 0.0F).setColor(r, g, b, alpha);
            vc.addVertex(m, x1, y1, 0.0F).setColor(r, g, b, alpha);
            vc.addVertex(m, x1, y1, 0.0F).setColor(r, g, b, alpha);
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
        final ResourceLocation dimension;
        final double x, y, z;
        int remaining;

        Strike(ResourceLocation dimension, double x, double y, double z, int remaining) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.remaining = remaining;
        }
    }

    private static final class Blast {
        final ResourceLocation dimension;
        final double x, y, z;
        final long seed;
        int age;
        boolean damageActive = true;
        int damageFadeTicks;

        Blast(ResourceLocation dimension, double x, double y, double z, long seed) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.seed = seed;
        }
    }
}
