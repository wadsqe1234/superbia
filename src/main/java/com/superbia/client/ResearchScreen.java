package com.superbia.client;

import com.superbia.research.ModAttachments;
import com.superbia.research.ObjectiveText;
import com.superbia.research.ResearchData;
import com.superbia.research.ResearchDefinition;
import com.superbia.research.ResearchObjective;
import com.superbia.research.ResearchProgress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 研发界面：星空网格 + 四个等级页签 + 节点连线 + 底部详情。
 *
 * <p>注意渲染顺序：背景（含模糊）由 {@code super.render} 先画，界面内容在其后绘制，
 * 否则再调用一次 {@code renderBackground} 会把已经画好的界面一起模糊掉。</p>
 */
public class ResearchScreen extends Screen {
    private static final int MAX_W = 440;
    private static final int MAX_H = 288;
    private static final int HEADER = 26;
    private static final int DETAIL_H = 124;
    private static final int ICON = 32;
    private static final int STEP = 56;
    private static final int ORIGIN_X = 26;
    private static final int ORIGIN_Y = 2;

    private static final String[] TAB_KEYS = {
            "research.superbia.tab.basic",
            "research.superbia.tab.advanced",
            "research.superbia.tab.expert",
            "research.superbia.tab.ultimate",
    };

    private static final int[][] TIER_COLORS = {
            {0xFF0A0B16, 0xFF1A2C5A},
            {0xFF0D0918, 0xFF38205C},
            {0xFF080F10, 0xFF184A42},
            {0xFF12080C, 0xFF5C1A28},
    };

    private static final Map<Integer, int[][]> STAR_CACHE = new java.util.HashMap<>();

    private int panelW = MAX_W;
    private int panelH = MAX_H;
    private int tabW = 96;
    private int tier;
    private int left;
    private int top;
    private ResourceLocation selected;
    private ResourceLocation hovered;
    private int objectiveScroll;
    private int dragX;
    private int dragY;
    private boolean dragging;
    private double dragStartX;
    private double dragStartY;
    private int dragBaseX;
    private int dragBaseY;

    public ResearchScreen() {
        super(Component.translatable("research.superbia.screen.title"));
    }

    @Override
    protected void init() {
        // 自适应：界面不超过窗口，也不会小于最小可用尺寸
        this.panelW = Math.min(MAX_W, Math.max(300, this.width - 8));
        this.panelH = Math.min(MAX_H, Math.max(220, this.height - 8));
        this.left = (this.width - panelW) / 2;
        this.top = (this.height - panelH) / 2;
        // 页签均分可用宽度（右侧留出关闭按钮的位置）
        int usable = panelW - 16 - 30 - 12;
        this.tabW = Math.max(60, usable / 4);
    }

    private List<Map.Entry<ResourceLocation, ResearchDefinition>> nodesForTier() {
        List<Map.Entry<ResourceLocation, ResearchDefinition>> list = new ArrayList<>();
        for (var entry : ResearchData.client().entrySet()) {
            if (entry.getValue().tier().ordinal() == this.tier) {
                list.add(entry);
            }
        }
        list.sort(Comparator.comparingInt(e -> e.getValue().y() * 1000 + e.getValue().x()));
        return list;
    }

    private ResearchProgress progress() {
        var player = Minecraft.getInstance().player;
        return player == null ? new ResearchProgress() : player.getData(ModAttachments.RESEARCH.get());
    }

    /** 节点状态：0=隐藏 1=前置未满足 2=可研发 3=已完成 */
    private int state(ResearchDefinition def, ResourceLocation id, ResearchProgress progress) {
        boolean done = progress.isCompleted(id);
        boolean prereq = true;
        for (ResourceLocation req : def.requires()) {
            if (!progress.isCompleted(req)) {
                prereq = false;
                break;
            }
        }
        if (def.hidden() && !prereq && !done) {
            return 0;
        }
        if (done) {
            return 3;
        }
        return prereq ? 2 : 1;
    }

    private int nodeX(int gridX) {
        return left + 8 + ORIGIN_X + gridX * STEP + dragX;
    }

