package com.superbia.compat.jei;

import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;

/**
 * 机器类 JEI 分类的公共基类。
 *
 * <p>关键点（都踩过坑）：</p>
 * <ul>
 *   <li><b>必须重写 {@code getBackground()}</b>：JEI 用它给"配方面板"定尺寸。
 *       默认返回 null 时 JEI 会退回到一个很大的默认面板 —— 这就是之前大片空白的元凶。</li>
 *   <li>产物用 {@code builder.addOutputSlot(...)} 注册，这样对着产物按 R 能反查配方；
 *       "任意物品"这种无法表达为 Ingredient 的输入槽则手绘（画一个 "?"）。</li>
 * </ul>
 */
public abstract class AbstractMachineCategory implements IRecipeCategory<MachineInfo> {
    protected static final int PAD = 2;
    protected static final int SLOT = 18;
    protected static final int ARROW_W = 22;

    protected final IGuiHelper guiHelper;
    protected final IDrawable background;
    protected final IDrawable slotDrawable;
    protected final IDrawable arrow;
    protected final int width;
    protected final int height;

    protected AbstractMachineCategory(IGuiHelper guiHelper, int width, int height) {
        this.guiHelper = guiHelper;
        this.width = width;
        this.height = height;
        this.background = guiHelper.createBlankDrawable(width, height);
        this.slotDrawable = guiHelper.getSlotDrawable();
        this.arrow = guiHelper.getRecipeArrow();
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public int getWidth() {
        return width;
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public boolean isHandled(MachineInfo recipe) {
        return true;
    }

    @Override
    public void setRecipe(mezz.jei.api.gui.builder.IRecipeLayoutBuilder builder, MachineInfo recipe,
                          IFocusGroup focuses) {
        addSlots(builder, recipe);
    }

    /** 子类按需注册可交互槽位（产物一定要注册，R 键反查靠它）。 */
    protected abstract void addSlots(mezz.jei.api.gui.builder.IRecipeLayoutBuilder builder, MachineInfo recipe);

    protected static int color(ChatFormatting formatting) {
        return formatting.getColor() == null ? 0x404040 : formatting.getColor();
    }
}
