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
        assertTrue(menu.contains("if(stack.is(Items.ANCIENT_DEBRIS)){if(!this.moveItemStackTo(stack,CATALYST_SLOT,CATALYST_SLOT+1,false))"),
                "Shift-clicking Ancient Debris from the player inventory must route it to the sample slot");
        assertFalse(menu.contains("PRIDE_NETHERITE_CORE"),
                "the unrelated Ancient Memory Core item must not gate the sample slot");
    }

    @Test
    void blockEntityRequiresAncientDebrisAndProxiesUseItsValidation() throws IOException {
        String blockEntity = compact(JAVA.resolve("block/CookerCoreBlockEntity.java"));
        assertTrue(blockEntity.contains("returnthis.items.get(SLOT_CATALYST).is(Items.ANCIENT_DEBRIS);"),
                "the running machine must require Ancient Debris in the sample slot");
        assertTrue(blockEntity.contains("caseSLOT_CATALYST->stack.is(Items.ANCIENT_DEBRIS);"),
                "the block entity's insertion validation must accept Ancient Debris");
        assertFalse(blockEntity.contains("PRIDE_NETHERITE_CORE"),
                "the block entity must not keep accepting the old Ancient Memory Core as sample");

        for (String proxy : new String[]{
                "block/NetherPressureShellBlock.java",
                "block/NetherPressurePortBlock.java"}) {
            String source = compact(JAVA.resolve(proxy));
            assertTrue(source.contains("publicbooleancanPlaceItem(intslot,ItemStackstack){varbe=controller();returnbe!=null&&be.canPlaceItem(slot,stack);}"),
                    proxy + " must delegate insertion validation to the core block entity");
        }
    }

    @Test
    void jeiShowsAncientDebrisSampleInsteadOfTheOldCore() throws IOException {
        String jei = compact(JAVA.resolve("compat/jei/NetherPressureCoreJeiCategory.java"));
        assertTrue(jei.contains("builder.addInputSlot(CATALYST_X,PAD).setStandardSlotBackground().add(newItemStack(Items.ANCIENT_DEBRIS));"),
                "JEI's sample input slot must show Ancient Debris");
        assertTrue(jei.contains("builder.addOutputSlot(OUT_X,PAD).setStandardSlotBackground().add(newItemStack(Items.ANCIENT_DEBRIS));"),
                "JEI's output slot must keep showing Ancient Debris");
        assertFalse(jei.contains("PRIDE_NETHERITE_CORE"),
                "JEI must no longer reference the old Ancient Memory Core for the cooker");
    }
}
