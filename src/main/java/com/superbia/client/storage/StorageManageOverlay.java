package com.superbia.client.storage;

import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.core.StorageLimits;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.WhitelistEntry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.UUID;

/**
 * Owner management sub-panel of {@link StorageTerminalScreen}: rename, access mode, whitelist and
 * delete-with-confirmation. The panel is self-drawn on top of the parent screen after its normal
 * render pass; its two text inputs are children of the parent screen (registered as non-rendered
 * widgets) and are drawn here above the panel art. The server re-checks ownership for every
 * management payload.
 *
 * <p>Target-26 adaptation: the panel is extracted through {@code GuiGraphicsExtractor}. The parent
 * screen calls {@link #render(GuiGraphicsExtractor, int, int, float)} from its own
 * {@code extractRenderState} hook on a fresh top stratum, after the target base class has
 * extracted the background, widgets, labels, items, carried item and tooltip. The two bound
 * {@link EditBox}es are extracted here through {@code extractRenderState}. Every coordinate,
 * colour, the rename/whitelist submission rules, the five-second delete confirmation window, the
 * whitelist scrolling/hover/removal and the notice/feedback strings are kept from the legacy panel.</p>
 */
public final class StorageManageOverlay {
    /** Delete confirmation window in milliseconds. */
    public static final long DELETE_CONFIRM_WINDOW_MS = 5000L;

    // Panel geometry relative to the parent screen origin (360 x 236 logical size).
    public static final int PANEL_X = 6;
    public static final int PANEL_Y = 2;
    public static final int PANEL_W = 348;
    public static final int PANEL_H = 217;
    private static final int TITLE_Y = 8;
    private static final int CLOSE_X = PANEL_X + PANEL_W - 24;
    private static final int CLOSE_Y = PANEL_Y + 2;
    private static final int CLOSE_W = 22;
    private static final int CLOSE_H = 20;

    private static final int RENAME_LABEL_X = 16;
    private static final int RENAME_LABEL_Y = 30;
    public static final int RENAME_INPUT_X = 62;
    public static final int RENAME_Y = 26;
    public static final int RENAME_INPUT_W = 182;
    public static final int INPUT_H = 18;
    private static final int RENAME_CONFIRM_X = 248;
    private static final int RENAME_CONFIRM_W = 58;

    private static final int MODE_X = 16;
    private static final int MODE_Y = 50;
    private static final int MODE_W = 150;
    private static final int MODE_H = 18;

    private static final int WH_LABEL_X = 16;
    private static final int WH_LABEL_Y = 76;
    private static final int NOTICE_X = 16;
    private static final int NOTICE_Y = 88;
    private static final int NOTICE_W = 326;
    private static final int NOTICE_LINE_H = 10;
    private static final int WH_LIST_TOP = 88;
    private static final int WH_LIST_BOTTOM = 172;
    private static final int WH_LIST_X = 16;
    private static final int WH_ROW_H = 12;
    private static final int WH_REMOVE_X = 298;
    private static final int WH_REMOVE_W = 46;
    private static final int WH_TEXT_RIGHT = 292;
    public static final int WH_INPUT_X = 16;
    public static final int WH_INPUT_Y = 176;
    public static final int WH_INPUT_W = 220;
    /** Confirm / add / cancel share the same left X and width so they align vertically. */
    private static final int WH_ADD_X = RENAME_CONFIRM_X;
    private static final int WH_ADD_Y = WH_INPUT_Y;
    private static final int WH_ADD_W = 58;

    private static final int DELETE_X = 16;
    private static final int DELETE_Y = 197;
    private static final int DELETE_W = 200;
    private static final int DELETE_H = 18;
    private static final int CANCEL_X = RENAME_CONFIRM_X;
    private static final int CANCEL_Y = 197;
    private static final int CANCEL_W = RENAME_CONFIRM_W;
    private static final int CANCEL_H = 18;

