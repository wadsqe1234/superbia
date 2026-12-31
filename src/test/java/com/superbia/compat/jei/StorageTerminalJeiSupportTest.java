package com.superbia.compat.jei;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Checks that JEI receives clickable storage-grid items even though they are not menu slots. */
class StorageTerminalJeiSupportTest {
    private static String compact(String path) throws IOException {
        String source = Files.readString(Path.of(path), StandardCharsets.UTF_8);
        source = source.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\\r\\n]*", "");
        return source.replaceAll("\\s+", "");
    }

    @Test
    void jeiRegistersStorageTerminalClickableIngredientHandler() throws IOException {
        String plugin = compact("src/main/java/com/superbia/compat/jei/SuperbiaJeiPlugin.java");
        assertTrue(plugin.contains("publicvoidregisterGuiHandlers(IGuiHandlerRegistrationregistration)"));
        assertTrue(plugin.contains(
                "registration.addGuiContainerHandler(StorageTerminalScreen.class,newIGuiContainerHandler<StorageTerminalScreen>()"));
        assertTrue(plugin.contains(
                "StorageTerminalScreen.HoveredStorageItemhovered=screen.hoveredStorageItem(mouseX,mouseY);"));
        assertTrue(plugin.contains(
                "returnfactory.createBuilder(hovered.stack()).buildWithArea(hovered.area());"),
                "JEI must receive the hovered storage item and its screen-space area");
    }

    @Test
    void storageScreenExposesHoveredCellAreaWithoutAddingFakeSlots() throws IOException {
        String screen = compact("src/main/java/com/superbia/client/storage/StorageTerminalScreen.java");
        assertTrue(screen.contains("publicrecordHoveredStorageItem(ItemStackstack,Rect2iarea){}"));
        assertTrue(screen.contains("publicHoveredStorageItemhoveredStorageItem(doublemouseX,doublemouseY)"));
        assertTrue(screen.contains(
                "if(!this.isChannelView()||this.manageOverlay.isOpen()||this.sortMenuOpen){returnnull;}"),
                "storage items must not be exposed while overlays, sorting menu, or channel lists are active");
        assertTrue(screen.contains("newHoveredStorageItem(row.descriptor.copy(),newRect2i(x,y,16,16))"),
                "the clickable area must match the rendered 16x16 storage item cell");
    }

    @Test
    void temporaryScreenRemovalKeepsTheStorageChannelButRealCloseResetsIt() throws IOException {
        String screen = compact("src/main/java/com/superbia/client/storage/StorageTerminalScreen.java");
        int removedStart = screen.indexOf("publicvoidremoved(){");
        int removedEnd = screen.indexOf("publicvoidonClose(){", removedStart);
        assertTrue(removedStart >= 0 && removedEnd > removedStart);
        String removedBody = screen.substring(removedStart, removedEnd);
        assertTrue(removedBody.contains("super.removed();"));
        assertFalse(removedBody.contains("resetForChannelList"),
                "removed() also runs when JEI replaces the screen; it must keep the channel view");
        assertFalse(removedBody.contains("boundMode=false"));
        assertFalse(removedBody.contains("scrollRow=0"));

        assertTrue(screen.contains("publicvoidonClose(){this.resetTerminalSession();super.onClose();}"),
                "only an explicit close may clear the terminal session");
        int sessionStart = screen.indexOf("privatevoidresetTerminalSession(){");
        int sessionEnd = screen.indexOf("@OverridepublicbooleanisPauseScreen", sessionStart);
        assertTrue(sessionStart >= 0 && sessionEnd > sessionStart);
        String sessionBody = screen.substring(sessionStart, sessionEnd);
        assertTrue(sessionBody.contains("this.state.resetForChannelList();"));
        assertTrue(sessionBody.contains("this.scrollRow=0;"));
        assertTrue(sessionBody.contains("this.state.boundMode=false;"));
    }
}
