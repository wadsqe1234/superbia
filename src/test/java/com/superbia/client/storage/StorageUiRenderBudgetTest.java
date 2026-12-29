package com.superbia.client.storage;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression checks for the storage terminal frame-time fix:
 * per-pixel fill loops are gone (baked well textures + fillGradient panels/buttons), the per-frame
 * total-count scan is cached, and the channel header no longer joins its fields with middle dots.
 */
class StorageUiRenderBudgetTest {
    private static final Path SRC = Path.of("src/main/java/com/superbia");
    private static final Path RES = Path.of("src/main/resources");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String code(String relative) throws IOException {
        return read(SRC.resolve(relative))
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("//[^\\r\\n]*", "")
                .replaceAll("\\s+", "");
    }

    @Test
    void slotWellsAreSingleBakedTextureBlitsInsteadOfTwentyOneFills() throws IOException {
        String astral = code("client/AstralUi.java");
        assertTrue(astral.contains("g.blit(hovered?WELL_HOVERED:WELL,x,y,0,0,18,18,18,18)"),
                "drawWell must be a single blit of the baked 18x18 well texture");
        assertFalse(astral.contains("for(intr=1;r<=16"),
                "the 16-row per-pixel fill loop in drawWell must stay gone");
        assertTrue(astral.contains("g.fillGradient(left,top,left+w,top+half,0xFF516286,0xFF465779)")
                        && astral.contains("g.fillGradient(left,top+half,left+w,top+h,0xFF465779,0xFF323F5E)"),
                "paintPanel must use two fillGradient bands instead of one fill per pixel row");
        assertFalse(astral.contains("for(intyy=0;yy<h"),
                "the per-pixel panel fill loop must stay gone");

        for (String name : new String[]{"storage_well.png", "storage_well_hovered.png"}) {
            BufferedImage image = ImageIO.read(RES.resolve("assets/superbia/textures/gui/" + name).toFile());
            assertEquals(18, image.getWidth(), name + " width");
            assertEquals(18, image.getHeight(), name + " height");
            assertTrue((image.getRGB(0, 0) >>> 24) == 0xFF, name + " must be fully opaque");
        }
        BufferedImage normal = ImageIO.read(RES.resolve("assets/superbia/textures/gui/storage_well.png").toFile());
        BufferedImage hovered = ImageIO.read(RES.resolve("assets/superbia/textures/gui/storage_well_hovered.png").toFile());
        assertEquals(0xFF24314A, normal.getRGB(0, 0), "normal well base colour");
        assertEquals(0xFFE6F0FF, hovered.getRGB(0, 0), "hovered well base colour");
        assertEquals(0xFF4C5E82, normal.getRGB(1, 1), "normal well top-left inner edge");
        assertEquals(0xFFD8E2F4, normal.getRGB(2, 16), "normal well bottom highlight");
    }

    @Test
    void buttonsUseFillGradientAndTotalCountIsCached() throws IOException {
        String button = code("client/SuperbiaButton.java");
        assertTrue(button.contains("graphics.fillGradient(ix0,iy0,ix1,split,top,mid)")
                        && button.contains("graphics.fillGradient(ix0,split,ix1,iy1,mid,bot)"),
                "SuperbiaButton must use two gradient bands instead of one fill per pixel row");
        assertFalse(button.contains("for(intyy=iy0;yy<iy1"),
                "the per-pixel button gradient loop must stay gone");
        assertFalse(button.contains("rgbMid"),
                "the per-row button gradient must not leave its unused middle RGB local behind");

        String state = code("client/storage/StorageClientState.java");
        assertTrue(state.contains("privatelongcachedTotalCount;")
                        && state.contains("privatebooleantotalCountDirty=true;"),
                "StorageClientState must cache the total count");
        assertTrue(state.contains("if(this.totalCountDirty){longtotal=0L;for(Rowrow:this.rows.values()){total+=row.count;}"),
                "derivedTotalCount must only rescan rows when the cache is dirty");
        assertTrue(state.contains("this.totalCountDirty=true;"),
                "snapshot chunks and deltas must invalidate the cached total");
    }

    @Test
    void channelHeaderDropsMiddleDotSeparatorsInCodeAndBothLanguages() throws IOException {
        String screen = read(SRC.resolve("client/storage/StorageTerminalScreen.java"));
        assertFalse(screen.contains("\\u00b7") || screen.contains("\u00b7"),
                "the channel header must no longer insert middle-dot separators");
        assertTrue(screen.contains("owner + \"  \" + mode + \"  \" + stats"),
                "header fields must be joined with plain spaces");

        String zh = read(RES.resolve("assets/superbia/lang/zh_cn.json"));
        String en = read(RES.resolve("assets/superbia/lang/en_us.json"));
        assertTrue(zh.contains("\"gui.superbia.storage.channel.stats\": \"已安装 %s/10  类型 %s/%s  总量 %s\""),
                "zh stats line must use spaces instead of middle dots");
        assertTrue(en.contains("\"gui.superbia.storage.channel.stats\": \"Drives %s/10  Types %s/%s  Total %s\""),
                "en stats line must use spaces instead of middle dots");
        for (String line : zh.split("\\R")) {
            if (line.contains("gui.superbia.storage.channel.stats")) {
                assertFalse(line.contains("\u00b7"), "zh stats line still has a middle dot");
            }
        }
        for (String line : en.split("\\R")) {
            if (line.contains("gui.superbia.storage.channel.stats")) {
                assertFalse(line.contains("\u00b7"), "en stats line still has a middle dot");
            }
        }
    }
}