    private int nodeY(int gridY) {
        return top + HEADER + 8 + ORIGIN_Y + gridY * STEP + dragY;
    }

    private int gridX() {
        return left + 8;
    }

    private int gridY() {
        return top + HEADER + 6;
    }

    private int gridW() {
        return panelW - 16;
    }

    private int gridH() {
        return panelH - HEADER - 6 - DETAIL_H - 4;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 背景只让父类画一次（含菜单模糊），否则会把界面内容也模糊掉
        super.render(graphics, mouseX, mouseY, partialTick);

        ResearchProgress progress = progress();
        graphics.fill(left - 2, top - 2, left + panelW + 2, top + panelH + 2, 0xFF2A2A30);
        graphics.fill(left, top, left + panelW, top + panelH, 0xFF26262C);
        graphics.renderOutline(left, top, panelW, panelH, 0xFF9A9AA8);

        // 页签
        for (int i = 0; i < 4; i++) {
            int x = left + 8 + i * (tabW + 4);
            boolean active = i == this.tier;
            graphics.fill(x, top + 4, x + tabW, top + HEADER + 2, active ? 0xFF3E3E4A : 0xFF1C1C22);
            graphics.renderOutline(x, top + 4, tabW, HEADER - 2, active ? 0xFFA0A0B4 : 0xFF4E4E5E);
            graphics.drawCenteredString(this.font, Component.translatable(TAB_KEYS[i]),
                    x + tabW / 2, top + 11, active ? 0xFFF2F2FC : 0xFF8F8F9C);
        }

        // 关闭按钮
        int closeX = left + panelW - 22;
        int closeY = top + 6;
        boolean closeHover = mouseX >= closeX && mouseX < closeX + 16
                && mouseY >= closeY && mouseY < closeY + 16;
        graphics.fill(closeX, closeY, closeX + 16, closeY + 16,
                closeHover ? 0xFF7A3A3A : 0xFF3A2A2A);
        graphics.renderOutline(closeX, closeY, 16, 16, closeHover ? 0xFFE8A0A0 : 0xFF8A6A6A);
        graphics.drawCenteredString(this.font, "✕", closeX + 8, closeY + 4, 0xFFEDEDED);

        // 网格
        int gx = gridX();
        int gy = gridY();
        int gw = gridW();
        int gh = gridH();
        renderStarfield(graphics, gx, gy, gw, gh);
        graphics.renderOutline(gx, gy, gw, gh, 0xFF6E6E7C);

        this.hovered = null;
        graphics.enableScissor(gx, gy, gx + gw, gy + gh);

        var nodes = nodesForTier();
        java.util.List<int[]> rects = new java.util.ArrayList<>();
        for (var entry : nodes) {
            if (state(entry.getValue(), entry.getKey(), progress) == 0) {
                continue;
            }
            rects.add(new int[]{nodeX(entry.getValue().x()), nodeY(entry.getValue().y()), ICON, ICON,
                    entry.getKey().hashCode()});
        }
        for (var entry : nodes) {
            ResearchDefinition def = entry.getValue();
            if (state(def, entry.getKey(), progress) == 0) {
                continue;
            }
            int x1 = nodeX(def.x()) + ICON / 2;
            int y1 = nodeY(def.y()) + ICON / 2;
            for (ResourceLocation req : def.requires()) {
                ResearchDefinition parent = ResearchData.client().get(req);
                if (parent == null || parent.tier() != def.tier()) {
                    continue;   // 跨页前置不画线（坐标属于另一页）
                }
                int x0 = nodeX(parent.x()) + ICON / 2;
                int y0 = nodeY(parent.y()) + ICON / 2;
                int color = progress.isCompleted(req) ? 0xFFAEAEB8 : 0xFF50505E;
                drawConnection(graphics, x0, y0, x1, y1, color, rects,
                        entry.getKey().hashCode(), req.hashCode());
            }
        }

        for (var entry : nodes) {
            ResourceLocation id = entry.getKey();
            ResearchDefinition def = entry.getValue();
            int state = state(def, id, progress);
            if (state == 0) {
                continue;
            }
            int x = nodeX(def.x());
            int y = nodeY(def.y());
            if (mouseX >= x && mouseX < x + ICON && mouseY >= y && mouseY < y + ICON) {
                this.hovered = id;
            }
            int fill = switch (state) {
                case 3 -> 0xE6362F1E;
                case 2 -> 0xE620222C;
                default -> 0xE6161720;
            };
            boolean startedNode = progress.isStarted(id);
            int outline;
            if (state == 3) {
                outline = 0xFFE2B84C;                       // 已完成：金
            } else if (startedNode) {
                outline = 0xFF6FBF7E;                       // 研发中：绿
            } else if (state == 2) {
                outline = 0xFFCDCDD8;                       // 可研发：白
            } else {
                outline = 0xFF585864;                       // 前置未满足：灰
            }
            if (id.equals(this.selected)) {
                outline = 0xFF6FD6FF;
            }
            graphics.fill(x, y, x + ICON, y + ICON, fill);
            graphics.renderOutline(x, y, ICON, ICON, outline);

            var item = BuiltInRegistries.ITEM.get(def.icon());
            if (item != null) {
                graphics.renderItem(new ItemStack(item), x + 8, y + 8);
            }
            if (def.stageCount() > 1) {
                int stage = progress.isStarted(id) ? Math.min(progress.stageOf(id.toString()) + 1,
                        def.stageCount()) : 0;
                String badge = stage + "/" + def.stageCount();
                graphics.drawString(this.font, badge,
                        x + ICON - 2 - this.font.width(badge), y + 2, 0xFFFFE08A, false);
            }

            if (state != 3) {
                int stage = progress.isStarted(id) ? progress.stageOf(id.toString()) : 0;
                List<ResearchObjective> objectives = def.objectivesOfStage(stage);
                int base = def.stageOffset(stage);
                var counters = progress.countersFor(id.toString(), def.totalObjectives());
                int done = 0;
                for (int i = 0; i < objectives.size(); i++) {
                    if (counters.get(base + i) >= objectives.get(i).targetCount()) {
                        done++;
                    }
                }
                int barX = x + 3;
                int barY = y + ICON + 3;
                int barW = ICON - 6;
                graphics.fill(barX, barY, barX + barW, barY + 4, 0xFF121218);
                if (!objectives.isEmpty()) {
                    graphics.fill(barX, barY, barX + barW * done / objectives.size(), barY + 4, 0xFF7EDE8E);
                }
                graphics.renderOutline(barX, barY, barW, 4, 0xFF5A5A66);
            }
        }
        graphics.disableScissor();

        renderDetails(graphics, progress);
    }

