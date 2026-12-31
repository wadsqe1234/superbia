package com.superbia.client.storage;

import com.superbia.client.SuperbiaButton;
import com.superbia.menu.StorageTerminalMenu;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.core.StorageLimits;
import com.superbia.storage.net.ChannelSummary;
import com.superbia.storage.net.StorageHeaderPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Storage terminal screen (360 x 236 logical size).
 *
 * <p>Two views share the panel: the accessible-channel list and the subscribed channel view. The
 * server stays authoritative for contents and for the carried ("cursor") stack; this screen only
 * sends request payloads and renders what {@link StorageClientState} received. Player inventory
 * slots use vanilla container handling. Owner management lives in {@link StorageManageOverlay}.</p>
 *
 * <p>Target-26 adaptation: rewritten from the legacy immediate-mode {@code GuiGraphics} screen to
 * the extraction-based GUI. The legacy {@code renderBg} is {@link #extractContents}, the legacy
 * {@code renderLabels} is {@link #extractLabels}; the {@code render} override becomes
 * {@link #extractRenderState} (top-stratum management panel / sort dropdown) plus
 * {@link #extractTooltip} (storage-row tooltip, base slot fallback, modal suppression). The legacy
 * {@code render/renderBg/renderLabels} overrides no longer exist on the target classes. Input hooks
 * take the target {@link MouseButtonEvent} / {@link KeyEvent} records and mouse-scroll keeps its
 * four-double signature. All constants, state fields, hit regions, widget rules, timers, tick logic
 * and text strings are kept from the old screen.</p>
 */
public class StorageTerminalScreen extends AbstractContainerScreen<StorageTerminalMenu> {
    private static final int BG = 0xFF3F4E6C;
    private static final int TOP_BG = 0xFF62749A;
    private static final int BORDER = 0xFFB6C6E4;
    private static final int SLOT_BORDER = 0xFF2C3C58;
    private static final int LIST_BG = 0xFF34435F;
    private static final int ROW_HOVER = 0xFF4E6086;
    private static final int TEXT = 0xFFF2F6FF;
    private static final int DIM = 0xFFB4C4DE;
    private static final int ACCENT = 0xFF9AD4FF;
    private static final int GOLD = 0xFFFFE08A;
    private static final int GOOD = 0xFF8FE8AE;
    private static final int WARN = 0xFFFFA0A0;
    private static final int CLOSE_IDLE = 0xFFB46A6A;

    public static final int VISIBLE_ROWS = 5;
    /** Storage grid: vanilla 18x18 inventory slots. */
    public static final int SLOT_PITCH = 18;
    private static final int LIST_X = 10;
    private static final int LIST_Y = 47;
    private static final int ROW_HEIGHT = 18;
    private static final int CHANNEL_MANAGE_W = 46;
    private static final int CHANNEL_MANAGE_H = 16;
    /** Vertical breathing room between the storage grid panel and the player's main inventory wells. */
    private static final int GRID_INVENTORY_GAP = 10;
    private static final int GRID_MAX_EXTRA_PAD = 8;
    /** Design bounds of the responsive panel; actual size is clamped to the current window. */
    public static final int MAX_PANEL_W = 480;
    public static final int MAX_PANEL_H = 340;
    public static final int MIN_PANEL_W = 360;
    public static final int MIN_PANEL_H = 236;

    // Top bar (relative to leftPos/topPos).
    private static final int BACK_X0 = 4;
    private static final int BACK_X1 = 24;
    private static final int TOP_HIT_Y0 = 2;
    private static final int TOP_HIT_Y1 = 22;
    private static final int TITLE_X = 28;
    private static final int UNBIND_W = 56;
    private static final int UNBIND_H = 16;
    private static final int UNBIND_Y = 4;
    private static final int UNBIND_GAP = 6;
    private static final int UNBIND_TEXT = 0xFFFFDDDD;

    // Toolbar row (widgets).
    private static final int CONTROL_Y = 27;
    private static final int CONTROL_H = 18;
    private static final int SEARCH_X = 10;
    private static final int SEARCH_W = 118;
    private static final int SORT_X = 132;
    private static final int SORT_W = 66;
    private static final int MANAGE_W = 52;
    private static final int MANAGE_MARGIN = 10;
    private static final int REFRESH_W = 58;
    private static final int SORT_MENU_W = 100;
    private static final int SORT_OPTION_H = 16;
    private static final int SORT_MENU_PAD = 2;

    private static final long CONNECT_TIMEOUT_MS = 3500L;
    private static final long LIST_LOADING_TIMEOUT_MS = 5000L;

    private final StorageClientState state = StorageClient.state();
    private final StorageManageOverlay manageOverlay = new StorageManageOverlay(this, this.state);
    private int scrollRow;
    private int channelScroll;
    private int gridCols = 9;
    private int gridRows = 5;
    private int gridX = 99;
    private int gridY = 48;
    private int listH = 92;
    private int mainX = 99;
    private int mainY = 144;
    private int hotbarY = 200;
    private boolean sortMenuOpen;
    private boolean requestedInitialList;
    private boolean listLoading;
    private int listRequestRevision;
    private long listRequestAt;
    private long connectStartedAt;
    private boolean lastChannelView;

    /** A storage-grid item under the mouse and its absolute screen area, exposed to JEI. */
    public record HoveredStorageItem(ItemStack stack, Rect2i area) {}

    private EditBox searchBox;
    private Button sortButton;
    private Button manageButton;
    private Button refreshButton;
    private EditBox renameBox;
    private EditBox whitelistBox;

    public StorageTerminalScreen(StorageTerminalMenu menu, Inventory inventory, Component title) {
        // Target: imageWidth/imageHeight are final on AbstractContainerScreen and are set by the
        // five-argument constructor. The legacy constructor fixed 360x236 and init() then grew the
        // panel to the current window (MIN..MAX panel bounds, window - 3); the same responsive
        // clamp is evaluated here from the scaled window so super.init() still places the
        // responsive panel. 360x236 remains the minimum logical panel size.
        super(menu, inventory, title, responsiveWidth(), responsiveHeight());
    }

    /** Legacy init() clamp: {@code max(MIN_PANEL_W, min(MAX_PANEL_W, windowWidth - 3))}. */
    private static int responsiveWidth() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getWindow() == null) {
            return MIN_PANEL_W;
        }
        return Math.max(MIN_PANEL_W, Math.min(MAX_PANEL_W, minecraft.getWindow().getGuiScaledWidth() - 3));
    }

    /** Legacy init() clamp: {@code max(MIN_PANEL_H, min(MAX_PANEL_H, windowHeight - 3))}. */
    private static int responsiveHeight() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getWindow() == null) {
            return MIN_PANEL_H;
        }
        return Math.max(MIN_PANEL_H, Math.min(MAX_PANEL_H, minecraft.getWindow().getGuiScaledHeight() - 3));
    }

    public StorageClientState state() {
        return this.state;
    }

    public StorageManageOverlay manageOverlay() {
        return this.manageOverlay;
    }

    public int scrollRow() {
        return this.scrollRow;
    }

    /** Font accessor for the management panel. */
    public Font font() {
        return this.font;
    }

    /** Current logical panel height; the owner-management overlay stretches its background to match. */
    public int panelHeightValue() {
        return this.imageHeight;
    }

    // ------------------------------------------------------------------ setup / state sync

    @Override
    protected void init() {
        // Target: the responsive panel size (available window space up to the design bounds, so the
        // storage grid can grow with the window instead of leaving unused margins) is already fixed
        // by the constructor because imageWidth/imageHeight are final; super.init() centres that
        // panel for the current window width/height.
        super.init();
        this.layoutGridAndInventory();
        this.titleLabelX = 10;
        this.titleLabelY = 6;
        this.inventoryLabelX = this.mainX;
        this.inventoryLabelY = this.mainY - 10;
        int left = this.leftPos;
        int top = this.topPos;

        EditBox search = new EditBox(this.font, left + SEARCH_X, top + CONTROL_Y, SEARCH_W, CONTROL_H,
                Component.translatable("gui.superbia.storage.search.hint"));
        search.setMaxLength(32);
        search.setHint(Component.translatable("gui.superbia.storage.search.hint"));
        search.setValue(this.state.filter);
        search.setResponder(text -> {
            this.state.setFilter(text);
            this.scrollRow = Mth.clamp(this.scrollRow, 0, this.maxRowScroll());
        });
        this.searchBox = search;
        this.addRenderableWidget(search);

        this.sortButton = new SuperbiaButton(left + SORT_X, top + CONTROL_Y, SORT_W, CONTROL_H,
                Component.translatable(this.state.sortMode.langKey()), b -> {
            this.sortMenuOpen = !this.sortMenuOpen;
            this.refreshWidgets();
        });
        this.addRenderableWidget(this.sortButton);

        this.manageButton = new SuperbiaButton(left + this.imageWidth - MANAGE_MARGIN - MANAGE_W, top + CONTROL_Y,
                MANAGE_W, CONTROL_H, Component.translatable("gui.superbia.storage.button.manage"),
                b -> this.toggleManageOverlay());
        this.addRenderableWidget(this.manageButton);

        this.refreshButton = new SuperbiaButton(left + (this.imageWidth - REFRESH_W) / 2, top + CONTROL_Y,
                REFRESH_W, CONTROL_H,
                Component.translatable("gui.superbia.storage.channel_list.refresh"),
                b -> this.requestChannelListTracked());
        this.addRenderableWidget(this.refreshButton);

        // Management inputs are children of this screen (events / narration) but are drawn by the
        // overlay itself after its panel art, so they are registered with addWidget instead of
        // addRenderableWidget.
        EditBox rename = new EditBox(this.font,
                left + StorageManageOverlay.RENAME_INPUT_X, top + StorageManageOverlay.RENAME_Y,
                StorageManageOverlay.RENAME_INPUT_W, StorageManageOverlay.INPUT_H,
                Component.translatable("gui.superbia.storage.manage.rename.hint"));
        rename.setMaxLength(StorageLimits.MAX_NAME_CHARS);
        rename.setHint(Component.translatable("gui.superbia.storage.manage.rename.hint"));
        this.renameBox = rename;
        this.addWidget(rename);

        EditBox whitelist = new EditBox(this.font,
                left + StorageManageOverlay.WH_INPUT_X, top + StorageManageOverlay.WH_INPUT_Y,
                StorageManageOverlay.WH_INPUT_W, StorageManageOverlay.INPUT_H,
                Component.translatable("gui.superbia.storage.manage.whitelist.hint"));
        whitelist.setMaxLength(StorageLimits.MAX_NAME_CHARS);
        whitelist.setHint(Component.translatable("gui.superbia.storage.manage.whitelist.hint"));
        this.whitelistBox = whitelist;
        this.addWidget(whitelist);

        this.manageOverlay.bindInputs(rename, whitelist);
        this.manageOverlay.reset();
        this.setFocused(null);
        this.refreshWidgets();
    }

    /** Recomputes the responsive storage grid and moves the 36 player-inventory slots to the bottom. */
    private void layoutGridAndInventory() {
        int listW = this.imageWidth - 2 * LIST_X;
        this.gridCols = Math.max(9, (listW - 14) / SLOT_PITCH);
        this.gridX = LIST_X + (listW - this.gridCols * SLOT_PITCH) / 2;
        this.hotbarY = this.imageHeight - 34;
        this.mainY = this.hotbarY - 55;
        this.mainX = (this.imageWidth - 9 * SLOT_PITCH) / 2;
        // Reserve GRID_INVENTORY_GAP between the list panel's bottom edge and the main inventory top.
        int available = this.mainY - 1 - GRID_INVENTORY_GAP - LIST_Y;
        this.gridRows = Math.max(1, (available - 2) / SLOT_PITCH);
        int contentH = this.gridRows * SLOT_PITCH + 2;
        int extraPad = Math.max(0, Math.min(GRID_MAX_EXTRA_PAD, available - contentH));
        this.listH = contentH + extraPad;
        this.gridY = LIST_Y + 1 + extraPad / 2;
        this.menu.layoutPlayerSlots(this.mainX, this.mainY, this.hotbarY);
    }

    private boolean isChannelView() {
        return this.state.currentChannelId != null && this.state.header != null;
    }

    /** A reader was opened with a known binding but its subscription header has not arrived yet. */
    private boolean isAwaitingBoundHeader() {
        return this.state.boundMode && this.state.boundChannelId != null && !this.isChannelView();
    }

    private boolean canManageCurrent() {
        return this.isChannelView() && this.state.header != null && this.state.header.canManage();
    }

    /** The overlay may target the subscribed channel or an owned channel opened from the list. */
    private boolean canManageOverlayTarget() {
        if (this.state.listManageChannelId != null) {
            return this.state.listManageHeader != null && this.state.listManageHeader.canManage();
        }
        return this.canManageCurrent();
    }

    private boolean hasCarried() {
        return !this.menu.getCarried().isEmpty();
    }

    private int closeX0() {
        return this.imageWidth - 24;
    }

    private int closeX1() {
        return this.imageWidth - 4;
    }

    private int unbindX0() {
        return this.closeX0() - UNBIND_GAP - UNBIND_W;
    }

    /** The unbind control is only drawn and clickable for a bound reader in the channel view. */
    private boolean isUnbindHit(double rx, double ry) {
        if (!this.state.boundMode || !this.isChannelView() || this.manageOverlay.isOpen()) {
            return false;
        }
        int x = this.unbindX0();
        return rx >= x && rx < x + UNBIND_W && ry >= UNBIND_Y && ry < UNBIND_Y + UNBIND_H;
    }

    private int listWidth() {
        return this.imageWidth - 2 * LIST_X;
    }

    private int maxRowScroll() {
        return Math.max(0, this.gridRowCount() - this.gridRows);
    }

    /** Number of grid rows needed for the current filtered/sorted view. */
    private int gridRowCount() {
        return (this.state.view().size() + this.gridCols - 1) / this.gridCols;
    }

    private int currentRowStart() {
        return Mth.clamp(this.scrollRow, 0, this.maxRowScroll());
    }

    private int maxChannelScroll() {
        return Math.max(0, this.state.channels.size() - VISIBLE_ROWS);
    }

    private int clampedChannelScroll() {
        return Mth.clamp(this.channelScroll, 0, this.maxChannelScroll());
    }

    /** Keeps widget visibility, activity and labels in sync with the current view / sync phase. */
    private void refreshWidgets() {
        boolean channelView = this.isChannelView();
        boolean overlayOpen = this.manageOverlay.isOpen();
        if (overlayOpen && !this.canManageOverlayTarget()) {
            this.manageOverlay.reset();
            overlayOpen = false;
        }
        if (this.sortMenuOpen && (!channelView || overlayOpen)) {
            this.sortMenuOpen = false;
        }
        if (this.searchBox != null) {
            boolean vis = channelView && !overlayOpen;
            this.searchBox.setVisible(vis);
            this.searchBox.active = vis;
            this.searchBox.setEditable(vis);
            if (!vis && this.getFocused() == this.searchBox) {
                this.setFocused(null);
            }
        }
        if (this.sortButton != null && this.manageButton != null && this.refreshButton != null) {
            this.sortButton.visible = channelView && !overlayOpen;
            this.sortButton.active = this.sortButton.visible;
            this.sortButton.setMessage(Component.translatable(this.state.sortMode.langKey()));

            this.manageButton.visible = channelView && !overlayOpen && this.canManageCurrent();
            this.manageButton.active = this.manageButton.visible;

            this.refreshButton.visible = !channelView && !overlayOpen && !this.state.boundMode;
            this.refreshButton.active = this.refreshButton.visible;
        }
        this.refreshOverlayInputs(overlayOpen);
    }

    private void refreshOverlayInputs(boolean overlayOpen) {
        if (this.renameBox != null) {
            this.renameBox.setVisible(overlayOpen);
            this.renameBox.active = overlayOpen;
            this.renameBox.setEditable(overlayOpen);
            if (!overlayOpen && this.getFocused() == this.renameBox) {
                this.setFocused(null);
            }
        }
        if (this.whitelistBox != null) {
            this.whitelistBox.setVisible(overlayOpen);
            this.whitelistBox.active = overlayOpen;
            this.whitelistBox.setEditable(overlayOpen);
            if (!overlayOpen && this.getFocused() == this.whitelistBox) {
                this.setFocused(null);
            }
        }
    }

    private void requestChannelListTracked() {
        this.listLoading = true;
        this.listRequestRevision = this.state.channelListRevision;
        this.listRequestAt = System.currentTimeMillis();
        StorageClient.requestChannelList();
    }

    private void toggleManageOverlay() {
        if (this.manageOverlay.isOpen()) {
            this.closeManageOverlay();
            return;
        }
        this.openManageOverlayForCurrent();
    }

    /** Opens and pre-fills the owner management panel for the currently subscribed channel. */
    private void openManageOverlayForCurrent() {
        if (!this.canManageCurrent() || this.state.header == null) {
            return;
        }
        this.setFocused(null);
        this.manageOverlay.reset();
        if (this.renameBox != null) {
            this.renameBox.setValue(this.state.header.name());
        }
        if (this.whitelistBox != null) {
            this.whitelistBox.setValue("");
        }
        this.manageOverlay.setOpen(true);
        this.refreshWidgets();
    }

    /**
     * Opens the management panel for one of the viewer's own channels straight from the channel
     * list. The list view stays visible underneath; no subscription or channel switch is made.
     */
    private void openListManage(ChannelSummary summary) {
        if (summary == null || !summary.canManage()) {
            return;
        }
        this.setFocused(null);
        this.manageOverlay.reset();
        this.state.beginListManage(summary);
        if (this.renameBox != null) {
            this.renameBox.setValue(summary.name());
        }
        if (this.whitelistBox != null) {
            this.whitelistBox.setValue("");
        }
        this.manageOverlay.setOpen(true);
        StorageClient.requestManageInfo(summary.id());
        this.refreshWidgets();
    }

    /** Closes the management panel and drops any focus held by its inputs. */
    public void closeManageOverlay() {
        boolean listMode = this.state.listManageChannelId != null;
        this.manageOverlay.reset();
        this.setFocused(null);
        this.refreshWidgets();
        if (listMode) {
            // Pick up renames / mode changes / deletions made while managing from the list.
            this.requestChannelListTracked();
        }
    }

    // ------------------------------------------------------------------ tick

    @Override
    protected void containerTick() {
        super.containerTick();
        this.manageOverlay.tick();
        long now = System.currentTimeMillis();
        if (!this.requestedInitialList) {
            this.requestedInitialList = true;
            if (!this.state.boundMode && this.state.currentChannelId == null
                    && this.state.phase == StorageClientState.SyncPhase.IDLE) {
                this.requestChannelListTracked();
            }
        }
        if (this.listLoading && (this.state.channelListRevision != this.listRequestRevision
                || now - this.listRequestAt > LIST_LOADING_TIMEOUT_MS)) {
            this.listLoading = false;
        }

        boolean channelView = this.isChannelView();
        if (channelView && !this.lastChannelView) {
            // Fresh header applied: start at the top of the new channel.
            this.scrollRow = 0;
            this.connectStartedAt = 0L;
            this.manageOverlay.reset();
            this.setFocused(null);
            this.channelScroll = this.clampedChannelScroll();
        } else if (!channelView && this.lastChannelView) {
            // Channel closed by the server (deleted / access revoked) or reset locally.
            this.scrollRow = 0;
            this.connectStartedAt = 0L;
            this.manageOverlay.reset();
            if (this.searchBox != null && !this.searchBox.getValue().isEmpty()) {
                this.searchBox.setValue("");
            }
            if (this.getFocused() != null) {
                this.setFocused(null);
            }
        }
        this.lastChannelView = channelView;

        if (!channelView) {
            StorageClientState.SyncPhase phase = this.state.phase;
            if (this.state.currentChannelId == null
                    && (phase == StorageClientState.SyncPhase.WAITING_HEADER || phase == StorageClientState.SyncPhase.SYNCING)) {
                // A subscribe attempt that never answers (e.g. NO_ACCESS feedback) times out back to idle.
                if (this.connectStartedAt == 0L) {
                    this.connectStartedAt = now;
                } else if (now - this.connectStartedAt > CONNECT_TIMEOUT_MS) {
                    this.connectStartedAt = 0L;
                    this.state.resetForChannelList();
                    this.requestChannelListTracked();
                }
            } else {
                this.connectStartedAt = 0L;
            }
            this.channelScroll = Mth.clamp(this.channelScroll, 0, this.maxChannelScroll());
        } else {
            this.scrollRow = Mth.clamp(this.scrollRow, 0, this.maxRowScroll());
        }
        this.refreshWidgets();
    }

    // ------------------------------------------------------------------ drawing

    /**
     * Target extraction hook replacing the legacy {@code renderBg(GuiGraphics, float, int, int)}.
     * It runs once per frame before the base class extracts the renderable widgets, calls
     * {@link #extractLabels} under the panel-origin pose and extracts the player-inventory slots.
     * All background draws keep the legacy screen-space coordinates.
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
        // Storage / channel list area.
        int listW = this.imageWidth - 2 * LIST_X;
        graphics.fill(left + LIST_X, top + LIST_Y, left + LIST_X + listW, top + LIST_Y + this.listH, LIST_BG);
        graphics.outline(left + LIST_X, top + LIST_Y, listW, this.listH, SLOT_BORDER);
        // Player inventory slot wells (36 vanilla slots).
        for (Slot slot : this.menu.slots) {
            int sx = left + slot.x - 1;
            int sy = top + slot.y - 1;
            com.superbia.client.AstralUi.drawWell(graphics, sx, sy);
        }
        // The target base class draws the widgets, then calls extractLabels / extracts slots under a
        // pose translated to leftPos/topPos; the legacy renderTooltip call is no longer needed here.
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    /**
     * Target extraction hook replacing the legacy {@code renderLabels}. It is called by the target
     * base class with the same-frame cursor coordinates under a pose already translated to
     * leftPos/topPos, so every label, storage row, channel row and status line keeps its
     * panel-relative coordinates and the hover math works on panel-relative mouse positions.
     */
    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        boolean channelView = this.isChannelView();
        boolean overlayOpen = this.manageOverlay.isOpen();
        double rx = mouseX - this.leftPos;
        double ry = mouseY - this.topPos;

        // Top bar: back / title / info line / close.
        boolean backHover = !overlayOpen && rx >= BACK_X0 && rx <= BACK_X1 && ry >= TOP_HIT_Y0 && ry <= TOP_HIT_Y1;
        graphics.text(this.font, "\u2190", 9, 8, backHover ? TEXT : DIM, false);
        boolean closeHover = !overlayOpen && rx >= this.closeX0() && rx <= this.closeX1()
                && ry >= TOP_HIT_Y0 && ry <= TOP_HIT_Y1;
        graphics.text(this.font, "\u2715", this.imageWidth - 19, 8, closeHover ? WARN : CLOSE_IDLE, false);
        this.renderUnbindButton(graphics, rx, ry);

        StorageHeaderPayload header = this.state.header;
        String title = channelView && header != null ? header.name()
                : Component.translatable("gui.superbia.storage.title").getString();
        int titleRight = this.imageWidth - 28;
        if (this.state.boundMode) {
            // Reserve the unbind button's slot so the title and info line never run underneath it.
            titleRight = this.unbindX0() - UNBIND_GAP;
        }
        int titleMaxW = Math.max(60, titleRight - TITLE_X);
        this.drawClipped(graphics, title, TITLE_X, 4, titleMaxW, TEXT);
        if (channelView && header != null) {
            String owner = Component.translatable("gui.superbia.storage.channel.owner", header.ownerName()).getString();
            String mode = Component.translatable(header.publicAccess()
                    ? "gui.superbia.storage.channel.mode.public"
                    : "gui.superbia.storage.channel.mode.private").getString();
            String stats = Component.translatable("gui.superbia.storage.channel.stats",
                    header.installedDrives(), this.state.rows.size(), header.typeCapacity(),
                    StorageClientState.formatCompact(this.state.derivedTotalCount())).getString();
            this.drawScaled(graphics, owner + "  " + mode + "  " + stats, TITLE_X, 14, titleMaxW, DIM);
        } else if (this.isAwaitingBoundHeader()) {
            // Bound readers go straight to the storage view; never paint channel-list labels meanwhile.
            graphics.text(this.font, Component.translatable("gui.superbia.storage.channel.connecting"),
                    TITLE_X, 14, ACCENT, false);
        } else {
            graphics.text(this.font, Component.translatable("gui.superbia.storage.channel_list.title"),
                    TITLE_X, 14, DIM, false);
            StorageClientState.SyncPhase phase = this.state.phase;
            if (phase == StorageClientState.SyncPhase.WAITING_HEADER || phase == StorageClientState.SyncPhase.SYNCING) {
                String connecting = Component.translatable("gui.superbia.storage.channel.connecting").getString();
                graphics.text(this.font, connecting, this.imageWidth - 24 - this.font.width(connecting), 14, ACCENT, false);
            }
        }

        if (channelView) {
            this.renderStorageRows(graphics, rx, ry, overlayOpen);
        } else if (!this.isAwaitingBoundHeader()) {
            this.renderChannelRows(graphics, rx, ry, overlayOpen);
        }
        this.renderStatusLine(graphics, channelView, overlayOpen);
    }

    /** Red unbind button sitting left of the close glyph in bound reader mode. */
    private void renderUnbindButton(GuiGraphicsExtractor graphics, double rx, double ry) {
        if (!this.state.boundMode || !this.isChannelView() || this.manageOverlay.isOpen()) {
            return;
        }
        int x = this.unbindX0();
        boolean hover = this.isUnbindHit(rx, ry);
        com.superbia.client.AstralUi.paintButton(graphics, x, UNBIND_Y, UNBIND_W, UNBIND_H, hover ? 3 : 2);
        String label = Component.translatable("gui.superbia.storage.button.unbind").getString();
        int textX = x + (UNBIND_W - this.font.width(label)) / 2;
        graphics.text(this.font, label, textX, UNBIND_Y + (UNBIND_H - 8) / 2,
                hover ? 0xFFFFFFFF : UNBIND_TEXT, false);
    }

    private void renderStorageRows(GuiGraphicsExtractor graphics, double rx, double ry, boolean overlayOpen) {
        boolean synced = this.state.isSynced();
        List<StorageClientState.Row> view = this.state.view();
        if (view.isEmpty()) {
            int textY = LIST_Y + 16;
            if (!synced) {
                Component msg = this.state.phase == StorageClientState.SyncPhase.SYNCING
                        ? Component.translatable("gui.superbia.storage.channel.syncing",
                                this.state.receivedEntries, this.state.totalEntries)
                        : Component.translatable("gui.superbia.storage.channel.connecting");
                graphics.text(this.font, msg, LIST_X + 8, textY, DIM, false);
            } else {
                Component msg = this.state.rows.isEmpty()
                        ? Component.translatable("gui.superbia.storage.empty_channel")
                        : Component.translatable("gui.superbia.storage.empty_search");
                this.drawWrapped(graphics, msg, LIST_X + 8, textY, this.listWidth() - 24, 11, DIM);
            }
        } else {
            int start = this.currentRowStart();
            boolean inList = !overlayOpen && rx >= LIST_X && rx < LIST_X + this.listWidth()
                    && ry >= LIST_Y && ry < LIST_Y + this.listH;
            int hoveredIndex = inList ? this.cellIndexAt(rx, ry) : -1;
            for (int gridRow = 0; gridRow < this.gridRows; gridRow++) {
                for (int col = 0; col < this.gridCols; col++) {
                    int index = (start + gridRow) * this.gridCols + col;
                    int x = this.gridX + col * SLOT_PITCH;
                    int y = this.gridY + gridRow * SLOT_PITCH;
                    boolean hovered = synced && index == hoveredIndex;
                    // Vanilla-style 18x18 item slot with the same well colours as the player inventory.
                    com.superbia.client.AstralUi.drawWell(graphics, x - 1, y - 1, hovered);
                    if (index >= view.size()) {
                        continue;
                    }
                    StorageClientState.Row row = view.get(index);
                    graphics.item(row.descriptor, x, y);
                    // Keep vanilla durability/cooldown decorations, but draw the count ourselves at a
                    // smaller scale so compact values never spill across neighbouring slots.
                    graphics.itemDecorations(this.font, row.descriptor, x, y);
                    if (row.count > 1L) {
                        this.drawSlotCount(graphics, StorageClientState.formatSlotCount(row.count), x, y);
                    }
                }
            }
        }
        int maxScroll = this.maxRowScroll();
        if (maxScroll > 0) {
            int trackX = this.gridX + this.gridCols * SLOT_PITCH + 5;
            int trackTop = this.gridY - 1;
            int trackBottom = this.gridY + this.gridRows * SLOT_PITCH - 1;
            graphics.fill(trackX, trackTop, trackX + 3, trackBottom, 0xFF263248);
            int trackH = trackBottom - trackTop;
            int totalRows = this.gridRowCount();
            int thumbH = Math.max(10, trackH * this.gridRows / Math.max(this.gridRows, totalRows));
            int thumbY = trackTop + (trackH - thumbH) * this.currentRowStart() / maxScroll;
            graphics.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFFC6D4EA);
        }
    }

    /**
     * Draws the compact stored amount in the lower-right corner of a slot at a reduced scale
     * (0.75x, shrinking further only if needed to stay within 16 px) with the vanilla shadow.
     */
    private void drawSlotCount(GuiGraphicsExtractor graphics, String text, int x, int y) {
        int width = this.font.width(text);
        if (width <= 0) {
            return;
        }
        float scale = Math.min(0.75F, 16.0F / width);
        float drawW = width * scale;
        float top = y + 17.0F - 8.0F * scale;
        // Target Matrix3x2fStack replaces the legacy PoseStack: pushMatrix/translate/scale/popMatrix.
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + 17.0F - drawW, top);
        graphics.pose().scale(scale, scale);
        graphics.text(this.font, text, 0, 0, 0xFFFFFFFF, true);
        graphics.pose().popMatrix();
    }

    private void renderChannelRows(GuiGraphicsExtractor graphics, double rx, double ry, boolean overlayOpen) {
        List<ChannelSummary> channels = this.state.channels;
        if (channels.isEmpty()) {
            int textY = LIST_Y + 16;
            StorageClientState.SyncPhase phase = this.state.phase;
            if (this.listLoading || phase == StorageClientState.SyncPhase.WAITING_HEADER
                    || phase == StorageClientState.SyncPhase.SYNCING) {
                graphics.text(this.font, Component.translatable("gui.superbia.storage.channel.connecting"),
                        LIST_X + 8, textY, DIM, false);
            } else {
                this.drawWrapped(graphics, Component.translatable("gui.superbia.storage.channel_list.empty"),
                        LIST_X + 8, textY, this.listWidth() - 24, 11, DIM);
            }
        } else {
            int start = this.clampedChannelScroll();
            int listW = this.listWidth();
            boolean inList = !overlayOpen && rx >= LIST_X && rx < LIST_X + listW
                    && ry >= LIST_Y && ry < LIST_Y + this.listH;
            int textX = LIST_X + 6;
            int textRight = LIST_X + listW - 10;
            for (int drawn = 0; drawn < VISIBLE_ROWS; drawn++) {
                int index = start + drawn;
                if (index >= channels.size()) {
                    break;
                }
                ChannelSummary summary = channels.get(index);
                int y = LIST_Y + drawn * ROW_HEIGHT;
                boolean hovered = inList && ry >= y && ry < y + ROW_HEIGHT;
                if (hovered) {
                    graphics.fill(LIST_X + 1, y, LIST_X + listW - 1, y + ROW_HEIGHT, ROW_HOVER);
                }
                // Owned channels get an inline Manage button on the right of the row, so their
                // settings are reachable directly from the channel list without entering first.
                int rowRight = textRight;
                if (summary.canManage()) {
                    int manageX = textRight - CHANNEL_MANAGE_W;
                    int manageY = y + 1;
                    boolean manageHovered = inList && rx >= manageX && rx < manageX + CHANNEL_MANAGE_W
                            && ry >= manageY && ry < manageY + CHANNEL_MANAGE_H;
                    com.superbia.client.AstralUi.paintButton(graphics, manageX, manageY, CHANNEL_MANAGE_W, CHANNEL_MANAGE_H, manageHovered ? 1 : 0);
                    String manageLabel = Component.translatable("gui.superbia.storage.button.manage").getString();
                    int manageTextX = manageX + (CHANNEL_MANAGE_W - this.font.width(manageLabel)) / 2;
                    graphics.text(this.font, manageLabel, manageTextX, manageY + 4,
                            manageHovered ? 0xFFFFFFFF : GOLD, false);
                    rowRight = manageX - 6;
                }
                // Line 1: name (left) and access mode (right).
                String mode = Component.translatable(summary.publicAccess()
                        ? "gui.superbia.storage.channel.mode.public"
                        : "gui.superbia.storage.channel.mode.private").getString();
                int modeW = this.font.width(mode);
                int modeX = rowRight - modeW;
                this.drawClipped(graphics, summary.name(), textX, y + 1, Math.max(12, modeX - 6 - textX),
                        summary.canManage() ? GOLD : (hovered ? 0xFFFFFFFF : TEXT));
                graphics.text(this.font, mode, modeX, y + 1, summary.publicAccess() ? ACCENT : DIM, false);
                // Line 2: owner (left) and live statistics (right).
                String owner = Component.translatable("gui.superbia.storage.channel.owner", summary.ownerName()).getString();
                String stats = Component.translatable("gui.superbia.storage.channel.stats",
                        summary.installedDrives(), summary.typeCount(), summary.typeCapacity(),
                        StorageClientState.formatCompact(summary.totalCount())).getString();
                int statsW = this.font.width(stats);
                int maxStatsW = Math.max(60, Math.min(220, rowRight - textX - 96));
                int statsDrawW = Math.min(statsW, maxStatsW);
                int ownerMax = Math.max(20, rowRight - statsDrawW - 8 - textX);
                this.drawClipped(graphics, owner, textX, y + 9, ownerMax, DIM);
                this.drawScaledRight(graphics, stats, rowRight, y + 9, maxStatsW, DIM);
            }
        }
        int maxScroll = this.maxChannelScroll();
        if (maxScroll > 0) {
            int trackX = LIST_X + this.listWidth() - 5;
            int trackTop = LIST_Y + 2;
            int trackBottom = LIST_Y + this.listH - 2;
            graphics.fill(trackX, trackTop, trackX + 3, trackBottom, 0xFF263248);
            int trackH = trackBottom - trackTop;
            int thumbH = Math.max(10, trackH * VISIBLE_ROWS / Math.max(VISIBLE_ROWS, channels.size()));
            int thumbY = trackTop + (trackH - thumbH) * this.clampedChannelScroll() / maxScroll;
            graphics.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFFC6D4EA);
        }
    }

    /** Bottom status line: active feedback (or a context hint) on the left, sync state on the right. */
    private void renderStatusLine(GuiGraphicsExtractor graphics, boolean channelView, boolean overlayOpen) {
        // Leave a little breathing room between the hotbar wells (which end at height-17) and the hint.
        int y = this.imageHeight - 13;
        int rightX = LIST_X + this.listWidth();
        int leftLimit = rightX;
        if (channelView) {
            StorageClientState.SyncPhase phase = this.state.phase;
            Component syncLabel;
            int syncColor;
            if (phase == StorageClientState.SyncPhase.SYNCED) {
                syncLabel = Component.translatable("gui.superbia.storage.channel.ready");
                syncColor = GOOD;
            } else if (phase == StorageClientState.SyncPhase.SYNCING) {
                syncLabel = Component.translatable("gui.superbia.storage.channel.syncing",
                        this.state.receivedEntries, this.state.totalEntries);
                syncColor = DIM;
            } else {
                syncLabel = Component.translatable("gui.superbia.storage.channel.connecting");
                syncColor = ACCENT;
            }
            String syncText = syncLabel.getString();
            int syncW = this.font.width(syncText);
            graphics.text(this.font, syncText, rightX - syncW, y, syncColor, false);
            leftLimit = rightX - syncW - 6;
        }
        int avail = Math.max(24, leftLimit - LIST_X);
        StorageFeedback feedback = this.state.hasActiveFeedback()
                ? StorageFeedback.fromOrdinal(this.state.feedbackCode) : null;
        // Successful actions keep the persistent operation hint instead of flashing an "OK" label;
        // real errors and a pending offline lookup still replace it temporarily.
        if (feedback != null && feedback != StorageFeedback.OK) {
            int color = feedback == StorageFeedback.LOOKUP_PENDING ? ACCENT : WARN;
            this.drawScaled(graphics, Component.translatable(feedback.langKey()).getString(), LIST_X, y, avail, color);
        } else if (channelView && this.state.isSynced() && !overlayOpen) {
            Component hint = this.hasCarried()
                    ? Component.translatable("gui.superbia.storage.hint.deposit")
                    : Component.translatable("gui.superbia.storage.hint.take");
            this.drawScaled(graphics, hint.getString(), LIST_X, y, avail, DIM);
        }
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

    private void drawScaledRight(GuiGraphicsExtractor graphics, String raw, int rightX, int y, int maxWidth, int color) {
        if (raw == null || raw.isEmpty()) {
            return;
        }
        int width = this.font.width(raw);
        if (width <= maxWidth) {
            graphics.text(this.font, raw, rightX - width, y, color, false);
            return;
        }
        float scale = Math.max(0.45F, maxWidth / (float) width);
        float drawW = width * scale;
        // Target Matrix3x2fStack replaces the legacy PoseStack: pushMatrix/translate/scale/popMatrix.
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) (rightX - drawW), (float) y);
        graphics.pose().scale(scale, scale);
        graphics.text(this.font, raw, 0, 0, color, false);
        graphics.pose().popMatrix();
    }

    private void drawWrapped(GuiGraphicsExtractor graphics, Component text, int x, int y, int maxWidth, int lineHeight, int color) {
        List<FormattedCharSequence> lines = this.font.split(text, maxWidth);
        int cy = y;
        for (FormattedCharSequence line : lines) {
            graphics.text(this.font, line, x, cy, color, false);
            cy += lineHeight;
        }
    }

    // ------------------------------------------------------------------ sort menu

    private int sortMenuTop() {
        return CONTROL_Y + CONTROL_H + 1;
    }

    private int sortMenuHeight() {
        return SORT_MENU_PAD * 2 + StorageClientState.SortMode.values().length * SORT_OPTION_H;
    }

    /** Sort mode under the panel-relative mouse position, or {@code null} outside the option rows. */
    private StorageClientState.SortMode sortOptionAt(double rx, double ry) {
        int x = SORT_X + SORT_MENU_PAD;
        int y = this.sortMenuTop() + SORT_MENU_PAD;
        int innerW = SORT_MENU_W - SORT_MENU_PAD * 2;
        int innerH = StorageClientState.SortMode.values().length * SORT_OPTION_H;
        if (rx < x || rx >= x + innerW || ry < y || ry >= y + innerH) {
            return null;
        }
        int index = (int) ((ry - y) / SORT_OPTION_H);
        StorageClientState.SortMode[] modes = StorageClientState.SortMode.values();
        return index >= 0 && index < modes.length ? modes[index] : null;
    }

    private void selectSortMode(StorageClientState.SortMode mode) {
        this.state.setSortMode(mode);
        this.scrollRow = 0;
        this.sortMenuOpen = false;
        this.refreshWidgets();
    }

    /**
     * Dropdown listing every sort mode; drawn above the storage grid on a fresh top stratum. It
     * keeps absolute screen coordinates like the legacy render pass.
     */
    private void renderSortMenu(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int x = this.leftPos + SORT_X;
        int y = this.topPos + this.sortMenuTop();
        int height = this.sortMenuHeight();
        graphics.fill(x, y, x + SORT_MENU_W, y + height, BG);
        graphics.outline(x, y, SORT_MENU_W, height, BORDER);
        StorageClientState.SortMode hovered = this.sortOptionAt(mouseX - this.leftPos, mouseY - this.topPos);
        StorageClientState.SortMode[] modes = StorageClientState.SortMode.values();
        for (int i = 0; i < modes.length; i++) {
            StorageClientState.SortMode mode = modes[i];
            int ox = x + SORT_MENU_PAD;
            int oy = y + SORT_MENU_PAD + i * SORT_OPTION_H;
            int ow = SORT_MENU_W - SORT_MENU_PAD * 2;
            boolean selected = mode == this.state.sortMode;
            if (mode == hovered) {
                graphics.fill(ox, oy, ox + ow, oy + SORT_OPTION_H, 0xFF6C82AC);
            } else if (selected) {
                graphics.fill(ox, oy, ox + ow, oy + SORT_OPTION_H, 0xFF4E6086);
            }
            String label = Component.translatable(mode.langKey()).getString();
            int color = mode == hovered ? 0xFFFFFFFF : (selected ? GOLD : TEXT);
            graphics.text(this.font, label, ox + 6, oy + 4, color, false);
            if (selected) {
                String mark = "\u2713";
                graphics.text(this.font, mark, ox + ow - this.font.width(mark) - 5, oy + 4, GOLD, false);
            }
        }
    }

    // ------------------------------------------------------------------ rendering entry

    /**
     * Target extraction entry replacing the legacy {@code render} override. The base class first
     * extracts the panel background, the renderable widgets, the labels/self-drawn storage and
     * channel rows, the player-inventory slots, the carried item and the tooltip; that pass is the
     * extraction-GUI equivalent of the old {@code super.render(...)} call. Like the old z +500 /
     * z +450 passes, the open owner-management panel or the open sort dropdown is then drawn on a
     * fresh top stratum so it covers every earlier layer, including extracted items and their
     * count overlays.
     */
    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (this.manageOverlay.isOpen()) {
            // Items and their count overlays are extracted above plain text/backgrounds. A new
            // stratum lifts the whole management panel above them so the opaque panel covers the
            // grid and inventory behind it instead of letting those items bleed through.
            graphics.nextStratum();
            this.manageOverlay.render(graphics, mouseX, mouseY, partialTick);
            return;
        }
        if (this.sortMenuOpen) {
            graphics.nextStratum();
            this.renderSortMenu(graphics, mouseX, mouseY);
        }
    }

    /**
     * Target extraction hook replacing the legacy tooltip block at the end of {@code render}. The
     * legacy screen returned before its tooltip block while the management panel or the sort
     * dropdown was open (both are modal), so no tooltip is requested then. Otherwise a hovered
     * storage row owns the deferred tooltip (item lines plus the exact stored count), and any other
     * hover falls back to the target base class slot tooltip exactly like the old
     * {@code renderTooltip} call.
     */
    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (this.manageOverlay.isOpen() || this.sortMenuOpen) {
            return;
        }
        StorageClientState.Row hovered = this.hoveredRow(mouseX, mouseY);
        if (hovered != null) {
            List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(this.minecraft, hovered.descriptor));
            lines.add(Component.translatable("tooltip.superbia.storage.exact_count",
                    StorageClientState.formatCount(hovered.count)).withStyle(ChatFormatting.GOLD));
            graphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
            return;
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    /** View index of the grid cell under the panel-relative mouse position, or {@code -1}. */
    private int cellIndexAt(double rx, double ry) {
        double gx = rx - this.gridX;
        double gy = ry - this.gridY;
        if (gx < 0.0 || gy < 0.0) {
            return -1;
        }
        int col = (int) (gx / SLOT_PITCH);
        int row = (int) (gy / SLOT_PITCH);
        if (col < 0 || col >= this.gridCols || row < 0 || row >= this.gridRows) {
            return -1;
        }
        int index = (this.currentRowStart() + row) * this.gridCols + col;
        return index >= 0 && index < this.state.view().size() ? index : -1;
    }

    private StorageClientState.Row hoveredRow(double mouseX, double mouseY) {
        if (!this.isChannelView() || this.manageOverlay.isOpen() || this.sortMenuOpen) {
            return null;
        }
        double rx = mouseX - this.leftPos;
        double ry = mouseY - this.topPos;
        int index = this.cellIndexAt(rx, ry);
        return index >= 0 ? this.state.view().get(index) : null;
    }

    /**
     * Returns the storage-grid item under the mouse with its absolute 16x16 screen area.
     * JEI reads this through its optional GUI handler; player inventory slots keep vanilla handling.
     */
    public HoveredStorageItem hoveredStorageItem(double mouseX, double mouseY) {
        StorageClientState.Row row = this.hoveredRow(mouseX, mouseY);
        if (row == null) {
            return null;
        }
        double rx = mouseX - this.leftPos;
        double ry = mouseY - this.topPos;
        int index = this.cellIndexAt(rx, ry);
        if (index < 0) {
            return null;
        }
        int start = this.currentRowStart();
        int relative = index - start * this.gridCols;
        int col = relative % this.gridCols;
        int gridRow = relative / this.gridCols;
        int x = this.leftPos + this.gridX + col * SLOT_PITCH;
        int y = this.topPos + this.gridY + gridRow * SLOT_PITCH;
        return new HoveredStorageItem(row.descriptor.copy(), new Rect2i(x, y, 16, 16));
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.manageOverlay.isOpen()) {
            this.manageOverlay.mouseScrolled(mouseX, mouseY, scrollY);
            return true;
        }
        if (this.sortMenuOpen) {
            this.sortMenuOpen = false;
            this.refreshWidgets();
            return true;
        }
        double rx = mouseX - this.leftPos;
        double ry = mouseY - this.topPos;
        int dir = scrollY > 0.0 ? -1 : (scrollY < 0.0 ? 1 : 0);
        if (dir != 0) {
            if (this.isChannelView()) {
                if (rx >= 0.0 && rx <= this.imageWidth && ry >= 0.0 && ry <= this.imageHeight) {
                    int max = this.maxRowScroll();
                    this.scrollRow = Mth.clamp(this.currentRowStart() + dir, 0, max);
                    return true;
                }
            } else if (this.isInListArea(rx, ry)) {
                int max = this.maxChannelScroll();
                this.channelScroll = Mth.clamp(this.clampedChannelScroll() + dir, 0, max);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /**
     * Dispatches to visible widgets only; mirrors {@code ContainerEventHandler.mouseClicked} focus
     * rules. Target widgets take the same {@link MouseButtonEvent} record and double-click flag.
     */
    private boolean dispatchWidgetClick(MouseButtonEvent event, boolean doubleClick) {
        int button = event.button();
        for (GuiEventListener child : this.children()) {
            if (child.mouseClicked(event, doubleClick)) {
                if (child instanceof EditBox) {
                    this.setFocused(child);
                    if (button == 0) {
                        this.setDragging(true);
                    }
                } else {
                    // Buttons do not keep keyboard focus, so Space/Enter cannot repeat an old action.
                    this.setFocused(null);
                }
                return true;
            }
        }
        return false;
    }

    private boolean isInListArea(double rx, double ry) {
        return rx >= LIST_X && rx < LIST_X + this.listWidth() && ry >= LIST_Y && ry < LIST_Y + this.listH;
    }

    private boolean isInsidePanel(double mouseX, double mouseY) {
        double rx = mouseX - this.leftPos;
        double ry = mouseY - this.topPos;
        return rx >= 0.0 && rx < this.imageWidth && ry >= 0.0 && ry < this.imageHeight;
    }

    private Slot slotAt(double mouseX, double mouseY) {
        for (Slot slot : this.menu.slots) {
            if (!slot.isActive()) {
                continue;
            }
            double sx = this.leftPos + slot.x;
            double sy = this.topPos + slot.y;
            if (mouseX >= sx && mouseX < sx + 16.0 && mouseY >= sy && mouseY < sy + 16.0) {
                return slot;
            }
        }
        return null;
    }

    private boolean isOverAnySlot(double mouseX, double mouseY) {
        return this.slotAt(mouseX, mouseY) != null;
    }

    // Target input hooks take event records: MouseButtonEvent carries the cursor position, button
    // and modifiers; KeyEvent carries key/scancode/modifiers. The hit regions and decision logic
    // below are unchanged from the legacy mouseClicked(double,double,int) / keyPressed(int,int,int)
    // overrides; mouseScrolled keeps its four-double signature on the target GuiEventListener.
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        // Target Screen has no static hasShiftDown(); the click record carries the modifiers that
        // were held for this click (the legacy code read the live GLFW key state at click time).
        boolean shiftDown = event.hasShiftDown();
        double rx = mouseX - this.leftPos;
        double ry = mouseY - this.topPos;
        // The open sort dropdown is modal: choosing an option applies it directly, any other
        // click (including the sort button itself) only closes the dropdown.
        if (this.sortMenuOpen) {
            StorageClientState.SortMode picked = this.sortOptionAt(rx, ry);
            if (button == 0 && picked != null) {
                this.selectSortMode(picked);
            } else {
                this.sortMenuOpen = false;
                this.refreshWidgets();
            }
            return true;
        }
        // 1. Real widgets: overlay inputs while the panel is open, toolbar controls otherwise.
        if (this.dispatchWidgetClick(event, doubleClick)) {
            return true;
        }

        // 2. Open management panel: modal, swallows everything below it.
        if (this.manageOverlay.isOpen()) {
            if (this.getFocused() != null) {
                this.setFocused(null);
            }
            this.manageOverlay.mouseClicked(mouseX, mouseY, button);
            return true;
        }
        // Non-widget click: drop text focus / stale button focus.
        if (this.getFocused() != null) {
            this.setFocused(null);
        }

        // 3. Self-drawn top bar: back and close glyphs.
        if (ry >= TOP_HIT_Y0 && ry <= TOP_HIT_Y1) {
            if (rx >= BACK_X0 && rx <= BACK_X1) {
                this.onBackPressed();
                return true;
            }
            if (this.isUnbindHit(rx, ry)) {
                if (button == 0) {
                    StorageClient.unbindReader();
                }
                return true;
            }
            if (rx >= this.closeX0() && rx <= this.closeX1()) {
                this.onClose();
                return true;
            }
        }

        // 4. List area: storage rows / blank deposit or channel rows.
        if (this.isInListArea(rx, ry)) {
            if (this.isChannelView()) {
                this.handleStorageListClick(rx, ry, button, shiftDown);
            } else {
                this.handleChannelListClick(rx, ry, button);
            }
            return true;
        }

        // 4b. Shift+left-click on a player inventory slot deposits that whole slot stack directly
        // into storage. It never touches the cursor, so intercept before vanilla quick-move.
        if (button == 0 && shiftDown && this.isChannelView() && this.state.isSynced()
                && this.state.currentChannelId != null) {
            Slot hovered = this.slotAt(mouseX, mouseY);
            if (hovered != null) {
                ItemStack stack = hovered.getItem();
                if (!stack.isEmpty()) {
                    StorageClient.quickDeposit(this.state.currentChannelId, hovered.getContainerSlot());
                }
                return true;
            }
        }

        // 5. Player inventory slots and clicks outside the panel use vanilla container behaviour.
        if (this.isOverAnySlot(mouseX, mouseY) || !this.isInsidePanel(mouseX, mouseY)) {
            return super.mouseClicked(event, doubleClick);
        }
        // 6. Decorative panel area: consume so vanilla does not start a quick-craft selection.
        return true;
    }

    private void handleStorageListClick(double rx, double ry, int button, boolean shiftDown) {
        if (!this.state.isSynced() || this.state.currentChannelId == null) {
            return;
        }
        if (button != 0 && button != 1) {
            return;
        }
        UUID channelId = this.state.currentChannelId;
        boolean shiftLeft = button == 0 && shiftDown;
        int index = this.cellIndexAt(rx, ry);
        boolean carrying = !this.menu.getCarried().isEmpty();
        if (shiftLeft) {
            // Shift actions interact with the player inventory directly and ignore the cursor.
            // Shift+left on a stored type moves one full stack straight into the inventory.
            if (index >= 0) {
            StorageClientState.Row row = this.state.view().get(index);
                StorageClient.quickWithdraw(channelId, row.typeId);
            }
            return;
        }
        if (carrying) {
            // Any plain click on the storage grid deposits the whole cursor stack.
            StorageClient.deposit(channelId, false);
            return;
        }
        if (index < 0) {
            return;
        }
            StorageClientState.Row row = this.state.view().get(index);
        if (button == 0) {
            StorageClient.extract(channelId, row.typeId, 1);
        } else {
            // Right-click: half of the stored amount (rounded up), capped at 32 per withdrawal.
            long half = row.count / 2L + row.count % 2L;
            int amount = (int) Math.min(32L, Math.max(1L, half));
            StorageClient.extract(channelId, row.typeId, amount);
        }
    }

    private void handleChannelListClick(double rx, double ry, int button) {
        if (button != 0) {
            return;
        }
        if (this.state.boundMode) {
            // Bound mode has no channel-list navigation; the pending list runs with boundMode cleared.
            return;
        }
        int drawn = (int) ((ry - LIST_Y) / ROW_HEIGHT);
        int index = this.clampedChannelScroll() + drawn;
        if (drawn < 0 || drawn >= VISIBLE_ROWS || index < 0 || index >= this.state.channels.size()) {
            return;
        }
        ChannelSummary summary = this.state.channels.get(index);
        int textRight = LIST_X + this.listWidth() - 10;
        int manageX = textRight - CHANNEL_MANAGE_W;
        int rowY = LIST_Y + drawn * ROW_HEIGHT;
        boolean manageClick = summary.canManage()
                && rx >= manageX && rx < manageX + CHANNEL_MANAGE_W
                && ry >= rowY + 1 && ry < rowY + 1 + CHANNEL_MANAGE_H;
        if (manageClick) {
            this.openListManage(summary);
            return;
        }
        this.setFocused(null);
        this.connectStartedAt = System.currentTimeMillis();
        StorageClient.subscribe(summary.id());
        this.refreshWidgets();
    }

    private void onBackPressed() {
        if (this.manageOverlay.isOpen()) {
            this.closeManageOverlay();
            return;
        }
        if (this.state.boundMode) {
            // Bound readers have no channel-list navigation: leaving the channel closes the screen.
            this.onClose();
            return;
        }
        if (this.isChannelView()) {
            this.backToChannelList();
            return;
        }
        this.onClose();
    }

    /** Leaves the channel view: tells the server to drop the subscription and returns to the list. */
    private void backToChannelList() {
        if (this.state.boundMode) {
            this.onClose();
            return;
        }
        UUID channelId = this.state.currentChannelId;
        if (channelId != null) {
            StorageClient.unsubscribe(channelId);
        }
        this.manageOverlay.reset();
        this.setFocused(null);
        if (this.searchBox != null) {
            this.searchBox.setValue("");
        }
        this.state.resetForChannelList();
        this.scrollRow = 0;
        this.channelScroll = 0;
        this.connectStartedAt = 0L;
        this.lastChannelView = false;
        this.requestChannelListTracked();
        this.refreshWidgets();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        if (this.sortMenuOpen && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.sortMenuOpen = false;
            this.refreshWidgets();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (this.manageOverlay.isOpen()) {
                if (this.isTextInputFocused()) {
                    this.setFocused(null);
                    return true;
                }
                this.closeManageOverlay();
                return true;
            }
            if (this.searchBox != null && this.searchBox.isFocused()) {
                this.searchBox.setValue("");
                this.setFocused(null);
                this.scrollRow = Mth.clamp(this.scrollRow, 0, this.maxRowScroll());
                return true;
            }
            if (this.state.boundMode) {
                this.onClose();
                return true;
            }
            if (this.isChannelView()) {
                this.backToChannelList();
                return true;
            }
            this.onClose();
            return true;
        }
        if (this.manageOverlay.isOpen()) {
            GuiEventListener focused = this.getFocused();
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                if (focused == this.renameBox) {
                    this.manageOverlay.submitRename();
                    return true;
                }
                if (focused == this.whitelistBox) {
                    this.manageOverlay.submitWhitelistAdd();
                    return true;
                }
            }
            if (focused instanceof EditBox box && box.canConsumeInput()) {
                box.keyPressed(event);
                return true;
            }
            // Modal panel: ignore other keys (no inventory key / hotbar shortcuts leak through).
            return true;
        }
        if (this.searchBox != null && this.searchBox.isFocused() && this.searchBox.canConsumeInput()) {
            // While typing in the search box every key belongs to the box; otherwise "e" would close the menu.
            this.searchBox.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    private boolean isTextInputFocused() {
        GuiEventListener focused = this.getFocused();
        return focused instanceof EditBox box && box.canConsumeInput();
    }

    // ------------------------------------------------------------------ closing

    @Override
    public void removed() {
        super.removed();
        // JEI replaces the current Screen while opening a recipe page and restores this instance
        // afterwards. Keep the subscribed channel, bound-reader context and scroll position across
        // that temporary screen switch; a real close resets them in onClose().
        this.manageOverlay.reset();
        this.setFocused(null);
    }

    @Override
    public void onClose() {
        this.resetTerminalSession();
        super.onClose();
    }

    private void resetTerminalSession() {
        this.manageOverlay.reset();
        this.setFocused(null);
        this.state.boundMode = false;
        this.state.boundChannelId = null;
        this.state.boundChannelName = null;
        this.state.resetForChannelList();
        this.scrollRow = 0;
        this.channelScroll = 0;
        this.listLoading = false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