    private static final int BG = 0xFF3F4E6C;
    private static final int TOP_BG = 0xFF62749A;
    private static final int BORDER = 0xFFB6C6E4;
    private static final int TEXT = 0xFFF2F6FF;
    private static final int DIM = 0xFFB4C4DE;
    private static final int ACCENT = 0xFF9AD4FF;
    private static final int WARN = 0xFFFFA0A0;
    private static final int WARN_SOFT = 0xFFE0B070;
    private static final int BTN_BG = 0xFF4E6086;
    private static final int BTN_HOVER = 0xFF6C82AC;
    private static final int BTN_BORDER = 0xFF788DB4;
    private static final int DANGER_BG = 0xFF5A2226;
    private static final int DANGER_HOVER = 0xFF7A2E33;
    private static final int DANGER_BORDER = 0xFFB05050;
    private static final int GOLD = 0xFFFFE08A;

    private final StorageTerminalScreen screen;
    private final StorageClientState state;
    private boolean open;
    private boolean deleteArmed;
    private long deleteArmedUntil;
    private int whitelistScroll;
    private EditBox renameInput;
    private EditBox whitelistInput;

    public StorageManageOverlay(StorageTerminalScreen screen, StorageClientState state) {
        this.screen = screen;
        this.state = state;
    }

    public StorageTerminalScreen screen() {
        return this.screen;
    }

    public StorageClientState state() {
        return this.state;
    }

    /** Called by the parent screen whenever its widgets are (re)created. */
    public void bindInputs(EditBox renameInput, EditBox whitelistInput) {
        this.renameInput = renameInput;
        this.whitelistInput = whitelistInput;
    }

    public EditBox renameInput() {
        return this.renameInput;
    }

    public EditBox whitelistInput() {
        return this.whitelistInput;
    }

    public boolean isOpen() {
        return this.open;
    }

    public void setOpen(boolean open) {
        this.open = open;
        if (!open) {
            disarmDelete();
            this.state.endListManage();
        }
    }

    public void toggle() {
        setOpen(!this.open);
    }

    /** Closes the panel, cancels a pending delete confirmation and rewinds the whitelist scroll. */
    public void reset() {
        this.open = false;
        disarmDelete();
        this.whitelistScroll = 0;
        this.state.endListManage();
    }

    public boolean isDeleteArmed() {
        return this.deleteArmed && System.currentTimeMillis() < this.deleteArmedUntil;
    }

    public void armDelete() {
        this.deleteArmed = true;
        this.deleteArmedUntil = System.currentTimeMillis() + DELETE_CONFIRM_WINDOW_MS;
    }

    public void disarmDelete() {
        this.deleteArmed = false;
        this.deleteArmedUntil = 0L;
    }

    public void tick() {
        if (this.deleteArmed && System.currentTimeMillis() >= this.deleteArmedUntil) {
            disarmDelete();
        }
    }

    // ------------------------------------------------------------------ layout helpers

    private Font font() {
        return this.screen.font();
    }

    /** Header of the channel currently being managed (subscribed channel or list-opened target). */
    private StorageHeaderPayload activeHeader() {
        return this.state.listManageChannelId != null ? this.state.listManageHeader : this.state.header;
    }

    private UUID activeChannelId() {
        return this.state.listManageChannelId != null ? this.state.listManageChannelId : this.state.currentChannelId;
    }

    private List<WhitelistEntry> activeWhitelist() {
        return this.state.listManageChannelId != null ? this.state.listManageWhitelist : this.state.whitelist;
    }

    private boolean isPublic(StorageHeaderPayload header) {
        return header != null && header.publicAccess();
    }

    private List<FormattedCharSequence> noticeLines() {
        StorageHeaderPayload header = this.activeHeader();
        if (!this.isOpen() || !this.isPublic(header)) {
            return List.of();
        }
        return this.font().split(Component.translatable("gui.superbia.storage.manage.whitelist.inactive"), NOTICE_W);
    }

