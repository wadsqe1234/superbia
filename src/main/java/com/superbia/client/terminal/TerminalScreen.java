package com.superbia.client.terminal;

import com.superbia.guide.GuideData;
import com.superbia.api.GuideEntry;
import com.superbia.api.GuideCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.List;

/** 私人智能终端界面：主屏幕 → 指引 → 阶段 → 条目 → 详情。 */
public class TerminalScreen extends Screen {
    private static final int MAX_W = 340;
    private static final int MAX_H = 240;
    /** 目录列表首行距面板顶部的距离。 */
    private static final int CATEGORY_TOP = 30;
    /** 目录行高。 */
    private static final int CATEGORY_ROW_H = 24;
    /** 目录列表底部留白。 */
    private static final int CATEGORY_BOTTOM_PAD = 10;
    /** 9×9 配方卡统一格距与物品缩放：16px 图标 × 0.75 = 12px，恰好占满一格。 */
    private static final int RECIPE_GRID_COLS = 9;
    private static final int RECIPE_GRID_CELL = 12;
    private static final float RECIPE_ITEM_SCALE = 0.75F;

    private enum Page { HOME, CATEGORIES, LIST, ENTRY }

    private Page page = Page.HOME;
    private int categoryIndex;
    private int categoryScroll;
    private GuideEntry current;
    private int itemPage;
    private int entryScroll;
    private int listScroll;
    private boolean searching;
    private String query = "";
    private final java.util.List<GuideEntry> results = new java.util.ArrayList<>();
    private int recipePage;
    private int recipeArrowX;
    private int recipeArrowY;
    private boolean recipeArrowsVisible;

    private int panelW = MAX_W;
    private int panelH = MAX_H;
    private int left;
    private int top;

