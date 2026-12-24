package com.superbia.client;

import com.superbia.menu.NetherPressureCoreMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 下界高压锅界面。
 *
 * <p>布局：催化剂槽 26 / 原料槽 71 / 产出槽 125（y=35），下方 64 点压力条与数值。</p>
 */
public class NetherPressureCoreScreen extends AbstractContainerScreen<NetherPressureCoreMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("superbia", "textures/gui/nether_pressure_core.png");

    private static final int TEX_SIZE = 256;

    /** 压力条框（与贴图一致）。 */
    private static final int BAR_X = 8;
    private static final int BAR_Y = 98;
    private static final int BAR_W = 160;
    private static final int BAR_H = 8;

    /** 竖向岩浆槽（贴图里 x=8, y=30, 12x64 —— 已移到左侧）。 */
    private static final int LAVA_X = 8;
    private static final int LAVA_Y = 30;
    private static final int LAVA_W = 12;
    private static final int LAVA_H = 64;

    /** 动态岩浆贴图：12 x (64*16)，每帧 12x64，无 mcmeta，手动切帧。 */
    private static final ResourceLocation LAVA_TEX =
            ResourceLocation.fromNamespaceAndPath("superbia", "textures/gui/cooker_lava.png");
    /** 贴图按"槽内宽 10 / 内高 64"生成，正好铺满，不会溢出边框。 */
    private static final int LAVA_FRAME_W = 10;
    private static final int LAVA_FRAME_H = 62;
    private static final int LAVA_FRAMES = 20;
    private static final long LAVA_FRAME_MS = 80L;

    /** 压力填充色：青蓝（与岩浆液位条区分）。 */
    private static final int BAR_FILL = 0xFFFF9A4D;   // 星海终端：熔橙压力条

    /** 装饰动画用的物品（静态缓存，避免每帧 new ItemStack）。 */
    private static final ItemStack DECO_INPUT_A = new ItemStack(net.minecraft.world.item.Items.NETHERRACK);
    private static final ItemStack DECO_INPUT_B = new ItemStack(net.minecraft.world.item.Items.BASALT);
    private static final ItemStack DECO_INPUT_C = new ItemStack(net.minecraft.world.item.Items.BLACKSTONE);
    private static final ItemStack DECO_OUTPUT = new ItemStack(net.minecraft.world.item.Items.ANCIENT_DEBRIS);

    public NetherPressureCoreScreen(NetherPressureCoreMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 190;
        this.imageHeight = 216;
        this.inventoryLabelY = 122;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, TEX_SIZE, TEX_SIZE);

        int progress = menu.getProgress();
        int target = Math.max(1, menu.getTarget());
        int filled = (int) ((long) (BAR_W - 2) * progress / target);

        if (filled > 0) {
            int x1 = leftPos + BAR_X + 1;
            int x2 = x1 + filled;
            graphics.fill(x1, topPos + BAR_Y + 1, x2, topPos + BAR_Y + BAR_H - 1, BAR_FILL);
        }

        // 竖向岩浆槽：用动态岩浆贴图，从底部向上填充
        int lava = menu.getLava();
        int capacity = Math.max(1, com.superbia.block.CookerLavaTank.CAPACITY);
        int inner = LAVA_H - 2;
        int lavaFill = (int) ((long) inner * lava / capacity);
        if (lavaFill > 0) {
            int frame = (int) ((net.minecraft.Util.getMillis() / LAVA_FRAME_MS) % LAVA_FRAMES);
            int frameTop = frame * LAVA_FRAME_H;
            graphics.blit(LAVA_TEX,
                    leftPos + LAVA_X + 1, topPos + LAVA_Y + 1 + (inner - lavaFill),
                    0, frameTop + (LAVA_FRAME_H - lavaFill),
                    LAVA_FRAME_W, lavaFill,
                    LAVA_FRAME_W, LAVA_FRAME_H * LAVA_FRAMES);
        }

        // 岩浆槽刻度：每 1/4 一格，右侧短横线
        for (int i = 1; i <= 3; i++) {
            int y = topPos + LAVA_Y + 1 + inner - (inner * i / 4);
            graphics.fill(leftPos + LAVA_X + LAVA_W - 4, y, leftPos + LAVA_X + LAVA_W - 1, y + 1, 0x99000000);
        }
        // 槽顶/槽底的端点刻度
        graphics.fill(leftPos + LAVA_X + LAVA_W - 4, topPos + LAVA_Y + 1,
                leftPos + LAVA_X + LAVA_W - 1, topPos + LAVA_Y + 2, 0x99000000);
        graphics.fill(leftPos + LAVA_X + LAVA_W - 4, topPos + LAVA_Y + inner,
                leftPos + LAVA_X + LAVA_W - 1, topPos + LAVA_Y + inner + 1, 0x99000000);

        // 中间的空档：装饰动画（原料被压成远古残骸）
        renderDecoration(graphics);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xE8F0FC, false);
        graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY,
                0xD2DDF0, false);

        // 压力数值：进度条下方居中
        String text = menu.getProgress() + " / " + menu.getTarget();
        int x = (imageWidth - this.font.width(text)) / 2;
        graphics.drawString(this.font, text, x, 112, 0xFFD9B0, false);

        // Missing-catalyst hint on its own centred line below the title.
        if (!menu.hasCatalyst()) {
            Component hint = Component.translatable("container.superbia.nether_pressure_core.need_catalyst");
            String raw = hint.getString();
            int hw = this.font.width(raw);
            int maxWidth = imageWidth - 10;
            float scale = hw > maxWidth ? maxWidth / (float) hw : 1.0F;
            graphics.pose().pushPose();
            graphics.pose().translate(imageWidth / 2.0F, 22, 0);
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.drawString(this.font, raw, -hw / 2, 0, 0xFFB199, false);
            graphics.pose().popPose();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);

        // 只有鼠标停在竖向岩浆槽上时才显示具体储量
        if (isOverLava(mouseX, mouseY)) {
            graphics.renderTooltip(this.font,
                    net.minecraft.network.chat.Component.translatable("gui.superbia.cooker.lava",
                            menu.getLava() + " / " + com.superbia.block.CookerLavaTank.CAPACITY + " mB"),
                    mouseX, mouseY);
        }
    }

    /**
     * 装饰用小动画（纯观感，不影响任何逻辑）：
     * 下界岩 + 玄武岩 + 黑石 被"压"进中心 → 变成远古残骸，120 tick 一轮循环。
     */
    private void renderDecoration(GuiGraphics graphics) {
        // 与第二个（原料）输入格水平对齐，纵向位于槽位行与压力条的正中
        int cx = 99;
        int cy = 73;
        long t = (net.minecraft.Util.getMillis() / 50L) % 120L;   // 以 50ms 为 1 tick

        ItemStack[] inputs = {DECO_INPUT_A, DECO_INPUT_B, DECO_INPUT_C};
        int[] startX = {34, 99, 160};

        if (t < 45) {
            // 阶段一：三个原料从两侧向中心汇聚
            float k = ease((float) t / 45.0F);
            for (int i = 0; i < 3; i++) {
                int x = Math.round(startX[i] + (cx - startX[i]) * k);
                int y = Math.round(58 + (cy - 58) * k);
                graphics.renderItem(inputs[i], leftPos + x - 8, topPos + y - 8);
            }
        } else if (t < 85) {
            // 阶段二：被压缩（抖动 + 缩小）
            float k = (float) (t - 45) / 40.0F;
            float scale = 1.0F - 0.55F * k;
            int shake = (int) Math.round(Math.sin(t * 1.7F) * 1.5F * (1.0F - k));
            for (int i = 0; i < 3; i++) {
                var pose = graphics.pose();
                pose.pushPose();
                pose.translate(leftPos + cx + shake + (i - 1) * 4, topPos + cy + (i % 2 == 0 ? -2 : 2), 0);
                pose.scale(scale, scale, 1.0F);
                pose.translate(-8.0F, -8.0F, 0.0F);
                graphics.renderItem(inputs[i], 0, 0);
                pose.popPose();
            }
        } else {
            // 阶段三：远古残骸出现并轻微浮动
            float k = (float) (t - 85) / 35.0F;
            float scale = 0.75F + 0.25F * Math.min(1.0F, k * 2.0F);
            float bob = (float) Math.sin(k * Math.PI * 2.0F) * 1.5F;
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(leftPos + cx, topPos + cy + bob, 0);
            pose.scale(scale, scale, 1.0F);
            pose.translate(-8.0F, -8.0F, 0.0F);
            graphics.renderItem(DECO_OUTPUT, 0, 0);
            pose.popPose();
        }
    }

    private static float ease(float x) {
        return x * x * (3.0F - 2.0F * x);
    }

    private boolean isOverLava(int mouseX, int mouseY) {
        int x = leftPos + LAVA_X;
        int y = topPos + LAVA_Y;
        return mouseX >= x && mouseX < x + LAVA_W && mouseY >= y && mouseY < y + LAVA_H;
    }
}