    private int listTop() {
        List<FormattedCharSequence> notice = this.noticeLines();
        if (notice.isEmpty()) {
            return WH_LIST_TOP;
        }
        return NOTICE_Y + notice.size() * NOTICE_LINE_H + 2;
    }

    private int visibleWhitelistRows() {
        return Math.max(0, (WH_LIST_BOTTOM - this.listTop()) / WH_ROW_H);
    }

    private int maxWhitelistScroll() {
        return Math.max(0, this.activeWhitelist().size() - this.visibleWhitelistRows());
    }

    private int clampedWhitelistScroll() {
        return Mth.clamp(this.whitelistScroll, 0, this.maxWhitelistScroll());
    }

    private boolean isLookupPending() {
        return this.state.hasActiveFeedback()
                && StorageFeedback.fromOrdinal(this.state.feedbackCode) == StorageFeedback.LOOKUP_PENDING;
    }

    private static String displayName(WhitelistEntry entry) {
        String name = entry.name();
        if (name == null || name.isBlank()) {
            return entry.id().toString().substring(0, 8);
        }
        // Unknown names fall back to the raw UUID on the server; show a short prefix instead.
        if (name.length() >= 32 && name.indexOf('-') >= 0) {
            return name.substring(0, 8);
        }
        return name;
    }

    private static boolean inRect(double x, double y, int rx, int ry, int rw, int rh) {
        return x >= rx && x < rx + rw && y >= ry && y < ry + rh;
    }

    // ------------------------------------------------------------------ actions

