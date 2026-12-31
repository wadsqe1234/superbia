package com.superbia.compat.jei;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
        assertTrue(plugin.contains("if(hovered==null){returnOptional.empty();}"),
                "ordinary player inventory slots must keep vanilla JEI handling");
        assertTrue(plugin.contains(
                "returnfactory.createBuilder(hovered.stack()).buildWithArea(hovered.area());"),
                "JEI must receive the hovered storage item and its absolute screen-space area");
    }

    @Test
    void storageScreenExposesHoveredCellAreaWithoutAddingFakeSlots() throws IOException {
        String screen = compact("src/main/java/com/superbia/client/storage/StorageTerminalScreen.java");
        assertTrue(screen.contains("publicrecordHoveredStorageItem(ItemStackstack,Rect2iarea){}"));
        assertTrue(screen.contains("publicHoveredStorageItemhoveredStorageItem(doublemouseX,doublemouseY)"));
        assertTrue(screen.contains(
                "if(!this.isChannelView()||this.manageOverlay.isOpen()||this.sortMenuOpen){returnnull;}"),
                "storage items must not be exposed while overlays, sorting menu, or channel lists are active");
        assertTrue(screen.contains("intstart=this.currentRowStart();intrelative=index-start*this.gridCols;"),
                "the hovered index must be mapped through the current scroll start and responsive column count");
        assertTrue(screen.contains("intx=this.leftPos+this.gridX+col*SLOT_PITCH;inty=this.topPos+this.gridY+gridRow*SLOT_PITCH;"),
                "the clickable area must use absolute screen coordinates matching mouse events");
        assertTrue(screen.contains("newHoveredStorageItem(row.descriptor.copy(),newRect2i(x,y,16,16))"),
                "the clickable area must match the rendered 16x16 storage item cell");
        assertFalse(screen.contains("mezz.jei"),
                "StorageTerminalScreen must remain free of JEI types so JEI stays an optional dependency");
    }
}
