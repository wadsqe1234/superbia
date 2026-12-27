package com.superbia.client;

import com.superbia.client.storage.StorageClient;
import com.superbia.client.storage.StorageClientState;
import com.superbia.menu.DriveArrayMenu;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.core.StorageLimits;
import com.superbia.storage.net.BayInfoPayload;
import com.superbia.storage.net.ChannelSummary;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Drive array bay screen (404×232 logical size). Left side: ten drive slots (2 rows × 5 columns) and
 * the player inventory; right side: channel binding controls and live channel statistics.
 *
 * <p>Dark panel with slot wells, info lines from {@link BayInfoPayload}, the create-and-bind
 * input/button, the unbind button and clickable "bind an existing empty channel" rows. The name box
 * owns keyboard input while focused, and status feedback is drawn fitted to the info column.</p>
 *
 * <p>Target-26 adaptation: rewritten from the legacy immediate-mode {@code GuiGraphics} screen to
 * the extraction-based GUI. The background is drawn in {@link #extractContents}, labels in
 * {@link #extractLabels}; the legacy {@code render/renderBg/renderLabels} overrides no longer
 * exist. Widgets, click/key handling, the {@link #onBayInfo} cache and every coordinate/constant
 * are kept from the old screen.</p>
 */
public class DriveArrayScreen extends AbstractContainerScreen<DriveArrayMenu> {
    private static final int BG = 0xFF3F4E6C;
    private static final int TOP_BG = 0xFF62749A;
    private static final int BORDER = 0xFFB6C6E4;
    private static final int SLOT_BG = 0xFF6A7996;
    private static final int SLOT_BORDER = 0xFF2C3C58;
    private static final int TEXT = 0xFFF2F6FF;
    private static final int DIM = 0xFFD6E0F2;
    private static final int MUTED = 0xFFB4C4DE;
    private static final int GOOD = 0xFF8FE8AE;
    private static final int ACCENT = 0xFF9AD4FF;
    private static final int WARN = 0xFFFFA0A0;

    // The player inventory spans x=28..189, so the info column starts clear of it and stays inside
    // the 404-wide panel.
    private static final int RIGHT_X = 204;
    private static final int RIGHT_W = 192;
    private static final int INPUT_Y = 62;
    private static final int CREATE_BUTTON_Y = 84;
    private static final int BINDABLE_Y = 120;
    private static final int BINDABLE_ROW_H = 12;
    private static final int MAX_BINDABLE_ROWS = 6;
    private static final int UNBIND_BUTTON_Y = 180;
    private static final int STATUS_Y = 214;

    @Nullable
    private static BayInfoPayload pendingInfo;

    @Nullable
    private BayInfoPayload info;
    @Nullable
    private EditBox nameInput;
    @Nullable
    private Button createBindButton;
    @Nullable
    private Button unbindButton;

    public DriveArrayScreen(DriveArrayMenu menu, Inventory inventory, Component title) {
        // Target: imageWidth/imageHeight are final on AbstractContainerScreen and are set by the
        // five-argument constructor. 404×232 keeps the legacy logical size (inventoryLabelY stays
        // imageHeight - 94 as before).
        super(menu, inventory, title, 404, 232);
    }

    /** Called from the S2C handler on the client main thread; updates the open screen or caches for later. */
    public static void onBayInfo(BayInfoPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof DriveArrayScreen screen) {
            // The client-side menu placeholder has no block position; the open bay screen is the
            // only receiver of this payload on this connection, so apply it directly.
            screen.applyBayInfo(payload);
            return;
        }
        pendingInfo = payload;
    }

    private void applyBayInfo(BayInfoPayload payload) {
        boolean wasBound = this.info != null && this.info.bound();
        this.info = payload;
        if (pendingInfo == payload) {
            pendingInfo = null;
        }
        // Clear the name box only when the array just became bound; unrelated bay updates keep typed text.
        if (this.nameInput != null && payload.bound() && !wasBound) {
            this.nameInput.setValue("");
        }
        refreshWidgets();
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        if (this.info == null && pendingInfo != null) {
            this.info = pendingInfo;
            pendingInfo = null;
        }
        int rx = this.leftPos + RIGHT_X;
        int top = this.topPos;

        EditBox input = new EditBox(this.font, rx, top + INPUT_Y, RIGHT_W - 40, 18,
                Component.translatable("gui.superbia.bay.new_channel.hint"));
        input.setMaxLength(StorageLimits.MAX_NAME_CHARS);
        input.setHint(Component.translatable("gui.superbia.bay.new_channel.hint"));
        this.nameInput = input;
        this.addRenderableWidget(input);

        this.createBindButton = new SuperbiaButton(rx, top + CREATE_BUTTON_Y, 150, 18,
                Component.translatable("gui.superbia.bay.create_and_bind"), b -> {
            if (this.nameInput != null && this.info != null && !this.info.bound()) {
                StorageClient.bayCreateChannel(this.info.pos(), this.nameInput.getValue());
            }
        });
        this.addRenderableWidget(this.createBindButton);

        this.unbindButton = new SuperbiaButton(rx, top + UNBIND_BUTTON_Y, 150, 18,
                Component.translatable("gui.superbia.bay.unbind"), b -> {
            if (this.info != null && this.info.bound()) {
                StorageClient.bayUnbindChannel(this.info.pos());
            }
        });
        this.addRenderableWidget(this.unbindButton);
        refreshWidgets();
    }

    private void refreshWidgets() {
        if (this.nameInput == null || this.createBindButton == null || this.unbindButton == null) {
            return;
        }
        BayInfoPayload current = this.info;
        boolean loaded = current != null;
        boolean unbound = loaded && !current.bound();
        boolean owner = loaded && current.bound() && current.owner();
        this.nameInput.setVisible(unbound);
        this.nameInput.setEditable(unbound);
        this.nameInput.active = unbound;
        this.createBindButton.visible = unbound;
        this.createBindButton.active = unbound;
        this.unbindButton.visible = owner;
        this.unbindButton.active = owner;
    }

    /**
     * Target extraction hook replacing the legacy {@code render}/{@code renderBg} pair: it runs once
     * per frame before the target extracts labels, slots, carried item and tooltips.
     */
    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // The legacy render() only recorded the cursor position for the bindable-row hover highlight.
        // Keep the same last-seen coordinates on every extraction pass so extractLabels can use them.
        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;

        int left = this.leftPos;
        int top = this.topPos;
        graphics.fill(left - 2, top - 2, left + this.imageWidth + 2, top + this.imageHeight + 2, 0xFF172033);
        // 星海终端：三段渐变 + 扫描纹 + 内缘光的代码面板底，替代原来的平色填充
        AstralUi.paintPanel(graphics, left, top, this.imageWidth, this.imageHeight);
        graphics.fill(left + 1, top + 1, left + this.imageWidth - 1, top + 24, TOP_BG);
        graphics.outline(left, top, this.imageWidth, this.imageHeight, BORDER);
        // Vertical separator between the bay area and the info column.
        graphics.fill(left + RIGHT_X - 10, top + 28, left + RIGHT_X - 9, top + this.imageHeight - 8, SLOT_BORDER);
        // Drive slot wells (first ten slots).
        for (int i = 0; i < DriveArrayMenu.DRIVE_SLOTS; i++) {
            int col = i % DriveArrayMenu.DRIVE_COLS;
            int row = i / DriveArrayMenu.DRIVE_COLS;
            int sx = left + DriveArrayMenu.DRIVE_X + col * DriveArrayMenu.DRIVE_STEP - 1;
            int sy = top + DriveArrayMenu.DRIVE_Y + row * DriveArrayMenu.DRIVE_STEP - 1;
            AstralUi.drawWell(graphics, sx, sy);
        }
        // Player inventory slot wells (slots 10..45).
        for (int i = DriveArrayMenu.PLAYER_INV_START; i < this.menu.slots.size(); i++) {
            var slot = this.menu.slots.get(i);
            int sx = left + slot.x - 1;
            int sy = top + slot.y - 1;
            AstralUi.drawWell(graphics, sx, sy);
        }

        // The target base class now draws widgets, labels (relative to leftPos/topPos), slot
        // highlights, carried item and tooltips; the legacy renderTooltip call is no longer needed.
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(this.font, this.title, 8, 6, TEXT, false);
        graphics.text(this.font, Component.translatable("gui.superbia.bay.drives_hint"), 28, 30, MUTED, false);
        graphics.text(this.font, Component.translatable("gui.superbia.bay.channel"), RIGHT_X, 30, TEXT, false);

        BayInfoPayload current = this.info;
        if (current == null) {
            graphics.text(this.font, Component.translatable("gui.superbia.bay.loading"), RIGHT_X, 46, MUTED, false);
        } else if (!current.bound()) {
            renderUnboundLabels(graphics, current);
        } else {
            renderBoundLabels(graphics, current);
        }

        StorageClientState state = StorageClient.state();
        if (state.hasActiveFeedback()) {
            StorageFeedback feedback = StorageFeedback.fromOrdinal(state.feedbackCode);
            // Successful actions stay silent; only errors/pending lookup feedback is displayed.
            if (feedback != StorageFeedback.OK) {
                int color = feedback == StorageFeedback.LOOKUP_PENDING ? ACCENT : WARN;
                this.drawStatus(graphics, Component.translatable(feedback.langKey()).getString(), RIGHT_X, STATUS_Y,
                        this.imageWidth - RIGHT_X - 8, color);
            }
        }
    }

    /** Draws a single line clipped with an ellipsis when it exceeds {@code maxWidth}. */
    private void drawClipped(GuiGraphicsExtractor graphics, String raw, int x, int y, int maxWidth, int color) {
        if (raw == null || raw.isEmpty() || maxWidth <= 0) {
            return;
        }
        String shown = raw;
        if (this.font.width(shown) > maxWidth) {
            String ellipsis = "\u2026";
            shown = this.font.plainSubstrByWidth(shown, Math.max(0, maxWidth - this.font.width(ellipsis))) + ellipsis;
        }
        graphics.text(this.font, shown, x, y, color, false);
    }

    /** Draws the status text, shrinking it when a long message would overflow the info column. */
    private void drawStatus(GuiGraphicsExtractor graphics, String raw, int x, int y, int maxWidth, int color) {
        if (raw == null || raw.isEmpty() || maxWidth <= 0) {
            return;
        }
        int width = this.font.width(raw);
        if (width <= maxWidth) {
            graphics.text(this.font, raw, x, y, color, false);
            return;
        }
        float scale = Math.max(0.5F, maxWidth / (float) width);
        // Target Matrix3x2fStack replaces the legacy PoseStack: pushMatrix/translate/scale/popMatrix.
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) x, (float) y);
        graphics.pose().scale(scale, scale);
        graphics.text(this.font, raw, 0, 0, color, false);
        graphics.pose().popMatrix();
    }

    private void renderUnboundLabels(GuiGraphicsExtractor graphics, BayInfoPayload current) {
        graphics.text(this.font, Component.translatable("gui.superbia.bay.unbound"), RIGHT_X, 44, WARN, false);
        graphics.text(this.font, Component.translatable("gui.superbia.bay.new_channel"), RIGHT_X, INPUT_Y - 9, DIM, false);
        graphics.text(this.font, Component.translatable("gui.superbia.bay.bind_existing"), RIGHT_X, BINDABLE_Y - 12, DIM, false);
        List<ChannelSummary> bindable = current.bindable();
        if (bindable.isEmpty()) {
            graphics.text(this.font, Component.translatable("gui.superbia.bay.no_bindable"), RIGHT_X, BINDABLE_Y, MUTED, false);
            return;
        }
        for (int i = 0; i < bindable.size() && i < MAX_BINDABLE_ROWS; i++) {
            ChannelSummary summary = bindable.get(i);
            int y = BINDABLE_Y + i * BINDABLE_ROW_H;
            boolean hovered = isOverBindableRow(mouseXForHover(), mouseYForHover(), i);
            int color = hovered ? GOOD : TEXT;
            String types = summary.typeCount() + "/" + summary.typeCapacity();
            int typesX = RIGHT_X + RIGHT_W - 8 - this.font.width(types);
            this.drawClipped(graphics, summary.name(), RIGHT_X, y, typesX - 6 - RIGHT_X, color);
            graphics.text(this.font, types, typesX, y, MUTED, false);
        }
    }

    private void renderBoundLabels(GuiGraphicsExtractor graphics, BayInfoPayload current) {
        this.drawClipped(graphics, current.channelName(), RIGHT_X, 44, RIGHT_W - 8, TEXT);
        this.drawClipped(graphics, Component.translatable("gui.superbia.bay.owner", current.ownerName()).getString(),
                RIGHT_X, 58, RIGHT_W - 8, DIM);
        String mode = Component.translatable(current.publicAccess()
                ? "gui.superbia.storage.channel.mode.public"
                : "gui.superbia.storage.channel.mode.private").getString();
        graphics.text(this.font, Component.translatable("gui.superbia.bay.mode", mode), RIGHT_X, 70, DIM, false);
        graphics.text(this.font, Component.translatable("gui.superbia.bay.installed", current.installedDrives()), RIGHT_X, 82, DIM, false);
        graphics.text(this.font, Component.translatable("gui.superbia.bay.capacity",
                current.typeCount(), current.typeCapacity()), RIGHT_X, 94, DIM, false);
        graphics.text(this.font, Component.translatable("gui.superbia.bay.total",
                StorageClientState.formatCount(current.totalCount())), RIGHT_X, 106, DIM, false);
        if (!current.owner()) {
            this.drawStatus(graphics, Component.translatable("gui.superbia.bay.readonly").getString(),
                    RIGHT_X, 122, RIGHT_W - 8, WARN);
        }
    }

    private double lastMouseX;
    private double lastMouseY;

    private double mouseXForHover() {
        return this.lastMouseX;
    }

    private double mouseYForHover() {
        return this.lastMouseY;
    }

    private boolean isOverBindableRow(double mouseX, double mouseY, int row) {
        if (this.info == null || this.info.bound()) {
            return false;
        }
        double relX = mouseX - this.leftPos;
        double relY = mouseY - this.topPos;
        int y = BINDABLE_Y + row * BINDABLE_ROW_H;
        return relX >= RIGHT_X && relX <= RIGHT_X + RIGHT_W && relY >= y && relY < y + BINDABLE_ROW_H;
    }

    // Target input hooks take records: MouseButtonEvent carries the cursor position and button;
    // KeyEvent carries key/scancode/modifiers. The decision logic below is unchanged from the old
    // mouseClicked(double,double,int) / keyPressed(int,int,int) overrides.
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        BayInfoPayload current = this.info;
        if (button == 0 && current != null && !current.bound()) {
            List<ChannelSummary> bindable = current.bindable();
            for (int i = 0; i < bindable.size() && i < MAX_BINDABLE_ROWS; i++) {
                if (isOverBindableRow(mouseX, mouseY, i)) {
                    if (this.getFocused() != null) {
                        this.setFocused(null);
                    }
                    StorageClient.bayBindChannel(current.pos(), bindable.get(i).id());
                    return true;
                }
            }
        }
        // Clicking anywhere outside the name box drops its keyboard focus before vanilla handles the click.
        if (this.getFocused() == this.nameInput && this.nameInput != null) {
            boolean overInput = mouseX >= this.nameInput.getX() && mouseX < this.nameInput.getX() + this.nameInput.getWidth()
                    && mouseY >= this.nameInput.getY() && mouseY < this.nameInput.getY() + this.nameInput.getHeight();
            if (!this.nameInput.visible || !overInput) {
                this.setFocused(null);
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.nameInput != null && this.nameInput.canConsumeInput()) {
            int keyCode = event.key();
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                this.setFocused(null);
                return true;
            }
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
                if (this.info != null && !this.info.bound()) {
                    StorageClient.bayCreateChannel(this.info.pos(), this.nameInput.getValue());
                }
                return true;
            }
            // While typing in the name box every key belongs to the box (letters such as "e" must not
            // reach the vanilla inventory-key handler that would close the screen).
            this.nameInput.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