    /** 两个节点之间的正交连线：在 HV 与 VH 两种走法里选穿过其它节点更少的那条。 */
    private void drawConnection(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color,
                                java.util.List<int[]> rects, int selfKey, int parentKey) {
        if (x0 == x1) {
            graphics.fill(x1 - 1, Math.min(y0, y1), x1 + 1, Math.max(y0, y1), color);
            return;
        }
        if (y0 == y1) {
            graphics.fill(Math.min(x0, x1), y1 - 1, Math.max(x0, x1), y1 + 1, color);
            return;
        }
        int[][] hv = {{x0, y0, x1, y0}, {x1, y0, x1, y1}};
        int[][] vh = {{x0, y0, x0, y1}, {x0, y1, x1, y1}};
        int[][] chosen = crossingScore(hv, rects, selfKey, parentKey)
                <= crossingScore(vh, rects, selfKey, parentKey) ? hv : vh;
        for (int[] seg : chosen) {
            if (seg[0] == seg[2]) {
                graphics.fill(seg[0] - 1, Math.min(seg[1], seg[3]),
                        seg[0] + 1, Math.max(seg[1], seg[3]), color);
            } else {
                graphics.fill(Math.min(seg[0], seg[2]), seg[1] - 1,
                        Math.max(seg[0], seg[2]), seg[1] + 1, color);
            }
        }
    }

