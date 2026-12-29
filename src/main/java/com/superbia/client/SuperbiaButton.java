package com.superbia.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * 星海终端风格按钮：带立体起伏的灰蓝渐变键帽。
 * <ul>
 *   <li>常态：深色描边 + 上亮（高光片）→ 中板岩蓝 → 下暗的纵向渐变，暖金标签带 1px 投影</li>
 *   <li>悬停/聚焦：整体提亮为冰蓝渐变，亮白描边、左侧内缘点亮、标签变白</li>
 *   <li>禁用：降饱和的灰蓝哑光，标签转灰</li>
 * </ul>
 */
public class SuperbiaButton extends Button {
    public static final int FILL = 0xFF6B83AC;
    public static final int FILL_HOVER = 0xFF7796C8;
    public static final int BORDER = 0xFF1F2C44;
    public static final int BORDER_HOVER = 0xFFDCE9FF;
    public static final int LABEL = 0xFFFFE9A8;
    public static final int LABEL_HOVER = 0xFFFFFFFF;
    public static final int FILL_DISABLED = 0xFF4E5C78;
    public static final int BORDER_DISABLED = 0xFF2B3850;
    public static final int LABEL_DISABLED = 0xFF9CAAC0;

    public SuperbiaButton(int x, int y, int width, int height, Component message, OnPress onPress) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        boolean hovered = this.active && this.isHoveredOrFocused();
        int border, top, mid, bot, hi, low, labelColor;
        if (!this.active) {
            border = BORDER_DISABLED; top = 0xFF6B7994; mid = 0xFF586783; bot = 0xFF46546F; hi = 0x807E90AC; low = 0xFF37445C; labelColor = LABEL_DISABLED;
        } else if (hovered) {
            border = BORDER_HOVER; top = 0xFFC3D8F8; mid = 0xFF7C9BCE; bot = 0xFF587AB0; hi = 0xFFF2F9FF; low = 0xFF3F5F8F; labelColor = LABEL_HOVER;
        } else {
            border = BORDER; top = 0xFFA9C0E8; mid = 0xFF6B83AC; bot = 0xFF4E6791; hi = 0xFFD7E6FB; low = 0xFF364C72; labelColor = LABEL;
        }
        int x = this.getX();
        int y = this.getY();
        int w = this.width;
        int h = this.height;
        // 外层深描边
        graphics.fill(x, y, x + w, y + h, border);
        int ix0 = x + 1, ix1 = x + w - 1, iy0 = y + 1, iy1 = y + h - 1;
        int rgbTop = top & 0xFFFFFF, rgbMid = mid & 0xFFFFFF, rgbBot = bot & 0xFFFFFF;
        // 键帽纵向渐变：上亮 → 中 → 下暗；用两段 fillGradient 代替逐行 fill（~16 个元素/按钮 → 2 个）。
        int rows = iy1 - iy0;
        if (rows > 0) {
            int split = iy0 + Math.max(1, Math.min(rows - 1, Math.round(rows * 0.42F)));
            graphics.fillGradient(ix0, iy0, ix1, split, top, mid);
            if (split < iy1) {
                graphics.fillGradient(ix0, split, ix1, iy1, mid, bot);
            }
        }
        if (h >= 6) {
            // 顶部玻璃高光片（内缩 1px，留出圆角感）与底部压暗线
            graphics.fill(ix0 + 1, iy0, ix1 - 1, iy0 + 1, hi);
            graphics.fill(ix0 + 1, iy1 - 1, ix1 - 1, iy1, low);
        }
        if (hovered) {
            // 被点亮：左侧内缘一条冷白高光，右侧一点微光
            graphics.fill(ix0 + 1, iy0 + 1, ix0 + 2, iy1 - 1, AstralUi.mix(rgbTop, 0xFFFFFF, 0.38F));
            graphics.fill(ix1 - 2, iy0 + 1, ix1 - 1, iy1 - 1, AstralUi.mix(rgbBot, 0xFFFFFF, 0.14F));
        }
        Font font = Minecraft.getInstance().font;
        String label = this.getMessage().getString();
        int maxWidth = w - 6;
        if (font.width(label) > maxWidth) {
            label = font.plainSubstrByWidth(label, Math.max(0, maxWidth - font.width("\u2026"))) + "\u2026";
        }
        int tx = x + (w - font.width(label)) / 2;
        int ty = y + (h - 8) / 2;
        // 带 1px 投影的标签，常态暖金、悬停亮白
        graphics.text(font, label, tx, ty, labelColor, true);
    }
}
