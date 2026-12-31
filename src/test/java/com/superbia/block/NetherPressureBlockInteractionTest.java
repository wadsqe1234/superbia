package com.superbia.block;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regression checks for opening the pressure cooker through its formed shell/port proxies. */
class NetherPressureBlockInteractionTest {
    private static String compact(String path) throws IOException {
        String source = Files.readString(Path.of(path), StandardCharsets.UTF_8);
        source = source.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\\r\\n]*", "");
        return source.replaceAll("\\s+", "");
    }

    @Test
    void shellAndPortConsumeTheClientClickBeforeOpeningTheMenu() throws IOException {
        for (String file : new String[]{
                "NetherPressureShellBlock.java",
                "NetherPressurePortBlock.java"}) {
            String src = compact("src/main/java/com/superbia/block/" + file);
            assertTrue(src.contains("if(level.isClientSide()){returnInteractionResult.SUCCESS;}"),
                    file + " must predict success on the client so the held item is not used");
            assertTrue(src.contains("player.openMenu(controller);returnInteractionResult.CONSUME;"),
                    file + " must still open the controller menu and consume the server click");
            assertTrue(src.contains("returnInteractionResult.PASS;"),
                    file + " must still pass when no formed controller is found");
        }
    }

    @Test
    void otherMachineBlocksAlreadyConsumeGuiClicksOnBothSides() throws IOException {
        for (String file : new String[]{
                "NetherPressureCoreBlock.java",
                "DarkMatterLabBlock.java",
                "OriginAnalystBlock.java",
                "PrideCompressorBlock.java",
                "PrideCraftingTableBlock.java",
                "ArtificialBlackholeDriveArrayBlock.java",
                "BlackholeInterfaceBlock.java",
                "BlackholeReaderBlock.java"}) {
            String src = compact("src/main/java/com/superbia/block/" + file);
            assertTrue(src.contains("InteractionResult.sidedSuccess(level.isClientSide)")
                            || src.contains("level.isClientSide()?InteractionResult.SUCCESS:InteractionResult.CONSUME"),
                    file + " must consume GUI-open clicks on both sides");
        }
    }
}