    public TerminalScreen() {
        super(Component.translatable("item.superbia.pride_terminal"));
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new TerminalScreen());
    }

    @Override
    protected void init() {
        this.panelW = Math.min(MAX_W, Math.max(260, this.width - 8));
        this.panelH = Math.min(MAX_H, Math.max(180, this.height - 8));
        this.left = (this.width - panelW) / 2;
        this.top = (this.height - panelH) / 2;
    }


    // ------------------------------------------------------------------ 渲染

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        // 机身
        graphics.fill(left - 2, top - 2, left + panelW + 2, top + panelH + 2, 0xFF172033);
        // 星海终端：三段渐变 + 内缘光的面板底
        com.superbia.client.AstralUi.paintPanel(graphics, left, top, panelW, panelH);
        graphics.renderOutline(left, top, panelW, panelH, 0xFFB6C6E4);

        // 顶栏
        graphics.fill(left + 1, top + 1, left + panelW - 1, top + 20, 0xFF62749A);
        drawFitted(graphics, Component.translatable(headerKey()),
                left + panelW / 2, top + 6, panelW - 76, 0xFFF2F6FF, true);

        // 返回 / 关闭
        if (this.page != Page.HOME) {
            graphics.drawString(this.font, "←", left + 8, top + 6, 0xFFD2DDF0, false);
        }
        graphics.drawString(this.font, "✕", left + panelW - 14, top + 6, 0xFFFF9E9E, false);
        // 搜索按钮（放大镜：玻璃杯图标）
        graphics.pose().pushPose();
        graphics.pose().translate(left + panelW - 34, top + 3, 0);
        graphics.pose().scale(0.75F, 0.75F, 1.0F);
        graphics.renderItem(new ItemStack(net.minecraft.world.item.Items.SPYGLASS), 0, 0);
        graphics.pose().popPose();

        if (this.searching) {
            renderSearch(graphics);
            return;
        }
        switch (this.page) {
            case HOME -> renderHome(graphics);
            case CATEGORIES -> renderCategories(graphics);
            case LIST -> renderList(graphics);
            case ENTRY -> renderEntry(graphics);
        }
    }

    /** 顶栏标题：列表页显示阶段名，条目页显示条目标题。 */
    private String headerKey() {
        return switch (this.page) {
            case HOME -> "guide.superbia.home.title";
            case CATEGORIES -> "guide.superbia.app.guide";
            case LIST -> "guide.superbia.category."
                    + GuideCategory.values()[this.categoryIndex].getSerializedName();
            case ENTRY -> this.current == null ? "guide.superbia.app.guide"
                    : "guide.superbia." + this.current.id() + ".title";
        };
    }

    private static final int APP_CELL_W = 56;
    private static final int APP_CELL_H = 64;

    /** APP 图标在网格中的位置（左上角起排）。 */
    private int appX(int index) {
        return left + 16 + (index % 4) * APP_CELL_W;
    }

    private int appY(int index) {
        return top + 30 + (index / 4) * APP_CELL_H;
    }

    private void renderHome(GuiGraphics graphics) {
        // 以后新增 APP：在这里按顺序画即可（index 0 = 指引）
        int index = 0;
        int x = appX(index);
        int y = appY(index);
        graphics.fill(x - 2, y - 2, x + 44, y + 44, 0xFF62749A);
        graphics.renderOutline(x - 2, y - 2, 44, 44, 0xFF2C3C58);
        graphics.pose().pushPose();
        graphics.pose().translate(x + 5, y + 5, 0);
        graphics.pose().scale(2.0F, 2.0F, 1.0F);
        graphics.renderItem(new ItemStack(net.minecraft.world.item.Items.WRITABLE_BOOK), 0, 0);
        graphics.pose().popPose();
        Component guideLabel = Component.translatable("guide.superbia.app.guide");
        graphics.drawString(this.font, guideLabel,
                x - 2 + (46 - this.font.width(guideLabel)) / 2, y + 48, 0xFFD6E0F2, false);

        // index 1 = 存储（只发 C2S 打开请求，由服务端打开存储终端菜单）
        int storageIndex = 1;
        int sx = appX(storageIndex);
        int sy = appY(storageIndex);
        graphics.fill(sx - 2, sy - 2, sx + 44, sy + 44, 0xFF62749A);
        graphics.renderOutline(sx - 2, sy - 2, 44, 44, 0xFF2C3C58);
        graphics.pose().pushPose();
        graphics.pose().translate(sx + 5, sy + 5, 0);
        graphics.pose().scale(2.0F, 2.0F, 1.0F);
        graphics.renderItem(new ItemStack(com.superbia.ModItems.ARTIFICIAL_BLACKHOLE_MOBILE_READER.get()), 0, 0);
        graphics.pose().popPose();
        Component storageLabel = Component.translatable("guide.superbia.app.storage");
        graphics.drawString(this.font, storageLabel,
                sx - 2 + (46 - this.font.width(storageLabel)) / 2, sy + 48, 0xFFD6E0F2, false);
    }

    private void renderCategories(GuiGraphics graphics) {
        GuideCategory[] categories = GuideCategory.values();
        int visible = visibleCategoryRows();
        this.categoryScroll = Math.max(0, Math.min(this.categoryScroll,
                Math.max(0, categories.length - visible)));
        int end = Math.min(categories.length, this.categoryScroll + visible);
        for (int i = this.categoryScroll; i < end; i++) {
            int y = top + CATEGORY_TOP + (i - this.categoryScroll) * CATEGORY_ROW_H;
            graphics.fill(left + 12, y, left + panelW - 12, y + 24,
                    i == this.categoryIndex ? 0xFF4E6086 : 0xFF62749A);
            graphics.renderOutline(left + 12, y, panelW - 24, 24, 0xFF2C3C58);
            int count = GuideData.visible(categories[i]).size();
            drawFitted(graphics, Component.translatable(
                    "guide.superbia.category." + categories[i].getSerializedName()),
                    left + 20, y + 8, panelW - 68, 0xFFF2F6FF, false);
            graphics.drawString(this.font, "(" + count + ")", left + panelW - 40, y + 8,
                    0xFFD2DDF0, false);
        }
        // 目录数量超出可见行数时显示滚动条。
        if (categories.length > visible) {
            int trackX = left + panelW - 8;
            int trackTop = top + CATEGORY_TOP;
            int trackBottom = top + panelH - CATEGORY_BOTTOM_PAD;
            graphics.fill(trackX, trackTop, trackX + 3, trackBottom, 0xFF263248);
            int trackHeight = trackBottom - trackTop;
            int thumbHeight = Math.max(8, trackHeight * visible / categories.length);
            int thumbTop = trackTop + (trackHeight - thumbHeight) * this.categoryScroll
                    / Math.max(1, categories.length - visible);
            graphics.fill(trackX, thumbTop, trackX + 3, thumbTop + thumbHeight, 0xFFC6D4EA);
        }
    }

    /** 当前面板高度下目录列表可同时显示的行数。 */
    private int visibleCategoryRows() {
        return Math.max(1, (panelH - CATEGORY_TOP - CATEGORY_BOTTOM_PAD) / CATEGORY_ROW_H);
    }

    private int maxCategoryScroll() {
        return Math.max(0, GuideCategory.values().length - visibleCategoryRows());
    }

    /** 调整滚动位置，使指定目录落在可见行内。 */
    private void ensureCategoryVisible(int index) {
        int visible = visibleCategoryRows();
        if (index < this.categoryScroll) {
            this.categoryScroll = index;
        } else if (index >= this.categoryScroll + visible) {
            this.categoryScroll = index - visible + 1;
        }
        this.categoryScroll = Math.max(0, Math.min(this.categoryScroll, maxCategoryScroll()));
    }

    private List<GuideEntry> visibleEntries() {
        return GuideData.visible(GuideCategory.values()[this.categoryIndex]);
    }

    private int listRowCount() {
        return Math.max(1, (panelH - 60) / 24);
    }

    private void renderList(GuiGraphics graphics) {
        List<GuideEntry> entries = visibleEntries();
        if (entries.isEmpty()) {
            graphics.drawString(this.font, Component.translatable("guide.superbia.empty"),
                    left + 16, top + 34, 0xFFB8C6DC, false);
            return;
        }
        int visible = listRowCount();
        this.listScroll = Math.max(0, Math.min(this.listScroll, Math.max(0, entries.size() - visible)));
        int end = Math.min(entries.size(), this.listScroll + visible);
        for (int i = this.listScroll; i < end; i++) {
            GuideEntry entry = entries.get(i);
            int y = top + 28 + (i - this.listScroll) * 24;
            graphics.fill(left + 10, y, left + panelW - 10, y + 20, 0xFF62749A);
            graphics.renderOutline(left + 10, y, panelW - 20, 20, 0xFF2C3C58);
            var item = BuiltInRegistries.ITEM.get(entry.icon());
            if (item != null) {
                graphics.renderItem(new ItemStack(item), left + 14, y + 2);
            }
            drawFitted(graphics,
                    Component.translatable("guide.superbia." + entry.id() + ".title"),
                    left + 36, y + 6, panelW - 60, 0xFFF2F6FF, false);
        }
        // 滚动条
        if (entries.size() > visible) {
            int trackX = left + panelW - 8;
            int trackTop = top + 28;
            int trackBottom = top + panelH - 10;
            graphics.fill(trackX, trackTop, trackX + 3, trackBottom, 0xFF263248);
            int trackHeight = trackBottom - trackTop;
            int thumbHeight = Math.max(8, trackHeight * visible / entries.size());
            int thumbTop = trackTop + (trackHeight - thumbHeight) * this.listScroll
                    / Math.max(1, entries.size() - visible);
            graphics.fill(trackX, thumbTop, trackX + 3, thumbTop + thumbHeight, 0xFFC6D4EA);
        }
    }

    // ------------------------------------------------------------------ 搜索

    private void recomputeResults() {
        this.results.clear();
        String q = this.query.toLowerCase(java.util.Locale.ROOT).trim();
        if (q.isEmpty()) {
            return;
        }
        for (GuideEntry entry : GuideData.client().values()) {
            String title = Component.translatable("guide.superbia." + entry.id() + ".title")
                    .getString().toLowerCase(java.util.Locale.ROOT);
            String text = Component.translatable("guide.superbia." + entry.id() + ".text")
                    .getString().toLowerCase(java.util.Locale.ROOT);
            boolean hit = title.contains(q) || text.contains(q) || entry.id().contains(q);
            if (!hit) {
                for (String alias : entry.aliases()) {
                    if (alias.toLowerCase(java.util.Locale.ROOT).contains(q)) {
                        hit = true;
                        break;
                    }
                }
            }
            if (hit) {
                this.results.add(entry);
            }
        }
    }

    private void renderSearch(GuiGraphics graphics) {
        int x = left + 12;
        int y = top + 24;
        int w = panelW - 24;
        graphics.fill(x, y, x + w, y + 16, 0xFF34435F);
        graphics.renderOutline(x, y, w, 16, 0xFFAFC4E4);
        graphics.drawString(this.font, "🔍", x + 3, y + 4, 0xFFD2DDF0, false);
        String shown = this.query.isEmpty()
                ? Component.translatable("guide.superbia.search.hint").getString()
                : this.query;
        graphics.drawString(this.font, shown, x + 16, y + 4,
                this.query.isEmpty() ? 0xFFA9B8D0 : 0xFFF2F6FF, false);
        if (this.query.isEmpty()) {
            return;
        }
        if (this.results.isEmpty()) {
            graphics.drawString(this.font, Component.translatable("guide.superbia.search.none"),
                    x + 4, y + 26, 0xFFB8C6DC, false);
            return;
        }
        int row = 22;
        for (int i = 0; i < this.results.size() && i < 6; i++) {
            GuideEntry entry = this.results.get(i);
            int ry = y + 24 + i * row;
            graphics.fill(x, ry, x + w, ry + 18, 0xFF62749A);
            var item = BuiltInRegistries.ITEM.get(entry.icon());
            if (item != null) {
                graphics.renderItem(new ItemStack(item), x + 3, ry + 1);
            }
            drawFitted(graphics,
                    Component.translatable("guide.superbia." + entry.id() + ".title"),
                    x + 22, ry + 5, w - 30, 0xFFF2F6FF, false);
        }
    }

    private void renderEntry(GuiGraphics graphics) {
        if (this.current == null) {
            return;
        }
        int x = left + 12;
        int y = top + 26;
        int colW = panelW / 2 - 18;

        this.recipeArrowsVisible = false;

        // 左：正文（可滚动，超出区域裁剪）
        int textTop = top + 22;
        int textBottomEdge = top + panelH - 4;
        graphics.enableScissor(x, textTop, x + colW, textBottomEdge);
        int textBottom = drawRichText(graphics, Component.translatable(
                        "guide.superbia." + this.current.id() + ".text").getString(),
                x, y - this.entryScroll, colW, 0xFFD6E0F2);

        // 可选：tips（存在语言键时显示）
        String tipKey = "guide.superbia." + this.current.id() + ".tips";
        if (net.minecraft.client.resources.language.I18n.exists(tipKey)) {
            int tipY = textBottom + 16;
            graphics.drawString(this.font, Component.translatable("guide.superbia.tips"),
                    x, tipY, 0xFFFFE08A, false);
            drawRichText(graphics, Component.translatable(tipKey).getString(),
                    x, tipY + 13, colW, 0xFFEAD9A8);
        }
        graphics.disableScissor();

        // 右：物品 + 配方
        int rx = left + panelW / 2 + 6;
        int iy = y;
        List<ResourceLocation> items = this.current.items();
        int perPage = 12;                       // 4 行 × 3 列
        int pages = Math.max(1, (items.size() + perPage - 1) / perPage);
        this.itemPage = Math.max(0, Math.min(this.itemPage, pages - 1));
        int from = this.itemPage * perPage;
        int shown = 0;
        for (int i = from; i < items.size() && shown < perPage; i++, shown++) {
            var item = BuiltInRegistries.ITEM.get(items.get(i));
            if (item == null) {
                continue;
            }
            int cx = rx + (shown % 3) * 18;
            int cy = iy + (shown / 3) * 18;
            ItemStack shownStack = new ItemStack(item);
            graphics.renderItem(shownStack, cx, cy);
            graphics.renderItemDecorations(this.font, shownStack, cx, cy);
        }
        int rows = Math.max(1, (Math.min(perPage, items.size() - from) + 2) / 3);
        y += rows * 18 + 4;
        // 多页时画翻页按钮
        if (pages > 1) {
            graphics.drawString(this.font, "‹", rx, y, 0xFFD2DDF0, false);
            graphics.drawString(this.font, "›", rx + 14, y, 0xFFD2DDF0, false);
            graphics.drawString(this.font, (this.itemPage + 1) + "/" + pages,
                    rx + 28, y, 0xFFD2DDF0, false);
            y += 10;
        }

        // 多方块搭建示意（可选）
        if (!this.current.structure().isEmpty()) {
            graphics.drawString(this.font, Component.translatable("guide.superbia.structure"),
                    rx, y, 0xFFD2DDF0, false);
            y += 12;
            int layerW = 3 * 10 + 8;
            for (int layer = 0; layer < this.current.structure().size(); layer++) {
                java.util.List<String> layerRows = this.current.structure().get(layer);
                int lx = rx + layer * layerW;
                for (int row = 0; row < layerRows.size(); row++) {
                    String line = layerRows.get(row);
                    for (int col = 0; col < line.length(); col++) {
                        ItemStack stack = structureBlock(line.charAt(col));
                        if (stack.isEmpty()) {
                            continue;
                        }
                        graphics.pose().pushPose();
                        graphics.pose().translate(lx + col * 10, y + row * 10, 0);
                        graphics.pose().scale(0.625F, 0.625F, 1.0F);
                        graphics.renderItem(stack, 0, 0);
                        graphics.pose().popPose();
                    }
                }
            }
            y += 3 * 10 + 4;
        }

        graphics.drawString(this.font, Component.translatable("guide.superbia.recipe"),
                rx, y, 0xFFD2DDF0, false);
        if (!this.current.machine().isBlank()) {
            drawStation(graphics, rx, y, machineStack(this.current.machine()));
            y += 12;
            switch (this.current.machine()) {
                case "origin_analyst" -> {
                    drawAnalystConversions(graphics, rx, y);
                    return;
                }
                case "pride_matter_compressor" -> {
                    drawCompressorRecipe(graphics, rx, y);
                    return;
                }
                case "dark_matter_lab" -> {
                    drawLabRecipe(graphics, rx, y);
                    return;
                }
                case "nether_pressure_cooker" -> {
                    drawNetherPressureCoreRecipe(graphics, rx, y);
                    return;
                }
                default -> {
                }
            }
        }
        // 在“配方”右侧显示合成站（图标 + 名称）
        if (!this.current.recipes().isEmpty()) {
            var level0 = Minecraft.getInstance().level;
            var holder0 = level0 == null ? java.util.Optional.<RecipeHolder<?>>empty()
                    : level0.getRecipeManager().byKey(this.current.recipes().get(0));
            if (holder0.isPresent()) {
                drawStation(graphics, rx, y, stationStack(holder0.get().value()));
            }
        }
        y += 12;
        drawRecipeCard(graphics, rx, y, panelW / 2 - 18);
    }

    /** 配方卡片：9×9 图案按图案绘制，其它类型用原料网格。 */
    private void drawRecipeCard(GuiGraphics graphics, int x, int y, int width) {
        if (this.current == null || this.current.recipes().isEmpty()) {
            drawFitted(graphics, Component.translatable("guide.superbia.recipe.missing"),
                    x, y, width, 0xFFA9B8D0, false);
            return;
        }
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        int recipeCount = this.current.recipes().size();
        this.recipePage = Math.max(0, Math.min(this.recipePage, recipeCount - 1));
        ResourceLocation recipeId = this.current.recipes().get(this.recipePage);
        var holder = level.getRecipeManager().byKey(recipeId);
        if (holder.isEmpty()) {
            drawFitted(graphics, Component.translatable("guide.superbia.recipe.missing"),
                    x, y, width, 0xFFA9B8D0, false);
            return;
        }
        var recipe = holder.get().value();
        ItemStack result = recipe.getResultItem(level.registryAccess());

        if (recipe instanceof net.minecraft.world.item.crafting.SmithingTransformRecipe) {
            drawSmithingRow(graphics, result, x, y);
            drawRecipeArrows(graphics, x, y + 24);
            return;
        }
        if (recipe instanceof com.superbia.recipe.PrideCraftingTableRecipe forge) {
            int gridSize = 9 * 12;
            drawPatternGrid(graphics, forge, x, y);
            graphics.drawString(this.font, "→", x + gridSize + 4, y + gridSize / 2 - 4,
                    0xFFD2DDF0, false);
            graphics.renderItem(result, x + gridSize + 14, y + gridSize / 2 - 8);
            graphics.renderItemDecorations(this.font, result, x + gridSize + 14, y + gridSize / 2 - 8);
            drawRecipeArrows(graphics, x, y + gridSize + 4);
            return;
        }
        if (recipe instanceof com.superbia.recipe.PrideShapelessRecipe shapeless) {
            // Shapeless: order/position is irrelevant, so show the required ingredients as a grid
            // that wraps after nine items per row, matching the 9x9 Precision Matter Crafting Table.
            List<Ingredient> unordered = shapeless.ingredients();
            int count = unordered.size();
            int cols = RECIPE_GRID_COLS;
            int rows = Math.max(1, (count + cols - 1) / cols);
            int cell = RECIPE_GRID_CELL;
            for (int i = 0; i < count; i++) {
                drawRecipeIngredient(graphics, unordered.get(i),
                        x + (i % cols) * cell, y + (i / cols) * cell);
            }
            int blockW = cols * cell;
            int blockH = rows * cell;
            int arrowX;
            int resultX;
            int resultY;
            int arrowsY;
            if (width >= blockW + 30) {
                arrowX = x + blockW + 4;
                resultX = x + blockW + 14;
                resultY = y + Math.max(0, (blockH - 16) / 2);
                arrowsY = y + blockH + 4;
                graphics.drawString(this.font, "→", arrowX, y + Math.max(0, blockH / 2 - 4),
                        0xFFD2DDF0, false);
            } else {
                // Narrow panel: keep all nine columns and put the arrow + result under the grid.
                graphics.drawString(this.font, "→", x, y + blockH + 6, 0xFFD2DDF0, false);
                resultX = x + 12;
                resultY = y + blockH + 2;
                arrowsY = y + blockH + 22;
            }
            graphics.renderItem(result, resultX, resultY);
            graphics.renderItemDecorations(this.font, result, resultX, resultY);
            drawRecipeArrows(graphics, x, arrowsY);
            return;
        }

        List<Ingredient> ingredients = recipe.getIngredients();
        int cols = ingredients.size() <= 4 ? 2 : 3;
        int cell = 16;
        for (int i = 0; i < ingredients.size() && i < 9; i++) {
            ItemStack[] options = ingredients.get(i).getItems();
            if (options.length == 0) {
                continue;
            }
            int cx = x + (i % cols) * cell;
            int cy = y + (i / cols) * cell;
            graphics.renderItem(options[0], cx, cy);
        }
        int rows = Math.min(3, (ingredients.size() + cols - 1) / cols);
        graphics.drawString(this.font, "→", x + cols * cell + 4, y + rows * cell / 2 - 4,
                0xFFD2DDF0, false);
        graphics.renderItem(result, x + cols * cell + 14, y + rows * cell / 2 - 8);
        graphics.renderItemDecorations(this.font, result, x + cols * cell + 14, y + rows * cell / 2 - 8);
        drawRecipeArrows(graphics, x, y + rows * cell + 4);
    }

    /** 多配方：卡片下方画 ‹ n/m ›。 */
    private void drawRecipeArrows(GuiGraphics graphics, int x, int y) {
        int count = this.current == null ? 0 : this.current.recipes().size();
        if (count <= 1) {
            return;
        }
        this.recipeArrowX = x;
        this.recipeArrowY = y;
        this.recipeArrowsVisible = true;
        graphics.drawString(this.font, "‹", x, y, 0xFFD2DDF0, false);
        graphics.drawString(this.font, "›", x + 14, y, 0xFFD2DDF0, false);
        graphics.drawString(this.font, (this.recipePage + 1) + "/" + count,
                x + 28, y, 0xFFD2DDF0, false);
    }

    /** 锻造台升级：模板 + 钻石装备 + 人造基岩 → 产物。 */
    private void drawSmithingRow(GuiGraphics graphics, ItemStack result, int x, int y) {
        ItemStack template = new ItemStack(
                com.superbia.ModItems.ARTIFICIAL_BEDROCK_SMITHING_TEMPLATE.get());
        ItemStack addition = new ItemStack(com.superbia.ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get());
        ItemStack base = diamondBaseFor(result);
        graphics.renderItem(template, x, y);
        graphics.renderItem(base, x + 18, y);
        graphics.renderItem(addition, x + 36, y);
        graphics.drawString(this.font, "→", x + 56, y + 4, 0xFFD2DDF0, false);
        graphics.renderItem(result, x + 68, y);
        graphics.renderItemDecorations(this.font, result, x + 68, y);
    }

    /** 由产物推导对应的钻石基础装备（锻造台的基底槽）。 */
    private ItemStack diamondBaseFor(ItemStack result) {
        String path = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(result.getItem()).getPath();
        String suffix = path.substring(path.lastIndexOf('_') + 1);
        String diamond = switch (suffix) {
            case "sword", "pickaxe", "axe", "shovel", "hoe", "helmet",
                 "chestplate", "leggings", "boots" -> "diamond_" + suffix;
            case "bow" -> "bow";
            default -> "";
        };
        if (diamond.isEmpty()) {
            return ItemStack.EMPTY;
        }
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .get(ResourceLocation.withDefaultNamespace(diamond));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** 本源解析器：九种材料 → 对应核心（数量取配置）。 */
    private void drawAnalystConversions(GuiGraphics graphics, int x, int y) {
        int need = com.superbia.block.OriginAnalystBlockEntity.target();
        net.minecraft.world.item.Item[][] table =
                com.superbia.block.OriginAnalystBlockEntity.CONVERSIONS;
        for (int i = 0; i < table.length; i++) {
            int ry = y + i * 12;
            ItemStack in = new ItemStack(table[i][0]);
            ItemStack out = new ItemStack(table[i][1]);
            graphics.pose().pushPose();
            graphics.pose().translate(x, ry, 0);
            graphics.pose().scale(0.75F, 0.75F, 1.0F);
            graphics.renderItem(in, 0, 0);
            graphics.pose().popPose();
            graphics.drawString(this.font,
                    Component.translatable("guide.superbia.multiply", need),
                    x + 14, ry + 2, 0xFFD0DCEF, false);
            graphics.drawString(this.font, "→", x + 48, ry + 2, 0xFFD2DDF0, false);
            graphics.pose().pushPose();
            graphics.pose().translate(x + 60, ry, 0);
            graphics.pose().scale(0.75F, 0.75F, 1.0F);
            graphics.renderItem(out, 0, 0);
            graphics.pose().popPose();
        }
        // 这一行允许手动换行：按 \n 拆成多行绘制（与其它条目一致）
        String catalystLine = Component.translatable("guide.superbia.machine.catalyst").getString();
        int lineY = y + table.length * 12 + 4;
        for (String part : catalystLine.split("\\n")) {
            drawFitted(graphics, Component.literal(part), x, lineY,
                    left + panelW - 8 - x, 0xFFB8C6DC, false);
            lineY += 10;
        }
    }

    /** 搭建示意的字符 → 方块。 */
    private ItemStack structureBlock(char c) {
        ResourceLocation id = switch (c) {
            case 'N' -> ResourceLocation.withDefaultNamespace("nether_bricks");
            case 'B' -> ResourceLocation.fromNamespaceAndPath("superbia", "artificial_bedrock");
            case 'C' -> ResourceLocation.fromNamespaceAndPath("superbia", "nether_pressure_core");
            case 'S' -> ResourceLocation.fromNamespaceAndPath("superbia", "nether_pressure_shell");
            default -> null;
        };
        if (id == null) {
            return ItemStack.EMPTY;
        }
        var item = BuiltInRegistries.ITEM.get(id);
        if (item != null && item != net.minecraft.world.item.Items.AIR) {
            return new ItemStack(item);
        }
        var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(id);
        if (block != null) {
            return new ItemStack(block);
        }
        return ItemStack.EMPTY;
    }

    /** 该配方在哪个方块上合成（用于标题右侧提示）。 */
    private ItemStack stationStack(net.minecraft.world.item.crafting.Recipe<?> recipe) {
        if (recipe instanceof com.superbia.recipe.PrideCraftingTableRecipe
                || recipe instanceof com.superbia.recipe.PrideShapelessRecipe) {
            return new ItemStack(com.superbia.ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get());
        }
        if (recipe instanceof net.minecraft.world.item.crafting.SmithingRecipe) {
            return new ItemStack(net.minecraft.world.item.Items.SMITHING_TABLE);
        }
        if (recipe instanceof net.minecraft.world.item.crafting.CraftingRecipe) {
            return new ItemStack(net.minecraft.world.item.Items.CRAFTING_TABLE);
        }
        return ItemStack.EMPTY;
    }

    /**
     * The single canonical drawing style for one 9×9 recipe ingredient: translate to the cell,
     * render a 16×16 item at 0.75 scale (12×12 px) inside the 12 px cell. Shaped and shapeless
     * cards both call this method so their icon size and spacing can never diverge.
     */
    private void drawRecipeIngredient(GuiGraphics graphics, Ingredient ingredient, int x, int y) {
        ItemStack[] options = ingredient.getItems();
        if (options.length == 0) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(RECIPE_ITEM_SCALE, RECIPE_ITEM_SCALE, 1.0F);
        graphics.renderItem(options[0], 0, 0);
        graphics.pose().popPose();
    }

    /** 按 9×9 图案绘制（每个非空格子画对应材料，统一 0.75 缩放为 12px）；仅展示时将有效图案居中。 */
    private void drawPatternGrid(GuiGraphics graphics,
                                 com.superbia.recipe.PrideCraftingTableRecipe forge, int x, int y) {
        int cell = RECIPE_GRID_CELL;
        List<String> rows = forge.pattern();
        int minRow = RECIPE_GRID_COLS, maxRow = -1, minCol = RECIPE_GRID_COLS, maxCol = -1;
        for (int row = 0; row < RECIPE_GRID_COLS && row < rows.size(); row++) {
            String line = rows.get(row);
            for (int col = 0; col < RECIPE_GRID_COLS && col < line.length(); col++) {
                if (line.charAt(col) != ' ') {
                    minRow = Math.min(minRow, row);
                    maxRow = Math.max(maxRow, row);
                    minCol = Math.min(minCol, col);
                    maxCol = Math.max(maxCol, col);
                }
            }
        }
        if (maxRow < minRow || maxCol < minCol) {
            return;
        }
        // Display-only centering: matching still uses the recipe's trimmed footprint at any offset.
        int offRow = (RECIPE_GRID_COLS - (maxRow - minRow + 1)) / 2;
        int offCol = (RECIPE_GRID_COLS - (maxCol - minCol + 1)) / 2;
        for (int row = minRow; row <= maxRow; row++) {
            String line = rows.get(row);
            for (int col = minCol; col <= maxCol && col < line.length(); col++) {
                char c = line.charAt(col);
                if (c == ' ') {
                    continue;
                }
                Ingredient ing = forge.keyMap().get(String.valueOf(c));
                if (ing == null) {
                    continue;
                }
                drawRecipeIngredient(graphics, ing,
                        x + (offCol + col - minCol) * cell,
                        y + (offRow + row - minRow) * cell);
            }
        }
    }

    /** 支持 {{item:ns:id}} 内联图标的文本绘制。 */
    private int drawRichText(GuiGraphics graphics, String text, int x, int y, int maxWidth, int color) {
        int cx = x;
        int cy = y;
        int i = 0;
        while (i < text.length()) {
            int start = text.indexOf("{{item:", i);
            if (start < 0) {
                cy = drawWrapped(graphics, text.substring(i), cx, cy, maxWidth, color);
                break;
            }
            if (start > i) {
                cy = drawWrapped(graphics, text.substring(i, start), cx, cy, maxWidth, color);
            }
            int end = text.indexOf("}}", start);
            if (end < 0) {
                break;
            }
            String id = text.substring(start + 7, end);
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null) {
                var item = BuiltInRegistries.ITEM.get(rl);
                if (item != null) {
                    String name = item.getDescription().getString();
                    int w = this.font.width(name) + 11;
                    if (cx + w > x + maxWidth) {
                        cx = x;
                        cy += 10;
                    }
                    graphics.renderItem(new ItemStack(item), cx, cy - 2);
                    graphics.drawString(this.font, name, cx + 10, cy, color, false);
                    cx += w;
                }
            }
            i = end + 2;
        }
        return cy;
    }

    /** 按“词”换行（中文逐字、西文按空格断行），返回最后一行的 y。 */
    private int drawWrapped(GuiGraphics graphics, String text, int x, int y, int maxWidth, int color) {
        int cy = y;
        StringBuilder line = new StringBuilder();
        for (String token : lineTokens(text)) {
            if ("\n".equals(token)) {
                graphics.drawString(this.font, line.toString(), x, cy, color, false);
                line.setLength(0);
                cy += 10;
                continue;
            }
            if (this.font.width(line.toString() + token) > maxWidth && line.length() > 0) {
                graphics.drawString(this.font, line.toString(), x, cy, color, false);
                line.setLength(0);
                cy += 10;
                if (" ".equals(token)) {
                    continue;
                }
            }
            // 单个超长单词：按字符硬断
            if (line.length() == 0 && this.font.width(token) > maxWidth) {
                for (int i = 0; i < token.length(); i++) {
                    char c = token.charAt(i);
                    String trial = line.toString() + c;
                    if (this.font.width(trial) > maxWidth && line.length() > 0) {
                        graphics.drawString(this.font, line.toString(), x, cy, color, false);
                        line.setLength(0);
                        cy += 10;
                    }
                    line.append(c);
                }
                continue;
            }
            line.append(token);
        }
        if (line.length() > 0) {
            graphics.drawString(this.font, line.toString(), x, cy, color, false);
        }
        return cy;
    }

    /** 把文本切成换行用的 token：中文逐字、西文整词、空格与换行单独成 token。 */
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
            boolean wide = c >= 0x2E80;   // CJK 及全角符号
            if (wide) {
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

    /** 文本超过可用宽度时按比例缩小绘制（标题/名称用）。 */
    private void drawFitted(GuiGraphics graphics, Component text, int x, int y,
                            int maxWidth, int color, boolean centered) {
        String raw = text.getString();
        int w = this.font.width(raw);
        if (w <= maxWidth || maxWidth <= 0) {
            if (centered) {
                graphics.drawString(this.font, raw, x - w / 2, y, color, false);
            } else {
                graphics.drawString(this.font, raw, x, y, color, false);
            }
            return;
        }
        float scale = Math.max(0.5F, maxWidth / (float) w);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(this.font, raw, centered ? -w / 2 : 0, 0, color, false);
        graphics.pose().popPose();
    }

    private void openEntry(GuideEntry entry) {
        this.current = entry;
        // 切到条目所属阶段，这样返回时会回到正确的目录页
        this.categoryIndex = entry.category().ordinal();
        this.listScroll = 0;
        this.itemPage = 0;
        this.recipePage = 0;
        this.entryScroll = 0;
        this.page = Page.ENTRY;
    }

    // ------------------------------------------------------------------ 交互

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.page == Page.CATEGORIES && !this.searching) {
            this.categoryScroll = Math.max(0, Math.min(maxCategoryScroll(),
                    this.categoryScroll - (int) Math.signum(scrollY)));
            return true;
        }
        if (this.page == Page.LIST && !this.searching) {
            this.listScroll = Math.max(0, this.listScroll - (int) Math.signum(scrollY));
            return true;
        }
        if (this.page == Page.ENTRY && mouseX >= left + 8
                && mouseX <= left + panelW / 2 - 5
                && mouseY >= top + 22 && mouseY <= top + panelH - 4) {
            this.entryScroll = Math.max(0, this.entryScroll - (int) Math.signum(scrollY) * 10);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 关闭
        if (mouseX >= left + panelW - 18 && mouseX <= left + panelW - 2
                && mouseY >= top + 2 && mouseY <= top + 18) {
            this.onClose();
            return true;
        }
        // 搜索按钮（✕ 左侧）
        if (mouseX >= left + panelW - 36 && mouseX <= left + panelW - 20
                && mouseY >= top + 2 && mouseY <= top + 18) {
            this.searching = !this.searching;
            this.query = "";
            this.results.clear();
            return true;
        }
        // 搜索结果点击
        if (this.searching) {
            int x = left + 12;
            int y = top + 24;
            int w = panelW - 24;
            for (int i = 0; i < this.results.size() && i < 6; i++) {
                int ry = y + 24 + i * 22;
                if (mouseX >= x && mouseX <= x + w && mouseY >= ry && mouseY <= ry + 18) {
                    this.openEntry(this.results.get(i));
                    this.searching = false;
                    return true;
                }
            }
            return true;
        }
        // 返回
        if (this.page != Page.HOME && mouseX >= left + 2 && mouseX <= left + 18
                && mouseY >= top + 2 && mouseY <= top + 18) {
            this.page = switch (this.page) {
                case LIST -> Page.CATEGORIES;
                case ENTRY -> Page.LIST;
                default -> Page.HOME;
            };
            if (this.page == Page.CATEGORIES) {
                ensureCategoryVisible(this.categoryIndex);
            }
            return true;
        }

        switch (this.page) {
            case HOME -> {
                int x = appX(0);
                int y = appY(0);
                if (mouseX >= x - 2 && mouseX <= x + 44 && mouseY >= y - 2 && mouseY <= y + 44) {
                    this.page = Page.CATEGORIES;
                    ensureCategoryVisible(this.categoryIndex);
                    return true;
                }
                int sx = appX(1);
                int sy = appY(1);
                if (mouseX >= sx - 2 && mouseX <= sx + 44 && mouseY >= sy - 2 && mouseY <= sy + 44) {
                    net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                            com.superbia.storage.net.StorageOpenRequestPayload.INSTANCE);
                    return true;
                }
            }
            case CATEGORIES -> {
                int visible = visibleCategoryRows();
                this.categoryScroll = Math.max(0, Math.min(this.categoryScroll, maxCategoryScroll()));
                int end = Math.min(GuideCategory.values().length, this.categoryScroll + visible);
                for (int i = this.categoryScroll; i < end; i++) {
                    int y = top + CATEGORY_TOP + (i - this.categoryScroll) * CATEGORY_ROW_H;
                    if (mouseX >= left + 12 && mouseX <= left + panelW - 12
                            && mouseY >= y && mouseY <= y + 24) {
                        this.categoryIndex = i;
                        this.listScroll = 0;
                        this.page = Page.LIST;
                        return true;
                    }
                }
            }
            case LIST -> {
                // 命中判定必须与渲染一致：渲染从 listScroll 开始画、只画 listRowCount() 行；
                // 之前这里从 0 开始取 entries.get(i)，滚动后点到的是列表顶部的条目。
                List<GuideEntry> entries = visibleEntries();
                int rows = listRowCount();
                for (int i = this.listScroll; i < entries.size() && i < this.listScroll + rows; i++) {
                    int y = top + 28 + (i - this.listScroll) * 24;
                    if (mouseX >= left + 10 && mouseX <= left + panelW - 10
                            && mouseY >= y && mouseY <= y + 20) {
                        this.current = entries.get(i);
                        this.itemPage = 0;
                        this.entryScroll = 0;
                        this.recipePage = 0;
                        this.page = Page.ENTRY;
                        return true;
                    }
                }
            }
            case ENTRY -> {
                // 配方翻页：使用渲染时记录的真实坐标
                if (this.recipeArrowsVisible && this.current != null) {
                    int pages = this.current.recipes().size();
                    if (mouseY >= this.recipeArrowY - 2 && mouseY <= this.recipeArrowY + 14) {
                        if (mouseX >= this.recipeArrowX && mouseX <= this.recipeArrowX + 11
                                && this.recipePage > 0) {
                            this.recipePage--;
                            return true;
                        }
                        if (mouseX >= this.recipeArrowX + 13 && mouseX <= this.recipeArrowX + 25
                                && this.recipePage < pages - 1) {
                            this.recipePage++;
                            return true;
                        }
                    }
                }
                if (this.current != null && !this.current.items().isEmpty()) {
                    int pages = (this.current.items().size() + 11) / 12;
                    if (pages > 1) {
                        int rows = Math.max(1, (Math.min(12,
                                this.current.items().size() - this.itemPage * 12) + 2) / 3);
                        int ry = top + 26 + rows * 18 + 4;
                        int rx = left + panelW / 2 + 6;
                        if (mouseY >= ry && mouseY <= ry + 10) {
                            if (mouseX >= rx && mouseX <= rx + 10 && this.itemPage > 0) {
                                this.itemPage--;
                                return true;
                            }
                            if (mouseX >= rx + 14 && mouseX <= rx + 24
                                    && this.itemPage < pages - 1) {
                                this.itemPage++;
                                return true;
                            }
                        }
                    }
                }
            }
            default -> {
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (this.searching && !Character.isISOControl(codePoint)) {
            this.query += codePoint;
            recomputeResults();
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.searching) {
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                this.searching = false;
                this.query = "";
                this.results.clear();
                return true;
            }
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE && !this.query.isEmpty()) {
                this.query = this.query.substring(0, this.query.length() - 1);
                recomputeResults();
                return true;
            }
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER && !this.results.isEmpty()) {
                this.openEntry(this.results.get(0));
                this.searching = false;
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 机器 id → 机器方块物品（用于“配方”右侧的合成站）。 */
    private ItemStack machineStack(String machine) {
        return switch (machine) {
            case "origin_analyst" -> new ItemStack(com.superbia.ModBlocks.ORIGIN_ANALYST_ITEM.get());
            case "pride_matter_compressor" -> new ItemStack(com.superbia.ModBlocks.PRIDE_COMPRESSOR_ITEM.get());
            case "dark_matter_lab" -> new ItemStack(com.superbia.ModBlocks.DARK_MATTER_LAB_ITEM.get());
            case "nether_pressure_cooker" -> new ItemStack(com.superbia.ModBlocks.NETHER_PRESSURE_CORE_ITEM.get());
            default -> ItemStack.EMPTY;
        };
    }

    /** 在“配方”标题右侧画合成站图标 + 名称。 */
    private void drawStation(GuiGraphics graphics, int rx, int y, ItemStack station) {
        if (station.isEmpty()) {
            return;
        }
        int sx = rx + this.font.width(Component.translatable("guide.superbia.recipe")) + 6;
        graphics.pose().pushPose();
        graphics.pose().translate(sx, y - 4, 0);
        graphics.pose().scale(0.5F, 0.5F, 1.0F);
        graphics.renderItem(station, 0, 0);
        graphics.pose().popPose();
        drawFitted(graphics, station.getHoverName(), sx + 10, y,
                left + panelW - 8 - (sx + 10), 0xFFD2DDF0, false);
    }

    /** 物质凝聚器配方：任意物品 ×N → 微型人造黑洞。 */
    private void drawCompressorRecipe(GuiGraphics graphics, int x, int y) {
        int need = com.superbia.SuperbiaConfig.compressorItemsPerOutput();
        int textWidth = left + panelW - 8 - x;
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF62749A);
        graphics.renderOutline(x - 1, y - 1, 18, 18, 0xFF2C3C58);
        graphics.drawString(this.font, "?", x + 5, y + 4, 0xFFC8D2E4, false);
        graphics.drawString(this.font, "\u2192", x + 22, y + 4, 0xFFD2DDF0, false);
        graphics.renderItem(new ItemStack(com.superbia.ModItems.TINY_BLACKHOLE.get()), x + 36, y);
        drawFitted(graphics, Component.translatable("jei.superbia.compressor.line1", need),
                x, y + 22, textWidth, 0xFFF2F6FF, false);
        drawFitted(graphics, Component.translatable("jei.superbia.compressor.line2"),
                x, y + 34, textWidth, 0xFFD2DDF0, false);
    }

    /** 暗物质实验室配方：微型人造黑洞（催化剂）→ 人造暗物质。 */
    private void drawLabRecipe(GuiGraphics graphics, int x, int y) {
        int seconds = Math.max(1, com.superbia.block.DarkMatterLabBlockEntity.baseTicks() / 20);
        int textWidth = left + panelW - 8 - x;
        graphics.renderItem(new ItemStack(com.superbia.ModItems.TINY_BLACKHOLE.get()), x, y);
        graphics.drawString(this.font, "\u2192", x + 22, y + 4, 0xFFD2DDF0, false);
        graphics.renderItem(new ItemStack(com.superbia.ModItems.ARTIFICIAL_DARK_MATTER.get()), x + 36, y);
        drawFitted(graphics, Component.translatable("jei.superbia.lab.fast", seconds),
                x, y + 22, textWidth, 0xFFF2F6FF, false);
        String hint = Component.translatable("jei.superbia.lab.hint").getString();
        if (!hint.isBlank()) {
            drawFitted(graphics, Component.literal(hint), x, y + 34, textWidth, 0xFFD2DDF0, false);
        }
    }

    /** 下界高压锅配方：远古残骸（样本，不消耗）+ 压力原料 → 远古残骸。 */
    private void drawNetherPressureCoreRecipe(GuiGraphics graphics, int x, int y) {
        int textWidth = left + panelW - 8 - x;
        // 样本槽（不消耗）+ 原料槽（三类压力原料）→ 产物槽
        int[] boxes = {x - 1, x + 31, x + 63};
        for (int bx : boxes) {
            graphics.fill(bx, y - 1, bx + 17, y + 17, 0xFF62749A);
            graphics.renderOutline(bx, y - 1, 18, 18, 0xFF2C3C58);
        }
        graphics.renderItem(new ItemStack(net.minecraft.world.item.Items.ANCIENT_DEBRIS), x, y);
        graphics.drawString(this.font, "+", x + 20, y + 4, 0xFFD2DDF0, false);
        graphics.drawString(this.font, "?", x + 40, y + 4, 0xFFC8D2E4, false);
        graphics.drawString(this.font, "\u2192", x + 53, y + 4, 0xFFD2DDF0, false);
        graphics.renderItem(new ItemStack(net.minecraft.world.item.Items.ANCIENT_DEBRIS), x + 64, y);

        // 压力值一览：按方块名生成，避免硬编码语言
        int[] points = {1, 2, 4};
        net.minecraft.world.item.Item[] materials = {
                net.minecraft.world.item.Items.NETHERRACK,
                net.minecraft.world.item.Items.BASALT,
                net.minecraft.world.item.Items.BLACKSTONE
        };
        StringBuilder pressures = new StringBuilder();
        for (int i = 0; i < materials.length; i++) {
            if (i > 0) {
                pressures.append(" · ");
            }
            pressures.append(new ItemStack(materials[i]).getHoverName().getString())
                    .append(" +").append(points[i]);
        }
        drawFitted(graphics, Component.literal(pressures.toString()), x, y + 22,
                textWidth, 0xFFF2F6FF, false);
        drawFitted(graphics, Component.translatable("jei.superbia.cooker.target",
                        com.superbia.block.NetherPressureCoreBlockEntity.TARGET),
                x, y + 34, textWidth, 0xFFD2DDF0, false);
        drawFitted(graphics, Component.translatable("jei.superbia.cooker.lava"),
                x, y + 46, textWidth, 0xFFD2DDF0, false);
    }

}
