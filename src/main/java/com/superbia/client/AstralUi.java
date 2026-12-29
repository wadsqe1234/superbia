package com.superbia.client;

import com.superbia.Superbia;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** 星海终端公共绘制工具：颜色混合、代码自绘面板的竖向渐变底与内缘光。 */
public final class AstralUi {
    /** 18×18 物品托盘贴图（正常 / 悬停），由原 drawWell 的逐行代码渐变预烘焙而来。 */
    private static final Identifier WELL = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/gui/storage_well.png");
    private static final Identifier WELL_HOVERED = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/gui/storage_well_hovered.png");

    private AstralUi() {}

    public static int mix(int from, int to, float t) {
        t = Math.max(0.0F, Math.min(1.0F, t));
        int r = Math.round(((from >> 16) & 0xFF) * (1.0F - t) + ((to >> 16) & 0xFF) * t);
        int g = Math.round(((from >> 8) & 0xFF) * (1.0F - t) + ((to >> 8) & 0xFF) * t);
        int b = Math.round((from & 0xFF) * (1.0F - t) + (to & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** 三段渐变面板底：亮灰蓝顶 → 板岩中段 → 深靛底；下部每 6 行一道极淡的扫描提亮，并加内缘光/暗角。 */
    public static void paintPanel(GuiGraphicsExtractor g, int left, int top, int w, int h) {
        // 两段 fillGradient 代替逐像素行 fill：原来 h 次（最高 340 次）GUI 元素/帧 → 2 次。
        if (w <= 0 || h <= 0) {
            return;
        }
        int half = Math.max(1, h / 2);
        g.fillGradient(left, top, left + w, top + half, 0xFF516286, 0xFF465779);
        if (half < h) {
            g.fillGradient(left, top + half, left + w, top + h, 0xFF465779, 0xFF323F5E);
        }
        // 标题栏下方的一道冷光 + 左右内缘的明暗，让平面有弧度
        g.fill(left + 2, top + 24, left + w - 2, top + 25, mix(0x4E5E80, 0xC6D9F6, 0.32F));
        g.fill(left + 1, top + 1, left + 2, top + h - 1, mix(0x516286, 0xC6D9F6, 0.28F));
        g.fill(left + w - 2, top + 24, left + w - 1, top + h - 2, mix(0x323F5E, 0x1B253A, 0.5F));
    }

    /** 18×18 内凹物品托盘（与贴图界面同一套：上深下亮的纵向渐变 + 冷银底边 + 角钉）。 */
    public static void drawWell(GuiGraphicsExtractor g, int x, int y) {
        drawWell(g, x, y, false);
    }

    public static void drawWell(GuiGraphicsExtractor g, int x, int y, boolean hovered) {
        // 预烘焙贴图：每格 21 次 fill → 1 次 blit（存储界面最高 276 格即 ~5,800 个 GUI 元素 → 276）。
        g.blit(RenderPipelines.GUI_TEXTURED, hovered ? WELL_HOVERED : WELL,
                x, y, 0.0F, 0.0F, 18, 18, 18, 18);
    }

    /**
     * 立体渐变键帽（给代码手绘按钮用）。style：0 常态 / 1 悬停 / 2 危险常态 / 3 危险悬停 / 4 禁用。
     * 只画底与边框，文字仍由调用方绘制。
     */
    public static void paintButton(GuiGraphicsExtractor g, int x, int y, int w, int h, int style) {
        int border, top, mid, bot, hi, low;
        switch (style) {
            case 1 -> { border = 0xFFDCE9FF; top = 0xFFC3D8F8; mid = 0xFF7C9BCE; bot = 0xFF587AB0; hi = 0xFFF2F9FF; low = 0xFF3F5F8F; }
            case 2 -> { border = 0xFF5A2A34; top = 0xFFE8A0A8; mid = 0xFFC26A76; bot = 0xFF9A4552; hi = 0xFFFFD8DC; low = 0xFF6E2A36; }
            case 3 -> { border = 0xFFFFD0D6; top = 0xFFFFC0C8; mid = 0xFFE27A88; bot = 0xFFB55262; hi = 0xFFFFF0F2; low = 0xFF863848; }
            case 4 -> { border = 0xFF2B3850; top = 0xFF6B7994; mid = 0xFF586783; bot = 0xFF46546F; hi = 0xFF7E90AC; low = 0xFF37445C; }
            default -> { border = 0xFF1F2C44; top = 0xFFA9C0E8; mid = 0xFF6B83AC; bot = 0xFF4E6791; hi = 0xFFD7E6FB; low = 0xFF364C72; }
        }
        g.fill(x, y, x + w, y + h, border);
        int ix0 = x + 1, ix1 = x + w - 1, iy0 = y + 1, iy1 = y + h - 1;
        int rt = top & 0xFFFFFF, rm = mid & 0xFFFFFF, rb = bot & 0xFFFFFF;
        for (int yy = iy0; yy < iy1; yy++) {
            float t = (yy - iy0) / (float) Math.max(1, iy1 - iy0 - 1);
            int c = t < 0.42F ? mix(rt, rm, t / 0.42F) : mix(rm, rb, (t - 0.42F) / 0.58F);
            g.fill(ix0, yy, ix1, yy + 1, c);
        }
        if (h >= 6) {
            g.fill(ix0 + 1, iy0, ix1 - 1, iy0 + 1, hi);
            g.fill(ix0 + 1, iy1 - 1, ix1 - 1, iy1, low);
        }
        if (style == 1 || style == 3) {
            g.fill(ix0 + 1, iy0 + 1, ix0 + 2, iy1 - 1, mix(rt, 0xFFFFFF, 0.38F));
        }
    }
}
