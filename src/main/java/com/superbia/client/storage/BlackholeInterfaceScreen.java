package com.superbia.client.storage;

import com.superbia.client.SuperbiaButton;
import com.superbia.block.BlackholeInterfaceBlockEntity;
import com.superbia.menu.BlackholeInterfaceMenu;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.net.ChannelSummary;
import com.superbia.storage.net.InterfaceFilterAddNamePayload;
import com.superbia.storage.net.InterfaceInfoPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Black hole interface screen (480 x 300 logical panel).
 *
 * <p>Left side: the 27 interface buffer slots and the player inventory. Right side: channel binding
 * (accessible channel rows or the bound name plus an unbind button), transfer mode, filter mode and
 * the scrollable filter list with per-row remove buttons. The server owns the config; this screen
 * only renders {@link InterfaceInfoPayload} and sends request payloads.</p>
 *
 * <p>Target-26 adaptation: rewritten from the legacy immediate-mode {@code GuiGraphics} screen to
 * the extraction-based GUI. The panel background is drawn in {@link #extractContents}, the labels
 * and self-drawn rows in {@link #extractLabels}, the custom tooltips in {@link #extractTooltip}
 * and the pickup-range dropdown in {@link #extractRenderState}; the legacy
 * {@code render/renderBg/renderLabels/renderTooltip} overrides no longer exist. Widgets, input
 * handling, the {@link #onInfo} cache and every coordinate/constant are kept from the old screen.</p>
 */
public class BlackholeInterfaceScreen extends AbstractContainerScreen<BlackholeInterfaceMenu> {
    private static final int BG = 0xFF3F4E6C;
    private static final int TOP_BG = 0xFF62749A;
    private static final int BORDER = 0xFFB6C6E4;
    private static final int SLOT_BG = 0xFF6A7996;
    private static final int SLOT_BORDER = 0xFF2C3C58;
    private static final int LIST_BG = 0xFF34435F;
    private static final int ROW_HOVER = 0xFF4E6086;
    private static final int TEXT = 0xFFF2F6FF;
    private static final int DIM = 0xFFD6E0F2;
    private static final int MUTED = 0xFFB4C4DE;
    private static final int GOLD = 0xFFFFE08A;
    private static final int GOOD = 0xFF8FE8AE;
    private static final int ACCENT = 0xFF9AD4FF;
    private static final int WARN = 0xFFFFA0A0;

    // Right configuration column (relative to leftPos/topPos).
    private static final int RIGHT_X = 208;
    private static final int RIGHT_W = 256;
    private static final int DIVIDER_X = 196;
    private static final int CH_HEAD_Y = 31;
    private static final int CH_STATUS_Y = 43;
    private static final int CH_BOX_Y = 54;
    private static final int CH_BOX_H = 57;
    private static final int CH_ROW_H = 11;
    private static final int CH_VISIBLE_ROWS = 5;
    private static final int MODE_LABEL_Y = 115;
    private static final int MODE_BTN_Y = 126;
    private static final int MODE_BTN_W = 100;
    private static final int AUTO_BTN_X = RIGHT_X + MODE_BTN_W + 4;
    private static final int AUTO_BTN_W = 88;
    private static final int RANGE_BTN_X = AUTO_BTN_X + AUTO_BTN_W + 4;
    private static final int RANGE_BTN_W = 60;
    private static final int RANGE_MENU_W = 96;
    private static final int RANGE_OPTION_H = 16;
    private static final int RANGE_MENU_PAD = 2;
    private static final int RANGE_MENU_X = RIGHT_X + RIGHT_W - RANGE_MENU_W;
    private static final int CTRL_H = 18;
    private static final int RANGE_MENU_TOP = MODE_BTN_Y + CTRL_H + 1;
    private static final int FILTER_HEAD_Y = 151;
    private static final int FILTER_BTN_Y = 162;
    private static final int FILTER_BTN_W = 128;
    private static final int ADD_BTN_GAP = 4;
    /** Registry-name entry row between the filter buttons and the filter list. */
    private static final int NAME_ROW_Y = 184;
    private static final int NAME_ROW_H = 16;
    private static final int NAME_BTN_W = 98;
    private static final int NAME_GAP = 4;
    private static final int FILTER_BOX_Y = 204;
    private static final int FILTER_BOX_H = 74;
    private static final int FILTER_GRID_COLS = 9;
    private static final int FILTER_GRID_ROWS = 3;
    private static final int FILTER_SLOT_PITCH = 18;
    private static final int FILTER_GRID_W = FILTER_GRID_COLS * FILTER_SLOT_PITCH;
    private static final int FILTER_GRID_X = RIGHT_X + (RIGHT_W - FILTER_GRID_W) / 2;
    private static final int FILTER_GRID_Y = FILTER_BOX_Y + 10;
    private static final int FEEDBACK_Y = 284;
    private static final int UNBIND_W = 88;
    private static final int UNBIND_H = 16;

    // Left lower hint area.
    private static final int LEFT_X = 24;
    private static final int LEFT_HINT_Y = 224;
    private static final int LEFT_HINT_W = 162;

    @Nullable
    private static InterfaceInfoPayload pendingInfo;

    @Nullable
    private InterfaceInfoPayload info;
    private int channelScroll;
    private boolean rangeMenuOpen;
    @Nullable
    private Button modeButton;
    @Nullable
    private Button autoPickupButton;
    @Nullable
    private Button pickupRangeButton;
    @Nullable
    private Button filterModeButton;
    @Nullable
    private Button addFilterButton;
    @Nullable
    private EditBox nameFilterInput;
    @Nullable
    private Button addNameFilterButton;
    @Nullable
    private Button unbindButton;

    public BlackholeInterfaceScreen(BlackholeInterfaceMenu menu, Inventory inventory, Component title) {
        // Target: imageWidth/imageHeight are final on AbstractContainerScreen and are set by the
        // five-argument constructor. 480x300 keeps the legacy logical panel size.
        super(menu, inventory, title, 480, 300);
    }

    // ------------------------------------------------------------------ info sync

    /** Called on the client main thread from the S2C handler; updates the open screen or caches for later. */
    public static void onInfo(InterfaceInfoPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof BlackholeInterfaceScreen screen) {
            screen.applyInfo(payload);
            return;
        }
        pendingInfo = payload;
    }

    private void applyInfo(InterfaceInfoPayload payload) {
        this.info = payload;
        if (pendingInfo == payload) {
            pendingInfo = null;
        }
        this.channelScroll = Mth.clamp(this.channelScroll, 0, this.maxChannelScroll());
        this.refreshWidgets();
    }

    private int maxChannelScroll() {
        return this.info == null ? 0 : Math.max(0, this.info.bindable().size() - CH_VISIBLE_ROWS);
    }

    private boolean showsChannelList() {
        InterfaceInfoPayload current = this.info;
        return current != null && current.canConfigure() && !current.bound();
    }

    // ------------------------------------------------------------------ widgets

    @Override
    protected void init() {
        super.init();
        if (this.info == null && pendingInfo != null) {
            this.info = pendingInfo;
            pendingInfo = null;
        }
        int left = this.leftPos;
        int top = this.topPos;
        int rx = left + RIGHT_X;

        this.modeButton = new SuperbiaButton(rx, top + MODE_BTN_Y, MODE_BTN_W, CTRL_H,
                Component.empty(), b -> this.toggleMode());
        this.addRenderableWidget(this.modeButton);

        this.autoPickupButton = new SuperbiaButton(left + AUTO_BTN_X, top + MODE_BTN_Y, AUTO_BTN_W, CTRL_H,
                Component.empty(), b -> this.toggleAutoPickup());
        this.addRenderableWidget(this.autoPickupButton);

        this.pickupRangeButton = new SuperbiaButton(left + RANGE_BTN_X, top + MODE_BTN_Y, RANGE_BTN_W, CTRL_H,
                Component.empty(), b -> this.toggleRangeMenu());
        this.addRenderableWidget(this.pickupRangeButton);

        this.filterModeButton = new SuperbiaButton(rx, top + FILTER_BTN_Y, FILTER_BTN_W, CTRL_H,
                Component.empty(), b -> this.toggleFilterMode());
        this.addRenderableWidget(this.filterModeButton);

        int addW = RIGHT_W - FILTER_BTN_W - ADD_BTN_GAP;
        this.addFilterButton = new SuperbiaButton(rx + FILTER_BTN_W + ADD_BTN_GAP, top + FILTER_BTN_Y, addW, CTRL_H,
                Component.translatable("gui.superbia.interface.filter.add"), b -> this.addCarriedFilter());
        this.addRenderableWidget(this.addFilterButton);

        int nameInputW = RIGHT_W - NAME_BTN_W - NAME_GAP;
        EditBox nameInput = new EditBox(this.font, rx, top + NAME_ROW_Y, nameInputW, NAME_ROW_H,
                Component.translatable("gui.superbia.interface.filter.name_hint"));
        nameInput.setMaxLength(InterfaceFilterAddNamePayload.MAX_NAME_LENGTH);
        nameInput.setHint(Component.translatable("gui.superbia.interface.filter.name_hint"));
        this.nameFilterInput = nameInput;
        this.addRenderableWidget(nameInput);
        this.addNameFilterButton = new SuperbiaButton(rx + nameInputW + NAME_GAP, top + NAME_ROW_Y, NAME_BTN_W,
                NAME_ROW_H, Component.translatable("gui.superbia.interface.filter.add_name"), b -> this.addNameFilter());
        this.addRenderableWidget(this.addNameFilterButton);

        this.unbindButton = new SuperbiaButton(left + RIGHT_X + RIGHT_W - UNBIND_W, top + 4, UNBIND_W, UNBIND_H,
                Component.translatable("gui.superbia.interface.unbind"), b -> this.unbind());
        this.addRenderableWidget(this.unbindButton);
        this.refreshWidgets();
    }

    private void refreshWidgets() {
        InterfaceInfoPayload current = this.info;
        boolean loaded = current != null;
        boolean canConfigure = loaded && current.canConfigure();
        if (this.modeButton != null) {
            boolean extract = loaded && current.mode() == 1;
            this.modeButton.setMessage(Component.translatable(extract
                    ? "gui.superbia.interface.mode.extract" : "gui.superbia.interface.mode.insert"));
            this.modeButton.visible = loaded;
            this.modeButton.active = canConfigure;
        }
        boolean insertConfigurable = canConfigure && current != null && current.mode() == 0;
        if (this.rangeMenuOpen && !insertConfigurable) {
            this.rangeMenuOpen = false;
        }
        if (this.autoPickupButton != null) {
            boolean pickup = loaded && current.autoPickup();
            this.autoPickupButton.setMessage(Component.translatable(pickup
                    ? "gui.superbia.interface.pickup.on" : "gui.superbia.interface.pickup.off"));
            this.autoPickupButton.visible = loaded;
            this.autoPickupButton.active = insertConfigurable;
        }
        if (this.pickupRangeButton != null) {
            int side = loaded ? current.pickupRadius() * 2 + 1 : 11;
            this.pickupRangeButton.setMessage(Component.translatable("gui.superbia.interface.pickup.range", side));
            this.pickupRangeButton.visible = loaded;
            this.pickupRangeButton.active = insertConfigurable;
        }
        if (this.filterModeButton != null) {
            boolean whitelist = loaded && current.filterMode() == 1;
            int count = loaded ? current.filters().size() + current.tagFilters().size() : 0;
            this.filterModeButton.setMessage(Component.translatable(whitelist
                    ? "gui.superbia.interface.filter.whitelist_count"
                    : "gui.superbia.interface.filter.blacklist_count", count, InterfaceInfoPayload.MAX_FILTERS));
            this.filterModeButton.visible = loaded;
            this.filterModeButton.active = canConfigure;
        }
        if (this.addFilterButton != null) {
            this.addFilterButton.visible = canConfigure;
            this.addFilterButton.active = canConfigure;
        }
        if (this.nameFilterInput != null) {
            this.nameFilterInput.visible = canConfigure;
            this.nameFilterInput.active = canConfigure;
            this.nameFilterInput.setEditable(canConfigure);
            if (!canConfigure && this.getFocused() == this.nameFilterInput) {
                this.setFocused(null);
            }
        }
        if (this.addNameFilterButton != null) {
            this.addNameFilterButton.visible = canConfigure;
            this.addNameFilterButton.active = canConfigure;
        }
        if (this.unbindButton != null) {
            boolean show = canConfigure && loaded && (current.bound() || current.stale());
            this.unbindButton.visible = show;
            this.unbindButton.active = show;
        }
    }

    private void toggleMode() {
        InterfaceInfoPayload current = this.info;
        if (current == null || !current.canConfigure()) {
            return;
        }
        StorageClient.interfaceSetMode(current.pos(), current.mode() == 0 ? 1 : 0);
    }

    private void toggleFilterMode() {
        InterfaceInfoPayload current = this.info;
        if (current == null || !current.canConfigure()) {
            return;
        }
        StorageClient.interfaceSetFilterMode(current.pos(), current.filterMode() == 0 ? 1 : 0);
    }

    private void toggleAutoPickup() {
        InterfaceInfoPayload current = this.info;
        if (current == null || !current.canConfigure() || current.mode() != 0) {
            return;
        }
        StorageClient.interfaceSetAutoPickup(current.pos(), !current.autoPickup());
    }

    private void toggleRangeMenu() {
        InterfaceInfoPayload current = this.info;
        if (current == null || !current.canConfigure() || current.mode() != 0) {
            return;
        }
        this.rangeMenuOpen = !this.rangeMenuOpen;
        this.setFocused(null);
        this.refreshWidgets();
    }

    private int rangeMenuHeight() {
        int options = BlackholeInterfaceBlockEntity.MAX_PICKUP_RADIUS
                - BlackholeInterfaceBlockEntity.MIN_PICKUP_RADIUS + 1;
        return RANGE_MENU_PAD * 2 + options * RANGE_OPTION_H;
    }

    /** Pickup radius under the panel-relative mouse position, or -1 outside the option rows. */
    private int rangeOptionAt(double rx, double ry) {
        int min = BlackholeInterfaceBlockEntity.MIN_PICKUP_RADIUS;
        int max = BlackholeInterfaceBlockEntity.MAX_PICKUP_RADIUS;
        int x = RANGE_MENU_X + RANGE_MENU_PAD;
        int y = RANGE_MENU_TOP + RANGE_MENU_PAD;
        int innerW = RANGE_MENU_W - RANGE_MENU_PAD * 2;
        int innerH = (max - min + 1) * RANGE_OPTION_H;
        if (rx < x || rx >= x + innerW || ry < y || ry >= y + innerH) {
            return -1;
        }
        int index = (int) ((ry - y) / RANGE_OPTION_H);
        return index >= 0 && index <= max - min ? min + index : -1;
    }

    private void selectPickupRange(int radius) {
        this.rangeMenuOpen = false;
        InterfaceInfoPayload current = this.info;
        if (current != null && current.canConfigure() && current.mode() == 0
                && radius >= BlackholeInterfaceBlockEntity.MIN_PICKUP_RADIUS
                && radius <= BlackholeInterfaceBlockEntity.MAX_PICKUP_RADIUS
                && radius != current.pickupRadius()) {
            StorageClient.interfaceSetPickupRadius(current.pos(), radius);
        }
        this.refreshWidgets();
    }

    /**
     * Dropdown listing the available pickup cubes (3x3x3 through 11x11x11). Drawn last in
     * {@link #extractRenderState} on a fresh stratum (the legacy z +450 translation) so it sits
     * above every widget, slot and carried item; coordinates are screen-space like the old render.
     */
    private void renderRangeMenu(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int x = this.leftPos + RANGE_MENU_X;
        int y = this.topPos + RANGE_MENU_TOP;
        int height = this.rangeMenuHeight();
        graphics.fill(x, y, x + RANGE_MENU_W, y + height, BG);
        graphics.outline(x, y, RANGE_MENU_W, height, BORDER);
        int hovered = this.rangeOptionAt(mouseX - this.leftPos, mouseY - this.topPos);
        InterfaceInfoPayload current = this.info;
        int min = BlackholeInterfaceBlockEntity.MIN_PICKUP_RADIUS;
        int max = BlackholeInterfaceBlockEntity.MAX_PICKUP_RADIUS;
        for (int radius = min; radius <= max; radius++) {
            int ox = x + RANGE_MENU_PAD;
            int oy = y + RANGE_MENU_PAD + (radius - min) * RANGE_OPTION_H;
            int ow = RANGE_MENU_W - RANGE_MENU_PAD * 2;
            boolean selected = current != null && current.pickupRadius() == radius;
            if (radius == hovered) {
                graphics.fill(ox, oy, ox + ow, oy + RANGE_OPTION_H, 0xFF6C82AC);
            } else if (selected) {
                graphics.fill(ox, oy, ox + ow, oy + RANGE_OPTION_H, 0xFF4E6086);
            }
            int side = radius * 2 + 1;
            String label = side + "\u00d7" + side + "\u00d7" + side;
            int color = radius == hovered ? 0xFFFFFFFF : (selected ? GOLD : TEXT);
            graphics.text(this.font, label, ox + 8, oy + 4, color, false);
            if (selected) {
                String mark = "\u2713";
                graphics.text(this.font, mark, ox + ow - this.font.width(mark) - 5, oy + 4, GOLD, false);
            }
        }
    }

    private void addCarriedFilter() {
        InterfaceInfoPayload current = this.info;
        if (current == null || !current.canConfigure()) {
            return;
        }
        StorageClient.interfaceFilterAdd(current.pos());
    }

    private void addNameFilter() {
        InterfaceInfoPayload current = this.info;
        if (current == null || !current.canConfigure() || this.nameFilterInput == null) {
            return;
        }
        String raw = this.nameFilterInput.getValue().trim();
        StorageClient.interfaceFilterAddName(current.pos(), raw);
        if (!raw.isEmpty()) {
            this.nameFilterInput.setValue("");
        }
    }

    private void unbind() {
        InterfaceInfoPayload current = this.info;
        if (current == null || !current.canConfigure()) {
            return;
        }
        StorageClient.interfaceUnbind(current.pos());
    }

    // ------------------------------------------------------------------ drawing

    /**
     * Target extraction hook replacing the legacy {@code renderBg}: it runs once per frame before
     * the target extracts widgets, labels, slots, carried item and tooltips. All background draws
     * keep the legacy screen-space coordinates.
     */
    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int left = this.leftPos;
        int top = this.topPos;
        graphics.fill(left - 2, top - 2, left + this.imageWidth + 2, top + this.imageHeight + 2, 0xFF172033);
        // 星海终端：三段渐变 + 扫描纹 + 内缘光的代码面板底，替代原来的平色填充
        com.superbia.client.AstralUi.paintPanel(graphics, left, top, this.imageWidth, this.imageHeight);
        graphics.fill(left + 1, top + 1, left + this.imageWidth - 1, top + 24, TOP_BG);
        graphics.outline(left, top, this.imageWidth, this.imageHeight, BORDER);
        graphics.fill(left + DIVIDER_X, top + 28, left + DIVIDER_X + 1, top + this.imageHeight - 8, SLOT_BORDER);
        // Interface buffer slots (0..26) and player inventory slots (27..62).
        for (Slot slot : this.menu.slots) {
            int sx = left + slot.x - 1;
            int sy = top + slot.y - 1;
            com.superbia.client.AstralUi.drawWell(graphics, sx, sy);
        }
        // Filter list box.
        int rx = left + RIGHT_X;
        graphics.fill(rx, top + FILTER_BOX_Y, rx + RIGHT_W, top + FILTER_BOX_Y + FILTER_BOX_H, LIST_BG);
        graphics.outline(rx, top + FILTER_BOX_Y, RIGHT_W, FILTER_BOX_H, SLOT_BORDER);
        // Accessible channel list box (only while a binding can be chosen).
        if (this.showsChannelList()) {
            graphics.fill(rx, top + CH_BOX_Y, rx + RIGHT_W, top + CH_BOX_Y + CH_BOX_H, LIST_BG);
            graphics.outline(rx, top + CH_BOX_Y, RIGHT_W, CH_BOX_H, SLOT_BORDER);
        }
        // The target base class draws the widgets, then calls extractLabels/slots under a pose
        // translated to leftPos/topPos; the legacy renderTooltip call is no longer needed here.
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    /**
     * Target extraction hook replacing the legacy {@code renderLabels}. It is called by the target
     * base class with the same-frame cursor coordinates and a pose already translated to
     * leftPos/topPos, so every label / self-drawn row keeps its panel-relative coordinates while
     * the hover math works on panel-relative mouse positions exactly like the old screen.
     */
    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        double rx = mouseX - this.leftPos;
        double ry = mouseY - this.topPos;
        graphics.text(this.font, this.title, 12, 7, TEXT, false);
        graphics.text(this.font, Component.translatable("gui.superbia.interface.bucket"),
                LEFT_X, 34, DIM, false);
        graphics.text(this.font, Component.translatable("container.inventory"),
                BlackholeInterfaceMenu.INV_X, 119, DIM, false);

        InterfaceInfoPayload current = this.info;
        this.renderLeftHints(graphics, current);
        this.renderRightPanel(graphics, rx, ry, current);
    }

    private void renderLeftHints(GuiGraphicsExtractor graphics, @Nullable InterfaceInfoPayload current) {
        if (current == null) {
            return;
        }
        int y = LEFT_HINT_Y;
        Component modeHint = Component.translatable(current.mode() == 1
                ? "gui.superbia.interface.hint.extract" : "gui.superbia.interface.hint.insert");
        y = this.drawWrapped(graphics, modeHint, LEFT_X, y, LEFT_HINT_W, 10, DIM);
        Component filterHint = Component.translatable(current.filterMode() == 1
                ? "gui.superbia.interface.hint.whitelist" : "gui.superbia.interface.hint.blacklist");
        this.drawWrapped(graphics, filterHint, LEFT_X, y + 4, LEFT_HINT_W, 10, DIM);
    }

    private void renderRightPanel(GuiGraphicsExtractor graphics, double rx, double ry, @Nullable InterfaceInfoPayload current) {
        int x = RIGHT_X;
        graphics.text(this.font, Component.translatable("gui.superbia.interface.channel.heading"),
                x, CH_HEAD_Y, GOLD, false);
        graphics.text(this.font, Component.translatable("gui.superbia.interface.mode.heading"),
                x, MODE_LABEL_Y, MUTED, false);
        graphics.text(this.font, Component.translatable("gui.superbia.interface.filter.heading"),
                x, FILTER_HEAD_Y, GOLD, false);

        if (current == null) {
            graphics.text(this.font, Component.translatable("gui.superbia.bay.loading"),
                    x, CH_STATUS_Y, MUTED, false);
            this.renderFeedback(graphics);
            return;
        }

        // Channel status line.
        if (current.bound()) {
            this.drawClipped(graphics, current.channelName(), x, CH_STATUS_Y, RIGHT_W, GOOD);
        } else if (current.stale()) {
            String text = Component.translatable("gui.superbia.interface.channel.stale", current.channelName()).getString();
            this.drawScaled(graphics, text, x, CH_STATUS_Y, RIGHT_W, WARN);
        } else {
            graphics.text(this.font, Component.translatable("gui.superbia.interface.channel.unbound"),
                    x, CH_STATUS_Y, WARN, false);
        }

        // Channel binding area below the status line.
        if (current.bound()) {
            this.drawWrapped(graphics, Component.translatable("gui.superbia.interface.channel.bound_note"),
                    x + 2, CH_BOX_Y + 4, RIGHT_W - 4, 10, DIM);
        } else if (current.canConfigure()) {
            this.renderChannelRows(graphics, rx, ry, current);
        } else {
            this.drawWrapped(graphics, Component.translatable("gui.superbia.interface.readonly"),
                    x + 2, CH_BOX_Y + 4, RIGHT_W - 4, 10, WARN);
        }

        this.renderFilterRows(graphics, rx, ry, current);
        this.renderFeedback(graphics);
    }

    private void renderChannelRows(GuiGraphicsExtractor graphics, double rx, double ry, InterfaceInfoPayload current) {
        List<ChannelSummary> channels = current.bindable();
        if (channels.isEmpty()) {
            this.drawWrapped(graphics, Component.translatable("gui.superbia.interface.channel.empty"),
                    RIGHT_X + 8, CH_BOX_Y + 8, RIGHT_W - 16, 10, DIM);
            this.drawWrapped(graphics, Component.translatable("gui.superbia.interface.channel.empty_hint"),
                    RIGHT_X + 8, CH_BOX_Y + 23, RIGHT_W - 16, 10, MUTED);
            return;
        }
        int start = Mth.clamp(this.channelScroll, 0, this.maxChannelScroll());
        this.channelScroll = start;
        boolean inBox = rx >= RIGHT_X && rx < RIGHT_X + RIGHT_W && ry >= CH_BOX_Y + 1 && ry < CH_BOX_Y + CH_BOX_H;
        for (int drawn = 0; drawn < CH_VISIBLE_ROWS; drawn++) {
            int index = start + drawn;
            if (index >= channels.size()) {
                break;
            }
            ChannelSummary summary = channels.get(index);
            int y = CH_BOX_Y + 1 + drawn * CH_ROW_H;
            boolean hovered = inBox && ry >= y && ry < y + CH_ROW_H;
            if (hovered) {
                graphics.fill(RIGHT_X + 1, y, RIGHT_X + RIGHT_W - 1, y + CH_ROW_H, ROW_HOVER);
            }
            String access = Component.translatable(summary.publicAccess()
                    ? "gui.superbia.storage.channel.mode.public"
                    : "gui.superbia.storage.channel.mode.private").getString();
            int accessW = this.font.width(access);
            int rightEdge = RIGHT_X + RIGHT_W - 8;
            int accessX = rightEdge - accessW;
            this.drawClipped(graphics, summary.name(), RIGHT_X + 4, y + 1,
                    Math.max(12, accessX - 6 - (RIGHT_X + 4)), hovered ? 0xFFFFFFFF : TEXT);
            graphics.text(this.font, access, accessX, y + 1, summary.publicAccess() ? ACCENT : MUTED, false);
        }
        int maxScroll = this.maxChannelScroll();
        if (maxScroll > 0) {
            this.drawScrollbar(graphics, RIGHT_X + RIGHT_W - 4, CH_BOX_Y + 2, CH_BOX_Y + CH_BOX_H - 2,
                    start, maxScroll, CH_VISIBLE_ROWS, channels.size());
        }
    }

    private void renderFilterRows(GuiGraphicsExtractor graphics, double rx, double ry, InterfaceInfoPayload current) {
        List<ItemStack> filters = current.filters();
        List<String> tagFilters = current.tagFilters();
        List<ItemStack> tagIcons = current.tagIcons();
        int total = filters.size() + tagFilters.size();
        if (total == 0) {
            graphics.text(this.font, Component.translatable("gui.superbia.interface.filter.empty"),
                    RIGHT_X + 8, FILTER_BOX_Y + 10, MUTED, false);
            return;
        }
        int hovered = this.filterIndexAt(rx, ry, current);
        for (int index = 0; index < FILTER_GRID_COLS * FILTER_GRID_ROWS; index++) {
            int col = index % FILTER_GRID_COLS;
            int row = index / FILTER_GRID_COLS;
            int x = FILTER_GRID_X + col * FILTER_SLOT_PITCH;
            int y = FILTER_GRID_Y + row * FILTER_SLOT_PITCH;
            boolean isTag = index >= filters.size();
            boolean hover = index == hovered;
            com.superbia.client.AstralUi.drawWell(graphics, x - 1, y - 1, hover || (index < total && isTag));
            if (index >= total) {
                continue;
            }
            if (!isTag) {
                ItemStack stack = filters.get(index);
                graphics.item(stack, x, y);
                graphics.itemDecorations(this.font, stack, x, y);
            } else {
                int tagIndex = index - filters.size();
                ItemStack icon = tagIndex < tagIcons.size() ? tagIcons.get(tagIndex) : ItemStack.EMPTY;
                graphics.item(icon, x, y);
                // Small gold '#' marks a tag entry; its icon is only a representative member.
                graphics.text(this.font, "#", x + 10, y + 9, GOLD, true);
            }
        }
    }

    private void drawScrollbar(GuiGraphicsExtractor graphics, int trackX, int trackTop, int trackBottom,
                               int scroll, int maxScroll, int visibleRows, int totalRows) {
        int trackH = trackBottom - trackTop;
        if (trackH <= 0) {
            return;
        }
        graphics.fill(trackX, trackTop, trackX + 3, trackBottom, 0xFF263248);
        int thumbH = Math.max(10, trackH * visibleRows / Math.max(visibleRows, totalRows));
        int thumbY = trackTop + (trackH - thumbH) * Mth.clamp(scroll, 0, Math.max(1, maxScroll)) / Math.max(1, maxScroll);
        graphics.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFFC6D4EA);
    }

    private void renderFeedback(GuiGraphicsExtractor graphics) {
        StorageClientState state = StorageClient.state();
        if (!state.hasActiveFeedback()) {
            return;
        }
        StorageFeedback feedback = StorageFeedback.fromOrdinal(state.feedbackCode);
        // Successful actions stay silent; only real errors are shown (in red).
        if (feedback == StorageFeedback.OK) {
            return;
        }
        this.drawScaled(graphics, Component.translatable(this.feedbackLangKey(feedback)).getString(),
                RIGHT_X, FEEDBACK_Y, RIGHT_W, WARN);
    }

    /**
     * The shared feedback ordinal table is frozen, so interface-specific wording is chosen here for
     * the few re-used codes whose generic text mentions other storage blocks.
     */
    private String feedbackLangKey(StorageFeedback feedback) {
        return switch (feedback) {
            case NOT_OWNER -> "gui.superbia.storage.msg.not_interface_owner";
            case ALREADY_WHITELISTED -> "gui.superbia.storage.msg.filter_duplicate";
            case WHITELIST_FULL -> "gui.superbia.storage.msg.filter_full";
            case ALREADY_BOUND -> "gui.superbia.interface.msg.already_bound";
            case NOT_BOUND -> "gui.superbia.interface.msg.not_bound";
            default -> feedback.langKey();
        };
    }

    // ------------------------------------------------------------------ text helpers

    private void drawClipped(GuiGraphicsExtractor graphics, String raw, int x, int y, int maxWidth, int color) {
        if (raw == null || raw.isEmpty() || maxWidth <= 0) {
            return;
        }
        String shown = raw;
        if (this.font.width(shown) > maxWidth) {
            String ellipsis = "\u2026";
            int budget = Math.max(0, maxWidth - this.font.width(ellipsis));
            shown = this.font.plainSubstrByWidth(shown, budget) + ellipsis;
        }
        graphics.text(this.font, shown, x, y, color, false);
    }

    private void drawScaled(GuiGraphicsExtractor graphics, String raw, int x, int y, int maxWidth, int color) {
        if (raw == null || raw.isEmpty() || maxWidth <= 0) {
            return;
        }
        int width = this.font.width(raw);
        if (width <= maxWidth) {
            graphics.text(this.font, raw, x, y, color, false);
            return;
        }
        float scale = Math.max(0.45F, maxWidth / (float) width);
        // Target Matrix3x2fStack replaces the legacy PoseStack: pushMatrix/translate/scale/popMatrix.
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) x, (float) y);
        graphics.pose().scale(scale, scale);
        graphics.text(this.font, raw, 0, 0, color, false);
        graphics.pose().popMatrix();
    }

    /** Draws wrapped lines and returns the next free y coordinate. */
    private int drawWrapped(GuiGraphicsExtractor graphics, Component text, int x, int y, int maxWidth, int lineHeight, int color) {
        List<FormattedCharSequence> lines = this.font.split(text, maxWidth);
        int cy = y;
        for (FormattedCharSequence line : lines) {
            graphics.text(this.font, line, x, cy, color, false);
            cy += lineHeight;
        }
        return cy;
    }

    // ------------------------------------------------------------------ render / input

    /**
     * The legacy {@code render} override ran the whole screen first and then painted the pickup
     * range dropdown last with a z-translation of 450 so it hovered above everything. The target
     * base class extracts contents (background, widgets, labels, slots), carried/snapback items
     * and requests tooltips; a fresh stratum appended afterwards is the extraction-GUI equivalent
     * of that top-most pass, so the dropdown keeps its hover highlight from the same-frame cursor.
     */
    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (this.rangeMenuOpen && this.info != null) {
            graphics.nextStratum();
            this.renderRangeMenu(graphics, mouseX, mouseY);
        }
    }

    /**
     * Target extraction hook replacing the legacy tooltip block at the end of {@code render}. The
     * open pickup-range dropdown is modal and requests no custom tooltip; otherwise the hovered
     * range button or filter entry owns the deferred tooltip, and plain slot tooltips fall back to
     * the target base class exactly like the old {@code renderTooltip} call.
     */
    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        InterfaceInfoPayload current = this.info;
        if (!this.rangeMenuOpen && current != null) {
            double rx = mouseX - this.leftPos;
            double ry = mouseY - this.topPos;
            if (current.canConfigure() && current.mode() == 0 && rx >= RANGE_BTN_X && rx < RANGE_BTN_X + RANGE_BTN_W
                    && ry >= MODE_BTN_Y && ry < MODE_BTN_Y + CTRL_H) {
                int side = current.pickupRadius() * 2 + 1;
                List<Component> lines = new ArrayList<>();
                lines.add(Component.translatable("gui.superbia.interface.pickup.range.tooltip", side, side, side)
                        .withStyle(ChatFormatting.GOLD));
                lines.add(Component.translatable("gui.superbia.interface.pickup.range.hint")
                        .withStyle(ChatFormatting.GRAY));
                graphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
                return;
            }
            int index = this.filterIndexAt(rx, ry, current);
            if (index >= 0) {
                List<Component> lines = new ArrayList<>();
                if (index < current.filters().size()) {
                    lines.addAll(Screen.getTooltipFromItem(this.minecraft, current.filters().get(index)));
                } else {
                    String entry = current.tagFilters().get(index - current.filters().size());
                    String tagId = entry.startsWith("item:") ? entry.substring(5)
                            : (entry.startsWith("block:") ? entry.substring(6) : entry);
                    lines.add(Component.translatable("gui.superbia.interface.filter.tooltip.tag", "#" + tagId)
                            .withStyle(ChatFormatting.GOLD));
                }
                lines.add(Component.translatable("gui.superbia.interface.filter.tooltip.remove")
                        .withStyle(ChatFormatting.GRAY));
                graphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
                return;
            }
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    private int channelRowAt(double rx, double ry, InterfaceInfoPayload current) {
        if (!this.showsChannelList()) {
            return -1;
        }
        if (rx < RIGHT_X || rx >= RIGHT_X + RIGHT_W || ry < CH_BOX_Y + 1 || ry >= CH_BOX_Y + CH_BOX_H) {
            return -1;
        }
        int drawn = (int) ((ry - (CH_BOX_Y + 1)) / CH_ROW_H);
        if (drawn < 0 || drawn >= CH_VISIBLE_ROWS) {
            return -1;
        }
        int index = Mth.clamp(this.channelScroll, 0, this.maxChannelScroll()) + drawn;
        return index >= 0 && index < current.bindable().size() ? index : -1;
    }

    /** Composite filter index under the panel-relative mouse position: item entries first, then tags. */
    private int filterIndexAt(double rx, double ry, InterfaceInfoPayload current) {
        int total = current.filters().size() + current.tagFilters().size();
        if (total <= 0) {
            return -1;
        }
        double gx = rx - (FILTER_GRID_X - 1);
        double gy = ry - (FILTER_GRID_Y - 1);
        if (gx < 0.0 || gy < 0.0) {
            return -1;
        }
        int col = (int) (gx / FILTER_SLOT_PITCH);
        int row = (int) (gy / FILTER_SLOT_PITCH);
        if (col < 0 || col >= FILTER_GRID_COLS || row < 0 || row >= FILTER_GRID_ROWS) {
            return -1;
        }
        int index = row * FILTER_GRID_COLS + col;
        return index < total ? index : -1;
    }

    // Target input hooks take records: MouseButtonEvent carries the cursor position and button;
    // KeyEvent carries key/scancode/modifiers. The decision logic below is unchanged from the old
    // mouseClicked(double,double,int) / keyPressed(int,int,int) overrides; mouseScrolled keeps its
    // four-double signature on the target GuiEventListener/AbstractContainerScreen.
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        InterfaceInfoPayload current = this.info;
        double rx = mouseX - this.leftPos;
        double ry = mouseY - this.topPos;
        // The open pickup-range dropdown is modal: choose an option or click elsewhere to dismiss.
        if (this.rangeMenuOpen) {
            int picked = this.rangeOptionAt(rx, ry);
            if (button == 0 && picked >= 0) {
                this.selectPickupRange(picked);
            } else {
                this.rangeMenuOpen = false;
                this.refreshWidgets();
            }
            return true;
        }
        if (this.nameFilterInput != null && this.nameFilterInput.isFocused()
                && !this.nameFilterInput.isMouseOver(mouseX, mouseY)) {
            // Clicking anywhere outside the text box leaves input mode without closing the screen.
            this.setFocused(null);
        }
        if (current != null) {
            // Self-drawn accessible-channel rows.
            if (this.showsChannelList()) {
                int row = this.channelRowAt(rx, ry, current);
                if (row >= 0) {
                    if (button == 0) {
                        StorageClient.interfaceBindChannel(current.pos(), current.bindable().get(row).id());
                    }
                    return true;
                }
                if (rx >= RIGHT_X && rx < RIGHT_X + RIGHT_W && ry >= CH_BOX_Y && ry < CH_BOX_Y + CH_BOX_H) {
                    return true;
                }
            }
            // Self-drawn filter rows and their remove buttons.
            if (rx >= RIGHT_X && rx < RIGHT_X + RIGHT_W && ry >= FILTER_BOX_Y + 1 && ry < FILTER_BOX_Y + FILTER_BOX_H) {
                if (button == 0 && current.canConfigure()) {
                    int removeIndex = this.filterIndexAt(rx, ry, current);
                    if (removeIndex >= 0) {
                        StorageClient.interfaceFilterRemove(current.pos(), removeIndex);
                        return true;
                    }
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        if (this.rangeMenuOpen && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.rangeMenuOpen = false;
            this.refreshWidgets();
            return true;
        }
        if (this.nameFilterInput != null && this.nameFilterInput.isFocused()
                && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            this.addNameFilter();
            return true;
        }
        if (this.nameFilterInput != null && this.nameFilterInput.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                this.setFocused(null);
                return true;
            }
            // While typing a registry/tag name every key belongs to the text box, so inventory
            // hotkeys such as E cannot close the interface mid-input.
            this.nameFilterInput.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.rangeMenuOpen) {
            this.rangeMenuOpen = false;
            this.refreshWidgets();
            return true;
        }
        double rx = mouseX - this.leftPos;
        double ry = mouseY - this.topPos;
        int dir = scrollY > 0.0 ? -1 : (scrollY < 0.0 ? 1 : 0);
        if (dir != 0 && this.info != null && rx >= RIGHT_X && rx < RIGHT_X + RIGHT_W) {
            if (ry >= FILTER_BOX_Y && ry < FILTER_BOX_Y + FILTER_BOX_H) {
                return true;
            }
            if (this.showsChannelList() && ry >= CH_BOX_Y && ry < CH_BOX_Y + CH_BOX_H) {
                int max = this.maxChannelScroll();
                if (max > 0) {
                    this.channelScroll = Mth.clamp(this.channelScroll + dir, 0, max);
                }
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void removed() {
        super.removed();
        this.rangeMenuOpen = false;
        if (pendingInfo == this.info) {
            pendingInfo = null;
        }
        this.setFocused(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
