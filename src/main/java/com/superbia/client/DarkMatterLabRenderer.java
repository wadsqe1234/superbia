package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.superbia.ModItems;
import com.superbia.block.DarkMatterLabBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 暗物质实验室的方块实体渲染：
 * <ul>
 *   <li>玻璃舱内**漂浮 + 旋转**的人造暗物质核心；</li>
 *   <li>舱内随机**闪电霹雳**——用 {@link RenderType#lightning()} 画折线带，不是粒子。</li>
 * </ul>
 *
 * 关于悬浮的对称性：物品模型用 {@link ItemDisplayContext#FIXED}（以原点为中心渲染），
 * 这样 sin 上下浮动的最高点/最低点相对中轴是对称的；用 GROUND 时模型底部在原点，
 * 视觉上会"上浮多、下沉少"。
 */
public class DarkMatterLabRenderer implements BlockEntityRenderer<DarkMatterLabBlockEntity> {
    private static final ItemStack CORE = new ItemStack(ModItems.ARTIFICIAL_DARK_MATTER.get());

    /** 每 N tick 换一组新的闪电形状。 */
    private static final int ARC_PERIOD = 3;
    /** 光带半宽（方块坐标，1.0 = 一格）。 */
    private static final float HALF_WIDTH = 0.012F;

    public DarkMatterLabRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(DarkMatterLabBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) {
            return;
        }
        long gameTime = be.getLevel().getGameTime();
        float time = gameTime + partialTick;

        // ---------------- 1) 悬浮旋转的核心 ----------------
        float bob = Mth.sin(time * 0.06F) * 0.10F;
        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D + bob, 0.5D);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 2.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(20.0F));
        poseStack.scale(0.9F, 0.9F, 0.9F);
        Minecraft.getInstance().getItemRenderer().renderStatic(
                CORE, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                poseStack, buffer, be.getLevel(), 0);
        poseStack.popPose();

        // ---------------- 2) 舱内闪电 ----------------
        long seed = be.getBlockPos().asLong() * 31L + gameTime / ARC_PERIOD;
        RandomSource random = RandomSource.create(seed);
        // 闪烁：约 2/3 的"闪电周期"里有电光
        if (random.nextInt(3) != 0) {
            VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
            Matrix4f matrix = poseStack.last().pose();
            int bolts = 1 + random.nextInt(2);
            for (int i = 0; i < bolts; i++) {
                drawBolt(vc, matrix, random, time);
            }
        }
    }

    /** 画一道从表面某点折向另一点的闪电（两片垂直交叉的光带）。 */
    private void drawBolt(VertexConsumer vc, Matrix4f matrix, RandomSource random, float time) {
        Vec3 from = randomInnerPoint(random);
        Vec3 to = randomInnerPoint(random);
        int steps = 7 + random.nextInt(3);

        // 颜色：偏紫的白蓝电光，带一点随机闪烁
        float flicker = 0.75F + random.nextFloat() * 0.25F;
        float r = 0.72F * flicker;
        float g = 0.52F * flicker;
        float b = 1.0F * flicker;
        float a = 0.85F;

        Vec3 prev = from;
        for (int i = 1; i <= steps; i++) {
            double t = i / (double) steps;
            Vec3 base = from.lerp(to, t);
            // 折线抖动
            Vec3 p = base.add(
                    (random.nextDouble() - 0.5) * 0.22,
                    (random.nextDouble() - 0.5) * 0.22,
                    (random.nextDouble() - 0.5) * 0.22);
            ribbon(vc, matrix, prev, p, r, g, b, a);
            prev = p;
        }
    }

    /** 方块内部（留出边距）的随机点。 */
    private Vec3 randomInnerPoint(RandomSource random) {
        return new Vec3(
                0.28 + random.nextDouble() * 0.44,
                0.22 + random.nextDouble() * 0.56,
                0.28 + random.nextDouble() * 0.44);
    }

    /** 把一段折线渲染成两片垂直交叉的光带（任意视角都有厚度）。 */
    private void ribbon(VertexConsumer vc, Matrix4f matrix, Vec3 a, Vec3 b,
                        float r, float g, float bl, float al) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1.0E-6) {
            return;
        }
        dir = dir.normalize();
        // 两个与线段垂直的轴
        Vec3 up = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 side1 = dir.cross(up).normalize().scale(HALF_WIDTH);
        Vec3 side2 = dir.cross(side1).normalize().scale(HALF_WIDTH);

        quad(vc, matrix, a, b, side1, r, g, bl, al);
        quad(vc, matrix, a, b, side2, r, g, bl, al);
    }

    private void quad(VertexConsumer vc, Matrix4f matrix, Vec3 a, Vec3 b, Vec3 side,
                      float r, float g, float bl, float al) {
        Vec3 a1 = a.subtract(side);
        Vec3 a2 = a.add(side);
        Vec3 b1 = b.subtract(side);
        Vec3 b2 = b.add(side);
        vc.addVertex(matrix, (float) a1.x, (float) a1.y, (float) a1.z).setColor(r, g, bl, al);
        vc.addVertex(matrix, (float) b1.x, (float) b1.y, (float) b1.z).setColor(r, g, bl, al);
        vc.addVertex(matrix, (float) b2.x, (float) b2.y, (float) b2.z).setColor(r, g, bl, al);
        vc.addVertex(matrix, (float) a2.x, (float) a2.y, (float) a2.z).setColor(r, g, bl, al);
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
