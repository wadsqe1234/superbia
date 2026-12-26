package com.superbia.client;

import com.superbia.Superbia;
import com.superbia.menu.PrideCraftingTableMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** Pride crafting table 9x9 container screen, target extraction-based rendering. */
public class PrideCraftingTableScreen extends AbstractContainerScreen<PrideCraftingTableMenu> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/gui/pride_crafting_table.png");
    private static final int TEXTURE_WIDTH = 256;
    private static final int TEXTURE_HEIGHT = 278;

    public PrideCraftingTableScreen(PrideCraftingTableMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, PrideCraftingTableMenu.IMAGE_WIDTH, PrideCraftingTableMenu.IMAGE_HEIGHT);
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = PrideCraftingTableMenu.GRID_X;
        this.inventoryLabelY = PrideCraftingTableMenu.INV_Y - 11;
    }

    /** At GUI scales taller than the window, anchor the top so output/slots remain reachable. */
    @Override
    protected void init() {
        super.init();
        if (this.imageHeight > this.height) {
            this.topPos = 0;
        }
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Explicit 256x278 texture dimensions keep the 218-wide panel at 1:1 with its 18px slots.
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos, topPos, 0.0F, 0.0F,
                imageWidth, imageHeight, TEXTURE_WIDTH, TEXTURE_HEIGHT);
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFE8F0FC, false);
        graphics.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY,
                0xFFD2DDF0, false);
    }
}
