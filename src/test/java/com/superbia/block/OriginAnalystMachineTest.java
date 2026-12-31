package com.superbia.block;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regression checks for the Origin Analyst's black-hole stack and locked material slot. */
class OriginAnalystMachineTest {
    private static String compact(String path) throws IOException {
        return Files.readString(Path.of(path), StandardCharsets.UTF_8).replaceAll("\\s+", "");
    }

    @Test
    void catalystSlotAllowsAFullStackOfSixtyFourPerMenuAndBlockEntity() throws IOException {
        String be = compact("src/main/java/com/superbia/block/OriginAnalystBlockEntity.java");
        assertTrue(be.contains("caseSLOT_CATALYST->stack.is(ModItems.TINY_BLACKHOLE.get());"));
        assertFalse(be.contains("stack.is(ModItems.TINY_BLACKHOLE.get())&&stack.getCount()<=1"),
                "the block entity must not reject a multi-item black-hole stack");
        assertTrue(be.contains("catalyst.shrink(1);"),
                "each produced core must still consume only one black hole");

        String menu = compact("src/main/java/com/superbia/menu/OriginAnalystMenu.java");
        assertTrue(menu.contains("publicintgetMaxStackSize(){return64;}"),
                "the menu catalyst slot must allow the same 64-item stack");
    }

    @Test
    void menuMaterialSlotAlsoHonoursTheLockedRecipe() throws IOException {
        String menu = compact("src/main/java/com/superbia/menu/OriginAnalystMenu.java");
        assertTrue(menu.contains(
                        "intidx=OriginAnalystBlockEntity.indexOfMaterial(stack.getItem());intactive=getRecipeIndex();returnidx>=0&&(active<0||active==idx);"),
                "the menu must not let a player switch materials while progress is locked to one core");
        assertTrue(menu.contains(
                        "if(!this.moveItemStackTo(stack,OriginAnalystBlockEntity.SLOT_CATALYST,OriginAnalystBlockEntity.SLOT_CATALYST+1,false)&&!this.moveItemStackTo(stack,OriginAnalystBlockEntity.SLOT_INPUT,"),
                "shift-click must still try the black-hole slot before the material slot");
    }

    @Test
    void darkMatterLabRetriesProductionWhenProgressIsAlreadyFull() throws IOException {
        String lab = compact("src/main/java/com/superbia/block/DarkMatterLabBlockEntity.java");
        assertTrue(lab.contains(
                        "if(progress>=target){if(tryProduce()){progress=0;setChanged();}return;}"),
                "Dark Matter Lab must retry production on later ticks when the output slot was full");
    }
}
