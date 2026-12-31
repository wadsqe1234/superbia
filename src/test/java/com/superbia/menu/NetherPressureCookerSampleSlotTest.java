package com.superbia.menu;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regression checks for the Nether Pressure Cooker's Ancient Debris sample slot. */
class NetherPressureCookerSampleSlotTest {
    private static final Path JAVA = Path.of("src/main/java/com/superbia");

    private static String compact(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8).replaceAll("\\s+", "");
    }

    @Test
    void menuSampleSlotAndQuickMoveAcceptAncientDebris() throws IOException {
        String menu = compact(JAVA.resolve("menu/NetherPressureCoreMenu.java"));
        assertTrue(menu.contains("returnstack.is(Items.ANCIENT_DEBRIS);"),
                "direct placement into the sample slot must accept Ancient Debris");
        assertTrue(menu.contains(
                        "if(stack.is(Items.ANCIENT_DEBRIS)){if(!this.moveItemStackTo(stack,CATALYST_SLOT,CATALYST_SLOT+1,false))"),
                "Shift-clicking Ancient Debris from the player inventory must route it to the sample slot");
        assertFalse(menu.contains("PRIDE_NETHERITE_CORE"),
                "the unrelated Ancient Memory Core item must not gate the sample slot");
    }

    @Test
    void blockEntityStillTreatsOnlyAncientDebrisAsTheSample() throws IOException {
        String blockEntity = compact(JAVA.resolve("block/NetherPressureCoreBlockEntity.java"));
        assertTrue(blockEntity.contains(
                "items.get(SLOT_CATALYST).is(net.minecraft.world.item.Items.ANCIENT_DEBRIS)"),
                "the running machine must require Ancient Debris in the sample slot");
        assertTrue(blockEntity.contains(
                        "caseSLOT_CATALYST->stack.is(net.minecraft.world.item.Items.ANCIENT_DEBRIS);"),
                "the block entity's insertion validation must accept Ancient Debris");
    }
}