    private int crossingScore(int[][] segments, java.util.List<int[]> rects, int selfKey, int parentKey) {
        int score = 0;
        for (int[] seg : segments) {
            int minX = Math.min(seg[0], seg[2]) - 2;
            int maxX = Math.max(seg[0], seg[2]) + 2;
            int minY = Math.min(seg[1], seg[3]) - 2;
            int maxY = Math.max(seg[1], seg[3]) + 2;
            for (int[] rect : rects) {
                if (rect[4] == selfKey || rect[4] == parentKey) {
                    continue;
                }
                if (maxX >= rect[0] && minX <= rect[0] + rect[2]
                        && maxY >= rect[1] && minY <= rect[1] + rect[3]) {
                    score++;
                }
            }
        }
        return score;
    }

    /** 程序化星空：渐变底色 + 1px 星点，任何 GUI 缩放下都保持锐利。 */
    private void renderStarfield(GuiGraphics graphics, int x, int y, int w, int h) {
        int base = TIER_COLORS[this.tier][0];
        int nebula = TIER_COLORS[this.tier][1];
        for (int i = 0; i < h; i += 2) {
            float k = 1.0F - Math.abs(i - h * 0.35F) / (h * 0.9F);
            k = Math.max(0.0F, Math.min(1.0F, k));
            graphics.fill(x, y + i, x + w, y + Math.min(i + 2, h), lerpColor(base, nebula, k * 0.55F));
        }
        int[][] stars = STAR_CACHE.computeIfAbsent(this.tier, key -> {
            java.util.Random random = new java.util.Random(1000L + key);
            int[][] generated = new int[w * h / 130][];
            for (int i = 0; i < generated.length; i++) {
                generated[i] = new int[]{random.nextInt(w), random.nextInt(h),
                        60 + random.nextInt(150), random.nextInt(3) == 0 ? 2 : 1};
            }
            return generated;
        });
        for (int[] star : stars) {
            if (star[0] >= w || star[1] >= h) {
                continue;
            }
            int sx = x + star[0];
            int sy = y + star[1];
            int v = star[2];
            graphics.fill(sx, sy, sx + star[3], sy + star[3],
                    0xFF000000 | (v << 16) | (v << 8) | Math.min(255, v + 30));
        }
    }