    /** Sends the rename request after a local trim / length pre-check. */
    public void submitRename() {
        StorageHeaderPayload header = this.activeHeader();
        UUID channelId = this.activeChannelId();
        if (!this.open || header == null || channelId == null || !header.canManage() || this.renameInput == null) {
            return;
        }
        String raw = this.renameInput.getValue();
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > StorageLimits.MAX_NAME_CHARS) {
            this.state.applyFeedback(StorageFeedback.NAME_INVALID.ordinal());
            return;
        }
        StorageClient.renameChannel(channelId, name);
    }

    /** Sends the whitelist-add request and clears the input. */
    public void submitWhitelistAdd() {
        StorageHeaderPayload header = this.activeHeader();
        UUID channelId = this.activeChannelId();
        if (!this.open || header == null || channelId == null || !header.canManage() || this.whitelistInput == null) {
            return;
        }
        String raw = this.whitelistInput.getValue();
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > StorageLimits.MAX_NAME_CHARS) {
            this.state.applyFeedback(StorageFeedback.PLAYER_NOT_FOUND.ordinal());
            return;
        }
        StorageClient.whitelistAdd(channelId, name);
        this.whitelistInput.setValue("");
    }

    private void onDeleteClicked(UUID channelId) {
        if (this.isDeleteArmed()) {
            this.disarmDelete();
            StorageClient.deleteChannel(channelId);
            this.screen.closeManageOverlay();
        } else {
            this.armDelete();
        }
    }

    // ------------------------------------------------------------------ input

    /** Mouse wheel scrolls the whitelist; the modal panel consumes the event either way. */
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (!this.open) {
            return false;
        }
        int maxScroll = this.maxWhitelistScroll();
        if (maxScroll > 0) {
            int dir = scrollY > 0.0 ? -1 : (scrollY < 0.0 ? 1 : 0);
            this.whitelistScroll = Mth.clamp(this.clampedWhitelistScroll() + dir, 0, maxScroll);
        }
        return true;
    }

    /** Handles a click inside the open panel. The panel is modal: every click is consumed. */
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!this.open) {
            return false;
        }
        StorageHeaderPayload header = this.activeHeader();
        UUID channelId = this.activeChannelId();
        if (header == null || channelId == null || !header.canManage()) {
            return true;
        }
        if (button != 0) {
            return true;
        }
        double rx = mouseX - this.screen.getLeftPos();
        double ry = mouseY - this.screen.getTopPos();
        if (inRect(rx, ry, CLOSE_X, CLOSE_Y, CLOSE_W, CLOSE_H)
                || inRect(rx, ry, CANCEL_X, CANCEL_Y, CANCEL_W, CANCEL_H)) {
            this.screen.closeManageOverlay();
            return true;
        }
        if (inRect(rx, ry, RENAME_CONFIRM_X, RENAME_Y, RENAME_CONFIRM_W, INPUT_H)) {
            this.submitRename();
            return true;
        }
        if (inRect(rx, ry, MODE_X, MODE_Y, MODE_W, MODE_H)) {
            StorageClient.setAccessMode(channelId, !header.publicAccess());
            return true;
        }
        int listTop = this.listTop();
        int visible = this.visibleWhitelistRows();
        int scroll = this.clampedWhitelistScroll();
        List<WhitelistEntry> activeWhitelist = this.activeWhitelist();
        for (int row = 0; row < visible; row++) {
            int index = scroll + row;
            if (index >= activeWhitelist.size()) {
                break;
            }
            int y = listTop + row * WH_ROW_H;
            if (inRect(rx, ry, WH_REMOVE_X, y + 1, WH_REMOVE_W, WH_ROW_H - 2)) {
                WhitelistEntry entry = activeWhitelist.get(index);
                StorageClient.whitelistRemove(channelId, entry.id());
                return true;
            }
        }
        if (inRect(rx, ry, WH_ADD_X, WH_ADD_Y, WH_ADD_W, INPUT_H)) {
            this.submitWhitelistAdd();
            return true;
        }
        if (inRect(rx, ry, DELETE_X, DELETE_Y, DELETE_W, DELETE_H)) {
            this.onDeleteClicked(channelId);
            return true;
        }
        return true;
    }

    // ------------------------------------------------------------------ drawing

    /**
     * Target extraction entry replacing the legacy immediate-mode {@code render(GuiGraphics, ...)}.
     * Draws the panel above the parent screen and extracts the two bound text inputs on top. The
     * parent screen invokes this from {@code extractRenderState} after {@code super} on a fresh
     * stratum (the extraction-GUI equivalent of the legacy z +500 pose translation), so the opaque
     * panel covers the grid, the player inventory and their extracted items.
     */
    public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!this.open) {
            return;
        }
        StorageHeaderPayload header = this.activeHeader();
        UUID activeChannelId = this.activeChannelId();
        List<WhitelistEntry> activeWhitelist = this.activeWhitelist();
        if (header == null || activeChannelId == null) {
            return;
        }
        Font font = this.font();
        int left = this.screen.getLeftPos();
        int top = this.screen.getTopPos();
        double rx = mouseX - left;
        double ry = mouseY - top;

        // Panel body and title strip. On a taller responsive terminal the background extends to
        // cover the whole panel while the controls keep their fixed top-anchored layout.
        int panelH = Math.max(PANEL_H, this.screen.panelHeightValue() - PANEL_Y - 17);
        com.superbia.client.AstralUi.paintPanel(graphics, left + PANEL_X, top + PANEL_Y, PANEL_W, panelH);
        graphics.fill(left + PANEL_X + 1, top + PANEL_Y + 1, left + PANEL_X + PANEL_W - 1, top + PANEL_Y + 19, TOP_BG);
        graphics.outline(left + PANEL_X, top + PANEL_Y, PANEL_W, panelH, BORDER);

        graphics.text(font, Component.translatable("gui.superbia.storage.manage.title"),
                left + PANEL_X + 10, top + TITLE_Y, TEXT, false);
        boolean closeHover = inRect(rx, ry, CLOSE_X, CLOSE_Y, CLOSE_W, CLOSE_H);
        graphics.text(font, "\u2715", left + CLOSE_X + 6, top + TITLE_Y, closeHover ? WARN : 0xFFB46A6A, false);

        // Rename row: label, input (drawn at the end), confirm.
        graphics.text(font, Component.translatable("gui.superbia.storage.manage.rename"),
                left + RENAME_LABEL_X, top + RENAME_LABEL_Y, DIM, false);
        this.drawButton(graphics, left + RENAME_CONFIRM_X, top + RENAME_Y, RENAME_CONFIRM_W, INPUT_H,
                Component.translatable("gui.superbia.storage.manage.confirm").getString(),
                inRect(rx, ry, RENAME_CONFIRM_X, RENAME_Y, RENAME_CONFIRM_W, INPUT_H), false);

        // Access mode toggle: shows the current mode reported by the server header.
        String modeName = Component.translatable(header.publicAccess()
                ? "gui.superbia.storage.channel.mode.public"
                : "gui.superbia.storage.channel.mode.private").getString();
        String modeLabel = Component.translatable("gui.superbia.storage.manage.mode").getString() + ": " + modeName;
        this.drawButton(graphics, left + MODE_X, top + MODE_Y, MODE_W, MODE_H, modeLabel,
                inRect(rx, ry, MODE_X, MODE_Y, MODE_W, MODE_H), false);

        // Whitelist header.
        String wlTitle = Component.translatable("gui.superbia.storage.manage.whitelist").getString()
                + " (" + activeWhitelist.size() + ")";
        graphics.text(font, wlTitle, left + WH_LABEL_X, top + WH_LABEL_Y, TEXT, false);
        if (this.isLookupPending()) {
            String pending = Component.translatable("gui.superbia.storage.manage.whitelist.pending").getString();
            int px = Math.max(WH_LABEL_X + font.width(wlTitle) + 8, PANEL_X + PANEL_W - 10 - font.width(pending));
            graphics.text(font, pending, left + px, top + WH_LABEL_Y, ACCENT, false);
        }

        // Public-mode notice (wraps when needed and shrinks the list area).
        List<FormattedCharSequence> notice = this.noticeLines();
        for (int i = 0; i < notice.size(); i++) {
            graphics.text(font, notice.get(i), left + NOTICE_X, top + NOTICE_Y + i * NOTICE_LINE_H, WARN_SOFT, false);
        }

        // Whitelist rows.
        int listTop = this.listTop();
        int visible = this.visibleWhitelistRows();
        int scroll = this.clampedWhitelistScroll();
        if (activeWhitelist.isEmpty()) {
            graphics.text(font, Component.translatable("gui.superbia.storage.manage.whitelist.empty"),
                    left + WH_LIST_X, top + listTop + 4, DIM, false);
        } else {
            boolean inactive = header.publicAccess();
            for (int row = 0; row < visible; row++) {
                int index = scroll + row;
                if (index >= activeWhitelist.size()) {
                    break;
                }
                WhitelistEntry entry = activeWhitelist.get(index);
                int y = listTop + row * WH_ROW_H;
                if ((row & 1) == 0) {
                    graphics.fill(left + WH_LIST_X - 2, top + y, left + WH_TEXT_RIGHT, top + y + WH_ROW_H - 1, 0xFF1F242E);
                }
                String display = displayName(entry);
                boolean clipped = font.width(display) > WH_REMOVE_X - 6 - WH_LIST_X;
                if (clipped) {
                    display = font.plainSubstrByWidth(display, WH_REMOVE_X - 6 - WH_LIST_X - font.width("\u2026")) + "\u2026";
                }
                graphics.text(font, display, left + WH_LIST_X, top + y + 2, inactive ? DIM : TEXT, false);
                boolean removeHover = inRect(rx, ry, WH_REMOVE_X, y + 1, WH_REMOVE_W, WH_ROW_H - 2);
                this.drawMiniButton(graphics, left + WH_REMOVE_X, top + y + 1, WH_REMOVE_W, WH_ROW_H - 2,
                        Component.translatable("gui.superbia.storage.manage.whitelist.remove").getString(), removeHover);
            }
            int maxScroll = this.maxWhitelistScroll();
            if (maxScroll > 0 && visible > 0) {
                int trackX = left + PANEL_X + PANEL_W - 7;
                int trackTop = top + listTop;
                int trackBottom = top + WH_LIST_BOTTOM;
                graphics.fill(trackX, trackTop, trackX + 3, trackBottom, 0xFF263248);
                int trackH = trackBottom - trackTop;
                int thumbH = Math.max(10, trackH * visible / activeWhitelist.size());
                int thumbY = trackTop + (trackH - thumbH) * scroll / maxScroll;
                graphics.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFFC6D4EA);
            }
        }

        // Add player row and bottom action row.
        this.drawButton(graphics, left + WH_ADD_X, top + WH_ADD_Y, WH_ADD_W, INPUT_H,
                Component.translatable("gui.superbia.storage.manage.whitelist.add").getString(),
                inRect(rx, ry, WH_ADD_X, WH_ADD_Y, WH_ADD_W, INPUT_H), false);
        boolean armed = this.isDeleteArmed();
        String deleteLabel = Component.translatable(armed
                ? "gui.superbia.storage.manage.delete.confirm"
                : "gui.superbia.storage.manage.delete").getString();
        this.drawButton(graphics, left + DELETE_X, top + DELETE_Y, DELETE_W, DELETE_H, deleteLabel,
                inRect(rx, ry, DELETE_X, DELETE_Y, DELETE_W, DELETE_H), true);
        this.drawButton(graphics, left + CANCEL_X, top + CANCEL_Y, CANCEL_W, CANCEL_H,
                Component.translatable("gui.superbia.storage.manage.cancel").getString(),
                inRect(rx, ry, CANCEL_X, CANCEL_Y, CANCEL_W, CANCEL_H), false);

        // Text inputs last: they are children of the parent screen but drawn by this panel.
        if (this.renameInput != null) {
            // Target EditBox is a Renderable: extractRenderState is the public entry that checks
            // visibility and then calls EditBox.extractWidgetRenderState.
            this.renameInput.extractRenderState(graphics, mouseX, mouseY, partialTick);
        }
        if (this.whitelistInput != null) {
            this.whitelistInput.extractRenderState(graphics, mouseX, mouseY, partialTick);
        }
    }

    private void drawButton(GuiGraphicsExtractor graphics, int x, int y, int w, int h, String label, boolean hovered, boolean danger) {
        int fill = danger ? (hovered ? DANGER_HOVER : DANGER_BG) : (hovered ? BTN_HOVER : BTN_BG);
        int border = danger ? (hovered ? WARN : DANGER_BORDER) : (hovered ? BORDER : BTN_BORDER);
        int textColor = danger ? 0xFFFFDDDD : (hovered ? 0xFFFFFFFF : GOLD);
        com.superbia.client.AstralUi.paintButton(graphics, x, y, w, h, danger ? (hovered ? 3 : 2) : (hovered ? 1 : 0));
        Font font = this.font();
        String shown = label;
        if (font.width(shown) > w - 4) {
            shown = font.plainSubstrByWidth(shown, Math.max(0, w - 6 - font.width("\u2026"))) + "\u2026";
        }
        graphics.text(font, shown, x + (w - font.width(shown)) / 2, y + (h - 8) / 2, textColor, false);
    }

    private void drawMiniButton(GuiGraphicsExtractor graphics, int x, int y, int w, int h, String label, boolean hovered) {
        com.superbia.client.AstralUi.paintButton(graphics, x, y, w, h, hovered ? 3 : 2);
        Font font = this.font();
        String shown = label;
        if (font.width(shown) > w - 4) {
            shown = font.plainSubstrByWidth(shown, Math.max(0, w - 6 - font.width("\u2026"))) + "\u2026";
        }
        graphics.text(font, shown, x + (w - font.width(shown)) / 2, y + (h - 8) / 2, hovered ? 0xFFFFFFFF : TEXT, false);
    }
}