    private static int lerpColor(int a, int b, float t) {
        int al = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int bl = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return ((int) (al + (bl - al) * t) << 24)
                | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8)
                | (int) (ab + (bb - ab) * t);
    }

    private int startButtonX;
    private int startButtonY;
    private boolean startButtonVisible;
    private int confirmButtonX;
    private int confirmButtonY;
    private boolean confirmButtonVisible;

    private void renderDetails(GuiGraphics graphics, ResearchProgress progress) {
        int dy = top + panelH - DETAIL_H - 2;
        int leftColRight = left + panelW / 2 - 8;
        int resultReserve = 22;                       // 底部固定留给“研究结果”
        int resultY = dy + DETAIL_H - resultReserve;

        graphics.fill(left + 8, dy, left + panelW - 8, top + panelH - 4, 0xF014151C);
        graphics.renderOutline(left + 8, dy, panelW - 16, DETAIL_H, 0xFF767682);

        ResourceLocation id = this.hovered != null ? this.hovered : this.selected;
        ResearchDefinition def = id == null ? null : ResearchData.client().get(id);
        if (def == null) {
            graphics.drawString(this.font, Component.translatable("research.superbia.hint.hover"),
                    left + 16, dy + 10, 0xFF9A9AA6, false);
            return;
        }

        boolean started = progress.isStarted(id);
        boolean completed = progress.isCompleted(id);
        int stageCount = def.stageCount();
        int stage = started ? Math.min(progress.stageOf(id.toString()), stageCount - 1) : 0;

        // ── 区域一：标题 + 介绍（最多 2 行） ──
        int titleY = dy + 6;
        int descY = dy + 20;
        drawFittedLine(graphics, Component.translatable("research.superbia." + id.getPath() + ".title"),
                left + 16, titleY, leftColRight - (left + 16) - 8, 0xFFF0D678);
        int descLines;
        if (def.obfuscatedDesc()) {
            graphics.drawString(this.font,
                    Component.literal("xxxx").withStyle(net.minecraft.network.chat.Style.EMPTY
                            .withObfuscated(true)),
                    left + 16, descY, 0xFFA5A5B2, false);
            descLines = 1;
        } else {
            descLines = drawWrapped(graphics,
                    Component.translatable("research.superbia." + id.getPath() + ".desc"),
                    left + 16, descY, leftColRight - (left + 16) - 12, 0xFFA5A5B2, 2);
        }

        // ── 区域二：目标列表（可滚动，右侧留 12px 滚动条槽） ──
        int listTop = descY + descLines * 11 + 2;
        int listBottom = resultY - 2;
        int maxVisible = Math.max(1, (listBottom - listTop) / 11);

        boolean prereqMissing = !started && !completed && state(def, id, progress) == 1;
        List<ResearchObjective> objectives = def.objectivesOfStage(stage);
        int base = def.stageOffset(stage);
        var counters = progress.countersFor(id.toString(), def.totalObjectives());

        if (prereqMissing) {
            int wrapW = leftColRight - (left + 16) - 12;
            int used = drawWrapped(graphics,
                    Component.translatable("research.superbia.hidden.requirements"),
                    left + 16, listTop, wrapW, 0xFF8A8A96, 2);
            StringBuilder prereqText = new StringBuilder();
            for (ResourceLocation req : def.requires()) {
                if (prereqText.length() > 0) {
                    prereqText.append(Component.translatable(
                            "research.superbia.prereq.separator").getString());
                }
                prereqText.append(Component.translatable(
                        "research.superbia." + req.getPath() + ".title").getString());
            }
            if (prereqText.length() > 0) {
                drawWrapped(graphics, Component.literal(
                        Component.translatable("research.superbia.prereq").getString()
                                + prereqText),
                        left + 16, listTop + used * 11, wrapW, 0xFFA5A5B2, 3);
            }
            renderRightColumn(graphics, def, id, progress, started, completed, stage, stageCount, dy);
            renderResult(graphics, id, completed, resultY);
            return;
        }

        int total = objectives.size();
        int visibleH = Math.max(11, listBottom - listTop);
        int[] heights = new int[total];
        int[] progWidths = new int[total];
        int totalH = 0;
        for (int i = 0; i < total; i++) {
            ResearchObjective objective = objectives.get(i);
            boolean done = counters.get(base + i) >= objective.targetCount();
            Component line = Component.empty()
                    .append(ObjectiveText.marker(done))
                    .append(ObjectiveText.describe(objective));
            String prog = ObjectiveText.progress(objective, counters.get(base + i));
            int progW = this.font.width(prog);
            int textMax = leftColRight - 12 - progW - 8 - (left + 16);
            int lines = wrapCount(line, textMax, 2);
            heights[i] = lines * 11 + 2;
            progWidths[i] = progW;
            totalH += heights[i];
        }
        // 起点：保证最后一行也能完整显示
        int maxScroll = total - 1;
        int sumTail = 0;
        for (int i = total - 1; i >= 0; i--) {
            sumTail += heights[i];
            if (sumTail > visibleH) {
                maxScroll = Math.min(total - 1, i + 1);
                break;
            }
            maxScroll = i;
        }
        this.objectiveScroll = Math.max(0, Math.min(this.objectiveScroll, Math.max(0, maxScroll)));

        int yy = listTop;
        graphics.enableScissor(left + 10, listTop, leftColRight - 2, listBottom);
        for (int i = this.objectiveScroll; i < total; i++) {
            if (yy + heights[i] > listBottom + 1) {
                break;
            }
            ResearchObjective objective = objectives.get(i);
            boolean done = counters.get(base + i) >= objective.targetCount();
            Component line = Component.empty()
                    .append(ObjectiveText.marker(done))
                    .append(ObjectiveText.describe(objective));
            int color = !started ? 0xFF8A8A96 : (done ? 0xFF7EDE8E : 0xFFC6C6D2);
            int progW = progWidths[i];
            int textMax = leftColRight - 12 - progW - 8 - (left + 16);
            drawWrapped(graphics, line, left + 16, yy, textMax, color, 2);
            graphics.drawString(this.font, ObjectiveText.progress(objective, counters.get(base + i)),
                    leftColRight - 12 - progW, yy, color, false);
            yy += heights[i];
        }
        graphics.disableScissor();

        // 滚动条：按内容总高度比例
        if (totalH > visibleH) {
            int trackX = leftColRight - 6;
            graphics.fill(trackX, listTop, trackX + 3, listBottom, 0xFF2A2A34);
            int thumbHeight = Math.max(8, visibleH * visibleH / totalH);
            int before = 0;
            for (int i = 0; i < this.objectiveScroll && i < total; i++) {
                before += heights[i];
            }
            int denom = Math.max(1, totalH - visibleH);
            int thumbTop = listTop + (visibleH - thumbHeight) * Math.min(before, denom) / denom;
            graphics.fill(trackX, thumbTop, trackX + 3, thumbTop + thumbHeight, 0xFF8A8A98);
        }

        // ── 区域三：右栏 + 底部结果 ──
        renderRightColumn(graphics, def, id, progress, started, completed, stage, stageCount, dy);
        renderResult(graphics, id, completed, resultY);
    }

    /** 右栏：解锁内容 / 状态 / 阶段 / 按钮。 */
    private void renderRightColumn(GuiGraphics graphics, ResearchDefinition def, ResourceLocation id,
                                  ResearchProgress progress, boolean started, boolean completed,
                                  int stage, int stageCount, int dy) {
        int rx = left + panelW / 2 + 8;
        int rightMax = left + panelW - 14;
        int lineY = dy + 6;
        java.util.List<String> unlockParts = unlockTexts(def);
        String label = Component.translatable("research.superbia.unlock.label", "").getString();
        String separator = Component.translatable("research.superbia.unlock.separator").getString();
        String unlockLine = label + String.join(separator, unlockParts);
        int used = drawWrapped(graphics, Component.literal(unlockLine), rx, lineY,
                rightMax - rx, 0xFF96C8F2, 2);
        lineY += used * 11 + 1;

        boolean awaiting = com.superbia.research.ResearchManager.awaitingConfirmation(progress, id, def);
        String statusKey;
        if (completed) {
            statusKey = "research.superbia.status.completed";
        } else if (awaiting) {
            statusKey = "research.superbia.status.ready";
        } else if (started) {
            statusKey = "research.superbia.status.in_progress";
        } else if (state(def, id, progress) == 2) {
            statusKey = "research.superbia.status.not_started";
        } else {
            statusKey = "research.superbia.status.locked";
        }
        drawFittedLine(graphics, Component.translatable(statusKey),
                rx, lineY, rightMax - rx, 0xFFC6C6D2);
        lineY += 11;
        if (stageCount > 1) {
            drawFittedLine(graphics, Component.translatable("research.superbia.stage", stage + 1, stageCount),
                    rx, lineY, rightMax - rx, 0xFFB8B8C6);
            lineY += 11;
        }

        int bw = 88;
        int bh = 16;
        int bx = rx;
        int by = dy + DETAIL_H - 26;
        this.startButtonVisible = !started && !completed && state(def, id, progress) == 2;
        this.confirmButtonVisible = awaiting;
        if (this.confirmButtonVisible) {
            this.confirmButtonX = bx;
            this.confirmButtonY = by;
            graphics.fill(bx, by, bx + bw, by + bh, 0xFF4A3E1E);
            graphics.renderOutline(bx, by, bw, bh, 0xFFE2B84C);
            graphics.drawCenteredString(this.font,
                    Component.translatable("research.superbia.confirm"),
                    bx + bw / 2, by + 4, 0xFFFFE9A8);
        } else if (this.startButtonVisible) {
            this.startButtonX = bx;
            this.startButtonY = by;
            graphics.fill(bx, by, bx + bw, by + bh, 0xFF2E4A34);
            graphics.renderOutline(bx, by, bw, bh, 0xFF6FBF7E);
            graphics.drawCenteredString(this.font,
                    Component.translatable("research.superbia.start"),
                    bx + bw / 2, by + 4, 0xFFDDF2E0);
        }
    }

    /** 底部固定区域：研发完成后的结果概述。 */
    private void renderResult(GuiGraphics graphics, ResourceLocation id, boolean completed, int resultY) {
        if (!completed) {
            return;
        }
        String resultKey = "research.superbia." + id.getPath() + ".result";
        if (!net.minecraft.client.resources.language.I18n.exists(resultKey)) {
            return;
        }
        graphics.fill(left + 14, resultY, left + panelW - 14, resultY + 1, 0xFF4A4A58);
        drawWrapped(graphics, Component.translatable(resultKey),
                left + 16, resultY + 4, panelW - 32, 0xFFC9B27A, 1);
    }

    /** 把内部锁组翻译成给玩家看的解锁内容（多条）。 */
    private java.util.List<String> unlockTexts(ResearchDefinition def) {
        java.util.List<String> list = new java.util.ArrayList<>();
        for (String group : def.unlocks()) {
            String key = "research.superbia.unlock." + group;
            if (net.minecraft.client.resources.language.I18n.exists(key)) {
                list.add(Component.translatable(key).getString());
            }
        }
        if (list.isEmpty()) {
            list.add(Component.translatable("research.superbia.unlock.none").getString());
        }
        return list;
    }

    /** 词级换行（中文逐字、西文按空格），最多 maxLines 行，返回实际行数。 */
    private int drawWrapped(GuiGraphics graphics, Component text, int x, int y,
                            int maxWidth, int color, int maxLines) {
        int lineY = y;
        int lines = 0;
        StringBuilder line = new StringBuilder();
        for (String token : lineTokens(text.getString())) {
            if ("\n".equals(token)) {
                graphics.drawString(this.font, line.toString(), x, lineY, color, false);
                lines++;
                lineY += 11;
                line.setLength(0);
                if (lines >= maxLines) {
                    return lines;
                }
                continue;
            }
            if (this.font.width(line.toString() + token) > maxWidth && line.length() > 0) {
                graphics.drawString(this.font, line.toString(), x, lineY, color, false);
                lines++;
                lineY += 11;
                line.setLength(0);
                if (lines >= maxLines) {
                    return lines;
                }
                if (" ".equals(token)) {
                    continue;
                }
            }
            if (line.length() == 0 && this.font.width(token) > maxWidth) {
                for (int i = 0; i < token.length(); i++) {
                    char c = token.charAt(i);
                    String trial = line.toString() + c;
                    if (this.font.width(trial) > maxWidth && line.length() > 0) {
                        graphics.drawString(this.font, line.toString(), x, lineY, color, false);
                        lines++;
                        lineY += 11;
                        line.setLength(0);
                        if (lines >= maxLines) {
                            return lines;
                        }
                    }
                    line.append(c);
                }
                continue;
            }
            line.append(token);
        }
        if (line.length() > 0 && lines < maxLines) {
            graphics.drawString(this.font, line.toString(), x, lineY, color, false);
            lines++;
        }
        return lines;
    }

    /** 只测量换行后的行数（不绘制），与 drawWrapped 使用同一套 token 规则。 */
    private int wrapCount(Component text, int maxWidth, int maxLines) {
        int lines = 1;
        StringBuilder line = new StringBuilder();
        for (String token : lineTokens(text.getString())) {
            if ("\n".equals(token)) {
                lines++;
                line.setLength(0);
                if (lines >= maxLines) {
                    return maxLines;
                }
                continue;
            }
            if (this.font.width(line.toString() + token) > maxWidth && line.length() > 0) {
                lines++;
                line.setLength(0);
                if (lines >= maxLines) {
                    return maxLines;
                }
                if (" ".equals(token)) {
                    continue;
                }
            }
            line.append(token);
        }
        return Math.min(lines, maxLines);
    }

    /** 单行放不下时按比例缩小（标题 / 状态行用）。 */
    private void drawFittedLine(GuiGraphics graphics, Component text, int x, int y,
                                int maxWidth, int color) {
        String raw = text.getString();
        int w = this.font.width(raw);
        if (w <= maxWidth || maxWidth <= 0) {
            graphics.drawString(this.font, raw, x, y, color, false);
            return;
        }
        float scale = Math.max(0.42F, maxWidth / (float) w);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(this.font, raw, 0, 0, color, false);
        graphics.pose().popPose();
    }

    /** 文本切成 token：中文逐字、西文整词、空格与换行单独成 token。 */
    private static java.util.List<String> lineTokens(String text) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                if (word.length() > 0) {
                    out.add(word.toString());
                    word.setLength(0);
                }
                out.add("\n");
                continue;
            }
            if (c == ' ') {
                if (word.length() > 0) {
                    out.add(word.toString());
                    word.setLength(0);
                }
                out.add(" ");
                continue;
            }
            if (c >= 0x2E80) {
                if (word.length() > 0) {
                    out.add(word.toString());
                    word.setLength(0);
                }
                out.add(String.valueOf(c));
            } else {
                word.append(c);
            }
        }
        if (word.length() > 0) {
            out.add(word.toString());
        }
        return out;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int closeX = left + panelW - 22;
        int closeY = top + 6;
        if (mouseX >= closeX && mouseX < closeX + 16 && mouseY >= closeY && mouseY < closeY + 16) {
            this.onClose();
            return true;
        }
        if (this.confirmButtonVisible
                && mouseX >= this.confirmButtonX && mouseX < this.confirmButtonX + 88
                && mouseY >= this.confirmButtonY && mouseY < this.confirmButtonY + 16) {
            ResourceLocation id = this.hovered != null ? this.hovered : this.selected;
            if (id != null) {
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                        new com.superbia.research.ConfirmResearchPayload(id));
            }
            return true;
        }
        if (this.startButtonVisible
                && mouseX >= this.startButtonX && mouseX < this.startButtonX + 88
                && mouseY >= this.startButtonY && mouseY < this.startButtonY + 16) {
            ResourceLocation id = this.hovered != null ? this.hovered : this.selected;
            if (id != null) {
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                        new com.superbia.research.StartResearchPayload(id));
            }
            return true;
        }
        for (int i = 0; i < 4; i++) {
            int x = left + 8 + i * (tabW + 4);
            if (mouseX >= x && mouseX < x + tabW && mouseY >= top + 4
                    && mouseY < top + HEADER + 2) {
                this.tier = i;
                this.selected = null;
                return true;
            }
        }
        if (button == 0 && mouseX >= gridX() && mouseX < gridX() + gridW()
                && mouseY >= gridY() && mouseY < gridY() + gridH()) {
            this.dragging = true;
            this.dragStartX = mouseX;
            this.dragStartY = mouseY;
            this.dragBaseX = dragX;
            this.dragBaseY = dragY;
        }
        var progress = progress();
        for (var entry : nodesForTier()) {
            ResearchDefinition def = entry.getValue();
            if (state(def, entry.getKey(), progress) == 0) {
                continue;
            }
            int x = nodeX(def.x());
            int y = nodeY(def.y());
            if (mouseX >= x && mouseX < x + ICON && mouseY >= y && mouseY < y + ICON) {
                this.selected = entry.getKey();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.dragging && button == 0) {
            this.dragX = Math.max(-320, Math.min(320, this.dragBaseX + (int) (mouseX - this.dragStartX)));
            this.dragY = Math.max(-220, Math.min(220, this.dragBaseY + (int) (mouseY - this.dragStartY)));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int dy = top + panelH - DETAIL_H - 2;
        if (mouseX >= left + 8 && mouseX <= left + panelW / 2
                && mouseY >= dy && mouseY <= top + panelH - 4) {
            this.objectiveScroll = Math.max(0, this.objectiveScroll - (int) Math.signum(scrollY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            this.dragging = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
